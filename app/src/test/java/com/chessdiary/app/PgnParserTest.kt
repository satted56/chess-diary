package com.chessdiary.app

import com.chessdiary.app.analysis.PgnParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PgnParserTest {

    private val samplePgn = """
        [Event "Test game"]
        [Site "chess.com"]
        [Date "2026.12.22"]
        [White "Alice"]
        [Black "Bob"]
        [Result "1-0"]

        1. e4 {king pawn} e5 2. Nf3 Nc6 (2... d6 3. d4) 3. Bb5 a6
        4. Ba4 Nf6 5. O-O Be7 1-0
    """.trimIndent()

    @Test
    fun parsesHeadersMainlineAndIgnoresCommentsVariations() {
        val game = PgnParser.parse(samplePgn)
        assertEquals("Alice", game.headers["White"])
        assertEquals("Bob", game.headers["Black"])
        assertEquals("1-0", game.headers["Result"])
        assertEquals(10, game.moves.size)
        assertEquals("e4", game.moves[0].san)
        assertEquals("e2e4", game.moves[0].uci)
        assertEquals("white", game.moves[0].side)
        assertEquals(1, game.moves[0].moveNumber)
        assertEquals("e5", game.moves[1].san)
        assertEquals("black", game.moves[1].side)
        assertEquals("O-O", game.moves[8].san)
        assertEquals("e1g1", game.moves[8].uci)
        assertEquals("Be7", game.moves[9].san)
        assertEquals(5, game.moves[9].moveNumber)
        assertTrue(game.moves.none { it.san == "d6" || it.san == "d4" })
    }

    @Test
    fun parsesCompactMoveNumbers() {
        val game = PgnParser.parse("1.e4 e5 2.Nf3 Nc6 3.Bb5 a6 *")
        assertEquals(6, game.moves.size)
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6"), game.moves.map { it.san })
    }

    @Test
    fun parsesCustomStartFen() {
        val pgn = """
            [FEN "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"]
            [SetUp "1"]

            1. e4 Kd7 2. e5 Ke6 *
        """.trimIndent()
        val game = PgnParser.parse(pgn)
        assertEquals(4, game.moves.size)
        assertNotNull(game.moves.first().boardBefore.kingSquare(true))
        assertEquals("white", game.moves[0].side)
        assertEquals(1, game.moves[0].moveNumber)
        assertEquals("Kd7", game.moves[1].san)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsIllegalSan() {
        PgnParser.parse("1. e4 e5 2. Qh9 *")
    }
}
