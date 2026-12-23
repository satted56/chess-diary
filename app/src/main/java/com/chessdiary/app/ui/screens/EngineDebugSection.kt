package com.chessdiary.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chessdiary.app.engine.StockfishEngine
import com.chessdiary.app.ui.components.DiaryCard
import com.chessdiary.app.ui.components.PrimaryPillButton
import com.chessdiary.app.ui.components.SectionTitle
import com.chessdiary.app.ui.theme.ChessDiaryTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun EngineDebugSection(
    engine: StockfishEngine,
    modifier: Modifier = Modifier,
) {
    val c = ChessDiaryTheme.colors
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf("Not run yet.") }

    DiaryCard(modifier = modifier) {
        SectionTitle(
            title = "Engine test",
            subtitle = "Debug-only Stockfish sanity check.",
        )
        Spacer(Modifier.height(12.dp))
        PrimaryPillButton(
            text = if (running) "Running..." else "Run engine test",
            onClick = {
                if (running) return@PrimaryPillButton
                running = true
                output = "Starting engine..."
                scope.launch {
                    val result = withContext(Dispatchers.Default) {
                        runEngineTest(engine)
                    }
                    output = result
                    running = false
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = output,
            style = MaterialTheme.typography.bodySmall,
            color = c.text,
        )
    }
}

private suspend fun runEngineTest(engine: StockfishEngine): String {
    val sb = StringBuilder()
    val fens = listOf(
        "Start position" to "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
        "After 1.e4" to "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1",
        "Mate in 1 (Ra8#)" to "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1",
    )
    try {
        val t0 = System.currentTimeMillis()
        engine.start()
        val startMs = System.currentTimeMillis() - t0
        sb.appendLine("Engine started in ${startMs}ms")
        sb.appendLine()

        for ((label, fen) in fens) {
            val t1 = System.currentTimeMillis()
            val eval = engine.evaluate(fen = fen, depth = 14, sendNewGame = (label == "Start position"))
            val took = System.currentTimeMillis() - t1
            val score = when {
                eval.mate != null -> "mate ${eval.mate}"
                eval.cp != null -> "cp ${eval.cp}"
                else -> "cp 0"
            }
            sb.appendLine("$label")
            sb.appendLine("  fen: $fen")
            sb.appendLine("  score: $score  depth: ${eval.depth}  best: ${eval.bestMove}  time: ${took}ms")
            sb.appendLine("  pv: ${eval.pv.take(8).joinToString(" ").ifEmpty { "-" }}")
            sb.appendLine()
        }
    } catch (t: Throwable) {
        sb.appendLine("ERROR: ${t.message}")
        sb.appendLine(t.stackTraceToString().lineSequence().take(6).joinToString("\n"))
    }
    return sb.toString().trimEnd()
}
