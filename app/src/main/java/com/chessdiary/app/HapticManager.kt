package com.chessdiary.app

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

/**
 * Pixel-style haptics for the analysis loading screen.
 *
 * All vibration work happens on a background coroutine scope, so the Stockfish
 * analysis and the UI thread are never blocked. Patterns are soft, crisp ticks -
 * never a continuous buzz.
 *
 * Preferred path (API 30+): [VibrationEffect.Composition] with primitives.
 * API 31+ additionally checks [Vibrator.areAllPrimitivesSupported].
 * Fallbacks: predefined effects (API 29+), then very short one-shots (API 26+).
 */
class HapticManager(
    context: Context,
    private val isInAppEnabled: () -> Boolean,
    private val vibrationScale: () -> Float = { 1f },
) {
    private val appContext = context.applicationContext

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
            ?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var heartbeatJob: Job? = null
    private var lastProgressBucket = -1

    @Volatile
    private var analysisActive = false

    @Volatile
    private var paused = false

    // ------------------------------------------------------------ lifecycle

    /** Starts the heartbeat for a fresh analysis run. */
    fun startAnalysis() {
        analysisActive = true
        paused = false
        lastProgressBucket = -1
        restartHeartbeat(waitFirst = false)
    }

    /**
     * Called whenever the analyser reports progress. A firmer tick fires at every
     * [PROGRESS_STEP_PERCENT] of the moves, replacing the heartbeat tick at that
     * moment (the heartbeat is rescheduled afterwards so they never overlap).
     */
    fun onProgress(current: Int, total: Int) {
        if (!analysisActive || paused || total <= 0) return
        val bucket = ((current * 100) / total) / PROGRESS_STEP_PERCENT
        if (bucket <= 0 || bucket <= lastProgressBucket) return
        lastProgressBucket = bucket
        heartbeatJob?.cancel()
        heartbeatJob = null
        scope.launch {
            mutex.withLock {
                if (analysisActive && canVibrate()) playProgressTick()
            }
            restartHeartbeat(waitFirst = true)
        }
    }

    /** Short rising pulse followed by one firm click. */
    fun analysisFinished() {
        analysisActive = false
        stopHeartbeat()
        scope.launch {
            mutex.withLock {
                if (!paused && canVibrate()) playSuccess()
            }
        }
    }

    /** Two distinct heavier clicks. */
    fun analysisFailed() {
        analysisActive = false
        stopHeartbeat()
        scope.launch {
            mutex.withLock {
                if (!paused && canVibrate()) playError()
            }
        }
    }

    /** Silent stop for cancellation (also used when the app leaves foreground). */
    fun analysisStopped() {
        analysisActive = false
        paused = false
        stopHeartbeat()
        cancelVibration()
    }

    /** Stops all haptics while the app is in the background. */
    fun pause() {
        paused = true
        stopHeartbeat()
        cancelVibration()
    }

    /** Resumes the heartbeat if an analysis is still running. */
    fun resume() {
        if (!paused) return
        paused = false
        if (analysisActive) restartHeartbeat(waitFirst = true)
    }

    /** Plays a single soft tick, e.g. when the user enables haptics. */
    fun preview() {
        scope.launch {
            mutex.withLock {
                if (canVibrate()) playProgressTick()
            }
        }
    }

    /** Crisp Pixel-style tick for each discrete slider step. */
    fun sliderTick() {
        scope.launch {
            mutex.withLock {
                if (canVibrate()) playSliderTick()
            }
        }
    }

    /** Softer Pixel tick for secondary sliders such as sound and vibration. */
    fun softSliderTick() {
        scope.launch {
            mutex.withLock {
                if (canVibrate()) playSoftSliderTick()
            }
        }
    }

    /**
     * Pixel-style Elo slider step tick. Uses the native View haptic constants so the
     * system touch-feedback setting is respected: SEGMENT_FREQUENT_TICK on Android 14+,
     * CLOCK_TICK below that; the min/max endpoints get a slightly stronger CONFIRM click.
     */
    fun eloSliderStep(view: View, atBoundary: Boolean) {
        if (!canVibrate()) return
        val constant = if (atBoundary) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        }
        runCatching { view.performHapticFeedback(constant) }
    }

    fun release() {
        analysisActive = false
        stopHeartbeat()
        runCatching { vibrator?.cancel() }
        scope.cancel()
    }

    // -------------------------------------------------------------- helpers

    private fun restartHeartbeat(waitFirst: Boolean) {
        heartbeatJob?.cancel()
        if (!analysisActive || paused) return
        heartbeatJob = scope.launch {
            if (waitFirst) delay(HEARTBEAT_INTERVAL_MS)
            while (isActive) {
                mutex.withLock {
                    if (canVibrate()) playHeartbeat()
                }
                delay(HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private fun cancelVibration() {
        val v = vibrator ?: return
        scope.launch { runCatching { v.cancel() } }
    }

    /**
     * In-app toggle AND the system touch-feedback setting must both be on.
     * Devices without a vibrator are handled by [Vibrator.hasVibrator].
     */
    private fun canVibrate(): Boolean {
        if (paused) return false
        val v = vibrator ?: return false
        if (!v.hasVibrator()) return false
        if (!isInAppEnabled()) return false
        if (vibrationScale().coerceIn(0f, 1f) <= 0f) return false
        if (!systemTouchFeedbackEnabled()) return false
        return true
    }

    private fun systemTouchFeedbackEnabled(): Boolean = runCatching {
        Settings.System.getInt(
            appContext.contentResolver,
            Settings.System.HAPTIC_FEEDBACK_ENABLED,
            1,
        ) != 0
    }.getOrDefault(true)

    // ------------------------------------------------------------- patterns

    private data class PrimitiveStep(val primitive: Int, val amplitude: Int, val delayMs: Int)

    private suspend fun playHeartbeat() {
        val firstPrimitive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        } else {
            VibrationEffect.Composition.PRIMITIVE_TICK
        }
        val effect = compositionOrNull(
            PrimitiveStep(firstPrimitive, HEARTBEAT_FIRST_AMPLITUDE, 0),
            PrimitiveStep(VibrationEffect.Composition.PRIMITIVE_TICK, HEARTBEAT_SECOND_AMPLITUDE, HEARTBEAT_TICK_GAP_MS),
        )
        if (effect != null) {
            vibrate(effect)
            return
        }
        fallbackTick(HEARTBEAT_FIRST_AMPLITUDE)
        delay(HEARTBEAT_TICK_GAP_MS.toLong())
        fallbackTick(HEARTBEAT_SECOND_AMPLITUDE)
    }

    private suspend fun playProgressTick() {
        val effect = compositionOrNull(
            PrimitiveStep(VibrationEffect.Composition.PRIMITIVE_TICK, PROGRESS_TICK_AMPLITUDE, 0),
        )
        if (effect != null) {
            vibrate(effect)
            return
        }
        fallbackTick(PROGRESS_TICK_AMPLITUDE, FALLBACK_CLICK_MS)
    }

    private suspend fun playSliderTick() {
        val effect = compositionOrNull(
            PrimitiveStep(VibrationEffect.Composition.PRIMITIVE_TICK, SLIDER_TICK_AMPLITUDE, 0),
        )
        if (effect != null) {
            vibrate(effect)
            return
        }
        fallbackTick(SLIDER_TICK_AMPLITUDE, FALLBACK_TICK_MS)
    }

    private suspend fun playSoftSliderTick() {
        val primitive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        } else {
            VibrationEffect.Composition.PRIMITIVE_TICK
        }
        val effect = compositionOrNull(
            PrimitiveStep(primitive, SOFT_SLIDER_TICK_AMPLITUDE, 0),
        )
        if (effect != null) {
            vibrate(effect)
            return
        }
        fallbackTick(SOFT_SLIDER_TICK_AMPLITUDE, FALLBACK_TICK_MS)
    }

    private suspend fun playSuccess() {
        val effect = compositionOrNull(
            PrimitiveStep(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, SUCCESS_RISE_AMPLITUDE, 0),
            PrimitiveStep(VibrationEffect.Composition.PRIMITIVE_CLICK, SUCCESS_CLICK_AMPLITUDE, SUCCESS_GAP_MS.toInt()),
        )
        if (effect != null) {
            vibrate(effect)
            return
        }
        fallbackTick(SUCCESS_RISE_AMPLITUDE)
        delay(SUCCESS_GAP_MS.toLong())
        fallbackTick(SUCCESS_CLICK_AMPLITUDE, FALLBACK_CLICK_MS)
    }

    private suspend fun playError() {
        val effect = compositionOrNull(
            PrimitiveStep(VibrationEffect.Composition.PRIMITIVE_CLICK, ERROR_FIRST_AMPLITUDE, 0),
            PrimitiveStep(VibrationEffect.Composition.PRIMITIVE_CLICK, ERROR_SECOND_AMPLITUDE, ERROR_GAP_MS.toInt()),
        )
        if (effect != null) {
            vibrate(effect)
            return
        }
        fallbackTick(ERROR_FIRST_AMPLITUDE, FALLBACK_CLICK_MS)
        delay(ERROR_GAP_MS.toLong())
        fallbackTick(ERROR_SECOND_AMPLITUDE, FALLBACK_CLICK_MS)
    }

    /**
     * Builds a primitive composition when the platform and the device support it.
     * Returns null on API < 30 or when any primitive is unsupported.
     */
    private fun compositionOrNull(vararg steps: PrimitiveStep): VibrationEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val v = vibrator ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val ids = steps.map { it.primitive }.toIntArray()
            if (!v.areAllPrimitivesSupported(*ids)) return null
        }
        return runCatching {
            val scale = vibrationScale().coerceIn(0f, 1f)
            val composition = VibrationEffect.startComposition()
            steps.forEach {
                val scaled = (it.amplitude * scale).roundToInt().coerceIn(1, 255)
                composition.addPrimitive(
                    it.primitive,
                    (scaled / 255f).coerceIn(0f, 1f),
                    it.delayMs,
                )
            }
            composition.compose()
        }.getOrNull()
    }

    /** Predefined tick on API 29+, otherwise a very short one-shot pulse. */
    private fun fallbackTick(amplitude: Int, durationMs: Long = FALLBACK_TICK_MS) {
        val scale = vibrationScale().coerceIn(0f, 1f)
        val scaled = (amplitude * scale).roundToInt().coerceIn(1, 255)
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && scale >= 1f) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        } else {
            VibrationEffect.createOneShot(durationMs, scaled)
        }
        vibrate(effect)
    }

    private fun vibrate(effect: VibrationEffect) {
        runCatching { vibrator?.vibrate(effect) }
    }

    companion object {
        // --- heartbeat (while analysing) ---
        const val HEARTBEAT_INTERVAL_MS = 600L
        const val HEARTBEAT_TICK_GAP_MS = 100
        const val HEARTBEAT_FIRST_AMPLITUDE = 30
        const val HEARTBEAT_SECOND_AMPLITUDE = 55

        // --- progress ---
        const val PROGRESS_STEP_PERCENT = 10
        const val PROGRESS_TICK_AMPLITUDE = 90

        // --- slider ---
        const val SLIDER_TICK_AMPLITUDE = 70
        const val SOFT_SLIDER_TICK_AMPLITUDE = 35

        // --- finished ---
        const val SUCCESS_RISE_AMPLITUDE = 70
        const val SUCCESS_CLICK_AMPLITUDE = 130
        const val SUCCESS_GAP_MS = 70L

        // --- error ---
        const val ERROR_FIRST_AMPLITUDE = 140
        const val ERROR_SECOND_AMPLITUDE = 190
        const val ERROR_GAP_MS = 90L

        // --- fallbacks (API 26-29) ---
        const val FALLBACK_TICK_MS = 8L
        const val FALLBACK_CLICK_MS = 14L
    }
}
