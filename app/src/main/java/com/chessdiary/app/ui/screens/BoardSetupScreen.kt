package com.chessdiary.app.ui.screens

import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.chessdiary.app.BOARD_ELO_STEP
import com.chessdiary.app.BOARD_MODE_ENGINE
import com.chessdiary.app.BOARD_MODE_HUMAN
import com.chessdiary.app.BoardState
import com.chessdiary.app.MAX_BOARD_ELO
import com.chessdiary.app.MAX_CUSTOM_CLOCK_MINUTES
import com.chessdiary.app.MAX_CUSTOM_INCREMENT_SECONDS
import com.chessdiary.app.MIN_BOARD_ELO
import com.chessdiary.app.MIN_CUSTOM_CLOCK_MINUTES
import com.chessdiary.app.MIN_CUSTOM_INCREMENT_SECONDS
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.snapBoardElo
import com.chessdiary.app.ui.components.MinimalTextField
import com.chessdiary.app.ui.components.OutlineCard
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.SectionLabel
import com.chessdiary.app.ui.components.SegmentedControl
import com.chessdiary.app.ui.components.glassSurface
import com.chessdiary.app.ui.components.isTablet
import com.chessdiary.app.ui.theme.CDTheme
import kotlin.math.roundToInt

private val TIME_CONTROL_ENTRIES = listOf(
    "none" to "No timer",
    "1" to "1 min",
    "3" to "3 min",
    "5" to "5 min",
    "10" to "10 min",
    "15" to "15 min",
    "30" to "30 min",
    "custom" to "Custom",
)

private val INCREMENT_ENTRIES = listOf(
    "1" to "+1 sec",
    "2" to "+2 sec",
    "3" to "+3 sec",
    "5" to "+5 sec",
    "10" to "+10 sec",
    "custom" to "Custom",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BoardSetupScreen(
    state: BoardState,
    onModeChange: (String) -> Unit,
    onPlayerSideChange: (String) -> Unit,
    onEngineEloChange: (Int) -> Unit,
    onEloStepHaptic: (View, Boolean) -> Unit,
    onTimeControlChange: (String) -> Unit,
    onCustomClockMinutesChange: (Int) -> Unit,
    onIncrementEnabledChange: (Boolean) -> Unit,
    onIncrementOptionChange: (String) -> Unit,
    onCustomIncrementSecondsChange: (Int) -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val view = LocalView.current
    val contentMaxWidth = if (isTablet()) 720.dp else 640.dp
    var showCustomTimeDialog by remember { mutableStateOf(false) }
    var showCustomIncrementDialog by remember { mutableStateOf(false) }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = contentMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            SectionLabel("Interactive board")
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Play a game",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.text,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Challenge Stockfish at your level or play two players on this device.",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.muted,
            )

            Spacer(Modifier.height(18.dp))

            OutlineCard {
                SectionLabel("Mode")
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                    options = listOf("Stockfish", "2 Players"),
                    selectedIndex = if (state.mode == BOARD_MODE_ENGINE) 0 else 1,
                    onSelect = { index ->
                        onModeChange(if (index == 0) BOARD_MODE_ENGINE else BOARD_MODE_HUMAN)
                    },
                )

                Spacer(Modifier.height(18.dp))
                SectionLabel("Color")
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                    options = listOf("White", "Black"),
                    selectedIndex = if (state.playerSide == SIDE_BLACK) 1 else 0,
                    onSelect = { index ->
                        onPlayerSideChange(if (index == 0) SIDE_WHITE else SIDE_BLACK)
                    },
                )

                AnimatedContent(
                    targetState = state.mode == BOARD_MODE_ENGINE,
                    transitionSpec = {
                        (fadeIn(tween(durationMillis = 170, delayMillis = 20)) togetherWith
                            fadeOut(tween(durationMillis = 110))).using(
                            SizeTransform(clip = false) { _, _ ->
                                tween(durationMillis = 180, easing = FastOutSlowInEasing)
                            }
                        )
                    },
                    label = "boardSetupMode",
                ) { engineMode ->
                Column(modifier = Modifier.fillMaxWidth()) {
                if (engineMode) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "You play ${state.playerSide.lowercase().replaceFirstChar { it.uppercase() }} · Stockfish plays ${if (state.playerSide == SIDE_WHITE) "Black" else "White"}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )

                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionLabel("Stockfish level")
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${state.engineElo} Elo",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.text,
                        )
                    }
                    Spacer(Modifier.height(4.dp))

                    val interactionSource = remember { MutableInteractionSource() }
                    val sliderColors = SliderDefaults.colors(
                        thumbColor = colors.text,
                        activeTrackColor = colors.text,
                        activeTickColor = Color.Transparent,
                        inactiveTrackColor = colors.surfaceMuted,
                        inactiveTickColor = Color.Transparent,
                    )
                    var lastHapticElo by remember { mutableStateOf(state.engineElo) }
                    Slider(
                        value = state.engineElo.toFloat(),
                        onValueChange = { raw ->
                            val snapped = snapBoardElo(raw.roundToInt())
                            if (snapped != lastHapticElo) {
                                lastHapticElo = snapped
                                onEngineEloChange(snapped)
                                val atBoundary = snapped == MIN_BOARD_ELO || snapped == MAX_BOARD_ELO
                                onEloStepHaptic(view, atBoundary)
                            } else if (snapped != state.engineElo) {
                                onEngineEloChange(snapped)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        valueRange = MIN_BOARD_ELO.toFloat()..MAX_BOARD_ELO.toFloat(),
                        steps = (MAX_BOARD_ELO - MIN_BOARD_ELO) / BOARD_ELO_STEP - 1,
                        colors = sliderColors,
                        interactionSource = interactionSource,
                        thumb = {
                            SliderDefaults.Thumb(
                                interactionSource = interactionSource,
                                colors = sliderColors,
                                enabled = true,
                                thumbSize = DpSize(32.dp, 32.dp),
                            )
                        },
                        track = { sliderState ->
                            SliderDefaults.Track(
                                sliderState = sliderState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp),
                                enabled = true,
                                colors = sliderColors,
                            )
                        },
                    )
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${if (state.playerSide == SIDE_WHITE) "White" else "Black"} plays at the bottom · both sides are played on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )

                    Spacer(Modifier.height(20.dp))
                    SectionLabel("Time control")
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TIME_CONTROL_ENTRIES.forEach { (value, label) ->
                            ChoiceChip(
                                text = label,
                                selected = state.clockTimeControl == value,
                                onClick = {
                                    if (value == "custom") {
                                        showCustomTimeDialog = true
                                    } else {
                                        onTimeControlChange(value)
                                    }
                                },
                            )
                        }
                    }
                    if (state.clockTimeControl == "custom") {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Custom time: ${state.clockCustomMinutes} min",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionLabel("Increment")
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Add time after each move.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted,
                            )
                        }
                        Switch(
                            checked = state.clockIncrementEnabled,
                            onCheckedChange = onIncrementEnabledChange,
                        )
                    }
                    AnimatedVisibility(
                        visible = state.clockIncrementEnabled,
                        enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                        exit = fadeOut(tween(100)) + shrinkVertically(tween(150)),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                INCREMENT_ENTRIES.forEach { (value, label) ->
                                    ChoiceChip(
                                        text = label,
                                        selected = state.clockIncrementOption == value,
                                        onClick = {
                                            if (value == "custom") {
                                                showCustomIncrementDialog = true
                                            } else {
                                                onIncrementOptionChange(value)
                                            }
                                        },
                                    )
                                }
                            }
                            if (state.clockIncrementOption == "custom") {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Custom increment: +${state.clockCustomIncrementSeconds} sec",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.muted,
                                )
                            }
                        }
                    }
                }
                }
                }
            }

            Spacer(Modifier.height(18.dp))

            PillButton(
                text = "Start",
                onClick = onPlay,
                icon = Icons.Rounded.PlayArrow,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 54.dp,
            )
        }
    }

    if (showCustomTimeDialog) {
        CustomNumberDialog(
            title = "Custom time control",
            initialValue = state.clockCustomMinutes,
            unitLabel = "minutes",
            minValue = MIN_CUSTOM_CLOCK_MINUTES,
            maxValue = MAX_CUSTOM_CLOCK_MINUTES,
            onConfirm = { minutes ->
                showCustomTimeDialog = false
                onCustomClockMinutesChange(minutes)
            },
            onDismiss = { showCustomTimeDialog = false },
        )
    }

    if (showCustomIncrementDialog) {
        CustomNumberDialog(
            title = "Custom increment",
            initialValue = state.clockCustomIncrementSeconds,
            unitLabel = "seconds",
            minValue = MIN_CUSTOM_INCREMENT_SECONDS,
            maxValue = MAX_CUSTOM_INCREMENT_SECONDS,
            onConfirm = { seconds ->
                showCustomIncrementDialog = false
                onCustomIncrementSecondsChange(seconds)
            },
            onDismiss = { showCustomIncrementDialog = false },
        )
    }
}

