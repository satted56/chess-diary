package com.chessdiary.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.chessdiary.app.BOARD_MODE_ENGINE
import com.chessdiary.app.BoardState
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
    onChoosePromotion: (Char) -> Unit,
    onCancelPromotion: () -> Unit,
    onUndo: () -> Unit,
    onReset: () -> Unit,
    onFlip: () -> Unit,
    onAnalyze: () -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { onEnsureEval() }

    val colors = CDTheme.colors
    val board = state.board
    val fen = board.toFen()
    val sideToMove = if (board.sideToMove == 'w') SIDE_WHITE else SIDE_BLACK
    val humanTurn = state.mode != BOARD_MODE_ENGINE || sideToMove == state.playerSide
    val live = state.liveEval?.takeIf { it.fen == fen }
    val lastMove = state.moves.getOrNull(state.viewPly - 1)

    var hintFen by remember { mutableStateOf<String?>(null) }
    var dismissedResultFen by remember { mutableStateOf<String?>(null) }
    var showOptions by remember { mutableStateOf(false) }
    var showAbort by remember { mutableStateOf(false) }

    LaunchedEffect(fen) {
        if (hintFen != null && hintFen != fen) hintFen = null
    }

    val terminal = board.isCheckmate() ||
        board.isStalemate() ||
        board.isInsufficientMaterial() ||
        board.isFiftyMoveRule()
    val resultText = when {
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        val width = maxWidth
        val height = maxHeight
        val labelHeight = 44.dp
        val bottomBarReserve = 96.dp
        // Reference geometry: on a 1080 x 2424 screen the board spans y=784..1864
        // (width 100%, height = width). Scale the vertical position with width.
        val targetBoardTop = width * (784f / 1080f)
        val maxBoardTop = (height - width - bottomBarReserve).coerceAtLeast(0.dp)
        val boardTop = targetBoardTop.coerceAtMost(maxBoardTop)
        val labelTop = (boardTop - labelHeight).coerceAtLeast(0.dp)

        // Top bar: back, "Chess Diary", settings.
        MinimalTopBar(
            title = "Chess Diary",
            onOpenSettings = onOpenSettings,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Only the opponent / turn label above the board.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = labelTop)
                .height(labelHeight),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = opponentLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
            )
        }

        // Full-width square board with no frame/padding; coordinates are drawn
        // inside the squares. Eval bar/eval text/move navigation stay in Analyse.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = boardTop),
        ) {
            ChessBoardView(
                board = board,
                flipped = state.flipped,
                selected = state.selected,
                legalTargets = state.targets,
                lastMoveUci = lastMove,
                bestMoveUci = hintArrow,
                interactive = humanTurn && !terminal,
                frameless = true,
                onSquareTap = onSquareTap,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
        }

        if (state.error != null) {
            Text(
                text = state.error ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 108.dp, start = 20.dp, end = 20.dp),
            )
        }

        // Bottom action bar: Options, Abort, Hint, Undo (icon + label).
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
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
            )
            GameActionButton(
                icon = Icons.Rounded.Close,
                label = "Abort",
                onClick = { showAbort = true },
            )
            GameActionButton(
                icon = Icons.Rounded.Lightbulb,
                label = "Hint",
                active = hintFen == fen,
                onClick = {
                    hintFen = fen
                    onEnsureEval()
                },
            )
            GameActionButton(
                icon = Icons.Rounded.Undo,
                label = "Undo",
                enabled = state.moves.isNotEmpty() && !terminal,
                onClick = onUndo,
            )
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

    if (terminal && dismissedResultFen != fen) {
        AlertDialog(
            onDismissRequest = { dismissedResultFen = fen },
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = resultText,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )
            },
            text = {
                Text(
                    text = "The game has ended.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            },
            confirmButton = {
                PillButton(
                    text = "Rematch",
                    onClick = {
                        dismissedResultFen = fen
                        onReset()
                    },
                    minHeight = 40.dp,
                    horizontalPadding = 16.dp,
                )
            },
            dismissButton = {
                TextButton(onClick = { dismissedResultFen = fen }) {
                    Text("View board", color = colors.text)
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
private fun GameActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
) {
    val colors = CDTheme.colors
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.38f)
            .padding(horizontal = 14.dp, vertical = 8.dp),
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
