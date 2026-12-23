package com.chessdiary.app.data.network

import com.chessdiary.app.data.db.AnalysisStatus
import com.chessdiary.app.data.db.GameEntity

object ChessComMapper {

    fun mapToEntity(game: ChessComGame, savedUsername: String): GameEntity? {
        if (game.rules != "chess") return null
        if (game.pgn.isBlank()) return null
        if (game.url.isBlank()) return null

        val userColor = when {
            game.white.username.equals(savedUsername, ignoreCase = true) -> "white"
            game.black.username.equals(savedUsername, ignoreCase = true) -> "black"
            else -> {
                // Fallback: if we can't match, treat as white to avoid dropping; but prefer match.
                // In practice the archives endpoint is for this user so one side should match.
                "white"
            }
        }

        return GameEntity(
            id = game.url,
            whiteName = game.white.username,
            blackName = game.black.username,
            whiteRating = game.white.rating,
            blackRating = game.black.rating,
            whiteResult = game.white.result,
            blackResult = game.black.result,
            userColor = userColor,
            pgn = game.pgn,
            endTime = game.endTime,
            timeClass = game.timeClass,
            opening = extractOpening(game.pgn),
            analysisStatus = AnalysisStatus.NOT_ANALYZED,
        )
    }

    fun extractOpening(pgn: String): String? {
        val headers = parseHeaders(pgn)
        val opening = headers["Opening"]?.trim()?.takeIf { it.isNotBlank() && it != "?" }
        if (opening != null) return opening
        val ecoUrl = headers["ECOUrl"]?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return readableNameFromEcoUrl(ecoUrl)
    }

    fun parseHeaders(pgn: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val regex = Regex("\\[(\\w+)\\s+\"(.*?)\"\\]")
        for (match in regex.findAll(pgn)) {
            result[match.groupValues[1]] = match.groupValues[2]
        }
        return result
    }

    fun readableNameFromEcoUrl(ecoUrl: String): String? {
        // Example: https://www.chess.com/openings/Sicilian-Defense-Najdorf-Variation
        val name = ecoUrl.substringAfterLast('/').takeIf { it.isNotBlank() } ?: return null
        return name
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .takeIf { it.isNotBlank() }
    }
}
