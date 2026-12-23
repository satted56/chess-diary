package com.chessdiary.app.data.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ArchivesResponse(
    val archives: List<String> = emptyList(),
)

@Serializable
data class ArchiveGamesResponse(
    val games: List<ChessComGame> = emptyList(),
)

@Serializable
data class ChessComGame(
    val url: String = "",
    val pgn: String = "",
    @SerialName("time_class") val timeClass: String = "",
    val rules: String = "",
    @SerialName("end_time") val endTime: Long = 0L,
    val white: ChessComPlayer = ChessComPlayer(),
    val black: ChessComPlayer = ChessComPlayer(),
)

@Serializable
data class ChessComPlayer(
    val username: String = "",
    val rating: Int = 0,
    val result: String = "",
)
