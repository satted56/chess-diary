package com.chessdiary.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tiny feedback helper for moves played on the interactive board: a soft wooden
 * "tup" and a slight vibration. Everything is best-effort and never throws.
 */
class MoveFeedback(context: Context) {
    private val appContext = context.applicationContext
    private val soundPool: SoundPool
    private val moveSoundId: Int
    private val vibrator: Vibrator?

    init {
        soundPool = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        moveSoundId = soundPool.load(appContext, R.raw.move_tup, 1)
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun onMoveMade(soundEnabled: Boolean = true, hapticsEnabled: Boolean = true) {
        if (soundEnabled) {
            runCatching { soundPool.play(moveSoundId, 0.6f, 0.6f, 1, 0, 1f) }
        }
        if (hapticsEnabled) {
            runCatching {
                val v = vibrator ?: return@runCatching
                if (!v.hasVibrator()) return@runCatching
                v.vibrate(VibrationEffect.createOneShot(MOVE_VIBRATION_MS, MOVE_VIBRATION_AMPLITUDE))
            }
        }
    }

    fun release() {
        runCatching { soundPool.release() }
    }

    private companion object {
        // A gentle hint rather than a noticeable buzz: short and low amplitude.
        const val MOVE_VIBRATION_MS = 10L
        const val MOVE_VIBRATION_AMPLITUDE = 35
    }
}
