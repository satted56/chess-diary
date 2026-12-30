package com.chessdiary.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chessdiary.app.analysis.AnalysisCodec
import com.chessdiary.app.analysis.AnalysisLogic
import com.chessdiary.app.analysis.AnalysisResult
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.analysis.OpeningBook
import com.chessdiary.app.analysis.PhaseStat
import com.chessdiary.app.analysis.ReviewFrame
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.analysis.SideSummary
import com.chessdiary.app.data.db.SavedGameEntity
import com.chessdiary.app.ui.components.MinimalTopBar
import com.chessdiary.app.ui.components.OutlineCard
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.ResultBadge
import com.chessdiary.app.ui.components.SectionLabel
import com.chessdiary.app.ui.components.formatPct
import com.chessdiary.app.ui.theme.CDTheme
import kotlinx.coroutines.delay

private val SUMMARY_LABELS = listOf(
    MoveLabel.BOOK,
    MoveLabel.BRILLIANT,
    MoveLabel.BEST,
    MoveLabel.EXCELLENT,
    MoveLabel.GOOD,
    MoveLabel.INACCURACY,
    MoveLabel.MISTAKE,
    "Miss",
    MoveLabel.BLUNDER,
    "Critical",
)

@Composable
fun SummaryScreen(
    game: SavedGameEntity?,
    onStartReview: () -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            .navigationBarsPadding(),
    ) {
        MinimalTopBar(
            title = "Game summary",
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
                SummaryMessage(
                    title = "Summary not found",
                    message = "This game is no longer saved in your library.",
                    actionLabel = "Back",
                    onAction = onBack,
                )
            }
            decoded == null -> {
                SummaryMessage(
                    title = "Could not open summary",
                    message = "The stored analysis data could not be read.",
                    actionLabel = "Back",
                    onAction = onBack,
                )
            }
            else -> SummaryContent(
                result = decoded,
                onStartReview = onStartReview,
            )
        }
    }
}

