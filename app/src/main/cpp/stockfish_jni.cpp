/*
 * JNI bridge for Stockfish (stockfish_main) running in-process.
 *
 * Stockfish normally reads std::cin and writes std::cout. We swap those rdbufs
 * with custom thread-safe stream buffers:
 *  - an input buffer backed by a blocking queue (Kotlin -> engine)
 *  - an output buffer backed by a blocking line queue (engine -> Kotlin)
 *
 * The engine runs on a dedicated native thread. No Stockfish search/eval code is modified.
 */
#include <jni.h>

#include <atomic>
#include <chrono>
#include <condition_variable>
#include <cstdio>
#include <cstring>
#include <deque>
#include <iostream>
#include <mutex>
#include <sstream>
#include <streambuf>
#include <string>
#include <thread>
#include <vector>
#include <unistd.h>

#define LOGI(...) do { std::fprintf(stderr, "[StockfishJNI] " __VA_ARGS__); std::fprintf(stderr, "\n"); } while (0)
#define LOGE(...) LOGI(__VA_ARGS__)

namespace Stockfish {
    int stockfish_main(int argc, char* argv[]);
}

// -------------------- Blocking input queue (for std::cin) --------------------
class InputQueueBuf : public std::streambuf {
public:
    InputQueueBuf() = default;

    void pushLine(const std::string& line) {
        {
            std::lock_guard<std::mutex> lk(mu_);
            for (char c : line) pending_.push_back(c);
            pending_.push_back('\n');
        }
        cv_.notify_all();
    }

    void close() {
        {
            std::lock_guard<std::mutex> lk(mu_);
            closed_ = true;
        }
        cv_.notify_all();
    }

protected:
    int_type underflow() override {
        std::unique_lock<std::mutex> lk(mu_);
        cv_.wait(lk, [&] { return !pending_.empty() || closed_; });
        if (pending_.empty()) {
            return traits_type::eof();
        }
        current_ = pending_.front();
        pending_.pop_front();
        setg(&current_, &current_, &current_ + 1);
        return traits_type::to_int_type(current_);
    }

private:
    std::mutex mu_;
    std::condition_variable cv_;
    std::deque<char> pending_;
    bool closed_ = false;
    char current_ = 0;
};

// -------------------- Output queue (for std::cout) --------------------
class OutputQueueBuf : public std::streambuf {
public:
    void close() {
        {
            std::lock_guard<std::mutex> lk(mu_);
            if (!line_.empty()) {
                lines_.push_back(line_);
                line_.clear();
            }
            closed_ = true;
        }
        cv_.notify_all();
    }

    enum class ReadStatus { LINE, EOF_CLOSED, TIMEOUT };

    ReadStatus popLine(std::string& out, long long timeoutMs) {
        std::unique_lock<std::mutex> lk(mu_);
        auto ready = [&] { return !lines_.empty() || closed_; };
        if (timeoutMs < 0) {
            cv_.wait(lk, ready);
        } else {
            cv_.wait_for(lk, std::chrono::milliseconds(timeoutMs), ready);
        }
        if (lines_.empty()) {
            return closed_ ? ReadStatus::EOF_CLOSED : ReadStatus::TIMEOUT;
        }
        out = std::move(lines_.front());
        lines_.pop_front();
        return ReadStatus::LINE;
    }

protected:
    int_type overflow(int_type ch) override {
        if (traits_type::eq_int_type(ch, traits_type::eof())) return traits_type::not_eof(ch);
        char c = traits_type::to_char_type(ch);
        if (c == '\n') {
            std::lock_guard<std::mutex> lk(mu_);
            lines_.push_back(line_);
            line_.clear();
            cv_.notify_one();
        } else if (c != '\r') {
            std::lock_guard<std::mutex> lk(mu_);
            line_.push_back(c);
        }
        return ch;
    }

    int sync() override { return 0; }

private:
    std::mutex mu_;
    std::condition_variable cv_;
    std::deque<std::string> lines_;
    std::string line_;
    bool closed_ = false;
};

// -------------------- Engine state --------------------
struct EngineState {
    InputQueueBuf inBuf;
    OutputQueueBuf outBuf;
    std::streambuf* oldCin = nullptr;
    std::streambuf* oldCout = nullptr;
    std::thread engineThread;
    std::atomic<bool> running{false};
};

