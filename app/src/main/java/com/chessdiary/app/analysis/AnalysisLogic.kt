package com.chessdiary.app.analysis

import com.chessdiary.app.engine.UciEvaluation
import java.util.Locale
import kotlin.math.exp
import kotlin.math.roundToInt

/** White-perspective evaluation ready for storage and UI. */
data class WhiteEval(
    val cp: Int?,
    val mate: Int?,
    val bestMoveUci: String?,
    val depth: Int,
) {
    fun winPct(): Double {
        val effectiveCp = cp ?: when {
            mate != null && mate > 0 -> AnalysisLogic.MATE_CP
            mate != null && mate < 0 -> -AnalysisLogic.MATE_CP
            else -> 0
        }
        return AnalysisLogic.winPctWhite(effectiveCp)
    }

    fun evalText(): String = when {
        mate != null && mate > 0 -> "M$mate"
        mate != null && mate < 0 -> "-M${-mate}"
        cp != null && cp >= 9000 -> "White mates"
        cp != null && cp <= -9000 -> "Black mates"
        else -> String.format(Locale.US, "%+.2f", (cp ?: 0) / 100.0)
    }
}

data class MoveScore(
    val playedBest: Boolean,
    val label: String,
    val winDrop: Double,
    val accuracy: Double,
    val winBeforeMover: Double,
    val winAfterMover: Double,
)

object AnalysisLogic {
    const val MATE_CP = 10_000

    /** Logistic White win probability, matching chess_analyzer.py's win_pct(). */
    fun winPctWhite(whiteCp: Int): Double {
        val cp = whiteCp.coerceIn(-20_000, 20_000)
        return 100.0 / (1.0 + exp(-0.00368208 * cp))
    }

    /** chess_analyzer.py's accuracy curve. */
    fun accuracyForDrop(drop: Double): Double =
        (103.1668 * exp(-0.04354 * drop.coerceAtLeast(0.0)) - 3.1669).coerceIn(0.0, 100.0)

    private val ELO_CURVE = listOf(
        0.0 to 250,
        50.0 to 300,
        60.0 to 550,
        70.0 to 900,
        80.0 to 1350,
        85.0 to 1600,
        90.0 to 2000,
        95.0 to 2400,
        100.0 to 2800,
    )

    /** Rough performance-rating estimate derived from a side's average accuracy. */
    fun estimatedElo(accuracy: Double?): Int? {
        if (accuracy == null || accuracy.isNaN()) return null
        val value = accuracy.coerceIn(0.0, 100.0)
        for (index in 0 until ELO_CURVE.lastIndex) {
            val (a0, e0) = ELO_CURVE[index]
            val (a1, e1) = ELO_CURVE[index + 1]
            if (value <= a1) {
                val t = if (a1 == a0) 0.0 else (value - a0) / (a1 - a0)
                return (e0 + (e1 - e0) * t).roundToInt()
            }
        }
        return ELO_CURVE.last().second
    }

    /** Thresholds ported from chess_app.py / app.py: 15 / 10 / 5 win-% drop. */
    fun labelFor(drop: Double, playedBest: Boolean): String = when {
        drop >= 15.0 -> MoveLabel.BLUNDER
        drop >= 10.0 -> MoveLabel.MISTAKE
        drop >= 5.0 -> MoveLabel.INACCURACY
        playedBest -> MoveLabel.BEST
        else -> MoveLabel.GOOD
    }

    private fun pieceValue(piece: Char): Int = when (piece.uppercaseChar()) {
        'P' -> 1
        'N', 'B' -> 3
        'R' -> 5
        'Q' -> 9
        'K' -> 100
        else -> 0
    }

    /**
     * A brilliant move is the engine's top choice while deliberately offering material
     * (a piece sacrifice) and still leaving the mover at least equal. For example Bxh7+
     * where the bishop can be captured by the king and the attack is still strong.
     */
    fun isBrilliantMove(
        before: ChessBoard,
        move: ChessMove,
        playedBest: Boolean,
        winDrop: Double,
        moverWinAfter: Double,
    ): Boolean {
        if (!playedBest || winDrop > 0.05) return false
        if (moverWinAfter < 50.0) return false
        val movedPiece = before.pieceAt(move.from)
        if (movedPiece.uppercaseChar() == 'K') return false
        val after = before.applyMove(move)
        if (after.isCheckmate() || after.isStalemate()) return false
        val capturedValue = pieceValue(before.pieceAt(move.to)).let { if (it >= 100) 0 else it }
        val movedValue = pieceValue(after.pieceAt(move.to))
        if (movedValue < 3) return false

        var worstNetForMover = Int.MAX_VALUE
        var opponentCanCapture = false
        for (capture in after.legalMoves().filter { it.to == move.to }) {
            val attackerValue = pieceValue(after.pieceAt(capture.from)).let { if (it >= 100) 0 else it }
            opponentCanCapture = true
            val afterCapture = after.applyMove(capture)
            val canRecapture = afterCapture.legalMoves().any { it.to == move.to }
            val netForMover = capturedValue - movedValue + if (canRecapture) attackerValue else 0
            if (netForMover < worstNetForMover) worstNetForMover = netForMover
        }
        return opponentCanCapture && worstNetForMover <= -2
    }

