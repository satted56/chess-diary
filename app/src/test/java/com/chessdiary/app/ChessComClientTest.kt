package com.chessdiary.app

import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import com.chessdiary.app.data.ChessComClient
import com.chessdiary.app.data.ChessComException
import com.chessdiary.app.data.ChessComGameDto
import com.chessdiary.app.data.ChessComParsing
import com.chessdiary.app.data.ChessComPlayerDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessComClientTest {

    private val pgn = """[Event "Live Chess"]
[Site "Chess.com"]
[Date "2026.12.22"]
[White "Alice"]
[Black "Bob"]
[Result "1-0"]
[ECOUrl "https://www.chess.com/openings/Kings-Pawn-Opening-2...Nc6-3.Bc4"]

1. e4 e5 2. Nf3 Nc6 1-0"""

    private val gamesJson = """
        {
          "games": [
            {
              "url": "https://www.chess.com/game/live/1",
              "pgn": "[Event \"Live Chess\"]\n[Site \"Chess.com\"]\n[Date \"2026.12.22\"]\n[White \"Alice\"]\n[Black \"Bob\"]\n[Result \"1-0\"]\n[ECOUrl \"https://www.chess.com/openings/Kings-Pawn-Opening-2...Nc6-3.Bc4\"]\n\n1. e4 e5 2. Nf3 Nc6 1-0",
              "time_class": "blitz",
              "time_control": "180",
              "rated": true,
              "end_time": 1797969493,
              "rules": "chess",
              "white": { "username": "Alice", "rating": 1500, "result": "win", "uuid": "ignored" },
              "black": { "username": "Bob", "rating": 1480, "result": "resigned" },
              "unknownField": "ignored"
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parsesArchivesAndGames() {
        val archives = ChessComParsing.parseArchives(
            """{"archives":["https://api.chess.com/pub/player/alice/games/2026/11","https://api.chess.com/pub/player/alice/games/2026/12"]}"""
        )
        assertEquals(2, archives.size)
        assertTrue(archives.last().endsWith("/2026/12"))

        val games = ChessComParsing.parseGames(gamesJson)
        assertEquals(1, games.size)
        val dto = games.first()
        assertEquals("https://www.chess.com/game/live/1", dto.url)
        assertEquals("blitz", dto.timeClass)
        assertEquals(1500, dto.white.rating)
        assertEquals(1480, dto.black.rating)
        assertEquals(1797969493L, dto.endTime)
        assertEquals("chess", dto.rules)
        assertTrue(dto.pgn.contains("1. e4 e5"))
    }

    @Test
    fun mapsWhiteWinFromRequestedUserPerspective() {
        val dto = ChessComParsing.parseGames(gamesJson).first()
        val game = ChessComParsing.toFetchedGame(dto, "alice")
        assertEquals("Alice", game.whiteName)
        assertEquals(1500, game.whiteRating)
        assertEquals("Bob", game.blackName)
        assertEquals(1480, game.blackRating)
        assertEquals("1-0", game.result)
        assertEquals("blitz", game.timeClass)
        assertTrue(game.rated)
        assertEquals(1797969493L, game.endTime)
        assertEquals(SIDE_WHITE, game.userColor)
        assertEquals("win", game.outcome)
        assertEquals("Kings Pawn Opening", game.opening)
        assertEquals(4, game.moveCount)
    }

    @Test
    fun mapsBlackLossAndDrawOutcomes() {
        val base = ChessComGameDto(
            url = "https://www.chess.com/game/live/2",
            pgn = pgn,
            timeClass = "rapid",
            timeControl = "600",
            rated = false,
            endTime = 10,
            rules = "chess",
            white = ChessComPlayerDto(username = "Alice", rating = 1500, result = "win"),
            black = ChessComPlayerDto(username = "Bob", rating = 1480, result = "checkmated"),
        )
        val blackView = ChessComParsing.toFetchedGame(base, "bob")
        assertEquals(SIDE_BLACK, blackView.userColor)
        assertEquals("loss", blackView.outcome)
        assertEquals("1-0", blackView.result)

        val drawDto = base.copy(
            pgn = "[Result \"1/2-1/2\"]\n\n1. e4 e5 1/2-1/2",
            white = ChessComPlayerDto(username = "Alice", rating = 1500, result = "agreed"),
            black = ChessComPlayerDto(username = "Bob", rating = 1480, result = "agreed"),
        )
        val drawView = ChessComParsing.toFetchedGame(drawDto, "alice")
        assertEquals("draw", drawView.outcome)
        assertEquals("1/2-1/2", drawView.result)
        assertEquals("Unknown opening", drawView.opening)
        assertEquals(2, drawView.moveCount)
    }

    @Test
    fun missingRatingsAndBlankPgnAreTolerated() {
        val dto = ChessComGameDto(
            url = "",
            pgn = "",
            white = ChessComPlayerDto(username = "", rating = null, result = ""),
            black = ChessComPlayerDto(username = "", rating = null, result = ""),
        )
        val mapped = ChessComParsing.toFetchedGame(dto, "nobody")
        assertEquals("White", mapped.whiteName)
        assertEquals("Black", mapped.blackName)
        assertNull(mapped.whiteRating)
        assertNull(mapped.blackRating)
        assertEquals("Unknown opening", mapped.opening)
        assertTrue(mapped.moveCount == 0)
    }

    @Test
    fun rejectsInvalidUsernameBeforeNetworkCall() {
        val error = assertThrows(ChessComException::class.java) {
            runBlocking { ChessComClient().fetchRecentGames("not a valid name!") }
        }
        assertTrue(error.message!!.contains("username", ignoreCase = true))
    }
}
