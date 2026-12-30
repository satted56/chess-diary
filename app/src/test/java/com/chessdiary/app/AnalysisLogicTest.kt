package com.chessdiary.app

import com.chessdiary.app.analysis.AnalysisLogic
import com.chessdiary.app.analysis.AnalysisResult
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.MoveAnalysis
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.analysis.PgnBuilder
import com.chessdiary.app.analysis.PgnParser
import com.chessdiary.app.analysis.ReviewFrame
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.analysis.WhiteEval
import com.chessdiary.app.engine.UciEvaluation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AnalysisLogicTest {

    @Test
    fun winProbabilityMatchesWebLogistic() {
        assertEquals(50.0, AnalysisLogic.winPctWhite(0), 1e-9)
        assertEquals(59.10, AnalysisLogic.winPctWhite(100), 0.01)
        assertEquals(40.90, AnalysisLogic.winPctWhite(-100), 0.01)
        assertEquals(100.0, AnalysisLogic.winPctWhite(400) + AnalysisLogic.winPctWhite(-400), 0.01)
    }

    @Test
    fun reviewWinProbabilityUsesRequiredScaleAndMateBounds() {
        assertEquals(50.0, WhiteEval(cp = 0, mate = null, bestMoveUci = null, depth = 12).winPct(), 1e-9)
        assertEquals(51.75, WhiteEval(cp = 19, mate = null, bestMoveUci = null, depth = 12).winPct(), 0.01)
        assertEquals(24.89, WhiteEval(cp = -300, mate = null, bestMoveUci = null, depth = 12).winPct(), 0.01)

        val blackMate = WhiteEval(cp = null, mate = -3, bestMoveUci = null, depth = 12)
        val whiteMate = WhiteEval(cp = null, mate = 3, bestMoveUci = null, depth = 12)
        assertEquals(0.0, blackMate.winPct(), 1e-9)
        assertEquals(100.0, whiteMate.winPct(), 1e-9)
    }

    @Test
    fun blackToMoveUciScoreIsNegatedForWhiteView() {
        val eval = AnalysisLogic.whiteEvalFromUci(
            UciEvaluation(cp = 150, mate = null, bestMoveUci = "e7e5", pv = emptyList(), depth = 12),
            whiteToMove = false,
        )
        assertEquals(-150, eval.cp)
        assertTrue(eval.winPct() < 50.0)
        assertEquals(AnalysisLogic.winPctWhite(-150), eval.winPct(), 1e-9)

        val blackMates = AnalysisLogic.whiteEvalFromUci(
            UciEvaluation(cp = null, mate = 2, bestMoveUci = "d8h4", pv = emptyList(), depth = 12),
            whiteToMove = false,
        )
        assertEquals(0.0, blackMates.winPct(), 1e-9)
    }

    @Test
    fun terminalCheckmatesReturnWhiteWinOrLossProbability() {
        val blackCheckmated = ChessBoard.fromFen("7k/6Q1/5K2/8/8/8/8/8 b - - 0 1")
        assertTrue(blackCheckmated.isCheckmate())
        assertEquals(100.0, AnalysisLogic.terminalWhiteEval(blackCheckmated)!!.winPct(), 1e-9)

        val whiteCheckmated = ChessBoard.fromFen("8/8/8/8/8/5k2/6q1/7K w - - 0 1")
        assertTrue(whiteCheckmated.isCheckmate())
        assertEquals(0.0, AnalysisLogic.terminalWhiteEval(whiteCheckmated)!!.winPct(), 1e-9)
    }

    @Test
    fun accuracyCurveAndLabelsMatchWebThresholds() {
        assertEquals(100.0, AnalysisLogic.accuracyForDrop(0.0), 0.001)
        assertEquals(0.0, AnalysisLogic.accuracyForDrop(200.0), 1e-6)
        assertEquals(79.82, AnalysisLogic.accuracyForDrop(5.0), 0.1)

        // Chess.com Classification V2 expected-points cutoffs:
        // Excellent < 0.02, Good < 0.05, Inaccuracy < 0.10, Mistake < 0.20, Blunder >= 0.20.
        assertEquals(MoveLabel.BEST, AnalysisLogic.labelFor(0.0, true))
        assertEquals(MoveLabel.EXCELLENT, AnalysisLogic.labelFor(0.0, false))
        assertEquals(MoveLabel.EXCELLENT, AnalysisLogic.labelFor(1.99, false))
        assertEquals(MoveLabel.GOOD, AnalysisLogic.labelFor(2.0, false))
        assertEquals(MoveLabel.GOOD, AnalysisLogic.labelFor(4.99, false))
        assertEquals(MoveLabel.INACCURACY, AnalysisLogic.labelFor(5.0, false))
        assertEquals(MoveLabel.INACCURACY, AnalysisLogic.labelFor(9.99, false))
        assertEquals(MoveLabel.MISTAKE, AnalysisLogic.labelFor(10.0, false))
        assertEquals(MoveLabel.MISTAKE, AnalysisLogic.labelFor(19.99, false))
        assertEquals(MoveLabel.BLUNDER, AnalysisLogic.labelFor(20.0, false))
    }

    @Test
    fun convertsUciScoreToWhitePerspective() {
        val whiteToMove = AnalysisLogic.whiteEvalFromUci(
            UciEvaluation(cp = 42, mate = null, bestMoveUci = "e2e4", pv = emptyList(), depth = 12),
            whiteToMove = true,
        )
        assertEquals(42, whiteToMove.cp)
        assertNull(whiteToMove.mate)
        assertEquals("+0.42", whiteToMove.evalText())
        assertTrue(abs(whiteToMove.winPct() - AnalysisLogic.winPctWhite(42)) < 1e-9)

        val blackToMove = AnalysisLogic.whiteEvalFromUci(
            UciEvaluation(cp = 42, mate = null, bestMoveUci = "e7e5", pv = emptyList(), depth = 12),
            whiteToMove = false,
        )
        assertEquals(-42, blackToMove.cp)
        assertEquals("-0.42", blackToMove.evalText())
        assertEquals("e7e5", blackToMove.bestMoveUci)

        val blackMate = AnalysisLogic.whiteEvalFromUci(
            UciEvaluation(cp = null, mate = 3, bestMoveUci = "d8h4", pv = emptyList(), depth = 10),
            whiteToMove = false,
        )
        assertEquals(-3, blackMate.mate)
        assertEquals("-M3", blackMate.evalText())
        assertTrue(blackMate.winPct() < 1.0)

        val whiteMate = AnalysisLogic.whiteEvalFromUci(
            UciEvaluation(cp = null, mate = 2, bestMoveUci = "a1a8", pv = emptyList(), depth = 10),
            whiteToMove = true,
        )
        assertEquals("M2", whiteMate.evalText())
        assertTrue(whiteMate.winPct() > 99.0)
    }

    @Test
    fun assessesMovesForBothSides() {
        val before = WhiteEval(cp = 0, mate = null, bestMoveUci = "e2e4", depth = 12)
        val afterBest = WhiteEval(cp = 35, mate = null, bestMoveUci = "e7e5", depth = 12)
        val best = AnalysisLogic.assessMove(SIDE_WHITE, "e2e4", before, afterBest)
        assertTrue(best.playedBest)
        assertEquals(0.0, best.winDrop, 1e-9)
        assertEquals(MoveLabel.BEST, best.label)
        assertEquals(100.0, best.accuracy, 0.001)

        val afterGood = WhiteEval(cp = -30, mate = null, bestMoveUci = "e7e5", depth = 12)
        val good = AnalysisLogic.assessMove(SIDE_WHITE, "d2d4", before, afterGood)
        assertTrue(!good.playedBest)
        assertTrue(good.winDrop > 0 && good.winDrop < 5)
        assertEquals(MoveLabel.GOOD, good.label)

        val blunderEval = WhiteEval(cp = 500, mate = null, bestMoveUci = "e2e4", depth = 12)
        val blunderBefore = WhiteEval(cp = 0, mate = null, bestMoveUci = "f2f3", depth = 12)
        val blunder = AnalysisLogic.assessMove(SIDE_BLACK, "g7g5", blunderBefore, blunderEval)
        // Black's win chance dropped from 50% to ~31%, a blunder.
        assertEquals(MoveLabel.BLUNDER, blunder.label)
        assertTrue(blunder.winDrop >= 15.0)
    }

    @Test
    fun bestMoveSanConvertsUci() {
        val board = ChessBoard.fromFen(ChessBoard.START_FEN)
        assertEquals("e4", AnalysisLogic.bestMoveSan(board, "e2e4"))
        assertEquals("Nf3", AnalysisLogic.bestMoveSan(board, "g1f3"))
        assertNull(AnalysisLogic.bestMoveSan(board, "e2e5"))
        assertNull(AnalysisLogic.bestMoveSan(board, null))

        val promoBoard = ChessBoard.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        assertEquals("a8=Q+", AnalysisLogic.bestMoveSan(promoBoard, "a7a8q"))
    }

    @Test
    fun summaryCountsLabelsPhasesAndWorstMoves() {
        val middlegameFen = ChessBoard.START_FEN
        val endgameFen = "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"
        val moves = listOf(
            move(1, 1, SIDE_WHITE, "e4", MoveLabel.BOOK, 100.0, 0.0),
            move(2, 1, SIDE_BLACK, "e5", MoveLabel.BOOK, 90.0, 0.0),
            move(3, 2, SIDE_WHITE, "Qh5", MoveLabel.INACCURACY, 70.0, 6.0),
            move(4, 2, SIDE_BLACK, "Nc6", MoveLabel.MISTAKE, 70.0, 11.0),
            move(5, 3, SIDE_WHITE, "Bc4", MoveLabel.MISTAKE, 60.0, 12.0),
            move(6, 3, SIDE_BLACK, "Nf6", MoveLabel.BLUNDER, 20.0, 30.0),
            move(7, 4, SIDE_WHITE, "Qxf7", MoveLabel.BLUNDER, 10.0, 40.0),
            move(8, 4, SIDE_BLACK, "Kf8", MoveLabel.GOOD, 90.0, 2.0),
            move(9, 5, SIDE_WHITE, "Ke2", MoveLabel.MISTAKE, 50.0, 15.5, critical = true),
        )
        val frames = buildList {
            add(ReviewFrame(0, ChessBoard.START_FEN, null, "0.00", 50.0, null))
            for (ply in 1..9) {
                val fen = if (ply <= 5) middlegameFen else endgameFen
                add(ReviewFrame(ply, fen, null, "0.00", 50.0, null))
            }
        }
        val result = AnalysisResult(
            id = "test",
            source = "PGN",
            title = "Test",
            whiteName = "White",
            blackName = "Black",
            result = "1-0",
            playedAt = 0,
            pgn = "",
            perspective = SIDE_WHITE,
            depth = 12,
            frames = frames,
            moves = moves,
            createdAt = 0,
        )

        val white = AnalysisLogic.summaryFor(result, SIDE_WHITE)
        assertEquals(1, white.labelCounts[MoveLabel.BOOK])
        assertEquals(0, white.labelCounts[MoveLabel.BRILLIANT])
        assertEquals(0, white.labelCounts[MoveLabel.BEST])
        assertEquals(0, white.labelCounts[MoveLabel.GOOD])
        assertEquals(1, white.labelCounts[MoveLabel.INACCURACY])
        assertEquals(2, white.labelCounts[MoveLabel.MISTAKE])
        assertEquals(1, white.labelCounts[MoveLabel.BLUNDER])
        assertEquals(1, white.criticalCount)
        assertEquals((100.0 + 70.0 + 60.0 + 10.0 + 50.0) / 5.0, white.accuracy!!, 1e-9)
        // Opening = book move e4.
        assertEquals(1, white.phases.opening.moves)
        assertEquals(100.0, white.phases.opening.accuracy!!, 1e-9)
        // Middlegame = non-book moves while more than 6 Q/R/B/N remain.
        assertEquals(2, white.phases.middlegame.moves)
        assertEquals(65.0, white.phases.middlegame.accuracy!!, 1e-9)
        assertEquals(1, white.phases.middlegame.mistakes)
        assertEquals(0, white.phases.middlegame.blunders)
        // Endgame starts when <= 6 Q/R/B/N remain (ply 6).
        assertEquals(2, white.phases.endgame.moves)
        assertEquals(30.0, white.phases.endgame.accuracy!!, 1e-9)
        assertEquals(1, white.phases.endgame.mistakes)
        assertEquals(1, white.phases.endgame.blunders)
        assertEquals(listOf(40.0, 15.5, 12.0, 6.0), white.worstMoves.map { it.winDrop })

        val black = AnalysisLogic.summaryFor(result, SIDE_BLACK)
        assertEquals((90.0 + 70.0 + 20.0 + 90.0) / 4.0, black.accuracy!!, 1e-9)
        assertEquals(1, black.phases.opening.moves)
        assertEquals(1, black.phases.middlegame.moves)
        assertEquals(1, black.phases.middlegame.mistakes)
        assertEquals(2, black.phases.endgame.moves)
        assertEquals(55.0, black.phases.endgame.accuracy!!, 1e-9)
        assertEquals(0, black.phases.endgame.mistakes)
        assertEquals(1, black.phases.endgame.blunders)
    }

    @Test
    fun brilliantMoveRequiresBestSoundSacrifice() {
        val before = WhiteEval(
            cp = 0,
            mate = null,
            bestMoveUci = "f3h4",
            depth = 12,
            secondWinPct = 45.0,
        )
        val after = WhiteEval(cp = 100, mate = null, bestMoveUci = "g5h4", depth = 12)
        val brilliant = AnalysisLogic.assessMove(
            side = SIDE_WHITE,
            playedUci = "f3h4",
            evalBefore = before,
            evalAfter = after,
            isSacrifice = true,
        )
        assertEquals(MoveLabel.BRILLIANT, brilliant.label)
        assertTrue(brilliant.playedBest)
        assertTrue(brilliant.critical)
        assertEquals(0.0, brilliant.winDrop, 1e-9)

        // Same best move without a sacrifice is only Best.
        val quiet = AnalysisLogic.assessMove(SIDE_WHITE, "f3h4", before, after, isSacrifice = false)
        assertEquals(MoveLabel.BEST, quiet.label)

        // A sacrifice that leaves the mover losing is not brilliant.
        val losingAfter = WhiteEval(cp = -800, mate = null, bestMoveUci = "g5h4", depth = 12)
        val losing = AnalysisLogic.assessMove(SIDE_WHITE, "f3h4", before, losingAfter, isSacrifice = true)
        assertEquals(MoveLabel.BEST, losing.label)

        // A sacrifice that is not the engine's best move is not brilliant.
        val notBest = AnalysisLogic.assessMove(SIDE_WHITE, "f3g5", before, after, isSacrifice = true)
        assertTrue(notBest.label != MoveLabel.BRILLIANT)
    }

    @Test
    fun sacrificeDetectorFindsMaterialOffersAndIgnoresEqualTrades() {
        val knightSacrificeBefore = ChessBoard.fromFen("4k3/8/8/6p1/8/5N2/8/4K3 w - - 0 1")
        val knightMove = knightSacrificeBefore.legalMoves().first { it.uci() == "f3h4" }
        val knightSacrificeAfter = knightSacrificeBefore.applyMove(knightMove)
        assertTrue(AnalysisLogic.isSacrifice(knightSacrificeBefore, knightSacrificeAfter, "f3h4"))

        val quietMove = knightSacrificeBefore.legalMoves().first { it.uci() == "f3e5" }
        val quietAfter = knightSacrificeBefore.applyMove(quietMove)
        assertTrue(!AnalysisLogic.isSacrifice(knightSacrificeBefore, quietAfter, "f3e5"))

        val queenSacrificeBefore = ChessBoard.fromFen("4k3/3p4/8/8/8/8/8/3QK3 w - - 0 1")
        val queenMove = queenSacrificeBefore.legalMoves().first { it.uci() == "d1d7" }
        val queenSacrificeAfter = queenSacrificeBefore.applyMove(queenMove)
        assertTrue(AnalysisLogic.isSacrifice(queenSacrificeBefore, queenSacrificeAfter, "d1d7"))

        val rookTradeBefore = ChessBoard.fromFen("rr2k3/8/8/8/8/8/8/R3K3 w - - 0 1")
        val rookMove = rookTradeBefore.legalMoves().first { it.uci() == "a1a8" }
        val rookTradeAfter = rookTradeBefore.applyMove(rookMove)
        assertTrue(!AnalysisLogic.isSacrifice(rookTradeBefore, rookTradeAfter, "a1a8"))
    }

    @Test
    fun summaryCountsBrilliantMoves() {
        val result = AnalysisResult(
            id = "brilliant",
            source = "PGN",
            title = "Brilliant",
            whiteName = "White",
            blackName = "Black",
            result = "*",
            playedAt = 0,
            pgn = "",
            perspective = SIDE_WHITE,
            depth = 12,
            frames = listOf(
                ReviewFrame(0, ChessBoard.START_FEN, null, "0.00", 50.0, null),
                ReviewFrame(1, ChessBoard.START_FEN, null, "+1.00", 59.0, null),
            ),
            moves = listOf(
                move(1, 1, SIDE_WHITE, "Nh4", MoveLabel.BRILLIANT, 100.0, 0.0).copy(uci = "f3h4"),
                move(2, 1, SIDE_BLACK, "gxh4", MoveLabel.BLUNDER, 20.0, 30.0),
            ),
            createdAt = 0,
        )
        val white = AnalysisLogic.summaryFor(result, SIDE_WHITE)
        assertEquals(1, white.labelCounts[MoveLabel.BRILLIANT])
        assertEquals(0, white.labelCounts[MoveLabel.BEST])
        assertEquals(1, white.phases.middlegame.moves)
    }

    @Test
    fun unreachedPhaseHasNoMovesOrAccuracy() {
        val result = AnalysisResult(
            id = "short",
            source = "PGN",
            title = "Short",
            whiteName = "White",
            blackName = "Black",
            result = "*",
            playedAt = 0,
            pgn = "",
            perspective = SIDE_WHITE,
            depth = 12,
            frames = listOf(
                ReviewFrame(0, ChessBoard.START_FEN, null, "0.00", 50.0, null),
                ReviewFrame(1, ChessBoard.START_FEN, null, "0.00", 50.0, null),
            ),
            moves = listOf(move(1, 1, SIDE_WHITE, "e4", MoveLabel.BOOK, 100.0, 0.0)),
            createdAt = 0,
        )
        val white = AnalysisLogic.summaryFor(result, SIDE_WHITE)
        assertTrue(white.phases.opening.reached)
        assertTrue(!white.phases.middlegame.reached)
        assertNull(white.phases.middlegame.accuracy)
        assertTrue(!white.phases.endgame.reached)
        assertEquals(14, AnalysisLogic.majorMinorPieceCount(ChessBoard.START_FEN))
        assertEquals(0, AnalysisLogic.majorMinorPieceCount("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"))
    }

    @Test
    fun criticalMoveRequiresBestMoveAndClearlyWorseAlternative() {
        val before = WhiteEval(
            cp = 0,
            mate = null,
            bestMoveUci = "e2e4",
            depth = 12,
            secondWinPct = 45.0,
        )
        val after = WhiteEval(cp = 35, mate = null, bestMoveUci = "e7e5", depth = 12)
        val critical = AnalysisLogic.assessMove(SIDE_WHITE, "e2e4", before, after)
        assertTrue(critical.critical)
        assertTrue(!AnalysisLogic.assessMove(SIDE_WHITE, "d2d4", before, after).critical)

        val closeBefore = before.copy(secondWinPct = 47.0)
        assertTrue(!AnalysisLogic.assessMove(SIDE_WHITE, "e2e4", closeBefore, after).critical)

        val blackBefore = WhiteEval(
            cp = -300,
            mate = null,
            bestMoveUci = "e7e5",
            depth = 12,
            secondWinPct = 30.0,
        )
        val blackAfter = WhiteEval(cp = -250, mate = null, bestMoveUci = "d2d4", depth = 12)
        val blackCritical = AnalysisLogic.assessMove(SIDE_BLACK, "e7e5", blackBefore, blackAfter)
        assertTrue(blackCritical.critical)
    }

    @Test
    fun secondBestEvaluationIsConvertedToWhitePerspective() {
        val eval = AnalysisLogic.whiteEvalFromUci(
            UciEvaluation(
                cp = 150,
                mate = null,
                bestMoveUci = "e7e5",
                pv = emptyList(),
                depth = 12,
                secondCp = 100,
                secondPv = listOf("d7d5"),
            ),
            whiteToMove = false,
        )
        assertEquals(-150, eval.cp)
        assertEquals(AnalysisLogic.winPctWhite(-100), eval.secondWinPct!!, 1e-9)
    }

    @Test
    fun buildsPgnFromBoardMovesRoundTrip() {
        val (pgn, result) = PgnBuilder.fromBoardMoves(
            ucis = listOf("e2e4", "e7e5", "g1f3", "b8c6"),
            date = "2026.12.23",
        )
        assertEquals("*", result)
        assertTrue(pgn.contains("1. e4 e5 2. Nf3 Nc6"))
        val parsed = PgnParser.parse(pgn)
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6"), parsed.moves.map { it.san })
    }

    private fun move(
        ply: Int,
        number: Int,
        side: String,
        san: String,
        label: String,
        accuracy: Double,
        drop: Double,
        critical: Boolean = false,
    ) = MoveAnalysis(
        ply = ply,
        moveNumber = number,
        side = side,
        san = san,
        uci = "e2e4",
        label = label,
        accuracy = accuracy,
        winDrop = drop,
        winWhiteBefore = 50.0,
        winWhiteAfter = 50.0 - drop,
        evalText = "0.00",
        bestWasUci = "e2e4",
        bestWasSan = "e4",
        critical = critical,
    )
}
