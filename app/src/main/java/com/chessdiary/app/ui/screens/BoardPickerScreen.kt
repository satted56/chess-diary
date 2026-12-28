package com.chessdiary.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.ui.components.ChessBoardView
import com.chessdiary.app.ui.components.CircleIconButton
import com.chessdiary.app.ui.components.PillButton
import com.chessdiary.app.ui.components.glassAppBackground
import com.chessdiary.app.ui.components.isTablet
import com.chessdiary.app.ui.theme.BoardSkin
import com.chessdiary.app.ui.theme.CDTheme
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun BoardPickerDialog(
    skins: List<BoardSkin>,
    appliedSkinId: String,
    onApply: (String) -> Unit,
    onCenteredChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BoardPickerContent(
            skins = skins,
            appliedSkinId = appliedSkinId,
            onApply = onApply,
            onCenteredChanged = onCenteredChanged,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun BoardPickerContent(
    skins: List<BoardSkin>,
    appliedSkinId: String,
    onApply: (String) -> Unit,
    onCenteredChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CDTheme.colors
    val tablet = isTablet()
    BackHandler(onBack = onDismiss)
    if (skins.isEmpty()) return

    val startIndex = remember(skins, appliedSkinId) {
        skins.indexOfFirst { it.id == appliedSkinId }.takeIf { it >= 0 } ?: 0
    }
    val position = remember { Animatable(startIndex.toFloat()) }
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    val displayPosition = dragPosition ?: position.value
    val skinCount = skins.size
    val centerIndex = positiveMod(displayPosition.roundToInt(), skinCount)
    val centeredSkin = skins[centerIndex]
    val previewBoard = remember { ChessBoard.fromFen(ChessBoard.START_FEN) }
    val scope = rememberCoroutineScope()

    var lastCenteredIndex by remember { mutableStateOf(startIndex) }
    LaunchedEffect(centerIndex) {
        if (centerIndex != lastCenteredIndex) {
            lastCenteredIndex = centerIndex
            onCenteredChanged()
        }
    }

    fun snapTo(targetPosition: Float) {
        dragPosition = null
        scope.launch {
            position.animateTo(
                targetValue = targetPosition,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 380f,
                ),
            )
            val normalized = positiveMod(targetPosition.roundToInt(), skinCount).toFloat()
            if (normalized != position.value) {
                // A full lap looks identical, so normalising at rest is invisible.
                position.snapTo(normalized)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .glassAppBackground()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onDismiss,
                    size = 40.dp,
                )
                Spacer(Modifier.size(12.dp))
                Text(
                    text = "Chessboard",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text,
                )
            }

            Text(
                text = "Choose a board",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.text,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
            )
            Text(
                text = "Swipe or tap a side board to preview it.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                modifier = Modifier.padding(horizontal = 24.dp),
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp),
            ) {
                val cardSize = minOf(
                    maxWidth * 0.60f,
                    maxHeight * (if (tablet) 0.68f else 0.55f),
                    if (tablet) 440.dp else 340.dp,
                )
                val spacing = cardSize * 0.35f
                val spacingPx = with(LocalDensity.current) { spacing.toPx() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(skins.size, spacingPx) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    dragPosition = position.value
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    val current = dragPosition ?: position.value
                                    dragPosition = current - dragAmount / spacingPx
                                },
                                onDragEnd = {
                                    val end = dragPosition ?: position.value
                                    val target = end.roundToInt()
                                    scope.launch {
                                        position.snapTo(end)
                                        dragPosition = null
                                        position.animateTo(
                                            targetValue = target.toFloat(),
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = 380f,
                                            ),
                                        )
                                        val normalized = positiveMod(target, skinCount).toFloat()
                                        if (normalized != position.value) {
                                            position.snapTo(normalized)
                                        }
                                    }
                                },
                                onDragCancel = {
                                    val end = dragPosition ?: position.value
                                    val target = end.roundToInt()
                                    scope.launch {
                                        position.snapTo(end)
                                        dragPosition = null
                                        position.animateTo(
                                            targetValue = target.toFloat(),
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = 380f,
                                            ),
                                        )
                                        val normalized = positiveMod(target, skinCount).toFloat()
                                        if (normalized != position.value) {
                                            position.snapTo(normalized)
                                        }
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    skins.forEachIndexed { index, skin ->
                        // Shortest signed distance around the loop so the coverflow
                        // always shows layers on both sides. Each skin is drawn once,
                        // so fewer than five boards can never repeat a neighbour.
                        val distance = cyclicDistance(index, displayPosition, skinCount)
                        val absDistance = abs(distance)
                        if (absDistance <= 2.5f) {
                            val firstLayer = absDistance.coerceAtMost(1f)
                            val secondLayer = (absDistance - 1f).coerceIn(0f, 1f)
                            val scale = (1f - 0.28f * firstLayer - 0.22f * secondLayer)
                                .coerceAtLeast(0.44f)
                            val layerAlpha = (1f - 0.22f * firstLayer - 0.16f * secondLayer)
                                .coerceAtLeast(0.38f)
                            val edgeFade = ((2.5f - absDistance) / 0.45f).coerceIn(0f, 1f)
                            val cardModifier = Modifier
                                .align(Alignment.Center)
                                .zIndex(-absDistance)
                                .size(cardSize)
                                .graphicsLayer {
                                    translationX = distance * spacingPx
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = layerAlpha * edgeFade
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .then(
                                    if (absDistance > 0.5f) {
                                        Modifier.pointerInput(index, skinCount) {
                                            detectTapGestures {
                                                val current = dragPosition ?: position.value
                                                val tapDistance = cyclicDistance(index, current, skinCount)
                                                snapTo(current + tapDistance)
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                            ChessBoardView(
                                board = previewBoard,
                                flipped = false,
                                interactive = false,
                                skin = skin,
                                modifier = cardModifier,
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = centeredSkin.name,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text,
                )
                Text(
                    text = "${centerIndex + 1} of ${skins.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = "Apply",
                    onClick = { onApply(centeredSkin.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 320.dp),
                )
            }
        }
    }
}

private fun positiveMod(value: Int, mod: Int): Int = ((value % mod) + mod) % mod

private fun cyclicDistance(index: Int, position: Float, count: Int): Float {
    var distance = (index - position) % count.toFloat()
    val half = count / 2f
    if (distance > half) distance -= count
    if (distance < -half) distance += count
    return distance
}
