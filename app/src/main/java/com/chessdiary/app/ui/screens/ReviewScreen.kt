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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessdiary.app.MoveFeedback
import com.chessdiary.app.ReviewEvalState
import com.chessdiary.app.analysis.AnalysisCodec
import com.chessdiary.app.analysis.AnalysisLogic
import com.chessdiary.app.analysis.AnalysisResult
import com.chessdiary.app.analysis.BoardOutcome
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.MoveAnalysis
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.analysis.SideSummary
import com.chessdiary.app.data.db.SavedGameEntity
import com.chessdiary.app.ui.components.BoardWithEvalBar
import com.chessdiary.app.ui.components.CircleIconButton
import com.chessdiary.app.ui.components.LabelChip
import com.chessdiary.app.ui.components.MinimalTopBar
import com.chessdiary.app.ui.components.OutlineCard
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.PillKind
import com.chessdiary.app.ui.components.ResultBadge
import com.chessdiary.app.ui.components.SectionLabel
import com.chessdiary.app.ui.components.SegmentedControl
import com.chessdiary.app.ui.components.formatDateMillis
import com.chessdiary.app.ui.components.formatOneDecimal
import com.chessdiary.app.ui.components.formatPct
import com.chessdiary.app.ui.components.formatSide
import com.chessdiary.app.ui.components.formatSignedEvalWin
import com.chessdiary.app.ui.components.useWideLayout
import com.chessdiary.app.ui.theme.CDTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReviewScreen(
    game: SavedGameEntity?,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    reviewEval: ReviewEvalState,
    onRequestReviewEval: (String) -> Unit,
    onStopReviewEval: () -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(Unit) {
        onDispose { onStopReviewEval() }
    }
    var timedOut by remember { mutableStateOf(false) }
    LaunchedEffect(game) {
        if (game == null) {
            delay(600)
            timedOut = true
        } else {
            timedOut = false
        }
    }

    val decoded = remember(game?.id, game?.analysisJson) {
        game?.let { entity ->
            runCatching { AnalysisCodec.decode(entity.analysisJson) }.getOrNull()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CDTheme.colors.background)
            .navigationBarsPadding()
    ) {
        MinimalTopBar(
            title = "Game review",
            onOpenSettings = onOpenSettings,
            onBack = onBack,
        )
        when {
            game == null && !timedOut -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp,
                        color = CDTheme.colors.muted,
                    )
                }
            }
            game == null && timedOut -> {
                ReviewMessage(
                    title = "Review not found",
                    message = "This game is no longer saved in your library.",
                    actionLabel = "Back to library",
                    onAction = onBack,
                )
            }
            decoded == null -> {
                ReviewMessage(
                    title = "Could not open review",
                    message = "The stored analysis data could not be read.",
                    actionLabel = "Back to library",
                    onAction = onBack,
                )
            }
            else -> ReviewContent(
                result = decoded,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                reviewEval = reviewEval,
                onRequestReviewEval = onRequestReviewEval,
            )
        }
    }
}