    fun whiteEvalFromUci(eval: UciEvaluation, whiteToMove: Boolean): WhiteEval {
        val sign = if (whiteToMove) 1 else -1
        if (eval.mate != null) {
            val whiteMate = eval.mate * sign
            if (whiteMate == 0) {
                // Side to move is already checkmated.
                return WhiteEval(
                    cp = if (whiteToMove) -MATE_CP else MATE_CP,
                    mate = null,
                    bestMoveUci = eval.bestMoveUci,
                    depth = eval.depth,
                )
            }
            return WhiteEval(cp = null, mate = whiteMate, bestMoveUci = eval.bestMoveUci, depth = eval.depth)
        }
        return WhiteEval(
            cp = (eval.cp ?: 0) * sign,
            mate = null,
            bestMoveUci = eval.bestMoveUci,
            depth = eval.depth,
        )
    }

    /** Returns a terminal evaluation for finished positions, or null when Stockfish should search. */
    fun terminalWhiteEval(board: ChessBoard): WhiteEval? {
        if (board.isCheckmate()) {
            val whiteWins = board.sideToMove == 'b'
            return WhiteEval(
                cp = if (whiteWins) MATE_CP else -MATE_CP,
                mate = null,
                bestMoveUci = null,
                depth = 0,
            )
        }
        if (board.isStalemate() || board.isInsufficientMaterial() || board.isFiftyMoveRule()) {
            return WhiteEval(cp = 0, mate = null, bestMoveUci = null, depth = 0)
        }
        return null
    }

    fun assessMove(
        side: String,
        playedUci: String,
        evalBefore: WhiteEval,
        evalAfter: WhiteEval,
    ): MoveScore {
        val beforeWhite = evalBefore.winPct()
        val afterWhite = evalAfter.winPct()
        val beforeMover = if (side == SIDE_WHITE) beforeWhite else 100.0 - beforeWhite
        val afterMover = if (side == SIDE_WHITE) afterWhite else 100.0 - afterWhite
        val playedBest = evalBefore.bestMoveUci != null &&
            evalBefore.bestMoveUci.equals(playedUci, ignoreCase = true)
        val drop = if (playedBest) 0.0 else (beforeMover - afterMover).coerceAtLeast(0.0)
        return MoveScore(
            playedBest = playedBest,
            label = labelFor(drop, playedBest),
            winDrop = drop,
            accuracy = accuracyForDrop(drop),
            winBeforeMover = beforeMover,
            winAfterMover = afterMover,
        )
    }

    fun bestMoveSan(board: ChessBoard, uci: String?): String? {
        if (uci == null || uci.length < 4) return null
        val from = parseSquare(uci.substring(0, 2)) ?: return null
        val to = parseSquare(uci.substring(2, 4)) ?: return null
        val promotion = uci.getOrNull(4)?.takeIf { it.isLetter() }?.lowercaseChar()
        val move = board.legalMoves().firstOrNull { candidate ->
            candidate.from == from && candidate.to == to &&
                (promotion == null || candidate.promotion?.lowercaseChar() == promotion)
        } ?: return null
        return board.san(move)
    }

    fun summaryFor(result: AnalysisResult, side: String): SideSummary {
        val sideMoves = result.moves.filter { it.side == side }
        val accuracy = if (sideMoves.isEmpty()) null else sideMoves.sumOf { it.accuracy } / sideMoves.size
        val counts = MoveLabel.ALL.associateWith { label -> sideMoves.count { it.label == label } }
        var opening = 0
        var middlegame = 0
        var endgame = 0
        for (move in sideMoves) {
            if (move.label != MoveLabel.MISTAKE && move.label != MoveLabel.BLUNDER) continue
            when {
                move.moveNumber <= 10 -> opening++
                move.moveNumber <= 30 -> middlegame++
                else -> endgame++
            }
        }
        val worst = sideMoves
            .filter { it.label in MoveLabel.ERRORS }
            .sortedWith(compareByDescending<MoveAnalysis> { it.winDrop }.thenBy { it.ply })
            .take(5)
        return SideSummary(
            side = side,
            accuracy = accuracy,
            labelCounts = counts,
            phases = PhaseStats(opening, middlegame, endgame),
            worstMoves = worst,
        )
    }
}

object PgnBuilder {
    /** Builds a PGN for moves played on the interactive board. */
    fun fromBoardMoves(ucis: List<String>, date: String): Pair<String, String> {
        var board = ChessBoard.fromFen(ChessBoard.START_FEN)
        val tokens = mutableListOf<String>()
        for ((index, uci) in ucis.withIndex()) {
            val from = parseSquare(uci.take(2)) ?: throw IllegalArgumentException("Bad move $uci")
            val to = parseSquare(uci.drop(2).take(2)) ?: throw IllegalArgumentException("Bad move $uci")
            val promo = uci.getOrNull(4)?.takeIf { it.isLetter() }
            val move = board.legalMoves().firstOrNull {
                it.from == from && it.to == to &&
                    (promo == null || it.promotion?.lowercaseChar() == promo.lowercaseChar())
            } ?: throw IllegalArgumentException("Illegal board move $uci")
            val san = board.san(move)
            if (board.sideToMove == 'w') {
                tokens.add("${board.fullmoveNumber}. $san")
            } else if (index == 0) {
                tokens.add("${board.fullmoveNumber}... $san")
            } else {
                tokens.add(san)
            }
            board = board.applyMove(move)
        }
        val result = board.resultString()
        val pgn = buildString {
            appendLine("[Event \"Chess Diary board\"]")
            appendLine("[Site \"On-device board\"]")
            appendLine("[Date \"$date\"]")
            appendLine("[White \"White\"]")
            appendLine("[Black \"Black\"]")
            appendLine("[Result \"$result\"]")
            appendLine()
            append(tokens.joinToString(" "))
            if (tokens.isNotEmpty()) append(" ")
            append(result)
        }
        return pgn to result
    }
}
