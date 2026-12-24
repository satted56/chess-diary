package com.chessdiary.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chessdiary.app.BOARD_ELO_LEVELS
import com.chessdiary.app.BOARD_MODE_ENGINE
import com.chessdiary.app.BOARD_MODE_HUMAN
import com.chessdiary.app.BoardState
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.ui.components.OutlineCard
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.SectionLabel
import com.chessdiary.app.ui.components.SegmentedControl
import com.chessdiary.app.ui.theme.CDTheme

@Composable
fun BoardSetupScreen(
    state: BoardState,
    onModeChange: (String) -> Unit,
    onPlayerSideChange: (String) -> Unit,
    onEngineEloChange: (Int) -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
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
                    options = listOf("vs Stockfish", "2 Players"),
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
                    Spacer(Modifier.height(10.dp))
                    BOARD_ELO_LEVELS.chunked(3).forEachIndexed { rowIndex, rowElos ->
                        if (rowIndex > 0) Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowElos.forEach { elo ->
                                EloPill(
                                    elo = elo,
                                    selected = elo == state.engineElo,
                                    onClick = { onEngineEloChange(elo) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - rowElos.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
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

@Composable
private fun EloPill(
    elo: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(if (selected) colors.primary else colors.surfaceMuted)
            .border(1.dp, if (selected) colors.primary else colors.border, shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$elo",
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) colors.onPrimary else colors.text,
            maxLines = 1,
        )
    }
}
