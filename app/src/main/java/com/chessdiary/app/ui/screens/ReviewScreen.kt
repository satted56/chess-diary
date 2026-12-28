package com.chessdiary.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessdiary.app.MoveFeedback
import com.chessdiary.app.ReviewEvalState
import com.chessdiary.app.analysis.AnalysisCodec
import com.chessdiary.app.analysis.AnalysisLogic
import com.chessdiary.app.analysis.AnalysisResult
import com.chessdiary.app.analysis.BoardOutcome
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.CoachExplanation
import com.chessdiary.app.analysis.MoveAnalysis
import com.chessdiary.app.analysis.MoveExplainer
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.analysis.OpeningBook
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.data.db.SavedGameEntity
import com.chessdiary.app.ui.components.BoardWithEvalBar
import com.chessdiary.app.ui.components.CircleIconButton
import com.chessdiary.app.ui.components.MinimalTopBar
import com.chessdiary.app.ui.components.OutlineCard
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.ResultBadge
import com.chessdiary.app.ui.components.SectionLabel
import com.chessdiary.app.ui.components.glassSurface
import com.chessdiary.app.ui.components.shouldUseTwoPane
import com.chessdiary.app.ui.theme.CDTheme
import kotlinx.coroutines.delay

@Composable
fun ReviewScreen(
    game: SavedGameEntity?,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    reviewEval: ReviewEvalState,
    onRequestReviewEval: (String) -> Unit,
    onStopReviewEval: () -> Unit,
    onBack: () -> Unit,
    onOpenSummary: () -> Unit,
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
            else -> CoachReviewContent(
                result = decoded,
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                reviewEval = reviewEval,
                onRequestReviewEval = onRequestReviewEval,
                onOpenSummary = onOpenSummary,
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

@Composable
private fun CoachReviewContent(
    result: AnalysisResult,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    reviewEval: ReviewEvalState,
    onRequestReviewEval: (String) -> Unit,
    onOpenSummary: () -> Unit,
) {
    val colors = CDTheme.colors
    val context = LocalContext.current
    val openingBook = remember {
        OpeningBook.cachedOrNull {
            context.applicationContext.assets.open(OpeningBook.assetName)
        }
    }
    val moves = remember(result, openingBook) { enrichReviewMoves(result, openingBook) }
    val moveFeedback = remember { MoveFeedback(context) }
    DisposableEffect(moveFeedback) {
        onDispose { moveFeedback.release() }
    }

    var frameIndex by rememberSaveable(result.id) { mutableIntStateOf(0) }
    var flipped by rememberSaveable(result.id) {
        mutableStateOf(result.perspective == SIDE_BLACK)
    }
    var showBestArrow by rememberSaveable(result.id) { mutableStateOf(false) }
    var explainExpanded by rememberSaveable(result.id) { mutableStateOf(false) }

    if (result.frames.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No positions stored for this game.", color = colors.muted)
        }
        return
    }

    val maxFrame = result.frames.lastIndex
    val safeIndex = frameIndex.coerceIn(0, maxFrame)
    val frame = result.frames.getOrElse(safeIndex) { result.frames.last() }
    LaunchedEffect(frame.fen) { onRequestReviewEval(frame.fen) }
    val board = remember(frame.fen) {
        runCatching { ChessBoard.fromFen(frame.fen) }.getOrElse { ChessBoard.fromFen(ChessBoard.START_FEN) }
    }
    val move = remember(moves, safeIndex) { moves.firstOrNull { it.ply == safeIndex } }
    val bestArrowUci = if (safeIndex == 0) {
        frame.bestMoveUci
    } else {
        move?.bestWasUci ?: frame.bestMoveUci
    }
    val beforeFen = remember(result, safeIndex) {
        if (safeIndex == 0) null else result.frames.firstOrNull { it.ply == safeIndex - 1 }?.fen
    }
    val beforeBoard = remember(beforeFen) {
        beforeFen?.let { fen -> runCatching { ChessBoard.fromFen(fen) }.getOrNull() }
    }
    val bestSanCurrent = remember(board, frame.bestMoveUci) {
        AnalysisLogic.bestMoveSan(board, frame.bestMoveUci)
    }
    val engineLine = remember(result, safeIndex, frame.bestMoveUci, move) {
        if (move == null) {
            val startLine = result.frames.firstOrNull { it.ply == 0 }?.bestLineSan.orEmpty()
            startLine.ifEmpty { listOfNotNull(bestSanCurrent) }
        } else {
            val previousLine = result.frames.firstOrNull { it.ply == safeIndex - 1 }?.bestLineSan.orEmpty()
            previousLine.ifEmpty { listOfNotNull(move.bestWasSan) }
        }
    }
    val openingName = move?.openingName ?: if (move?.label == MoveLabel.BOOK) {
        openingBook?.lookup(board)?.name
    } else {
        null
    }
    val explanation: CoachExplanation = remember(
        safeIndex,
        move,
        openingName,
        engineLine,
        beforeFen,
        frame.fen,
    ) {
        MoveExplainer.explain(
            move = move,
            openingName = openingName,
            bestSan = move?.bestWasSan ?: bestSanCurrent,
            bestLineSan = engineLine,
            beforeBoard = beforeBoard,
            afterBoard = board,
            isStart = move == null,
        )
    }

    val sharedEval = reviewEval.eval.takeIf { reviewEval.fen == frame.fen }
    val evalText = sharedEval?.evalText() ?: frame.evalText
    val whiteWinPercent = sharedEval?.winPct() ?: frame.winWhite

    fun reviewFeedbackType(ply: Int): MoveFeedback.MoveType {
        val targetMove = moves.firstOrNull { it.ply == ply }
            ?: return MoveFeedback.MoveType.NormalSelf
        val beforeFrame = result.frames.firstOrNull { it.ply == ply - 1 }
            ?: return MoveFeedback.MoveType.NormalSelf
        val afterFrame = result.frames.firstOrNull { it.ply == ply }
            ?: return MoveFeedback.MoveType.NormalSelf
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

    fun jumpTo(ply: Int) {
        val target = ply.coerceIn(0, maxFrame)
        if (target != frameIndex) {
            moveFeedback.onMoveMade(
                soundEnabled = soundEnabled,
                hapticsEnabled = hapticsEnabled,
                type = if (target == 0) MoveFeedback.MoveType.NormalSelf else reviewFeedbackType(target),
            )
        }
        frameIndex = target
    }

    val nextErrorPly = remember(moves, safeIndex) { nextErrorPly(moves, safeIndex) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (shouldUseTwoPane(maxWidth, maxHeight)) {
            val sideWidth = (maxWidth * 0.36f).coerceIn(300.dp, 440.dp)
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        val boardOuter = minOf(
                            maxWidth,
                            (maxHeight - 36.dp).coerceAtLeast(160.dp),
                        )
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            ReviewBoardBlock(
                                result = result,
                                board = board,
                                flipped = flipped,
                                whiteWinPercent = whiteWinPercent,
                                lastMoveUci = frame.lastMoveUci,
                                move = move,
                                showBestArrow = showBestArrow,
                                bestArrowUci = bestArrowUci,
                                onFlip = { flipped = !flipped },
                                modifier = Modifier.width(boardOuter),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .width(sideWidth)
                            .fillMaxHeight(),
                    ) {
                        CoachBubble(
                            explanation = explanation,
                            label = move?.label,
                            evalText = evalText,
                            resetKey = safeIndex,
                        )
                        Spacer(Modifier.height(12.dp))
                        WideMoveList(
                            moves = moves,
                            safeIndex = safeIndex,
                            maxPly = maxFrame,
                            onJump = ::jumpTo,
                            explainExpanded = explainExpanded,
                            explanation = explanation,
                            moveLabel = move?.label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    }
                }
                CoachBottomBar(
                    explainExpanded = explainExpanded,
                    showBestArrow = showBestArrow,
                    bestEnabled = bestArrowUci != null,
                    nextLabel = if (nextErrorPly == null) "Summary done" else "Next",
                    nextEnabled = nextErrorPly != null,
                    onSummary = onOpenSummary,
                    onExplain = { explainExpanded = !explainExpanded },
                    onBest = { showBestArrow = !showBestArrow },
                    onNext = { nextErrorPly?.let(::jumpTo) },
                )
            }
        } else {
            val metrics = coachBubbleMetrics()
            val bubbleHeight = metrics.first + metrics.second + 24.dp
            val reservedHeight = 4.dp + bubbleHeight + 12.dp + 46.dp + 74.dp + 64.dp
            val boardOuter = minOf(
                maxWidth - 32.dp,
                (maxHeight - reservedHeight).coerceAtLeast(140.dp),
            )
            Column(modifier = Modifier.fillMaxSize()) {
                CoachBubble(
                    explanation = explanation,
                    label = move?.label,
                    evalText = evalText,
                    resetKey = safeIndex,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp),
                )
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    ReviewBoardBlock(
                        result = result,
                        board = board,
                        flipped = flipped,
                        whiteWinPercent = whiteWinPercent,
                        lastMoveUci = frame.lastMoveUci,
                        move = move,
                        showBestArrow = showBestArrow,
                        bestArrowUci = bestArrowUci,
                        onFlip = { flipped = !flipped },
                        modifier = Modifier.width(boardOuter.coerceAtLeast(0.dp)),
                    )
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val viewportHeight = maxHeight
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = viewportHeight)
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            MoveStrip(
                                moves = moves,
                                safeIndex = safeIndex,
                                maxPly = maxFrame,
                                onJump = ::jumpTo,
                            )
                            if (explainExpanded) {
                                Spacer(Modifier.height(8.dp))
                                ExplainCard(
                                    explanation = explanation,
                                    label = move?.label,
                                )
                            }
                        }
                    }
                }
                CoachBottomBar(
                    explainExpanded = explainExpanded,
                    showBestArrow = showBestArrow,
                    bestEnabled = bestArrowUci != null,
                    nextLabel = if (nextErrorPly == null) "Summary done" else "Next",
                    nextEnabled = nextErrorPly != null,
                    onSummary = onOpenSummary,
                    onExplain = { explainExpanded = !explainExpanded },
                    onBest = { showBestArrow = !showBestArrow },
                    onNext = { nextErrorPly?.let(::jumpTo) },
                )
            }
        }
    }
}

