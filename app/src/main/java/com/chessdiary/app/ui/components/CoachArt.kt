package com.chessdiary.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.ui.theme.CDTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Friendly in-app coach avatar drawn entirely with Compose canvas paths. */
@Composable
fun CoachAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
) {
    val colors = CDTheme.colors
    Canvas(
        modifier = modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape),
    ) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val skin = Color(0xFFE8B58B)
        val hair = Color(0xFF33241B)
        val jacket = Color(0xFF2F7FBF)
        val jacketDark = Color(0xFF246390)
        val cream = Color(0xFFF6F4E9)

        // Soft badge background.
        drawCircle(color = Color(0xFFF3EBDD), radius = min(w, h) / 2f)
        drawCircle(
            color = colors.border,
            radius = min(w, h) / 2f - 1.dp.toPx(),
            style = Stroke(width = 1.5.dp.toPx()),
        )

        // Shoulders / jacket.
        val shoulderPath = Path().apply {
            moveTo(w * 0.13f, h * 0.98f)
            quadraticTo(w * 0.16f, h * 0.68f, cx, h * 0.67f)
            quadraticTo(w * 0.84f, h * 0.68f, w * 0.87f, h * 0.98f)
            close()
        }
        drawPath(shoulderPath, color = jacket)
        drawPath(
            Path().apply {
                moveTo(w * 0.42f, h * 0.70f)
                lineTo(cx, h * 0.86f)
                lineTo(w * 0.58f, h * 0.70f)
                close()
            },
            color = jacketDark,
        )
        // Tiny chess pawn pin on the jacket.
        drawCircle(color = cream, radius = w * 0.09f, center = Offset(w * 0.69f, h * 0.83f))
        drawPawnGlyph(
            center = Offset(w * 0.69f, h * 0.83f),
            r = w * 0.055f,
            color = jacketDark,
        )

        // Neck.
        drawRoundRect(
            color = skin,
            topLeft = Offset(cx - w * 0.085f, h * 0.58f),
            size = Size(w * 0.17f, h * 0.14f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
        )

        // Head.
        val headCenter = Offset(cx, h * 0.43f)
        val headRadius = w * 0.235f
        drawCircle(color = skin, radius = headRadius, center = headCenter)
        // Ears.
        drawCircle(color = skin, radius = w * 0.045f, center = Offset(cx - headRadius, h * 0.44f))
        drawCircle(color = skin, radius = w * 0.045f, center = Offset(cx + headRadius, h * 0.44f))

        // Hair / coach cap.
        val capPath = Path().apply {
            moveTo(cx - headRadius * 1.04f, h * 0.36f)
            quadraticTo(cx - headRadius * 0.95f, h * 0.17f, cx, h * 0.16f)
            quadraticTo(cx + headRadius * 0.95f, h * 0.17f, cx + headRadius * 1.04f, h * 0.36f)
            quadraticTo(cx, h * 0.29f, cx - headRadius * 1.04f, h * 0.36f)
            close()
        }
        drawPath(capPath, color = hair)
        // Cap brim.
        drawRoundRect(
            color = jacketDark,
            topLeft = Offset(cx - headRadius * 0.92f, h * 0.29f),
            size = Size(headRadius * 1.84f, h * 0.055f),
            cornerRadius = CornerRadius(h * 0.03f, h * 0.03f),
        )

        // Glasses.
        val lensW = w * 0.145f
        val lensH = h * 0.105f
        val lensY = h * 0.405f
        val lensStroke = Stroke(width = w * 0.024f)
        drawRoundRect(
            color = Color(0xFF2B2118),
            topLeft = Offset(cx - w * 0.185f, lensY),
            size = Size(lensW, lensH),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            style = lensStroke,
        )
        drawRoundRect(
            color = Color(0xFF2B2118),
            topLeft = Offset(cx + w * 0.040f, lensY),
            size = Size(lensW, lensH),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
            style = lensStroke,
        )
        drawLine(
            color = Color(0xFF2B2118),
            start = Offset(cx - w * 0.04f, lensY + lensH * 0.5f),
            end = Offset(cx + w * 0.04f, lensY + lensH * 0.5f),
            strokeWidth = w * 0.022f,
            cap = StrokeCap.Round,
        )
        // Eyes.
        drawCircle(color = Color(0xFF2B2118), radius = w * 0.017f, center = Offset(cx - w * 0.112f, lensY + lensH * 0.5f))
        drawCircle(color = Color(0xFF2B2118), radius = w * 0.017f, center = Offset(cx + w * 0.112f, lensY + lensH * 0.5f))

        // Smile and cheeks.
        drawArc(
            color = Color(0xFF8A4A38),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(cx - w * 0.075f, h * 0.47f),
            size = Size(w * 0.15f, h * 0.09f),
            style = Stroke(width = w * 0.022f, cap = StrokeCap.Round),
        )
        drawCircle(color = Color(0x33D97B6C), radius = w * 0.032f, center = Offset(cx - w * 0.155f, h * 0.515f))
        drawCircle(color = Color(0x33D97B6C), radius = w * 0.032f, center = Offset(cx + w * 0.155f, h * 0.515f))
    }
}

