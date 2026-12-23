package com.chessdiary.app.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.chessdiary.app.data.db.AppDatabase
import com.chessdiary.app.data.prefs.UserPrefs
import com.chessdiary.app.data.repo.ChessComRepository
import com.chessdiary.app.data.repo.SyncResult
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = UserPrefs(applicationContext)
        val username = prefs.getUsername()?.trim().orEmpty()
        if (username.isBlank()) return Result.success()

        val db = AppDatabase.get(applicationContext)
        val dao = db.gameDao()
        val repo = ChessComRepository()

        val isFirstSync = dao.count() == 0
        return when (val result = repo.fetchGames(username, fullSync = isFirstSync)) {
            is SyncResult.Success -> {
                dao.insertIgnore(result.games)
                prefs.setLastSync(
                    epochSeconds = System.currentTimeMillis() / 1000L,
                    message = "ok",
                )
                Result.success()
            }
            is SyncResult.UserNotFound -> {
                prefs.setLastSync(
                    epochSeconds = System.currentTimeMillis() / 1000L,
                    message = "user_not_found",
                )
                Result.failure()
            }
            is SyncResult.RetryLater -> {
                prefs.setLastSync(
                    epochSeconds = System.currentTimeMillis() / 1000L,
                    message = "retry:${result.reason}",
                )
                Result.retry()
            }
        }
    }

    companion object {
        const val UNIQUE_PERIODIC = "chess_sync_periodic"
        const val UNIQUE_ONCE = "chess_sync_once"

        fun enqueueNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_ONCE,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun ensurePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
