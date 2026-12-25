package com.chessdiary.app.ui.screens

import com.chessdiary.app.analysis.AnalysisResult
import com.chessdiary.app.analysis.MoveAnalysis
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.analysis.OpeningBook

/** Applies legacy label normalization and opening-book labels/names to stored moves. */
internal fun enrichReviewMoves(result: AnalysisResult, openingBook: OpeningBook?): List<MoveAnalysis> {
    val framesByPly = result.frames.associateBy { it.ply }
    return result.moves.map { raw ->
        var move = raw
        val normalized = MoveLabel.normalize(raw.label)
        if (normalized != raw.label) move = move.copy(label = normalized)
        val opening = framesByPly[move.ply]?.let { openingBook?.lookupFen(it.fen) }
        if (opening != null) {
            move = move.copy(
                label = MoveLabel.BOOK,
                openingName = opening.name,
                openingEco = opening.eco,
            )
        }
        move
    }.sortedBy { it.ply }
}

internal fun openingNameFor(moves: List<MoveAnalysis>): String? =
    moves.lastOrNull { it.label == MoveLabel.BOOK && !it.openingName.isNullOrBlank() }?.openingName
        ?: moves.lastOrNull { !it.openingName.isNullOrBlank() }?.openingName

/** Returns the next inaccuracy, mistake or blunder strictly after [safeIndex], for either side. */
internal fun nextErrorPly(moves: List<MoveAnalysis>, safeIndex: Int): Int? =
    moves.firstOrNull { it.ply > safeIndex && it.label in MoveLabel.ERRORS }?.ply
