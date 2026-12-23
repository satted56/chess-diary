package com.chessdiary.app.analysis

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.chessdiary.app.ChessDiaryApp
import com.chessdiary.app.R
import com.chessdiary.app.data.db.AppDatabase
import com.chessdiary.app.data.db.MoveEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class AnalysisWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val gameId = inputData.getString(AnalysisScheduler.KEY_GAME_ID) ?: return Result.failure()
        val queuedAt = inputData.getLong(AnalysisScheduler.KEY_QUEUED_AT, 0L)
        val app = applicationContext as ChessDiaryApp
        val db = AppDatabase.get(app)
        val dao = db.gameDao()
        val moveDao = db.moveDao()
        val engine = app.engine

        try {
            // Start the foreground service immediately while the app is in the foreground;
            // queued games wait for their turn below without starting another search.
            setForeground(createForegroundInfo(gameId))
            currentCoroutineContext().ensureActive()

            AnalysisScheduler.awaitTurn(app, id, queuedAt)
            currentCoroutineContext().ensureActive()

            val game = dao.getById(gameId) ?: return Result.success()
            val parsed = PgnParser.parse(game.pgn)
            if (parsed.moves.isEmpty()) throw IllegalStateException("Game has no moves")

            val total = parsed.moves.size
            db.withTransaction {
                moveDao.deleteForGame(gameId)
                dao.markAnalyzing(gameId, total)
            }

            engine.start()
            var evalBefore = AnalysisMath.terminalEval(parsed.initialBoard)
                ?: engine.evaluate(parsed.initialBoard.toFen(), depth = DEPTH, sendNewGame = true)

            val analyzed = ArrayList<MoveEntity>(total)
            for (move in parsed.moves) {
                currentCoroutineContext().ensureActive()
                val evalAfter = AnalysisMath.terminalEval(move.boardAfter)
                    ?: engine.evaluate(move.boardAfter.toFen(), depth = DEPTH)
                analyzed.add(AnalysisMath.analyzeMove(gameId, move, evalBefore, evalAfter))
                dao.updateProgress(gameId, move.ply, total)
                try {
                    setProgress(
                        workDataOf(
                            AnalysisScheduler.KEY_GAME_ID to gameId,
                            "current" to move.ply,
                            "total" to total,
                        )
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Work progress metadata is best-effort; Room holds the authoritative progress.
                }
                evalBefore = evalAfter
            }

            val whiteAccuracy = AnalysisMath.averageAccuracy(analyzed, "white")
            val blackAccuracy = AnalysisMath.averageAccuracy(analyzed, "black")
            val whiteEst = AnalysisMath.estimateRating(game.whiteRating, whiteAccuracy)
            val blackEst = AnalysisMath.estimateRating(game.blackRating, blackAccuracy)

            db.withTransaction {
                moveDao.deleteForGame(gameId)
                moveDao.insertAll(analyzed)
                dao.markDone(
                    id = gameId,
                    total = total,
                    whiteAccuracy = whiteAccuracy,
                    blackAccuracy = blackAccuracy,
                    whiteEstRating = whiteEst,
                    blackEstRating = blackEst,
                )
            }
            return Result.success()
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                runCatching {
                    db.withTransaction {
                        moveDao.deleteForGame(gameId)
                        dao.resetAnalysis(gameId)
                    }
                }
            }
            throw ce
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                runCatching {
                    db.withTransaction {
                        moveDao.deleteForGame(gameId)
                        dao.markFailed(gameId)
                    }
                }
            }
            return Result.failure()
        } finally {
            withContext(NonCancellable) {
                runCatching { engine.closeGracefully() }
            }
        }
    }

    private fun createForegroundInfo(gameId: String): ForegroundInfo {
        val context = applicationContext
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Game analysis",
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(channel)
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pendingIntent = if (launchIntent != null) {
            PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else null
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Chess Diary")
            .setContentText("Analyzing your game")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply { if (pendingIntent != null) setContentIntent(pendingIntent) }
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId(gameId), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId(gameId), notification)
        }
    }

    companion object {
        const val DEPTH = 12
        private const val CHANNEL_ID = "game_analysis"
        private const val NOTIFICATION_ID = 1001

        private fun notificationId(gameId: String): Int {
            val offset = (gameId.hashCode() and 0x7fffffff) % 50_000
            return NOTIFICATION_ID + offset
        }
    }
}
