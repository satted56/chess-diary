package com.chessdiary.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chessdiary.app.ui.navigation.ChessDiaryApp
import com.chessdiary.app.ui.theme.ChessDiaryTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Foreground analysis still runs if the user declines notifications. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            ChessDiaryTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                ChessDiaryApp(
                    state = state,
                    onUsernameChange = viewModel::onUsernameChange,
                    onConnect = viewModel::onConnect,
                    onChangeAccount = viewModel::onChangeAccount,
                    onGameSelected = viewModel::onGameSelected,
                    onStartAnalysis = viewModel::onStartAnalysis,
                    onCancelAnalysis = viewModel::onCancelAnalysis,
                    engine = (application as ChessDiaryApp).engine,
                )
            }
        }
    }
}
