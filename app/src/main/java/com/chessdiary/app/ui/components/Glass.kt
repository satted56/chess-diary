package com.chessdiary.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.chessdiary.app.ui.theme.CDTheme

private val LightGlassBackdrop = listOf(
    Color(0xFFEAF2FF),
    Color(0xFFF5EFFF),
    Color(0xFFE7F7F4),
)

private val DarkGlassBackdrop = listOf(
    Color(0xFF08111F),
    Color(0xFF12162B),
    Color(0xFF0A1B1C),
)

/**
 * Full-screen backdrop used when Glass UI is enabled. In normal mode this is
 * simply the flat app background.
 */
@Composable
fun Modifier.glassAppBackground(): Modifier {
    val colors = CDTheme.colors
    if (!CDTheme.glassEnabled) return background(colors.background)
    val dark = colors.dark
    val base = if (dark) DarkGlassBackdrop else LightGlassBackdrop
    val accentA = if (dark) Color(0xFF2D5BFF).copy(alpha = 0.24f) else Color(0xFF6FA8FF).copy(alpha = 0.32f)
    val accentB = if (dark) Color(0xFF14B8A6).copy(alpha = 0.20f) else Color(0xFFB48CFF).copy(alpha = 0.24f)
    return drawBehind {
        drawRect(
            brush = Brush.linearGradient(
                colors = base,
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        val maxDim = maxOf(size.width, size.height)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentA, Color.Transparent),
                center = Offset(size.width * 0.16f, size.height * 0.12f),
                radius = maxDim * 0.62f,
            ),
            radius = maxDim * 0.62f,
            center = Offset(size.width * 0.16f, size.height * 0.12f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentB, Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.86f),
                radius = maxDim * 0.58f,
            ),
            radius = maxDim * 0.58f,
            center = Offset(size.width * 0.88f, size.height * 0.86f),
        )
    }
}

/**
 * Frosted translucent panel: soft shadow, diagonal glass fill and a bright
 * rim highlight. Only call this while glass mode is active.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(20.dp),
    strong: Boolean = false,
): Modifier {
    val colors = CDTheme.colors
    val dark = colors.dark
    val top = if (dark) {
        Color.White.copy(alpha = if (strong) 0.20f else 0.13f)
    } else {
        Color.White.copy(alpha = if (strong) 0.88f else 0.70f)
    }
    val bottom = if (dark) {
        Color(0xFF101827).copy(alpha = if (strong) 0.84f else 0.66f)
    } else {
        Color(0xFFF5FAFF).copy(alpha = if (strong) 0.72f else 0.52f)
    }
    val rimTop = if (dark) {
        Color.White.copy(alpha = 0.30f)
    } else {
        Color.White.copy(alpha = 0.96f)
    }
    val rimBottom = if (dark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color(0xFF8FA9CC).copy(alpha = 0.42f)
    }
    val elevation = if (dark) 12.dp else 8.dp
    return this
        .shadow(elevation, shape, clip = false)
        .clip(shape)
        .background(
            brush = Brush.linearGradient(colors = listOf(top, bottom)),
            shape = shape,
        )
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(listOf(rimTop, rimBottom)),
            shape = shape,
        )
}
