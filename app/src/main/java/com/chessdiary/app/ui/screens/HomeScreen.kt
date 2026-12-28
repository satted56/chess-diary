package com.chessdiary.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessdiary.app.BoardState
import com.chessdiary.app.ChessComUiState
import com.chessdiary.app.PgnUiState
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.data.FetchedGame
import com.chessdiary.app.ui.components.LabelChip
import com.chessdiary.app.ui.components.MinimalTextField
import com.chessdiary.app.ui.components.OutlineCard
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.PillKind
import com.chessdiary.app.ui.components.ResultBadge
import com.chessdiary.app.ui.components.SectionLabel
import com.chessdiary.app.ui.components.SegmentedControl
import com.chessdiary.app.ui.components.formatDateSeconds
import com.chessdiary.app.ui.components.formatSide
import com.chessdiary.app.ui.components.formatTimeClass
import com.chessdiary.app.ui.components.isTablet
import com.chessdiary.app.ui.theme.CDTheme

@Composable
fun HomeScreen(
    chessCom: ChessComUiState,
    pgn: PgnUiState,
    board: BoardState,
    onUsernameChange: (String) -> Unit,
    onFetchChessCom: () -> Unit,
    onAnalyzeChessCom: (FetchedGame) -> Unit,
    onPgnChange: (String) -> Unit,
    onPgnPerspectiveChange: (String) -> Unit,
    onAnalyzePgn: () -> Unit,
    onOpenBoard: () -> Unit,
    onAnalyzeBoard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val twoColumns = isTablet()
    val tabStateHolder = rememberSaveableStateHolder()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1000.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp),
            ) {
                Column(modifier = Modifier.padding(bottom = 2.dp)) {
                    SectionLabel("On-device chess review")
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Understand every move you play.",
                        style = MaterialTheme.typography.headlineMedium,
                        color = CDTheme.colors.text,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Stockfish chess engine",
                        style = MaterialTheme.typography.bodyLarge,
                        color = CDTheme.colors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(14.dp))
                SegmentedControl(
                    options = listOf("chess.com", "Paste PGN", "Board"),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                )
            }

            AnimatedContent(
                targetState = tab,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    (
                        fadeIn(
                            animationSpec = tween(
                                durationMillis = 170,
                                delayMillis = 20,
                                easing = FastOutSlowInEasing,
                            )
                        ) + slideInHorizontally(
                            animationSpec = tween(
                                durationMillis = 210,
                                easing = FastOutSlowInEasing,
                            )
                        ) { width -> (width / 14) * direction }
                    ) togetherWith (
                        fadeOut(
                            animationSpec = tween(
                                durationMillis = 110,
                                easing = FastOutSlowInEasing,
                            )
                        ) + slideOutHorizontally(
                            animationSpec = tween(
                                durationMillis = 170,
                                easing = FastOutSlowInEasing,
                            )
                        ) { width -> -(width / 18) * direction }
                    )
                },
                contentAlignment = Alignment.TopCenter,
                label = "homeTabContent",
            ) { currentTab ->
                tabStateHolder.SaveableStateProvider(currentTab) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = rememberLazyListState(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 14.dp,
                            bottom = 32.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        when (currentTab) {
                            0 -> chessComSection(
                                state = chessCom,
                                onUsernameChange = onUsernameChange,
                                onFetch = onFetchChessCom,
                                onAnalyze = onAnalyzeChessCom,
                                twoColumns = twoColumns,
                            )
                            1 -> pgnSection(
                                state = pgn,
                                onChange = onPgnChange,
                                onPerspective = onPgnPerspectiveChange,
                                onAnalyze = onAnalyzePgn,
                            )
                            else -> boardSection(
                                state = board,
                                onOpenBoard = onOpenBoard,
                                onAnalyzeBoard = onAnalyzeBoard,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.chessComSection(
    state: ChessComUiState,
    onUsernameChange: (String) -> Unit,
    onFetch: () -> Unit,
    onAnalyze: (FetchedGame) -> Unit,
    twoColumns: Boolean,
) {
    item {
        OutlineCard {
            SectionLabel("chess.com username")
            Spacer(Modifier.height(10.dp))
            MinimalTextField(
                value = state.username,
                onValueChange = onUsernameChange,
                placeholder = "e.g. hikaru",
                singleLine = true,
                isError = state.error != null && state.games.isEmpty() && !state.loading,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrect = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = { onFetch() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            PillButton(
                text = if (state.loading) "Loading games…" else "Find recent games",
                onClick = onFetch,
                enabled = !state.loading,
                icon = if (state.loading) null else Icons.Rounded.Search,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.loading) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = CDTheme.colors.muted,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Fetching the latest month of games…",
                        style = MaterialTheme.typography.bodySmall,
                        color = CDTheme.colors.muted,
                    )
                }
            }
        }
    }

    if (state.error != null && !state.loading) {
        item {
            ErrorBanner(state.error)
        }
    }

    if (state.games.isNotEmpty() && !state.loading) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionLabel("Recent games")
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${state.games.size} found",
                    style = MaterialTheme.typography.bodySmall,
                    color = CDTheme.colors.muted,
                )
            }
        }
        if (twoColumns) {
            val rows = state.games.chunked(2)
            items(
                rows,
                key = { row -> "${row.first().url}-${row.first().endTime}-${row.first().pgn.hashCode()}" },
            ) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEach { game ->
                        Box(Modifier.weight(1f)) {
                            ChessComGameCard(game = game, onAnalyze = { onAnalyze(game) })
                        }
                    }
                    if (row.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(state.games, key = { "${it.url}-${it.endTime}-${it.pgn.hashCode()}" }) { game ->
                ChessComGameCard(game = game, onAnalyze = { onAnalyze(game) })
            }
        }
    }
}