@Composable
private fun SummaryMessage(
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
private fun SummaryContent(
    result: AnalysisResult,
    onStartReview: () -> Unit,
) {
    val colors = CDTheme.colors
    val context = LocalContext.current
    val openingBook = remember {
        OpeningBook.cachedOrNull {
            context.applicationContext.assets.open(OpeningBook.assetName)
        }
    }
    val prepared = remember(result, openingBook) {
        result.copy(moves = enrichReviewMoves(result, openingBook))
    }
    val white = remember(prepared) { AnalysisLogic.summaryFor(prepared, SIDE_WHITE) }
    val black = remember(prepared) { AnalysisLogic.summaryFor(prepared, SIDE_BLACK) }
    val openingName = remember(prepared) { openingNameFor(prepared.moves) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val twoPane = maxWidth >= 840.dp
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (twoPane) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 1080.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp),
                    ) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PlayersCard(result = result, white = white, black = black)
                                OpeningCard(openingName = openingName)
                                EvalGraphCard(frames = prepared.frames)
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CountsCard(white = white, black = black)
                                PhasesCard(result = result, white = white, black = black)
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                    ) {
                        Spacer(Modifier.height(8.dp))
                        PlayersCard(result = result, white = white, black = black)
                        Spacer(Modifier.height(12.dp))
                        OpeningCard(openingName = openingName)
                        Spacer(Modifier.height(12.dp))
                        EvalGraphCard(frames = prepared.frames)
                        Spacer(Modifier.height(12.dp))
                        CountsCard(white = white, black = black)
                        Spacer(Modifier.height(12.dp))
                        PhasesCard(result = result, white = white, black = black)
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (CDTheme.glassEnabled) colors.surface else colors.background),
            ) {
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PillButton(
                        text = "Start Review",
                        onClick = onStartReview,
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth(),
                        minHeight = 58.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun OpeningCard(openingName: String?) {
    val colors = CDTheme.colors
    OutlineCard(contentPadding = PaddingValues(16.dp)) {
        SectionLabel("Opening")
        Spacer(Modifier.height(6.dp))
        Text(
            text = openingName ?: "—",
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
        )
    }
}

@Composable
private fun PlayersCard(
    result: AnalysisResult,
    white: SideSummary,
    black: SideSummary,
) {
    val colors = CDTheme.colors
    OutlineCard(contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerBlock(
                name = result.whiteName.ifBlank { "White" },
                rating = result.whiteRating,
                accuracy = white.accuracy,
                alignEnd = false,
                modifier = Modifier.weight(1f),
            )
            Column(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ResultBadge(result = result.result)
            }
            PlayerBlock(
                name = result.blackName.ifBlank { "Black" },
                rating = result.blackRating,
                accuracy = black.accuracy,
                alignEnd = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PlayerBlock(
    name: String,
    rating: Int?,
    accuracy: Double?,
    alignEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val alignment = if (alignEnd) Alignment.End else Alignment.Start
    val textAlign = if (alignEnd) TextAlign.End else TextAlign.Start
    Column(
        modifier = modifier,
        horizontalAlignment = alignment,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = rating?.let { "($it)" } ?: "Unrated",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
            maxLines = 1,
            textAlign = textAlign,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = formatPct(accuracy),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.text,
            maxLines = 1,
            textAlign = textAlign,
        )
        Text(
            text = "Accuracy",
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
            maxLines = 1,
            textAlign = textAlign,
        )
    }
}

@Composable
private fun EvalGraphCard(frames: List<ReviewFrame>) {
    val colors = CDTheme.colors
    val points = remember(frames) { frames.sortedBy { it.ply } }
    val graphShape = RoundedCornerShape(12.dp)
    OutlineCard(contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionLabel("Evaluation", modifier = Modifier.weight(1f))
            Text(
                text = "White win %",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(graphShape)
                .background(colors.surfaceMuted)
                .border(1.dp, colors.border, graphShape),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 12.dp),
            ) {
                val midY = size.height / 2f
                drawLine(
                    color = colors.muted.copy(alpha = 0.35f),
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1.dp.toPx(),
                )
                if (points.size >= 2) {
                    val stepX = size.width / (points.size - 1).toFloat()
                    for (index in 0 until points.size - 1) {
                        val y1 = size.height *
                            (1f - (points[index].winWhite.coerceIn(0.0, 100.0).toFloat() / 100f))
                        val y2 = size.height *
                            (1f - (points[index + 1].winWhite.coerceIn(0.0, 100.0).toFloat() / 100f))
                        drawLine(
                            color = colors.primary,
                            start = Offset(index * stepX, y1),
                            end = Offset((index + 1) * stepX, y2),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                } else if (points.size == 1) {
                    val y = size.height *
                        (1f - (points.first().winWhite.coerceIn(0.0, 100.0).toFloat() / 100f))
                    drawLine(
                        color = colors.primary,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Start", style = MaterialTheme.typography.labelSmall, color = colors.muted)
            Text("End", style = MaterialTheme.typography.labelSmall, color = colors.muted)
        }
    }
}

@Composable
private fun CountsCard(white: SideSummary, black: SideSummary) {
    val colors = CDTheme.colors
    OutlineCard(contentPadding = PaddingValues(16.dp)) {
        SectionLabel("Move counts")
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Label",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                modifier = Modifier.weight(1.4f),
            )
            Text(
                text = "White",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Black",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(4.dp))
        for (label in SUMMARY_LABELS) {
            val whiteCount = if (label == "Critical") {
                white.criticalCount
            } else {
                white.labelCounts[label] ?: 0
            }
            val blackCount = if (label == "Critical") {
                black.criticalCount
            } else {
                black.labelCounts[label] ?: 0
            }
            val labelColor = if (label == "Critical" || label == "Miss") {
                colors.text
            } else {
                colors.labelColor(label)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1.4f),
                )
                Text(
                    text = whiteCount.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = blackCount.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Brilliant = best move with a sound material sacrifice.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
        )
        Text(
            text = "Critical = found the only good move.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
        )
    }
}

@Composable
private fun PhasesCard(
    result: AnalysisResult,
    white: SideSummary,
    black: SideSummary,
) {
    val colors = CDTheme.colors
    val whiteName = result.whiteName.ifBlank { "White" }
    val blackName = result.blackName.ifBlank { "Black" }
    OutlineCard(contentPadding = PaddingValues(16.dp)) {
        SectionLabel("By phase")
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Player",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                modifier = Modifier.weight(1.25f),
            )
            Text(
                text = "Accuracy",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Mistakes",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(0.8f),
            )
            Text(
                text = "Blunders",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(0.8f),
            )
        }
        Spacer(Modifier.height(4.dp))
        PhaseBlock("Opening", whiteName, white.phases.opening, blackName, black.phases.opening)
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        PhaseBlock("Middlegame", whiteName, white.phases.middlegame, blackName, black.phases.middlegame)
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        PhaseBlock("Endgame", whiteName, white.phases.endgame, blackName, black.phases.endgame)
    }
}

@Composable
private fun PhaseBlock(
    title: String,
    whiteName: String,
    white: PhaseStat,
    blackName: String,
    black: PhaseStat,
) {
    val colors = CDTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.text,
        )
        Spacer(Modifier.height(4.dp))
        PhasePlayerRow(whiteName, white)
        PhasePlayerRow(blackName, black)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PhasePlayerRow(name: String, stat: PhaseStat) {
    val colors = CDTheme.colors
    val reached = stat.reached
    val accText = if (reached) formatPct(stat.accuracy) else "-"
    val mistakesText = if (reached) stat.mistakes.toString() else "-"
    val blundersText = if (reached) stat.blunders.toString() else "-"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.25f),
        )
        Text(
            text = accText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.text,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = mistakesText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.text,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(0.8f),
        )
        Text(
            text = blundersText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.text,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(0.8f),
        )
    }
}
