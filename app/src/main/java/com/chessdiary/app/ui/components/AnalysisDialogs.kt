package com.chessdiary.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chessdiary.app.AnalysisState
import com.chessdiary.app.ui.theme.CDTheme
import kotlin.math.roundToInt

@Composable
fun AnalysisProgressDialog(
    state: AnalysisState.Running,
    onCancel: () -> Unit,
) {
    val colors = CDTheme.colors
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val glass = CDTheme.glassEnabled
        val shape = RoundedCornerShape(26.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (glass) {
                        Modifier.glassSurface(shape, strong = true)
                    } else {
                        Modifier
                            .clip(shape)
                            .background(colors.surface)
                            .border(1.dp, colors.border, shape)
                    }
                )
                .padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.text,
                )
                Spacer(Modifier.width(10.dp))
                SectionLabel("Analysing on-device")
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.total > 0) {
                    "Position ${state.current} of ${state.total}"
                } else {
                    "Preparing the game…"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            Spacer(Modifier.height(14.dp))

            val fraction = if (state.total > 0) {
                (state.current.toFloat() / state.total).coerceIn(0f, 1f)
            } else {
                0f
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = colors.primary,
                trackColor = colors.surfaceMuted,
            )
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${(fraction * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text,
                )
            }
            Spacer(Modifier.height(20.dp))
            PillButton(
                text = "Cancel analysis",
                onClick = onCancel,
                kind = PillKind.Secondary,
                icon = Icons.Rounded.Close,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun AnalysisFailedDialog(
    state: AnalysisState.Failed,
    onDismiss: () -> Unit,
) {
    val colors = CDTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        val glass = CDTheme.glassEnabled
        val shape = RoundedCornerShape(26.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (glass) {
                        Modifier.glassSurface(shape, strong = true)
                    } else {
                        Modifier
                            .clip(shape)
                            .background(colors.surface)
                            .border(1.dp, colors.border, shape)
                    }
                )
                .padding(24.dp),
        ) {
            SectionLabel("Analysis failed")
            Spacer(Modifier.height(12.dp))
            Text(
                text = state.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
            Spacer(Modifier.height(20.dp))
            PillButton(
                text = "Close",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
