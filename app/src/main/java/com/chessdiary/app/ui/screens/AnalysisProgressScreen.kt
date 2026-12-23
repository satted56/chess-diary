package com.chessdiary.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chessdiary.app.data.db.AnalysisStatus
import com.chessdiary.app.data.db.GameEntity
import com.chessdiary.app.ui.components.DiaryCard
import com.chessdiary.app.ui.components.MutedLabel
import com.chessdiary.app.ui.components.PrimaryPillButton
import com.chessdiary.app.ui.components.SecondaryPillButton
import com.chessdiary.app.ui.components.SectionTitle
import com.chessdiary.app.ui.theme.ChessDiaryTheme

@Composable
fun AnalysisProgressScreen(
    game: GameEntity?,
    activeAnalysisGameId: String?,
    queuedGameIds: List<String>,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpenReview: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ChessDiaryTheme.colors
    var openedReview by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(game?.id, game?.analysisStatus) {
        if (game != null && game.analysisStatus == AnalysisStatus.DONE && !openedReview) {
            openedReview = true
            onOpenReview()
        }
    }

    if (game == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MutedLabel("No game selected.")
        }
        return
    }

    val isWhite = game.userColor == "white"
    val opponent = if (isWhite) game.blackName else game.whiteName
    val isQueued = game.id in queuedGameIds
    val isPreparing = !isQueued && game.analysisStatus == AnalysisStatus.NOT_ANALYZED

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DiaryCard {
            val title = when {
                isQueued -> "Queued"
                game.analysisStatus == AnalysisStatus.FAILED -> "Analysis failed"
                else -> "Analyzing your game"
            }
            SectionTitle(
                title = title,
                subtitle = "vs $opponent",
            )
            Spacer(Modifier.height(18.dp))

            when {
                isQueued -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = c.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Waiting for the current game to finish.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.text,
                        )
                    }
                }
                game.analysisStatus == AnalysisStatus.FAILED -> {
                    Text(
                        text = "Something went wrong while analyzing this game. You can retry or cancel.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.text,
                    )
                }
                game.analysisStatus == AnalysisStatus.ANALYZING -> {
                    val total = game.analysisTotal
                    val progress = game.analysisProgress
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = c.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = if (total > 0) "$progress / $total" else "Starting...",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.text,
                        )
                    }
                    if (total > 0) {
                        Spacer(Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { progress.toFloat() / total.toFloat() },
                            modifier = Modifier.fillMaxWidth(),
                            color = c.accent,
                            trackColor = c.border,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    MutedLabel("You can leave this screen. Analysis keeps running and the Archive row shows progress.")
                }
                isPreparing -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = c.accent,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Starting...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.text,
                        )
                    }
                }
                else -> {
                    MutedLabel("This game is not currently being analyzed.")
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (game.analysisStatus == AnalysisStatus.FAILED && !isQueued) {
                    PrimaryPillButton(text = "Retry", onClick = onRetry)
                }
                if (game.analysisStatus == AnalysisStatus.FAILED ||
                    isQueued || game.analysisStatus == AnalysisStatus.ANALYZING || isPreparing
                ) {
                    SecondaryPillButton(text = "Cancel", onClick = onCancel)
                } else {
                    SecondaryPillButton(text = "Back", onClick = onBack)
                }
            }
        }
    }
}