@Composable
private fun ReviewBoardBlock(
    result: AnalysisResult,
    board: ChessBoard,
    flipped: Boolean,
    whiteWinPercent: Double,
    lastMoveUci: String?,
    move: MoveAnalysis?,
    showBestArrow: Boolean,
    bestArrowUci: String?,
    onFlip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlayerNamesRow(
            result = result,
            onFlip = onFlip,
        )
        Spacer(Modifier.height(6.dp))
        BoardWithEvalBar(
            board = board,
            flipped = flipped,
            whiteWinPercent = whiteWinPercent,
            lastMoveUci = lastMoveUci,
            lastMoveLabel = move?.label,
            bestMoveUci = if (showBestArrow) bestArrowUci else null,
            interactive = false,
            frameless = true,
            thinBar = true,
        )
    }
}

@Composable
private fun WideMoveList(
    moves: List<MoveAnalysis>,
    safeIndex: Int,
    maxPly: Int,
    onJump: (Int) -> Unit,
    explainExpanded: Boolean,
    explanation: CoachExplanation,
    moveLabel: String?,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val listState = rememberLazyListState()
    val pairs = remember(moves) { moves.chunked(2) }
    val explainOffset = if (explainExpanded) 1 else 0
    val selectedRow = if (safeIndex == 0) 0 else ((safeIndex - 1) / 2) + 1
    LaunchedEffect(safeIndex, explainExpanded) {
        if (pairs.isNotEmpty() || explainExpanded || safeIndex == 0) {
            listState.animateScrollToItem((selectedRow + explainOffset).coerceAtLeast(0))
        }
    }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Moves", modifier = Modifier.weight(1f))
            CircleIconButton(
                icon = Icons.AutoMirrored.Rounded.NavigateBefore,
                contentDescription = "Previous move",
                onClick = { onJump(safeIndex - 1) },
                enabled = safeIndex > 0,
                size = 36.dp,
            )
            Spacer(Modifier.width(6.dp))
            CircleIconButton(
                icon = Icons.AutoMirrored.Rounded.NavigateNext,
                contentDescription = "Next move",
                onClick = { onJump(safeIndex + 1) },
                enabled = safeIndex < maxPly,
                size = 36.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (explainExpanded) {
                item(key = "explain") {
                    ExplainCard(
                        explanation = explanation,
                        label = moveLabel,
                    )
                }
            }
            item(key = "start") {
                MoveChip(
                    text = "Start",
                    label = null,
                    selected = safeIndex == 0,
                    onClick = { onJump(0) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            itemsIndexed(pairs, key = { _, row -> row.first().ply }) { _, row ->
                val white = row.firstOrNull()
                val black = row.getOrNull(1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = white?.moveNumber?.toString().orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        modifier = Modifier.width(26.dp),
                    )
                    if (white != null) {
                        val dots = if (white.side == SIDE_WHITE) "." else "..."
                        MoveChip(
                            text = "${white.moveNumber}$dots ${white.san}",
                            label = white.label,
                            selected = white.ply == safeIndex,
                            onClick = { onJump(white.ply) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (black != null) {
                        val dots = if (black.side == SIDE_WHITE) "." else "..."
                        MoveChip(
                            text = "${black.moveNumber}$dots ${black.san}",
                            label = black.label,
                            selected = black.ply == safeIndex,
                            onClick = { onJump(black.ply) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerNamesRow(
    result: AnalysisResult,
    onFlip: () -> Unit,
) {
    val colors = CDTheme.colors
    val whiteName = result.whiteName.ifBlank { "White" }
    val blackName = result.blackName.ifBlank { "Black" }
    val whiteMeta = result.whiteRating?.let { "White · $it" } ?: "White"
    val blackMeta = result.blackRating?.let { "Black · $it" } ?: "Black"
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = whiteMeta,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = whiteName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        ResultBadge(result = result.result)
        Spacer(Modifier.width(8.dp))
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = blackMeta,
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
            Text(
                text = blackName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }
        Spacer(Modifier.width(6.dp))
        CircleIconButton(
            icon = Icons.Rounded.ScreenRotation,
            contentDescription = "Flip board",
            onClick = onFlip,
            size = 32.dp,
        )
    }
}

@Composable
private fun CoachBubble(
    explanation: CoachExplanation,
    label: String?,
    evalText: String,
    resetKey: Any,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    val bubbleShape = RoundedCornerShape(18.dp)
    val scrollState = rememberScrollState()
    LaunchedEffect(resetKey) {
        scrollState.scrollTo(0)
    }
    val titleStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    val descriptionStyle = MaterialTheme.typography.bodyMedium
    val metrics = coachBubbleMetrics()
    val headerHeight = metrics.first
    val descriptionHeight = metrics.second
    val cardHeight = headerHeight + descriptionHeight + 24.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(cardHeight)
            .then(
                if (glass) {
                    Modifier.glassSurface(bubbleShape, strong = true)
                } else {
                    Modifier
                        .clip(bubbleShape)
                        .background(colors.surface)
                        .border(1.dp, colors.border, bubbleShape)
                }
            )
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (label != null) {
                LabelPill(label = label)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = explanation.title,
                style = titleStyle,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            EvalChip(text = evalText)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(descriptionHeight)
                .verticalScroll(scrollState),
        ) {
            Text(
                text = explanation.short,
                style = descriptionStyle,
                color = colors.text.copy(alpha = 0.86f),
            )
        }
    }
}

/** Header and three-line description height for the pinned coach card. */
@Composable
private fun coachBubbleMetrics(): Pair<Dp, Dp> {
    val density = LocalDensity.current
    val descriptionStyle = MaterialTheme.typography.bodyMedium
    val titleStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    val evalStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val descriptionHeight = with(density) { descriptionStyle.lineHeight.toDp() * 3f }
    val headerHeight = with(density) {
        val labelHeight = labelStyle.lineHeight.toDp() + 8.dp
        val evalHeight = evalStyle.lineHeight.toDp() + 10.dp
        val titleHeight = titleStyle.lineHeight.toDp()
        maxOf(labelHeight, evalHeight, titleHeight)
    }
    return headerHeight to descriptionHeight
}

@Composable
private fun LabelPill(label: String) {
    val colors = CDTheme.colors
    val normalized = MoveLabel.normalize(label)
    val color = colors.labelColor(normalized)
    val shape = RoundedCornerShape(50)
    Text(
        text = normalized,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(color.copy(alpha = 0.13f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun EvalChip(text: String) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(50)
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colors.text,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(colors.surfaceMuted)
            .border(1.dp, colors.border, shape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun MoveStrip(
    moves: List<MoveAnalysis>,
    safeIndex: Int,
    maxPly: Int,
    onJump: (Int) -> Unit,
) {
    val colors = CDTheme.colors
    val listState = rememberLazyListState()
    val selectedIndex = if (safeIndex == 0) {
        0
    } else {
        moves.indexOfFirst { it.ply == safeIndex }.let { if (it >= 0) it + 1 else 0 }
    }
    LaunchedEffect(safeIndex) {
        if (selectedIndex >= 0) {
            listState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            icon = Icons.AutoMirrored.Rounded.NavigateBefore,
            contentDescription = "Previous move",
            onClick = { onJump(safeIndex - 1) },
            enabled = safeIndex > 0,
            size = 36.dp,
        )
        Spacer(Modifier.width(6.dp))
        LazyRow(
            state = listState,
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            item(key = "start") {
                MoveChip(
                    text = "Start",
                    label = null,
                    selected = safeIndex == 0,
                    onClick = { onJump(0) },
                )
            }
            items(moves, key = { it.ply }) { move ->
                val dots = if (move.side == SIDE_WHITE) "." else "..."
                MoveChip(
                    text = "${move.moveNumber}$dots ${move.san}",
                    label = move.label,
                    selected = move.ply == safeIndex,
                    onClick = { onJump(move.ply) },
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        CircleIconButton(
            icon = Icons.AutoMirrored.Rounded.NavigateNext,
            contentDescription = "Next move",
            onClick = { onJump(safeIndex + 1) },
            enabled = safeIndex < maxPly,
            size = 36.dp,
        )
    }
}

@Composable
private fun MoveChip(
    text: String,
    label: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .then(
                if (glass) {
                    Modifier
                        .glassSurface(shape, strong = selected)
                        .then(
                            if (selected) {
                                Modifier.border(1.dp, colors.primary.copy(alpha = 0.55f), shape)
                            } else {
                                Modifier
                            }
                        )
                } else {
                    Modifier
                        .clip(shape)
                        .background(if (selected) colors.surfaceMuted else colors.surface)
                        .border(1.dp, if (selected) colors.primary.copy(alpha = 0.45f) else colors.border, shape)
                }
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = colors.text,
            maxLines = 1,
        )
        if (label != null) {
            Text(
                text = MoveLabel.normalize(label),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = colors.labelColor(label),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ExplainCard(
    explanation: CoachExplanation,
    label: String?,
) {
    val colors = CDTheme.colors
    OutlineCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (label != null) {
                LabelPill(label = label)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = "COACH EXPLANATION",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                ),
                color = colors.muted,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = explanation.long,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.text,
        )
        if (explanation.engineLine.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "ENGINE LINE",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                ),
                color = colors.muted,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = explanation.engineLine.joinToString("  "),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = colors.text,
            )
        }
    }
}

@Composable
private fun CoachBottomBar(
    explainExpanded: Boolean,
    showBestArrow: Boolean,
    bestEnabled: Boolean,
    nextLabel: String,
    nextEnabled: Boolean,
    onSummary: () -> Unit,
    onExplain: () -> Unit,
    onBest: () -> Unit,
    onNext: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoachToggleButton(
                text = "Summary",
                active = false,
                enabled = true,
                onClick = onSummary,
                modifier = Modifier.weight(1.0f),
            )
            CoachToggleButton(
                text = "Explain",
                active = explainExpanded,
                enabled = true,
                onClick = onExplain,
                modifier = Modifier.weight(0.85f),
            )
            CoachToggleButton(
                text = "Best",
                active = showBestArrow,
                enabled = bestEnabled,
                onClick = onBest,
                modifier = Modifier.weight(0.58f),
            )
            PillButton(
                text = nextLabel,
                onClick = onNext,
                enabled = nextEnabled,
                modifier = Modifier.weight(1.65f),
                minHeight = 54.dp,
                horizontalPadding = 4.dp,
            )
        }
    }
}

@Composable
private fun CoachToggleButton(
    text: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .height(54.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .then(
                if (glass) {
                    Modifier
                        .glassSurface(shape, strong = active)
                        .then(
                            if (active) {
                                Modifier.border(1.dp, colors.primary.copy(alpha = 0.55f), shape)
                            } else {
                                Modifier
                            }
                        )
                } else {
                    Modifier
                        .clip(shape)
                        .background(if (active) colors.surfaceMuted else Color.Transparent)
                        .border(1.dp, if (active) colors.primary else colors.border, shape)
                }
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.text,
            maxLines = 1,
        )
    }
}
