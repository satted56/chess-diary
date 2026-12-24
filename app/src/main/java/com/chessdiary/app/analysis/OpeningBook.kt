package com.chessdiary.app.analysis

import java.io.InputStream
import java.io.InputStreamReader

data class OpeningInfo(
    val eco: String,
    val name: String,
)

/**
 * Offline opening book bundled from lichess-org/chess-openings (CC0).
 * Positions are keyed by the first three FEN fields (pieces, side to move,
 * castling rights), so move-order transpositions resolve to the same opening.
 */
class OpeningBook private constructor(
    private val byPosition: Map<String, OpeningInfo>,
) {
    fun lookup(board: ChessBoard): OpeningInfo? = byPosition[positionKey(board.toFen())]

    fun lookupFen(fen: String): OpeningInfo? = byPosition[positionKey(fen)]

    val size: Int get() = byPosition.size

    companion object {
        private const val ASSET_NAME = "openings.tsv"

        @Volatile
        private var cached: OpeningBook? = null

        fun positionKey(fen: String): String {
            val parts = fen.trim().split(Regex("\\s+"))
            return if (parts.size >= 3) parts.take(3).joinToString(" ") else fen.trim()
        }

        fun fromStream(stream: InputStream): OpeningBook =
            stream.use { input ->
                InputStreamReader(input, Charsets.UTF_8).buffered().use { reader ->
                    fromLines(reader.lineSequence())
                }
            }

        fun fromLines(lines: Sequence<String>): OpeningBook {
            val map = HashMap<String, OpeningInfo>(4096)
            var headerSkipped = false
            for (raw in lines) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                if (!headerSkipped && line.startsWith("fen\t")) {
                    headerSkipped = true
                    continue
                }
                val parts = line.split('\t')
                if (parts.size < 2) continue
                val key = positionKey(parts[0])
                val name = parts[1].trim()
                if (key.isEmpty() || name.isEmpty()) continue
                val eco = parts.getOrNull(2)?.trim().orEmpty()
                val existing = map[key]
                if (existing == null || name.length > existing.name.length) {
                    map[key] = OpeningInfo(eco, name)
                }
            }
            return OpeningBook(map)
        }

        /** Loads and caches the bundled asset once for the whole process. */
        fun cached(open: () -> InputStream): OpeningBook {
            cached?.let { return it }
            return synchronized(this) {
                cached ?: fromStream(open()).also { cached = it }
            }
        }

        fun cachedOrNull(open: () -> InputStream): OpeningBook? =
            runCatching { cached(open) }.getOrNull()

        const val assetName: String = ASSET_NAME
    }
}