static std::mutex g_stateMu;
static EngineState* g_state = nullptr;

static void engine_thread_main() {
    // Exceptions are disabled in this build (-fno-exceptions), so we call directly.
    char arg0[] = "stockfish";
    char* argv[] = {arg0, nullptr};
    Stockfish::stockfish_main(1, argv);
    LOGI("Stockfish main exited");
}

extern "C" JNIEXPORT void JNICALL
Java_com_chessdiary_app_engine_StockfishEngine_nativeStart(JNIEnv*, jobject) {
    std::lock_guard<std::mutex> lk(g_stateMu);
    if (g_state != nullptr && g_state->running.load()) {
        return;
    }
    // Clean up previous state if any
    if (g_state != nullptr) {
        if (g_state->engineThread.joinable()) g_state->engineThread.detach();
        // restore rdbufs if we replaced them
        if (g_state->oldCin) std::cin.rdbuf(g_state->oldCin);
        if (g_state->oldCout) std::cout.rdbuf(g_state->oldCout);
        delete g_state;
        g_state = nullptr;
    }

    EngineState* st = new EngineState();
    st->oldCin = std::cin.rdbuf(&st->inBuf);
    st->oldCout = std::cout.rdbuf(&st->outBuf);
    // Disable buffering so lines flush immediately
    std::cout.setf(std::ios::unitbuf);
    st->running.store(true);
    st->engineThread = std::thread([st]() {
        engine_thread_main();
        st->outBuf.close();
        st->running.store(false);
    });
    g_state = st;
    LOGI("Stockfish thread started");
}

extern "C" JNIEXPORT void JNICALL
Java_com_chessdiary_app_engine_StockfishEngine_nativeSend(JNIEnv* env, jobject, jstring cmd) {
    std::lock_guard<std::mutex> lk(g_stateMu);
    if (g_state == nullptr) return;
    const char* chars = env->GetStringUTFChars(cmd, nullptr);
    if (!chars) return;
    std::string line(chars);
    env->ReleaseStringUTFChars(cmd, chars);
    g_state->inBuf.pushLine(line);
}

static EngineState* currentState() {
    std::lock_guard<std::mutex> lk(g_stateMu);
    return g_state;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_chessdiary_app_engine_StockfishEngine_nativeReadLine(JNIEnv* env, jobject) {
    EngineState* st = currentState();
    if (st == nullptr) return nullptr;
    std::string line;
    auto status = st->outBuf.popLine(line, -1);
    if (status != OutputQueueBuf::ReadStatus::LINE) return nullptr;
    return env->NewStringUTF(line.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_chessdiary_app_engine_StockfishEngine_nativeReadLineTimeout(JNIEnv* env, jobject, jlong timeoutMs) {
    EngineState* st = currentState();
    if (st == nullptr) return nullptr;
    std::string line;
    auto status = st->outBuf.popLine(line, timeoutMs);
    if (status != OutputQueueBuf::ReadStatus::LINE) return nullptr;
    return env->NewStringUTF(line.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_chessdiary_app_engine_StockfishEngine_nativeStop(JNIEnv* env, jobject obj) {
    // Send quit and join the thread cleanly.
    {
        std::lock_guard<std::mutex> lk(g_stateMu);
        if (g_state == nullptr) return;
        g_state->inBuf.pushLine("quit");
        g_state->inBuf.close();
    }

    // Join outside state lock to avoid deadlock
    EngineState* st = nullptr;
    {
        std::lock_guard<std::mutex> lk(g_stateMu);
        st = g_state;
    }
    if (st && st->engineThread.joinable()) {
        st->engineThread.join();
    }

    std::lock_guard<std::mutex> lk(g_stateMu);
    if (g_state != nullptr) {
        // restore stdio rdbufs
        if (g_state->oldCin) std::cin.rdbuf(g_state->oldCin);
        if (g_state->oldCout) std::cout.rdbuf(g_state->oldCout);
        delete g_state;
        g_state = nullptr;
    }
    LOGI("Stockfish stopped and thread joined");
}
