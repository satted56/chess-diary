package com.chessdiary.app.analysis

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val SIDE_WHITE = "white"
const val SIDE_BLACK = "black"

fun otherSide(side: String): String = if (side == SIDE_WHITE) SIDE_BLACK else SIDE_WHITE

object MoveLabel {
    const val BOOK = "Book"
    const val BRILLIANT = "Brilliant"
    const val BEST = "Best"
    const val EXCELLENT = "Excellent"
    const val GOOD = "Good"
    const val INACCURACY = "Inaccuracy"
    const val MISTAKE = "Mistake"
    const val BLUNDER = "Blunder"

    val ALL = listOf(BOOK, BRILLIANT, BEST, EXCELLENT, GOOD, INACCURACY, MISTAKE, BLUNDER)
    val ERRORS = setOf(INACCURACY, MISTAKE, BLUNDER)

    /** Maps labels saved by older app versions onto the current label set. */
    fun normalize(label: String): String = when (label) {
        BOOK, BRILLIANT, BEST, EXCELLENT, GOOD, INACCURACY, MISTAKE, BLUNDER -> label
        "Great" -> BEST
        "Miss" -> MISTAKE
        else -> GOOD
    }
}

data class AnalysisRequest(
    val id: String,
    val source: String,
    val title: String,
    val whiteName: String,
    val blackName: String,
    val whiteRating: Int?,
    val blackRating: Int?,
    val result: String,
    val playedAt: Long,
    val pgn: String,
    val perspective: String,
)

@Serializable
data class MoveAnalysis(
    val ply: Int,
    val moveNumber: Int,
    val side: String,
    val san: String,
    val uci: String,
    val label: String,
    val accuracy: Double,
    val winDrop: Double,
    val winWhiteBefore: Double,
    val winWhiteAfter: Double,
    val evalText: String,
    val bestWasUci: String? = null,
    val bestWasSan: String? = null,
    val openingName: String? = null,
    val openingEco: String? = null,
    /** True when the mover played the engine's best move and every alternative was an inaccuracy or worse. */
    val critical: Boolean = false,
)

@Serializable
data class ReviewFrame(
    val ply: Int,
    val fen: String,
    val lastMoveUci: String? = null,
    val evalText: String,
    val winWhite: Double,
    val bestMoveUci: String? = null,
    val bestLineSan: List<String> = emptyList(),
)

@Serializable
data class AnalysisResult(
    val id: String,
    val source: String,
    val title: String,
    val whiteName: String,
    val blackName: String,
    val whiteRating: Int? = null,
    val blackRating: Int? = null,
    val result: String,
    val playedAt: Long,
    val pgn: String,
    val perspective: String,
    val depth: Int,
    val frames: List<ReviewFrame>,
    val moves: List<MoveAnalysis>,
    val engineName: String? = null,
    val criticalCount: Int = 0,
    val createdAt: Long,
)

data class PhaseStat(
    val moves: Int = 0,
    val accuracy: Double? = null,
    val mistakes: Int = 0,
    val blunders: Int = 0,
) {
    val reached: Boolean get() = moves > 0
}

data class PhaseStats(
    val opening: PhaseStat = PhaseStat(),
    val middlegame: PhaseStat = PhaseStat(),
    val endgame: PhaseStat = PhaseStat(),
)

data class SideSummary(
    val side: String,
    val accuracy: Double?,
    val labelCounts: Map<String, Int>,
    val criticalCount: Int = 0,
    val phases: PhaseStats,
    val worstMoves: List<MoveAnalysis>,
)

object AnalysisCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(result: AnalysisResult): String = json.encodeToString(result)

    fun decode(text: String): AnalysisResult {
        val decoded = json.decodeFromString<AnalysisResult>(text)
        val normalized = decoded.moves.map { move ->
            val fixedLabel = MoveLabel.normalize(move.label)
            if (fixedLabel == move.label) move else move.copy(label = fixedLabel)
        }
        return if (normalized == decoded.moves) decoded else decoded.copy(moves = normalized)
    }
}
