package com.chessdiary.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.ChessMove
import kotlin.math.abs

/**
 * Feedback for moves played on the interactive board: distinct sounds for self /
 * opponent moves, capture, check, castle, promotion and game end, plus
 * light/stronger haptics. Everything is best-effort and never throws.
 */
class MoveFeedback(context: Context) {
    private val appContext = context.applicationContext
    private val soundPool: SoundPool
    private val moveSelfSoundId: Int
    private val moveOpponentSoundId: Int
    private val captureSoundId: Int
    private val checkSoundId: Int
    private val castleSoundId: Int
    private val promoteSoundId: Int
    private val gameEndSoundId: Int
    private val vibrator: Vibrator?

    init {
        soundPool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        moveSelfSoundId = soundPool.load(appContext, R.raw.move_self, 1)
        moveOpponentSoundId = soundPool.load(appContext, R.raw.move_opponent, 1)
        captureSoundId = soundPool.load(appContext, R.raw.capture, 1)
        checkSoundId = soundPool.load(appContext, R.raw.move_check, 1)
        castleSoundId = soundPool.load(appContext, R.raw.castle, 1)
        promoteSoundId = soundPool.load(appContext, R.raw.promote, 1)
        gameEndSoundId = soundPool.load(appContext, R.raw.game_end, 1)
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    enum class MoveType {
        NormalSelf,
        NormalOpponent,
        Capture,
        Check,
        Castle,
        Promotion,
        GameEnd,
    }

    fun onMoveMade(
        soundEnabled: Boolean = true,
        hapticsEnabled: Boolean = true,
        type: MoveType = MoveType.NormalSelf,
    ) {
        playSound(soundEnabled, type)
        playHaptics(hapticsEnabled, type)
    }

    private fun playSound(enabled: Boolean, type: MoveType) {
        if (!enabled) return
        val (id, volume) = when (type) {
            MoveType.NormalSelf -> moveSelfSoundId to 0.8f
            MoveType.NormalOpponent -> moveOpponentSoundId to 0.8f
            MoveType.Capture -> captureSoundId to 0.85f
            MoveType.Check -> checkSoundId to 0.9f
            MoveType.Castle -> castleSoundId to 0.9f
            MoveType.Promotion -> promoteSoundId to 0.9f
            MoveType.GameEnd -> gameEndSoundId to 1.0f
        }
        runCatching { soundPool.play(id, volume, volume, 1, 0, 1f) }
    }

    private fun playHaptics(enabled: Boolean, type: MoveType) {
        if (!enabled) return
        runCatching {
            val v = vibrator ?: return@runCatching
            if (!v.hasVibrator()) return@runCatching
            val (durationMs, amplitude) = when (type) {
                MoveType.NormalSelf, MoveType.NormalOpponent -> MOVE_MS to MOVE_AMP
                MoveType.Capture -> CAPTURE_MS to CAPTURE_AMP
                MoveType.Check -> CHECK_MS to CHECK_AMP
                MoveType.Castle -> CASTLE_MS to CASTLE_AMP
                MoveType.Promotion -> PROMOTION_MS to PROMOTION_AMP
                MoveType.GameEnd -> GAME_END_MS to GAME_END_AMP
            }
            v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        }
    }

    fun release() {
        runCatching { soundPool.release() }
    }

    companion object {
        /** Chooses the feedback sound/haptic for a played move. */
        fun typeForMove(
            before: ChessBoard,
            move: ChessMove,
            after: ChessBoard,
            terminal: Boolean,
            isSelfMove: Boolean,
        ): MoveType {
            return when {
                terminal -> MoveType.GameEnd
                move.promotion != null -> MoveType.Promotion
                isCastle(before, move) -> MoveType.Castle
                after.isInCheck() -> MoveType.Check
                isCapture(before, move) -> MoveType.Capture
                isSelfMove -> MoveType.NormalSelf
                else -> MoveType.NormalOpponent
            }
        }

        private fun isCapture(before: ChessBoard, move: ChessMove): Boolean =
            before.pieceAt(move.to) != '.' || move.isEnPassant

        private fun isCastle(before: ChessBoard, move: ChessMove): Boolean =
            before.pieceAt(move.from).uppercaseChar() == 'K' &&
                abs((move.to % 8) - (move.from % 8)) == 2

        private const val MOVE_MS = 10L
        const val MOVE_AMP = 35
        const val CAPTURE_MS = 20L
        const val CAPTURE_AMP = 80
        const val CHECK_MS = 25L
        const val CHECK_AMP = 120
        const val CASTLE_MS = 30L
        const val CASTLE_AMP = 100
        const val PROMOTION_MS = 25L
        const val PROMOTION_AMP = 95
        const val GAME_END_MS = 60L
        const val GAME_END_AMP = 150
    }
}
