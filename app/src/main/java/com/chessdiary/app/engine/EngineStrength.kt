package com.chessdiary.app.engine

import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.ChessMove
import kotlin.math.exp

/**
 * Softmax temperatures for board play below Stockfish's UCI_Elo floor.
 * One table so it is easy to tune: temperatures are in centipawns and
 * higher values make the engine pick weaker moves more often.
 * Keep rows sorted from highest Elo to lowest Elo.
 */
data class SoftmaxTemperature(val elo: Int, val temperatureCp: Double)

val BOARD_SOFTMAX_TEMPERATURES: List<SoftmaxTemperature> = listOf(
    SoftmaxTemperature(1300, 18.0),
    SoftmaxTemperature(1250, 22.0),
    SoftmaxTemperature(1200, 28.0),
    SoftmaxTemperature(1150, 36.0),
    SoftmaxTemperature(1100, 48.0),
    SoftmaxTemperature(1050, 62.0),
    SoftmaxTemperature(1000, 80.0),
    SoftmaxTemperature(950, 105.0),
    SoftmaxTemperature(900, 135.0),
    SoftmaxTemperature(850, 175.0),
    SoftmaxTemperature(800, 230.0),
)

fun softmaxTemperatureForElo(elo: Int): Double {
    val lowest = BOARD_SOFTMAX_TEMPERATURES.last().elo
    val clamped = elo.coerceAtLeast(lowest)
    return (BOARD_SOFTMAX_TEMPERATURES.firstOrNull { clamped >= it.elo }
        ?: BOARD_SOFTMAX_TEMPERATURES.last()).temperatureCp
}

data class MoveChoiceCandidate(
    val uci: String,
    val cp: Int?,
    val mate: Int?,
)

private const val MATE_SCORE_CP = 10_000.0

private fun candidateScoreCp(candidate: MoveChoiceCandidate): Double = when {
    candidate.cp != null -> candidate.cp.toDouble()
    candidate.mate != null && candidate.mate > 0 -> MATE_SCORE_CP - candidate.mate
    candidate.mate != null && candidate.mate < 0 -> -MATE_SCORE_CP + candidate.mate
    else -> 0.0
}

/**
 * Picks a move by softmax over centipawn loss relative to the best candidate.
 * A mate in 1 is always played immediately, regardless of Elo or random value.
 * [random] is a value in [0, 1); pass a fixed value in tests.
 */
fun selectSoftmaxMove(
    candidates: List<MoveChoiceCandidate>,
    elo: Int,
    random: Double,
): String? {
    val usable = candidates.filter { it.uci.isNotBlank() }
    if (usable.isEmpty()) return null
    usable.firstOrNull { it.mate == 1 }?.let { return it.uci }

    val scored = usable.map { it to candidateScoreCp(it) }
    val best = scored.maxOf { it.second }
    val temperature = softmaxTemperatureForElo(elo).coerceAtLeast(0.001)
    val weighted = scored.map { (candidate, score) ->
        val loss = (best - score).coerceAtLeast(0.0)
        candidate to exp(-loss / temperature)
    }
    val total = weighted.sumOf { it.second }
    if (!total.isFinite() || total <= 0.0) {
        return scored.firstOrNull { it.second == best }?.first?.uci
    }
    var target = random.coerceIn(0.0, 0.999999999) * total
    for ((candidate, weight) in weighted) {
        target -= weight
        if (target <= 0.0) return candidate.uci
    }
    return weighted.last().first.uci
}

/** Returns a legal checkmating move when one is available. */
fun findMateInOne(board: ChessBoard): ChessMove? {
    for (move in board.legalMoves()) {
        if (board.applyMove(move).isCheckmate()) return move
    }
    return null
}
