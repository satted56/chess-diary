package com.chessdiary.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chessdiary.app.engine.StockfishEngine
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StockfishEngineInstrumentedTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var engine: StockfishEngine? = null

    @After
    fun tearDown() {
        runCatching { engine?.close() }
        engine = null
    }

    @Test
    fun mateInOneIsFound() = runBlocking {
        val e = StockfishEngine(context).also { engine = it }
        e.start()
        val eval = withTimeout(60_000) { e.evaluate(MATE_IN_1_FEN, depth = 12) }
        assertEquals(1, eval.mate)
        assertEquals("a1a8", eval.bestMove)
    }

    @Test
    fun closeThenStartAgainWorks() = runBlocking {
        val e = StockfishEngine(context).also { engine = it }
        e.start()
        val first = withTimeout(60_000) { e.evaluate(MATE_IN_1_FEN, depth = 12) }
        assertEquals(1, first.mate)
        assertEquals("a1a8", first.bestMove)

        e.close()
        e.start()
        val second = withTimeout(60_000) { e.evaluate(MATE_IN_1_FEN, depth = 12) }
        assertEquals(1, second.mate)
        assertEquals("a1a8", second.bestMove)
    }

    companion object {
        // White mates in 1 with Ra8#
        private const val MATE_IN_1_FEN = "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1"
    }
}
