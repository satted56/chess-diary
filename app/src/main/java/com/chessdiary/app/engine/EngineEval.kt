package com.chessdiary.app.engine

/**
 * Evaluation from Stockfish (UCI).
 *
 * @param cp   centipawns from the point of view of the side to move (UCI convention), or null if mate.
 * @param mate mate in N from the point of view of the side to move (UCI convention), or null if cp.
 * @param bestMove UCI best move (e.g. "e2e4"), or "(none)".
 * @param pv   principal variation as UCI moves (may be empty).
 * @param depth search depth reported.
 */
data class EngineEval(
    val cp: Int?,
    val mate: Int?,
    val bestMove: String,
    val pv: List<String>,
    val depth: Int,
)

/**
 * Returns the score from White's point of view.
 * Mate scores are mapped to +/-100000 minus a small amount per ply so closer mates rank higher.
 */
fun EngineEval.whiteCp(sideToMoveIsWhite: Boolean): Int {
    val sideScore = when {
        cp != null -> cp
        mate != null -> {
            val sign = if (mate > 0) 1 else -1
            sign * (100000 - (kotlin.math.abs(mate) * 100))
        }
        else -> 0
    }
    return if (sideToMoveIsWhite) sideScore else -sideScore
}
