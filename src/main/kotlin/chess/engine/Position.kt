package chess.engine

/** Snapshot of the state that must be restored when a move is taken back. */
class Undo(
    val castling: Int,
    val epSquare: Int,
    val halfmoveClock: Int,
    val fullmoveNumber: Int,
    val whiteKing: Int,
    val blackKing: Int,
)

/**
 * A full chess position: piece placement plus the state needed to resolve legal moves.
 *
 * The class is mutable for search performance ([makeMove]/[unmakeMove] pair), so callers that
 * need an independent copy must use [copy].
 */
class Position {

    val board = IntArray(64)
    var side: Color = Color.WHITE
    var castling: Int = 0
    var epSquare: Int = -1
    var halfmoveClock: Int = 0
    var fullmoveNumber: Int = 1

    private val kingSquares = intArrayOf(-1, -1)

    fun kingSquare(color: Color): Int = kingSquares[color.ordinal]

    fun inCheck(color: Color = side): Boolean =
        isSquareAttacked(kingSquare(color), color.opponent)

    fun pieceAt(sq: Int): Int = board[sq]

    // ---------------------------------------------------------------- attacks

    /** Is [sq] attacked by any piece of [by]? */
    fun isSquareAttacked(sq: Int, by: Color): Boolean {
        val f = sq and 7
        val r = sq shr 3

        // Pawns. A white pawn attacks +7/+9, a black pawn -7/-9.
        if (by == Color.WHITE) {
            if (r > 0) {
                if (f > 0 && board[sq - 9] == P.WP) return true
                if (f < 7 && board[sq - 7] == P.WP) return true
            }
        } else {
            if (r < 7) {
                if (f > 0 && board[sq + 7] == P.BP) return true
                if (f < 7 && board[sq + 9] == P.BP) return true
            }
        }

        val knight = P.code(by, PieceType.KNIGHT)
        for (t in KNIGHT_TARGETS[sq]) if (board[t] == knight) return true

        val king = P.code(by, PieceType.KING)
        for (t in KING_TARGETS[sq]) if (board[t] == king) return true

        val rook = P.code(by, PieceType.ROOK)
        val bishop = P.code(by, PieceType.BISHOP)
        val queen = P.code(by, PieceType.QUEEN)
        for (d in 0 until 8) {
            val ray = RAYS[sq][d]
            for (t in ray) {
                val pc = board[t]
                if (pc == 0) continue
                if (P.color(pc) == by) {
                    val ty = P.type(pc)
                    if (d < 4) {
                        if (ty == PieceType.ROOK || ty == PieceType.QUEEN) return true
                    } else {
                        if (ty == PieceType.BISHOP || ty == PieceType.QUEEN) return true
                    }
                }
                break
            }
        }
        return false
    }

    // ------------------------------------------------------------ move making

    fun makeMove(move: Move): Undo {
        val undo = Undo(
            castling = castling,
            epSquare = epSquare,
            halfmoveClock = halfmoveClock,
            fullmoveNumber = fullmoveNumber,
            whiteKing = kingSquares[0],
            blackKing = kingSquares[1],
        )

        val us = side
        val moving = board[move.from]

        if (move.isEnPassant) {
            board[if (us == Color.WHITE) move.to - 8 else move.to + 8] = 0
        }

        board[move.from] = 0
        board[move.to] = move.promotion?.let { P.code(us, it) } ?: moving

        if (P.type(moving) == PieceType.KING) {
            kingSquares[us.ordinal] = move.to
        }

        if (move.isCastle) {
            val rookFrom = if (move.to > move.from) move.from + 3 else move.from - 4
            val rookTo = (move.from + move.to) / 2
            board[rookTo] = board[rookFrom]
            board[rookFrom] = 0
        }

        // King moves and rook moves/captures on the corner squares change castling rights.
        if (P.type(moving) == PieceType.KING) {
            castling = if (us == Color.WHITE) {
                castling and (Castle.BLACK_KING or Castle.BLACK_QUEEN)
            } else {
                castling and (Castle.WHITE_KING or Castle.WHITE_QUEEN)
            }
        }
        castling = castling and cornerMask(move.from) and cornerMask(move.to)

        epSquare = if (move.isDoublePush) (move.from + move.to) / 2 else -1
        halfmoveClock = if (P.type(moving) == PieceType.PAWN || move.isCapture) 0 else halfmoveClock + 1
        if (us == Color.BLACK) fullmoveNumber++
        side = us.opponent
        return undo
    }

