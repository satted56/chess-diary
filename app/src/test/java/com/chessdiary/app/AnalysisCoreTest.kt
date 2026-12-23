package com.chessdiary.app

import com.chessdiary.app.analysis.AnalysisMath
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.PgnParser
import com.chessdiary.app.analysis.parseSquare
import com.chessdiary.app.data.db.GameEntity
import com.chessdiary.app.data.db.AnalysisStatus
import com.chessdiary.app.engine.EngineEval
import com.chessdiary.app.engine.whiteCp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisCoreTest {

    @Test
    fun `fools mate pgn parses mainline and reaches checkmate`() {
        val pgn = """
            [Event "Test"]
            [Site "Chess.com"]
            [White "Alice"]
            [Black "Bob"]
            [Result "0-1"]

            1. f3 e5 2. g4 Qh4# 0-1
        """.trimIndent()

        val parsed = PgnParser.parse(pgn)
        assertEquals(4, parsed.moves.size)
        assertEquals(listOf("f3", "e5", "g4", "Qh4#"), parsed.moves.map { it.san })
        assertEquals(listOf("f2f3", "e7e5", "g2g4", "d8h4"), parsed.moves.map { it.uci })
        assertTrue(parsed.moves.last().boardAfter.isCheckmate())
        val terminal = AnalysisMath.terminalEval(parsed.moves.last().boardAfter)
        assertNotNull(terminal)
        // Black delivered mate, so the side to move (White) is mated.
        assertEquals(-100000, terminal!!.whiteCp(sideToMoveIsWhite = true))
    }

    @Test
    fun `pgn parser handles comments variations move numbers castling and promotion`() {
        val pgn = """
            [Event "Test"]
            [White "A"]
            [Black "B"]

            1. e4 {[%clk 0:03:00]} e5 2. Nf3 (2. Bc4 Nc6) Nc6 3. Bb5 a6
            4. Ba4 Nf6 5. O-O Be7 6. d4 exd4 7. e5 Ne4 8. c3 d5 9. cxd4 Bb4+ 10. Nc3 O-O
        """.trimIndent()
        val parsed = PgnParser.parse(pgn)
        assertEquals(20, parsed.moves.size)
        assertEquals("O-O", parsed.moves[8].san)
        assertEquals("e1g1", parsed.moves[8].uci)
        assertEquals("O-O", parsed.moves[19].san)
        assertEquals("e8g8", parsed.moves[19].uci)
    }

    @Test
    fun `win percent is symmetric and accuracy stays in range`() {
        assertEquals(50.0, AnalysisMath.winPercentWhite(0), 0.0001)
        assertEquals(100.0 - AnalysisMath.winPercentWhite(100), AnalysisMath.winPercentWhite(-100), 0.0001)
        assertTrue(AnalysisMath.winPercentWhite(300) > 70.0)
        assertTrue(AnalysisMath.estimateRating(1500, 70.0) == 1500)
        assertTrue(AnalysisMath.estimateRating(1500, 90.0) > 1500)
    }

    @Test
    fun `new synced game defaults to not analyzed`() {
        val game = GameEntity(
            id = "1",
            whiteName = "a",
            blackName = "b",
            whiteRating = 1000,
            blackRating = 1000,
            whiteResult = "win",
            blackResult = "resigned",
            userColor = "white",
            pgn = "",
            endTime = 0,
            timeClass = "blitz",
            opening = null,
        )
        assertEquals(AnalysisStatus.NOT_ANALYZED, game.analysisStatus)
        assertEquals(0, game.analysisProgress)
        assertEquals(0, game.analysisTotal)
    }

    @Test
    fun `mate score helper maps mate zero as mated side`() {
        val eval = EngineEval(cp = null, mate = 0, bestMove = "(none)", pv = emptyList(), depth = 0)
        assertEquals(-100000, eval.whiteCp(sideToMoveIsWhite = true))
        assertEquals(100000, eval.whiteCp(sideToMoveIsWhite = false))
        assertEquals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", ChessBoard.START_FEN)
    }

    @Test
    fun `start position perft depth 3 matches known move counts`() {
        fun perft(board: ChessBoard, depth: Int): Long {
            if (depth == 0) return 1L
            val moves = board.legalMoves()
            if (depth == 1) return moves.size.toLong()
            var total = 0L
            for (m in moves) total += perft(board.applyMove(m), depth - 1)
            return total
        }
        val start = ChessBoard.fromFen(ChessBoard.START_FEN)
        assertEquals(20L, perft(start, 1))
        assertEquals(400L, perft(start, 2))
        assertEquals(8902L, perft(start, 3))
        assertEquals(ChessBoard.START_FEN, start.toFen())
    }

    @Test
    fun `kiwipete perft depth 2 matches known count`() {
        val fen = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        val board = ChessBoard.fromFen(fen)
        fun perft(b: ChessBoard, depth: Int): Long {
            if (depth == 0) return 1L
            val moves = b.legalMoves()
            if (depth == 1) return moves.size.toLong()
            var total = 0L
            for (m in moves) total += perft(b.applyMove(m), depth - 1)
            return total
        }
        assertEquals(48L, perft(board, 1))
        assertEquals(2039L, perft(board, 2))
        assertEquals(fen, board.toFen())
    }

    @Test
    fun `analyzeMove uses mover perspective and marks best move`() {
        val parsed = PgnParser.parse("1. e4 e5 2. Nf3")
        val whiteMove = parsed.moves[0]
        val before = EngineEval(cp = 30, mate = null, bestMove = "e2e4", pv = emptyList(), depth = 12)
        // After e4 it is Black to move; -20 for Black is +20 for White.
        val after = EngineEval(cp = -20, mate = null, bestMove = "e7e5", pv = emptyList(), depth = 12)
        val analyzed = AnalysisMath.analyzeMove("g", whiteMove, before, after)
        assertEquals("white", analyzed.side)
        assertEquals("Best", analyzed.label)
        assertEquals(30, analyzed.cpBefore)
        assertEquals(20, analyzed.cpAfter)
        assertTrue(analyzed.winPercentBefore > analyzed.winPercentAfter)
        assertTrue(analyzed.accuracy > 90.0)

        val blackMove = parsed.moves[1]
        val blackAfter = EngineEval(cp = 15, mate = null, bestMove = "g1f3", pv = emptyList(), depth = 12)
        val analyzedBlack = AnalysisMath.analyzeMove("g", blackMove, after, blackAfter)
        assertEquals("black", analyzedBlack.side)
        assertEquals(-20, analyzedBlack.cpBefore)
        assertEquals(-15, analyzedBlack.cpAfter)
    }

    @Test
    fun `pgn parser handles en passant promotion and disambiguation`() {
        val enPassant = PgnParser.parse("1. e4 a6 2. e5 d5 3. exd6")
        assertTrue(enPassant.moves.any { it.san == "exd6" && it.uci == "e5d6" })
        assertEquals('.', enPassant.moves.last().boardAfter.pieceAt(parseSquare("d5")!!))

        val promotionPgn = """
            [FEN "8/P7/8/8/8/8/7k/4K3 w - - 0 1"]

            1. a8=Q
        """.trimIndent()
        val promotion = PgnParser.parse(promotionPgn)
        assertEquals("a8=Q", promotion.moves.single().san)
        assertEquals("a7a8q", promotion.moves.single().uci)

        val disambiguationPgn = """
            [FEN "8/8/8/8/8/2N1N3/8/K6k w - - 0 1"]

            1. Ncd5
        """.trimIndent()
        val disambiguation = PgnParser.parse(disambiguationPgn)
        assertEquals("Ncd5", disambiguation.moves.single().san)
        assertEquals("c3d5", disambiguation.moves.single().uci)
    }

}
