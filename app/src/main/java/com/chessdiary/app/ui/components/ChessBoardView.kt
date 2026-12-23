package com.chessdiary.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.ChessMove
import com.chessdiary.app.analysis.parseSquare
import com.chessdiary.app.ui.theme.CDTheme
import com.chessdiary.app.ui.theme.ChessDiaryColors
import kotlin.math.hypot

private fun isLightSquare(square: Int): Boolean = ((square % 8) + (square / 8)) % 2 == 1

private fun viewCol(square: Int, flipped: Boolean): Int {
    val file = square % 8
    return if (flipped) 7 - file else file
}

private fun viewRow(square: Int, flipped: Boolean): Int {
    val rank = square / 8
    return if (flipped) rank else 7 - rank
}

private fun squareAtView(col: Int, row: Int, flipped: Boolean): Int {
    val file = if (flipped) 7 - col else col
    val rank = if (flipped) row else 7 - row
    return rank * 8 + file
}

@Composable
fun ChessBoardView(
    board: ChessBoard,
    flipped: Boolean,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    legalTargets: List<ChessMove> = emptyList(),
    lastMoveUci: String? = null,
    bestMoveUci: String? = null,
    interactive: Boolean = true,
    onSquareTap: (Int) -> Unit = {},
) {
    val colors = CDTheme.colors
    val textMeasurer = rememberTextMeasurer()
    val currentTap by rememberUpdatedState(onSquareTap)
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.boardLight)
            .border(1.dp, colors.border, shape)
            .semantics { contentDescription = "Chess board" }
            .pointerInput(flipped, interactive) {
                if (!interactive) return@pointerInput
                detectTapGestures { offset ->
                    val side = minOf(size.width, size.height).toFloat()
                    if (side <= 0f) return@detectTapGestures
                    val ox = (size.width - side) / 2f
                    val oy = (size.height - side) / 2f
                    val col = ((offset.x - ox) / side * 8f).toInt()
                    val row = ((offset.y - oy) / side * 8f).toInt()
                    if (col in 0..7 && row in 0..7) {
                        currentTap(squareAtView(col, row, flipped))
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val side = minOf(size.width, size.height)
            val originX = (size.width - side) / 2f
            val originY = (size.height - side) / 2f
            val cell = side / 8f

            // Squares.
            for (row in 0..7) {
                for (col in 0..7) {
                    val square = squareAtView(col, row, flipped)
                    drawRect(
                        color = if (isLightSquare(square)) colors.boardLight else colors.boardDark,
                        topLeft = Offset(originX + col * cell, originY + row * cell),
                        size = Size(cell, cell),
                    )
                }
            }

            // Last move highlight.
            val lastFrom = lastMoveUci?.take(2)?.let(::parseSquare)
            val lastTo = lastMoveUci?.drop(2)?.take(2)?.let(::parseSquare)
            for (square in listOfNotNull(lastFrom, lastTo)) {
                drawRect(
                    color = colors.boardHighlight,
                    topLeft = Offset(
                        originX + viewCol(square, flipped) * cell,
                        originY + viewRow(square, flipped) * cell,
                    ),
                    size = Size(cell, cell),
                )
            }

            // Selected square.
            if (selected != null) {
                drawRect(
                    color = colors.boardSelected,
                    topLeft = Offset(
                        originX + viewCol(selected, flipped) * cell,
                        originY + viewRow(selected, flipped) * cell,
                    ),
                    size = Size(cell, cell),
                )
            }

            // Check hint around the king that is in check.
            if (board.isInCheck()) {
                val king = board.kingSquare(board.sideToMove == 'w')
                if (king != null) {
                    val center = Offset(
                        originX + (viewCol(king, flipped) + 0.5f) * cell,
                        originY + (viewRow(king, flipped) + 0.5f) * cell,
                    )
                    drawCircle(
                        color = colors.boardCheck,
                        radius = cell * 0.43f,
                        center = center,
                        style = Stroke(width = cell * 0.07f),
                    )
                }
            }

            // Legal move hints.
            for (move in legalTargets) {
                val target = move.to
                val center = Offset(
                    originX + (viewCol(target, flipped) + 0.5f) * cell,
                    originY + (viewRow(target, flipped) + 0.5f) * cell,
                )
                val light = isLightSquare(target)
                val hintColor = if (light) Color(0x8A2F2F2B) else Color(0xA6F6F6F0)
                val isCapture = board.pieceAt(target) != '.' || move.isEnPassant
                if (isCapture) {
                    drawCircle(
                        color = hintColor,
                        radius = cell * 0.40f,
                        center = center,
                        style = Stroke(width = cell * 0.065f),
                    )
                } else {
                    drawCircle(
                        color = hintColor,
                        radius = cell * 0.17f,
                        center = center,
                    )
                }
            }

            // Coordinates, drawn before pieces so pieces remain dominant.
            val coordinateStyle = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = (cell * 0.15f).toSp(),
            )
            for (col in 0..7) {
                val square = squareAtView(col, 7, flipped)
                val layout = textMeasurer.measure(('a' + (square % 8)).toString(), style = coordinateStyle)
                val color = if (isLightSquare(square)) Color(0xCC35352F) else Color(0xE6F8F8F2)
                drawText(
                    textLayoutResult = layout,
                    color = color,
                    topLeft = Offset(
                        originX + col * cell + cell * 0.055f,
                        originY + 8 * cell - layout.size.height - cell * 0.035f,
                    ),
                )
            }
            for (row in 0..7) {
                val square = squareAtView(0, row, flipped)
                val layout = textMeasurer.measure(('1' + (square / 8)).toString(), style = coordinateStyle)
                val color = if (isLightSquare(square)) Color(0xCC35352F) else Color(0xE6F8F8F2)
                drawText(
                    textLayoutResult = layout,
                    color = color,
                    topLeft = Offset(
                        originX + cell * 0.055f,
                        originY + row * cell + cell * 0.035f,
                    ),
                )
            }

            // Pieces: solid glyphs, white pieces get a dark outline for contrast.
            val pieceStyle = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = (cell * 0.72f).toSp(),
            )
            for (square in 0 until 64) {
                val piece = board.pieceAt(square)
                if (piece == '.') continue
                val glyph = when (piece.uppercaseChar()) {
                    'K' -> "♚"
                    'Q' -> "♛"
                    'R' -> "♜"
                    'B' -> "♝"
                    'N' -> "♞"
                    else -> "♟"
                }
                val layout = textMeasurer.measure(glyph, style = pieceStyle)
                val centerX = originX + (viewCol(square, flipped) + 0.5f) * cell
                val centerY = originY + (viewRow(square, flipped) + 0.5f) * cell
                val topLeft = Offset(
                    centerX - layout.size.width / 2f,
                    centerY - layout.size.height / 2f + cell * 0.015f,
                )
                if (piece.isUpperCase()) {
                    val outline = Color(0xFF181816)
                    val r = cell * 0.034f
                    for (dx in listOf(-r, 0f, r)) {
                        for (dy in listOf(-r, 0f, r)) {
                            if (dx == 0f && dy == 0f) continue
                            drawText(
                                textLayoutResult = layout,
                                color = outline,
                                topLeft = Offset(topLeft.x + dx, topLeft.y + dy),
                            )
                        }
                    }
                    drawText(textLayoutResult = layout, color = Color(0xFFFCFCFA), topLeft = topLeft)
                } else {
                    drawText(textLayoutResult = layout, color = Color(0xFF151513), topLeft = topLeft)
                }
            }

            // Best-move arrow.
            val arrowFrom = bestMoveUci?.take(2)?.lowercase()?.let(::parseSquare)
            val arrowTo = bestMoveUci?.drop(2)?.take(2)?.lowercase()?.let(::parseSquare)
            if (arrowFrom != null && arrowTo != null && arrowFrom != arrowTo) {
                val start = Offset(
                    originX + (viewCol(arrowFrom, flipped) + 0.5f) * cell,
                    originY + (viewRow(arrowFrom, flipped) + 0.5f) * cell,
                )
                val end = Offset(
                    originX + (viewCol(arrowTo, flipped) + 0.5f) * cell,
                    originY + (viewRow(arrowTo, flipped) + 0.5f) * cell,
                )
                val dx = end.x - start.x
                val dy = end.y - start.y
                val length = hypot(dx, dy)
                if (length > 1f) {
                    val ux = dx / length
                    val uy = dy / length
                    val headLength = cell * 0.31f
                    val headWidth = cell * 0.20f
                    val base = Offset(end.x - ux * headLength, end.y - uy * headLength)
                    val lineEnd = Offset(end.x - ux * headLength * 0.62f, end.y - uy * headLength * 0.62f)
                    val px = -uy
                    val py = ux

                    // Subtle shadow for contrast on both square colours.
                    drawLine(
                        color = Color(0x33000000),
                        start = start,
                        end = lineEnd,
                        strokeWidth = cell * 0.16f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = colors.boardArrow,
                        start = start,
                        end = lineEnd,
                        strokeWidth = cell * 0.105f,
                        cap = StrokeCap.Round,
                    )
                    val head = Path().apply {
                        moveTo(end.x, end.y)
                        lineTo(base.x + px * headWidth, base.y + py * headWidth)
                        lineTo(base.x - px * headWidth, base.y - py * headWidth)
                        close()
                    }
                    drawPath(head, colors.boardArrow)
                }
            }
        }
    }
}

