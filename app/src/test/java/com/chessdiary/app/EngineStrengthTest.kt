package com.chessdiary.app

import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.engine.BOARD_SOFTMAX_TEMPERATURES
import com.chessdiary.app.engine.MoveChoiceCandidate
import com.chessdiary.app.engine.findMateInOne
import com.chessdiary.app.engine.selectSoftmaxMove
import com.chessdiary.app.engine.softmaxTemperatureForElo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineStrengthTest {

    @Test
    fun temperaturesRiseAsEloDrops() {
        val ordered = BOARD_SOFTMAX_TEMPERATURES.sortedByDescending { it.elo }
        for (index in 0 until ordered.lastIndex) {
            val higherElo = ordered[index]
            val lowerElo = ordered[index + 1]
            assertTrue(
                "Lower Elo must have a higher temperature",
                lowerElo.temperatureCp > higherElo.temperatureCp,
            )
        }
        assertEquals(230.0, softmaxTemperatureForElo(800), 1e-9)
        assertEquals(18.0, softmaxTemperatureForElo(1300), 1e-9)
        assertTrue(softmaxTemperatureForElo(800) > softmaxTemperatureForElo(1200))
    }

    @Test
    fun softmaxCanChooseWorseMoveAtLowEloButNotAtHighElo() {
        val candidates = listOf(
            MoveChoiceCandidate("e2e4", cp = 0, mate = null),
            MoveChoiceCandidate("a2a3", cp = -1000, mate = null),
        )
        assertEquals(
            "a2a3",
            selectSoftmaxMove(candidates, elo = 800, random = 0.999999),
        )
        assertEquals(
            "e2e4",
            selectSoftmaxMove(candidates, elo = 1300, random = 0.999999),
        )
    }

    @Test
    fun mateInOneIsAlwaysSelectedAndFoundOnBoard() {
        val candidates = listOf(
            MoveChoiceCandidate("a2a3", cp = -900, mate = null),
            MoveChoiceCandidate("e1e8", cp = null, mate = 1),
        )
        assertEquals(
            "e1e8",
            selectSoftmaxMove(candidates, elo = 800, random = 0.999999),
        )

        val board = ChessBoard.fromFen("6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1")
        val mate = findMateInOne(board)
        assertNotNull(mate)
        assertEquals("e1e8", mate!!.uci())
    }

    @Test
    fun boardEloSliderReachesUciMaximum() {
        assertEquals(3190, MAX_BOARD_ELO)
        assertEquals(3190, snapBoardElo(3190))
        assertEquals(3150, snapBoardElo(3150))
    }
}
