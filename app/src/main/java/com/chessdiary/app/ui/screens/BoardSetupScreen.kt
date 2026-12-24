package com.chessdiary.app.ui.screens

import android.view.View
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.chessdiary.app.BOARD_ELO_STEP
import com.chessdiary.app.BOARD_MODE_ENGINE
import com.chessdiary.app.BOARD_MODE_HUMAN
import com.chessdiary.app.BoardState
import com.chessdiary.app.MAX_BOARD_ELO
import com.chessdiary.app.MIN_BOARD_ELO
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.snapBoardElo
import com.chessdiary.app.ui.components.OutlineCard
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.SectionLabel
import com.chessdiary.app.ui.components.SegmentedControl
import com.chessdiary.app.ui.theme.CDTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardSetupScreen(
    state: BoardState,
    onModeChange: (String) -> Unit,
    onPlayerSideChange: (String) -> Unit,
    onEngineEloChange: (Int) -> Unit,
    onEloStepHaptic: (View, Boolean) -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val view = LocalView.current
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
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

                if (state.mode == BOARD_MODE_ENGINE) {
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
}
