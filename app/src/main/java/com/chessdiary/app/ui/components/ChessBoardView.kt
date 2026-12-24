package com.chessdiary.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.ChessMove
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.analysis.parseSquare
import com.chessdiary.app.ui.theme.BoardSkin
import com.chessdiary.app.ui.theme.CDTheme
import com.chessdiary.app.ui.theme.LocalBoardSkin
import com.chessdiary.app.ui.theme.rememberBoardSkinBitmap
import com.chessdiary.app.ui.theme.rememberBoardSkinPieces
import com.chessdiary.app.ui.theme.ChessDiaryColors
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Fraction of the board's side reserved for the coordinate frame on each side. */
private const val FRAME_FRACTION = 0.062f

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

private fun labelBadgeText(label: String): String? = when (label) {
    MoveLabel.BRILLIANT -> "!!"
    MoveLabel.BEST -> "★"
    MoveLabel.GOOD -> "✓"
    MoveLabel.INACCURACY -> "?!"
    MoveLabel.MISTAKE -> "?"
    MoveLabel.BLUNDER -> "??"
    else -> null
}

private fun squareCenter(
    square: Int,
    flipped: Boolean,
    gridX: Float,
    gridY: Float,
    cell: Float,
): Offset = Offset(
    gridX + (viewCol(square, flipped) + 0.5f) * cell,
    gridY + (viewRow(square, flipped) + 0.5f) * cell,
)

/** Corner square for a knight's L-shaped path, or null for any other move type. */
private fun knightElbow(from: Offset, to: Offset, fromSquare: Int, toSquare: Int): Offset? {
    val fileDiff = abs((toSquare % 8) - (fromSquare % 8))
    val rankDiff = abs((toSquare / 8) - (fromSquare / 8))
    if (!((fileDiff == 1 && rankDiff == 2) || (fileDiff == 2 && rankDiff == 1))) return null
    return if (rankDiff == 2) Offset(from.x, to.y) else Offset(to.x, from.y)
}

private fun DrawScope.drawPieceSprite(
    sheet: ImageBitmap,
    piece: Char,
    center: Offset,
    cell: Float,
) {
    val col = when (piece.uppercaseChar()) {
        'P' -> 0
        'N' -> 1
        'B' -> 2
        'R' -> 3
        'Q' -> 4
        else -> 5
    }
    val row = if (piece.isUpperCase()) 0 else 1
    val tileW = sheet.width / 6
    val tileH = sheet.height / 2
    val dstSize = cell.roundToInt().coerceAtLeast(1)
    drawImage(
        image = sheet,
        srcOffset = IntOffset(col * tileW, row * tileH),
        srcSize = IntSize(tileW, tileH),
        dstOffset = IntOffset(
            (center.x - cell / 2f).roundToInt(),
            (center.y - cell / 2f).roundToInt(),
        ),
        dstSize = IntSize(dstSize, dstSize),
        filterQuality = FilterQuality.Medium,
    )
}

private fun DrawScope.drawPieceGlyph(
    piece: Char,
    center: Offset,
    cell: Float,
    textMeasurer: TextMeasurer,
    style: TextStyle,
    piecesSheet: ImageBitmap? = null,
) {
    if (piecesSheet != null) {
        drawPieceSprite(piecesSheet, piece, center, cell)
        return
    }
    val glyph = when (piece.uppercaseChar()) {
        'K' -> "♚"
        'Q' -> "♛"
        'R' -> "♜"
        'B' -> "♝"
        'N' -> "♞"
        else -> "♟"
    }
    val layout = textMeasurer.measure(glyph, style = style)
    val topLeft = Offset(
        center.x - layout.size.width / 2f,
        center.y - layout.size.height / 2f + cell * 0.015f,
    )
    val whitePiece = piece.isUpperCase()
    val fill = if (whitePiece) Color(0xFFFFFFFF) else Color(0xFF0A0A0A)
    val outline = if (whitePiece) Color(0xFF0A0A0A) else Color(0xFFF5F5F0)
    val r = cell * 0.032f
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
    drawText(textLayoutResult = layout, color = fill, topLeft = topLeft)
}