    fun unmakeMove(move: Move, undo: Undo) {
        side = side.opponent
        val us = side

        if (move.isCastle) {
            val rookFrom = if (move.to > move.from) move.from + 3 else move.from - 4
            val rookTo = (move.from + move.to) / 2
            board[rookFrom] = board[rookTo]
            board[rookTo] = 0
        }

        board[move.from] = if (move.promotion != null) P.code(us, PieceType.PAWN) else board[move.to]
        board[move.to] = 0

        if (move.isEnPassant) {
            board[if (us == Color.WHITE) move.to - 8 else move.to + 8] = P.code(us.opponent, PieceType.PAWN)
        } else if (move.captured != 0) {
            board[move.to] = move.captured
        }

        castling = undo.castling
        epSquare = undo.epSquare
        halfmoveClock = undo.halfmoveClock
        fullmoveNumber = undo.fullmoveNumber
        kingSquares[0] = undo.whiteKing
        kingSquares[1] = undo.blackKing
    }

    private fun cornerMask(sq: Int): Int = when (sq) {
        0 -> Castle.WHITE_QUEEN.inv()
        7 -> Castle.WHITE_KING.inv()
        56 -> Castle.BLACK_QUEEN.inv()
        63 -> Castle.BLACK_KING.inv()
        else -> Castle.ALL
    }

    // ------------------------------------------------------------- move gen

    fun generatePseudoLegal(into: MutableList<Move> = ArrayList(48)): MutableList<Move> {
        val us = side
        val them = us.opponent
        for (sq in 0..63) {
            val pc = board[sq]
            if (pc == 0 || P.color(pc) != us) continue
            when (P.type(pc)) {
                PieceType.PAWN -> generatePawnMoves(sq, us, into)
                PieceType.KNIGHT -> for (t in KNIGHT_TARGETS[sq]) addMove(sq, t, them, into)
                PieceType.BISHOP -> generateSliding(sq, 4, 7, them, into)
                PieceType.ROOK -> generateSliding(sq, 0, 3, them, into)
                PieceType.QUEEN -> generateSliding(sq, 0, 7, them, into)
                PieceType.KING -> for (t in KING_TARGETS[sq]) addMove(sq, t, them, into)
            }
        }
        generateCastling(us, them, into)
        return into
    }

    private fun addMove(from: Int, to: Int, them: Color, into: MutableList<Move>) {
        val target = board[to]
        if (target == 0) into.add(Move(from, to))
        else if (P.color(target) == them) into.add(Move(from, to, captured = target))
    }

    private fun generateSliding(sq: Int, fromDir: Int, toDir: Int, them: Color, into: MutableList<Move>) {
        for (d in fromDir..toDir) {
            for (t in RAYS[sq][d]) {
                val target = board[t]
                if (target == 0) {
                    into.add(Move(sq, t))
                } else {
                    if (P.color(target) == them) into.add(Move(sq, t, captured = target))
                    break
                }
            }
        }
    }

    private fun generatePawnMoves(sq: Int, us: Color, into: MutableList<Move>) {
        val them = us.opponent
        val step = if (us == Color.WHITE) 8 else -8
        val startRank = if (us == Color.WHITE) 1 else 6
        val promoRank = if (us == Color.WHITE) 7 else 0

        val one = sq + step
        if (one in 0..63 && board[one] == 0) {
            addPawnMove(sq, one, 0, promoRank, MoveFlag.NORMAL, into)
            if ((sq shr 3) == startRank) {
                val two = sq + 2 * step
                if (board[two] == 0) into.add(Move(sq, two, flag = MoveFlag.DOUBLE_PUSH))
            }
        }

        val file = sq and 7
        for (df in intArrayOf(-1, 1)) {
            val nf = file + df
            if (nf !in 0..7) continue
            val t = sq + step + df
            if (t !in 0..63) continue
            val target = board[t]
            if (target != 0 && P.color(target) == them) {
                addPawnMove(sq, t, target, promoRank, MoveFlag.NORMAL, into)
            } else if (target == 0 && t == epSquare) {
                into.add(Move(sq, t, flag = MoveFlag.EN_PASSANT, captured = P.code(them, PieceType.PAWN)))
            }
        }
    }

