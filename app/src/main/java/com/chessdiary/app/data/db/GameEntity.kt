package com.chessdiary.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "games")
data class GameEntity(
    @PrimaryKey val id: String, // chess.com game "url" field
    val whiteName: String,
    val blackName: String,
    val whiteRating: Int,
    val blackRating: Int,
    val whiteResult: String,
    val blackResult: String,
    val userColor: String, // "white" or "black"
    val pgn: String,
    val endTime: Long, // epoch seconds
    val timeClass: String,
    val opening: String?,
    val analysisStatus: String = AnalysisStatus.NOT_ANALYZED,
    @ColumnInfo(defaultValue = "0") val analysisProgress: Int = 0,
    @ColumnInfo(defaultValue = "0") val analysisTotal: Int = 0,
    val whiteAccuracy: Double? = null,
    val blackAccuracy: Double? = null,
    val whiteEstRating: Int? = null,
    val blackEstRating: Int? = null,
)
