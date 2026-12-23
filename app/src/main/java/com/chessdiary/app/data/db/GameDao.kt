package com.chessdiary.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(games: List<GameEntity>)

    @Query("SELECT * FROM games ORDER BY endTime DESC")
    fun observeAll(): Flow<List<GameEntity>>

    @Query("SELECT COUNT(*) FROM games")
    suspend fun count(): Int

    @Query("SELECT * FROM games WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): GameEntity?

    @Query("SELECT * FROM games ORDER BY endTime DESC LIMIT 1")
    fun observeLatest(): Flow<GameEntity?>

    @Query(
        "UPDATE games SET analysisStatus = 'ANALYZING', analysisProgress = 0, " +
            "analysisTotal = :total, whiteAccuracy = NULL, blackAccuracy = NULL, " +
            "whiteEstRating = NULL, blackEstRating = NULL WHERE id = :id"
    )
    suspend fun markAnalyzing(id: String, total: Int)

    @Query(
        "UPDATE games SET analysisStatus = 'ANALYZING', analysisProgress = 0, " +
            "analysisTotal = 0 WHERE id = :id"
    )
    suspend fun markStarting(id: String)

    @Query("UPDATE games SET analysisProgress = :progress, analysisTotal = :total WHERE id = :id")
    suspend fun updateProgress(id: String, progress: Int, total: Int)

    @Query(
        "UPDATE games SET analysisStatus = 'DONE', analysisProgress = :total, " +
            "analysisTotal = :total, whiteAccuracy = :whiteAccuracy, " +
            "blackAccuracy = :blackAccuracy, whiteEstRating = :whiteEstRating, " +
            "blackEstRating = :blackEstRating WHERE id = :id"
    )
    suspend fun markDone(
        id: String,
        total: Int,
        whiteAccuracy: Double,
        blackAccuracy: Double,
        whiteEstRating: Int,
        blackEstRating: Int,
    )

    @Query(
        "UPDATE games SET analysisStatus = 'FAILED', analysisProgress = 0, " +
            "analysisTotal = 0, whiteAccuracy = NULL, blackAccuracy = NULL, " +
            "whiteEstRating = NULL, blackEstRating = NULL WHERE id = :id"
    )
    suspend fun markFailed(id: String)

    @Query(
        "UPDATE games SET analysisStatus = 'NOT_ANALYZED', analysisProgress = 0, " +
            "analysisTotal = 0, whiteAccuracy = NULL, blackAccuracy = NULL, " +
            "whiteEstRating = NULL, blackEstRating = NULL WHERE id = :id"
    )
    suspend fun resetAnalysis(id: String)

    @Query("SELECT id FROM games WHERE analysisStatus = 'ANALYZING'")
    suspend fun getAnalyzingIds(): List<String>

    @Query(
        "UPDATE games SET analysisStatus = 'NOT_ANALYZED', analysisProgress = 0, analysisTotal = 0 " +
            "WHERE analysisStatus = 'ANALYZING'"
    )
    suspend fun resetAllAnalyzing()

    @Query(
        "UPDATE games SET analysisStatus = 'NOT_ANALYZED' " +
            "WHERE analysisStatus NOT IN ('ANALYZING', 'DONE', 'FAILED')"
    )
    suspend fun normalizeLegacyStatuses()
}
