package com.chessdiary.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/** True on tablets and other large screens (>= 600dp wide). */
@Composable
fun isTablet(): Boolean = LocalConfiguration.current.screenWidthDp >= 600

/** Wide enough for a side navigation rail (>= 720dp). */
@Composable
fun useNavRail(): Boolean = LocalConfiguration.current.screenWidthDp >= 720

/** Wide enough for two-pane board/review layouts (>= 900dp). */
@Composable
fun useWideLayout(): Boolean = LocalConfiguration.current.screenWidthDp >= 900