    private fun addPawnMove(
        from: Int,
        to: Int,
        captured: Int,
        promoRank: Int,
        flag: MoveFlag,
        into: MutableList<Move>,
    ) {
        if ((to shr 3) == promoRank) {
            for (type in PROMOTION_ORDER) {
                into.add(Move(from, to, promotion = type, flag = flag, captured = captured))
            }
        } else {
            into.add(Move(from, to, flag = flag, captured = captured))
        }
    }

    private fun generateCastling(us: Color, them: Color, into: MutableList<Move>) {
        if (us == Color.WHITE) {
            if (board[4] != P.WK) return
            if (castling and Castle.WHITE_KING != 0 &&
                board[5] == 0 && board[6] == 0 && board[7] == P.WR &&
                !isSquareAttacked(4, them) && !isSquareAttacked(5, them) && !isSquareAttacked(6, them)
            ) {
                into.add(Move(4, 6, flag = MoveFlag.CASTLE))
            }
            if (castling and Castle.WHITE_QUEEN != 0 &&
                board[3] == 0 && board[2] == 0 && board[1] == 0 && board[0] == P.WR &&
                !isSquareAttacked(4, them) && !isSquareAttacked(3, them) && !isSquareAttacked(2, them)
            ) {
                into.add(Move(4, 2, flag = MoveFlag.CASTLE))
            }
        } else {
            if (board[60] != P.BK) return
            if (castling and Castle.BLACK_KING != 0 &&
                board[61] == 0 && board[62] == 0 && board[63] == P.BR &&
                !isSquareAttacked(60, them) && !isSquareAttacked(61, them) && !isSquareAttacked(62, them)
            ) {
                into.add(Move(60, 62, flag = MoveFlag.CASTLE))
            }
            if (castling and Castle.BLACK_QUEEN != 0 &&
                board[59] == 0 && board[58] == 0 && board[57] == 0 && board[56] == P.BR &&
                !isSquareAttacked(60, them) && !isSquareAttacked(59, them) && !isSquareAttacked(58, them)
            ) {
                into.add(Move(60, 58, flag = MoveFlag.CASTLE))
            }
        }
    }

    /** All moves that leave the moving side's king safe. */
    fun generateLegalMoves(into: MutableList<Move> = ArrayList(48)): MutableList<Move> {
        val pseudo = ArrayList<Move>(48)
        generatePseudoLegal(pseudo)
        val us = side
        val enemy = us.opponent
        for (move in pseudo) {
            val undo = makeMove(move)
            val legal = !isSquareAttacked(kingSquares[us.ordinal], enemy)
            unmakeMove(move, undo)
            if (legal) into.add(move)
        }
        return into
    }

    fun legalMovesFrom(sq: Int): List<Move> = generateLegalMoves().filter { it.from == sq }

    fun isLegal(move: Move): Boolean {
        val us = side
        val undo = makeMove(move)
        val legal = !isSquareAttacked(kingSquares[us.ordinal], us.opponent)
        unmakeMove(move, undo)
        return legal
    }

    fun hasLegalMove(): Boolean {
        val pseudo = ArrayList<Move>(48)
        generatePseudoLegal(pseudo)
        val us = side
        val enemy = us.opponent
        for (move in pseudo) {
            val undo = makeMove(move)
            val legal = !isSquareAttacked(kingSquares[us.ordinal], enemy)
            unmakeMove(move, undo)
            if (legal) return true
        }
        return false
    }

    // ---------------------------------------------------------------- perft

    fun perft(depth: Int): Long {
        if (depth <= 0) return 1
        val moves = ArrayList<Move>(48)
        generatePseudoLegal(moves)
        val us = side
        val enemy = us.opponent
        var nodes = 0L
        for (move in moves) {
            val undo = makeMove(move)
            if (!isSquareAttacked(kingSquares[us.ordinal], enemy)) {
                nodes += if (depth == 1) 1L else perft(depth - 1)
            }
            unmakeMove(move, undo)
        }
        return nodes
    }

    fun perftDivide(depth: Int): Map<String, Long> {
        val result = LinkedHashMap<String, Long>()
        val moves = ArrayList<Move>(48)
        generatePseudoLegal(moves)
        val us = side
        val enemy = us.opponent
        for (move in moves) {
            val undo = makeMove(move)
            if (!isSquareAttacked(kingSquares[us.ordinal], enemy)) {
                result[move.uci()] = if (depth <= 1) 1L else perft(depth - 1)
            }
            unmakeMove(move, undo)
        }
        return result
    }

