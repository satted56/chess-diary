package com.chessdiary.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.chessdiary.app.analysis.MoveLabel

@Immutable
data class ChessDiaryColors(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val primary: Color,
    val onPrimary: Color,
    val error: Color,
    val boardLight: Color,
    val boardDark: Color,
    val boardFrame: Color,
    val boardFrameText: Color,
    val boardHighlight: Color,
    val boardSelected: Color,
    val boardCheck: Color,
    val boardArrow: Color,
    val evalBarLight: Color,
    val evalBarDark: Color,
    val labelBook: Color,
    val labelBest: Color,
    val labelExcellent: Color,
    val labelGood: Color,
    val labelInaccuracy: Color,
    val labelMistake: Color,
    val labelBlunder: Color,
    val highlightBook: Color,
    val highlightBest: Color,
    val highlightExcellent: Color,
    val highlightGood: Color,
    val highlightInaccuracy: Color,
    val highlightMistake: Color,
    val highlightBlunder: Color,
) {
    fun labelColor(label: String): Color = when (MoveLabel.normalize(label)) {
        MoveLabel.BOOK -> labelBook
        MoveLabel.BEST -> labelBest
        MoveLabel.EXCELLENT -> labelExcellent
        MoveLabel.GOOD -> labelGood
        MoveLabel.INACCURACY -> labelInaccuracy
        MoveLabel.MISTAKE -> labelMistake
        MoveLabel.BLUNDER -> labelBlunder
        else -> muted
    }

    fun labelHighlight(label: String): Color = when (MoveLabel.normalize(label)) {
        MoveLabel.BOOK -> highlightBook
        MoveLabel.BEST -> highlightBest
        MoveLabel.EXCELLENT -> highlightExcellent
        MoveLabel.GOOD -> highlightGood
        MoveLabel.INACCURACY -> highlightInaccuracy
        MoveLabel.MISTAKE -> highlightMistake
        MoveLabel.BLUNDER -> highlightBlunder
        else -> boardHighlight
    }
}

private val LightColors = ChessDiaryColors(
    dark = false,
    background = LightBackground,
    surface = LightSurface,
    surfaceMuted = LightSurfaceMuted,
    text = LightText,
    muted = LightMuted,
    border = LightBorder,
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    error = LightError,
    boardLight = BoardLight,
    boardDark = BoardDark,
    boardFrame = BoardFrame,
    boardFrameText = BoardFrameText,
    boardHighlight = BoardHighlight,
    boardSelected = BoardSelected,
    boardCheck = BoardCheck,
    boardArrow = BoardArrow,
    evalBarLight = EvalBarLight,
    evalBarDark = EvalBarDark,
    labelBook = LabelBook,
    labelBest = LabelBest,
    labelExcellent = LabelExcellent,
    labelGood = LabelGood,
    labelInaccuracy = LabelInaccuracy,
    labelMistake = LabelMistake,
    labelBlunder = LabelBlunder,
    highlightBook = HighlightBook,
    highlightBest = HighlightBest,
    highlightExcellent = HighlightExcellent,
    highlightGood = HighlightGood,
    highlightInaccuracy = HighlightInaccuracy,
    highlightMistake = HighlightMistake,
    highlightBlunder = HighlightBlunder,
)

private val DarkColors = ChessDiaryColors(
    dark = true,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceMuted = DarkSurfaceMuted,
    text = DarkText,
    muted = DarkMuted,
    border = DarkBorder,
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    error = DarkError,
    boardLight = BoardLight,
    boardDark = BoardDark,
    boardFrame = BoardFrame,
    boardFrameText = BoardFrameText,
    boardHighlight = BoardHighlight,
    boardSelected = BoardSelected,
    boardCheck = BoardCheck,
    boardArrow = BoardArrow,
    evalBarLight = EvalBarLight,
    evalBarDark = EvalBarDark,
    labelBook = LabelBookDark,
    labelBest = LabelBestDark,
    labelExcellent = LabelExcellentDark,
    labelGood = LabelGoodDark,
    labelInaccuracy = LabelInaccuracyDark,
    labelMistake = LabelMistakeDark,
    labelBlunder = LabelBlunderDark,
    highlightBook = HighlightBook,
    highlightBest = HighlightBest,
    highlightExcellent = HighlightExcellent,
    highlightGood = HighlightGood,
    highlightInaccuracy = HighlightInaccuracy,
    highlightMistake = HighlightMistake,
    highlightBlunder = HighlightBlunder,
)

private val LocalChessDiaryColors = staticCompositionLocalOf { LightColors }

object CDTheme {
    val colors: ChessDiaryColors
        @Composable get() = LocalChessDiaryColors.current
}

private val LightMaterialScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    secondary = LightPrimary,
    onSecondary = LightOnPrimary,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceMuted,
    onSurfaceVariant = LightMuted,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = LightError,
    onError = Color.White,
)

private val DarkMaterialScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    secondary = DarkPrimary,
    onSecondary = DarkOnPrimary,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceMuted,
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkError,
    onError = Color(0xFF1A0503),
)

@Composable
fun ChessDiaryTheme(
    darkTheme: Boolean,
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
