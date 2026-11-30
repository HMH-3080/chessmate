package chess.engine

/**
 * Standard Algebraic Notation for [move] in this position (check/mate suffixes included).
 * Must be called with the position as it stands before the move is made.
 */
fun Position.san(move: Move): String {
    val body = if (move.isCastle) {
        if (move.to > move.from) "O-O" else "O-O-O"
    } else {
        val from = board[move.from]
        require(from != 0) { "No piece on ${squareName(move.from)}" }
        val type = P.type(from)
        buildString {
            if (type == PieceType.PAWN) {
                if (move.isCapture) append(fileChar(move.from)).append('x')
                append(squareName(move.to))
                move.promotion?.let { append('=').append(it.letter) }
            } else {
                append(type.letter)
                append(disambiguation(move, type))
                if (move.isCapture) append('x')
                append(squareName(move.to))
            }
        }
    }
    return body + checkSuffix(move)
}

private fun Position.disambiguation(move: Move, type: PieceType): String {
    val others = generateLegalMoves().filter {
        it.to == move.to && it.from != move.from &&
            board[it.from] != 0 && P.type(board[it.from]) == type
    }
    if (others.isEmpty()) return ""

    val sameFile = others.any { (it.from and 7) == (move.from and 7) }
    val sameRank = others.any { (it.from shr 3) == (move.from shr 3) }
    return when {
        !sameFile -> fileChar(move.from).toString()
        !sameRank -> ('1' + (move.from shr 3)).toString()
        else -> squareName(move.from)
    }
}

private fun Position.checkSuffix(move: Move): String {
    val undo = makeMove(move)
    val suffix = when {
        !inCheck(side) -> ""
        generateLegalMoves().isEmpty() -> "#"
        else -> "+"
    }
    unmakeMove(move, undo)
    return suffix
}
