package com.chessdiary.app.data

import com.chessdiary.app.analysis.PgnParser
import com.chessdiary.app.analysis.SIDE_BLACK
import com.chessdiary.app.analysis.SIDE_WHITE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

@Serializable
data class ChessComPlayerDto(
    val username: String = "",
    val rating: Int? = null,
    val result: String = "",
)

@Serializable
data class ChessComGameDto(
    val url: String = "",
    val pgn: String = "",
    @SerialName("time_class") val timeClass: String = "",
    @SerialName("time_control") val timeControl: String = "",
    val rated: Boolean = false,
    @SerialName("end_time") val endTime: Long = 0,
    val rules: String = "",
    val white: ChessComPlayerDto = ChessComPlayerDto(),
    val black: ChessComPlayerDto = ChessComPlayerDto(),
)

@Serializable
data class ChessComArchivesDto(val archives: List<String> = emptyList())

@Serializable
data class ChessComGamesDto(val games: List<ChessComGameDto> = emptyList())

data class FetchedGame(
    val url: String,
    val pgn: String,
    val whiteName: String,
    val whiteRating: Int?,
    val blackName: String,
    val blackRating: Int?,
    val result: String,
    val timeClass: String,
    val timeControl: String,
    val rated: Boolean,
    val endTime: Long,
    val userColor: String,
    val outcome: String,
    val opening: String,
    val moveCount: Int?,
)

class ChessComException(message: String, cause: Throwable? = null) : Exception(message, cause)

object ChessComParsing {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parseArchives(jsonText: String): List<String> =
        json.decodeFromString<ChessComArchivesDto>(jsonText).archives

    fun parseGames(jsonText: String): List<ChessComGameDto> =
        json.decodeFromString<ChessComGamesDto>(jsonText).games

    fun toFetchedGame(dto: ChessComGameDto, requestedUsername: String): FetchedGame {
        val headers = PgnParser.parseHeaders(dto.pgn)
        val isWhite = dto.white.username.equals(requestedUsername, ignoreCase = true)
        val me = if (isWhite) dto.white else dto.black
        val opp = if (isWhite) dto.black else dto.white

        val resultHeader = headers["Result"]?.takeIf { it in setOf("1-0", "0-1", "1/2-1/2") }
        val whiteWon = resultHeader == "1-0" || dto.white.result == "win"
        val blackWon = resultHeader == "0-1" || dto.black.result == "win"
        val whiteOutcome = when {
            resultHeader == "1/2-1/2" -> "draw"
            whiteWon -> "win"
            blackWon -> "loss"
            dto.white.result == "draw" || dto.black.result == "draw" -> "draw"
            else -> "draw"
        }
        val userOutcome = when (whiteOutcome) {
            "win" -> if (isWhite) "win" else "loss"
            "loss" -> if (isWhite) "loss" else "win"
            else -> "draw"
        }
        val result = resultHeader ?: when (whiteOutcome) {
            "win" -> "1-0"
            "loss" -> "0-1"
            else -> "1/2-1/2"
        }

        val ecoUrl = headers["ECOUrl"].orEmpty().trimEnd('/')
        val opening = ecoUrl.substringAfterLast('/').replace('-', ' ').trim()
            .ifEmpty { headers["Opening"].orEmpty().trim() }
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(3)
            .joinToString(" ")
            .ifEmpty { "Unknown opening" }
        val moveCount = runCatching { PgnParser.parse(dto.pgn).moves.size }.getOrNull()

        return FetchedGame(
            url = dto.url,
            pgn = dto.pgn,
            whiteName = dto.white.username.ifBlank { "White" },
            whiteRating = dto.white.rating,
            blackName = dto.black.username.ifBlank { "Black" },
            blackRating = dto.black.rating,
            result = result,
            timeClass = dto.timeClass,
            timeControl = dto.timeControl,
            rated = dto.rated,
            endTime = dto.endTime,
            userColor = if (isWhite) SIDE_WHITE else SIDE_BLACK,
            outcome = userOutcome,
            opening = opening,
            moveCount = moveCount,
        )
    }
}

class ChessComClient(
    private val baseUrl: String = "https://api.chess.com/pub",
) {
    suspend fun fetchRecentGames(rawUsername: String, limit: Int = 12): List<FetchedGame> =
        withContext(Dispatchers.IO) {
            val username = rawUsername.trim().removePrefix("@").lowercase()
            if (username.isBlank()) throw ChessComException("Enter a chess.com username.")
            if (!username.matches(Regex("[a-z0-9_-]{2,50}"))) {
                throw ChessComException("That does not look like a chess.com username.")
            }
            val archives = ChessComParsing.parseArchives(
                getJson("$baseUrl/player/$username/games/archives")
            )
            val games = mutableListOf<FetchedGame>()
            for (archiveUrl in archives.asReversed()) {
                if (games.size >= limit) break
                val archiveGames = try {
                    ChessComParsing.parseGames(getJson(archiveUrl))
                } catch (e: ChessComException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                for (dto in archiveGames.asReversed()) {
                    if (games.size >= limit) break
                    if (dto.rules.isNotEmpty() && dto.rules != "chess") continue
                    if (dto.pgn.isBlank()) continue
                    val mapped = runCatching { ChessComParsing.toFetchedGame(dto, username) }.getOrNull()
                        ?: continue
                    games.add(mapped)
                }
            }
            games
        }

    private fun getJson(url: String): String {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw ChessComException("Could not reach chess.com. Check your connection.", e)
        }
        connection.requestMethod = "GET"
        connection.connectTimeout = 15_000
        connection.readTimeout = 25_000
        connection.setRequestProperty("User-Agent", "ChessDiary-Android/1.0 (on-device chess review)")
        connection.setRequestProperty("Accept", "application/json")
        try {
            val code = connection.responseCode
            if (code == 404) throw ChessComException("User not found on chess.com.")
            if (code == 429) throw ChessComException("chess.com is rate-limiting requests. Try again shortly.")
            if (code !in 200..299) throw ChessComException("chess.com returned HTTP $code.")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: SocketTimeoutException) {
            throw ChessComException("chess.com took too long to respond. Check your connection.", e)
        } catch (e: ChessComException) {
            throw e
        } catch (e: IOException) {
            throw ChessComException("Could not reach chess.com. Check your connection.", e)
        } finally {
            connection.disconnect()
        }
    }
}