/** Small custom label icon with a coloured badge behind it. */
@Composable
fun LabelIcon(
    label: String?,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    val colors = CDTheme.colors
    val isStart = label == null || label == "Start"
    val background = if (isStart) colors.primary else colors.labelColor(label ?: "")
    val foreground = if (isStart) colors.onPrimary else colors.onPrimary
    Canvas(modifier = modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        drawCircle(color = background, radius = radius)
        if (isStart) {
            drawPawnGlyph(Offset(this.size.width / 2f, this.size.height / 2f), radius * 0.62f, foreground)
        } else {
            drawLabelGlyph(label ?: "", Offset(this.size.width / 2f, this.size.height / 2f), radius * 0.62f, foreground)
        }
    }
}

fun DrawScope.drawLabelGlyph(
    label: String,
    center: Offset,
    radius: Float,
    color: Color,
) {
    when (label) {
        MoveLabel.BOOK -> drawBookGlyph(center, radius, color)
        MoveLabel.BEST -> drawStarGlyph(center, radius, color)
        MoveLabel.EXCELLENT -> drawCheckGlyph(center, radius, color, double = true)
        MoveLabel.GOOD -> drawCheckGlyph(center, radius, color, double = false)
        MoveLabel.INACCURACY -> drawBangGlyph(center, radius, color)
        MoveLabel.MISTAKE -> drawQuestionGlyph(center, radius, color)
        MoveLabel.BLUNDER -> drawCrossGlyph(center, radius, color)
        else -> drawPawnGlyph(center, radius, color)
    }
}