    // ------------------------------------------------------------- FEN I/O

    fun toFen(): String = buildString {
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val pc = board[rank * 8 + file]
                if (pc == 0) {
                    empty++
                } else {
                    if (empty > 0) {
                        append(empty)
                        empty = 0
                    }
                    append(pieceChar(pc))
                }
            }
            if (empty > 0) append(empty)
            if (rank > 0) append('/')
        }
        append(' ').append(if (side == Color.WHITE) 'w' else 'b')
        append(' ')
        if (castling == 0) {
            append('-')
        } else {
            if (castling and Castle.WHITE_KING != 0) append('K')
            if (castling and Castle.WHITE_QUEEN != 0) append('Q')
            if (castling and Castle.BLACK_KING != 0) append('k')
            if (castling and Castle.BLACK_QUEEN != 0) append('q')
        }
        append(' ').append(if (epSquare >= 0) squareName(epSquare) else "-")
        append(' ').append(halfmoveClock)
        append(' ').append(fullmoveNumber)
    }

    /** FEN without move counters: identifies a position for repetition rules. */
    fun positionKey(): String = toFen().split(' ').take(4).joinToString(" ")

    fun copy(): Position {
        val p = Position()
        board.copyInto(p.board)
        p.side = side
        p.castling = castling
        p.epSquare = epSquare
        p.halfmoveClock = halfmoveClock
        p.fullmoveNumber = fullmoveNumber
        p.kingSquares[0] = kingSquares[0]
        p.kingSquares[1] = kingSquares[1]
        return p
    }

    /** Material balance in centipawns, positive favours white. */
    fun materialBalance(): Int {
        var score = 0
        for (pc in board) {
            if (pc == 0) continue
            val v = P.type(pc).value
            score += if (P.color(pc) == Color.WHITE) v else -v
        }
        return score
    }

    fun pieceCount(color: Color, type: PieceType): Int {
        val code = P.code(color, type)
        return board.count { it == code }
    }

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        internal val PROMOTION_ORDER = arrayOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)

        fun start(): Position = fromFen(START_FEN)

        fun pieceChar(code: Int): Char {
            val type = P.type(code).letter
            return if (P.color(code) == Color.WHITE) type else type.lowercaseChar()
        }

        fun pieceCode(ch: Char): Int {
            val color = if (ch.isUpperCase()) Color.WHITE else Color.BLACK
            val type = when (ch.uppercaseChar()) {
                'P' -> PieceType.PAWN
                'N' -> PieceType.KNIGHT
                'B' -> PieceType.BISHOP
                'R' -> PieceType.ROOK
                'Q' -> PieceType.QUEEN
                'K' -> PieceType.KING
                else -> error("Bad piece char: $ch")
            }
            return P.code(color, type)
        }

        fun fromFen(fen: String): Position {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.size >= 4) { "Invalid FEN: $fen" }
            val pos = Position()

            var sq = 56
            for (ch in parts[0]) {
                when {
                    ch == '/' -> sq -= 16
                    ch.isDigit() -> sq += ch - '0'
                    else -> {
                        require(sq in 0..63) { "Invalid FEN board: $fen" }
                        pos.board[sq] = pieceCode(ch)
                        sq++
                    }
                }
            }

            pos.side = Color.fromChar(parts[1][0])

            pos.castling = 0
            if (parts[2] != "-") {
                for (c in parts[2]) {
                    pos.castling = pos.castling or when (c) {
                        'K' -> Castle.WHITE_KING
                        'Q' -> Castle.WHITE_QUEEN
                        'k' -> Castle.BLACK_KING
                        'q' -> Castle.BLACK_QUEEN
                        else -> 0
                    }
                }
            }

            pos.epSquare = if (parts[3] != "-") parseSquare(parts[3]) else -1
            pos.halfmoveClock = parts.getOrNull(4)?.toIntOrNull() ?: 0
            pos.fullmoveNumber = parts.getOrNull(5)?.toIntOrNull() ?: 1
            pos.refreshKingSquares()
            return pos
        }
    }

    fun refreshKingSquares() {
        kingSquares[0] = board.indexOfFirst { it == P.WK }
        kingSquares[1] = board.indexOfFirst { it == P.BK }
    }
}
