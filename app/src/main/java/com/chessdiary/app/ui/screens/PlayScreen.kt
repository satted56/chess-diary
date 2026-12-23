package com.chessdiary.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.chessdiary.app.data.db.GameEntity
import com.chessdiary.app.ui.components.AccentBadge
import com.chessdiary.app.ui.components.DiaryCard
import com.chessdiary.app.ui.components.MutedLabel
import com.chessdiary.app.ui.components.PrimaryPillButton
import com.chessdiary.app.ui.components.SecondaryPillButton
import com.chessdiary.app.ui.components.SectionTitle
import com.chessdiary.app.ui.theme.ChessDiaryTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PlayScreen(
    lastGame: GameEntity?,
    onReviewLastGame: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ChessDiaryTheme.colors
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DiaryCard {
            SectionTitle(
                title = "Last game",
                subtitle = if (lastGame != null) "Your most recent game is ready to review."
                else "Connect your account to see your last game here.",
            )
            Spacer(Modifier.height(16.dp))
            if (lastGame != null) {
                val isWhite = lastGame.userColor == "white"
                val opponent = if (isWhite) lastGame.blackName else lastGame.whiteName
                val result = if (isWhite) lastGame.whiteResult else lastGame.blackResult
                val date = formatGameDate(lastGame.endTime)
                val timeClass = lastGame.timeClass.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "vs $opponent",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.text,
                        )
                        Spacer(Modifier.height(4.dp))
                        MutedLabel("$timeClass · $date")
                    }
                    AccentBadge(formatResult(result))
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (isWhite) "You played as White." else "You played as Black.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted,
                )
                Spacer(Modifier.height(16.dp))
                PrimaryPillButton(
                    text = "Review last game",
                    onClick = onReviewLastGame,
                )
            } else {
                MutedLabel("No games synced yet.")
            }
        }

        DiaryCard {
            SectionTitle(
                title = "Play on chess.com",
                subtitle = "Open chess.com to play a game. When you come back, you'll be able to review it here.",
            )
            Spacer(Modifier.height(16.dp))
            SecondaryPillButton(
                text = "Open chess.com",
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.chess.com/play"))
                    context.startActivity(intent)
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = c.muted,
                    modifier = Modifier.height(14.dp),
                )
                Spacer(Modifier.padding(start = 6.dp))
                MutedLabel("Opens in your browser for now")
            }
        }
    }
}

private fun formatResult(result: String): String = when (result.lowercase()) {
    "win" -> "Win"
    "checkmated" -> "Loss"
    "resigned" -> "Resigned"
    "timeout" -> "Timeout"
    "agreed" -> "Draw"
    "stalemate" -> "Stalemate"
    "repetition" -> "Draw"
    "insufficient" -> "Draw"
    "50move" -> "Draw"
    "abandoned" -> "Abandoned"
    else -> result.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
}

private fun formatGameDate(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    val dt = Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault())
    return dt.format(DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.getDefault()))
}