private fun LazyListScope.pgnSection(
    state: PgnUiState,
    onChange: (String) -> Unit,
    onPerspective: (String) -> Unit,
    onAnalyze: () -> Unit,
) {
    item {
        OutlineCard {
            SectionLabel("PGN")
            Spacer(Modifier.height(10.dp))
            MinimalTextField(
                value = state.text,
                onValueChange = onChange,
                placeholder = "Paste a PGN here…\n\n[White \"…\"]\n1. e4 e5 2. Nf3 Nc6 …",
                singleLine = false,
                minLines = 8,
                isError = state.error != null,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Copy a game from chess.com, Lichess, or any PGN export. Comments and variations are ignored.",
                style = MaterialTheme.typography.bodySmall,
                color = CDTheme.colors.muted,
            )
            Spacer(Modifier.height(18.dp))
            SectionLabel("Review from")
            Spacer(Modifier.height(8.dp))
            SegmentedControl(
                options = listOf("White", "Black"),
                selectedIndex = if (state.perspective == SIDE_BLACK) 1 else 0,
                onSelect = { index -> onPerspective(if (index == 0) SIDE_WHITE else SIDE_BLACK) },
            )
            if (state.error != null) {
                Spacer(Modifier.height(12.dp))
                ErrorBanner(state.error)
            }
            Spacer(Modifier.height(16.dp))
            PillButton(
                text = "Analyse PGN",
                onClick = onAnalyze,
                icon = Icons.Rounded.Analytics,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun LazyListScope.boardSection(
    state: BoardState,
    onOpenBoard: () -> Unit,
    onAnalyzeBoard: () -> Unit,
) {
    item {
        OutlineCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(CDTheme.colors.surfaceMuted),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = null,
                        tint = CDTheme.colors.text,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = "Play it out on the board",
                        style = MaterialTheme.typography.titleMedium,
                        color = CDTheme.colors.text,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (state.moves.isEmpty()) {
                            "Make moves move by move, then review the whole game."
                        } else {
                            "${state.moves.size} ${if (state.moves.size == 1) "ply" else "plies"} recorded on the board."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = CDTheme.colors.muted,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            PillButton(
                text = "Open board",
                onClick = onOpenBoard,
                icon = Icons.Rounded.ChevronRight,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.moves.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = "Analyse board game",
                    onClick = onAnalyzeBoard,
                    kind = PillKind.Secondary,
                    icon = Icons.Rounded.Analytics,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    item {
        OutlineCard {
            SectionLabel("How the review works")
            Spacer(Modifier.height(14.dp))
            InfoRow("1", "Fetch or paste a game", "chess.com archives, a PGN, or board moves.")
            Spacer(Modifier.height(12.dp))
            InfoRow("2", "Stockfish checks every move", "Depth 12, best move arrows and win probability.")
            Spacer(Modifier.height(12.dp))
            InfoRow("3", "Read the review", "Accuracy, move labels, worst moves and phase stats.")
        }
    }
}

@Composable
private fun InfoRow(step: String, title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .border(1.dp, CDTheme.colors.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = CDTheme.colors.text,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = CDTheme.colors.text,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = CDTheme.colors.muted,
            )
        }
    }
}

@Composable
private fun ChessComGameCard(game: FetchedGame, onAnalyze: () -> Unit) {
    val colors = CDTheme.colors
    val outcomeColor = when (game.outcome) {
        "win" -> colors.labelBest
        "loss" -> colors.labelBlunder
        else -> colors.muted
    }
    OutlineCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = game.opening,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = game.outcome.replaceFirstChar { it.uppercase() },
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(outcomeColor.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = outcomeColor,
            )
        }
        Spacer(Modifier.height(12.dp))

        PlayerLine(
            side = "White",
            name = game.whiteName,
            rating = game.whiteRating,
            you = game.userColor == SIDE_WHITE,
        )
        Spacer(Modifier.height(5.dp))
        PlayerLine(
            side = "Black",
            name = game.blackName,
            rating = game.blackRating,
            you = game.userColor == SIDE_BLACK,
        )

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val meta = buildList {
                if (game.timeClass.isNotBlank()) add(formatTimeClass(game.timeClass))
                add(if (game.rated) "Rated" else "Casual")
                game.moveCount?.let { add("${(it + 1) / 2} moves") }
                formatDateSeconds(game.endTime).takeIf { it.isNotBlank() }?.let(::add)
            }.joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            ResultBadge(game.result)
        }

        Spacer(Modifier.height(14.dp))
        PillButton(
            text = "Analyse game",
            onClick = onAnalyze,
            kind = PillKind.Secondary,
            icon = Icons.Rounded.Analytics,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 44.dp,
        )
    }
}

@Composable
private fun PlayerLine(side: String, name: String, rating: Int?, you: Boolean) {
    val colors = CDTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (side == "White") colors.text else colors.muted),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (you) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (rating != null) {
            Spacer(Modifier.width(7.dp))
            Text(
                text = "($rating)",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        if (you) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = "you",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, colors.border, RoundedCornerShape(50))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.error.copy(alpha = 0.08f))
            .border(1.dp, colors.error.copy(alpha = 0.28f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
        )
    }
}