@Composable
fun EvalBar(
    winWhite: Double,
    flipped: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(50)
    val fraction = winWhite.coerceIn(0.0, 1.0).toFloat()
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.evalBarDark)
            .border(1.dp, colors.border, shape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(fraction)
                .align(if (flipped) Alignment.TopCenter else Alignment.BottomCenter)
                .background(colors.evalBarLight)
        )
    }
}

@Composable
fun BoardWithEvalBar(
    board: ChessBoard,
    flipped: Boolean,
    winWhite: Double,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    legalTargets: List<ChessMove> = emptyList(),
    lastMoveUci: String? = null,
    bestMoveUci: String? = null,
    interactive: Boolean = true,
    onSquareTap: (Int) -> Unit = {},
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val barWidth = 10.dp
        val gap = 10.dp
        val boardSize = maxWidth - barWidth - gap
        Row(modifier = Modifier.size(width = maxWidth, height = boardSize)) {
            EvalBar(
                winWhite = winWhite,
                flipped = flipped,
                modifier = Modifier
                    .width(barWidth)
                    .height(boardSize),
            )
            Spacer(Modifier.width(gap))
            ChessBoardView(
                board = board,
                flipped = flipped,
                modifier = Modifier.size(boardSize),
                selected = selected,
                legalTargets = legalTargets,
                lastMoveUci = lastMoveUci,
                bestMoveUci = bestMoveUci,
                interactive = interactive,
                onSquareTap = onSquareTap,
            )
        }
    }
}
