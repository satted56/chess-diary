package com.chessdiary.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chessdiary.app.analysis.AnalysisMath
import com.chessdiary.app.data.MoveTypeStat
import com.chessdiary.app.data.PlayerAccuracy
import com.chessdiary.app.data.db.AnalysisStatus
import com.chessdiary.app.data.db.GameEntity
import com.chessdiary.app.data.db.MoveEntity
import com.chessdiary.app.ui.components.DiaryCard
import com.chessdiary.app.ui.components.MutedLabel
import com.chessdiary.app.ui.components.SectionTitle
import com.chessdiary.app.ui.theme.ChessDiaryTheme

@Composable
fun ReviewScreen(
    game: GameEntity?,
    moves: List<MoveEntity> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val c = ChessDiaryTheme.colors
    var moveTypesExpanded by rememberSaveable { mutableStateOf(true) }

    if (game == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MutedLabel("No game selected. Sync your games and pick one from Archive.")
        }
        return
    }

    val white = PlayerAccuracy(
        name = game.whiteName,
        accuracy = game.whiteAccuracy?.toInt() ?: 0,
        estimatedRating = game.whiteEstRating ?: game.whiteRating,
    )
    val black = PlayerAccuracy(
        name = game.blackName,
        accuracy = game.blackAccuracy?.toInt() ?: 0,
        estimatedRating = game.blackEstRating ?: game.blackRating,
    )
    val hasAnalysis = game.analysisStatus == AnalysisStatus.DONE &&
        game.whiteAccuracy != null && game.blackAccuracy != null
    val summary = when (game.analysisStatus) {
        AnalysisStatus.DONE -> "Analysis complete. Accuracy and move breakdown are shown below."
        AnalysisStatus.ANALYZING -> "This game is being analyzed..."
        AnalysisStatus.FAILED -> "Analysis failed for this game. Tap Retry in Archive to try again."
        else -> "This game has not been analyzed yet. Tap Analyze in Archive."
    }
    val moveTypes = AnalysisMath.MOVE_LABELS.map { label ->
        MoveTypeStat(
            label = label,
            white = moves.count { it.side == "white" && it.label == label },
            black = moves.count { it.side == "black" && it.label == label },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DiaryCard {
            SectionTitle(
                title = "Accuracy & estimated rating",
                subtitle = if (hasAnalysis) "How precisely each player played this game."
                else "Accuracy will appear here after analysis.",
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlayerAccuracyBlock(
                    player = white,
                    showAccuracy = hasAnalysis,
                    modifier = Modifier.weight(1f),
                    alignEnd = false,
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(88.dp)
                        .background(c.border)
                        .align(Alignment.CenterVertically),
                )
                PlayerAccuracyBlock(
                    player = black,
                    showAccuracy = hasAnalysis,
                    modifier = Modifier.weight(1f),
                    alignEnd = true,
                )
            }
        }

        DiaryCard {
            SectionTitle(
                title = "Analysis",
                subtitle = "A quick look at the key moments.",
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = c.text,
            )
        }

        DiaryCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { moveTypesExpanded = !moveTypesExpanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionTitle(
                        title = "Move types",
                        subtitle = "Breakdown of move quality for both players.",
                    )
                }
                Icon(
                    imageVector = if (moveTypesExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (moveTypesExpanded) "Collapse" else "Expand",
                    tint = c.muted,
                )
            }

            AnimatedVisibility(visible = moveTypesExpanded) {
                Column {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Type",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.muted,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "White",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.muted,
                            modifier = Modifier.width(64.dp),
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Black",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.muted,
                            modifier = Modifier.width(64.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                    HorizontalDivider(color = c.border, thickness = 1.dp)
                    moveTypes.forEachIndexed { index, stat ->
                        MoveTypeRow(stat)
                        if (index < moveTypes.lastIndex) {
                            HorizontalDivider(color = c.border, thickness = 1.dp)
                        }
                    }
                    if (!hasAnalysis) {
                        Spacer(Modifier.height(10.dp))
                        MutedLabel("Move breakdown will be available after analysis.")
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerAccuracyBlock(
    player: PlayerAccuracy,
    showAccuracy: Boolean,
    modifier: Modifier = Modifier,
    alignEnd: Boolean,
) {
    val c = ChessDiaryTheme.colors
    val alignment = if (alignEnd) Alignment.End else Alignment.Start
    val textAlign = if (alignEnd) TextAlign.End else TextAlign.Start

    Column(modifier = modifier, horizontalAlignment = alignment) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!alignEnd) {
                PlayerDot(name = player.name, isWhite = true)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = player.name,
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
                textAlign = textAlign,
                maxLines = 1,
            )
            if (alignEnd) {
                Spacer(Modifier.width(8.dp))
                PlayerDot(name = player.name, isWhite = false)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (showAccuracy) "${player.accuracy}%" else "—",
            style = MaterialTheme.typography.displaySmall,
            color = c.text,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Rating ${player.estimatedRating}",
            style = MaterialTheme.typography.bodySmall,
            color = c.muted,
            textAlign = textAlign,
        )
    }
}

@Composable
private fun PlayerDot(name: String, isWhite: Boolean) {
    val c = ChessDiaryTheme.colors
    Box(
        modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(if (isWhite) c.text else c.muted.copy(alpha = 0.35f)),
    )
}

@Composable
private fun MoveTypeRow(stat: MoveTypeStat) {
    val c = ChessDiaryTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stat.label,
            style = MaterialTheme.typography.bodyMedium,
            color = c.text,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stat.white.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = c.text,
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.Center,
        )
        Text(
            text = stat.black.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = c.text,
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.Center,
        )
    }
}
