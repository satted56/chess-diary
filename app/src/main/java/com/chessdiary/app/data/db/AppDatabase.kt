package com.chessdiary.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [GameEntity::class, MoveEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameDao(): GameDao
    abstract fun moveDao(): MoveDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE games ADD COLUMN analysisProgress INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE games ADD COLUMN analysisTotal INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE games SET analysisStatus = 'NOT_ANALYZED' " +
                        "WHERE analysisStatus NOT IN ('ANALYZING', 'DONE', 'FAILED')"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS moves (
                        gameId TEXT NOT NULL,
                        ply INTEGER NOT NULL,
                        moveNumber INTEGER NOT NULL,
                        side TEXT NOT NULL,
                        san TEXT NOT NULL,
                        uci TEXT NOT NULL,
                        label TEXT NOT NULL,
                        accuracy REAL NOT NULL,
                        winPercentBefore REAL NOT NULL,
                        winPercentAfter REAL NOT NULL,
                        cpBefore INTEGER NOT NULL,
                        cpAfter INTEGER NOT NULL,
                        bestMove TEXT NOT NULL,
                        PRIMARY KEY(gameId, ply)
                    )
                    """.trimIndent()
                )
            }
        }

        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chess_diary.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
