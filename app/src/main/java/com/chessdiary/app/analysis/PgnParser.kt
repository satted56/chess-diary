package com.chessdiary.app.analysis

data class ParsedMove(
    val ply: Int,
    val moveNumber: Int,
    val side: String,
    val san: String,
    val uci: String,
    val boardBefore: ChessBoard,
    val boardAfter: ChessBoard,
)

data class ParsedGame(
    val initialBoard: ChessBoard,
    val moves: List<ParsedMove>,
    val headers: Map<String, String> = emptyMap(),
)

object PgnParser {

    fun parse(pgn: String): ParsedGame {
        val headers = parseHeaders(pgn)
        val startFen = headers["FEN"]?.takeIf { it.isNotBlank() } ?: ChessBoard.START_FEN
        val initialBoard = ChessBoard.fromFen(startFen)
        var board = initialBoard
        val moves = mutableListOf<ParsedMove>()
        val tokens = extractMainlineTokens(pgn)

        for (raw in tokens) {
            var token = raw.trim()
            if (token.isEmpty()) continue
            if (isResultToken(token)) break
            token = token.replace(Regex("^\\d+\\.+"), "")
            token = token.replace(Regex("^\\.+"), "")
            if (token.isEmpty()) continue
            val san = token.trimEnd('!', '?')
            if (san.isEmpty()) continue

            val move = board.parseSan(san)
                ?: throw IllegalArgumentException("Could not parse SAN move '$token' at ply ${moves.size + 1}")
            val before = board
            val after = board.applyMove(move)
            moves.add(
                ParsedMove(
                    ply = moves.size + 1,
                    moveNumber = before.fullmoveNumber,
                    side = if (before.sideToMove == 'w') "white" else "black",
                    san = before.san(move),
                    uci = move.uci(),
                    boardBefore = before,
                    boardAfter = after,
                )
            )
            board = after
        }
        return ParsedGame(initialBoard, moves, headers)
    }

    private fun isResultToken(token: String): Boolean =
        token == "1-0" || token == "0-1" || token == "1/2-1/2" || token == "1/2" || token == "*"

    private fun extractMainlineTokens(pgn: String): List<String> {
        var text = pgn.removePrefix("\uFEFF")
        // Strip header tags on their own lines.
        text = text.replace(Regex("(?m)^\\s*\\[[^\\]]*\\]\\s*$"), " ")
        // Strip PGN escape lines and semicolon comments.
        text = text.replace(Regex("(?m)^\\s*%.*$"), " ")
        text = text.replace(Regex(";[^\\n]*"), " ")
        // Strip brace comments.
        text = text.replace(Regex("\\{[^}]*\\}", RegexOption.DOT_MATCHES_ALL), " ")
        // Strip recursive annotation variations, innermost first.
        val variation = Regex("\\([^()]*\\)")
        while (variation.containsMatchIn(text)) {
            text = variation.replace(text, " ")
        }
        text = text.replace(Regex("\\$\\d+"), " ")
        text = text.replace(Regex("\\[%[^\\]]*\\]"), " ")

        val tokens = mutableListOf<String>()
        for (raw in text.split(Regex("\\s+"))) {
            val token = raw.trim()
            if (token.isEmpty()) continue
            // Handle "1.e4" or "12...Nf6" even when there is no space after the dots.
            if (token.matches(Regex("^\\d+\\.+.*"))) {
                val stripped = token.replace(Regex("^\\d+\\.+"), "")
                if (stripped.isNotEmpty()) tokens.add(stripped)
            } else {
                tokens.add(token)
            }
        }
        return tokens
    }

    fun parseHeaders(pgn: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val regex = Regex("\\[(\\w+)\\s+\"((?:\\\\.|[^\"\\\\])*)\"\\]")
        for (match in regex.findAll(pgn)) {
            result[match.groupValues[1]] = match.groupValues[2]
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
        }
        return result
    }
}
