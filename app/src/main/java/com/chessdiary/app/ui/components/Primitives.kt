package com.chessdiary.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.coroutineScope
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessdiary.app.ui.theme.CDTheme
import com.chessdiary.app.ui.theme.ChessDiaryColors

enum class PillKind { Primary, Secondary, Ghost, Danger }

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    kind: PillKind = PillKind.Primary,
    icon: ImageVector? = null,
    horizontalPadding: Dp = 20.dp,
    minHeight: Dp = 48.dp,
) {
    val colors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    val shape = RoundedCornerShape(50)
    val background = when (kind) {
        PillKind.Primary -> colors.primary
        PillKind.Secondary, PillKind.Ghost -> Color.Transparent
        PillKind.Danger -> colors.error
    }
    val foreground = when (kind) {
        PillKind.Primary -> colors.onPrimary
        PillKind.Secondary, PillKind.Ghost -> colors.text
        PillKind.Danger -> Color.White
    }
    val border = if (kind == PillKind.Secondary) colors.border else Color.Transparent
    val surfaceModifier = if (glass) {
        when (kind) {
            PillKind.Primary -> Modifier
                .shadow(6.dp, shape, clip = false)
                .clip(shape)
                .background(colors.primary)
                .border(1.dp, Color.White.copy(alpha = if (colors.dark) 0.20f else 0.35f), shape)
            PillKind.Secondary -> Modifier.glassSurface(shape, strong = true)
            PillKind.Danger -> Modifier
                .shadow(6.dp, shape, clip = false)
                .clip(shape)
                .background(colors.error.copy(alpha = 0.92f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            PillKind.Ghost -> Modifier.clip(shape)
        }
    } else {
        Modifier
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
    }

    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .alpha(if (enabled) 1f else 0.4f)
            .then(surfaceModifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 44.dp,
) {
    val colors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    Box(
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.3f)
            .then(
                if (glass) {
                    Modifier.glassSurface(CircleShape)
                } else {
                    Modifier
                        .clip(CircleShape)
                        .border(1.dp, colors.border, CircleShape)
                }
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.text,
            modifier = Modifier.size(size * 0.46f),
        )
    }
}

@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (glass) {
                    Modifier.glassSurface(shape)
                } else {
                    Modifier
                        .clip(shape)
                        .background(colors.surfaceMuted)
                        .border(1.dp, colors.border, shape)
                }
            )
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val selectionFraction by animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = tween(durationMillis = 180),
                label = "segmentSelection",
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) colors.text else colors.muted,
                animationSpec = tween(durationMillis = 180),
                label = "segmentText",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(shape)
                    .clickable(role = Role.Tab) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                if (selectionFraction > 0.001f) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer { alpha = selectionFraction }
                            .then(
                                if (glass) {
                                    Modifier.glassSurface(shape, strong = true)
                                } else {
                                    Modifier
                                        .clip(shape)
                                        .background(colors.surface)
                                        .border(1.dp, colors.border, shape)
                                }
                            ),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }
        }
    }
}

@Composable
fun OutlineCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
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
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.3.sp,
        ),
        color = CDTheme.colors.muted,
    )
}

@Composable
fun MinimalTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = CDTheme.colors
    val shape = if (singleLine) RoundedCornerShape(50) else RoundedCornerShape(18.dp)
    val borderColor = if (isError) colors.error else colors.border
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        maxLines = if (singleLine) 1 else 14,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.text),
        cursorBrush = SolidColor(colors.text),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        decorationBox = { innerTextField ->
            val glass = CDTheme.glassEnabled
            val containerModifier = if (glass) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (singleLine) 52.dp else 172.dp)
                    .glassSurface(shape)
                    .then(
                        if (isError) {
                            Modifier.border(1.dp, colors.error, shape)
                        } else {
                            Modifier
                        }
                    )
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (singleLine) 52.dp else 172.dp)
                    .clip(shape)
                    .background(colors.background)
                    .border(1.dp, borderColor, shape)
            }
            Box(
                modifier = containerModifier
                    .padding(horizontal = 20.dp, vertical = if (singleLine) 13.dp else 16.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.muted,
                    )
                }
                innerTextField()
            }
        },
    )
}

