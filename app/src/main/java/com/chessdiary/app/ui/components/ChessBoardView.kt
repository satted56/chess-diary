package com.chessdiary.app.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Fraction of the board's side reserved for the coordinate frame on each side. */
private const val FRAME_FRACTION = 0.062f

private const val PI_F = 3.141592653589793f

/** How far a selected piece is lifted, as a fraction of the cell. */
private const val LIFT_FRACTION = 0.07f

/** Drag piece scale while under the finger. */
private const val DRAG_SCALE = 1.18f

/** Shake amplitude (fraction of cell) and duration for an illegal move. */
private const val SHAKE_CELL_FRACTION = 0.035f
private const val SHAKE_DURATION_MS = 260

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
    MoveLabel.GREAT -> "!"
    MoveLabel.BEST -> "★"
    MoveLabel.EXCELLENT -> "✓✓"
    MoveLabel.GOOD -> "✓"
    MoveLabel.INACCURACY -> "?!"
    MoveLabel.MISTAKE -> "?"
    MoveLabel.MISS -> "×"
    MoveLabel.BLUNDER -> "??"
    else -> null
}

/** Whether the piece on [square] belongs to the side whose turn it is. */
private fun isOwnPiece(board: ChessBoard, square: Int): Boolean {
    val piece = board.pieceAt(square)
    return piece != '.' && (board.sideToMove == 'w') == piece.isUpperCase()
}

/**
 * Measures text once per distinct glyph/style and reuses the layout across
 * animation frames, avoiding repeated text shaping inside the draw loop.
 */