@Composable
fun ChessBoardView(
    board: ChessBoard,
    flipped: Boolean,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    legalTargets: List<ChessMove> = emptyList(),
    lastMoveUci: String? = null,
    lastMoveLabel: String? = null,
    bestMoveUci: String? = null,
    interactive: Boolean = true,
    frameless: Boolean = false,
    skin: BoardSkin? = null,
    onSquareTap: (Int) -> Unit = {},
) {
    val colors = CDTheme.colors
    val resolvedSkin = skin ?: LocalBoardSkin.current
    val boardBitmap = rememberBoardSkinBitmap(resolvedSkin)
    val piecesBitmap = rememberBoardSkinPieces(resolvedSkin)
    val textMeasurer = rememberTextMeasurer()
    val currentTap by rememberUpdatedState(onSquareTap)
    val shape = RoundedCornerShape(6.dp)

    // Slide the piece from its source square to its destination whenever the
    // displayed last move changes (interactive play and review navigation).
    val moveAnim = remember { Animatable(1f) }
    LaunchedEffect(lastMoveUci) {
        val from = lastMoveUci?.take(2)?.lowercase()?.let(::parseSquare)
        val to = lastMoveUci?.drop(2)?.take(2)?.lowercase()?.let(::parseSquare)
        if (from != null && to != null && from != to && lastMoveUci.length >= 4) {
            moveAnim.snapTo(0f)
            moveAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
            )
        } else {
            moveAnim.snapTo(1f)
        }
    }

    val containerModifier = if (frameless) {
        modifier
    } else {
        modifier
            .clip(shape)
            .background(colors.boardFrame)
            .border(1.5.dp, colors.boardFrameText, shape)
    }
    Box(
        modifier = containerModifier
            .semantics { contentDescription = "Chess board" }
            .pointerInput(flipped, interactive, frameless) {
                if (!interactive) return@pointerInput
                detectTapGestures { offset ->
                    val side = minOf(size.width, size.height).toFloat()
                    if (side <= 0f) return@detectTapGestures
                    val ox = (size.width - side) / 2f
                    val oy = (size.height - side) / 2f
                    val margin = if (frameless) 0f else side * FRAME_FRACTION
                    val cell = (side - margin * 2f) / 8f
                    if (cell <= 0f) return@detectTapGestures
                    val col = floor((offset.x - ox - margin) / cell).toInt()
                    val row = floor((offset.y - oy - margin) / cell).toInt()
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
            val margin = if (frameless) 0f else side * FRAME_FRACTION
            val cell = (side - margin * 2f) / 8f
            val gridX = originX + margin
            val gridY = originY + margin
            val gridSize = cell * 8f

            // Board surface: bundled texture when selected, otherwise the classic
            // black-and-white squares.
            if (boardBitmap != null) {
                drawImage(
                    image = boardBitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(boardBitmap.width, boardBitmap.height),
                    dstOffset = IntOffset(gridX.roundToInt(), gridY.roundToInt()),
                    dstSize = IntSize(gridSize.roundToInt(), gridSize.roundToInt()),
                    filterQuality = FilterQuality.Medium,
                )
            } else {
                for (row in 0..7) {
                    for (col in 0..7) {
                        val square = squareAtView(col, row, flipped)
                        drawRect(
                            color = if (isLightSquare(square)) resolvedSkin.light else resolvedSkin.dark,
                            topLeft = Offset(gridX + col * cell, gridY + row * cell),
                            size = Size(cell, cell),
                        )
                    }
                }
            }

            if (frameless) {
                // Coordinates sit inside the squares: ranks at the top-left of the
                // left file, files at the bottom-right of the bottom row.
                val innerPadding = cell * 0.075f
                val insideStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = (cell * 0.19f).toSp(),
                )
                for (row in 0..7) {
                    val square = squareAtView(0, row, flipped)
                    val rank = if (flipped) row + 1 else 8 - row
                    val layout = textMeasurer.measure(rank.toString(), style = insideStyle)
                    val ink = if (isLightSquare(square)) resolvedSkin.dark else resolvedSkin.light
                    drawText(
                        textLayoutResult = layout,
                        color = ink.copy(alpha = 0.86f),
                        topLeft = Offset(
                            gridX + innerPadding,
                            gridY + row * cell + innerPadding,
                        ),
                    )
                }
                for (col in 0..7) {
                    val square = squareAtView(col, 7, flipped)
                    val file = if (flipped) 7 - col else col
                    val layout = textMeasurer.measure(('A' + file).toString(), style = insideStyle)
                    val ink = if (isLightSquare(square)) resolvedSkin.dark else resolvedSkin.light
                    drawText(
                        textLayoutResult = layout,
                        color = ink.copy(alpha = 0.86f),
                        topLeft = Offset(
                            gridX + (col + 1) * cell - innerPadding - layout.size.width,
                            gridY + 7 * cell + cell - innerPadding - layout.size.height,
                        ),
                    )
                }
            } else {
                // Frame coordinates (A-H top/bottom, 1-8 left/right).
                val coordinateStyle = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = (margin * 0.60f).toSp(),
                )
                for (col in 0..7) {
                    val file = if (flipped) 7 - col else col
                    val layout = textMeasurer.measure(('A' + file).toString(), style = coordinateStyle)
                    val x = gridX + (col + 0.5f) * cell - layout.size.width / 2f
                    drawText(
                        textLayoutResult = layout,
                        color = colors.boardFrameText,
                        topLeft = Offset(x, gridY - margin * 0.5f - layout.size.height / 2f),
                    )
                    drawText(
                        textLayoutResult = layout,
                        color = colors.boardFrameText,
                        topLeft = Offset(x, gridY + gridSize + margin * 0.5f - layout.size.height / 2f),
                    )
                }
                for (row in 0..7) {
                    val rank = if (flipped) row + 1 else 8 - row
                    val layout = textMeasurer.measure(rank.toString(), style = coordinateStyle)
                    val y = gridY + (row + 0.5f) * cell - layout.size.height / 2f
                    drawText(
                        textLayoutResult = layout,
                        color = colors.boardFrameText,
                        topLeft = Offset(gridX - margin * 0.5f - layout.size.width / 2f, y),
                    )
                    drawText(
                        textLayoutResult = layout,
                        color = colors.boardFrameText,
                        topLeft = Offset(gridX + gridSize + margin * 0.5f - layout.size.width / 2f, y),
                    )
                }
                // Thin border around the 8x8 grid.
                drawRect(
                    color = colors.boardFrameText,
                    topLeft = Offset(gridX, gridY),
                    size = Size(gridSize, gridSize),
                    style = Stroke(width = cell * 0.045f),
                )
            }

            // Last move highlight, tinted by the move classification when known.
            val lastFrom = lastMoveUci?.take(2)?.let(::parseSquare)
            val lastTo = lastMoveUci?.drop(2)?.take(2)?.let(::parseSquare)
            val highlightColor = if (lastMoveLabel != null) {
                colors.labelHighlight(lastMoveLabel).copy(alpha = 0.62f)
            } else {
                colors.boardHighlight
            }
            for (square in listOfNotNull(lastFrom, lastTo)) {
                drawRect(
                    color = highlightColor,
                    topLeft = Offset(
                        gridX + viewCol(square, flipped) * cell,
                        gridY + viewRow(square, flipped) * cell,
                    ),
                    size = Size(cell, cell),
                )
            }

            // Selected square.
            if (selected != null) {
                drawRect(
                    color = colors.boardSelected,
                    topLeft = Offset(
                        gridX + viewCol(selected, flipped) * cell,
                        gridY + viewRow(selected, flipped) * cell,
                    ),
                    size = Size(cell, cell),
                )
            }

            // Check hint around the king that is in check.
            if (board.isInCheck()) {
                val king = board.kingSquare(board.sideToMove == 'w')
                if (king != null) {
                    val center = Offset(
                        gridX + (viewCol(king, flipped) + 0.5f) * cell,
                        gridY + (viewRow(king, flipped) + 0.5f) * cell,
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
                    gridX + (viewCol(target, flipped) + 0.5f) * cell,
                    gridY + (viewRow(target, flipped) + 0.5f) * cell,
                )
                val light = isLightSquare(target)
                val hintColor = if (light) Color(0x9923211D) else Color(0xB8F6F6F0)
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

            // Pieces: white pieces get a dark outline, black pieces a light outline so
            // they stay readable on both the white and black squares.
            val pieceStyle = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = (cell * if (frameless) 1.05f else 0.82f).toSp(),
            )
            val animProgress = moveAnim.value
            val animating = animProgress < 1f && lastFrom != null && lastTo != null
            var castleRookFrom: Int? = null
            var castleRookTo: Int? = null
            if (animating && lastFrom != null && lastTo != null) {
                val movedPiece = board.pieceAt(lastTo)
                if (movedPiece.uppercaseChar() == 'K' && kotlin.math.abs((lastTo % 8) - (lastFrom % 8)) == 2) {
                    if (lastTo > lastFrom) {
                        castleRookFrom = lastTo + 1
                        castleRookTo = lastTo - 1
                    } else {
                        castleRookFrom = lastTo - 2
                        castleRookTo = lastTo + 1
                    }
                }
            }
            val hiddenSquares = if (animating) setOfNotNull(lastTo, castleRookTo) else emptySet()
            for (square in 0 until 64) {
                if (square in hiddenSquares) continue
                val piece = board.pieceAt(square)
                if (piece == '.') continue
                drawPieceGlyph(
                    piece = piece,
                    center = squareCenter(square, flipped, gridX, gridY, cell),
                    cell = cell,
                    textMeasurer = textMeasurer,
                    style = pieceStyle,
                    piecesSheet = piecesBitmap,
                )
            }

            // Sliding piece (plus castling rook) while the move animation runs.
            if (animating && lastFrom != null && lastTo != null) {
                val movedPiece = board.pieceAt(lastTo)
                if (movedPiece != '.') {
                    val from = squareCenter(lastFrom, flipped, gridX, gridY, cell)
                    val to = squareCenter(lastTo, flipped, gridX, gridY, cell)
                    val elbow = if (movedPiece.uppercaseChar() == 'N') {
                        knightElbow(from, to, lastFrom, lastTo)
                    } else {
                        null
                    }
                    val center = if (elbow != null) {
                        if (animProgress < 0.5f) {
                            val t = animProgress / 0.5f
                            Offset(
                                from.x + (elbow.x - from.x) * t,
                                from.y + (elbow.y - from.y) * t,
                            )
                        } else {
                            val t = (animProgress - 0.5f) / 0.5f
                            Offset(
                                elbow.x + (to.x - elbow.x) * t,
                                elbow.y + (to.y - elbow.y) * t,
                            )
                        }
                    } else {
                        Offset(
                            from.x + (to.x - from.x) * animProgress,
                            from.y + (to.y - from.y) * animProgress,
                        )
                    }
                    drawCircle(
                        color = Color(0x22000000),
                        radius = cell * 0.30f,
                        center = Offset(center.x + cell * 0.02f, center.y + cell * 0.07f),
                    )
                    drawPieceGlyph(movedPiece, center, cell, textMeasurer, pieceStyle, piecesBitmap)
                }
                val rookFrom = castleRookFrom
                val rookTo = castleRookTo
                if (rookFrom != null && rookTo != null) {
                    val rook = board.pieceAt(rookTo)
                    if (rook != '.') {
                        val from = squareCenter(rookFrom, flipped, gridX, gridY, cell)
                        val to = squareCenter(rookTo, flipped, gridX, gridY, cell)
                        val center = Offset(
                            from.x + (to.x - from.x) * animProgress,
                            from.y + (to.y - from.y) * animProgress,
                        )
                        drawPieceGlyph(rook, center, cell, textMeasurer, pieceStyle, piecesBitmap)
                    }
                }
            }

            // Best-move arrow: chunky translucent cyan arrow like chess.com.
            val arrowFrom = bestMoveUci?.take(2)?.lowercase()?.let(::parseSquare)
            val arrowTo = bestMoveUci?.drop(2)?.take(2)?.lowercase()?.let(::parseSquare)
            if (arrowFrom != null && arrowTo != null && arrowFrom != arrowTo) {
                val start = Offset(
                    gridX + (viewCol(arrowFrom, flipped) + 0.5f) * cell,
                    gridY + (viewRow(arrowFrom, flipped) + 0.5f) * cell,
                )
                val end = Offset(
                    gridX + (viewCol(arrowTo, flipped) + 0.5f) * cell,
                    gridY + (viewRow(arrowTo, flipped) + 0.5f) * cell,
                )
                val elbow = knightElbow(start, end, arrowFrom, arrowTo)
                val arrowColor = colors.boardArrow.copy(alpha = 0.84f)
                if (elbow != null) {
                    // Knight moves use a bent L-shaped arrow instead of a straight diagonal.
                    val legDx = end.x - elbow.x
                    val legDy = end.y - elbow.y
                    val legLength = hypot(legDx, legDy)
                    val firstDx = elbow.x - start.x
                    val firstDy = elbow.y - start.y
                    val firstLength = hypot(firstDx, firstDy)
                    if (legLength > 1f && firstLength > 1f) {
                        val ux = legDx / legLength
                        val uy = legDy / legLength
                        val px = -uy
                        val py = ux
                        val shaftHalf = cell * 0.085f
                        val headHalf = cell * 0.27f
                        val headLength = cell * 0.42f
                        val tail = Offset(
                            start.x + (firstDx / firstLength) * cell * 0.04f,
                            start.y + (firstDy / firstLength) * cell * 0.04f,
                        )
                        val tip = Offset(end.x - ux * cell * 0.02f, end.y - uy * cell * 0.02f)
                        val base = Offset(tip.x - ux * headLength, tip.y - uy * headLength)
                        val shaft = Path().apply {
                            moveTo(tail.x, tail.y)
                            lineTo(elbow.x, elbow.y)
                            lineTo(base.x, base.y)
                        }
                        drawPath(
                            path = shaft,
                            color = arrowColor,
                            style = Stroke(
                                width = shaftHalf * 2f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                        val head = Path().apply {
                            moveTo(base.x + px * headHalf, base.y + py * headHalf)
                            lineTo(tip.x, tip.y)
                            lineTo(base.x - px * headHalf, base.y - py * headHalf)
                            close()
                        }
                        drawPath(head, arrowColor)
                    }
                } else {
                    val dx = end.x - start.x
                    val dy = end.y - start.y
                    val length = hypot(dx, dy)
                    if (length > 1f) {
                        val ux = dx / length
                        val uy = dy / length
                        val px = -uy
                        val py = ux
                        val shaftHalf = cell * 0.085f
                        val headHalf = cell * 0.27f
                        val headLength = cell * 0.42f
                        val tail = Offset(start.x + ux * cell * 0.04f, start.y + uy * cell * 0.04f)
                        val tip = Offset(end.x - ux * cell * 0.02f, end.y - uy * cell * 0.02f)
                        val base = Offset(tip.x - ux * headLength, tip.y - uy * headLength)
                        val arrow = Path().apply {
                            moveTo(tail.x + px * shaftHalf, tail.y + py * shaftHalf)
                            lineTo(base.x + px * shaftHalf, base.y + py * shaftHalf)
                            lineTo(base.x + px * headHalf, base.y + py * headHalf)
                            lineTo(tip.x, tip.y)
                            lineTo(base.x - px * headHalf, base.y - py * headHalf)
                            lineTo(base.x - px * shaftHalf, base.y - py * shaftHalf)
                            lineTo(tail.x - px * shaftHalf, tail.y - py * shaftHalf)
                            close()
                        }
                        drawPath(arrow, arrowColor)
                    }
                }
            }

            // Classification badge (!!, ★, ✓, ?!, ?, ??) on the destination square.
            val badgeText = lastMoveLabel?.let(::labelBadgeText)
            if (badgeText != null && lastTo != null) {
                val cx = gridX + (viewCol(lastTo, flipped) + 1f) * cell - cell * 0.06f
                val cy = gridY + viewRow(lastTo, flipped) * cell + cell * 0.06f
                val r = cell * 0.20f
                val badgeColor = colors.labelHighlight(lastMoveLabel)
                drawCircle(color = Color.White, radius = r + cell * 0.035f, center = Offset(cx, cy))
                drawCircle(color = badgeColor, radius = r, center = Offset(cx, cy))
                val badgeStyle = TextStyle(
                    fontFamily = FontFamily.Default,
                    fontWeight = FontWeight.Bold,
                    fontSize = (if (badgeText.length > 1) cell * 0.21f else cell * 0.27f).toSp(),
                )
                val badgeLayout = textMeasurer.measure(badgeText, style = badgeStyle)
                drawText(
                    textLayoutResult = badgeLayout,
                    color = Color.White,
                    topLeft = Offset(
                        cx - badgeLayout.size.width / 2f,
                        cy - badgeLayout.size.height / 2f,
                    ),
                )
            }
        }
    }
}

@Composable
fun EvalBar(
    whiteWinPercent: Double,
    flipped: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(50)
    val target = (whiteWinPercent.coerceIn(0.0, 100.0) / 100.0).toFloat()
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "evalBarFraction",
    )
    val whitePct = (target * 100f).roundToInt()
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.evalBarDark)
            .semantics {
                contentDescription = "Evaluation bar"
                stateDescription = "White $whitePct percent, Black ${100 - whitePct} percent"
            }
    ) {
        // White grows from White's side of the board; the remaining dark grey
        // segment is Black's share from Black's side.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(fraction)
                .align(if (flipped) Alignment.TopCenter else Alignment.BottomCenter)
                .background(colors.evalBarLight)
        )
        // Thin halfway reference line at 50%.
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.muted.copy(alpha = 0.65f))
        )
    }
}

@Composable
fun BoardWithEvalBar(
    board: ChessBoard,
    flipped: Boolean,
    whiteWinPercent: Double,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    legalTargets: List<ChessMove> = emptyList(),
    lastMoveUci: String? = null,
    lastMoveLabel: String? = null,
    bestMoveUci: String? = null,
    interactive: Boolean = true,
    frameless: Boolean = false,
    skin: BoardSkin? = null,
    onSquareTap: (Int) -> Unit = {},
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val barWidth = 14.dp
        val gap = 10.dp
        val boardSize = maxWidth - barWidth - gap
        Row(modifier = Modifier.size(width = maxWidth, height = boardSize)) {
            EvalBar(
                whiteWinPercent = whiteWinPercent,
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
                lastMoveLabel = lastMoveLabel,
                bestMoveUci = bestMoveUci,
                interactive = interactive,
                skin = skin,
                onSquareTap = onSquareTap,
            )
        }
    }
}
