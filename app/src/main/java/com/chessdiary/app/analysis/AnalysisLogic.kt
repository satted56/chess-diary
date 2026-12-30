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
    val pv: List<String> = emptyList(),
    /** White win% for the engine's second-best move, when MultiPV data is available. */
    val secondWinPct: Double? = null,
) {
    fun winPct(): Double = AnalysisLogic.winPctFor(cp, mate)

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
    val critical: Boolean = false,
)

object AnalysisLogic {
    const val MATE_CP = 10_000

    /**
     * A move is Critical when the mover played the engine's best move and the
     * second-best move would have cost at least an inaccuracy (5 expected points).
     */
    const val CRITICAL_ALTERNATIVE_DROP = 5.0

    /**
     * A move is Brilliant when it is the engine's best move, sacrifices a
     * non-pawn piece (the opponent can immediately capture it for less material
     * than the moving piece is worth), and still leaves the mover at least an
     * even game (>= 50% expected points).
     */
    const val BRILLIANT_MIN_WIN_PCT = 50.0

    /** Lichess published win% formula: 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1). */
    fun winPctWhite(whiteCp: Int): Double {
        val cp = whiteCp.coerceIn(-20_000, 20_000)
        return 100.0 / (1.0 + exp(-0.00368208 * cp))
    }

    /** Resolves a cp/mate score to a White-perspective win percentage. */
    fun winPctFor(cp: Int?, mate: Int?): Double {
        if (mate != null) {
            return when {
                mate > 0 -> 100.0
                mate < 0 -> 0.0
                else -> 50.0
            }
        }
        val effectiveCp = cp ?: 0
        return if (effectiveCp >= MATE_CP) {
            100.0
        } else if (effectiveCp <= -MATE_CP) {
            0.0
        } else {
            winPctWhite(effectiveCp)
        }
    }

    /** Lichess published accuracy formula for a win-percentage drop. */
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

