package com.chessdiary.app.analysis

import java.util.Locale
import kotlin.math.abs

/** Coach-style explanation for one reviewed move. */
data class CoachExplanation(
    val title: String,
    val short: String,
    val long: String,
    val engineLine: List<String>,
)

/**
 * Generates varied, deterministic coach commentary for reviewed moves. The same
 * move always produces the same wording, but different moves rotate through
 * sentence templates so the coach does not repeat itself.
 */
object MoveExplainer {

    fun explain(
        move: MoveAnalysis?,
        openingName: String?,
        bestSan: String?,
        bestLineSan: List<String>,
        beforeBoard: ChessBoard?,
        afterBoard: ChessBoard?,
        isStart: Boolean = move == null,
    ): CoachExplanation {
        val line = bestLineSan.filter { it.isNotBlank() }.ifEmpty { listOfNotNull(bestSan) }
        if (move == null && isStart) {
            val seed = 0
            return CoachExplanation(
                title = "Let's review the game",
                short = pick(
                    seed,
                    "Tap Next to step through each move and see what the coach thinks.",
                    "Let's walk through the game together — every move gets a quick check-up.",
                    "Ready when you are. Tap Next and we'll look at the key moments.",
                ),
                long = buildString {
                    append("This is the starting position. ")
                    if (bestSan != null) {
                        append("The engine's first suggestion from here is $bestSan")
                        if (line.size > 1) append(", beginning with ${line.take(4).joinToString(" ")}")
                        append(". ")
                    }
                    append("Use Next to advance, Best to see the engine's move arrow, and Explain for the full reasoning behind each move.")
                },
                engineLine = line,
            )
        }

        val m = requireNotNull(move)
        val rawLabel = MoveLabel.normalize(m.label)
        val opening = openingName?.takeIf { it.isNotBlank() } ?: m.openingName?.takeIf { it.isNotBlank() }
        val label = if (opening != null && m.label == MoveLabel.BOOK) MoveLabel.BOOK else rawLabel
        val seed = abs(m.ply * 37 + m.uci.hashCode() * 17 + m.san.hashCode())
        val events = detectEvents(m, beforeBoard, afterBoard)
        val eventSentence = tacticalSentence(events, seed)

        val title = when (label) {
            MoveLabel.BOOK -> "${m.san} is a book move"
            MoveLabel.BRILLIANT -> "${m.san} is a brilliant move"
            MoveLabel.BEST -> "${m.san} is the best move"
            MoveLabel.EXCELLENT -> "${m.san} is an excellent move"
            MoveLabel.GOOD -> "${m.san} is a good move"
            MoveLabel.INACCURACY -> "${m.san} is an inaccuracy"
            MoveLabel.MISTAKE -> "${m.san} is a mistake"
            MoveLabel.BLUNDER -> "${m.san} is a blunder"
            else -> "${m.san} is a good move"
        }

        val bestHint = bestSan?.takeIf { it.isNotBlank() }
        val openingText = opening ?: "a well-known opening line"
        val ecoText = m.openingEco?.takeIf { it.isNotBlank() }?.let { " (ECO $it)" }.orEmpty()

        val short = when (label) {
            MoveLabel.BOOK -> pick(
                seed,
                "This is the $openingText$ecoText, a well-tested opening line. Following theory early keeps your position healthy.",
                "$openingText$ecoText — solid book theory. No need to reinvent the opening here.",
                "You're in familiar territory with the $openingText$ecoText. Book moves are a reliable foundation to build from.",
                "That follows the $openingText$ecoText. A sensible, well-known choice that avoids early surprises.",
            )
            MoveLabel.BRILLIANT -> pick(
                seed,
                "Brilliant! ${m.san} is a sound sacrifice and the engine's top choice.",
                "${m.san} gives up material for a decisive gain — a brilliant move.",
                "A sparkling sacrifice: ${m.san} is the strongest move in the position.",
                "${m.san} looks risky because it offers material, but the engine confirms it is brilliant.",
            )
            MoveLabel.BEST -> pick(
                seed,
                "${m.san} is the engine's top choice and keeps the position right on track.",
                "Spot on — ${m.san} is the strongest move in the position.",
                "${m.san} matches the engine's first choice. Hard to improve on that.",
                "The engine agrees with ${m.san}. That is exactly the right idea here.",
            )
            MoveLabel.EXCELLENT -> pick(
                seed,
                "Almost perfect: ${m.san} is nearly as strong as the engine's best move.",
                "${m.san} is a very accurate choice, losing almost nothing compared with the top line.",
                "Great precision — ${m.san} stays right alongside the engine's recommendation.",
                "Very close to ideal. ${m.san} gives up barely any expected points.",
            )
            MoveLabel.GOOD -> pick(
                seed,
                "${m.san} is a solid move that keeps the position safe and playable.",
                "A sensible choice: ${m.san} holds things together, though the engine saw something slightly sharper.",
                "${m.san} does the job. It is not the engine's first pick, but there is no real damage.",
                "Reasonable move. ${m.san} keeps the game on an even keel without taking risks.",
            )
            MoveLabel.INACCURACY -> pick(
                seed,
                "${m.san} lets a little of your advantage slip away.",
                "This is slightly imprecise; there was a cleaner continuation available than ${m.san}.",
                "${m.san} is playable, but it gives the opponent a bit more breathing room than necessary.",
                "A small slip: ${m.san} is not quite the most accurate move in the position.",
            )
            MoveLabel.MISTAKE -> pick(
                seed,
                "${m.san} is a mistake and noticeably changes the evaluation.",
                "This one hurts: ${m.san} gives away a chunk of your winning chances.",
                "${m.san} is not the move — the engine preferred a clearly stronger plan.",
                "That is a costly choice. ${m.san} shifts the evaluation in the wrong direction.",
            )
            MoveLabel.BLUNDER -> pick(
                seed,
                "${m.san} is a blunder and swings the game sharply.",
                "That is a big miss: ${m.san} drastically changes the position.",
                "${m.san} seriously damages the evaluation and hands the initiative away.",
                "Ouch — ${m.san} is a blunder. The position takes a major turn here.",
            )
            else -> "${m.san} keeps the game moving."
        }

        val long = buildString {
            append(short)
            append(' ')
            if (label == MoveLabel.BOOK) {
                append("The opening book recognises this position as the $openingText$ecoText. ")
            }
            if (m.winDrop > 0.05) {
                val side = if (m.side == SIDE_WHITE) "White" else "Black"
                append(
                    "The expected-points cost is about " +
                        formatOne(m.winDrop) +
                        "% of $side's winning chances. "
                )
            } else if (label == MoveLabel.BRILLIANT || label == MoveLabel.BEST || label == MoveLabel.EXCELLENT) {
                append("The evaluation barely moves, which is exactly what you want. ")
            }
            if (eventSentence.isNotEmpty()) {
                append(eventSentence)
                append(' ')
            }
            when (label) {
                MoveLabel.BOOK -> {
                    if (bestHint != null && !bestHint.equals(m.san, ignoreCase = true)) {
                        append("The engine would also be happy with $bestHint, but book theory is a sound guide. ")
                    }
                }
                MoveLabel.BRILLIANT, MoveLabel.BEST, MoveLabel.EXCELLENT -> {
                    if (bestHint != null && !bestHint.equals(m.san, ignoreCase = true)) {
                        append("The engine's closest alternative was $bestHint. ")
                    }
                }
                MoveLabel.GOOD, MoveLabel.INACCURACY, MoveLabel.MISTAKE, MoveLabel.BLUNDER -> {
                    if (bestHint != null) {
                        append("The engine preferred $bestHint, which keeps the position healthier. ")
                    } else {
                        append("Look for a more active continuation next time. ")
                    }
                }
                else -> Unit
            }
        }.trim()

        return CoachExplanation(
            title = title,
            short = short,
            long = long,
            engineLine = line,
        )
    }

