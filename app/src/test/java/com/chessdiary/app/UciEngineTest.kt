package com.chessdiary.app

import com.chessdiary.app.analysis.AnalysisLogic
import com.chessdiary.app.analysis.AnalysisRequest
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.GameAnalyzer
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.engine.UciEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.Executors

/**
 * Integration tests against the real arm64 Stockfish binary bundled in jniLibs.
 * They are skipped automatically on non-arm64 hosts (such as x86_64 CI runners).
 */
class UciEngineTest {

    private lateinit var binary: File

    @Before
    fun locateEngine() {
        val arch = System.getProperty("os.arch").orEmpty().lowercase()
        val isArm64 = arch.contains("aarch64") || arch.contains("arm64")
        val home = System.getProperty("user.home").orEmpty()
        val candidates = listOfNotNull(
            System.getenv("STOCKFISH_BIN")?.let(::File),
            File(home, "stockfish/stockfish-android-arm64-universal"),
            File("/data/data/com.termux/files/home/stockfish/stockfish-android-arm64-universal"),
        )
        val found = candidates.firstOrNull { it.isFile && it.canExecute() }
        assumeTrue("Real arm64 Stockfish is not available on this host ($arch)", isArm64 && found != null)
        binary = found!!
    }

    @Test
    fun uciHandshakeAndStartPositionEvaluation() {
        val engine = UciEngine(binary, timeoutMs = 30_000)
        try {
            val eval = engine.evaluate(ChessBoard.START_FEN, depth = 8)
            assertNotNull(eval.bestMoveUci)
            assertTrue(eval.bestMoveUci!!.matches(Regex("[a-h][1-8][a-h][1-8][qrbn]?")))
            assertNotNull(eval.cp)
            assertTrue(eval.depth in 1..8)
            assertTrue(eval.pv.isNotEmpty())
            assertTrue(engine.engineName.orEmpty().contains("Stockfish", ignoreCase = true))
        } finally {
            engine.close()
        }
    }

    @Test
    fun analysesShortGameThroughCheckmate() {
        val engine = UciEngine(binary, timeoutMs = 30_000)
        try {
            val analyzer = GameAnalyzer(engine)
            val pgn = """[Event "Mate"]
[Site "Test"]
[White "White"]
[Black "Black"]
[Result "1-0"]

1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7# 1-0"""
            var lastCurrent = -1
            var lastTotal = -1
            val result = analyzer.analyze(
                request = AnalysisRequest(
                    id = "test-mate",
                    source = "PGN",
                    title = "White vs Black",
                    whiteName = "White",
                    blackName = "Black",
                    whiteRating = null,
                    blackRating = null,
                    result = "1-0",
                    playedAt = 0,
                    pgn = pgn,
                    perspective = SIDE_WHITE,
                ),
                depth = 8,
            ) { current, total, _ ->
                lastCurrent = current
                lastTotal = total
            }

            assertEquals(7, result.moves.size)
            assertEquals(8, result.frames.size)
            assertEquals(7, lastCurrent)
            assertEquals(7, lastTotal)
            assertTrue(result.moves.all { it.label in MoveLabel.ALL })
            assertTrue(result.moves.all { it.accuracy in 0.0..100.0 })
            assertTrue(result.frames.first().winWhite in 40.0..60.0)
            assertTrue(result.frames.last().winWhite > 99.0)
            assertEquals("White mates", result.frames.last().evalText)
            assertEquals("h5f7", result.frames.last().lastMoveUci)
            assertTrue(result.engineName.orEmpty().contains("Stockfish", ignoreCase = true))

            val white = AnalysisLogic.summaryFor(result, SIDE_WHITE)
            assertNotNull(white.accuracy)
            assertTrue(white.accuracy!! in 0.0..100.0)
        } finally {
            engine.close()
        }
    }


    @Test
    fun multiPvEightReturnsScoredCandidates() {
        val engine = UciEngine(binary, timeoutMs = 30_000)
        try {
            val eval = engine.evaluate(ChessBoard.START_FEN, depth = 6, multiPv = 8)
            assertTrue(eval.lines.size >= 2)
            assertTrue(eval.lines.all { it.pv.isNotEmpty() })
            assertNotNull(eval.bestMoveUci)
        } finally {
            engine.close()
        }
    }

    @Test
    fun strengthLimitedSearchUsesMovetimeAndFullStrengthCanFollow() {
        val engine = UciEngine(binary, timeoutMs = 30_000)
        try {
            val limited = engine.evaluate(
                ChessBoard.START_FEN,
                eloLimit = 1500,
                movetimeMs = 1000,
            )
            assertNotNull(limited.bestMoveUci)
            assertTrue(limited.depth >= 1)
            val analysis = engine.evaluate(ChessBoard.START_FEN, depth = 6, multiPv = 2)
            assertNotNull(analysis.bestMoveUci)
            assertNotNull(analysis.cp)
            assertTrue(analysis.secondCp != null || analysis.secondMate != null)
        } finally {
            engine.close()
        }
    }

    @Test
    fun cancellationStopsSearchAndEngineRecovers() {
        runBlocking {
            val engine = UciEngine(binary, timeoutMs = 30_000)
            val dispatcher = Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "test-stockfish")
            }.asCoroutineDispatcher()
            try {
                val job = launch(dispatcher) {
                    runInterruptible { engine.evaluate(ChessBoard.START_FEN, depth = 40) }
                }
                delay(150)
                job.cancel()
                job.join()
                assertTrue(job.isCancelled)

                val eval = withContext(dispatcher) {
                    runInterruptible { engine.evaluate(ChessBoard.START_FEN, depth = 6) }
                }
                assertNotNull(eval.bestMoveUci)
                assertNotNull(eval.cp)
            } finally {
                withContext(Dispatchers.IO) { engine.close() }
                dispatcher.close()
            }
        }
    }
}
