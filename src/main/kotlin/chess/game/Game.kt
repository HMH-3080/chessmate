package chess.game

import chess.engine.Color
import chess.engine.Move
import chess.engine.P
import chess.engine.PieceType
import chess.engine.Position
import chess.engine.Undo
import chess.engine.san
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PGN_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.US)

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

    /** The position after [ply] moves (0 = the starting position), rebuilt from the move list. */
    fun positionAt(ply: Int): Position {
        require(ply in 0..entries.size) { "ply $ply out of range 0..${entries.size}" }
        val rebuilt = Position.fromFen(startFen)
        for (index in 0 until ply) rebuilt.makeMove(entries[index].move)
        return rebuilt
    }

    /** Result token for PGN: `1-0`, `0-1`, `1/2-1/2` or `*` while the game is running. */
    fun resultToken(): String = when (val current = status) {
        is GameStatus.Checkmate -> if (current.winner == Color.WHITE) "1-0" else "0-1"
        is GameStatus.Draw, GameStatus.Stalemate -> "1/2-1/2"
        else -> "*"
    }

    /** Portable Game Notation for the moves played so far. */
    fun toPgn(): String = buildString {
        val result = resultToken()
        append("[Event \"Casual game\"]\n")
        append("[Site \"Chessmate\"]\n")
        append("[Date \"${LocalDate.now().format(PGN_DATE)}\"]\n")
        append("[Round \"-\"]\n")
        append("[White \"Player 1\"]\n")
        append("[Black \"Player 2\"]\n")
        append("[Result \"$result\"]\n")
        append('\n')

        var line = StringBuilder()
        entries.forEachIndexed { index, entry ->
            if (index % 2 == 0) line.append(index / 2 + 1).append(". ")
            line.append(entry.san).append(' ')
            if (line.length >= 72) {
                append(line.toString().trimEnd()).append('\n')
                line = StringBuilder()
            }
        }
        line.append(result)
        append(line.toString().trimEnd()).append('\n')
    }

    /** Pieces captured by white, then by black (for the material tray). */
    fun capturesByWhite(upTo: Int = entries.size): List<PieceType> = captures(moverBlack = false, upTo = upTo)

    fun capturesByBlack(upTo: Int = entries.size): List<PieceType> = captures(moverBlack = true, upTo = upTo)

    private fun captures(moverBlack: Boolean, upTo: Int): List<PieceType> = entries
        .subList(0, upTo.coerceIn(0, entries.size))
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