@Composable
private fun ReviewMessage(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val colors = CDTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        OutlineCard(contentPadding = PaddingValues(26.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            Spacer(Modifier.height(18.dp))
            PillButton(
                text = actionLabel,
                onClick = onAction,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private data class MoveRow(
    val number: Int,
    val white: MoveAnalysis?,
    val black: MoveAnalysis?,
)

private fun buildMoveRows(moves: List<MoveAnalysis>): List<MoveRow> {
    val rows = mutableListOf<MoveRow>()
    for (move in moves) {
        val index = rows.indexOfLast { it.number == move.moveNumber }
        if (index >= 0) {
            val existing = rows[index]
            rows[index] = when {
                move.side == SIDE_WHITE -> existing.copy(white = move)
                else -> existing.copy(black = move)
            }
        } else {
            rows.add(
                MoveRow(
                    number = move.moveNumber,
                    white = move.takeIf { it.side == SIDE_WHITE },
                    black = move.takeIf { it.side == SIDE_BLACK },
                )
            )
        }
    }
    return rows
}

@Composable
private fun ReviewContent(
    result: AnalysisResult,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    reviewEval: ReviewEvalState,
    onRequestReviewEval: (String) -> Unit,
) {
    val colors = CDTheme.colors
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val moveFeedback = remember { MoveFeedback(context) }
    DisposableEffect(moveFeedback) {
        onDispose { moveFeedback.release() }
    }

    var frameIndex by rememberSaveable(result.id) { mutableIntStateOf(0) }
    var perspective by rememberSaveable(result.id) {
        mutableStateOf(result.perspective.takeIf { it == SIDE_WHITE || it == SIDE_BLACK } ?: SIDE_WHITE)
    }
    var flipped by rememberSaveable(result.id) {
        mutableStateOf(result.perspective == SIDE_BLACK)
    }
    var selectedLabelsRaw by rememberSaveable(result.id) { mutableStateOf("") }
    val selectedLabels = remember(selectedLabelsRaw) {
        selectedLabelsRaw.split(",").filter { it.isNotBlank() }.toSet()
    }

    if (result.frames.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No positions stored for this game.", color = colors.muted)
        }
        return
    }

    val maxFrame = result.frames.lastIndex
    val safeIndex = frameIndex.coerceIn(0, maxFrame)
    val frame = result.frames[safeIndex]
    LaunchedEffect(frame.fen) { onRequestReviewEval(frame.fen) }
    val board = remember(frame.fen) {
        runCatching { ChessBoard.fromFen(frame.fen) }.getOrElse { ChessBoard.fromFen(ChessBoard.START_FEN) }
    }
    val move = remember(result.moves, safeIndex) { result.moves.firstOrNull { it.ply == safeIndex } }
    val bestSan = remember(board, frame.bestMoveUci) {
        AnalysisLogic.bestMoveSan(board, frame.bestMoveUci)
    }
    val summary: SideSummary = remember(result, perspective) {
        AnalysisLogic.summaryFor(result, perspective)
    }
    val sideMoves = remember(result.moves, perspective) {
        result.moves.filter { it.side == perspective }.sortedBy { it.ply }
    }
    val filteredMoves = remember(sideMoves, selectedLabels) {
        if (selectedLabels.isEmpty()) emptyList() else sideMoves.filter { it.label in selectedLabels }
    }
    val moveRows = remember(result.moves) { buildMoveRows(result.moves) }
    val wide = useWideLayout()

    fun reviewFeedbackType(ply: Int): MoveFeedback.MoveType {
        val targetMove = result.moves.firstOrNull { it.ply == ply }
            ?: return MoveFeedback.MoveType.NormalSelf
        val beforeFrame = result.frames.firstOrNull { it.ply == ply - 1 } ?: return MoveFeedback.MoveType.NormalSelf
        val afterFrame = result.frames.firstOrNull { it.ply == ply } ?: return MoveFeedback.MoveType.NormalSelf
        return runCatching {
            val before = ChessBoard.fromFen(beforeFrame.fen)
            val after = ChessBoard.fromFen(afterFrame.fen)
            val boardMove = before.legalMoves().firstOrNull {
                it.uci().equals(targetMove.uci, ignoreCase = true)
            } ?: return@runCatching MoveFeedback.MoveType.NormalSelf
            MoveFeedback.typeForMove(
                before = before,
                move = boardMove,
                after = after,
                terminal = after.outcome() != BoardOutcome.Ongoing,
                isSelfMove = targetMove.side == result.perspective,
            )
        }.getOrDefault(MoveFeedback.MoveType.NormalSelf)
    }

    fun jumpTo(ply: Int, scrollToTop: Boolean = false) {
        val target = ply.coerceIn(0, maxFrame)
        if (target != frameIndex) {
            moveFeedback.onMoveMade(
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                type = if (target == 0) MoveFeedback.MoveType.NormalSelf else reviewFeedbackType(target),
            )
        }
        frameIndex = target
        if (scrollToTop && !wide) {
            scope.launch { listState.animateScrollToItem(0) }
        }
    }

    fun tapLabel(label: String) {
        val candidates = sideMoves.filter { it.label == label }
        if (candidates.isEmpty()) return
        if (label !in selectedLabels) {
            val next = selectedLabels + label
            selectedLabelsRaw = MoveLabel.ALL.filter { it in next }.joinToString(",")
            jumpTo(candidates.first().ply, scrollToTop = true)
        } else {
            val target = candidates.firstOrNull { it.ply > safeIndex } ?: candidates.first()
            jumpTo(target.ply, scrollToTop = true)
        }
    }

    @Composable
    fun GameHeader() {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = buildString {
                    append(formatSide(SIDE_WHITE) + " " + result.whiteName)
                    result.whiteRating?.let { append(" ($it)") }
                    append("  ·  ")
                    append(formatSide(SIDE_BLACK) + " " + result.blackName)
                    result.blackRating?.let { append(" ($it)") }
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            ResultBadge(result.result)
        }
    }

    @Composable
    fun BoardSection() {
        // One shared Stockfish evaluation drives the bar, eval text and win chance.
        val sharedEval = reviewEval.eval
        val whiteWinPercent = sharedEval?.winPct() ?: 50.0
        val evalText = sharedEval?.evalText() ?: "—"
        val topSide = if (flipped) "White" else "Black"
        val bottomSide = if (flipped) "Black" else "White"
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxWidth(),
            ) {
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
                Text(
                    text = "Eval $evalText",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }
            Spacer(Modifier.height(8.dp))
            BoardWithEvalBar(
                board = board,
                flipped = flipped,
                whiteWinPercent = whiteWinPercent,
                lastMoveUci = frame.lastMoveUci,
                lastMoveLabel = move?.label,
                bestMoveUci = frame.bestMoveUci,
                interactive = false,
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
                    text = "White win chance ${"%.0f".format(whiteWinPercent)}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }

            Spacer(Modifier.height(12.dp))

            // Frame caption / suggestion card. The header and both suggestion
            // slots have fixed heights so the card never resizes between moves.
            val playedBest = move != null && (
                move.bestWasUci?.equals(move.uci, ignoreCase = true) == true ||
                    move.label == MoveLabel.BEST ||
                    move.label == MoveLabel.BRILLIANT ||
                    move.label == MoveLabel.GREAT
                )
            val primaryLabel = when {
                move == null -> "Best move from start"
                playedBest -> "Best move played"
                move.bestWasSan != null -> "Best move"
                else -> null
            }
            val primarySan = when {
                move == null -> bestSan
                playedBest -> move.bestWasSan ?: move.san
                else -> move.bestWasSan
            }
            val secondaryLabel = if (move != null && bestSan != null) {
                "Best move in this position"
            } else {
                null
            }
            val secondarySan = if (move != null) bestSan else null
            val secondaryFallback = when {
                move == null -> "Use the controls below to step through the game."
                bestSan == null && safeIndex == maxFrame -> "Final position — no further moves."
                bestSan == null -> "No engine suggestion for this position."
                else -> null
            }
            val captionShape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(captionShape)
                    .background(colors.surface)
                    .border(1.dp, colors.border, captionShape)
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (move == null) "Start position" else formatMove(move),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = when {
                                move == null -> "Starting position"
                                playedBest -> "Best move played"
                                else -> "Played move"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (playedBest) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (playedBest) colors.labelColor(move.label) else colors.muted,
                        )
                    }
                    if (move != null) {
                        Spacer(Modifier.width(10.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            LabelChip(move.label)
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier.height(16.dp),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                if (move.winDrop > 0.05) {
                                    Text(
                                        text = formatSignedEvalWin(move.winDrop),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.labelColor(move.label),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                SuggestionSlot(
                    label = primaryLabel,
                    san = primarySan,
                    accent = colors.boardArrow,
                )
                Spacer(Modifier.height(8.dp))
                SuggestionSlot(
                    label = secondaryLabel,
                    san = secondarySan,
                    accent = colors.boardArrow,
                    fallbackText = secondaryFallback,
                )
            }

            Spacer(Modifier.height(12.dp))

            val filterActive = selectedLabels.isNotEmpty()
            val firstTarget = if (filterActive) filteredMoves.firstOrNull()?.ply else 0
            val lastTarget = if (filterActive) filteredMoves.lastOrNull()?.ply else maxFrame
            val prevTarget = if (filterActive) {
                filteredMoves.lastOrNull { it.ply < safeIndex }?.ply
            } else {
                (safeIndex - 1).takeIf { it >= 0 }
            }
            val nextTarget = if (filterActive) {
                filteredMoves.firstOrNull { it.ply > safeIndex }?.ply
            } else {
                (safeIndex + 1).takeIf { it <= maxFrame }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    icon = Icons.Rounded.FirstPage,
                    contentDescription = "First position",
                    onClick = { firstTarget?.let { jumpTo(it) } },
                    enabled = firstTarget != null && firstTarget != safeIndex,
                    size = 40.dp,
                )
                CircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.NavigateBefore,
                    contentDescription = "Previous move",
                    onClick = { prevTarget?.let { jumpTo(it) } },
                    enabled = prevTarget != null,
                    size = 40.dp,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$safeIndex / $maxFrame",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.text,
                    )
                    Text(
                        text = if (filterActive) "filtered" else "position",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                }
                CircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.NavigateNext,
                    contentDescription = "Next move",
                    onClick = { nextTarget?.let { jumpTo(it) } },
                    enabled = nextTarget != null,
                    size = 40.dp,
                )
                CircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.LastPage,
                    contentDescription = "Final position",
                    onClick = { lastTarget?.let { jumpTo(it) } },
                    enabled = lastTarget != null && lastTarget != safeIndex,
                    size = 40.dp,
                )
                CircleIconButton(
                    icon = Icons.Rounded.ScreenRotation,
                    contentDescription = "Flip board",
                    onClick = { flipped = !flipped },
                    size = 40.dp,
                )
            }
            }
        }
    }

    @Composable
    fun SummarySection() {
        SummaryCard(
            result = result,
            perspective = perspective,
            onPerspectiveChange = {
                perspective = it
                selectedLabelsRaw = ""
            },
            summary = summary,
            selectedLabels = selectedLabels,
            onToggleLabel = { label -> tapLabel(label) },
            onClearLabels = { selectedLabelsRaw = "" },
        )
    }

    @Composable
    fun WorstSection() {
        WorstMovesCard(
            summary = summary,
            perspective = perspective,
            onMoveClick = { move -> jumpTo(move.ply, scrollToTop = true) },
        )
    }

    @Composable
    fun MovesHeader() {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Move list")
            Spacer(Modifier.weight(1f))
            Text(
                text = "${result.moves.size} plies",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
    }

    @Composable
    fun MoveListSection() {
        OutlineCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
            if (moveRows.isEmpty()) {
                Text(
                    text = "No moves in this game.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    modifier = Modifier.padding(10.dp),
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(40.dp))
                    MoveSideHeader(
                        label = "White",
                        white = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(4.dp))
                    MoveSideHeader(
                        label = "Black",
                        white = false,
                        modifier = Modifier.weight(1f),
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                moveRows.forEachIndexed { index, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${row.number}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.muted,
                            modifier = Modifier.width(34.dp),
                            textAlign = TextAlign.End,
                        )
                        Spacer(Modifier.width(6.dp))
                        MoveCell(
                            move = row.white,
                            selectedPly = safeIndex,
                            onClick = { move -> jumpTo(move.ply) },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(4.dp))
                        MoveCell(
                            move = row.black,
                            selectedPly = safeIndex,
                            onClick = { move -> jumpTo(move.ply) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (index < moveRows.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = colors.border)
                    }
                }
            }
        }
    }

    @Composable
    fun Footer() {
        Text(
            text = "Analysed at depth ${result.depth} · ${result.engineName ?: "Stockfish"} · " +
                "played ${formatDateMillis(result.playedAt * 1000L)} · saved on this device",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        )
    }

    if (wide) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GameHeader()
                BoardSection()
                Footer()
            }
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(colors.border)
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "summary") { SummarySection() }
                item(key = "worst") { WorstSection() }
                item(key = "moves-header") { MovesHeader() }
                item(key = "move-list") { MoveListSection() }
            }
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "game-header") { GameHeader() }
            item(key = "board") { BoardSection() }
            item(key = "summary") { SummarySection() }
            item(key = "worst") { WorstSection() }
            item(key = "moves-header") { MovesHeader() }
            item(key = "move-list") { MoveListSection() }
            item(key = "footer") { Footer() }
        }
    }
}

