package com.chessdiary.app.data.db

import androidx.room.Entity

@Entity(tableName = "moves", primaryKeys = ["gameId", "ply"])
data class MoveEntity(
    val gameId: String,
    val ply: Int, // 1-based half-move number
    val moveNumber: Int,
    val side: String, // "white" or "black"
    val san: String,
    val uci: String,
    val label: String,
    val accuracy: Double,
    val winPercentBefore: Double, // mover's point of view
    val winPercentAfter: Double, // mover's point of view
    val cpBefore: Int, // mover's point of view, mate mapped to +/-100000
    val cpAfter: Int,
    val bestMove: String,
)
