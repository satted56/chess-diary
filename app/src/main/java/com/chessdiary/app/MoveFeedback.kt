package com.chessdiary.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.roundToInt

/**
 * Feedback for moves played on the interactive board: distinct sounds for move,
 * capture, check, castle and game end, plus light/stronger haptics. Everything is
 * best-effort and never throws.
 */
class MoveFeedback(context: Context) {
    private val appContext = context.applicationContext
    private val soundPool: SoundPool
    private val moveSoundId: Int
    private val captureSoundId: Int
    private val checkSoundId: Int
    private val castleSoundId: Int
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
        moveSoundId = soundPool.load(appContext, R.raw.move_tup, 1)
        captureSoundId = soundPool.load(appContext, R.raw.capture, 1)
        checkSoundId = soundPool.load(appContext, R.raw.check, 1)
        castleSoundId = soundPool.load(appContext, R.raw.castle, 1)
        gameEndSoundId = soundPool.load(appContext, R.raw.game_end, 1)
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    enum class MoveType { Normal, Capture, Check, Castle, GameEnd }

    fun onMoveMade(
        soundEnabled: Boolean = true,
        hapticsEnabled: Boolean = true,
        type: MoveType = MoveType.Normal,
    ) {
        playSound(soundEnabled, type)
        playHaptics(hapticsEnabled, type)
    }

    private fun playSound(enabled: Boolean, type: MoveType) {
        if (!enabled) return
        val (id, volume) = when (type) {
            MoveType.Normal -> moveSoundId to 0.6f
            MoveType.Capture -> captureSoundId to 0.8f
            MoveType.Check -> checkSoundId to 0.8f
            MoveType.Castle -> castleSoundId to 0.9f
            MoveType.GameEnd -> gameEndSoundId to 1.0f
        }
        runCatching { soundPool.play(id, volume, volume, 1, 0, 1f) }
    }

    private fun playHaptics(enabled: Boolean, type: MoveType) {
        if (!enabled) return
        runCatching {
            val v = vibrator ?: return@runCatching
            if (!v.hasVibrator()) return@runCatching
            when (type) {
                MoveType.Normal -> v.vibrate(VibrationEffect.createOneShot(MOVE_MS, MOVE_AMP))
                MoveType.Capture -> v.vibrate(VibrationEffect.createOneShot(CAPTURE_MS, CAPTURE_AMP))
                MoveType.Check -> v.vibrate(VibrationEffect.createOneShot(CHECK_MS, CHECK_AMP))
                MoveType.Castle -> v.vibrate(VibrationEffect.createOneShot(CASTLE_MS, CASTLE_AMP))
                MoveType.GameEnd -> v.vibrate(VibrationEffect.createOneShot(GAME_END_MS, GAME_END_AMP))
            }
        }
    }

    fun release() {
        runCatching { soundPool.release() }
    }

    private companion object {
        const val MOVE_MS = 10L
        const val MOVE_AMP = 35
        const val CAPTURE_MS = 20L
        const val CAPTURE_AMP = 80
        const val CHECK_MS = 25L
        const val CHECK_AMP = 120
        const val CASTLE_MS = 30L
        const val CASTLE_AMP = 100
        const val GAME_END_MS = 60L
        const val GAME_END_AMP = 150
    }
}
