package chess.ai

import chess.engine.Color
import chess.engine.Move
import chess.engine.P
import chess.engine.PieceType
import chess.engine.Position
import java.util.Random

/**
 * A small but respectable alpha-beta engine: iterative deepening, a transposition table,
 * killer/history move ordering, quiescence search and a positional evaluation.
 *
 * It is deliberately self-contained — no opening book, no endgame tables — so it is easy to
 * follow and cannot drift out of sync with the rules engine.
 */
object Engine {

    enum class Difficulty(val label: String, val timeMs: Long, val maxDepth: Int) {
        EASY("Easy", 250, 3),
        NORMAL("Normal", 900, 4),
        STRONG("Strong", 2200, 6),
    }

    private const val MATE = 100_000
    private const val MATE_BOUND = MATE - 1_000
    private const val INF = 1_000_000

    private const val FLAG_EXACT = 1
    private const val FLAG_LOWER = 2
    private const val FLAG_UPPER = 3

    /** Best move for the side to move at the given strength, or null if the game is over. */
    fun bestMove(root: Position, difficulty: Difficulty): Move? =
        bestMove(root, difficulty.timeMs, difficulty.maxDepth)

    fun bestMove(root: Position, timeMs: Long = 900, maxDepth: Int = 4): Move? {
        val pos = root.copy()
        if (pos.generateLegalMoves().isEmpty()) return null

        val searcher = Searcher(pos, System.nanoTime() + timeMs * 1_000_000)
        var best: Move? = null
        var previous: Move? = null
        for (depth in 1..maxDepth) {
            val result = searcher.searchRoot(depth, previous) ?: break
            best = result
            previous = result
            if (searcher.outOfTime) break
        }
        return best
    }

    // ------------------------------------------------------------ evaluation tables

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

    /** Bonus for a passed pawn by the rank it stands on, from the pawn's own perspective. */
    private val PASSED_BONUS = intArrayOf(0, 8, 18, 32, 55, 95, 140, 0)

    private const val BISHOP_PAIR = 28
    private const val DOUBLED_PAWN = 14
    private const val ISOLATED_PAWN = 12
    private const val ROOK_OPEN_FILE = 18
    private const val ROOK_SEMI_OPEN_FILE = 9

    private fun pstValue(type: PieceType, square: Int, white: Boolean): Int {
        val table = PST[type.ordinal]
        return table[if (white) square xor 56 else square]
    }

    // ------------------------------------------------------------ zobrist hashing

    private object Zobrist {
        private val random = Random(0x5EED_CAFE)

        val piece = Array(13) { LongArray(64) { random.nextLong() } }
        val castling = LongArray(16) { random.nextLong() }
        val enPassantFile = LongArray(8) { random.nextLong() }
        val sideToMove = random.nextLong()

        fun hash(position: Position): Long {
            var key = 0L
            val board = position.board
            for (square in 0..63) {
                val code = board[square]
                if (code != 0) key = key xor piece[code][square]
            }
            key = key xor castling[position.castling and 15]
            if (position.epSquare >= 0) key = key xor enPassantFile[position.epSquare and 7]
            if (position.side == Color.BLACK) key = key xor sideToMove
            return key
        }
    }

    /** Fixed-size transposition table; entries are replaced unconditionally (always-replace). */
    private class TranspositionTable(bits: Int = 17) {
        private val mask = (1 shl bits) - 1
        val keys = LongArray(mask + 1)
        val depths = ByteArray(mask + 1)
        val scores = IntArray(mask + 1)
        val flags = ByteArray(mask + 1)
        val moves = arrayOfNulls<Move>(mask + 1)

        fun index(key: Long): Int = (key xor (key ushr 32)).toInt() and mask
    }

    private class Searcher(private val pos: Position, private val deadline: Long) {

        var outOfTime = false
            private set

        private var nodes = 0L
        private val table = TranspositionTable()
        private val killers = Array(64) { arrayOfNulls<Move>(2) }
        private val history = IntArray(64 * 64)