private fun cachedTextLayout(
    cache: MutableMap<String, TextLayoutResult>,
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
): TextLayoutResult {
    val key = "$text|${style.fontSize.value}|${style.fontWeight}|${style.fontFamily}|${style.letterSpacing.value}"
    return cache.getOrPut(key) {
        if (cache.size >= 256) cache.clear()
        measurer.measure(text, style = style)
    }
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

/** Current square under a point relative to the grid origin, or null if outside. */
private fun squareAt(
    point: Offset,
    originX: Float,
    originY: Float,
    margin: Float,
    cell: Float,
    flipped: Boolean,
): Int? {
    val side = cell * 8f
    val x = point.x - originX
    val y = point.y - originY
    if (x < 0f || x >= side || y < 0f || y >= side) return null
    val col = floor(x / cell).toInt().coerceIn(0, 7)
    val row = floor(y / cell).toInt().coerceIn(0, 7)
    return squareAtView(col, row, flipped)
}

/** Current square under a point in the element's coordinate space, or null. */
private fun squareAt(
    point: Offset,
    size: IntSize,
    flipped: Boolean,
    frameless: Boolean,
): Int? {
    val side = minOf(size.width, size.height).toFloat()
    if (side <= 0f) return null
    val ox = (size.width - side) / 2f
    val oy = (size.height - side) / 2f
    val margin = if (frameless) 0f else side * FRAME_FRACTION
    val cell = (side - margin * 2f) / 8f
    return squareAt(point - Offset(ox + margin, oy + margin), 0f, 0f, margin, cell, flipped)
}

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
    scale: Float = 1f,
    extraOffset: Offset = Offset.Zero,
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
    val dstSize = (cell * scale).roundToInt().coerceAtLeast(1)
    drawImage(
        image = sheet,
        srcOffset = IntOffset(col * tileW, row * tileH),
        srcSize = IntSize(tileW, tileH),
        dstOffset = IntOffset(
            (center.x - dstSize / 2f + extraOffset.x).roundToInt(),
            (center.y - dstSize / 2f + extraOffset.y).roundToInt(),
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
    layoutCache: MutableMap<String, TextLayoutResult>,
    piecesSheet: ImageBitmap? = null,
    extraOffset: Offset = Offset.Zero,
) {
    if (piecesSheet != null) {
        drawPieceSprite(piecesSheet, piece, center, cell, extraOffset = extraOffset)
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
    val layout = cachedTextLayout(layoutCache, textMeasurer, glyph, style)
    val topLeft = Offset(
        center.x - layout.size.width / 2f + extraOffset.x,
        center.y - layout.size.height / 2f + cell * 0.015f + extraOffset.y,
    )
    val whitePiece = piece.isUpperCase()
    val fill = if (whitePiece) Color(0xFFFFFFFF) else Color(0xFF0A0A0A)
    val outline = if (whitePiece) Color(0xFF0A0A0A) else Color(0xFFF5F5F0)
    val r = cell * 0.032f
    for (ix in -1..1) {
        for (iy in -1..1) {
            if (ix == 0 && iy == 0) continue
            drawText(
                textLayoutResult = layout,
                color = outline,
                topLeft = Offset(topLeft.x + r * ix, topLeft.y + r * iy),
            )
        }
    }
    drawText(textLayoutResult = layout, color = fill, topLeft = topLeft)
}

/** A piece currently being dragged under the finger. */
private data class DragState(
    val square: Int,
    val piece: Char,
    /** Finger position; the piece centre follows this. */
    val center: Offset,
)

/** True when the system animator duration scale is off (reduce motion / animations disabled). */
private fun isReduceMotionEnabled(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
}.getOrDefault(false)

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
    /** Invoked when the user starts dragging a piece on [square] (one-motion select). */
    onSquareSelect: (Int) -> Unit = {},
    /** Invoked when the user drags a piece from [from] and releases over [to] (null = off board / same square). */
    onSquareDragEnd: ((from: Int, to: Int?) -> Unit) = { _, _ -> },
    /** When non-null, the piece on this square shakes briefly (illegal move attempt). */
    shakeSquare: Int? = null,
    /** Incremented to retrigger the shake even when [shakeSquare] stays the same. */
    shakeNonce: Int = 0,
) {
    val colors = CDTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val reduceMotion = remember(context) { isReduceMotionEnabled(context) }
    val resolvedSkin = skin ?: LocalBoardSkin.current
    val boardBitmap = rememberBoardSkinBitmap(resolvedSkin)
    val piecesBitmap = rememberBoardSkinPieces(resolvedSkin)
    val textMeasurer = rememberTextMeasurer()
    val textLayoutCache = remember(textMeasurer, density) { mutableMapOf<String, TextLayoutResult>() }
    val shape = RoundedCornerShape(6.dp)
    val boardSizeState = remember { mutableStateOf<IntSize>(IntSize.Zero) }
    val dragStartSquareState = remember { mutableStateOf<Int?>(null) }
    val dragPositionState = remember { mutableStateOf<Offset>(Offset.Zero) }
    val currentTap by rememberUpdatedState(onSquareTap)
    val currentSelect by rememberUpdatedState(onSquareSelect)
    val currentDragEnd by rememberUpdatedState(onSquareDragEnd)
    val currentBoard by rememberUpdatedState(board)
    val currentFlipped by rememberUpdatedState(flipped)
    val currentFrameless by rememberUpdatedState(frameless)

    // Check pulse animation. The value is read in the draw phase so pulse frames
    // trigger a redraw without recomposing the board.
    val inCheck = remember(board) { board.isInCheck() }
    val checkPulseState = animateFloatAsState(
        targetValue = if (inCheck && !reduceMotion) 1f else 0f,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "checkPulse",
    )

    val lastFrom = remember(lastMoveUci) {
        lastMoveUci?.take(2)?.lowercase()?.let(::parseSquare)
    }
    val lastTo = remember(lastMoveUci) {
        lastMoveUci?.drop(2)?.take(2)?.let(::parseSquare)
    }
    val arrowFrom = remember(bestMoveUci) {
        bestMoveUci?.take(2)?.lowercase()?.let(::parseSquare)
    }
    val arrowTo = remember(bestMoveUci) {
        bestMoveUci?.drop(2)?.take(2)?.let(::parseSquare)
    }

    // Slide the piece from its source square to its destination whenever the
    // displayed last move changes (interactive play and review navigation).
    val moveAnim = remember { Animatable(1f) }
    LaunchedEffect(lastMoveUci, reduceMotion) {
        if (!reduceMotion && lastFrom != null && lastTo != null && lastFrom != lastTo &&
            (lastMoveUci?.length ?: 0) >= 4
        ) {
            moveAnim.snapTo(0f)
            moveAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            )
        } else {
            moveAnim.snapTo(1f)
        }
    }

    // Shake a square briefly when an illegal move attempt is made.
    val shakeAnim = remember { Animatable(0f) }
    LaunchedEffect(shakeSquare, shakeNonce, reduceMotion) {
        if (shakeSquare != null && !reduceMotion) {
            shakeAnim.snapTo(0f)
            shakeAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = SHAKE_DURATION_MS, easing = FastOutSlowInEasing),
            )
        } else {
            shakeAnim.snapTo(0f)
        }
    }

    // Drag state: a piece under the finger. Read only inside draw/callbacks so
    // moving the finger redraws the canvas without recomposing the board.
    val dragState = remember { mutableStateOf<DragState?>(null) }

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
            .onSizeChanged { boardSizeState.value = it }
            .semantics { contentDescription = "Chess board" }
            // Tap gestures in their own pointer input block so they never
            // interfere with drag detection.
            .pointerInput(interactive) {
                if (!interactive) return@pointerInput
                detectTapGestures { offset: Offset ->
                    val sq = squareAt(
                        offset,
                        boardSizeState.value,
                        currentFlipped,
                        currentFrameless,
                    )
                    if (sq != null) {
                        currentTap(sq)
                    }
                }
            }
            // Drag gestures in a separate pointer input block.
            // Keys stay minimal (interactive only) so selection / legal-move
            // updates never cancel an in-progress drag. Live values are read
            // through rememberUpdatedState instead of capturing stale ones.
            .pointerInput(interactive) {
                if (!interactive) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset: Offset ->
                        dragPositionState.value = offset
                        val sq = squareAt(
                            offset,
                            boardSizeState.value,
                            currentFlipped,
                            currentFrameless,
                        )
                        val current = currentBoard
                        if (sq != null && current.pieceAt(sq) != '.' && isOwnPiece(current, sq)) {
                            // One-motion select: select the piece immediately and show its legal dots.
                            currentSelect(sq)
                            dragStartSquareState.value = sq
                        } else {
                            dragStartSquareState.value = null
                        }
                    },
                    onDrag = { change: PointerInputChange, _: Offset ->
                        // Accumulate the drag delta so the piece follows the finger.
                        dragPositionState.value += change.position - change.previousPosition
                        change.consume()
                        val start = dragStartSquareState.value
                        if (start != null) {
                            val piece = currentBoard.pieceAt(start)
                            if (piece != '.') {
                                dragState.value = DragState(start, piece, dragPositionState.value)
                            }
                        }
                    },
                    onDragEnd = {
                        val start = dragStartSquareState.value
                        val endPosition = dragPositionState.value
                        val endSquare = if (start != null) {
                            squareAt(
                                endPosition,
                                boardSizeState.value,
                                currentFlipped,
                                currentFrameless,
                            )
                        } else {
                            null
                        }
                        // Call the move handler BEFORE clearing drag state.
                        if (start != null) {
                            currentDragEnd(start, endSquare)
                        }
                        dragStartSquareState.value = null
                        dragPositionState.value = Offset.Zero
                        dragState.value = null
                    },
                    onDragCancel = {
                        dragStartSquareState.value = null
                        dragPositionState.value = Offset.Zero
                        dragState.value = null
                    },
                )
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
            val shakeProgress = shakeAnim.value
            val checkPulse = checkPulseState.value

            val shakeOff: Offset = if (shakeSquare != null && shakeProgress > 0f && !reduceMotion) {
                val amount = cell * SHAKE_CELL_FRACTION
                val decay = 1f - shakeProgress
                val dx = cos(shakeProgress * 6f * PI_F) * decay * amount
                Offset(dx, 0f)
            } else {
                Offset.Zero
            }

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
                    val layout = cachedTextLayout(textLayoutCache, textMeasurer, rank.toString(), insideStyle)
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
                    val layout = cachedTextLayout(textLayoutCache, textMeasurer, ('A' + file).toString(), insideStyle)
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
                    val layout = cachedTextLayout(textLayoutCache, textMeasurer, ('A' + file).toString(), coordinateStyle)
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
                    val layout = cachedTextLayout(textLayoutCache, textMeasurer, rank.toString(), coordinateStyle)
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
            val highlightColor = if (lastMoveLabel != null) {
                colors.labelHighlight(lastMoveLabel).copy(alpha = 0.62f)
            } else {
                colors.boardHighlight
            }
            if (lastFrom != null) {
                drawRect(
                    color = highlightColor,
                    topLeft = Offset(
                        gridX + viewCol(lastFrom, flipped) * cell,
                        gridY + viewRow(lastFrom, flipped) * cell,
                    ),
                    size = Size(cell, cell),
                )
            }
            if (lastTo != null && lastTo != lastFrom) {
                drawRect(
                    color = highlightColor,
                    topLeft = Offset(
                        gridX + viewCol(lastTo, flipped) * cell,
                        gridY + viewRow(lastTo, flipped) * cell,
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

            // Check hint around the king that is in check (pulses unless reduced motion).
            if (inCheck) {
                val king = board.kingSquare(board.sideToMove == 'w')
                if (king != null) {
                    val pulseFactor = 0.75f + 0.25f * sin(checkPulse * PI_F).toFloat()
                    val center = Offset(
                        gridX + (viewCol(king, flipped) + 0.5f) * cell,
                        gridY + (viewRow(king, flipped) + 0.5f) * cell,
                    )
                    drawCircle(
                        color = colors.boardCheck.copy(alpha = 0.75f + 0.2f * pulseFactor),
                        radius = cell * (0.43f + 0.09f * pulseFactor),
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
            if (animating) {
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
            val currentDragValue = dragState.value
            for (square in 0 until 64) {
                if (animating && (square == lastTo || square == castleRookTo)) continue
                val piece = board.pieceAt(square)
                if (piece == '.') continue
                // Skip the dragged piece: it is drawn under the finger instead.
                if (currentDragValue != null && currentDragValue.square == square) continue

                val center = squareCenter(square, flipped, gridX, gridY, cell)
                var extraOffset = Offset.Zero
                // Selected piece lifts slightly (unless it's the one being dragged).
                if (selected == square && currentDragValue == null) {
                    extraOffset = Offset(0f, -cell * LIFT_FRACTION)
                }
                // Apply shake to pieces on the shaken square.
                if (square == shakeSquare) {
                    extraOffset += shakeOff
                }

                drawPieceGlyph(
                    piece = piece,
                    center = center,
                    cell = cell,
                    textMeasurer = textMeasurer,
                    style = pieceStyle,
                    layoutCache = textLayoutCache,
                    piecesSheet = piecesBitmap,
                    extraOffset = extraOffset,
                )
            }

            // Draw the dragged piece enlarged above the finger.
            val dragValue = currentDragValue
            if (dragValue != null) {
                val center = Offset(dragValue.center.x, dragValue.center.y)
                // Subtle shadow under the dragged piece.
                drawCircle(
                    color = Color(0x30000000),
                    radius = cell * 0.30f * DRAG_SCALE,
                    center = Offset(
                        center.x + cell * 0.02f * DRAG_SCALE,
                        center.y + cell * 0.07f * DRAG_SCALE,
                    ),
                )
                if (piecesBitmap != null) {
                    drawPieceSprite(
                        sheet = piecesBitmap,
                        piece = dragValue.piece,
                        center = center,
                        cell = cell,
                        scale = DRAG_SCALE,
                    )
                } else {
                    drawPieceGlyph(
                        piece = dragValue.piece,
                        center = center,
                        cell = cell,
                        textMeasurer = textMeasurer,
                        style = pieceStyle,
                        layoutCache = textLayoutCache,
                        piecesSheet = null,
                    )
                }
            }

            // Sliding piece (plus castling rook) while the move animation runs.
            if (animating) {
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
                    var slideExtra = Offset.Zero
                    if (lastTo == shakeSquare) slideExtra += shakeOff
                    drawCircle(
                        color = Color(0x22000000),
                        radius = cell * 0.30f,
                        center = Offset(center.x + cell * 0.02f, center.y + cell * 0.07f),
                    )
                    drawPieceGlyph(movedPiece, center, cell, textMeasurer, pieceStyle, textLayoutCache, piecesBitmap, slideExtra)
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
                        drawPieceGlyph(rook, center, cell, textMeasurer, pieceStyle, textLayoutCache, piecesBitmap)
                    }
                }
            }

            // Best-move arrow: chunky translucent cyan arrow like chess.com.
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
                val badgeLayout = cachedTextLayout(textLayoutCache, textMeasurer, badgeText, badgeStyle)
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
    onSquareSelect: (Int) -> Unit = {},
    onSquareDragEnd: ((from: Int, to: Int?) -> Unit) = { _, _ -> },
    shakeSquare: Int? = null,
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
                frameless = frameless,
                skin = skin,
                onSquareTap = onSquareTap,
                onSquareSelect = onSquareSelect,
                onSquareDragEnd = onSquareDragEnd,
                shakeSquare = shakeSquare,
            )
        }
    }
}
