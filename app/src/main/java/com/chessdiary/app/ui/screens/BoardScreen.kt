package com.chessdiary.app.ui.screens

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chessdiary.app.BOARD_MODE_ENGINE
import com.chessdiary.app.BoardState
import com.chessdiary.app.formatClockTime
import com.chessdiary.app.isLowClockTime
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.ui.components.ChessBoardView
import com.chessdiary.app.ui.components.MinimalTopBar
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.PillKind
import com.chessdiary.app.ui.theme.CDTheme

/**
 * Full-screen in-game board. The settings/setup live on the separate "board" route;
 * this screen only shows the match itself: top bar, opponent label, board and the
 * bottom action bar.
 */
@Composable
fun BoardScreen(
    state: BoardState,
    onEnsureEval: () -> Unit,
    onSquareTap: (Int) -> Unit,
    /** Invoked when the user starts dragging a piece on [square] (one-motion select). */
    onSquareSelect: (Int) -> Unit,
    /** Invoked when the user drags a piece from [from] and releases over [to] (null = off board / same square). */
    onBoardDragEnd: ((from: Int, to: Int?) -> Unit) = { _, _ -> },
    onChoosePromotion: (Char) -> Unit,
    onCancelPromotion: () -> Unit,
    onUndo: () -> Unit,
    onReset: () -> Unit,
    onFlip: () -> Unit,
    onAnalyze: () -> Unit,
    onToggleClockPause: () -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }
    LaunchedEffect(Unit) { onEnsureEval() }

    val colors = CDTheme.colors
    val board = state.board
    val fen = board.toFen()
    val sideToMove = if (board.sideToMove == 'w') SIDE_WHITE else SIDE_BLACK
    val humanTurn = state.mode != BOARD_MODE_ENGINE || sideToMove == state.playerSide
    val live = state.liveEval?.takeIf { it.fen == fen }
    val lastMove = state.moves.getOrNull(state.viewPly - 1)
    val clock = state.clock
    val clockEnabled = clock.enabled
    val clockNow = clock.nowMs
    val topSide = if (state.flipped) SIDE_WHITE else SIDE_BLACK
    val bottomSide = if (state.flipped) SIDE_BLACK else SIDE_WHITE
    val topRemaining = clock.remainingMs(topSide, clockNow)
    val bottomRemaining = clock.remainingMs(bottomSide, clockNow)

    var hintFen by remember { mutableStateOf<String?>(null) }
    var dismissedResultFen by remember { mutableStateOf<String?>(null) }
    var showOptions by remember { mutableStateOf(false) }
    var showAbort by remember { mutableStateOf(false) }
    var shakeSquare by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(fen) {
        if (hintFen != null && hintFen != fen) hintFen = null
    }

    val boardTerminal = board.isCheckmate() ||
        board.isStalemate() ||
        board.isInsufficientMaterial() ||
        board.isFiftyMoveRule()
    val terminal = boardTerminal || (clockEnabled && clock.finished)
    val resultText = when {
        clockEnabled && clock.finished && clock.outcome != null -> clock.outcome
        board.isCheckmate() -> "Checkmate · ${if (board.sideToMove == 'w') "Black" else "White"} wins"
        board.isStalemate() -> "Draw · stalemate"
        board.isInsufficientMaterial() -> "Draw · insufficient material"
        board.isFiftyMoveRule() -> "Draw · fifty-move rule"
        else -> ""
    }

    // In Stockfish games the opponent label stays "Stockfish" (or the selected side
    // name for two-player games).
    val opponentLabel = if (state.mode == BOARD_MODE_ENGINE) {
        "Stockfish"
    } else {
        if (board.sideToMove == 'w') "White" else "Black"
    }

    val hintArrow = if (hintFen == fen) live?.bestMoveUci else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: back, "Chess Diary", settings.
            MinimalTopBar(
                title = "Chess Diary",
                onOpenSettings = onOpenSettings,
                onBack = onBack,
            )

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val labelHeight = 44.dp
                val groupGap = 12.dp
                val bottomItemHeight = if (clockEnabled) labelHeight else 0.dp
                val groupChrome = labelHeight + groupGap +
                    (if (clockEnabled) groupGap + bottomItemHeight else 0.dp)
                // Keep the board square and shrink it on short screens so the
                // whole clock/board group fits without overlapping anything.
                val boardSide = minOf(maxWidth, (maxHeight - groupChrome).coerceAtLeast(0.dp))

                // Top clock (or opponent label), board and bottom clock form one
                // group, centred between the header and the bottom action bar.
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (clockEnabled) {
                        // Top player's clock, on that player's side of the board.
                        PlayerClockCard(
                            side = topSide,
                            remainingMs = topRemaining,
                            active = clock.activeSide == topSide && !clock.finished,
                            paused = clock.paused,
                            finished = clock.finished,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .height(labelHeight),
                        )
                    } else {
                        // Only the opponent / turn label above the board.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(labelHeight),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = opponentLabel,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text,
                            )
                        }
                    }

                    Spacer(Modifier.height(groupGap))

                    // Full-width square board on regular screens; centred and
                    // shrunk when vertical space is tight.
                    ChessBoardView(
                        board = board,
                        flipped = state.flipped,
                        selected = state.selected,
                        legalTargets = state.targets,
                        lastMoveUci = lastMove,
                        bestMoveUci = hintArrow,
                        interactive = humanTurn && !terminal && !(clockEnabled && clock.paused),
                        frameless = true,
                        onSquareTap = onSquareTap,
                        onSquareSelect = onSquareSelect,
                        onSquareDragEnd = { from, to ->
                            Log.d("BoardScreen", "onSquareDragEnd from=$from to=$to targets=${state.targets.map { it.uci() }}")
                            if (to == null) {
                                shakeSquare = from
                            } else {
                                val move = state.targets.firstOrNull { it.from == from && it.to == to }
                                if (move != null) {
                                    onBoardDragEnd(from, to)
                                    shakeSquare = null
                                    Log.d("BoardScreen", "onSquareDragEnd moveAccepted=true move=${move.uci()}")
                                } else {
                                    shakeSquare = from
                                    Log.d("BoardScreen", "onSquareDragEnd moveAccepted=false no legal move from=$from to=$to")
                                }
                            }
                        },
                        shakeSquare = shakeSquare,
                        modifier = Modifier.size(boardSide),
                    )

                    if (clockEnabled) {
                        Spacer(Modifier.height(groupGap))
                        // Bottom player's clock, on that player's side of the board.
                        PlayerClockCard(
                            side = bottomSide,
                            remainingMs = bottomRemaining,
                            active = clock.activeSide == bottomSide && !clock.finished,
                            paused = clock.paused,
                            finished = clock.finished,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .height(labelHeight),
                        )
                    }
                }

                if (state.error != null) {
                    Text(
                        text = state.error ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
            }

            // Bottom action bar: Options, Abort, Hint, Undo (icon + label), plus
            // Pause/Resume when a two-player clock is active.
            val actionPadding = if (clockEnabled) 8.dp else 14.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameActionButton(
                    icon = Icons.Rounded.Tune,
                    label = "Options",
                    onClick = { showOptions = true },
                    horizontalPadding = actionPadding,
                )
                GameActionButton(
                    icon = Icons.Rounded.Close,
                    label = "Abort",
                    onClick = { showAbort = true },
                    horizontalPadding = actionPadding,
                )
                if (clockEnabled) {
                    GameActionButton(
                        icon = if (clock.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        label = if (clock.paused) "Resume" else "Pause",
                        active = clock.paused,
                        enabled = !clock.finished,
                        onClick = onToggleClockPause,
                        horizontalPadding = actionPadding,
                    )
                }
                GameActionButton(
                    icon = Icons.Rounded.Lightbulb,
                    label = "Hint",
                    active = hintFen == fen,
                    onClick = {
                        hintFen = fen
                        onEnsureEval()
                    },
                    horizontalPadding = actionPadding,
                )
                GameActionButton(
                    icon = Icons.Rounded.Undo,
                    label = "Undo",
                    enabled = state.moves.isNotEmpty() && !terminal && !(clockEnabled && clock.paused),
                    onClick = onUndo,
                    horizontalPadding = actionPadding,
                )
            }

            // Animated result card overlaid at the bottom when the game ends.
            if (terminal && dismissedResultFen != fen) {
                AnimatedVisibility(
                    visible = terminal && dismissedResultFen != fen,
                    enter = fadeIn(tween<Float>(durationMillis = 250)),
                    exit = fadeOut(tween<Float>(durationMillis = 180)),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 32.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                                .padding(vertical = 20.dp, horizontal = 24.dp),
                        ) {
                            Text(
                                text = resultText,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "The game has ended.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                            Spacer(Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                PillButton(
                                    text = "Rematch",
                                    onClick = {
                                        dismissedResultFen = fen
                                        onReset()
                                    },
                                    modifier = Modifier.weight(1f),
                                    minHeight = 44.dp,
                                )
                                PillButton(
                                    text = "View board",
                                    kind = PillKind.Secondary,
                                    onClick = { dismissedResultFen = fen },
                                    modifier = Modifier.weight(1f),
                                    minHeight = 44.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOptions) {
        AlertDialog(
            onDismissRequest = { showOptions = false },
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Options",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(
                        text = "Flip board",
                        onClick = {
                            onFlip()
                            showOptions = false
                        },
                        kind = PillKind.Secondary,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 44.dp,
                    )
                    PillButton(
                        text = "Restart game",
                        onClick = {
                            showOptions = false
                            onReset()
                        },
                        kind = PillKind.Secondary,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 44.dp,
                    )
                    PillButton(
                        text = "Analyse game",
                        onClick = {
                            showOptions = false
                            onAnalyze()
                        },
                        enabled = state.moves.isNotEmpty(),
                        kind = PillKind.Secondary,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 44.dp,
                    )
                    PillButton(
                        text = "Board settings",
                        onClick = {
                            showOptions = false
                            onBack()
                        },
                        kind = PillKind.Secondary,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 44.dp,
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showOptions = false }) {
                    Text("Close", color = colors.text)
                }
            },
        )
    }

    if (showAbort) {
        AlertDialog(
            onDismissRequest = { showAbort = false },
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Abort game?",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )
            },
            text = {
                Text(
                    text = "You will return to board settings. This game will not be saved.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            },
            confirmButton = {
                PillButton(
                    text = "Abort",
                    onClick = {
                        showAbort = false
                        onBack()
                    },
                    kind = PillKind.Danger,
                    minHeight = 40.dp,
                    horizontalPadding = 16.dp,
                )
            },
            dismissButton = {
                TextButton(onClick = { showAbort = false }) {
                    Text("Cancel", color = colors.text)
                }
            },
        )
    }

    val prompt = state.promotion
    if (prompt != null) {
        AlertDialog(
            onDismissRequest = onCancelPromotion,
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Promote pawn",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        'Q' to "Queen",
                        'R' to "Rook",
                        'B' to "Bishop",
                        'N' to "Knight",
                    ).forEach { (piece, name) ->
                        PillButton(
                            text = "$name  ($piece)",
                            onClick = { onChoosePromotion(piece) },
                            kind = PillKind.Secondary,
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 44.dp,
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onCancelPromotion) {
                    Text("Cancel", color = colors.text)
                }
            },
        )
    }
}

