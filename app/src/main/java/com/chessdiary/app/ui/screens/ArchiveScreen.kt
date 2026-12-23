package com.chessdiary.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chessdiary.app.SyncStatus
import com.chessdiary.app.data.db.AnalysisStatus
import com.chessdiary.app.data.db.GameEntity
import com.chessdiary.app.ui.components.DiaryCard
import com.chessdiary.app.ui.components.MutedLabel
import com.chessdiary.app.ui.components.PrimaryPillButton
import com.chessdiary.app.ui.components.SectionTitle
import com.chessdiary.app.ui.theme.ChessDiaryTheme
import com.chessdiary.app.BuildConfig
import com.chessdiary.app.engine.StockfishEngine
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ArchiveScreen(
    usernameInput: String,
    savedUsername: String?,
    isEditingUsername: Boolean,
    syncStatus: SyncStatus,
    syncMessage: String,
    games: List<GameEntity>,
    onUsernameChange: (String) -> Unit,
    onConnect: () -> Unit,
    onChangeAccount: () -> Unit,
    onGameClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    engine: StockfishEngine? = null,
    queuedGameIds: List<String> = emptyList(),
) {
    val c = ChessDiaryTheme.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DiaryCard {
            SectionTitle(
                title = "chess.com account",
                subtitle = "Connect your account to sync your recent games.",
            )
            Spacer(Modifier.height(16.dp))

            if (savedUsername != null && !isEditingUsername) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = savedUsername,
                            style = MaterialTheme.typography.titleMedium,
                            color = c.text,
                        )
                        Spacer(Modifier.height(2.dp))
                        MutedLabel("Connected account")
                    }
                    TextButton(onClick = onChangeAccount) {
                        Text("Change", color = c.accent, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = onUsernameChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Username", color = c.muted) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = c.text,
                        unfocusedTextColor = c.text,
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        cursorColor = c.accent,
                        focusedContainerColor = c.background,
                        unfocusedContainerColor = c.background,
                        errorBorderColor = androidx.compose.ui.graphics.Color(0xFFD9534F),
                    ),
                    isError = syncStatus == SyncStatus.NOT_FOUND,
                )
                if (syncStatus == SyncStatus.NOT_FOUND) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "User not found",
                        style = MaterialTheme.typography.bodySmall,
                        color = androidx.compose.ui.graphics.Color(0xFFD9534F),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val buttonLabel = when (syncStatus) {
                        SyncStatus.SYNCING -> "Connecting..."
                        SyncStatus.UP_TO_DATE -> "Synced"
                        else -> "Connect"
                    }
                    PrimaryPillButton(
                        text = buttonLabel,
                        onClick = onConnect,
                    )
                    Spacer(Modifier.width(12.dp))
                    if (syncStatus == SyncStatus.SYNCING) {
                        MutedLabel("Syncing games...")
                    } else if (savedUsername == null) {
                        MutedLabel("Not connected")
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            MutedLabel(syncMessage)
        }

        DiaryCard {
            SectionTitle(
                title = if (games.isEmpty()) "Your games" else "Your games · ${games.size}",
                subtitle = "Recent games from chess.com.",
            )
            Spacer(Modifier.height(8.dp))
            if (games.isEmpty()) {
                MutedLabel("No games yet. Connect your account to see them here.")
            } else {
                games.forEachIndexed { index, game ->
                    GameRow(
                        game = game,
                        isQueued = game.id in queuedGameIds,
                        onClick = { onGameClick(game.id) },
                    )
                    if (index < games.lastIndex) {
                        HorizontalDivider(color = c.border, thickness = 1.dp)
                    }
                }
            }
        }

        if (BuildConfig.DEBUG && engine != null) {
            EngineDebugSection(engine = engine)
        }
    }
}

@Composable
private fun GameRow(game: GameEntity, isQueued: Boolean, onClick: () -> Unit) {
    val c = ChessDiaryTheme.colors
    val isWhite = game.userColor == "white"
    val opponent = if (isWhite) game.blackName else game.whiteName
    val userResult = if (isWhite) game.whiteResult else game.blackResult
    val resultLabel = formatResult(userResult)
    val date = formatDate(game.endTime)
    val opening = game.opening ?: "Unknown opening"
    val subtitle = "$date · ${game.timeClass.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }} · $opening"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (isWhite) c.text else c.muted.copy(alpha = 0.35f))
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "vs $opponent",
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.text,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = resultLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        StatusTag(game = game, isQueued = isQueued)
    }
}

@Composable
private fun StatusTag(game: GameEntity, isQueued: Boolean) {
    val c = ChessDiaryTheme.colors
    val red = androidx.compose.ui.graphics.Color(0xFFD9534F)
    if (isQueued) {
        TagPill(text = "Queued", fg = c.muted, bg = c.border.copy(alpha = 0.5f))
        return
    }
    when (game.analysisStatus) {
        AnalysisStatus.DONE -> {
            val accuracy = if (game.userColor == "white") game.whiteAccuracy else game.blackAccuracy
            val label = if (accuracy != null) "${accuracy.toInt()}%" else "Done"
            TagPill(text = label, fg = c.accent, bg = c.accent.copy(alpha = 0.12f))
        }
        AnalysisStatus.ANALYZING -> {
            val label = if (game.analysisTotal > 0) {
                "${game.analysisProgress} / ${game.analysisTotal}"
            } else {
                "Starting"
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(c.accent.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        color = c.accent,
                        strokeWidth = 1.5.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        AnalysisStatus.FAILED -> TagPill(text = "Retry", fg = red, bg = red.copy(alpha = 0.10f))
        else -> TagPill(text = "Analyze", fg = c.muted, bg = c.border.copy(alpha = 0.5f))
    }
}

@Composable
private fun TagPill(text: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun formatResult(result: String): String = when (result.lowercase()) {
    "win" -> "Win"
    "checkmated" -> "Checkmated"
    "resigned" -> "Resigned"
    "timeout" -> "Timeout"
    "agreed" -> "Draw"
    "stalemate" -> "Stalemate"
    "repetition" -> "Repetition"
    "insufficient" -> "Insufficient"
    "50move" -> "50-move"
    "abandoned" -> "Abandoned"
    "lose" -> "Loss"
    else -> result.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
}

private fun formatDate(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    val dt = Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault())
    return dt.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
}
