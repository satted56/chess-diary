package com.chessdiary.app

import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.MoveAnalysis
import com.chessdiary.app.analysis.MoveExplainer
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.analysis.OpeningBook
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.ui.screens.nextErrorPly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachReviewTest {

    @Test
    fun labelSetMatchesCoachReviewModel() {
        assertEquals(
            listOf("Book", "Brilliant", "Best", "Excellent", "Good", "Inaccuracy", "Mistake", "Blunder"),
            MoveLabel.ALL,
        )
        assertEquals(MoveLabel.BRILLIANT, MoveLabel.normalize("Brilliant"))
        assertEquals(MoveLabel.BEST, MoveLabel.normalize("Great"))
        assertEquals(MoveLabel.MISTAKE, MoveLabel.normalize("Miss"))
        assertEquals(MoveLabel.BOOK, MoveLabel.normalize("Book"))
    }

    @Test
    fun openingBookFindsKnownOpeningPositions() {
        val tsv = """
            fen	name	eco
            rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq	King's Pawn Game	B00
            rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq	King's Pawn Game	C20
        """.trimIndent()
        val book = OpeningBook.fromLines(tsv.lineSequence())
        val afterE4 = ChessBoard.fromFen(
            "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        )
        val opening = book.lookup(afterE4)
        assertNotNull(opening)
        assertEquals("King's Pawn Game", opening!!.name)
        assertEquals("B00", opening.eco)
        assertNull(book.lookup(ChessBoard.fromFen(ChessBoard.START_FEN)))
    }

    @Test
    fun moveExplainerBuildsBookTitleAndOpeningName() {
        val move = MoveAnalysis(
            ply = 1,
            moveNumber = 1,
            side = SIDE_WHITE,
            san = "e4",
            uci = "e2e4",
            label = MoveLabel.BOOK,
            accuracy = 100.0,
            winDrop = 0.0,
            winWhiteBefore = 50.0,
            winWhiteAfter = 52.0,
            evalText = "+0.20",
            openingName = "King's Pawn Game",
        )
        val before = ChessBoard.fromFen(ChessBoard.START_FEN)
        val after = before.applyMove(before.legalMoves().first { it.uci() == "e2e4" })
        val explanation = MoveExplainer.explain(
            move = move,
            openingName = "King's Pawn Game",
            bestSan = "e4",
            bestLineSan = listOf("e4", "e5", "Nf3"),
            beforeBoard = before,
            afterBoard = after,
        )
        assertEquals("e4 is a book move", explanation.title)
        assertTrue(explanation.short.contains("King's Pawn Game"))
        assertTrue(explanation.long.contains("King's Pawn Game"))
        assertEquals(listOf("e4", "e5", "Nf3"), explanation.engineLine)
    }

    @Test
    fun moveExplainerAnnouncesBrilliantMoves() {
        val move = MoveAnalysis(
            ply = 1,
            moveNumber = 1,
            side = SIDE_WHITE,
            san = "Nh4",
            uci = "f3h4",
            label = MoveLabel.BRILLIANT,
            accuracy = 100.0,
            winDrop = 0.0,
            winWhiteBefore = 50.0,
            winWhiteAfter = 59.0,
            evalText = "+1.00",
        )
        val explanation = MoveExplainer.explain(
            move = move,
            openingName = null,
            bestSan = "Nh4",
            bestLineSan = listOf("Nh4"),
            beforeBoard = null,
            afterBoard = null,
        )
        assertEquals("Nh4 is a brilliant move", explanation.title)
        assertTrue(explanation.short.contains("sacrifice", ignoreCase = true))
    }

    @Test
    fun moveExplainerVariesTemplatesAcrossMoves() {
        val templates = (1..6).map { ply ->
            val move = MoveAnalysis(
                ply = ply,
                moveNumber = (ply + 1) / 2,
                side = SIDE_WHITE,
                san = "Nf3",
                uci = "g1f3",
                label = MoveLabel.GOOD,
                accuracy = 90.0,
                winDrop = 2.5,
                winWhiteBefore = 50.0,
                winWhiteAfter = 48.0,
                evalText = "+0.10",
                bestWasSan = "d4",
            )
            MoveExplainer.explain(
                move = move,
                openingName = null,
                bestSan = "d4",
                bestLineSan = listOf("d4", "d5"),
                beforeBoard = null,
                afterBoard = null,
            ).short
        }.toSet()
        assertTrue("Expected varied coach phrasing", templates.size > 1)
    }


    @Test
    fun nextErrorPlySkipsCleanMovesAndFindsBothSides() {
        fun move(ply: Int, side: String, label: String) = MoveAnalysis(
            ply = ply,
            moveNumber = (ply + 1) / 2,
            side = side,
            san = "e4",
            uci = "e2e4",
            label = label,
            accuracy = 90.0,
            winDrop = 0.0,
            winWhiteBefore = 50.0,
            winWhiteAfter = 50.0,
            evalText = "0.00",
        )
        val moves = listOf(
            move(1, SIDE_WHITE, MoveLabel.BOOK),
            move(2, SIDE_BLACK, MoveLabel.GOOD),
            move(3, SIDE_WHITE, MoveLabel.INACCURACY),
            move(4, SIDE_BLACK, MoveLabel.EXCELLENT),
            move(5, SIDE_BLACK, MoveLabel.BLUNDER),
            move(6, SIDE_WHITE, MoveLabel.MISTAKE),
        )
        assertEquals(3, nextErrorPly(moves, 0))
        assertEquals(5, nextErrorPly(moves, 3))
        assertEquals(6, nextErrorPly(moves, 5))
        assertNull(nextErrorPly(moves, 6))
    }

    @Test
    fun moveExplainerHandlesStartPosition() {
        val explanation = MoveExplainer.explain(
            move = null,
            openingName = null,
            bestSan = "e4",
            bestLineSan = listOf("e4", "e5"),
            beforeBoard = null,
            afterBoard = null,
            isStart = true,
        )
        assertEquals("Let's review the game", explanation.title)
        assertTrue(explanation.short.isNotBlank())
        assertTrue(explanation.long.contains("e4"))
    }
}
