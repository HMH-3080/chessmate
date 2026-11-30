package chess.engine

import chess.game.DrawReason
import chess.game.Game
import chess.game.GameStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RulesTest {

    private fun Game.playUci(uci: String): Boolean {
        val move = legalMoves().firstOrNull { it.uci() == uci } ?: return false
        return play(move)
    }

    @Test
    fun `castling moves the rook too`() {
        val game = Game("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        assertTrue(game.playUci("e1g1"))
        assertEquals(P.WK, game.position.board[parseSquare("g1")])
        assertEquals(P.WR, game.position.board[parseSquare("f1")])
        assertEquals(0, game.position.board[parseSquare("h1")])
        assertEquals("O-O", game.history.last().san)

        assertTrue(game.playUci("e8c8"))
        assertEquals(P.BK, game.position.board[parseSquare("c8")])
        assertEquals(P.BR, game.position.board[parseSquare("d8")])
        assertEquals("O-O-O", game.history.last().san)
    }

    @Test
    fun `cannot castle through an attacked square`() {
        // The black rook on f8 covers f1, so the king may not pass through it.
        val game = Game("4kr2/8/8/8/8/8/8/R3K2R w KQ - 0 1")
        assertTrue(game.legalMoves().none { it.uci() == "e1g1" })
        // Queenside is still fine.
        assertTrue(game.legalMoves().any { it.uci() == "e1c1" })
    }

    @Test
    fun `castling rights are lost when the rook moves`() {
        val game = Game("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1")
        assertTrue(game.playUci("h1h2"))
        assertTrue(game.playUci("e8e7"))
        assertTrue(game.legalMoves().none { it.uci() == "e1g1" })
        assertTrue(game.legalMoves().any { it.uci() == "e1c1" })
    }

    @Test
    fun `en passant capture removes the pawn behind the target`() {
        val game = Game("rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3")
        assertTrue(game.playUci("e5d6"))
        assertEquals(P.WP, game.position.board[parseSquare("d6")])
        assertEquals(0, game.position.board[parseSquare("d5")])
        assertEquals("exd6", game.history.last().san)
    }

    @Test
    fun `pawn promotes to the chosen piece`() {
        val game = Game("8/P6k/8/8/8/8/8/K7 w - - 0 1")
        val promo = game.legalMoves().first { it.uci() == "a7a8n" }
        assertTrue(game.play(promo))
        assertEquals(P.WN, game.position.board[parseSquare("a8")])
        assertEquals("a8=N", game.history.last().san)
    }

    @Test
    fun `promotion is offered for all four pieces`() {
        val game = Game("8/P6k/8/8/8/8/8/K7 w - - 0 1")
        val promos = game.legalMoves().filter { it.from == parseSquare("a7") }
        assertEquals(
            setOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT),
            promos.map { it.promotion }.toSet(),
        )
    }

    @Test
    fun `fools mate is checkmate`() {
        val game = Game()
        assertTrue(game.playUci("f2f3"))
        assertTrue(game.playUci("e7e5"))
        assertTrue(game.playUci("g2g4"))
        assertTrue(game.playUci("d8h4"))
        val status = assertIs<GameStatus.Checkmate>(game.status)
        assertEquals(Color.BLACK, status.winner)
        assertEquals("Qh4#", game.history.last().san)
    }

    @Test
    fun `stalemate is detected`() {
        val game = Game("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertIs<GameStatus.Stalemate>(game.status)
        assertTrue(game.status.isOver)
    }

    @Test
    fun `threefold repetition ends the game`() {
        val game = Game()
        // Knight shuffle: the start position occurs on plies 0, 4 and 8.
        listOf("g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8").forEach {
            assertTrue(game.playUci(it), "failed to play $it")
        }
        val status = assertIs<GameStatus.Draw>(game.status)
        assertEquals(DrawReason.THREEFOLD, status.reason)
    }

    @Test
    fun `fifty move rule ends the game`() {
        val game = Game("8/8/8/4k3/8/8/8/4K1N1 w - - 99 60")
        assertTrue(game.playUci("g1f3"))
        val status = assertIs<GameStatus.Draw>(game.status)
        assertEquals(DrawReason.FIFTY_MOVE, status.reason)
    }

    @Test
    fun `insufficient material is a draw`() {
        assertIs<GameStatus.Draw>(Game("8/8/8/4k3/8/8/8/4K1B1 w - - 0 1").status)
        assertIs<GameStatus.Draw>(Game("8/8/8/4k3/8/8/8/4K3 w - - 0 1").status)
        // Bishops of opposite sides on the same colour complex: dead position.
        assertIs<GameStatus.Draw>(Game("8/8/8/4k3/8/8/8/2B1K1b1 w - - 0 1").status)
        // A bishop pair is still playable.
        assertFalse(Game("8/8/8/4k3/8/8/8/2B1K1B1 w - - 0 1").status.isOver)
    }

    @Test
    fun `check is reported`() {
        val game = Game()
        assertTrue(game.playUci("e2e4"))
        assertTrue(game.playUci("f7f6"))
        assertTrue(game.playUci("d1h5"))
        val status = assertIs<GameStatus.Check>(game.status)
        assertEquals(Color.BLACK, status.side)
        assertEquals("Qh5+", game.history.last().san)
    }

    @Test
    fun `king may not move onto an attacked square`() {
        val game = Game("4k3/8/8/8/8/8/8/K2R4 b - - 0 1")
        assertTrue(game.legalMoves().none { it.uci() == "e8d8" })
        assertTrue(game.legalMoves().none { it.uci() == "e8d7" })
        assertTrue(game.legalMoves().any { it.uci() == "e8e7" })
    }

    @Test
    fun `pinned piece may not expose its king`() {
        // Black rook e8, white king e1, white knight e2 blocking the file.
        val game = Game("k3r3/8/8/8/8/8/4N3/4K3 w - - 0 1")
        assertTrue(game.legalMoves().none { it.from == parseSquare("e2") })
        assertTrue(game.legalMoves().isNotEmpty())
    }

    @Test
    fun `san notation uses file or rank disambiguation`() {
        val byFile = Game("7k/8/8/8/8/2N1N3/8/4K3 w - - 0 1")
        val c3 = byFile.legalMoves().first { it.uci() == "c3d5" }
        assertEquals("Ncd5", byFile.position.san(c3))

        val byRank = Game("7k/4N3/8/8/8/4N3/8/4K3 w - - 0 1")
        val e3 = byRank.legalMoves().first { it.uci() == "e3d5" }
        assertEquals("N3d5", byRank.position.san(e3))
    }

    @Test
    fun `fen round trip`() {
        for (fen in listOf(
            Position.START_FEN,
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
        )) {
            assertEquals(fen, Position.fromFen(fen).toFen())
        }
    }
}
