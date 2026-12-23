package com.chessdiary.app.engine

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * On-device Stockfish engine wrapper (no separate process, no network).
 *
 * IMPORTANT: The engine is idle unless analysis is actively running.
 * It must only ever be called by analysis code for finished games (and the temporary
 * debug screen / instrumented tests). Never call it from the WebView, the Play tab,
 * or during live play.
 */
class StockfishEngine(private val context: Context) {

    private val mutex = Mutex()
    private val dispatcher: CoroutineDispatcher =
        Executors.newSingleThreadExecutor { r -> Thread(r, "stockfish-engine") }.asCoroutineDispatcher()

    @Volatile
    private var started = false

    private external fun nativeStart()
    private external fun nativeSend(command: String)
    private external fun nativeReadLine(): String?
    private external fun nativeReadLineTimeout(timeoutMs: Long): String?
    private external fun nativeStop()

    companion object {
        private const val EVAL_TIMEOUT_MS = 30_000L
        private const val START_TIMEOUT_MS = 30_000L

        // Stockfish 17.1's default networks (named in stockfish/evaluate.h).
        private const val NNUE_BIG_NAME = "nn-1c0000000000.nnue"
        private const val NNUE_SMALL_NAME = "nn-37f18f62d772.nnue"
        private const val NNUE_BIG_SIZE = 74_874_478L
        private const val NNUE_SMALL_SIZE = 3_519_630L

        @Volatile
        private var libraryLoaded = false

        private fun ensureLoaded() {
            if (!libraryLoaded) {
                synchronized(this) {
                    if (!libraryLoaded) {
                        System.loadLibrary("stockfish_jni")
                        libraryLoaded = true
                    }
                }
            }
        }
    }

    /**
     * Starts the native Stockfish thread, performs the UCI handshake, points the engine
     * at the bundled NNUE files copied into filesDir, sets Threads=2 / Hash=32 and
     * waits for "readyok".
     */
    suspend fun start() = withContext(dispatcher) {
        mutex.withLock {
            if (started) return@withLock
            ensureLoaded()

            val evalFile = ensureNnueFile(NNUE_BIG_NAME, NNUE_BIG_SIZE)
            val evalFileSmall = ensureNnueFile(NNUE_SMALL_NAME, NNUE_SMALL_SIZE)

            nativeStart()
            started = true
            try {
                send("uci")
                val uciLines = readUntil("uciok", timeoutMs = START_TIMEOUT_MS)

                // Option names are taken from the engine's own "uci" reply; Stockfish 17.1
                // reports "EvalFile" and "EvalFileSmall".
                val optionNames = uciLines.mapNotNull { parseOptionName(it) }.toSet()
                if ("EvalFile" in optionNames) {
                    send("setoption name EvalFile value ${evalFile.absolutePath}")
                }
                if ("EvalFileSmall" in optionNames) {
                    send("setoption name EvalFileSmall value ${evalFileSmall.absolutePath}")
                }
                send("setoption name Threads value 2")
                send("setoption name Hash value 32")
                send("isready")
                readUntil("readyok", timeoutMs = START_TIMEOUT_MS)
            } catch (t: Throwable) {
                runCatching { nativeStop() }
                started = false
                throw IllegalStateException("Stockfish failed to start: ${t.message}", t)
            }
        }
    }

    /**
     * Evaluates a FEN position and returns Stockfish's last reported score.
     * Only one evaluation runs at a time. A 30 second hard deadline applies so a hung
     * engine can never freeze the app.
     *
     * @param depth search depth (used when moveTimeMs is null)
     * @param moveTimeMs if non-null, sends "go movetime <ms>" instead of "go depth <depth>"
     * @param sendNewGame when true, sends "ucinewgame" (and waits for readiness) first
     */
    suspend fun evaluate(
        fen: String,
        depth: Int = 14,
        moveTimeMs: Long? = null,
        sendNewGame: Boolean = false,
    ): EngineEval = withContext(dispatcher) {
        mutex.withLock {
            check(started) { "Engine not started" }
            val deadline = System.currentTimeMillis() + EVAL_TIMEOUT_MS

            if (sendNewGame) {
                send("ucinewgame")
                send("isready")
                readUntil("readyok", timeoutMs = EVAL_TIMEOUT_MS, deadline = deadline)
            }

            send("position fen $fen")
            send(if (moveTimeMs != null) "go movetime $moveTimeMs" else "go depth $depth")

            var lastCp: Int? = null
            var lastMate: Int? = null
            var lastDepth: Int = 0
            var lastPv: List<String> = emptyList()
            var bestMove = "(none)"

            try {
                while (true) {
                    if (!isActive) throw CancellationException("Evaluation cancelled")
                    val now = System.currentTimeMillis()
                    if (now >= deadline) throw EvaluationTimeoutException()
                    // Read in short slices so cancellation is noticed promptly.
                    val line = readLineBefore(minOf(deadline, now + 100L)) ?: continue

                    when {
                        line.startsWith("info string") -> Unit
                        line.startsWith("info ") && line.contains(" score ") -> {
                            val parsed = parseInfoLine(line)
                            if (parsed.hasScore) {
                                lastCp = parsed.cp
                                lastMate = parsed.mate
                                if (parsed.depth > 0) lastDepth = parsed.depth
                                if (parsed.pv.isNotEmpty()) lastPv = parsed.pv
                            }
                        }
                        line.startsWith("bestmove ") -> {
                            bestMove = line.substringAfter("bestmove ").substringBefore(" ").ifBlank { "(none)" }
                            break
                        }
                    }
                }
            } catch (t: Throwable) {
                if (t is EvaluationTimeoutException || t is CancellationException) {
                    // Ask the engine to stop and drain any in-flight search output.
                    runCatching { send("stop") }
                    var sawBestMove = false
                    val drained = runCatching {
                        val drainDeadline = System.currentTimeMillis() + 2_000L
                        while (true) {
                            val line = readLineBefore(drainDeadline) ?: break
                            if (line.startsWith("bestmove ")) {
                                sawBestMove = true
                                break
                            }
                        }
                    }
                    if (drained.isFailure || !sawBestMove) {
                        // Engine did not acknowledge "stop"; restart it on the next use.
                        runCatching { nativeStop() }
                        started = false
                    }
                    if (t is EvaluationTimeoutException) {
                        throw IllegalStateException("Stockfish evaluation timed out after ${EVAL_TIMEOUT_MS}ms", t)
                    }
                }
                throw t
            }

            EngineEval(
                cp = if (lastMate == null) lastCp else null,
                mate = lastMate,
                bestMove = bestMove,
                pv = lastPv,
                depth = lastDepth,
            )
        }
    }

