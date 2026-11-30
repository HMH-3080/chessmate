package chess.engine

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Perft counts every leaf node of the legal move tree to a given depth. The published
 * node counts for these positions are the standard correctness check for a move generator.
 */
class PerftTest {

    private fun perft(fen: String, depth: Int): Long = Position.fromFen(fen).perft(depth)

    @Test
    fun `start position`() {
        assertEquals(20L, perft(Position.START_FEN, 1))
        assertEquals(400L, perft(Position.START_FEN, 2))
        assertEquals(8_902L, perft(Position.START_FEN, 3))
        assertEquals(197_281L, perft(Position.START_FEN, 4))
        assertEquals(4_865_609L, perft(Position.START_FEN, 5))
    }

    /** "Kiwipete" — castling, pins and en-passant rich middlegame. */
    @Test
    fun `kiwipete`() {
        val fen = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        assertEquals(48L, perft(fen, 1))
        assertEquals(2_039L, perft(fen, 2))
        assertEquals(97_862L, perft(fen, 3))
    }

    /** Position 3 from the Chess Programming Wiki: en passant and promotion edge cases. */
    @Test
    fun `position 3`() {
        val fen = "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"
        assertEquals(14L, perft(fen, 1))
        assertEquals(191L, perft(fen, 2))
        assertEquals(2_812L, perft(fen, 3))
        assertEquals(43_238L, perft(fen, 4))
    }

    /** Position 4: promotions and checks. */
    @Test
    fun `position 4`() {
        val fen = "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"
        assertEquals(6L, perft(fen, 1))
        assertEquals(264L, perft(fen, 2))
        assertEquals(9_467L, perft(fen, 3))
    }

    /** Position 5: knight/pawn endgame with many promotions. */
    @Test
    fun `position 5`() {
        val fen = "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"
        assertEquals(44L, perft(fen, 1))
        assertEquals(1_486L, perft(fen, 2))
        assertEquals(62_379L, perft(fen, 3))
    }

    /** Position 6 from the wiki: deep castling/rook cases. */
    @Test
    fun `position 6`() {
        val fen = "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10"
        assertEquals(46L, perft(fen, 1))
        assertEquals(2_079L, perft(fen, 2))
        assertEquals(89_890L, perft(fen, 3))
    }
}
