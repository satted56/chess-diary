package com.chessdiary.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MoveDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(moves: List<MoveEntity>)

    @Query("DELETE FROM moves WHERE gameId = :gameId")
    suspend fun deleteForGame(gameId: String)

    @Query("SELECT * FROM moves WHERE gameId = :gameId ORDER BY ply ASC")
    fun observeForGame(gameId: String): Flow<List<MoveEntity>>

    @Query("SELECT * FROM moves WHERE gameId = :gameId ORDER BY ply ASC")
    suspend fun getForGame(gameId: String): List<MoveEntity>
}
