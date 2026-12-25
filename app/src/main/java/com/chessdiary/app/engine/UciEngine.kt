package com.chessdiary.app.engine

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.CancellationException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

data class UciLine(
    val multipv: Int,
    val cp: Int?,
    val mate: Int?,
    val pv: List<String>,
    val depth: Int,
)

data class UciEvaluation(
    val cp: Int?,
    val mate: Int?,
    val bestMoveUci: String?,
    val pv: List<String>,
    val depth: Int,
    val secondCp: Int? = null,
    val secondMate: Int? = null,
    val secondPv: List<String> = emptyList(),
    val lines: List<UciLine> = emptyList(),
)

class EngineException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Pure JVM UCI client. In the app it is given
 * `File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")`.
 *
 * No JNI or localhost server is involved: Stockfish runs as a child process and is
 * driven with `uci`, `setoption`, `position`, `go` and `bestmove` over stdin/stdout.
 * All methods are blocking and must be called from one dedicated engine thread/coroutine.
 * Interrupting that thread sends `stop` to the engine, drains `bestmove` and throws
 * [CancellationException] so the next search starts from a clean state.
 */
class UciEngine(
    private val executable: File,
    private val hashMb: Int = 16,
    private val timeoutMs: Long = 30_000L,
) : Closeable {

    @Volatile
    private var session: Session? = null

    @Volatile
    var engineName: String? = null
        private set

    /** UCI_Elo bounds advertised by this Stockfish build in its `uci` output. */
    @Volatile
    var uciEloMin: Int = MIN_UCI_ELO
        private set

    @Volatile
    var uciEloMax: Int = MAX_UCI_ELO
        private set

    private var activeMultiPv: Int = 1

    private var activeLimitStrength: Boolean = false

    private var activeElo: Int? = null

    /**
     * Full-strength depth search by default. If [eloLimit] is set, the search uses
     * only UCI_LimitStrength + UCI_Elo with a fixed movetime and no depth cap.
     * Passing [movetimeMs] explicitly can also time-limit a full-strength search.
     */
    fun evaluate(
        fen: String,
        depth: Int = DEFAULT_DEPTH,
        eloLimit: Int? = null,
        multiPv: Int = 1,
        movetimeMs: Long? = null,
    ): UciEvaluation {
        val active = ensureStarted()
        val requestedDepth = depth.coerceIn(1, 40)
        val requestedMultiPv = multiPv.coerceIn(1, MAX_MULTIPV)
        val effectiveMovetime = when {
            movetimeMs != null -> movetimeMs.coerceAtLeast(1L)
            eloLimit != null -> STRENGTH_MOVETIME_MS
            else -> null
        }
        try {
            active.drainAvailable()
            applyStrength(active, eloLimit)
            if (activeMultiPv != requestedMultiPv) {
                active.send("setoption name MultiPV value $requestedMultiPv")
                activeMultiPv = requestedMultiPv
            }
            active.send("position fen $fen")
            if (effectiveMovetime != null) {
                active.send("go movetime $effectiveMovetime")
            } else {
                active.send("go depth $requestedDepth")
            }
            return readSearch(active)
        } catch (e: InterruptedException) {
            abortSearch(active)
            throw CancellationException("Stockfish search cancelled")
        } catch (e: EngineException) {
            if (!active.isAlive) detach(active)
            throw e
        }
    }

    @Synchronized
    override fun close() {
        session?.close()
        session = null
    }

    private fun ensureStarted(): Session {
        val existing = session
        if (existing != null && existing.isAlive) return existing

        existing?.close()
        session = null
        val created = try {
            Session(executable)
        } catch (e: IOException) {
            throw EngineException(
                "Could not start Stockfish at ${executable.absolutePath}: ${e.message ?: e.javaClass.simpleName}",
                e,
            )
        }

        try {
            created.send("uci")
            val handshake = created.readUntil("uciok", START_TIMEOUT_MS)
            engineName = handshake.firstOrNull { it.startsWith("id name ") }
                ?.removePrefix("id name ")
                ?.trim()
            val options = handshake.mapNotNull(::parseSpinOption)
            options.firstOrNull { it.name.equals("UCI_Elo", ignoreCase = true) }
                ?.takeIf { it.min <= it.max }
                ?.let { option ->
                    uciEloMin = option.min
                    uciEloMax = option.max
                }
            created.send("setoption name Threads value 1")
            created.send("setoption name Hash value $hashMb")
            created.send("setoption name UCI_LimitStrength value false")
            created.send("isready")
            created.readUntil("readyok", START_TIMEOUT_MS)
            created.send("ucinewgame")
            created.send("isready")
            created.readUntil("readyok", START_TIMEOUT_MS)
            activeMultiPv = 1
            activeLimitStrength = false
            activeElo = null
            session = created
            return created
        } catch (e: InterruptedException) {
            created.close()
            throw CancellationException("Stockfish start cancelled")
        } catch (e: Throwable) {
            created.close()
            if (e is CancellationException) throw e
            throw EngineException("Stockfish failed to start: ${e.message}", e)
        }
    }

    /**
     * Strength-limited board searches use only UCI_LimitStrength + UCI_Elo. Analysis
     * and review pass eloLimit = null, which switches limiting off for full strength.
     */
    private fun applyStrength(active: Session, eloLimit: Int?) {
        if (eloLimit == null) {
            if (activeLimitStrength) {
                active.send("setoption name UCI_LimitStrength value false")
                activeLimitStrength = false
            }
            return
        }
        val minimum = maxOf(MIN_UCI_ELO, uciEloMin)
        val maximum = minOf(MAX_UCI_ELO, uciEloMax).coerceAtLeast(minimum)
        val clampedElo = eloLimit.coerceIn(minimum, maximum)
        if (!activeLimitStrength) {
            active.send("setoption name UCI_LimitStrength value true")
            activeLimitStrength = true
        }
        if (activeElo != clampedElo) {
            active.send("setoption name UCI_Elo value $clampedElo")
            activeElo = clampedElo
        }
    }

    private fun parseSpinOption(line: String): SpinOption? {
        if (!line.startsWith("option ")) return null
        val parts = line.trim().split(Regex("\\s+"))
        val nameIndex = parts.indexOf("name")
        val typeIndex = parts.indexOf("type")
        if (nameIndex < 0 || typeIndex <= nameIndex) return null
        if (parts.getOrNull(typeIndex + 1) != "spin") return null
        val name = parts.subList(nameIndex + 1, typeIndex).joinToString(" ")
        val values = mutableMapOf<String, Int>()
        var i = typeIndex + 2
        while (i + 1 < parts.size) {
            parts[i + 1].toIntOrNull()?.let { values[parts[i]] = it }
            i += 2
        }
        val minimum = values["min"] ?: return null
        val maximum = values["max"] ?: return null
        return SpinOption(
            name = name,
            default = values["default"] ?: minimum,
            min = minimum,
            max = maximum,
        )
    }

    private data class SpinOption(
        val name: String,
        val default: Int,
        val min: Int,
        val max: Int,
    )

    private fun readSearch(active: Session): UciEvaluation {
        val states = HashMap<Int, SearchLineState>()
        var reachedDepth = 0
        var bestMove: String? = null
        var sawBestMove = false

        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) {
                throw EngineException("Stockfish timed out after ${timeoutMs}ms")
            }
            val line = active.pollLine(minOf(50L, remaining)) ?: continue
            if (line == EOF) {
                throw EngineException("Stockfish exited unexpectedly")
            }
            if (line.startsWith("info ") && line.contains(" score ")) {
                val parsed = parseInfoLine(line)
                val state = states.getOrPut(parsed.multipv.coerceAtLeast(1)) { SearchLineState() }
                if (parsed.hasScore) {
                    if (parsed.exact) {
                        state.exactScore = true
                        state.exactCp = parsed.cp
                        state.exactMate = parsed.mate
                    } else if (!state.fallbackScore) {
                        state.fallbackScore = true
                        state.fallbackCp = parsed.cp
                        state.fallbackMate = parsed.mate
                    }
                }
                if (parsed.depth > state.depth) state.depth = parsed.depth
                if (parsed.depth > reachedDepth) reachedDepth = parsed.depth
                if (parsed.pv.isNotEmpty()) state.pv = parsed.pv
            } else if (line.startsWith("bestmove")) {
                val token = line.removePrefix("bestmove").trim().split(" ").firstOrNull().orEmpty()
                bestMove = token.takeIf { it.isNotEmpty() && it != "(none)" && it != "0000" }
                sawBestMove = true
                break
            }
        }

        if (!sawBestMove) throw EngineException("Stockfish returned no best move")
        val lines = states.entries
            .sortedBy { it.key }
            .mapNotNull { (multipv, state) ->
                if (state.pv.isEmpty()) return@mapNotNull null
                val hasScore = state.exactScore || state.fallbackScore
                val cp = if (state.exactScore) state.exactCp else state.fallbackCp
                val mate = if (state.exactScore) state.exactMate else state.fallbackMate
                UciLine(
                    multipv = multipv,
                    cp = if (hasScore && mate == null) (cp ?: 0) else null,
                    mate = if (hasScore) mate else null,
                    pv = state.pv,
                    depth = state.depth,
                )
            }
        val first = lines.firstOrNull { it.multipv == 1 } ?: lines.firstOrNull()
        val second = lines.firstOrNull { it.multipv == 2 }
        return UciEvaluation(
            cp = first?.cp,
            mate = first?.mate,
            bestMoveUci = bestMove,
            pv = first?.pv.orEmpty(),
            depth = reachedDepth,
            secondCp = second?.cp,
            secondMate = second?.mate,
            secondPv = second?.pv.orEmpty(),
            lines = lines,
        )
    }

    private data class SearchLineState(
        var exactCp: Int? = null,
        var exactMate: Int? = null,
        var exactScore: Boolean = false,
        var fallbackCp: Int? = null,
        var fallbackMate: Int? = null,
        var fallbackScore: Boolean = false,
        var depth: Int = 0,
        var pv: List<String> = emptyList(),
    )

    private fun abortSearch(active: Session) {
        runCatching { active.send("stop") }
        val stopped = active.drainUntilBestMove(ABORT_TIMEOUT_MS)
        if (!stopped || !active.isAlive) {
            detach(active)
        }
    }

    private fun detach(active: Session) {
        active.close()
        if (session === active) session = null
    }

    private fun parseInfoLine(line: String): ParsedInfo {
        val parts = line.split(" ").filter { it.isNotEmpty() }
        var cp: Int? = null
        var mate: Int? = null
        var hasScore = false
        var exact = true
        var depth = 0
        var multipv = 1
        val pv = mutableListOf<String>()
        var i = 0
        while (i < parts.size) {
            when (parts[i]) {
                "depth" -> {
                    depth = parts.getOrNull(i + 1)?.toIntOrNull() ?: depth
                    i += 2
                }
                "multipv" -> {
                    multipv = parts.getOrNull(i + 1)?.toIntOrNull() ?: multipv
                    i += 2
                }
                "score" -> {
                    val kind = parts.getOrNull(i + 1)
                    val value = parts.getOrNull(i + 2)?.toIntOrNull()
                    val bound = parts.getOrNull(i + 3)
                    if (kind == "cp" && value != null) {
                        cp = value
                        mate = null
                        hasScore = true
                        exact = bound != "lowerbound" && bound != "upperbound"
                    } else if (kind == "mate" && value != null) {
                        mate = value
                        cp = null
                        hasScore = true
                        exact = bound != "lowerbound" && bound != "upperbound"
                    }
                    i += 3
                }
                "pv" -> {
                    pv.addAll(parts.drop(i + 1))
                    break
                }
                else -> i++
            }
        }
        return ParsedInfo(hasScore, exact, cp, mate, depth, multipv, pv)
    }

    private data class ParsedInfo(
        val hasScore: Boolean,
        val exact: Boolean,
        val cp: Int?,
        val mate: Int?,
        val depth: Int,
        val multipv: Int,
        val pv: List<String>,
    )

    private class Session(executable: File) {
        val process: Process = ProcessBuilder(executable.absolutePath)
            .redirectErrorStream(true)
            .directory(executable.absoluteFile.parentFile)
            .start()
        private val queue = LinkedBlockingQueue<String>()
        private val writer = BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8))

        init {
            Thread({
                try {
                    BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            queue.put(line)
                        }
                    }
                } catch (_: Throwable) {
                    // Process ended or was closed; EOF is signalled below.
                } finally {
                    queue.offer(EOF)
                }
            }, "stockfish-uci-reader").apply {
                isDaemon = true
                start()
            }
        }

        val isAlive: Boolean get() = process.isAlive

        fun send(command: String) {
            try {
                writer.write(command)
                writer.newLine()
                writer.flush()
            } catch (e: IOException) {
                throw EngineException("Lost connection to Stockfish: ${e.message}", e)
            }
        }

        @Throws(InterruptedException::class)
        fun pollLine(timeoutMs: Long): String? = queue.poll(timeoutMs.coerceAtLeast(1L), TimeUnit.MILLISECONDS)

        fun drainAvailable() {
            while (true) {
                val line = queue.poll() ?: return
                if (line == EOF) {
                    queue.offer(EOF)
                    return
                }
            }
        }

        @Throws(InterruptedException::class)
        fun readUntil(target: String, timeoutMs: Long): List<String> {
            val lines = mutableListOf<String>()
            val deadline = System.currentTimeMillis() + timeoutMs
            while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) {
                    throw EngineException(
                        "Timed out waiting for '$target' (last lines: ${lines.takeLast(3).joinToString(" | ")})"
                    )
                }
                val line = pollLine(minOf(50L, remaining)) ?: continue
                if (line == EOF) {
                    throw EngineException(
                        "Stockfish exited before '$target' (last lines: ${lines.takeLast(3).joinToString(" | ")})"
                    )
                }
                lines.add(line)
                if (line.trim() == target || line.startsWith(target)) return lines
            }
        }

        fun drainUntilBestMove(timeoutMs: Long): Boolean {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                val line = try {
                    pollLine(50L)
                } catch (_: InterruptedException) {
                    null
                } ?: continue
                if (line == EOF) return false
                if (line.startsWith("bestmove")) return true
            }
            return false
        }

        fun close() {
            runCatching { writer.close() }
            runCatching { process.destroy() }
            runCatching {
                if (!process.waitFor(500, TimeUnit.MILLISECONDS)) process.destroyForcibly()
            }
        }
    }

    companion object {
        const val DEFAULT_DEPTH = 12
        const val MIN_UCI_ELO = 1320
        const val MAX_UCI_ELO = 3190
        const val STRENGTH_MOVETIME_MS = 1000L
        const val MAX_MULTIPV = 8
        private const val START_TIMEOUT_MS = 15_000L
        private const val ABORT_TIMEOUT_MS = 2_500L
        private const val EOF = "\u0000EOF"
    }
}
