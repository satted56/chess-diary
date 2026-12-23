package com.chessdiary.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.NavigateBefore
import androidx.compose.material.icons.rounded.NavigateNext
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessdiary.app.BoardState
import com.chessdiary.app.ui.components.BoardWithEvalBar
import com.chessdiary.app.ui.components.CircleIconButton
import com.chessdiary.app.ui.components.InfoPill
import com.chessdiary.app.ui.components.OutlineCard
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.PillKind
import com.chessdiary.app.ui.components.SectionLabel
import com.chessdiary.app.ui.theme.CDTheme
import kotlin.math.abs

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
    onFirst: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onLast: () -> Unit,
    onJump: (Int) -> Unit,
    onAnalyze: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { onEnsureEval() }

    val colors = CDTheme.colors
    val board = state.board
    val fen = board.toFen()
    val live = state.liveEval?.takeIf { it.fen == fen }
    val lastMove = state.moves.getOrNull(state.viewPly - 1)
    val whiteToMove = board.sideToMove == 'w'
    val topSide = if (state.flipped) "White" else "Black"
    val bottomSide = if (state.flipped) "Black" else "White"
    val isViewingHistory = state.viewPly < state.moves.size

    val status = when {
        board.isCheckmate() -> "Checkmate · ${if (whiteToMove) "Black" else "White"} wins"
        board.isStalemate() -> "Draw · stalemate"
        board.isInsufficientMaterial() -> "Draw · insufficient material"
        board.isFiftyMoveRule() -> "Draw · fifty-move rule"
        board.isInCheck() -> "${if (whiteToMove) "White" else "Black"} to move · check"
        else -> "${if (whiteToMove) "White" else "Black"} to move"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel("Interactive board")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isViewingHistory) "Viewing move ${state.viewPly} of ${state.moves.size}" else "Play a game",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.text,
                )
            }
            if (isViewingHistory) {
                PillButton(
                    text = "Return to live",
                    onClick = onLast,
                    kind = PillKind.Secondary,
                    minHeight = 38.dp,
                    horizontalPadding = 14.dp,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = topSide,
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
            )
            Spacer(Modifier.weight(1f))
            if (state.evaluating) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.5.dp,
                        color = colors.muted,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Thinking…",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                }
            } else if (live != null) {
                Text(
                    text = "Eval ${live.evalText}" + if (live.depth > 0) " · depth ${live.depth}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            } else {
                Text(
                    text = "Eval —",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        BoardWithEvalBar(
            board = board,
            flipped = state.flipped,
            winWhite = live?.winWhite ?: 50.0,
            selected = state.selected,
            legalTargets = state.targets,
            lastMoveUci = lastMove,
            bestMoveUci = live?.bestMoveUci,
            interactive = true,
            onSquareTap = onSquareTap,
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = bottomSide,
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall,
                color = if (board.isInCheck()) colors.error else colors.muted,
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(
                icon = Icons.Rounded.FirstPage,
                contentDescription = "First move",
                onClick = onFirst,
                enabled = state.viewPly > 0,
                size = 42.dp,
            )
            CircleIconButton(
                icon = Icons.Rounded.NavigateBefore,
                contentDescription = "Previous move",
                onClick = onPrev,
                enabled = state.viewPly > 0,
                size = 42.dp,
            )
            CircleIconButton(
                icon = Icons.Rounded.NavigateNext,
                contentDescription = "Next move",
                onClick = onNext,
                enabled = state.viewPly < state.moves.size,
                size = 42.dp,
            )
            CircleIconButton(
                icon = Icons.Rounded.LastPage,
                contentDescription = "Last move",
                onClick = onLast,
                enabled = state.viewPly < state.moves.size,
                size = 42.dp,
            )
            CircleIconButton(
                icon = Icons.Rounded.ScreenRotation,
                contentDescription = "Flip board",
                onClick = onFlip,
                size = 42.dp,
            )
            CircleIconButton(
                icon = Icons.Rounded.Undo,
                contentDescription = "Undo last move",
                onClick = onUndo,
                enabled = state.moves.isNotEmpty(),
                size = 42.dp,
            )
        }

        if (state.error != null) {
            Spacer(Modifier.height(14.dp))
            ErrorBanner(state.error)
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillButton(
                text = "Analyse game",
                onClick = onAnalyze,
                enabled = state.moves.isNotEmpty(),
                icon = Icons.Rounded.PlayArrow,
                modifier = Modifier.weight(1f),
            )
            PillButton(
                text = "Reset",
                onClick = onReset,
                enabled = state.moves.isNotEmpty(),
                kind = PillKind.Secondary,
                modifier = Modifier.width(104.dp),
                horizontalPadding = 12.dp,
            )
        }

        Spacer(Modifier.height(18.dp))

        OutlineCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Moves")
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (state.moves.isEmpty()) "0 plies" else "${state.viewPly} / ${state.moves.size} plies",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }
            Spacer(Modifier.height(12.dp))
            if (state.sanMoves.isEmpty()) {
                Text(
                    text = "Tap a piece to see legal moves. The eval bar and best-move arrow update after every move.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(state.sanMoves) { index, san ->
                        val ply = index + 1
                        val selected = ply == state.viewPly
                        val moveNumber = index / 2 + 1
                        val label = if (index % 2 == 0) "$moveNumber. $san" else san
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) colors.primary else colors.surfaceMuted)
                                .border(1.dp, if (selected) colors.primary else colors.border, RoundedCornerShape(50))
                                .clickable(role = Role.Button) { onJump(ply) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (selected) colors.onPrimary else colors.text,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        if (live != null && !state.evaluating) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                InfoPill(
                    text = "White win chance ${"%.0f".format(live.winWhite)}% · best ${live.bestMoveUci ?: "—"}"
                )
            }
        }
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
                            text = "$name  (${piece})",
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
