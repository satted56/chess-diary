package com.chessdiary.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** True on tablets and other large screens (>= 600dp wide). */
@Composable
fun isTablet(): Boolean = LocalConfiguration.current.screenWidthDp >= 600

/** Wide enough for a side navigation rail (>= 720dp). */
@Composable
fun useNavRail(): Boolean = LocalConfiguration.current.screenWidthDp >= 720

/** Wide enough for two-pane board/review layouts (>= 900dp). */
@Composable
fun useWideLayout(): Boolean = LocalConfiguration.current.screenWidthDp >= 900

/**
 * True when the available area is a landscape tablet (or a wide foldable) and
 * can comfortably show a board beside a secondary pane. Narrow landscape phones
 * keep the single-column layout because a side pane would squeeze the board.
 */
fun shouldUseTwoPane(width: Dp, height: Dp): Boolean =
    width >= 600.dp && width > height