@Composable
private fun PlayerClockCard(
    side: String,
    remainingMs: Long,
    active: Boolean,
    paused: Boolean,
    finished: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val lowTime = isLowClockTime(remainingMs)
    val pulseState = animateFloatAsState(
        if (active && !paused) 1f else 0f,
        infiniteRepeatable(tween<Float>(durationMillis = 900), RepeatMode.Reverse),
    )
    val pulse = pulseState.value
    val borderColor = when {
        active && lowTime -> colors.error
        active -> colors.primary
        else -> colors.border
    }
    val background = when {
        active && lowTime -> colors.error.copy(alpha = 0.10f + 0.05f * pulse)
        active -> colors.primary.copy(alpha = 0.10f + 0.05f * pulse)
        else -> colors.surface
    }
    val status = when {
        active && paused -> "Paused"
        active -> "To move"
        finished && remainingMs == 0L -> "Out of time"
        else -> null
    }
    Row(
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(if (active) 1.5.dp else 1.dp, borderColor, shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = side,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (active) colors.text else colors.muted,
                maxLines = 1,
            )
            if (status != null) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active && lowTime) colors.error else if (active) colors.primary else colors.muted,
                    maxLines = 1,
                )
            }
        }
        Text(
            text = formatClockTime(remainingMs),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = if (lowTime) colors.error else colors.text,
            maxLines = 1,
        )
    }
}

@Composable
private fun GameActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
    horizontalPadding: Dp = 14.dp,
) {
    val colors = CDTheme.colors
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) colors.primary else colors.text,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (active) colors.primary else colors.text,
            maxLines = 1,
        )
    }
}
