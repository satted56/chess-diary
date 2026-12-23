package com.chessdiary.app.analysis

import android.content.Context
import androidx.room.withTransaction
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.chessdiary.app.data.db.AnalysisStatus
import com.chessdiary.app.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

object AnalysisScheduler {
    const val ANALYSIS_TAG = "chess_analysis"
    private const val WORK_NAME_PREFIX = "chess_analysis_"
    private const val TAG_GAME_PREFIX = "game:"
    private const val TAG_QUEUED_AT_PREFIX = "queued_at:"
    const val KEY_GAME_ID = "game_id"
    const val KEY_QUEUED_AT = "queued_at"

    private val ACTIVE_STATES = setOf(
        WorkInfo.State.ENQUEUED,
        WorkInfo.State.RUNNING,
        WorkInfo.State.BLOCKED,
    )

    private val schedulerMutex = Mutex()
    private val sequence = AtomicLong(0L)

    fun uniqueWorkName(gameId: String): String = WORK_NAME_PREFIX + gameId
    fun gameTag(gameId: String): String = TAG_GAME_PREFIX + gameId
    private fun queuedAtTag(value: Long): String = TAG_QUEUED_AT_PREFIX + value

    fun gameIdFrom(info: WorkInfo): String? =
        info.tags.firstOrNull { it.startsWith(TAG_GAME_PREFIX) }?.removePrefix(TAG_GAME_PREFIX)

    fun queuedAtFrom(info: WorkInfo): Long =
        info.tags.firstOrNull { it.startsWith(TAG_QUEUED_AT_PREFIX) }
            ?.removePrefix(TAG_QUEUED_AT_PREFIX)
            ?.toLongOrNull() ?: Long.MAX_VALUE

    fun orderedActiveWork(infos: List<WorkInfo>): List<WorkInfo> =
        infos.filter { it.state in ACTIVE_STATES }
            .sortedWith(compareBy<WorkInfo> { queuedAtFrom(it) }.thenBy { it.id.toString() })

    private fun nextSequence(): Long {
        while (true) {
            val now = System.currentTimeMillis()
            val prev = sequence.get()
            val next = if (now > prev) now else prev + 1
            if (sequence.compareAndSet(prev, next)) return next
        }
    }

    suspend fun enqueue(context: Context, gameId: String) = withContext(Dispatchers.IO) {
        schedulerMutex.withLock {
            val appContext = context.applicationContext
            val workManager = WorkManager.getInstance(appContext)
            val db = AppDatabase.get(appContext)

            val existingForGame = runCatching {
                workManager.getWorkInfosForUniqueWork(uniqueWorkName(gameId)).get()
            }.getOrDefault(emptyList())
            if (existingForGame.any { it.state in ACTIVE_STATES }) return@withLock

            val allActive = runCatching {
                workManager.getWorkInfosByTag(ANALYSIS_TAG).get()
            }.getOrDefault(emptyList()).filter { it.state in ACTIVE_STATES }
            val isFirst = allActive.isEmpty()
            val seq = nextSequence()

            val game = db.gameDao().getById(gameId) ?: return@withLock
            if (game.analysisStatus == AnalysisStatus.DONE) return@withLock

            if (isFirst) {
                db.withTransaction {
                    db.moveDao().deleteForGame(gameId)
                    db.gameDao().markStarting(gameId)
                }
            }

            val request = OneTimeWorkRequestBuilder<AnalysisWorker>()
                .setInputData(
                    workDataOf(
                        KEY_GAME_ID to gameId,
                        KEY_QUEUED_AT to seq,
                    )
                )
                .addTag(ANALYSIS_TAG)
                .addTag(gameTag(gameId))
                .addTag(queuedAtTag(seq))
                .build()

            try {
                workManager.enqueueUniqueWork(
                    uniqueWorkName(gameId),
                    ExistingWorkPolicy.KEEP,
                    request,
                ).result.get()
            } catch (t: Throwable) {
                if (isFirst) {
                    db.withTransaction {
                        db.moveDao().deleteForGame(gameId)
                        db.gameDao().markFailed(gameId)
                    }
                }
                throw t
            }
        }
    }

    suspend fun cancel(context: Context, gameId: String) = withContext(Dispatchers.IO) {
        schedulerMutex.withLock {
            val appContext = context.applicationContext
            val workManager = WorkManager.getInstance(appContext)
            runCatching {
                workManager.cancelUniqueWork(uniqueWorkName(gameId)).result.get()
            }
            // Give a cancelled worker a moment to finish its cleanup before we reset the row.
            val deadline = System.currentTimeMillis() + 3_000L
            while (System.currentTimeMillis() < deadline) {
                val infos = runCatching {
                    workManager.getWorkInfosForUniqueWork(uniqueWorkName(gameId)).get()
                }.getOrDefault(emptyList())
                if (infos.none { it.state in ACTIVE_STATES }) break
                Thread.sleep(50L)
            }
            val db = AppDatabase.get(appContext)
            db.withTransaction {
                db.moveDao().deleteForGame(gameId)
                db.gameDao().resetAnalysis(gameId)
            }
        }
    }

    suspend fun awaitTurn(context: Context, workId: UUID, myQueuedAt: Long) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        while (currentCoroutineContext().isActive) {
            val infos = withContext(Dispatchers.IO) {
                runCatching { workManager.getWorkInfosByTag(ANALYSIS_TAG).get() }
                    .getOrDefault(emptyList())
            }
            val hasEarlier = infos.any { info ->
                info.id != workId &&
                    info.state in ACTIVE_STATES &&
                    queuedAtFrom(info) < myQueuedAt
            }
            if (!hasEarlier) return
            delay(200L)
        }
    }

    suspend fun resetStuckAnalyzing(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val db = AppDatabase.get(appContext)
        val workManager = WorkManager.getInstance(appContext)
        val activeGameIds = runCatching {
            workManager.getWorkInfosByTag(ANALYSIS_TAG).get()
        }.getOrDefault(emptyList())
            .filter { it.state in ACTIVE_STATES }
            .mapNotNull(::gameIdFrom)
            .toSet()
        db.withTransaction {
            val analyzingIds = db.gameDao().getAnalyzingIds()
            for (id in analyzingIds) {
                if (id !in activeGameIds) {
                    db.moveDao().deleteForGame(id)
                    db.gameDao().resetAnalysis(id)
                }
            }
            db.gameDao().normalizeLegacyStatuses()
        }
    }
}
