package com.chessdiary.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.data.db.SavedGameEntity
import com.chessdiary.app.ui.components.CircleIconButton
import com.chessdiary.app.ui.components.OutlineCard
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.PillKind
import com.chessdiary.app.ui.components.ResultBadge
import com.chessdiary.app.ui.components.SectionLabel
import com.chessdiary.app.ui.components.formatDateMillis
import com.chessdiary.app.ui.components.glassSurface
import com.chessdiary.app.ui.components.formatPct
import com.chessdiary.app.ui.components.isTablet
import com.chessdiary.app.ui.components.sourceLabel
import com.chessdiary.app.ui.theme.CDTheme

@Composable
fun LibraryScreen(
    games: List<SavedGameEntity>,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<SavedGameEntity?>(null) }
    val colors = CDTheme.colors
    val twoColumns = isTablet()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .widthIn(max = 1000.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        item {
            Column {
                SectionLabel("Saved locally")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Your library.",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.text,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (games.isEmpty()) {
                        "Analysed games stay on this device so you can revisit them anytime."
                    } else {
                        "${games.size} analysed ${if (games.size == 1) "game" else "games"}, stored only on this device."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.muted,
                )
            }
        }

        if (games.isEmpty()) {
            item {
                OutlineCard(contentPadding = PaddingValues(28.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceMuted),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmarks,
                                contentDescription = null,
                                tint = colors.text,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Nothing reviewed yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Run your first analysis and it will appear here with its accuracy and move labels.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                        Spacer(Modifier.height(18.dp))
                        PillButton(
                            text = "Analyse a game",
                            onClick = onGoHome,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        } else if (twoColumns) {
            val rows = games.chunked(2)
            items(rows, key = { row -> row.first().id }) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEach { game ->
                        Box(Modifier.weight(1f)) {
                            LibraryCard(
                                game = game,
                                onOpen = { onOpen(game.id) },
                                onDelete = { pendingDelete = game },
                            )
                        }
                    }
                    if (row.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(games, key = { it.id }) { game ->
                LibraryCard(
                    game = game,
                    onOpen = { onOpen(game.id) },
                    onDelete = { pendingDelete = game },
                )
            }
        }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = colors.surface,
            titleContentColor = colors.text,
            textContentColor = colors.muted,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Delete this review?",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )
            },
            text = {
                Text(
                    text = "“${target.title}” and its analysis will be removed from this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            },
            confirmButton = {
                PillButton(
                    text = "Delete",
                    onClick = {
                        onDelete(target.id)
                        pendingDelete = null
                    },
                    kind = PillKind.Danger,
                    minHeight = 40.dp,
                    horizontalPadding = 16.dp,
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = colors.text)
                }
            },
        )
    }
}

@Composable
private fun LibraryCard(
    game: SavedGameEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (CDTheme.glassEnabled) {
                    Modifier.glassSurface(shape, strong = true)
                } else {
                    Modifier
                        .clip(shape)
                        .background(colors.surface)
                        .border(1.dp, colors.border, shape)
                }
            )
            .clickable(onClick = onOpen)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    ResultBadge(game.result)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = listOf(
                        sourceLabel(game.source).takeIf { it.isNotBlank() } ?: "",
                        formatDateMillis(game.savedAt.takeIf { it > 0 } ?: game.playedAt * 1000L),
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
            Spacer(Modifier.width(8.dp))
            CircleIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete saved game",
                onClick = onDelete,
                size = 38.dp,
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AccuracyCell(
                label = "White",
                name = game.whiteName,
                accuracy = game.whiteAccuracy,
                highlighted = game.perspective == SIDE_WHITE,
                modifier = Modifier.weight(1f),
            )
            AccuracyCell(
                label = "Black",
                name = game.blackName,
                accuracy = game.blackAccuracy,
                highlighted = game.perspective == SIDE_BLACK,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AccuracyCell(
    label: String,
    name: String,
    accuracy: Double?,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .then(
                if (CDTheme.glassEnabled) {
                    Modifier.glassSurface(shape, strong = highlighted)
                } else {
                    Modifier
                        .clip(shape)
                        .background(if (highlighted) colors.surfaceMuted else colors.surface)
                        .border(1.dp, colors.border, shape)
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.muted,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = formatPct(accuracy),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.text,
            maxLines = 1,
        )
    }
}
