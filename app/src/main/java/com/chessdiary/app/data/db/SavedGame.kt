package com.chessdiary.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_games")
data class SavedGameEntity(
    @PrimaryKey val id: String,
    val title: String,
    val whiteName: String,
    val blackName: String,
    val result: String,
    val source: String,
    val playedAt: Long,
    val savedAt: Long,
    val perspective: String,
    val whiteAccuracy: Double?,
    val blackAccuracy: Double?,
    val pgn: String,
    val analysisJson: String,
)

@Dao
interface SavedGameDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(game: SavedGameEntity)

    @Query("SELECT * FROM saved_games ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<SavedGameEntity>>

    @Query("SELECT * FROM saved_games WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<SavedGameEntity?>

    @Query("SELECT * FROM saved_games WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SavedGameEntity?

    @Query("DELETE FROM saved_games WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM saved_games")
    suspend fun count(): Int

    @Query("SELECT id FROM saved_games ORDER BY savedAt ASC, id ASC LIMIT :limit")
    suspend fun oldestIds(limit: Int): List<String>

    @Query("DELETE FROM saved_games WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Database(entities = [SavedGameEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun savedGameDao(): SavedGameDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chess_diary_native.db",
                ).build().also { instance = it }
            }
    }
}