@Composable
private fun ChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    val shape = RoundedCornerShape(50)
    val selectionFraction by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "chipSelection",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.text,
        animationSpec = tween(durationMillis = 160),
        label = "chipText",
    )
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (glass) {
                        Modifier.glassSurface(shape)
                    } else {
                        Modifier
                            .clip(shape)
                            .background(colors.surfaceMuted)
                            .border(1.dp, colors.border, shape)
                    }
                ),
        )
        if (selectionFraction > 0.001f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = selectionFraction }
                    .clip(shape)
                    .background(colors.primary)
                    .border(1.dp, colors.primary, shape),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun CustomNumberDialog(
    title: String,
    initialValue: Int,
    unitLabel: String,
    minValue: Int,
    maxValue: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CDTheme.colors
    var text by remember { mutableStateOf(initialValue.toString()) }
    val parsed = text.trim().toIntOrNull()
    val valid = parsed != null && parsed in minValue..maxValue
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.text,
        textContentColor = colors.muted,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
            )
        },
        text = {
            Column {
                Text(
                    text = "Enter $minValue to $maxValue $unitLabel.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
                Spacer(Modifier.height(12.dp))
                MinimalTextField(
                    value = text,
                    onValueChange = { next ->
                        if (next.length <= 3 && next.all { it.isDigit() }) text = next
                    },
                    placeholder = initialValue.toString(),
                    isError = text.isNotEmpty() && !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            PillButton(
                text = "Set",
                onClick = { parsed?.let(onConfirm) },
                enabled = valid,
                minHeight = 40.dp,
                horizontalPadding = 16.dp,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.text)
            }
        },
    )
}
