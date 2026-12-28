package com.chessdiary.app.ui.navigation

import android.app.Activity
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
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
import com.chessdiary.app.ui.screens.BoardPickerDialog
import com.chessdiary.app.ui.components.SideNav
import com.chessdiary.app.ui.components.useNavRail
import com.chessdiary.app.ui.screens.BoardScreen
import com.chessdiary.app.ui.screens.BoardSetupScreen
import com.chessdiary.app.ui.screens.HomeScreen
import com.chessdiary.app.ui.screens.LibraryScreen
import com.chessdiary.app.ui.screens.ReviewScreen
import com.chessdiary.app.ui.screens.SummaryScreen
import com.chessdiary.app.ui.theme.BoardSkins
import com.chessdiary.app.ui.theme.CDTheme

private val ROOT_ROUTES = setOf("home", "board", "library")
private const val GAME_ROUTE = "board/play"
private const val SUMMARY_ROUTE = "summary/{gameId}"
private const val REVIEW_ROUTE = "review/{gameId}"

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
    val glassUiEnabled by viewModel.glassUiEnabled.collectAsStateWithLifecycle()
    val boardSkinId by viewModel.boardSkinId.collectAsStateWithLifecycle()
    val savedGames by viewModel.savedGames.collectAsStateWithLifecycle()
    val reviewEval by viewModel.reviewEval.collectAsStateWithLifecycle()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showBoardPicker by rememberSaveable { mutableStateOf(false) }
    val boardSkin = remember(boardSkinId) { BoardSkins.byId(boardSkinId) }

    // Keep haptics silent and pause the chess clock while the app is in the
    // background. Rotation recreates the activity but is not a background stop.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val changingConfigurations =
                        (lifecycleOwner as? Activity)?.isChangingConfigurations == true
                    if (!changingConfigurations) viewModel.onAppBackground()
                }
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
            navController.navigate("summary/${state.gameId}") {
                launchSingleTop = true
            }
        }
    }

    val showRail = isRoot && useNavRail()
    val navigateToRoot: (String) -> Unit = { destination ->
        navController.navigate(destination) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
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
            if (isRoot && !showRail) {
                BottomNav(
                    selected = route,
                    onSelect = navigateToRoot,
                )
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                )
                .imePadding(),
        ) {
            if (showRail) {
                SideNav(
                    selected = route,
                    onSelect = navigateToRoot,
                )
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(CDTheme.colors.border)
                )
            }
            NavHost(
                navController = navController,
                startDestination = "home",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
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
                BoardSetupScreen(
                    state = board,
                    onModeChange = viewModel::setBoardMode,
                    onPlayerSideChange = viewModel::setBoardPlayerSide,
                    onEngineEloChange = viewModel::setBoardEngineElo,
                    onEloStepHaptic = viewModel::onEloSliderHaptic,
                    onTimeControlChange = viewModel::setBoardTimeControl,
                    onCustomClockMinutesChange = viewModel::setBoardCustomClockMinutes,
                    onIncrementEnabledChange = viewModel::setBoardClockIncrementEnabled,
                    onIncrementOptionChange = viewModel::setBoardClockIncrementOption,
                    onCustomIncrementSecondsChange = viewModel::setBoardCustomIncrementSeconds,
                    onPlay = {
                        viewModel.startBoardGame()
                        navController.navigate(GAME_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(GAME_ROUTE) {
                BoardScreen(
                    state = board,
                    onEnsureEval = viewModel::ensureBoardEval,
                    onSquareTap = viewModel::boardTap,
                    onSquareSelect = viewModel::boardSelect,
                    onChoosePromotion = viewModel::choosePromotion,
                    onCancelPromotion = viewModel::cancelPromotion,
                    onUndo = viewModel::boardUndo,
                    onReset = viewModel::boardReset,
                    onFlip = viewModel::boardFlip,
                    onAnalyze = viewModel::analyzeBoard,
                    onToggleClockPause = viewModel::toggleBoardClockPause,
                    onBack = {
                        viewModel.leaveBoardGame()
                        navController.popBackStack()
                    },
                    onOpenSettings = { showSettings = true },
                    onBoardDragEnd = { from, to ->
                        to != null && viewModel.boardDragMove(from, to)
                    },
                )
            }
            composable("library") {
                LibraryScreen(
                    games = savedGames,
                    onOpen = { id -> navController.navigate("summary/$id") },
                    onDelete = viewModel::deleteSavedGame,
                    onGoHome = { navigateToRoot("home") },
                )
            }

            composable(
                route = SUMMARY_ROUTE,
                arguments = listOf(navArgument("gameId") { type = NavType.StringType }),
            ) { entry ->
                val gameId = entry.arguments?.getString("gameId").orEmpty()
                val gameFlow = remember(gameId) { viewModel.savedGameFlow(gameId) }
                val game by gameFlow.collectAsStateWithLifecycle(initialValue = null)
                SummaryScreen(
                    game = game,
                    onStartReview = {
                        navController.navigate("review/$gameId") {
                            launchSingleTop = true
                        }
                    },
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { showSettings = true },
                )
            }

            composable(
                route = REVIEW_ROUTE,
                arguments = listOf(navArgument("gameId") { type = NavType.StringType }),
            ) { entry ->
                val gameId = entry.arguments?.getString("gameId").orEmpty()
                val gameFlow = remember(gameId) { viewModel.savedGameFlow(gameId) }
                val game by gameFlow.collectAsStateWithLifecycle(initialValue = null)
                ReviewScreen(
                    game = game,
                    soundEnabled = soundEnabled,
                    hapticsEnabled = hapticsEnabled,
                    reviewEval = reviewEval,
                    onRequestReviewEval = viewModel::requestReviewEval,
                    onStopReviewEval = viewModel::stopReviewEval,
                    onBack = { navController.popBackStack() },
                    onOpenSummary = {
                        if (!navController.popBackStack()) {
                            navController.navigate("summary/$gameId") {
                                launchSingleTop = true
                            }
                        }
                    },
                    onOpenSettings = { showSettings = true },
                )
            }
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
            glassUiEnabled = glassUiEnabled,
            boardSkinName = boardSkin.name,
            onToggleSound = viewModel::toggleSound,
            onToggleHaptics = viewModel::toggleHaptics,
            onEngineDepthChange = viewModel::setEngineDepth,
            onThemeModeChange = viewModel::setThemeMode,
            onToggleGlassUi = viewModel::toggleGlassUi,
            onOpenBoardPicker = {
                showSettings = false
                showBoardPicker = true
            },
            onDismiss = { showSettings = false },
        )
    }

    if (showBoardPicker) {
        BoardPickerDialog(
            skins = BoardSkins.all,
            appliedSkinId = boardSkinId,
            onApply = { id ->
                viewModel.setBoardSkin(id)
                showBoardPicker = false
            },
            onCenteredChanged = viewModel::onBoardPickerCenteredChanged,
            onDismiss = { showBoardPicker = false },
        )
    }
}