    private data class MoveEvents(
        val capture: Boolean,
        val castle: Boolean,
        val promotion: Boolean,
        val givesCheck: Boolean,
        val checkmate: Boolean,
        val gameEnd: Boolean,
    )

    private fun detectEvents(
        move: MoveAnalysis,
        before: ChessBoard?,
        after: ChessBoard?,
    ): MoveEvents {
        if (before == null || after == null) {
            return MoveEvents(false, false, false, false, false, false)
        }
        val boardMove = before.legalMoves().firstOrNull {
            it.uci().equals(move.uci, ignoreCase = true)
        }
        val capture = boardMove != null &&
            (before.pieceAt(boardMove.to) != '.' || boardMove.isEnPassant)
        val castle = boardMove != null &&
            before.pieceAt(boardMove.from).uppercaseChar() == 'K' &&
            abs((boardMove.to % 8) - (boardMove.from % 8)) == 2
        val promotion = boardMove?.promotion != null
        val givesCheck = after.isInCheck()
        val outcome = after.outcome()
        val checkmate = outcome == BoardOutcome.Checkmate
        val gameEnd = outcome != BoardOutcome.Ongoing
        return MoveEvents(capture, castle, promotion, givesCheck, checkmate, gameEnd)
    }

    private fun tacticalSentence(events: MoveEvents, seed: Int): String = when {
        events.checkmate -> pick(
            seed,
            "It is checkmate — the game ends right here.",
            "That delivers checkmate and finishes the game on the spot.",
        )
        events.promotion -> pick(
            seed,
            "The pawn promotes, upgrading to a powerful new piece.",
            "A pawn reaches the back rank and promotes into a new piece.",
        )
        events.castle -> pick(
            seed,
            "Castling tucks the king away safely and activates a rook.",
            "The king castles to safety, bringing the rook into play.",
        )
        events.gameEnd -> pick(
            seed,
            "The game reaches a terminal position here.",
            "This move brings the game to its conclusion.",
        )
        events.capture && events.givesCheck -> pick(
            seed,
            "It captures material and gives check at the same time.",
            "A capture with check — the opponent must respond immediately.",
        )
        events.capture -> pick(
            seed,
            "The move captures material from the opponent.",
            "It is a capture, removing an opponent's piece from the board.",
        )
        events.givesCheck -> pick(
            seed,
            "It gives check, forcing the opponent to react right away.",
            "The move puts the king in check, so the reply is limited.",
        )
        else -> ""
    }

    private fun pick(seed: Int, vararg options: String): String {
        val index = ((seed % options.size) + options.size) % options.size
        return options[index]
    }

    private fun formatOne(value: Double): String =
        String.format(Locale.US, "%.1f", value)
}
