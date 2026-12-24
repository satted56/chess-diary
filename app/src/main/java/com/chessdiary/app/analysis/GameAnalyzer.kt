package com.chessdiary.app.analysis

import com.chessdiary.app.engine.UciEngine

/**
 * Move-by-move Stockfish analysis. Mirrors app.py's analyze_game_detailed() but keeps
 * a best-move arrow for every frame and lets the caller classify for either side.
 */
class GameAnalyzer(private val engine: UciEngine) {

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
            )
        )

        val moves = ArrayList<MoveAnalysis>(total)
        for ((index, parsedMove) in parsed.moves.withIndex()) {
            val before = parsedMove.boardBefore
            val after = parsedMove.boardAfter
            val evalAfter = evaluate(after, depth)
            val score = AnalysisLogic.assessMove(parsedMove.side, parsedMove.uci, previous, evalAfter)
            val playedMove = before.legalMoves().firstOrNull {
                it.uci().equals(parsedMove.uci, ignoreCase = true)
            }
            val moverWinBefore = if (parsedMove.side == SIDE_WHITE) {
                previous.winPct()
            } else {
                100.0 - previous.winPct()
            }
            val moverWinAfter = if (parsedMove.side == SIDE_WHITE) {
                evalAfter.winPct()
            } else {
                100.0 - evalAfter.winPct()
            }
            val label = if (playedMove != null) {
                AnalysisLogic.classifyMove(before, playedMove, score, moverWinBefore, moverWinAfter)
            } else {
                score.label
            }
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
            createdAt = System.currentTimeMillis(),
        )
    }

    private fun evaluate(board: ChessBoard, depth: Int): WhiteEval {
        AnalysisLogic.terminalWhiteEval(board)?.let { return it }
        val uci = engine.evaluate(board.toFen(), depth)
        return AnalysisLogic.whiteEvalFromUci(uci, whiteToMove = board.sideToMove == 'w')
    }
}
