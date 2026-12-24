package com.chessdiary.app.analysis

/** Terminal classification of a position. */
enum class BoardOutcome {
    Ongoing,
    Checkmate,
    Stalemate,
    InsufficientMaterial,
    FiftyMoveDraw,
}

data class ChessMove(
    val from: Int,
    val to: Int,
    val promotion: Char? = null,
    val isEnPassant: Boolean = false,
    val isCastle: Boolean = false,
    val isDoublePawnPush: Boolean = false,
) {
    fun uci(): String {
        val base = squareName(from) + squareName(to)
        return if (promotion != null) base + promotion.lowercaseChar() else base
    }
}

fun squareName(index: Int): String {
    val file = ('a'.code + (index % 8)).toChar()
    val rank = ('1'.code + (index / 8)).toChar()
    return "$file$rank"
}

fun parseSquare(name: String): Int? {
    if (name.length != 2) return null
    val file = name[0] - 'a'
    val rank = name[1] - '1'
    if (file !in 0..7 || rank !in 0..7) return null
    return rank * 8 + file
}

/**
 * Self-contained chess position used for board interaction, PGN parsing and local review.
 * Squares are indexed rank * 8 + file (a1 = 0, h8 = 63).
 */
class ChessBoard private constructor(
    private val squares: CharArray,
    val sideToMove: Char,
    val castling: String,
    val epSquare: Int?,
    val halfmoveClock: Int,
    val fullmoveNumber: Int,
) {

    fun pieceAt(square: Int): Char = squares[square]

    fun kingSquare(white: Boolean): Int? {
        val king = if (white) 'K' else 'k'
        val index = squares.indexOf(king)
        return if (index >= 0) index else null
    }

    fun toFen(): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val p = squares[rank * 8 + file]
                if (p == EMPTY) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(p)
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(' ').append(sideToMove)
        sb.append(' ').append(castling.ifEmpty { "-" })
        sb.append(' ').append(epSquare?.let(::squareName) ?: "-")
        sb.append(' ').append(halfmoveClock)
        sb.append(' ').append(fullmoveNumber)
        return sb.toString()
    }

    fun legalMoves(): List<ChessMove> {
        val pseudo = pseudoLegalMoves()
        val ownWhite = sideToMove == 'w'
        return pseudo.filter { move ->
            val next = applyMoveUnchecked(move)
            !next.isInCheck(ownWhite)
        }
    }

    fun legalMovesFrom(square: Int): List<ChessMove> {
        if (square !in 0..63) return emptyList()
        val pseudo = ArrayList<ChessMove>(16)
        addPseudoLegalMovesFrom(square, pseudo)
        val ownWhite = sideToMove == 'w'
        return pseudo.filter { move -> !applyMoveUnchecked(move).isInCheck(ownWhite) }
    }

    fun isInCheck(whiteKing: Boolean = sideToMove == 'w'): Boolean {
        val kingSquare = kingSquare(whiteKing) ?: return false
        return isSquareAttacked(kingSquare, byWhite = !whiteKing)
    }

    fun isCheckmate(): Boolean = isInCheck() && legalMoves().isEmpty()

    fun isStalemate(): Boolean = !isInCheck() && legalMoves().isEmpty()

    /**
     * Classifies the position while generating legal moves only once. Used on the
     * hot move path so checkmate/stalemate probes do not repeat move generation.
     */
    fun outcome(): BoardOutcome {
        val noLegalMoves = legalMoves().isEmpty()
        if (noLegalMoves) {
            return if (isInCheck()) BoardOutcome.Checkmate else BoardOutcome.Stalemate
        }
        if (isInsufficientMaterial()) return BoardOutcome.InsufficientMaterial
        if (halfmoveClock >= 100) return BoardOutcome.FiftyMoveDraw
        return BoardOutcome.Ongoing
    }

    fun isFiftyMoveRule(): Boolean = halfmoveClock >= 100 && !isCheckmate()

    fun isInsufficientMaterial(): Boolean {
        var knights = 0
        var bishops = 0
        val bishopSquareColors = mutableSetOf<Int>()
        for (square in 0 until 64) {
            val piece = squares[square]
            if (piece == EMPTY || piece.uppercaseChar() == 'K') continue
            when (piece.uppercaseChar()) {
                'P', 'R', 'Q' -> return false
                'N' -> knights++
                'B' -> {
                    bishops++
                    bishopSquareColors.add((square % 8 + square / 8) % 2)
                }
            }
        }
        if (knights == 0 && bishops == 0) return true
        if (knights == 1 && bishops == 0) return true
        if (knights == 0 && bishops > 0 && bishopSquareColors.size == 1) return true
        return false
    }

    /**
     * Whether [forWhite] still has enough material to possibly deliver checkmate.
     * Lone king, king plus one minor piece, and only same-coloured bishops are
     * insufficient (used for timeouts, where the opponent wins unless they can mate).
     */
    fun hasSufficientMaterial(forWhite: Boolean): Boolean {
        var knights = 0
        var bishops = 0
        val bishopSquareColors = mutableSetOf<Int>()
        for (square in 0 until 64) {
            val piece = squares[square]
            if (piece == EMPTY) continue
            if (piece.isUpperCase() != forWhite) continue
            when (piece.uppercaseChar()) {
                'P', 'R', 'Q' -> return true
                'N' -> knights++
                'B' -> {
                    bishops++
                    bishopSquareColors.add((square % 8 + square / 8) % 2)
                }
                else -> Unit
            }
        }
        val minors = knights + bishops
        if (minors == 0) return false
        if (minors == 1) return false
        if (knights == 0 && bishops >= 2 && bishopSquareColors.size == 1) return false
        return true
    }

    fun isGameOver(): Boolean =
        isCheckmate() || isStalemate() || isInsufficientMaterial() || isFiftyMoveRule()

    /** Standard PGN result from the position, or "*" if the game is not over. */
    fun resultString(): String = when {
        isCheckmate() -> if (sideToMove == 'w') "0-1" else "1-0"
        isStalemate() || isInsufficientMaterial() || isFiftyMoveRule() -> "1/2-1/2"
        else -> "*"
    }

    fun applyMove(move: ChessMove): ChessBoard = applyMoveUnchecked(move)

    fun parseSan(token: String): ChessMove? {
        val normalized = normalizeSan(token)
        if (normalized.isEmpty()) return null
        val moves = legalMoves()
        return moves.firstOrNull { normalizeSan(san(it, moves)) == normalized }
    }

    fun san(move: ChessMove, legal: List<ChessMove> = legalMoves()): String {
        val piece = squares[move.from]
        val type = piece.uppercaseChar()
        val capture = squares[move.to] != EMPTY || move.isEnPassant
        val sb = StringBuilder()

        if (move.isCastle) {
            sb.append(if (move.to % 8 == 6) "O-O" else "O-O-O")
        } else if (type == 'P') {
            if (capture) {
                sb.append(('a'.code + (move.from % 8)).toChar()).append('x')
            }
            sb.append(squareName(move.to))
            if (move.promotion != null) {
                sb.append('=').append(move.promotion.uppercaseChar())
            }
        } else {
            sb.append(type)
            val rivals = legal.filter {
                it.from != move.from &&
                    it.to == move.to &&
                    squares[it.from].uppercaseChar() == type
            }
            if (rivals.isNotEmpty()) {
                val sameFile = rivals.any { it.from % 8 == move.from % 8 }
                val sameRank = rivals.any { it.from / 8 == move.from / 8 }
                if (!sameFile) {
                    sb.append(('a'.code + (move.from % 8)).toChar())
                } else if (!sameRank) {
                    sb.append(('1'.code + (move.from / 8)).toChar())
                } else {
                    sb.append(squareName(move.from))
                }
            }
            if (capture) sb.append('x')
            sb.append(squareName(move.to))
        }

        val next = applyMoveUnchecked(move)
        if (next.isInCheck()) {
            sb.append(if (next.legalMoves().isEmpty()) '#' else '+')
        }
        return sb.toString()
    }

    private fun applyMoveUnchecked(move: ChessMove): ChessBoard {
        val next = squares.copyOf()
        val piece = next[move.from]
        val white = piece.isUpperCase()
        val type = piece.uppercaseChar()
        var captured = next[move.to]

        next[move.from] = EMPTY
        if (move.isEnPassant) {
            val capturedSquare = move.to + if (white) -8 else 8
            captured = next[capturedSquare]
            next[capturedSquare] = EMPTY
        }
        if (move.isCastle) {
            when (move.to) {
                6 -> { // e1 -> g1
                    next[7] = EMPTY
                    next[5] = 'R'
                }
                2 -> { // e1 -> c1
                    next[0] = EMPTY
                    next[3] = 'R'
                }
                62 -> { // e8 -> g8
                    next[63] = EMPTY
                    next[61] = 'r'
                }
                58 -> { // e8 -> c8
                    next[56] = EMPTY
                    next[59] = 'r'
                }
            }
        }
        next[move.to] = when {
            move.promotion == null -> piece
            white -> move.promotion.uppercaseChar()
            else -> move.promotion.lowercaseChar()
        }

        var newCastling = castling
        if (type == 'K') {
            newCastling = if (white) newCastling.replace("K", "").replace("Q", "")
            else newCastling.replace("k", "").replace("q", "")
        }
        if (move.from == 7 || move.to == 7) newCastling = newCastling.replace("K", "")
        if (move.from == 0 || move.to == 0) newCastling = newCastling.replace("Q", "")
        if (move.from == 63 || move.to == 63) newCastling = newCastling.replace("k", "")
        if (move.from == 56 || move.to == 56) newCastling = newCastling.replace("q", "")

        val newEp = if (move.isDoublePawnPush) {
            move.from + if (white) 8 else -8
        } else null
        val resetClock = type == 'P' || captured != EMPTY
        val nextHalfmove = if (resetClock) 0 else halfmoveClock + 1
        val nextFullmove = if (sideToMove == 'b') fullmoveNumber + 1 else fullmoveNumber

        return ChessBoard(
            squares = next,
            sideToMove = if (sideToMove == 'w') 'b' else 'w',
            castling = newCastling,
            epSquare = newEp,
            halfmoveClock = nextHalfmove,
            fullmoveNumber = nextFullmove,
        )
    }

    private fun pseudoLegalMoves(): List<ChessMove> {
        val moves = ArrayList<ChessMove>(64)
        for (from in 0 until 64) {
            addPseudoLegalMovesFrom(from, moves)
        }
        return moves
    }

    private fun addPseudoLegalMovesFrom(from: Int, moves: MutableList<ChessMove>) {
        val piece = squares[from]
        if (piece == EMPTY) return
        val white = sideToMove == 'w'
        if (piece.isUpperCase() != white) return
        when (piece.uppercaseChar()) {
            'P' -> addPawnMoves(from, white, moves)
            'N' -> addStepMoves(from, white, KNIGHT_OFFSETS, moves)
            'B' -> addSlideMoves(from, white, DIAGONALS, moves)
            'R' -> addSlideMoves(from, white, ORTHOGONALS, moves)
            'Q' -> addSlideMoves(from, white, QUEEN_DIRS, moves)
            'K' -> {
                addStepMoves(from, white, KING_OFFSETS, moves)
                addCastleMoves(from, white, moves)
            }
        }
    }

    private fun addPawnMoves(from: Int, white: Boolean, out: MutableList<ChessMove>) {
        val rank = from / 8
        val file = from % 8
        val dir = if (white) 1 else -1
        val startRank = if (white) 1 else 6
        val promoRank = if (white) 7 else 0
        val oneRank = rank + dir
        if (oneRank !in 0..7) return
        val one = oneRank * 8 + file
        if (squares[one] == EMPTY) {
            addPawnMove(from, one, white, promoRank, out)
            if (rank == startRank) {
                val two = (rank + dir * 2) * 8 + file
                if (squares[two] == EMPTY) {
                    out.add(ChessMove(from, two, isDoublePawnPush = true))
                }
            }
        }
        for (df in listOf(-1, 1)) {
            val nf = file + df
            if (nf !in 0..7) continue
            val to = oneRank * 8 + nf
            val target = squares[to]
            if (target != EMPTY && target.isUpperCase() != white) {
                addPawnMove(from, to, white, promoRank, out)
            } else if (epSquare == to) {
                val capturedSquare = to + if (white) -8 else 8
                val enemyPawn = if (white) 'p' else 'P'
                if (capturedSquare in 0..63 && squares[capturedSquare] == enemyPawn) {
                    out.add(ChessMove(from, to, isEnPassant = true))
                }
            }
        }
    }

    private fun addPawnMove(
        from: Int,
        to: Int,
        white: Boolean,
        promoRank: Int,
        out: MutableList<ChessMove>,
    ) {
        if (to / 8 == promoRank) {
            val promos = if (white) listOf('Q', 'R', 'B', 'N') else listOf('q', 'r', 'b', 'n')
            for (p in promos) out.add(ChessMove(from, to, promotion = p))
        } else {
            out.add(ChessMove(from, to))
        }
    }

    private fun addStepMoves(from: Int, white: Boolean, offsets: Array<IntArray>, out: MutableList<ChessMove>) {
        val rank = from / 8
        val file = from % 8
        for (o in offsets) {
            val nr = rank + o[0]
            val nf = file + o[1]
            if (nr !in 0..7 || nf !in 0..7) continue
            val to = nr * 8 + nf
            val target = squares[to]
            if (target == EMPTY || target.isUpperCase() != white) {
                out.add(ChessMove(from, to))
            }
        }
    }

    private fun addSlideMoves(from: Int, white: Boolean, directions: Array<IntArray>, out: MutableList<ChessMove>) {
        val rank = from / 8
        val file = from % 8
        for (o in directions) {
            var nr = rank + o[0]
            var nf = file + o[1]
            while (nr in 0..7 && nf in 0..7) {
                val to = nr * 8 + nf
                val target = squares[to]
                if (target == EMPTY) {
                    out.add(ChessMove(from, to))
                } else {
                    if (target.isUpperCase() != white) out.add(ChessMove(from, to))
                    break
                }
                nr += o[0]
                nf += o[1]
            }
        }
    }

    private fun addCastleMoves(from: Int, white: Boolean, out: MutableList<ChessMove>) {
        if (white && from == 4) {
            if ('K' in castling && squares[5] == EMPTY && squares[6] == EMPTY &&
                squares[7] == 'R' && !isSquareAttacked(4, false) &&
                !isSquareAttacked(5, false) && !isSquareAttacked(6, false)
            ) {
                out.add(ChessMove(4, 6, isCastle = true))
            }
            if ('Q' in castling && squares[1] == EMPTY && squares[2] == EMPTY &&
                squares[3] == EMPTY && squares[0] == 'R' &&
                !isSquareAttacked(4, false) && !isSquareAttacked(3, false) &&
                !isSquareAttacked(2, false)
            ) {
                out.add(ChessMove(4, 2, isCastle = true))
            }
        } else if (!white && from == 60) {
            if ('k' in castling && squares[61] == EMPTY && squares[62] == EMPTY &&
                squares[63] == 'r' && !isSquareAttacked(60, true) &&
                !isSquareAttacked(61, true) && !isSquareAttacked(62, true)
            ) {
                out.add(ChessMove(60, 62, isCastle = true))
            }
            if ('q' in castling && squares[57] == EMPTY && squares[58] == EMPTY &&
                squares[59] == EMPTY && squares[56] == 'r' &&
                !isSquareAttacked(60, true) && !isSquareAttacked(59, true) &&
                !isSquareAttacked(58, true)
            ) {
                out.add(ChessMove(60, 58, isCastle = true))
            }
        }
    }

    private fun isSquareAttacked(square: Int, byWhite: Boolean): Boolean {
        val rank = square / 8
        val file = square % 8

        // Pawns
        val pawnRank = rank + if (byWhite) -1 else 1
        if (pawnRank in 0..7) {
            val pawn = if (byWhite) 'P' else 'p'
            for (df in listOf(-1, 1)) {
                val f = file + df
                if (f in 0..7 && squares[pawnRank * 8 + f] == pawn) return true
            }
        }
        // Knights
        val knight = if (byWhite) 'N' else 'n'
        for (o in KNIGHT_OFFSETS) {
            val nr = rank + o[0]
            val nf = file + o[1]
            if (nr in 0..7 && nf in 0..7 && squares[nr * 8 + nf] == knight) return true
        }
        // King
        val king = if (byWhite) 'K' else 'k'
        for (o in KING_OFFSETS) {
            val nr = rank + o[0]
            val nf = file + o[1]
            if (nr in 0..7 && nf in 0..7 && squares[nr * 8 + nf] == king) return true
        }
        // Sliding pieces
        for (o in ORTHOGONALS) {
            var nr = rank + o[0]
            var nf = file + o[1]
            while (nr in 0..7 && nf in 0..7) {
                val p = squares[nr * 8 + nf]
                if (p != EMPTY) {
                    if (p.isUpperCase() == byWhite) {
                        val t = p.uppercaseChar()
                        if (t == 'R' || t == 'Q') return true
                    }
                    break
                }
                nr += o[0]
                nf += o[1]
            }
        }
        for (o in DIAGONALS) {
            var nr = rank + o[0]
            var nf = file + o[1]
            while (nr in 0..7 && nf in 0..7) {
                val p = squares[nr * 8 + nf]
                if (p != EMPTY) {
                    if (p.isUpperCase() == byWhite) {
                        val t = p.uppercaseChar()
                        if (t == 'B' || t == 'Q') return true
                    }
                    break
                }
                nr += o[0]
                nf += o[1]
            }
        }
        return false
    }

    companion object {
        private const val EMPTY = '.'
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        private val KNIGHT_OFFSETS = arrayOf(
            intArrayOf(2, 1), intArrayOf(2, -1), intArrayOf(-2, 1), intArrayOf(-2, -1),
            intArrayOf(1, 2), intArrayOf(1, -2), intArrayOf(-1, 2), intArrayOf(-1, -2),
        )
        private val KING_OFFSETS = arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1),
            intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, -1), intArrayOf(-1, 1),
        )
        private val ORTHOGONALS = arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1),
        )
        private val DIAGONALS = arrayOf(
            intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, -1), intArrayOf(-1, 1),
        )
        private val QUEEN_DIRS = ORTHOGONALS + DIAGONALS

        fun fromFen(fen: String): ChessBoard {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.isNotEmpty()) { "Empty FEN" }
            val squares = CharArray(64) { EMPTY }
            val rows = parts[0].split('/')
            require(rows.size == 8) { "Invalid FEN board: $fen" }
            for (r in 0..7) {
                val rank = 7 - r
                var file = 0
                for (ch in rows[r]) {
                    if (ch.isDigit()) {
                        file += ch.digitToInt()
                    } else {
                        require(file in 0..7) { "Invalid FEN board: $fen" }
                        squares[rank * 8 + file] = ch
                        file++
                    }
                }
                require(file == 8) { "Invalid FEN board: $fen" }
            }
            val side = parts.getOrNull(1)?.firstOrNull() ?: 'w'
            require(side == 'w' || side == 'b') { "Invalid FEN side to move: $fen" }
            val castling = parts.getOrNull(2)?.filter { it in "KQkq" } ?: ""
            val ep = parts.getOrNull(3)?.takeIf { it != "-" }?.let(::parseSquare)
            val half = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val full = parts.getOrNull(5)?.toIntOrNull() ?: 1
            return ChessBoard(squares, side, castling, ep, half, full)
        }

        /** Normalises SAN so "0-0", "e8Q", "Nf3!?" and "Qh4++" match generated SAN. */
        fun normalizeSan(token: String): String {
            var t = token.trim()
            if (t.isEmpty()) return ""
            t = t.replace("e.p.", "", ignoreCase = true)
                .replace("e.p", "", ignoreCase = true)
                .trim()
            t = t.replace('0', 'O')
            t = t.trimEnd('+', '#', '!', '?')
            val promo = Regex("^([a-h][18])([QRBNqrbn])$").matchEntire(t)
            if (promo != null) {
                t = promo.groupValues[1] + "=" + promo.groupValues[2].uppercase().single()
            }
            return t
        }
    }
}
