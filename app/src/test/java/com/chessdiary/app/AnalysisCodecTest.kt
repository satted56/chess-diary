package com.chessdiary.app

import com.chessdiary.app.analysis.AnalysisCodec
import com.chessdiary.app.analysis.AnalysisResult
import com.chessdiary.app.analysis.ChessBoard
import com.chessdiary.app.analysis.MoveAnalysis
import com.chessdiary.app.analysis.MoveLabel
import com.chessdiary.app.analysis.ReviewFrame
import com.chessdiary.app.analysis.SIDE_WHITE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisCodecTest {

    private val sample = AnalysisResult(
        id = "pgn-abc",
        source = "PGN",
        title = "Alice vs Bob",
        whiteName = "Alice",
        blackName = "Bob",
        whiteRating = 1500,
        blackRating = 1480,
        result = "1-0",
        playedAt = 1_797_900_000L,
        pgn = "1. e4 e5 1-0",
        perspective = SIDE_WHITE,
        depth = 12,
        frames = listOf(
            ReviewFrame(0, ChessBoard.START_FEN, null, "+0.20", 52.8, "e2e4"),
            ReviewFrame(1, "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1", "e2e4", "+0.15", 52.1, "e7e5"),
        ),
        moves = listOf(
            MoveAnalysis(
                ply = 1,
                moveNumber = 1,
                side = SIDE_WHITE,
                san = "e4",
                uci = "e2e4",
                label = MoveLabel.BEST,
                accuracy = 100.0,
                winDrop = 0.0,
                winWhiteBefore = 52.8,
                winWhiteAfter = 52.1,
                evalText = "+0.15",
                bestWasUci = "e2e4",
                bestWasSan = "e4",
                critical = true,
            )
        ),
        engineName = "Stockfish 19",
        createdAt = 1_797_900_123_000L,
    )

    @Test
    fun roundTripsAnalysisResult() {
        val json = AnalysisCodec.encode(sample)
        assertTrue(json.contains("\"label\":\"Best\""))
        assertTrue(json.contains("\"engineName\":\"Stockfish 19\""))
        assertEquals(sample, AnalysisCodec.decode(json))
    }

    @Test
    fun ignoresUnknownFieldsForForwardCompatibility() {
        val json = AnalysisCodec.encode(sample).dropLast(1) + ",\"futureField\":{\"a\":1}}"
        assertEquals(sample, AnalysisCodec.decode(json))
    }

    @Test
    fun normalizesLegacyLabelsWithoutChangingCriticalCount() {
        val legacy = sample.copy(moves = sample.moves.map { it.copy(label = "Great") })
        val decoded = AnalysisCodec.decode(AnalysisCodec.encode(legacy))
        assertEquals(MoveLabel.BEST, decoded.moves.single().label)
        assertTrue(decoded.moves.single().critical)
        assertEquals(0, decoded.criticalCount)
    }

    @Test
    fun preservesBrilliantLabelAcrossRoundTrip() {
        val brilliant = sample.copy(moves = sample.moves.map { it.copy(label = MoveLabel.BRILLIANT) })
        val decoded = AnalysisCodec.decode(AnalysisCodec.encode(brilliant))
        assertEquals(MoveLabel.BRILLIANT, decoded.moves.single().label)
    }
}
