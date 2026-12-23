package com.chessdiary.app.analysis

import com.chessdiary.app.data.db.MoveEntity
import com.chessdiary.app.engine.EngineEval
import com.chessdiary.app.engine.whiteCp
import kotlin.math.exp
import kotlin.math.roundToInt

object AnalysisMath {

    const val LABEL_BRILLIANT = "Brilliant"
    const val LABEL_GREAT = "Great"
    const val LABEL_BEST = "Best"
    const val LABEL_EXCELLENT = "Excellent"
    const val LABEL_GOOD = "Good"
    const val LABEL_INACCURACY = "Inaccuracy"
    const val LABEL_MISTAKE = "Mistake"
    const val LABEL_BLUNDER = "Blunder"

    val MOVE_LABELS = listOf(
        LABEL_BRILLIANT,
        LABEL_GREAT,
        LABEL_BEST,
        LABEL_EXCELLENT,
        LABEL_GOOD,
        LABEL_INACCURACY,
        LABEL_MISTAKE,
        LABEL_BLUNDER,
    )

    /** Win percentage for White from a White-perspective centipawn score. */
    fun winPercentWhite(whiteCp: Int): Double {
        val cp = whiteCp.coerceIn(-100000, 100000)
        return 100.0 / (1.0 + exp(-0.00368208 * cp))
    }

    fun terminalEval(board: ChessBoard): EngineEval? {
        if (board.isCheckmate()) {
            return EngineEval(cp = null, mate = 0, bestMove = "(none)", pv = emptyList(), depth = 0)
        }
        if (board.isStalemate()) {
            return EngineEval(cp = 0, mate = null, bestMove = "(none)", pv = emptyList(), depth = 0)
        }
        return null
    }

    fun analyzeMove(gameId: String, move: ParsedMove, evalBefore: EngineEval, evalAfter: EngineEval): MoveEntity {
        val moverIsWhite = move.side == "white"
        val whiteCpBefore = evalBefore.whiteCp(sideToMoveIsWhite = move.boardBefore.sideToMove == 'w')
        val whiteCpAfter = evalAfter.whiteCp(sideToMoveIsWhite = move.boardAfter.sideToMove == 'w')

        val cpBeforeMover = if (moverIsWhite) whiteCpBefore else -whiteCpBefore
        val cpAfterMover = if (moverIsWhite) whiteCpAfter else -whiteCpAfter

        val whiteWinBefore = winPercentWhite(whiteCpBefore)
        val whiteWinAfter = winPercentWhite(whiteCpAfter)
        val winBeforeMover = if (moverIsWhite) whiteWinBefore else 100.0 - whiteWinBefore
        val winAfterMover = if (moverIsWhite) whiteWinAfter else 100.0 - whiteWinAfter
        val winDrop = (winBeforeMover - winAfterMover).coerceAtLeast(0.0)

        val accuracy = (103.1668 * exp(-0.04354 * winDrop) - 3.1669).coerceIn(0.0, 100.0)
        val isBest = evalBefore.bestMove == move.uci
        val label = classifyMove(
            move = move,
            isBest = isBest,
            winBeforeMover = winBeforeMover,
            winAfterMover = winAfterMover,
            winDrop = winDrop,
        )

        return MoveEntity(
            gameId = gameId,
            ply = move.ply,
            moveNumber = move.moveNumber,
            side = move.side,
            san = move.san,
            uci = move.uci,
            label = label,
            accuracy = accuracy,
            winPercentBefore = winBeforeMover,
            winPercentAfter = winAfterMover,
            cpBefore = cpBeforeMover,
            cpAfter = cpAfterMover,
            bestMove = evalBefore.bestMove,
        )
    }

    private fun classifyMove(
        move: ParsedMove,
        isBest: Boolean,
        winBeforeMover: Double,
        winAfterMover: Double,
        winDrop: Double,
    ): String {
        if (isBest) {
            if (isSacrifice(move) && winAfterMover >= 45.0) return LABEL_BRILLIANT
            if (winBeforeMover < 45.0 && winAfterMover >= 55.0) return LABEL_GREAT
            return LABEL_BEST
        }
        return when {
            winDrop <= 1.0 -> LABEL_EXCELLENT
            winDrop <= 3.0 -> LABEL_GOOD
            winDrop <= 7.0 -> LABEL_INACCURACY
            winDrop <= 15.0 -> LABEL_MISTAKE
            else -> LABEL_BLUNDER
        }
    }

    private fun isSacrifice(move: ParsedMove): Boolean {
        val from = parseSquare(move.uci.substring(0, 2)) ?: return false
        val to = parseSquare(move.uci.substring(2, 4)) ?: return false
        val moved = move.boardBefore.pieceAt(from).uppercaseChar()
        if (moved == 'K' || moved == 'P') return false
        // If the opponent can immediately capture the piece that just moved, it is a sacrifice.
        return move.boardAfter.legalMoves().any { it.to == to }
    }

    fun averageAccuracy(moves: List<MoveEntity>, side: String): Double {
        val sideMoves = moves.filter { it.side == side }
        if (sideMoves.isEmpty()) return 0.0
        return sideMoves.sumOf { it.accuracy } / sideMoves.size
    }

    fun estimateRating(actualRating: Int, accuracy: Double): Int {
        val adjusted = actualRating + (accuracy - 70.0) * 15.0
        return adjusted.roundToInt().coerceIn(100, 3500)
    }
}