    fun whiteEvalFromUci(eval: UciEvaluation, whiteToMove: Boolean): WhiteEval {
        val sign = if (whiteToMove) 1 else -1
        val secondWinPct = if (eval.secondCp != null || eval.secondMate != null) {
            val secondWhiteCp = eval.secondCp?.let { it * sign }
            val secondWhiteMate = eval.secondMate?.let { it * sign }
            winPctFor(secondWhiteCp, secondWhiteMate)
        } else {
            null
        }
        if (eval.mate != null) {
            val whiteMate = eval.mate * sign
            if (whiteMate == 0) {
                // Side to move is already checkmated.
                return WhiteEval(
                    cp = if (whiteToMove) -MATE_CP else MATE_CP,
                    mate = null,
                    bestMoveUci = eval.bestMoveUci,
                    depth = eval.depth,
                    pv = eval.pv,
                    secondWinPct = secondWinPct,
                )
            }
            return WhiteEval(
                cp = null,
                mate = whiteMate,
                bestMoveUci = eval.bestMoveUci,
                depth = eval.depth,
                pv = eval.pv,
                secondWinPct = secondWinPct,
            )
        }
        return WhiteEval(
            cp = (eval.cp ?: 0) * sign,
            mate = null,
            bestMoveUci = eval.bestMoveUci,
            depth = eval.depth,
            pv = eval.pv,
            secondWinPct = secondWinPct,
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
        isSacrifice: Boolean = false,
    ): MoveScore {
        val beforeWhite = evalBefore.winPct()
        val afterWhite = evalAfter.winPct()
        val beforeMover = if (side == SIDE_WHITE) beforeWhite else 100.0 - beforeWhite
        val afterMover = if (side == SIDE_WHITE) afterWhite else 100.0 - afterWhite
        val playedBest = evalBefore.bestMoveUci != null &&
            evalBefore.bestMoveUci.equals(playedUci, ignoreCase = true)
        val drop = if (playedBest) 0.0 else (beforeMover - afterMover).coerceAtLeast(0.0)
        val secondMoverWin = evalBefore.secondWinPct?.let { secondWhite ->
            if (side == SIDE_WHITE) secondWhite else 100.0 - secondWhite
        }
        val critical = playedBest && secondMoverWin != null &&
            beforeMover - secondMoverWin >= CRITICAL_ALTERNATIVE_DROP
        val brilliant = playedBest && isSacrifice &&
            afterMover >= BRILLIANT_MIN_WIN_PCT
        return MoveScore(
            playedBest = playedBest,
            label = if (brilliant) MoveLabel.BRILLIANT else labelFor(drop, playedBest),
            winDrop = drop,
            accuracy = accuracyForDrop(drop),
            winBeforeMover = beforeMover,
            winAfterMover = afterMover,
            critical = critical,
        )
    }

    private fun pieceValue(piece: Char): Int = when (piece.uppercaseChar()) {
        'Q' -> 9
        'R' -> 5
        'B', 'N' -> 3
        'P' -> 1
        else -> 0
    }

    /**
     * True when [uci] moves a non-pawn piece to a square where the opponent can
     * immediately capture it, and that piece is worth more than whatever it
     * captured on the destination square (0 for a quiet move).
     */
    fun isSacrifice(
        boardBefore: ChessBoard,
        boardAfter: ChessBoard,
        uci: String,
    ): Boolean {
        if (uci.length < 4) return false
        val from = parseSquare(uci.substring(0, 2)) ?: return false
        val to = parseSquare(uci.substring(2, 4)) ?: return false
        val moved = boardBefore.pieceAt(from)
        if (moved == '.' || moved.uppercaseChar() == 'K' || moved.uppercaseChar() == 'P') {
            return false
        }
        val captured = boardBefore.pieceAt(to)
        val capturedValue = if (captured == '.') 0 else pieceValue(captured)
        if (pieceValue(moved) <= capturedValue) return false
        // After the move it is the opponent's turn, so any legal move to `to`
        // captures the piece that just moved there.
        return boardAfter.legalMoves().any { it.to == to }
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

    /** Counts queens, rooks, bishops and knights for both sides from a FEN string. */
    fun majorMinorPieceCount(fen: String): Int {
        var count = 0
        for (piece in fen.substringBefore(' ')) {
            when (piece) {
                'Q', 'R', 'B', 'N', 'q', 'r', 'b', 'n' -> count++
            }
        }
        return count
    }

    private const val PHASE_OPENING = "opening"
    private const val PHASE_MIDDLEGAME = "middlegame"
    private const val PHASE_ENDGAME = "endgame"

    private fun phaseByPly(result: AnalysisResult): Map<Int, String> {
        val framesByPly = result.frames.associateBy { it.ply }
        var endgameStarted = false
        val phases = HashMap<Int, String>(result.moves.size)
        for (move in result.moves.sortedBy { it.ply }) {
            if (move.label == MoveLabel.BOOK) {
                phases[move.ply] = PHASE_OPENING
                continue
            }
            val afterFen = framesByPly[move.ply]?.fen
            if (!endgameStarted && afterFen != null &&
                majorMinorPieceCount(afterFen) <= 6
            ) {
                endgameStarted = true
            }
            phases[move.ply] = if (endgameStarted) PHASE_ENDGAME else PHASE_MIDDLEGAME
        }
        return phases
    }

    private fun phaseStatFor(moves: List<MoveAnalysis>): PhaseStat {
        if (moves.isEmpty()) return PhaseStat()
        return PhaseStat(
            moves = moves.size,
            accuracy = moves.map { it.accuracy }.average(),
            mistakes = moves.count { it.label == MoveLabel.MISTAKE },
            blunders = moves.count { it.label == MoveLabel.BLUNDER },
        )
    }

    fun summaryFor(result: AnalysisResult, side: String): SideSummary {
        val sideMoves = result.moves.filter { it.side == side }.sortedBy { it.ply }
        val accuracy = if (sideMoves.isEmpty()) null else sideMoves.map { it.accuracy }.average()
        val counts = MoveLabel.ALL.associateWith { label -> sideMoves.count { it.label == label } }
        val phases = phaseByPly(result)
        val opening = sideMoves.filter { phases[it.ply] == PHASE_OPENING }
        val middlegame = sideMoves.filter { phases[it.ply] == PHASE_MIDDLEGAME }
        val endgame = sideMoves.filter { phases[it.ply] == PHASE_ENDGAME }
        val worst = sideMoves
            .filter { it.label in MoveLabel.ERRORS }
            .sortedWith(compareByDescending<MoveAnalysis> { it.winDrop }.thenBy { it.ply })
            .take(5)
        return SideSummary(
            side = side,
            accuracy = accuracy,
            labelCounts = counts,
            criticalCount = sideMoves.count { it.critical },
            phases = PhaseStats(
                opening = phaseStatFor(opening),
                middlegame = phaseStatFor(middlegame),
                endgame = phaseStatFor(endgame),
            ),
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
