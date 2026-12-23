package com.chessdiary.app.ui.components

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

fun formatPct(value: Double?, decimals: Int = 1): String {
    if (value == null) return "—"
    return String.format(Locale.US, "%.${decimals}f%%", value)
}

fun formatOneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

fun formatRoundedPct(value: Double): String = "${value.roundToInt()}%"

fun formatSignedEvalWin(drop: Double): String = "−${formatOneDecimal(abs(drop))}%"

fun formatElo(elo: Int?): String = if (elo == null) "—" else String.format(Locale.US, "%,d", elo)

fun displayResult(raw: String): String = when (raw) {
    "1-0" -> "1–0"
    "0-1" -> "0–1"
    "1/2-1/2" -> "½–½"
    else -> "Unfinished"
}

fun sourceLabel(source: String): String = when (source.lowercase(Locale.US)) {
    "chess.com" -> "chess.com"
    "pgn" -> "Pasted PGN"
    "board" -> "Board"
    else -> source
}

fun formatDateMillis(millis: Long): String {
    if (millis <= 0L) return ""
    return DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(millis))
}

fun formatDateSeconds(seconds: Long): String {
    if (seconds <= 0L) return ""
    return DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochSecond(seconds))
}

fun formatTimeClass(timeClass: String): String = when (timeClass.lowercase(Locale.US)) {
    "" -> ""
    "bullet" -> "Bullet"
    "blitz" -> "Blitz"
    "rapid" -> "Rapid"
    "daily" -> "Daily"
    else -> timeClass.replaceFirstChar { it.uppercase() }
}

fun formatSide(side: String): String = if (side.equals("black", ignoreCase = true)) "Black" else "White"