    /** Sends "stop" if a search is running. Safe to call at any time. */
    fun stop() {
        if (started) {
            runCatching { nativeSend("stop") }
        }
    }

    /** Shuts everything down and joins the native thread. */
    fun close() {
        if (!started) return
        runCatching { nativeStop() }
        started = false
    }

    suspend fun closeGracefully() = withContext(dispatcher) {
        mutex.withLock {
            if (!started) return@withLock
            runCatching { nativeStop() }
            started = false
        }
    }

    private class EvaluationTimeoutException : Exception()

    private fun send(cmd: String) {
        nativeSend(cmd)
    }

    /**
     * Blocks (on the engine dispatcher thread) until a line arrives or [deadline] (epoch ms)
     * passes. Returns null on timeout or engine shutdown.
     */
    private fun readLineBefore(deadline: Long): String? {
        val remaining = deadline - System.currentTimeMillis()
        if (remaining <= 0) return null
        return nativeReadLineTimeout(remaining)
    }

    private fun readUntil(
        token: String,
        timeoutMs: Long,
        deadline: Long = System.currentTimeMillis() + timeoutMs,
    ): List<String> {
        val lines = mutableListOf<String>()
        while (true) {
            val line = readLineBefore(deadline)
                ?: throw IllegalStateException("Timed out waiting for '$token'. Last lines: ${lines.takeLast(5)}")
            lines.add(line)
            if (line.trim() == token || line.startsWith(token)) return lines
        }
    }

    /** Copies a bundled NNUE net from assets/nnue to filesDir on first use. */
    private fun ensureNnueFile(name: String, expectedSize: Long): File {
        val out = File(context.filesDir, name)
        if (out.exists() && out.length() == expectedSize) return out
        val tmp = File(context.filesDir, "$name.tmp")
        if (tmp.exists()) tmp.delete()
        context.assets.open("nnue/$name").use { input ->
            FileOutputStream(tmp).use { output -> input.copyTo(output) }
        }
        check(tmp.length() == expectedSize) {
            "NNUE asset $name has size ${tmp.length()}, expected $expectedSize"
        }
        if (!tmp.renameTo(out)) {
            tmp.copyTo(out, overwrite = true)
            tmp.delete()
        }
        check(out.length() == expectedSize) {
            "Failed to copy NNUE asset $name (${out.length()} bytes)"
        }
        return out
    }

    private data class ParsedInfo(
        val hasScore: Boolean,
        val cp: Int?,
        val mate: Int?,
        val depth: Int,
        val pv: List<String>,
    )

    private fun parseInfoLine(line: String): ParsedInfo {
        val parts = line.split(" ").filter { it.isNotEmpty() }
        var cp: Int? = null
        var mate: Int? = null
        var depth = 0
        var hasScore = false
        val pv = mutableListOf<String>()
        var i = 0
        while (i < parts.size) {
            when (parts[i]) {
                "depth" -> {
                    depth = parts.getOrNull(i + 1)?.toIntOrNull() ?: depth
                    i += 2
                }
                "score" -> {
                    when (parts.getOrNull(i + 1)) {
                        "cp" -> {
                            cp = parts.getOrNull(i + 2)?.toIntOrNull()
                            mate = null
                            hasScore = cp != null
                            i += 3
                        }
                        "mate" -> {
                            mate = parts.getOrNull(i + 2)?.toIntOrNull()
                            cp = null
                            hasScore = mate != null
                            i += 3
                        }
                        else -> i++
                    }
                }
                "pv" -> {
                    for (j in (i + 1) until parts.size) pv.add(parts[j])
                    break
                }
                else -> i++
            }
        }
        return ParsedInfo(hasScore, cp, mate, depth, pv)
    }

    /** Parses "option name <name> type <type> ..." from the UCI output. */
    private fun parseOptionName(line: String): String? {
        if (!line.startsWith("option name ")) return null
        val rest = line.removePrefix("option name ")
        val typeIdx = rest.indexOf(" type ")
        return if (typeIdx >= 0) rest.substring(0, typeIdx).trim() else rest.trim()
    }
}