@Composable
private fun SuggestionSlot(
    label: String?,
    san: String?,
    accent: Color,
    fallbackText: String? = null,
) {
    val colors = CDTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (label != null && san != null) {
            SuggestionRow(
                label = label,
                san = san,
                accent = accent,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (fallbackText != null) {
            Text(
                text = fallbackText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun SuggestionRow(
    label: String,
    san: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceMuted)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = san,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MoveSideHeader(
    label: String,
    white: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    Row(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(if (white) Color.White else Color(0xFF111111))
                .border(1.dp, colors.muted, CircleShape)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.muted,
            maxLines = 1,
        )
    }
}

private fun formatMove(move: MoveAnalysis): String {
    val dots = if (move.side == SIDE_WHITE) "." else "..."
    return "${move.moveNumber}$dots ${move.san}"
}

@Composable
private fun MoveCell(
    move: MoveAnalysis?,
    selectedPly: Int,
    onClick: (MoveAnalysis) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(10.dp)
    if (move == null) {
        Box(
            modifier = modifier
                .height(46.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
        return
    }
    val selected = move.ply == selectedPly
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.surfaceMuted else Color.Transparent)
            .clickable(role = Role.Button) { onClick(move) }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            text = move.san,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = move.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = colors.labelColor(move.label),
            maxLines = 1,
        )
    }
}

@Composable
private fun SummaryCard(
    result: AnalysisResult,
    perspective: String,
    onPerspectiveChange: (String) -> Unit,
    summary: SideSummary,
    selectedLabels: Set<String>,
    onToggleLabel: (String) -> Unit,
    onClearLabels: () -> Unit,
) {
    val colors = CDTheme.colors
    val accuracyText = formatPct(summary.accuracy)
    val sideName = if (perspective == SIDE_BLACK) result.blackName else result.whiteName
    val sideRating = if (perspective == SIDE_BLACK) result.blackRating else result.whiteRating

    OutlineCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Game review")
            Spacer(Modifier.weight(1f))
            Text(
                text = if (result.perspective == perspective) "Your side" else "Other side",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
        Spacer(Modifier.height(12.dp))
        SegmentedControl(
            options = listOf("White", "Black"),
            selectedIndex = if (perspective == SIDE_BLACK) 1 else 0,
            onSelect = { index ->
                onPerspectiveChange(if (index == 0) SIDE_WHITE else SIDE_BLACK)
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Accuracy",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.muted,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = accuracyText,
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(sideName)
                        sideRating?.let { append(" · $it") }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Engine",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (summary.accuracy == null) "No moves" else "Depth ${result.depth}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        Spacer(Modifier.height(16.dp))

        SectionLabel("Move labels")
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Tap a label to jump to its moves. Tap again for the next one; select several to include them together.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
        Spacer(Modifier.height(10.dp))
        val labels = MoveLabel.ALL
        labels.chunked(2).forEachIndexed { rowIndex, rowLabels ->
            if (rowIndex > 0) Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowLabels.forEach { label ->
                    LabelChip(
                        label = label,
                        count = summary.labelCounts[label] ?: 0,
                        selected = label in selectedLabels,
                        onClick = { onToggleLabel(label) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowLabels.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        if (selectedLabels.isNotEmpty()) {
            val matchCount = selectedLabels.sumOf { summary.labelCounts[it] ?: 0 }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Showing $matchCount matching move${if (matchCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.Button, onClick = onClearLabels)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        Spacer(Modifier.height(16.dp))

        SectionLabel("Mistakes + blunders by phase")
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhaseCell(
                number = summary.phases.opening,
                title = "Opening",
                detail = "1–10",
                modifier = Modifier.weight(1f),
            )
            PhaseCell(
                number = summary.phases.middlegame,
                title = "Middlegame",
                detail = "11–30",
                modifier = Modifier.weight(1f),
            )
            PhaseCell(
                number = summary.phases.endgame,
                title = "Endgame",
                detail = "31+",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PhaseCell(
    number: Int,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceMuted)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.text,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.text,
            maxLines = 1,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun WorstMovesCard(
    summary: SideSummary,
    perspective: String,
    onMoveClick: (MoveAnalysis) -> Unit,
) {
    val colors = CDTheme.colors
    val errorCount = summary.labelCounts
        .filterKeys { it in MoveLabel.ERRORS }
        .values
        .sum()
    val errorSummary = when {
        errorCount == 0 -> "0 found"
        errorCount > summary.worstMoves.size -> "Top ${summary.worstMoves.size} of $errorCount"
        else -> "$errorCount found"
    }
    OutlineCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                SectionLabel("Worst moves")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${formatSide(perspective)} · largest win-probability drops",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
            Text(
                text = errorSummary,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
        Spacer(Modifier.height(8.dp))

        if (summary.worstMoves.isEmpty()) {
            Text(
                text = "No inaccuracies, mistakes, or blunders for this side.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        } else {
            summary.worstMoves.forEachIndexed { index, move ->
                if (index > 0) {
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { onMoveClick(move) }
                        .padding(vertical = 11.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = formatMove(move),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(8.dp))
                            LabelChip(move.label)
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = buildString {
                                append("Accuracy ${formatOneDecimal(move.accuracy)}%")
                                move.bestWasSan?.let { append("  ·  Best was $it") }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatSignedEvalWin(move.winDrop),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.labelColor(move.label),
                        )
                        Text(
                            text = "tap to view",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = colors.muted,
                        )
                    }
                }
            }
        }
    }
}
