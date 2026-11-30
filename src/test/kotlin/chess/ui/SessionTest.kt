package chess.ui

import chess.ai.Engine
import chess.engine.Color
import chess.engine.PieceType
import chess.engine.parseSquare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Drives [ChessSession] the way the UI does (square taps) without opening a window. */
class SessionTest {

    private fun ChessSession.tap(name: String) = tapSquare(parseSquare(name))

    private fun ChessSession.play(from: String, to: String) {
        tap(from)
        tap(to)
    }

    @Test
    fun `tapping own piece then target plays the move`() {
        val session = ChessSession()
        session.play("e2", "e4")
        assertEquals(1, session.ui.ply)
        assertEquals(0, session.ui.cells[parseSquare("e2")])
        assertEquals(chess.engine.P.WP, session.ui.cells[parseSquare("e4")])
        assertEquals(Color.BLACK, session.ui.side)
        assertEquals("e4", session.ui.rows.single().white)
    }

    @Test
    fun `selecting a piece exposes its legal targets`() {
        val session = ChessSession()
        session.tap("e2")
        assertEquals(parseSquare("e2"), session.ui.selected)
        assertEquals(
            setOf(parseSquare("e3"), parseSquare("e4")),
            session.ui.targetSquares,
        )
        // Tapping an empty square that is not a target clears the selection.
        session.tap("d5")
        assertEquals(-1, session.ui.selected)
        assertTrue(session.ui.targetSquares.isEmpty())
    }

    @Test
    fun `promotion waits for a choice and then applies it`() {
        val session = ChessSession("8/P6k/8/8/8/8/8/K7 w - - 0 1")
        session.play("a7", "a8")
        assertNotNull(session.ui.promotion, "promotion picker should be open")
        assertEquals(0, session.ui.ply, "no move may be played before the choice")

        session.choosePromotion(PieceType.KNIGHT)
        assertEquals(1, session.ui.ply)
        assertEquals(chess.engine.P.WN, session.ui.cells[parseSquare("a8")])
        assertEquals("a8=N", session.ui.rows.single().white)
    }

    @Test
    fun `dismissing the promotion picker keeps the pawn in place`() {
        val session = ChessSession("8/P6k/8/8/8/8/8/K7 w - - 0 1")
        session.play("a7", "a8")
        session.dismissPromotion()
        assertEquals(0, session.ui.ply)
        assertEquals(chess.engine.P.WP, session.ui.cells[parseSquare("a7")])
        assertTrue(session.ui.targetSquares.isEmpty())
    }

    @Test
    fun `human cannot move while the computer is to move`() {
        val session = ChessSession()
        session.setMode(PlayMode.VS_COMPUTER_BLACK)
        session.play("e2", "e4")
        assertTrue(session.computerToMove)
        session.play("e7", "e5")
        assertEquals(1, session.ui.ply, "input must be ignored during the computer's turn")
    }

    @Test
    fun `computer reply returns the turn to the human`() {
        val session = ChessSession()
        session.setMode(PlayMode.VS_COMPUTER_BLACK)
        session.play("e2", "e4")
        assertTrue(session.computerToMove)

        val reply = assertNotNull(Engine.bestMove(session.currentPosition(), timeMs = 500))
        session.applyComputerMove(reply)

        assertEquals(2, session.ui.ply)
        assertEquals(Color.WHITE, session.ui.side)
        assertFalse(session.computerToMove)
        assertFalse(session.ui.thinking)
    }

    @Test
    fun `undo rewinds both sides against the computer`() {
        val session = ChessSession()
        session.setMode(PlayMode.VS_COMPUTER_BLACK)
        session.play("e2", "e4")
        val reply = assertNotNull(Engine.bestMove(session.currentPosition(), timeMs = 500))
        session.applyComputerMove(reply)
        assertEquals(2, session.ui.ply)

        session.undo()
        assertEquals(0, session.ui.ply, "undo should step back over the computer's reply too")
        assertEquals(Color.WHITE, session.ui.side)
        assertEquals(-1, session.ui.lastTo)
    }

    @Test
    fun `new game resets the board and the move list`() {
        val session = ChessSession()
        session.play("e2", "e4")
        session.play("e7", "e5")
        session.newGame()
        assertEquals(0, session.ui.ply)
        assertTrue(session.ui.rows.isEmpty())
        assertTrue(session.ui.capturedByWhite.isEmpty())
        assertEquals(chess.engine.P.WP, session.ui.cells[parseSquare("e2")])
    }

    @Test
    fun `mode switch flips the board for the black player`() {
        val session = ChessSession()
        session.setMode(PlayMode.VS_COMPUTER_WHITE)
        assertTrue(session.ui.flipped)
        assertEquals(Color.BLACK, session.ui.humanSide)

        session.setMode(PlayMode.VS_COMPUTER_BLACK)
        assertFalse(session.ui.flipped)
        assertEquals(Color.WHITE, session.ui.humanSide)
    }

    @Test
    fun `captured material is tracked per side`() {
        val session = ChessSession()
        // 1. e4 d5 2. exd5
        session.play("e2", "e4")
        session.play("d7", "d5")
        session.play("e4", "d5")

        assertEquals(listOf(PieceType.PAWN), session.ui.capturedByWhite)
        assertTrue(session.ui.capturedByBlack.isEmpty())
        assertEquals(100, session.ui.materialDiff)
    }
}
