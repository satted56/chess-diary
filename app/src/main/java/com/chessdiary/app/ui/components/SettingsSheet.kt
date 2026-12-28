package com.chessdiary.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chessdiary.app.ui.theme.CDTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    engineDepth: Int,
    themeMode: String,
    glassUiEnabled: Boolean,
    boardSkinName: String,
    onToggleSound: () -> Unit,
    onToggleHaptics: () -> Unit,
    onEngineDepthChange: (Int) -> Unit,
    onThemeModeChange: (String) -> Unit,
    onToggleGlassUi: () -> Unit,
    onOpenBoardPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CDTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.text,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.text,
                    )
                    Text(
                        text = "Sound, haptics and appearance",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                CircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close settings",
                    onClick = onDismiss,
                    size = 40.dp,
                )
            }

            Spacer(Modifier.padding(top = 18.dp))
            SectionLabel("Feedback")
            Spacer(Modifier.padding(top = 8.dp))

            SettingsToggleRow(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                title = "Sound",
                subtitle = "Move sound when playing on the board.",
                checked = soundEnabled,
                onCheckedChange = { onToggleSound() },
            )
            HorizontalDivider(color = colors.border)
            SettingsToggleRow(
                icon = Icons.Rounded.Vibration,
                title = "Vibrations",
                subtitle = "Turn off all vibration feedback for moves, sliders and analysis.",
                checked = hapticsEnabled,
                onCheckedChange = { onToggleHaptics() },
            )

            Spacer(Modifier.padding(top = 20.dp))
            SectionLabel("Engine")
            Spacer(Modifier.padding(top = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Engine depth",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.text,
                    )
                    Text(
                        text = "Higher depth is stronger but slower.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Depth $engineDepth",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text,
                )
            }
            Spacer(Modifier.padding(top = 4.dp))
            Slider(
                value = engineDepth.toFloat(),
                onValueChange = { onEngineDepthChange(it.roundToInt()) },
                valueRange = 10f..20f,
                steps = 9,
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "10",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "20",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }

            Spacer(Modifier.padding(top = 20.dp))
            SectionLabel("Appearance")
            Spacer(Modifier.padding(top = 8.dp))
            Text(
                text = "Theme",
                style = MaterialTheme.typography.titleSmall,
                color = colors.text,
            )
            Text(
                text = "Switch between light and dark mode, or follow your device.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            Spacer(Modifier.padding(top = 12.dp))
            SegmentedControl(
                options = listOf("System", "Light", "Dark"),
                selectedIndex = when (themeMode) {
                    "light" -> 1
                    "dark" -> 2
                    else -> 0
                },
                    onSelect = { index ->
                        onThemeModeChange(
                            when (index) {
                                1 -> "light"
                                2 -> "dark"
                                else -> "system"
                            }
                        )
                    },
                )

            Spacer(Modifier.padding(top = 12.dp))
            SettingsToggleRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Glass UI",
                subtitle = "Frosted glass surfaces. Turn off for the classic look.",
                checked = glassUiEnabled,
                onCheckedChange = { onToggleGlassUi() },
            )

            Spacer(Modifier.padding(top = 18.dp))
            SettingsNavRow(
                icon = Icons.Rounded.GridView,
                title = "Chessboard",
                subtitle = "Current: $boardSkinName",
                onClick = onOpenBoardPicker,
            )
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = CDTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.surfaceMuted)
                .border(1.dp, colors.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.text,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = CDTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.surfaceMuted)
                .border(1.dp, colors.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.text,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