        // Reused by evaluate() to avoid allocating per node.
        private val pawnsWhite = IntArray(8)
        private val pawnsBlack = IntArray(8)
        private val lowestBlackPawn = IntArray(8)
        private val highestWhitePawn = IntArray(8)

        fun searchRoot(depth: Int, previousBest: Move?): Move? {
            val moves = pos.generateLegalMoves()
            if (moves.isEmpty()) return null
            orderMoves(moves, previousBest, 0)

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
            // Pick randomly among equally good moves so repeated games differ.
            return if (bestMoves.size > 1 && bestScore < MATE_BOUND) bestMoves.random() else bestMove
        }

        private fun negamax(depth: Int, alpha0: Int, beta: Int, ply: Int): Int {
            if ((nodes++ and 1023L) == 0L && System.nanoTime() > deadline) {
                outOfTime = true
                return 0
            }
            if (outOfTime) return 0

            val key = Zobrist.hash(pos)
            val slot = table.index(key)
            var alpha = alpha0
            var tableMove: Move? = null

            if (table.keys[slot] == key) {
                tableMove = table.moves[slot]
                val cachedDepth = table.depths[slot].toInt()
                val cachedScore = table.scores[slot]
                if (cachedDepth >= depth) {
                    when (table.flags[slot].toInt()) {
                        FLAG_EXACT -> return cachedScore
                        FLAG_LOWER -> if (cachedScore >= beta) return cachedScore
                        FLAG_UPPER -> if (cachedScore <= alpha) return cachedScore
                    }
                }
            }

            val moves = pos.generateLegalMoves()
            if (moves.isEmpty()) return if (pos.inCheck(pos.side)) -MATE + ply else 0
            if (depth <= 0) return quiesce(alpha, beta, ply)

            val alphaStart = alpha
            orderMoves(moves, tableMove, ply)

            var best = -INF
            var bestMove: Move? = null

            for (move in moves) {
                val undo = pos.makeMove(move)
                val score = -negamax(depth - 1, -beta, -alpha, ply + 1)
                pos.unmakeMove(move, undo)
                if (outOfTime) return 0

                if (score > best) {
                    best = score
                    bestMove = move
                }
                if (score > alpha) alpha = score
                if (alpha >= beta) {
                    if (!move.isCapture) {
                        recordKiller(ply, move)
                        history[move.from * 64 + move.to] += depth * depth
                    }
                    break
                }
            }

            store(key, slot, depth, best, alphaStart, beta, bestMove)
            return best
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
            orderMoves(captures, null, ply)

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

        // ---------------------------------------------------------------- ordering

        private fun recordKiller(ply: Int, move: Move) {
            val slot = killers[ply]
            if (slot[0]?.sameAs(move) == true) return
            slot[1] = slot[0]
            slot[0] = move
        }

        private fun orderMoves(moves: MutableList<Move>, tableMove: Move?, ply: Int) {
            val killer1 = killers[ply][0]
            val killer2 = killers[ply][1]
            moves.sortByDescending { move ->
                when {
                    tableMove != null && move.sameAs(tableMove) -> 1_000_000
                    move.captured != 0 ->
                        100_000 + P.type(move.captured).value * 10 - P.type(pos.board[move.from]).value
                    move.promotion != null -> 90_000 + move.promotion.value
                    (killer1 != null && move.sameAs(killer1)) || (killer2 != null && move.sameAs(killer2)) -> 80_000
                    else -> history[move.from * 64 + move.to]
                }
            }
        }

        private fun store(
            key: Long,
            slot: Int,
            depth: Int,
            score: Int,
            alphaStart: Int,
            beta: Int,
            bestMove: Move?,
        ) {
            // Mate scores depend on the path, so they are left out of the table.
            if (score > MATE_BOUND || score < -MATE_BOUND) return
            val flag = when {
                score <= alphaStart -> FLAG_UPPER
                score >= beta -> FLAG_LOWER
                else -> FLAG_EXACT
            }
            table.keys[slot] = key
            table.depths[slot] = depth.toByte()
            table.scores[slot] = score
            table.flags[slot] = flag.toByte()
            table.moves[slot] = bestMove
        }

        // -------------------------------------------------------------- evaluation

        private fun evaluate(): Int {
            java.util.Arrays.fill(pawnsWhite, 0)
            java.util.Arrays.fill(pawnsBlack, 0)
            java.util.Arrays.fill(lowestBlackPawn, 8)
            java.util.Arrays.fill(highestWhitePawn, -1)

            var score = 0
            var whiteBishops = 0
            var blackBishops = 0

            for (square in 0..63) {
                val code = pos.board[square]
                if (code == 0) continue
                val type = P.type(code)
                val white = P.color(code) == Color.WHITE
                val file = square and 7
                val rank = square shr 3

                when (type) {
                    PieceType.PAWN -> {
                        if (white) {
                            pawnsWhite[file]++
                            if (rank > highestWhitePawn[file]) highestWhitePawn[file] = rank
                        } else {
                            pawnsBlack[file]++
                            if (rank < lowestBlackPawn[file]) lowestBlackPawn[file] = rank
                        }
                    }
                    PieceType.BISHOP -> if (white) whiteBishops++ else blackBishops++
                    else -> Unit
                }

                val value = type.value + pstValue(type, square, white)
                score += if (white) value else -value
            }

            if (whiteBishops >= 2) score += BISHOP_PAIR
            if (blackBishops >= 2) score -= BISHOP_PAIR

            for (file in 0..7) {
                val white = pawnsWhite[file]
                val black = pawnsBlack[file]
                if (white > 1) score -= DOUBLED_PAWN * (white - 1)
                if (black > 1) score += DOUBLED_PAWN * (black - 1)

                val whiteIsolated = white > 0 &&
                    (file == 0 || pawnsWhite[file - 1] == 0) &&
                    (file == 7 || pawnsWhite[file + 1] == 0)
                val blackIsolated = black > 0 &&
                    (file == 0 || pawnsBlack[file - 1] == 0) &&
                    (file == 7 || pawnsBlack[file + 1] == 0)
                if (whiteIsolated) score -= ISOLATED_PAWN * white
                if (blackIsolated) score += ISOLATED_PAWN * black
            }

            for (square in 0..63) {
                val code = pos.board[square]
                if (code == 0) continue
                val type = P.type(code)
                val white = P.color(code) == Color.WHITE
                val file = square and 7
                val rank = square shr 3

                if (type == PieceType.ROOK) {
                    val ownPawnsOnFile = if (white) pawnsWhite[file] else pawnsBlack[file]
                    val enemyPawnsOnFile = if (white) pawnsBlack[file] else pawnsWhite[file]
                    val bonus = when {
                        ownPawnsOnFile == 0 && enemyPawnsOnFile == 0 -> ROOK_OPEN_FILE
                        ownPawnsOnFile == 0 -> ROOK_SEMI_OPEN_FILE
                        else -> 0
                    }
                    score += if (white) bonus else -bonus
                    continue
                }

                if (type != PieceType.PAWN) continue

                val passed = if (white) {
                    var free = true
                    for (g in maxOf(0, file - 1)..minOf(7, file + 1)) {
                        if (lowestBlackPawn[g] <= rank) {
                            free = false
                            break
                        }
                    }
                    free
                } else {
                    var free = true
                    for (g in maxOf(0, file - 1)..minOf(7, file + 1)) {
                        if (highestWhitePawn[g] >= rank) {
                            free = false
                            break
                        }
                    }
                    free
                }

                if (passed) {
                    val relativeRank = if (white) rank else 7 - rank
                    val bonus = PASSED_BONUS[relativeRank]
                    score += if (white) bonus else -bonus
                }
            }

            return if (pos.side == Color.WHITE) score else -score
        }
    }
}
