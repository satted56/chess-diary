package com.chessdiary.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.chessdiary.app.UiState
import com.chessdiary.app.data.db.AnalysisStatus
import com.chessdiary.app.ui.screens.AnalysisProgressScreen
import com.chessdiary.app.ui.screens.ArchiveScreen
import com.chessdiary.app.ui.screens.PlayScreen
import com.chessdiary.app.ui.screens.ReviewScreen
import com.chessdiary.app.ui.theme.ChessDiaryTheme

sealed class Dest(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    data object Play : Dest("play", "Play", Icons.Outlined.SportsEsports)
    data object Archive : Dest("archive", "Archive", Icons.Outlined.Archive)
    data object Review : Dest("review", "Review", Icons.Outlined.Insights)
    data object Analysis : Dest("analysis", "Analysis", Icons.Outlined.Insights)
}

private val bottomDests = listOf(Dest.Play, Dest.Archive, Dest.Review)

@Composable
fun ChessDiaryApp(
    state: UiState,
    onUsernameChange: (String) -> Unit,
    onConnect: () -> Unit,
    onChangeAccount: () -> Unit,
    onGameSelected: (String) -> Unit,
    onStartAnalysis: (String) -> Unit,
    onCancelAnalysis: (String) -> Unit,
    engine: com.chessdiary.app.engine.StockfishEngine? = null,
) {
    val c = ChessDiaryTheme.colors
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val selectedGame = state.games.firstOrNull { it.id == state.selectedGameId } ?: state.games.firstOrNull()
    val latestGame = state.games.firstOrNull()

    val reviewSubtitle = selectedGame?.let { g ->
        if (g.analysisStatus == AnalysisStatus.DONE && g.whiteAccuracy != null && g.blackAccuracy != null) {
            "${g.whiteAccuracy.toInt()}% · ${g.blackAccuracy.toInt()}%"
        } else null
    }

    fun navigateToReview() {
        navController.navigate(Dest.Review.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToAnalysis() {
        navController.navigate(Dest.Analysis.route) {
            launchSingleTop = true
        }
    }

    fun handleGameTap(gameId: String) {
        val game = state.games.firstOrNull { it.id == gameId } ?: return
        onGameSelected(gameId)
        when {
            game.analysisStatus == AnalysisStatus.DONE -> navigateToReview()
            game.analysisStatus == AnalysisStatus.ANALYZING ||
                game.id == state.activeAnalysisGameId ||
                game.id in state.queuedGameIds -> navigateToAnalysis()
            else -> {
                onStartAnalysis(gameId)
                navigateToAnalysis()
            }
        }
    }

    Scaffold(
        containerColor = c.background,
        topBar = { AppHeader() },
        bottomBar = {
            Column {
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(c.border))
                NavigationBar(containerColor = c.background, tonalElevation = 0.dp) {
                    bottomDests.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        val subtitle = if (dest is Dest.Review) reviewSubtitle else null
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(text = dest.label, style = MaterialTheme.typography.labelMedium)
                                    if (subtitle != null) {
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = if (selected) c.accent else c.muted,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.accent,
                                selectedTextColor = c.accent,
                                indicatorColor = c.accent.copy(alpha = 0.10f),
                                unselectedIconColor = c.muted,
                                unselectedTextColor = c.muted,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Dest.Play.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Dest.Play.route) {
                PlayScreen(
                    lastGame = latestGame,
                    onReviewLastGame = {
                        latestGame?.let { handleGameTap(it.id) }
                    },
                )
            }
            composable(Dest.Archive.route) {
                ArchiveScreen(
                    usernameInput = state.usernameInput,
                    savedUsername = state.savedUsername,
                    isEditingUsername = state.isEditingUsername,
                    syncStatus = state.syncStatus,
                    syncMessage = state.syncMessage,
                    games = state.games,
                    onUsernameChange = onUsernameChange,
                    onConnect = onConnect,
                    onChangeAccount = onChangeAccount,
                    onGameClick = { id -> handleGameTap(id) },
                    engine = engine,
                    queuedGameIds = state.queuedGameIds,
                )
            }
            composable(Dest.Review.route) {
                ReviewScreen(game = selectedGame, moves = state.selectedGameMoves)
            }
            composable(Dest.Analysis.route) {
                AnalysisProgressScreen(
                    game = selectedGame,
                    activeAnalysisGameId = state.activeAnalysisGameId,
                    queuedGameIds = state.queuedGameIds,
                    onCancel = {
                        selectedGame?.let { onCancelAnalysis(it.id) }
                        if (!navController.popBackStack()) {
                            navController.navigate(Dest.Archive.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    onRetry = {
                        selectedGame?.let { onStartAnalysis(it.id) }
                    },
                    onOpenReview = { navigateToReview() },
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

@Composable
private fun AppHeader() {
    val c = ChessDiaryTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.background),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "\u265E",
                    color = c.onAccent,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 1.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Chess Diary",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = c.text,
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(c.border))
    }
}
