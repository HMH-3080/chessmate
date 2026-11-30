package chess.engine

enum class MoveFlag {
    NORMAL,
    DOUBLE_PUSH,
    EN_PASSANT,
    CASTLE,
}

/**
 * A chess move. [captured] holds the piece code of the captured piece (0 if none); for an
 * en-passant capture it is the pawn that is removed from behind the destination square.
 */
data class Move(
    val from: Int,
    val to: Int,
    val promotion: PieceType? = null,
    val flag: MoveFlag = MoveFlag.NORMAL,
    val captured: Int = 0,
) {
    val isCapture: Boolean get() = captured != 0
    val isCastle: Boolean get() = flag == MoveFlag.CASTLE
    val isEnPassant: Boolean get() = flag == MoveFlag.EN_PASSANT
    val isDoublePush: Boolean get() = flag == MoveFlag.DOUBLE_PUSH

    /** Long algebraic notation, e.g. "e2e4" or "e7e8q". */
    fun uci(): String = buildString {
        append(squareName(from))
        append(squareName(to))
        promotion?.let { append(it.letter.lowercaseChar()) }
    }

    /** True when this move is the same chess move as [other] (ignoring captured-piece bookkeeping). */
    fun sameAs(other: Move): Boolean =
        from == other.from && to == other.to && promotion == other.promotion

    override fun toString(): String = uci()
}
