package chess.ai

import chess.engine.Color
import chess.engine.Move
import chess.engine.P
import chess.engine.PieceType
import chess.engine.Position

/**
 * Deliberately small alpha-beta searcher: enough to give a human a reasonable game without
 * pulling in an external engine. Runs on a background dispatcher with a hard time budget.
 */
object Engine {

    private const val MATE = 100_000
    private const val INF = 1_000_000

    private val PAWN_PST = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
        5, 5, 10, 25, 25, 10, 5, 5,
        0, 0, 0, 20, 20, 0, 0, 0,
        5, -5, -10, 0, 0, -10, -5, 5,
        5, 10, 10, -20, -20, 10, 10, 5,
        0, 0, 0, 0, 0, 0, 0, 0,
    )

    private val KNIGHT_PST = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50,
        -40, -20, 0, 0, 0, 0, -20, -40,
        -30, 0, 10, 15, 15, 10, 0, -30,
        -30, 5, 15, 20, 20, 15, 5, -30,
        -30, 0, 15, 20, 20, 15, 0, -30,
        -30, 5, 10, 15, 15, 10, 5, -30,
        -40, -20, 0, 5, 5, 0, -20, -40,
        -50, -40, -30, -30, -30, -30, -40, -50,
    )

    private val BISHOP_PST = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 10, 10, 5, 0, -10,
        -10, 5, 5, 10, 10, 5, 5, -10,
        -10, 0, 10, 10, 10, 10, 0, -10,
        -10, 10, 10, 10, 10, 10, 10, -10,
        -10, 5, 0, 0, 0, 0, 5, -10,
        -20, -10, -10, -10, -10, -10, -10, -20,
    )

    private val ROOK_PST = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        5, 10, 10, 10, 10, 10, 10, 5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        0, 0, 0, 5, 5, 0, 0, 0,
    )

    private val QUEEN_PST = intArrayOf(
        -20, -10, -10, -5, -5, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 5, 5, 5, 0, -10,
        -5, 0, 5, 5, 5, 5, 0, -5,
        0, 0, 5, 5, 5, 5, 0, -5,
        -10, 5, 5, 5, 5, 5, 0, -10,
        -10, 0, 5, 0, 0, 0, 0, -10,
        -20, -10, -10, -5, -5, -10, -10, -20,
    )

    private val KING_PST = intArrayOf(
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -20, -30, -30, -40, -40, -30, -30, -20,
        -10, -20, -20, -20, -20, -20, -20, -10,
        20, 20, 0, 0, 0, 0, 20, 20,
        20, 30, 10, 0, 0, 10, 30, 20,
    )

    private val PST: Array<IntArray> = arrayOf(PAWN_PST, KNIGHT_PST, BISHOP_PST, ROOK_PST, QUEEN_PST, KING_PST)

    /** Best move for the side to move, or null when the position is already finished. */
    fun bestMove(root: Position, timeMs: Long = 1200, maxDepth: Int = 4): Move? {
        val pos = root.copy()
        if (pos.generateLegalMoves().isEmpty()) return null

        val searcher = Searcher(pos, System.nanoTime() + timeMs * 1_000_000)
        var best: Move? = null
        for (depth in 1..maxDepth) {
            val result = searcher.searchRoot(depth) ?: break
            best = result
            if (searcher.outOfTime) break
        }
        return best
    }

    private fun pstValue(type: PieceType, sq: Int, white: Boolean): Int {
        val table = PST[type.ordinal]
        return table[if (white) sq xor 56 else sq]
    }

    private class Searcher(private val pos: Position, private val deadline: Long) {
        var outOfTime = false
            private set

        private var nodes = 0L

        fun searchRoot(depth: Int): Move? {
            val moves = pos.generateLegalMoves()
            if (moves.isEmpty()) return null
            orderMoves(moves)

            var bestMove: Move? = null
            val bestMoves = ArrayList<Move>(4)
            var bestScore = -INF
            var alpha = -INF

            for (move in moves) {
                val undo = pos.makeMove(move)
                val score = -negamax(depth - 1, -INF, -alpha, 1)
                pos.unmakeMove(move, undo)
                if (outOfTime) return null

                if (score > bestScore) {
                    bestScore = score
                    bestMoves.clear()
                    bestMoves += move
                    bestMove = move
                } else if (score == bestScore) {
                    bestMoves += move
                }
                if (score > alpha) alpha = score
            }
            // Vary play between equally good moves so repeated games are not identical.
            return if (bestMoves.size > 1 && bestScore < MATE / 2) bestMoves.random() else bestMove
        }

        private fun negamax(depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
            if ((nodes++ and 1023L) == 0L && System.nanoTime() > deadline) {
                outOfTime = true
                return 0
            }
            if (outOfTime) return 0

            val moves = pos.generateLegalMoves()
            if (moves.isEmpty()) {
                return if (pos.inCheck(pos.side)) -MATE + ply else 0
            }
            if (depth <= 0) return quiesce(alpha0, beta, ply)

            var alpha = alpha0
            orderMoves(moves)
            for (move in moves) {
                val undo = pos.makeMove(move)
                val score = -negamax(depth - 1, -beta, -alpha, ply + 1)
                pos.unmakeMove(move, undo)
                if (outOfTime) return 0
                if (score >= beta) return beta
                if (score > alpha) alpha = score
            }
            return alpha
        }

        private fun quiesce(alpha0: Int, beta: Int, ply: Int): Int {
            if ((nodes++ and 1023L) == 0L && System.nanoTime() > deadline) {
                outOfTime = true
                return 0
            }
            if (outOfTime) return 0

            var alpha = alpha0
            val standPat = evaluate()
            if (standPat >= beta) return beta
            if (standPat > alpha) alpha = standPat
            if (ply > 24) return alpha

            val captures = pos.generateLegalMoves()
                .filter { it.isCapture || it.promotion != null }
                .toMutableList()
            orderMoves(captures)
            for (move in captures) {
                val undo = pos.makeMove(move)
                val score = -quiesce(-beta, -alpha, ply + 1)
                pos.unmakeMove(move, undo)
                if (outOfTime) return 0
                if (score >= beta) return beta
                if (score > alpha) alpha = score
            }
            return alpha
        }

        private fun evaluate(): Int {
            var score = 0
            for (sq in 0..63) {
                val pc = pos.board[sq]
                if (pc == 0) continue
                val type = P.type(pc)
                val white = P.color(pc) == Color.WHITE
                val value = type.value + pstValue(type, sq, white)
                score += if (white) value else -value
            }
            return if (pos.side == Color.WHITE) score else -score
        }

        private fun orderMoves(moves: MutableList<Move>) {
            moves.sortByDescending { moveScore(it) }
        }

        private fun moveScore(move: Move): Int {
            var score = 0
            if (move.captured != 0) {
                val victim = P.type(move.captured).value
                val attacker = P.type(pos.board[move.from]).value.coerceAtLeast(1)
                score += 10_000 + victim * 10 - attacker
            }
            move.promotion?.let { score += it.value }
            return score
        }
    }
}
