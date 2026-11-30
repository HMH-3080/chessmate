package chess.game

import chess.engine.Color
import chess.engine.Move
import chess.engine.P
import chess.engine.PieceType
import chess.engine.Position
import chess.engine.Undo
import chess.engine.san

enum class DrawReason(val label: String) {
    FIFTY_MOVE("Fifty-move rule"),
    THREEFOLD("Threefold repetition"),
    INSUFFICIENT_MATERIAL("Insufficient material"),
}

sealed interface GameStatus {
    data object InProgress : GameStatus
    data class Check(val side: Color) : GameStatus
    data class Checkmate(val winner: Color) : GameStatus
    data object Stalemate : GameStatus
    data class Draw(val reason: DrawReason) : GameStatus

    val isOver: Boolean
        get() = this is Checkmate || this is Stalemate || this is Draw

    /** Short headline for the UI. */
    val headline: String
        get() = when (this) {
            is Checkmate -> "Checkmate"
            is Draw -> "Draw"
            is Stalemate -> "Stalemate"
            is Check -> "Check"
            InProgress -> "In play"
        }

    /** One-line explanation for the UI. */
    val detail: String
        get() = when (this) {
            is Checkmate -> "${winner.label} wins"
            is Draw -> reason.label
            Stalemate -> "No legal moves — the game is drawn"
            is Check -> "${side.label} king is under attack"
            InProgress -> "No check"
        }
}

data class HistoryEntry(
    val move: Move,
    val san: String,
    val undo: Undo,
    val positionKey: String,
    val fenAfter: String,
    val ply: Int,
)

/**
 * A complete, rule-enforcing game: move list with SAN, repetition bookkeeping and draw rules.
 * The UI layer builds immutable snapshots from it.
 */
class Game(val startFen: String = Position.START_FEN) {

    var position: Position = Position.fromFen(startFen)
        private set

    private val keys = mutableListOf<String>()
    private val entries = mutableListOf<HistoryEntry>()

    val history: List<HistoryEntry> get() = entries

    var status: GameStatus = GameStatus.InProgress
        private set

    init {
        keys += position.positionKey()
        refreshStatus()
    }

    val plyCount: Int get() = entries.size

    fun legalMoves(): MutableList<Move> = position.generateLegalMoves()

    fun legalMovesFrom(sq: Int): List<Move> = position.generateLegalMoves().filter { it.from == sq }

    /** Plays [move] if it is legal. Returns true when the move was applied. */
    fun play(move: Move): Boolean {
        val legal = position.generateLegalMoves()
        val actual = legal.firstOrNull { it.sameAs(move) } ?: return false

        val san = position.san(actual)
        val undo = position.makeMove(actual)
        entries += HistoryEntry(
            move = actual,
            san = san,
            undo = undo,
            positionKey = position.positionKey(),
            fenAfter = position.toFen(),
            ply = entries.size + 1,
        )
        keys += position.positionKey()
        refreshStatus()
        return true
    }

    fun undoLast(): Boolean {
        val last = entries.removeLastOrNull() ?: return false
        position.unmakeMove(last.move, last.undo)
        keys.removeAt(keys.lastIndex)
        refreshStatus()
        return true
    }

    fun reset() {
        position = Position.fromFen(startFen)
        entries.clear()
        keys.clear()
        keys += position.positionKey()
        refreshStatus()
    }

    fun fen(): String = position.toFen()

    /** Pieces captured by white, then by black (for the material tray). */
    fun capturesByWhite(): List<PieceType> = captures(moverBlack = false)

    fun capturesByBlack(): List<PieceType> = captures(moverBlack = true)

    private fun captures(moverBlack: Boolean): List<PieceType> = entries
        .filter { it.move.captured != 0 }
        .filter { (P.color(it.move.captured) == Color.BLACK) == !moverBlack }
        .map { P.type(it.move.captured) }
        .sortedByDescending { it.value }

    private fun refreshStatus() {
        val legal = position.generateLegalMoves()
        val inCheck = position.inCheck(position.side)
        status = when {
            legal.isEmpty() && inCheck -> GameStatus.Checkmate(position.side.opponent)
            legal.isEmpty() -> GameStatus.Stalemate
            position.halfmoveClock >= 100 -> GameStatus.Draw(DrawReason.FIFTY_MOVE)
            repetitionCount() >= 3 -> GameStatus.Draw(DrawReason.THREEFOLD)
            insufficientMaterial() -> GameStatus.Draw(DrawReason.INSUFFICIENT_MATERIAL)
            inCheck -> GameStatus.Check(position.side)
            else -> GameStatus.InProgress
        }
    }

    private fun repetitionCount(): Int {
        val current = position.positionKey()
        var count = 0
        for (i in keys.lastIndex downTo 0) {
            if (keys[i] == current) count++
            if (count >= 3) break
        }
        return count
    }

    private fun insufficientMaterial(): Boolean {
        val pieces = ArrayList<Pair<Int, Int>>(4)
        for (sq in 0..63) {
            val pc = position.board[sq]
            if (pc != 0 && P.type(pc) != PieceType.KING) pieces += sq to pc
        }
        if (pieces.isEmpty()) return true
        if (pieces.size == 1) return P.type(pieces[0].second).isMinor
        if (pieces.size == 2 && pieces.all { P.type(it.second) == PieceType.BISHOP }) {
            if (P.color(pieces[0].second) == P.color(pieces[1].second)) return false
            val c0 = ((pieces[0].first and 7) + (pieces[0].first shr 3)) and 1
            val c1 = ((pieces[1].first and 7) + (pieces[1].first shr 3)) and 1
            return c0 == c1
        }
        return false
    }
}
