package com.chessdiary.app.analysis

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val SIDE_WHITE = "white"
const val SIDE_BLACK = "black"

fun otherSide(side: String): String = if (side == SIDE_WHITE) SIDE_BLACK else SIDE_WHITE

object MoveLabel {
    const val BRILLIANT = "Brilliant"
    const val GREAT = "Great"
    const val BEST = "Best"
    const val EXCELLENT = "Excellent"
    const val GOOD = "Good"
    const val INACCURACY = "Inaccuracy"
    const val MISTAKE = "Mistake"
    const val MISS = "Miss"
    const val BLUNDER = "Blunder"

    val ALL = listOf(
        BRILLIANT,
        GREAT,
        BEST,
        EXCELLENT,
        GOOD,
        INACCURACY,
        MISTAKE,
        MISS,
        BLUNDER,
    )
    val ERRORS = setOf(INACCURACY, MISTAKE, MISS, BLUNDER)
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
)

@Serializable
data class ReviewFrame(
    val ply: Int,
    val fen: String,
    val lastMoveUci: String? = null,
    val evalText: String,
    val winWhite: Double,
    val bestMoveUci: String? = null,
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
    val createdAt: Long,
)

data class PhaseStats(
    val opening: Int = 0,
    val middlegame: Int = 0,
    val endgame: Int = 0,
)

data class SideSummary(
    val side: String,
    val accuracy: Double?,
    val labelCounts: Map<String, Int>,
    val phases: PhaseStats,
    val worstMoves: List<MoveAnalysis>,
)

object AnalysisCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(result: AnalysisResult): String = json.encodeToString(result)

    fun decode(text: String): AnalysisResult = json.decodeFromString(text)
}
