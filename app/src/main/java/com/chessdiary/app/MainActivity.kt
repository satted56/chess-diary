package com.chessdiary.app

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chessdiary.app.ui.components.glassAppBackground
import com.chessdiary.app.ui.navigation.ChessDiaryAppRoot
import com.chessdiary.app.ui.theme.BoardSkins
import com.chessdiary.app.ui.theme.ChessDiaryTheme
import com.chessdiary.app.ui.theme.LocalBoardSkin

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val glassUiEnabled by viewModel.glassUiEnabled.collectAsStateWithLifecycle()
            val boardSkinId by viewModel.boardSkinId.collectAsStateWithLifecycle()
            val boardSkin = remember(boardSkinId) { BoardSkins.byId(boardSkinId) }
            val systemDark = isSystemInDarkTheme()
            val dark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as Activity).window
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !dark
                    controller.isAppearanceLightNavigationBars = !dark
                }
            }

            ChessDiaryTheme(darkTheme = dark, glassEnabled = glassUiEnabled) {
                CompositionLocalProvider(LocalBoardSkin provides boardSkin) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .glassAppBackground(),
                    ) {
                        ChessDiaryAppRoot(viewModel = viewModel)
                    }
                }
            }
        }
    }
}
