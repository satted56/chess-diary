package com.chessdiary.app.analysis

import com.chessdiary.app.engine.UciEngine

/**
 * Move-by-move Stockfish analysis. Mirrors app.py's analyze_game_detailed() but keeps
 * a best-move arrow for every frame and lets the caller classify for either side.
 */
class GameAnalyzer(
    private val engine: UciEngine,
    private val openingBook: OpeningBook? = null,
) {

    fun analyze(
        request: AnalysisRequest,
        depth: Int = UciEngine.DEFAULT_DEPTH,
        onProgress: (current: Int, total: Int, message: String) -> Unit = { _, _, _ -> },
    ): AnalysisResult {
        val parsed = PgnParser.parse(request.pgn)
        val total = parsed.moves.size
        require(total > 0) { "No moves to analyse" }

        onProgress(0, total, "Start position")
        val startBoard = parsed.initialBoard
        var previous = evaluate(startBoard, depth)
        val frames = ArrayList<ReviewFrame>(total + 1)
        frames.add(
            ReviewFrame(
                ply = 0,
                fen = startBoard.toFen(),
                lastMoveUci = null,
                evalText = previous.evalText(),
                winWhite = previous.winPct(),
                bestMoveUci = previous.bestMoveUci,
                bestLineSan = pvToSan(startBoard, previous.pv),
            )
        )

        val moves = ArrayList<MoveAnalysis>(total)
        for ((index, parsedMove) in parsed.moves.withIndex()) {
            val before = parsedMove.boardBefore
            val after = parsedMove.boardAfter
            val evalAfter = evaluate(after, depth)
            val sacrifice = AnalysisLogic.isSacrifice(before, after, parsedMove.uci)
            val score = AnalysisLogic.assessMove(
                side = parsedMove.side,
                playedUci = parsedMove.uci,
                evalBefore = previous,
                evalAfter = evalAfter,
                isSacrifice = sacrifice,
            )
            val opening = openingBook?.lookup(after)
            val label = if (opening != null) MoveLabel.BOOK else score.label
            val bestWasSan = AnalysisLogic.bestMoveSan(before, previous.bestMoveUci)
            val ply = index + 1
            val analysis = MoveAnalysis(
                ply = ply,
                moveNumber = parsedMove.moveNumber,
                side = parsedMove.side,
                san = parsedMove.san,
                uci = parsedMove.uci,
                label = label,
                accuracy = score.accuracy,
                winDrop = score.winDrop,
                winWhiteBefore = previous.winPct(),
                winWhiteAfter = evalAfter.winPct(),
                evalText = evalAfter.evalText(),
                bestWasUci = previous.bestMoveUci,
                bestWasSan = bestWasSan,
                openingName = opening?.name,
                openingEco = opening?.eco,
                critical = score.critical,
            )
            moves.add(analysis)
            frames.add(
                ReviewFrame(
                    ply = ply,
                    fen = after.toFen(),
                    lastMoveUci = parsedMove.uci,
                    evalText = evalAfter.evalText(),
                    winWhite = evalAfter.winPct(),
                    bestMoveUci = evalAfter.bestMoveUci,
                    bestLineSan = pvToSan(after, evalAfter.pv),
                )
            )
            previous = evalAfter
            val dots = if (parsedMove.side == SIDE_WHITE) "." else "..."
            onProgress(ply, total, "${parsedMove.moveNumber}$dots ${parsedMove.san}")
        }

        return AnalysisResult(
            id = request.id,
            source = request.source,
            title = request.title,
            whiteName = request.whiteName,
            blackName = request.blackName,
            whiteRating = request.whiteRating,
            blackRating = request.blackRating,
            result = request.result,
            playedAt = request.playedAt,
            pgn = request.pgn,
            perspective = request.perspective,
            depth = depth,
            frames = frames,
            moves = moves,
            engineName = engine.engineName,
            criticalCount = moves.count { it.critical },
            createdAt = System.currentTimeMillis(),
        )
    }

    private fun evaluate(board: ChessBoard, depth: Int): WhiteEval {
        AnalysisLogic.terminalWhiteEval(board)?.let { return it }
        val uci = engine.evaluate(board.toFen(), depth, multiPv = 2)
        return AnalysisLogic.whiteEvalFromUci(uci, whiteToMove = board.sideToMove == 'w')
    }

    /** Converts a UCI principal variation into SAN on [board], stopping at the first illegal stub. */
    private fun pvToSan(board: ChessBoard, pv: List<String>): List<String> {
        var current = board
        val line = ArrayList<String>(minOf(pv.size, 10))
        for (raw in pv.take(10)) {
            val uci = raw.trim().lowercase()
            if (uci.length < 4) break
            val from = parseSquare(uci.substring(0, 2)) ?: break
            val to = parseSquare(uci.substring(2, 4)) ?: break
            val promotion = uci.getOrNull(4)?.takeIf { it.isLetter() }
            val move = current.legalMoves().firstOrNull { candidate ->
                candidate.from == from && candidate.to == to &&
                    (promotion == null || candidate.promotion?.lowercaseChar() == promotion)
            } ?: break
            line.add(current.san(move))
            current = current.applyMove(move)
        }
        return line
    }
}
