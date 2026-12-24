package com.chessdiary.app.analysis

import com.chessdiary.app.engine.UciEvaluation
import java.util.Locale
import kotlin.math.exp

/** White-perspective evaluation ready for storage and UI. */
data class WhiteEval(
    val cp: Int?,
    val mate: Int?,
    val bestMoveUci: String?,
    val depth: Int,
) {
    fun winPct(): Double {
        if (mate != null) {
            return when {
                mate > 0 -> 100.0
                mate < 0 -> 0.0
                else -> 50.0
            }
        }
        val effectiveCp = cp ?: 0
        return if (effectiveCp >= AnalysisLogic.MATE_CP) {
            100.0
        } else if (effectiveCp <= -AnalysisLogic.MATE_CP) {
            0.0
        } else {
            AnalysisLogic.winPctWhite(effectiveCp)
        }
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

    /**
     * Chess.com Classification V2 expected-points cutoffs. [drop] is the loss in
     * percentage points of the mover's win probability, so it is divided by 100
     * to get expected points (1.00 = always winning, 0.00 = always losing):
     * Best 0.00, Excellent < 0.02, Good < 0.05, Inaccuracy < 0.10,
     * Mistake < 0.20, Blunder >= 0.20.
     */
    fun labelFor(drop: Double, playedBest: Boolean): String {
        if (playedBest) return MoveLabel.BEST
        val lost = (drop / 100.0).coerceAtLeast(0.0)
        return when {
            lost < 0.02 -> MoveLabel.EXCELLENT
            lost < 0.05 -> MoveLabel.GOOD
            lost < 0.10 -> MoveLabel.INACCURACY
            lost < 0.20 -> MoveLabel.MISTAKE
            else -> MoveLabel.BLUNDER
        }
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
     * Chess.com Classification V2 Brilliant move: a best or nearly best good piece
     * sacrifice that does not leave the mover in a bad position and was not made
     * from an already completely winning position.
     */
    fun isBrilliantMove(
        before: ChessBoard,
        move: ChessMove,
        playedBest: Boolean,
        winDrop: Double,
        moverWinAfter: Double,
        moverWinBefore: Double = 50.0,
    ): Boolean {
        if (!playedBest && winDrop > 2.0) return false
        if (moverWinAfter < 50.0) return false
        if (moverWinBefore >= 90.0) return false
        val movedPiece = before.pieceAt(move.from)
        if (movedPiece.uppercaseChar() == 'K') return false
        val after = before.applyMove(move)
        val outcome = after.outcome()
        if (outcome == BoardOutcome.Checkmate || outcome == BoardOutcome.Stalemate) return false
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

    /**
     * Chess.com Classification V2 Great Move: a critical best move that turns a
     * losing position into an equal one or an equal position into a winning one.
     * Thresholds use mover expected points (0-100) and are kept rating-neutral.
     */
    fun isGreatMove(
        score: MoveScore,
        moverWinBefore: Double,
        moverWinAfter: Double,
    ): Boolean {
        if (!score.playedBest && score.winDrop > 2.0) return false
        val losingToEqual = moverWinBefore < 40.0 && moverWinAfter >= 45.0
        val equalToWinning = moverWinBefore < 65.0 && moverWinAfter >= 70.0
        return losingToEqual || equalToWinning
    }

    /**
     * Chess.com Classification V2 Miss: the mover was winning (often after an
     * opponent mistake) but failed to keep a winning position.
     */
    fun isMissMove(
        score: MoveScore,
        moverWinBefore: Double,
        moverWinAfter: Double,
    ): Boolean {
        return moverWinBefore >= 70.0 &&
            moverWinAfter < 70.0 &&
            score.winDrop >= 5.0 &&
            score.label in MoveLabel.ERRORS
    }

    /** Applies the full Classification V2 model, including special move labels. */
    fun classifyMove(
        before: ChessBoard,
        move: ChessMove,
        score: MoveScore,
        moverWinBefore: Double,
        moverWinAfter: Double,
    ): String {
        if (isBrilliantMove(
                before = before,
                move = move,
                playedBest = score.playedBest,
                winDrop = score.winDrop,
                moverWinAfter = moverWinAfter,
                moverWinBefore = moverWinBefore,
            )
        ) {
            return MoveLabel.BRILLIANT
        }
        if (isGreatMove(score, moverWinBefore, moverWinAfter)) return MoveLabel.GREAT
        if (isMissMove(score, moverWinBefore, moverWinAfter)) return MoveLabel.MISS
        return score.label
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
    fun terminalWhiteEval(
        board: ChessBoard,
        outcome: BoardOutcome = board.outcome(),
    ): WhiteEval? {
        return when (outcome) {
            BoardOutcome.Checkmate -> {
                val whiteWins = board.sideToMove == 'b'
                WhiteEval(
                    cp = if (whiteWins) MATE_CP else -MATE_CP,
                    mate = null,
                    bestMoveUci = null,
                    depth = 0,
                )
            }
            BoardOutcome.Stalemate,
            BoardOutcome.InsufficientMaterial,
            BoardOutcome.FiftyMoveDraw -> WhiteEval(cp = 0, mate = null, bestMoveUci = null, depth = 0)
            BoardOutcome.Ongoing -> null
        }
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
