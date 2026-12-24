package com.chessdiary.app

import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardClockTest {

    @Test
    fun formatsMinutesSecondsAndTenthsUnderTwentySeconds() {
        assertEquals("10:00", formatClockTime(600_000L))
        assertEquals("0:20", formatClockTime(20_000L))
        assertEquals("0:19.9", formatClockTime(19_999L))
        assertEquals("0:19.0", formatClockTime(19_000L))
        assertEquals("0:05.0", formatClockTime(5_000L))
        assertEquals("0:00.0", formatClockTime(0L))
        assertTrue(isLowClockTime(19_999L))
        assertFalse(isLowClockTime(20_000L))
    }

    @Test
    fun clockUsesMonotonicBaseAndIncrementAndStopsOnGameEnd() {
        val started = startBoardClock(minutes = 3, incrementSeconds = 2, now = 1_000L)
        assertTrue(started.running)
        assertEquals(SIDE_WHITE, started.activeSide)
        assertEquals(180_000L, started.remainingMs(SIDE_WHITE, 1_000L))
        assertEquals(120_000L, started.remainingMs(SIDE_WHITE, 61_000L))

        val afterWhite = started.afterMove(now = 61_000L, moverSide = SIDE_WHITE, gameContinues = true)
        assertEquals(SIDE_BLACK, afterWhite.activeSide)
        assertEquals(122_000L, afterWhite.remainingMs(SIDE_WHITE, 61_000L))
        assertEquals(180_000L, afterWhite.remainingMs(SIDE_BLACK, 61_000L))
        assertEquals(150_000L, afterWhite.remainingMs(SIDE_BLACK, 91_000L))

        val afterBlack = afterWhite.afterMove(now = 91_000L, moverSide = SIDE_BLACK, gameContinues = true)
        assertEquals(SIDE_WHITE, afterBlack.activeSide)
        assertEquals(152_000L, afterBlack.remainingMs(SIDE_BLACK, 91_000L))

        val finished = afterBlack.afterMove(now = 100_000L, moverSide = SIDE_WHITE, gameContinues = false)
        assertFalse(finished.running)
        assertTrue(finished.finished)
        assertEquals(null, finished.activeSide)
        assertEquals(113_000L, finished.remainingMs(SIDE_WHITE, 500_000L))
        assertEquals(152_000L, finished.remainingMs(SIDE_BLACK, 500_000L))
    }

    @Test
    fun pauseSettlesTimeAndResumeContinuesFromRemaining() {
        val started = startBoardClock(minutes = 1, incrementSeconds = 0, now = 0L)
        val paused = started.pausedAt(now = 5_000L)
        assertFalse(paused.running)
        assertTrue(paused.paused)
        assertEquals(55_000L, paused.remainingMs(SIDE_WHITE, 100_000L))

        val resumed = paused.resumedAt(now = 100_000L)
        assertTrue(resumed.running)
        assertEquals(47_000L, resumed.remainingMs(SIDE_WHITE, 108_000L))
    }

    @Test
    fun timeoutAwardsWinOnlyWhenOpponentCanStillCheckmate() {
        val bareKings = ChessBoard.fromFen("7k/8/8/8/8/8/8/4K3 w - - 0 1")
        assertEquals("Draw · insufficient material", timeoutOutcome(SIDE_WHITE, bareKings))
        assertEquals("Draw · insufficient material", timeoutOutcome(SIDE_BLACK, bareKings))

        val whiteKnightOnly = ChessBoard.fromFen("7k/8/8/8/8/8/8/4K1N1 w - - 0 1")
        assertEquals("Draw · insufficient material", timeoutOutcome(SIDE_WHITE, whiteKnightOnly))

        val whiteQueen = ChessBoard.fromFen("7k/8/8/8/8/8/8/3QK3 w - - 0 1")
        assertEquals("White wins on time", timeoutOutcome(SIDE_BLACK, whiteQueen))

        val blackRook = ChessBoard.fromFen("7k/8/8/8/8/8/8/r3K3 w - - 0 1")
        assertEquals("Black wins on time", timeoutOutcome(SIDE_WHITE, blackRook))
    }

    @Test
    fun sufficientMaterialHandlesSameAndOppositeColouredBishops() {
        val sameColour = ChessBoard.fromFen("7k/8/8/8/5B2/8/8/2B1K3 w - - 0 1")
        assertFalse(sameColour.hasSufficientMaterial(true))

        val oppositeColours = ChessBoard.fromFen("7k/8/8/8/2B5/8/8/2B1K3 w - - 0 1")
        assertTrue(oppositeColours.hasSufficientMaterial(true))
    }

    @Test
    fun effectiveClockAndIncrementValuesHandlePresetsAndCustom() {
        assertEquals(0, boardClockMinutes("none", 10))
        assertEquals(10, boardClockMinutes("10", 25))
        assertEquals(25, boardClockMinutes("custom", 25))
        assertEquals(0, boardIncrementSeconds(false, "5", 7))
        assertEquals(5, boardIncrementSeconds(true, "5", 7))
        assertEquals(7, boardIncrementSeconds(true, "custom", 7))
    }
}
