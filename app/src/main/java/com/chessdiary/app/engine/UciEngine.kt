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
import kotlin.math.roundToInt

data class UciEvaluation(
    val cp: Int?,
    val mate: Int?,
    val bestMoveUci: String?,
    val pv: List<String>,
    val depth: Int,
    val secondCp: Int? = null,
    val secondMate: Int? = null,
    val secondPv: List<String> = emptyList(),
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

    @Volatile
    private var skillMin: Int = 0

    @Volatile
    private var skillMax: Int = 20

    private var activeMultiPv: Int = 1

    fun evaluate(
        fen: String,
        depth: Int = DEFAULT_DEPTH,
        eloLimit: Int? = null,
        multiPv: Int = 1,
    ): UciEvaluation {
        val active = ensureStarted()
        val requestedDepth = depth.coerceIn(1, 40)
        val requestedMultiPv = multiPv.coerceIn(1, 5)
        try {
            active.drainAvailable()
            val effectiveDepth = applyStrength(active, eloLimit, requestedDepth)
            if (activeMultiPv != requestedMultiPv) {
                active.send("setoption name MultiPV value $requestedMultiPv")
                activeMultiPv = requestedMultiPv
            }
            active.send("position fen $fen")
            active.send("go depth $effectiveDepth")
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
            options.firstOrNull { it.name.equals("Skill Level", ignoreCase = true) }
                ?.takeIf { it.min <= it.max }
                ?.let { option ->
                    skillMin = option.min
                    skillMax = option.max
                }
            created.send("setoption name Threads value 1")
            created.send("setoption name Hash value $hashMb")
            created.send("setoption name Skill Level value $skillMax")
            created.send("isready")
            created.readUntil("readyok", START_TIMEOUT_MS)
            created.send("ucinewgame")
            created.send("isready")
            created.readUntil("readyok", START_TIMEOUT_MS)
            activeMultiPv = 1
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
     * Applies Stockfish strength settings before a search. At or above the engine's
     * advertised UCI_Elo minimum we use UCI_LimitStrength + UCI_Elo. Below the minimum
     * (for example 800 Elo on a modern Stockfish whose UCI_Elo floor is 1320) we use
     * a low Skill Level plus a capped search depth; those low values are approximate.
     */
    private fun applyStrength(active: Session, eloLimit: Int?, requestedDepth: Int): Int {
        if (eloLimit == null) {
            active.send("setoption name UCI_LimitStrength value false")
            active.send("setoption name Skill Level value $skillMax")
            return requestedDepth
        }
        val minimum = uciEloMin
        return if (eloLimit >= minimum) {
            active.send("setoption name UCI_LimitStrength value true")
            active.send("setoption name UCI_Elo value ${eloLimit.coerceIn(minimum, uciEloMax)}")
            // Reset any low skill setting left over from a below-minimum game.
            active.send("setoption name Skill Level value $skillMax")
            requestedDepth
        } else {
            active.send("setoption name UCI_LimitStrength value false")
            active.send("setoption name Skill Level value ${lowSkillLevel(eloLimit, minimum)}")
            minOf(requestedDepth, lowDepthLimit(eloLimit, minimum))
        }
    }

    private fun lowProgress(elo: Int, minimum: Int): Float {
        val span = (minimum - LOWEST_GAME_ELO).coerceAtLeast(1)
        return ((elo - LOWEST_GAME_ELO).coerceIn(0, span)).toFloat() / span.toFloat()
    }

    private fun lowSkillLevel(elo: Int, minimum: Int): Int {
        val weakTop = minOf(skillMax, skillMin + 4)
        val skill = skillMin + ((weakTop - skillMin) * lowProgress(elo, minimum)).roundToInt()
        return skill.coerceIn(skillMin, skillMax)
    }

    private fun lowDepthLimit(elo: Int, minimum: Int): Int =
        (1 + (lowProgress(elo, minimum) * 5f).roundToInt()).coerceIn(1, 6)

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
        var exactCp: Int? = null
        var exactMate: Int? = null
        var exactScore = false
        var fallbackCp: Int? = null
        var fallbackMate: Int? = null
        var fallbackScore = false
        var secondExactCp: Int? = null
        var secondExactMate: Int? = null
        var secondExactScore = false
        var secondFallbackCp: Int? = null
        var secondFallbackMate: Int? = null
        var secondFallbackScore = false
        var reachedDepth = 0
        var pv: List<String> = emptyList()
        var secondPv: List<String> = emptyList()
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
                if (parsed.multipv <= 1) {
                    if (parsed.hasScore) {
                        if (parsed.exact) {
                            exactScore = true
                            exactCp = parsed.cp
                            exactMate = parsed.mate
                        } else if (!fallbackScore) {
                            fallbackScore = true
                            fallbackCp = parsed.cp
                            fallbackMate = parsed.mate
                        }
                    }
                    if (parsed.pv.isNotEmpty()) pv = parsed.pv
                } else if (parsed.multipv == 2) {
                    if (parsed.hasScore) {
                        if (parsed.exact) {
                            secondExactScore = true
                            secondExactCp = parsed.cp
                            secondExactMate = parsed.mate
                        } else if (!secondFallbackScore) {
                            secondFallbackScore = true
                            secondFallbackCp = parsed.cp
                            secondFallbackMate = parsed.mate
                        }
                    }
                    if (parsed.pv.isNotEmpty()) secondPv = parsed.pv
                }
                if (parsed.depth > reachedDepth) reachedDepth = parsed.depth
            } else if (line.startsWith("bestmove")) {
                val token = line.removePrefix("bestmove").trim().split(" ").firstOrNull().orEmpty()
                bestMove = token.takeIf { it.isNotEmpty() && it != "(none)" && it != "0000" }
                sawBestMove = true
                break
            }
        }

        if (!sawBestMove) throw EngineException("Stockfish returned no best move")
        val hasScore = exactScore || fallbackScore
        val cp = if (exactScore) exactCp else fallbackCp
        val mate = if (exactScore) exactMate else fallbackMate
        val secondHasScore = secondExactScore || secondFallbackScore
        val secondCp = if (secondExactScore) secondExactCp else secondFallbackCp
        val secondMate = if (secondExactScore) secondExactMate else secondFallbackMate
        return UciEvaluation(
            cp = if (hasScore && mate == null) (cp ?: 0) else null,
            mate = if (hasScore) mate else null,
            bestMoveUci = bestMove,
            pv = pv,
            depth = reachedDepth,
            secondCp = if (secondHasScore && secondMate == null) (secondCp ?: 0) else null,
            secondMate = if (secondHasScore) secondMate else null,
            secondPv = secondPv,
        )
    }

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

        /** Lowest selectable board strength; values below the engine minimum are approximated. */
        private const val LOWEST_GAME_ELO = 800
        private const val START_TIMEOUT_MS = 15_000L
        private const val ABORT_TIMEOUT_MS = 2_500L
        private const val EOF = "\u0000EOF"
    }
}
