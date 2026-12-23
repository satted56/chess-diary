package com.chessdiary.app.data

data class LastGame(
    val opponent: String,
    val result: String,
    val timeControl: String,
    val playedAt: String,
    val movesSummary: String,
)

data class ArchiveGame(
    val id: String,
    val opponent: String,
    val result: String,
    val accuracy: String,
    val date: String,
    val timeControl: String,
)

data class PlayerAccuracy(
    val name: String,
    val accuracy: Int,
    val estimatedRating: Int,
)

data class MoveTypeStat(
    val label: String,
    val white: Int,
    val black: Int,
)

// Sync UI state
enum class SyncStatus { IDLE, SYNCING, ERROR, NOT_FOUND, UP_TO_DATE }

data class SyncUiState(
    val status: SyncStatus = SyncStatus.IDLE,
    val message: String? = null,
)
