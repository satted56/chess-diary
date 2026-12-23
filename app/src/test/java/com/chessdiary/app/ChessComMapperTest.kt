package com.chessdiary.app

import com.chessdiary.app.data.network.ArchiveGamesResponse
import com.chessdiary.app.data.network.ChessComMapper
import com.chessdiary.app.data.repo.ChessComRepository
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChessComMapperTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses archive json keeps only normal chess and detects userColor`() {
        val sample = """
        {
          "games": [
            {
              "url": "https://www.chess.com/game/live/111",
              "pgn": "[Event \"Live Chess\"]\n[Site \"Chess.com\"]\n[White \"MyUser\"]\n[Black \"Opponent\"]\n[Opening \"Sicilian Defense\"]\n[ECOUrl \"https://www.chess.com/openings/Sicilian-Defense\"]\n\n1. e4 c5 1-0",
              "time_class": "blitz",
              "rules": "chess",
              "end_time": 1710000000,
              "white": { "username": "MyUser", "rating": 1500, "result": "win" },
              "black": { "username": "Opponent", "rating": 1480, "result": "checkmated" }
            },
            {
              "url": "https://www.chess.com/game/live/222",
              "pgn": "[Event \"Live Chess\"]\n[White \"MyUser\"]\n[Black \"Other\"]\n\n1. Nf3 d5 0-1",
              "time_class": "blitz",
              "rules": "chess960",
              "end_time": 1710000100,
              "white": { "username": "MyUser", "rating": 1500, "result": "resigned" },
              "black": { "username": "Other", "rating": 1520, "result": "win" }
            },
            {
              "url": "https://www.chess.com/game/live/333",
              "pgn": "[Event \"Live Chess\"]\n[White \"Someone\"]\n[Black \"myuser\"]\n[ECOUrl \"https://www.chess.com/openings/Queens-Gambit-Declined\"]\n\n1. d4 d5 1/2-1/2",
              "time_class": "rapid",
              "rules": "chess",
              "end_time": 1710000200,
              "white": { "username": "Someone", "rating": 1600, "result": "agreed" },
              "black": { "username": "myuser", "rating": 1590, "result": "agreed" }
            }
          ]
        }
        """.trimIndent()

        val parsed = json.decodeFromString(ArchiveGamesResponse.serializer(), sample)
        val mapped = parsed.games.mapNotNull { ChessComMapper.mapToEntity(it, "myuser") }

        assertEquals(2, mapped.size)

        val first = mapped[0]
        assertEquals("https://www.chess.com/game/live/111", first.id)
        assertEquals("white", first.userColor)
        assertEquals("Sicilian Defense", first.opening)
        assertEquals("win", first.whiteResult)
        assertEquals("checkmated", first.blackResult)
        assertEquals(1500, first.whiteRating)
        assertEquals("NOT_ANALYZED", first.analysisStatus)
        assertNull(first.whiteAccuracy)

        val second = mapped[1]
        assertEquals("https://www.chess.com/game/live/333", second.id)
        assertEquals("black", second.userColor)
        assertEquals("Queens Gambit Declined", second.opening)
        assertEquals("rapid", second.timeClass)
    }

    @Test
    fun `selectArchives picks recent 3 for first sync and current plus previous for later`() {
        val archives = listOf(
            "https://api.chess.com/pub/player/x/games/2025/11",
            "https://api.chess.com/pub/player/x/games/2025/12",
            "https://api.chess.com/pub/player/x/games/2026/01",
            "https://api.chess.com/pub/player/x/games/2026/02",
            "https://api.chess.com/pub/player/x/games/2026/03",
        )

        val full = ChessComRepository.selectArchives(archives, fullSync = true)
        assertEquals(
            listOf(
                "https://api.chess.com/pub/player/x/games/2026/03",
                "https://api.chess.com/pub/player/x/games/2026/02",
                "https://api.chess.com/pub/player/x/games/2026/01",
            ),
            full,
        )

        val now = java.time.YearMonth.of(2026, 3)
        val incremental = ChessComRepository.selectArchives(archives, fullSync = false, now = now)
        assertEquals(
            listOf(
                "https://api.chess.com/pub/player/x/games/2026/03",
                "https://api.chess.com/pub/player/x/games/2026/02",
            ),
            incremental,
        )
    }
}
