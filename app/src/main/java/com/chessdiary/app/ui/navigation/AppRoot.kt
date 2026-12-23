package com.chessdiary.app.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chessdiary.app.AnalysisState
import com.chessdiary.app.MainViewModel
import com.chessdiary.app.ui.components.AnalysisFailedDialog
import com.chessdiary.app.ui.components.AnalysisProgressDialog
import com.chessdiary.app.ui.components.BottomNav
import com.chessdiary.app.ui.components.MinimalTopBar
import com.chessdiary.app.ui.components.SettingsSheet
import com.chessdiary.app.ui.screens.BoardScreen
import com.chessdiary.app.ui.screens.HomeScreen
import com.chessdiary.app.ui.screens.LibraryScreen
import com.chessdiary.app.ui.screens.ReviewScreen
import com.chessdiary.app.ui.theme.CDTheme

private val ROOT_ROUTES = setOf("home", "board", "library")

@Composable
fun ChessDiaryAppRoot(
    viewModel: MainViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: "home"
    val isRoot = route in ROOT_ROUTES

    val chessCom by viewModel.chessCom.collectAsStateWithLifecycle()
    val pgn by viewModel.pgn.collectAsStateWithLifecycle()
    val board by viewModel.board.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val hapticsEnabled by viewModel.hapticsEnabled.collectAsStateWithLifecycle()
    val soundEnabled by viewModel.soundEnabled.collectAsStateWithLifecycle()
    val engineDepth by viewModel.engineDepth.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val savedGames by viewModel.savedGames.collectAsStateWithLifecycle()
    var showSettings by rememberSaveable { mutableStateOf(false) }

    // Keep haptics silent while the app is in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackground()
                Lifecycle.Event.ON_START -> viewModel.onAppForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(analysisState) {
        val state = analysisState
        if (state is AnalysisState.Completed) {
            viewModel.onAnalysisCompletedHandled()
            navController.navigate("review/${state.gameId}") {
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = CDTheme.colors.background,
        // Top/bottom bars apply their own status/navigation-bar padding. Keeping the
        // scaffold insets empty avoids double padding when a route has no bottom bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (isRoot) {
                MinimalTopBar(
                    title = "Chess Diary",
                    onOpenSettings = { showSettings = true },
                )
            }
        },
        bottomBar = {
            if (isRoot) {
                BottomNav(
                    selected = route,
                    onSelect = { destination ->
                        navController.navigate(destination) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .imePadding(),
        ) {
            composable("home") {
                HomeScreen(
                    chessCom = chessCom,
                    pgn = pgn,
                    board = board,
                    onUsernameChange = viewModel::onUsernameChange,
                    onFetchChessCom = viewModel::fetchChessCom,
                    onAnalyzeChessCom = viewModel::analyzeChessCom,
                    onPgnChange = viewModel::onPgnChange,
                    onPgnPerspectiveChange = viewModel::onPgnPerspectiveChange,
                    onAnalyzePgn = viewModel::analyzePgn,
                    onOpenBoard = {
                        navController.navigate("board") {
                            launchSingleTop = true
                        }
                    },
                    onAnalyzeBoard = viewModel::analyzeBoard,
                )
            }
            composable("board") {
                BoardScreen(
                    state = board,
                    onEnsureEval = viewModel::ensureBoardEval,
                    onSquareTap = viewModel::boardTap,
                    onChoosePromotion = viewModel::choosePromotion,
                    onCancelPromotion = viewModel::cancelPromotion,
                    onUndo = viewModel::boardUndo,
                    onReset = viewModel::boardReset,
                    onFlip = viewModel::boardFlip,
                    onFirst = viewModel::boardFirst,
                    onPrev = viewModel::boardPrev,
                    onNext = viewModel::boardNext,
                    onLast = viewModel::boardLast,
                    onJump = viewModel::boardJump,
                    onAnalyze = viewModel::analyzeBoard,
                )
            }
            composable("library") {
                LibraryScreen(
                    games = savedGames,
                    onOpen = { id -> navController.navigate("review/$id") },
                    onDelete = viewModel::deleteSavedGame,
                    onGoHome = {
                        navController.navigate("home") {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(
                route = "review/{gameId}",
                arguments = listOf(navArgument("gameId") { type = NavType.StringType }),
            ) { entry ->
                val gameId = entry.arguments?.getString("gameId").orEmpty()
                val gameFlow = remember(gameId) { viewModel.savedGameFlow(gameId) }
                val game by gameFlow.collectAsStateWithLifecycle(initialValue = null)
                ReviewScreen(
                    game = game,
                    soundEnabled = soundEnabled,
                    hapticsEnabled = hapticsEnabled,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { showSettings = true },
                )
            }
        }
    }

    val overlay = analysisState
    if (overlay is AnalysisState.Running) {
        AnalysisProgressDialog(state = overlay, onCancel = viewModel::cancelAnalysis)
    } else if (overlay is AnalysisState.Failed) {
        AnalysisFailedDialog(state = overlay, onDismiss = viewModel::dismissAnalysisError)
    }

    if (showSettings) {
        SettingsSheet(
            soundEnabled = soundEnabled,
            hapticsEnabled = hapticsEnabled,
            engineDepth = engineDepth,
            themeMode = themeMode,
            onToggleSound = viewModel::toggleSound,
            onToggleHaptics = viewModel::toggleHaptics,
            onEngineDepthChange = viewModel::setEngineDepth,
            onThemeModeChange = viewModel::setThemeMode,
            onDismiss = { showSettings = false },
        )
    }
}