@Composable
fun LabelChip(
    label: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val color = CDTheme.colors.labelColor(label)
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = if (selected) 0.28f else 0.13f))
            .then(if (selected) Modifier.border(1.dp, color.copy(alpha = 0.65f), shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (count != null) "$label $count" else label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
fun InfoPill(text: String, modifier: Modifier = Modifier) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .border(1.dp, colors.border, shape)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(colors.primary)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = colors.text,
            maxLines = 1,
        )
    }
}

@Composable
fun ResultBadge(result: String, modifier: Modifier = Modifier) {
    val colors = CDTheme.colors
    val shape = RoundedCornerShape(50)
    Text(
        text = displayResult(result),
        modifier = modifier
            .clip(shape)
            .border(1.dp, colors.border, shape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colors.text,
        maxLines = 1,
    )
}

@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    val colors = CDTheme.colors
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(colors.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "♞",
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 20.sp),
            color = colors.onPrimary,
        )
    }
}

@Composable
fun MinimalTopBar(
    title: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val colors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(if (glass) colors.surface else colors.background)
            .then(
                if (glass) {
                    Modifier.border(1.dp, colors.border, RoundedCornerShape(0.dp))
                } else {
                    Modifier
                }
            )
            .statusBarsPadding()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
            ),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 1100.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                CircleIconButton(
                    icon = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    size = 40.dp,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.text,
                )
            } else {
                BrandMark()
                Spacer(Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                    ),
                    color = colors.text,
                )
            }
            Spacer(Modifier.weight(1f))
            CircleIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Settings",
                onClick = onOpenSettings,
                size = 40.dp,
            )
        }
    }
}

data class NavItem(val route: String, val label: String, val icon: ImageVector)

val AppNavItems = listOf(
    NavItem("home", "Analyse", Icons.Rounded.Home),
    NavItem("board", "Board", Icons.Rounded.GridView),
    NavItem("library", "Library", Icons.Rounded.Bookmarks),
)

@Composable
fun SideNav(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors: ChessDiaryColors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    Column(
        modifier = modifier
            .width(92.dp)
            .fillMaxHeight()
            .background(if (glass) colors.surface else colors.background)
            .padding(horizontal = 10.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppNavItems.forEach { item ->
            val isSelected = item.route == selected
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isSelected) {
                            if (glass) {
                                Modifier.glassSurface(RoundedCornerShape(18.dp), strong = true)
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(colors.surfaceMuted)
                            }
                        } else {
                            Modifier.clip(RoundedCornerShape(18.dp))
                        }
                    )
                    .clickable(role = Role.Tab) { onSelect(item.route) }
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = if (isSelected) colors.text else colors.muted,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (isSelected) colors.text else colors.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun BottomNav(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors: ChessDiaryColors = CDTheme.colors
    val glass = CDTheme.glassEnabled
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (glass) colors.surface else colors.background)
            .navigationBarsPadding()
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppNavItems.forEach { item ->
                val isSelected = item.route == selected
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .then(
                            if (isSelected) {
                                if (glass) {
                                    Modifier.glassSurface(RoundedCornerShape(50), strong = true)
                                } else {
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(colors.surfaceMuted)
                                }
                            } else {
                                Modifier.clip(RoundedCornerShape(50))
                            }
                        )
                        .clickable(role = Role.Tab) { onSelect(item.route) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = if (isSelected) colors.text else colors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) colors.text else colors.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * A button surface that dims to about 80% opacity on press and springs back on
 * release, giving an instant tactile reaction. Wraps any content; the caller
 * supplies the click handler. Disabled buttons stay dimmed and ignore input.
 */
@Composable
fun TactileButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    role: Role = Role.Button,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val pressedState = remember { mutableStateOf<Boolean>(false) }
    val alphaState = animateFloatAsState(
        targetValue = if (pressedState.value && enabled) 0.8f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 400f),
    )

    Box(
        modifier = modifier
            .alpha(alphaState.value)
            .pointerInput(enabled) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Press -> {
                                if (enabled) pressedState.value = true
                            }
                            PointerEventType.Release -> {
                                pressedState.value = false
                                if (enabled) onClick()
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

