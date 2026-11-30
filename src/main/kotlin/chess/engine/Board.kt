package chess.engine

/** Side to move. */
enum class Color {
    WHITE, BLACK;

    val opponent: Color get() = if (this == WHITE) BLACK else WHITE
    val label: String get() = if (this == WHITE) "White" else "Black"

    companion object {
        fun fromChar(c: Char): Color = if (c == 'w' || c == 'W') WHITE else BLACK
    }
}

/**
 * Piece kinds. [glyph] is the solid Unicode chess symbol (U+265A..U+265F): the UI tints the
 * same silhouette for both colours, so both sides share one glyph per piece type.
 */
enum class PieceType(val letter: Char, val value: Int, val glyph: Char) {
    PAWN('P', 100, '\u265F'),
    KNIGHT('N', 320, '\u265E'),
    BISHOP('B', 330, '\u265D'),
    ROOK('R', 500, '\u265C'),
    QUEEN('Q', 900, '\u265B'),
    KING('K', 0, '\u265A');

    val isMinor: Boolean get() = this == KNIGHT || this == BISHOP
}

/**
 * Board squares are 0..63 with a1 = 0, h1 = 7, a8 = 56, h8 = 63.
 * Piece codes: 0 = empty, 1..6 = white pawn..king, 7..12 = black pawn..king.
 */
object P {
    const val EMPTY = 0

    const val WP = 1
    const val WN = 2
    const val WB = 3
    const val WR = 4
    const val WQ = 5
    const val WK = 6

    const val BP = 7
    const val BN = 8
    const val BB = 9
    const val BR = 10
    const val BQ = 11
    const val BK = 12

    fun code(color: Color, type: PieceType): Int = type.ordinal + 1 + if (color == Color.BLACK) 6 else 0

    fun color(code: Int): Color = if (code <= 6) Color.WHITE else Color.BLACK

    fun type(code: Int): PieceType = PieceType.entries[(code - 1) % 6]

    fun ofColor(code: Int, color: Color): Boolean = code != 0 && color(code) == color
}

val Int.squareFile: Int get() = this and 7
val Int.squareRank: Int get() = this shr 3

fun square(file: Int, rank: Int): Int = rank * 8 + file

fun squareName(sq: Int): String =
    if (sq < 0) "-" else "${('a' + (sq and 7))}${('1' + (sq shr 3))}"

fun fileChar(sq: Int): Char = 'a' + (sq and 7)

fun parseSquare(name: String): Int = square(name[0] - 'a', name[1] - '1')

/** Castling-right bits. */
object Castle {
    const val WHITE_KING = 1
    const val WHITE_QUEEN = 2
    const val BLACK_KING = 4
    const val BLACK_QUEEN = 8
    const val ALL = 15
}

internal val KNIGHT_DELTAS = arrayOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
internal val KING_DELTAS = arrayOf(0 to 1, 1 to 1, 1 to 0, 1 to -1, 0 to -1, -1 to -1, -1 to 0, -1 to 1)

/** Ray directions in the order used by [RAYS]: E, W, N, S, NE, SE, NW, SW. */
internal val RAY_DELTAS = arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, 1 to -1, -1 to 1, -1 to -1)

private fun targetTable(deltas: Array<Pair<Int, Int>>): Array<IntArray> = Array(64) { sq ->
    val f = sq and 7
    val r = sq shr 3
    val out = ArrayList<Int>(8)
    for ((df, dr) in deltas) {
        val nf = f + df
        val nr = r + dr
        if (nf in 0..7 && nr in 0..7) out.add(nr * 8 + nf)
    }
    out.toIntArray()
}

val KNIGHT_TARGETS: Array<IntArray> = targetTable(KNIGHT_DELTAS)
val KING_TARGETS: Array<IntArray> = targetTable(KING_DELTAS)

/** RAYS[square][direction] = every square from [square] outward along that direction. */
val RAYS: Array<Array<IntArray>> = Array(64) { sq ->
    val f0 = sq and 7
    val r0 = sq shr 3
    Array(8) { d ->
        val (df, dr) = RAY_DELTAS[d]
        val out = ArrayList<Int>(7)
        var f = f0 + df
        var r = r0 + dr
        while (f in 0..7 && r in 0..7) {
            out.add(r * 8 + f)
            f += df
            r += dr
        }
        out.toIntArray()
    }
}
