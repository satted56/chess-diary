package com.chessdiary.app

import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE

const val CLOCK_LOW_TIME_MS = 20_000L
const val MIN_CUSTOM_CLOCK_MINUTES = 1
const val MAX_CUSTOM_CLOCK_MINUTES = 180
const val MIN_CUSTOM_INCREMENT_SECONDS = 1
const val MAX_CUSTOM_INCREMENT_SECONDS = 300
const val DEFAULT_CLOCK_TIME_CONTROL = "10"
const val DEFAULT_CUSTOM_CLOCK_MINUTES = 10
const val DEFAULT_CLOCK_INCREMENT_OPTION = "1"
const val DEFAULT_CUSTOM_INCREMENT_SECONDS = 5

val CLOCK_TIME_CONTROLS = listOf("none", "1", "3", "5", "10", "15", "30", "custom")
val CLOCK_INCREMENT_OPTIONS = listOf("1", "2", "3", "5", "10", "custom")

/**
 * Chess-clock state for two-player timed games. Times are stored as settled base
 * values plus an optional monotonic start timestamp for the running side, so the
 * display and flag detection never depend on accumulating timer ticks.
 */
data class BoardClockState(
    val enabled: Boolean = false,
    val whiteMs: Long = 0L,
    val blackMs: Long = 0L,
    val incrementMs: Long = 0L,
    val activeSide: String? = null,
    val runningSinceMs: Long? = null,
    val paused: Boolean = false,
    val finished: Boolean = false,
    val outcome: String? = null,
    val nowMs: Long = 0L,
) {
    val running: Boolean
        get() = enabled && !paused && !finished && activeSide != null && runningSinceMs != null

    /** Remaining time for [side] at monotonic time [now]. */
    fun remainingMs(side: String, now: Long = nowMs): Long {
        if (!enabled) return 0L
        val base = if (side == SIDE_BLACK) blackMs else whiteMs
        val since = runningSinceMs
        val elapsed = if (since != null && activeSide == side) {
            (now - since).coerceAtLeast(0L)
        } else {
            0L
        }
        return (base - elapsed).coerceAtLeast(0L)
    }
}

/** Folds the currently running time into the stored base values. */
fun BoardClockState.settled(now: Long): BoardClockState {
    val side = activeSide
    val since = runningSinceMs
    if (side == null || since == null) return copy(nowMs = now)
    val elapsed = (now - since).coerceAtLeast(0L)
    val remaining = ((if (side == SIDE_BLACK) blackMs else whiteMs) - elapsed).coerceAtLeast(0L)
    return copy(
        whiteMs = if (side == SIDE_WHITE) remaining else whiteMs,
        blackMs = if (side == SIDE_BLACK) remaining else blackMs,
        runningSinceMs = null,
        nowMs = now,
    )
}

fun BoardClockState.pausedAt(now: Long): BoardClockState =
    settled(now).copy(paused = true)

fun BoardClockState.resumedAt(now: Long): BoardClockState =
    if (!enabled || finished || activeSide == null) {
        this
    } else {
        settled(now).copy(paused = false, runningSinceMs = now, nowMs = now)
    }

fun BoardClockState.stopped(now: Long, outcome: String? = this.outcome): BoardClockState =
    settled(now).copy(
        activeSide = null,
        runningSinceMs = null,
        paused = false,
        finished = true,
        outcome = outcome,
        nowMs = now,
    )

fun startBoardClock(minutes: Int, incrementSeconds: Int, now: Long): BoardClockState {
    val initialMs = minutes.coerceAtLeast(1) * 60_000L
    return BoardClockState(
        enabled = true,
        whiteMs = initialMs,
        blackMs = initialMs,
        incrementMs = incrementSeconds.coerceAtLeast(0) * 1_000L,
        activeSide = SIDE_WHITE,
        runningSinceMs = now,
        nowMs = now,
    )
}

/**
 * Stops the mover's clock, applies the increment and starts the opponent.
 * If the move ended the game, both clocks stop instead.
 */
fun BoardClockState.afterMove(
    now: Long,
    moverSide: String,
    gameContinues: Boolean,
): BoardClockState {
    if (!enabled || finished) return copy(nowMs = now)
    val settledState = settled(now)
    if (!gameContinues) return settledState.stopped(now, outcome = null)
    val moverBase = if (moverSide == SIDE_BLACK) settledState.blackMs else settledState.whiteMs
    val withIncrement = (moverBase + settledState.incrementMs).coerceAtLeast(0L)
    val nextSide = if (moverSide == SIDE_WHITE) SIDE_BLACK else SIDE_WHITE
    return settledState.copy(
        whiteMs = if (moverSide == SIDE_WHITE) withIncrement else settledState.whiteMs,
        blackMs = if (moverSide == SIDE_BLACK) withIncrement else settledState.blackMs,
        activeSide = nextSide,
        runningSinceMs = now,
        paused = false,
        finished = false,
        outcome = null,
        nowMs = now,
    )
}

/** Result when [flaggedSide] runs out of time on [board]. */
fun timeoutOutcome(flaggedSide: String, board: ChessBoard): String {
    val opponentWhite = flaggedSide == SIDE_BLACK
    return if (board.hasSufficientMaterial(opponentWhite)) {
        "${if (opponentWhite) "White" else "Black"} wins on time"
    } else {
        "Draw · insufficient material"
    }
}

fun formatClockTime(remainingMs: Long): String {
    val safe = remainingMs.coerceAtLeast(0L)
    if (safe < CLOCK_LOW_TIME_MS) {
        // Countdown display: round up to the next tenth (capped at 19.9) so the
        // clock only reaches 0:00.0 when time has actually expired.
        val tenths = ((safe + 99L) / 100L).coerceAtMost(199L)
        val seconds = tenths / 10L
        val fraction = tenths % 10L
        return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}.$fraction"
    }
    val totalSeconds = (safe + 999L) / 1_000L
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

fun isLowClockTime(remainingMs: Long): Boolean = remainingMs < CLOCK_LOW_TIME_MS

fun boardClockMinutes(timeControl: String, customMinutes: Int): Int = when (timeControl) {
    "none" -> 0
    "custom" -> customMinutes.coerceIn(MIN_CUSTOM_CLOCK_MINUTES, MAX_CUSTOM_CLOCK_MINUTES)
    else -> timeControl.toIntOrNull()?.coerceAtLeast(0) ?: 10
}

fun boardIncrementSeconds(enabled: Boolean, option: String, customSeconds: Int): Int {
    if (!enabled) return 0
    return when (option) {
        "custom" -> customSeconds.coerceIn(MIN_CUSTOM_INCREMENT_SECONDS, MAX_CUSTOM_INCREMENT_SECONDS)
        else -> option.toIntOrNull()?.coerceAtLeast(0) ?: 1
    }
}
