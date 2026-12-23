package com.chessdiary.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class ChessDiaryColors(
    val background: Color,
    val surface: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
)

private val LightColors = ChessDiaryColors(
    background = LightBackground,
    surface = LightSurface,
    border = LightBorder,
    text = LightText,
    muted = LightMuted,
    accent = Accent,
    onAccent = Color.White,
)

private val DarkColors = ChessDiaryColors(
    background = DarkBackground,
    surface = DarkSurface,
    border = DarkBorder,
    text = DarkText,
    muted = DarkMuted,
    accent = AccentDark,
    onAccent = Color.White,
)

private val LocalChessDiaryColors = staticCompositionLocalOf { LightColors }

object ChessDiaryTheme {
    val colors: ChessDiaryColors
        @Composable get() = LocalChessDiaryColors.current
}

private val LightMaterialScheme = lightColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    secondary = Accent,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurface,
    onSurfaceVariant = LightMuted,
    outline = LightBorder,
    outlineVariant = LightBorder,
)

private val DarkMaterialScheme = darkColorScheme(
    primary = AccentDark,
    onPrimary = Color.White,
    secondary = AccentDark,
    onSecondary = Color.White,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
)

@Composable
fun ChessDiaryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val scheme = if (darkTheme) DarkMaterialScheme else LightMaterialScheme

    CompositionLocalProvider(LocalChessDiaryColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            content = content,
        )
    }
}
