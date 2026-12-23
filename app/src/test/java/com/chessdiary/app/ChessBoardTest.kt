package com.chessdiary.app

import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.PgnParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessBoardTest {

    private fun perft(board: ChessBoard, depth: Int): Int {
        if (depth == 0) return 1
        var nodes = 0
        for (move in board.legalMoves()) {
            nodes += perft(board.applyMove(move), depth - 1)
        }
        return nodes
    }

    @Test
    fun startPositionPerft() {
        val board = ChessBoard.fromFen(ChessBoard.START_FEN)
        assertEquals(20, perft(board, 1))
        assertEquals(400, perft(board, 2))
        assertEquals(8902, perft(board, 3))
    }

    @Test
    fun kiwipetePerft() {
        val board = ChessBoard.fromFen(
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        )
        assertEquals(48, perft(board, 1))
        assertEquals(2039, perft(board, 2))
    }

    @Test
    fun castlingMovesRookAndUpdatesRights() {
        val board = ChessBoard.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val short = board.parseSan("O-O")
        assertNotNull(short)
        val after = board.applyMove(short!!)
        assertEquals('K', after.pieceAt(6))
        assertEquals('R', after.pieceAt(5))
        assertEquals('.', after.pieceAt(7))
        assertEquals('.', after.pieceAt(4))
        assertEquals("kq", after.castling)
        assertEquals('b', after.sideToMove)

        val long = board.parseSan("O-O-O")
        assertNotNull(long)
        val afterLong = board.applyMove(long!!)
        assertEquals('K', afterLong.pieceAt(2))
        assertEquals('R', afterLong.pieceAt(3))
        assertEquals("kq", afterLong.castling)
    }

    @Test
    fun enPassantCaptureRemovesPawn() {
        val board = ChessBoard.fromFen("rnbqkbnr/1pp1pppp/p7/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3")
        val move = board.parseSan("exd6")
        assertNotNull(move)
        assertTrue(move!!.isEnPassant)
        val after = board.applyMove(move)
        assertEquals('P', after.pieceAt(parse("d6")))
        assertEquals('.', after.pieceAt(parse("d5")))
        assertEquals('.', after.pieceAt(parse("e5")))
        assertFalse(after.toFen().contains(" d6 "))
    }

    @Test
    fun promotionProducesFourChoices() {
        val board = ChessBoard.fromFen("8/P7/8/8/8/8/8/k6K w - - 0 1")
        val promos = board.legalMovesFrom(parse("a7")).filter { it.to == parse("a8") }
        assertEquals(4, promos.size)
        assertEquals(setOf('Q', 'R', 'B', 'N'), promos.mapNotNull { it.promotion }.toSet())
        val queen = board.parseSan("a8=Q")
        assertNotNull(queen)
        val after = board.applyMove(queen!!)
        assertEquals('Q', after.pieceAt(parse("a8")))
        assertEquals("a8=Q+", board.san(queen))
    }

    @Test
    fun checkmateStalemateAndInsufficientMaterial() {
        val mateGame = PgnParser.parse("1. f3 e5 2. g4 Qh4# 0-1")
        val mateBoard = mateGame.moves.last().boardAfter
        assertTrue(mateBoard.isCheckmate())
        assertTrue(mateBoard.isGameOver())
        assertEquals("0-1", mateBoard.resultString())
        assertEquals("Qh4#", mateGame.moves.last().san)

        val stalemate = ChessBoard.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(stalemate.isStalemate())
        assertFalse(stalemate.isCheckmate())
        assertEquals("1/2-1/2", stalemate.resultString())

        assertTrue(ChessBoard.fromFen("8/8/8/8/8/8/4k3/6K1 w - - 0 1").isInsufficientMaterial())
        assertTrue(ChessBoard.fromFen("8/8/8/8/8/8/4k3/5BK1 w - - 0 1").isInsufficientMaterial())
        assertFalse(ChessBoard.fromFen(ChessBoard.START_FEN).isInsufficientMaterial())
    }

    @Test
    fun fiftyMoveRule() {
        val board = ChessBoard.fromFen("8/8/8/8/8/8/4k3/R6K w - - 100 80")
        assertTrue(board.isFiftyMoveRule())
        assertTrue(board.isGameOver())
        assertEquals("1/2-1/2", board.resultString())
    }

    @Test
    fun sanNormalisationAndDisambiguation() {
        val board = ChessBoard.fromFen("4k3/8/8/8/8/8/4K3/R6R w - - 0 1")
        // Two rooks can reach d1; SAN must disambiguate by file.
        val move = board.parseSan("Rad1")
        assertNotNull(move)
        assertEquals(parse("a1"), move!!.from)
        assertEquals(parse("d1"), move.to)
        assertEquals("Rad1", board.san(move))
        assertEquals("Rhd1", board.san(board.parseSan("Rhd1")!!))

        val pawnBoard = ChessBoard.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val promo = pawnBoard.parseSan("a8Q")
        assertNotNull(promo)
        assertEquals('Q', promo!!.promotion)
    }

    private fun parse(square: String): Int = com.chessdiary.app.analysis.parseSquare(square)!!
}
