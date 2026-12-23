package com.chessdiary.app

import android.app.Application
import com.chessdiary.app.analysis.AnalysisScheduler
import com.chessdiary.app.engine.StockfishEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application singleton.
 *
 * Owns the Stockfish engine (created lazily). The engine must remain idle when nobody is
 * analyzing. It must only ever be called by analysis code for finished games (and the debug
 * screen / tests). Never call it from the WebView, Play tab, or during live play.
 */
class ChessDiaryApp : Application() {

    val engine: StockfishEngine by lazy { StockfishEngine(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Analysis is user-triggered. Any game left ANALYZING from a killed process is reset.
        appScope.launch {
            runCatching { AnalysisScheduler.resetStuckAnalyzing(this@ChessDiaryApp) }
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        // Best-effort shutdown; onTerminate is not guaranteed on real devices.
        runCatching { engine.close() }
    }
}