private fun DrawScope.drawBookGlyph(center: Offset, r: Float, color: Color) {
    val w = r * 0.88f
    val h = r * 0.72f
    val stroke = Stroke(width = r * 0.20f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val left = Path().apply {
        moveTo(center.x, center.y - h * 0.30f)
        quadraticTo(center.x - w * 0.42f, center.y - h * 0.66f, center.x - w, center.y - h * 0.38f)
        lineTo(center.x - w, center.y + h * 0.60f)
        quadraticTo(center.x - w * 0.42f, center.y + h * 0.34f, center.x, center.y + h * 0.66f)
        close()
    }
    val right = Path().apply {
        moveTo(center.x, center.y - h * 0.30f)
        quadraticTo(center.x + w * 0.42f, center.y - h * 0.66f, center.x + w, center.y - h * 0.38f)
        lineTo(center.x + w, center.y + h * 0.60f)
        quadraticTo(center.x + w * 0.42f, center.y + h * 0.34f, center.x, center.y + h * 0.66f)
        close()
    }
    drawPath(left, color = color, style = stroke)
    drawPath(right, color = color, style = stroke)
    drawLine(
        color = color,
        start = Offset(center.x, center.y - h * 0.30f),
        end = Offset(center.x, center.y + h * 0.66f),
        strokeWidth = r * 0.16f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawStarGlyph(center: Offset, r: Float, color: Color) {
    val outer = r * 0.92f
    val inner = r * 0.40f
    val path = Path()
    for (i in 0 until 10) {
        val angle = -PI / 2 + i * PI / 5
        val radius = if (i % 2 == 0) outer else inner
        val x = center.x + (cos(angle) * radius).toFloat()
        val y = center.y + (sin(angle) * radius).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}

private fun DrawScope.drawCheckGlyph(center: Offset, r: Float, color: Color, double: Boolean) {
    val stroke = r * 0.26f
    if (double) {
        val first = Path().apply {
            moveTo(center.x - r * 0.82f, center.y + r * 0.02f)
            lineTo(center.x - r * 0.36f, center.y + r * 0.46f)
            lineTo(center.x + r * 0.44f, center.y - r * 0.46f)
        }
        drawPath(first, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val second = Path().apply {
            moveTo(center.x - r * 0.22f, center.y + r * 0.46f)
            lineTo(center.x + r * 0.78f, center.y - r * 0.52f)
        }
        drawPath(second, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    } else {
        val path = Path().apply {
            moveTo(center.x - r * 0.68f, center.y + r * 0.03f)
            lineTo(center.x - r * 0.20f, center.y + r * 0.50f)
            lineTo(center.x + r * 0.70f, center.y - r * 0.48f)
        }
        drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawBangGlyph(center: Offset, r: Float, color: Color) {
    drawLine(
        color = color,
        start = Offset(center.x, center.y - r * 0.72f),
        end = Offset(center.x, center.y + r * 0.20f),
        strokeWidth = r * 0.28f,
        cap = StrokeCap.Round,
    )
    drawCircle(color = color, radius = r * 0.16f, center = Offset(center.x, center.y + r * 0.58f))
}

private fun DrawScope.drawQuestionGlyph(center: Offset, r: Float, color: Color) {
    val stroke = Stroke(width = r * 0.25f, cap = StrokeCap.Round)
    drawArc(
        color = color,
        startAngle = 190f,
        sweepAngle = 205f,
        useCenter = false,
        topLeft = Offset(center.x - r * 0.48f, center.y - r * 0.78f),
        size = Size(r * 0.96f, r * 0.90f),
        style = stroke,
    )
    drawLine(
        color = color,
        start = Offset(center.x, center.y - r * 0.02f),
        end = Offset(center.x, center.y + r * 0.28f),
        strokeWidth = r * 0.24f,
        cap = StrokeCap.Round,
    )
    drawCircle(color = color, radius = r * 0.16f, center = Offset(center.x, center.y + r * 0.64f))
}

private fun DrawScope.drawCrossGlyph(center: Offset, r: Float, color: Color) {
    val stroke = r * 0.28f
    drawLine(
        color = color,
        start = Offset(center.x - r * 0.55f, center.y - r * 0.55f),
        end = Offset(center.x + r * 0.55f, center.y + r * 0.55f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(center.x + r * 0.55f, center.y - r * 0.55f),
        end = Offset(center.x - r * 0.55f, center.y + r * 0.55f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawPawnGlyph(center: Offset, r: Float, color: Color) {
    drawCircle(color = color, radius = r * 0.34f, center = Offset(center.x, center.y - r * 0.42f))
    val body = Path().apply {
        moveTo(center.x - r * 0.30f, center.y - r * 0.06f)
        lineTo(center.x + r * 0.30f, center.y - r * 0.06f)
        lineTo(center.x + r * 0.46f, center.y + r * 0.62f)
        lineTo(center.x - r * 0.46f, center.y + r * 0.62f)
        close()
    }
    drawPath(body, color = color)
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - r * 0.62f, center.y + r * 0.60f),
        size = Size(r * 1.24f, r * 0.30f),
        cornerRadius = CornerRadius(r * 0.14f, r * 0.14f),
    )
}
