package chess.ui

import chess.ai.Engine
import chess.engine.Color
import chess.engine.P
import chess.engine.Position
import chess.engine.parseSquare
import chess.game.Game
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Review mode, settings, hints and export — the features added on top of plain play. */
class SessionFeaturesTest {

    private fun ChessSession.tap(name: String) = tapSquare(parseSquare(name))

    private fun ChessSession.play(from: String, to: String) {
        tap(from)
        tap(to)
    }

    @Test
    fun `review shows an earlier position and blocks input`() {
        val session = ChessSession()
        session.play("e2", "e4")
        session.play("e7", "e5")
        session.play("g1", "f3")

        session.reviewTo(1)
        assertTrue(session.ui.reviewing)
        assertEquals(1, session.ui.reviewPly)
        assertEquals(P.WP, session.ui.cells[parseSquare("e4")])
        assertEquals(0, session.ui.cells[parseSquare("e5")], "the e5 pawn has not moved yet")
        assertEquals(Color.BLACK, session.ui.side)

        // The board must be read-only while reviewing.
        session.tap("e7")
        session.tap("e6")
        assertEquals(3, session.ui.ply)
        assertEquals(1, session.ui.reviewPly)
    }

    @Test
    fun `stepping walks forwards and backwards through the game`() {
        val session = ChessSession()
        session.play("e2", "e4")
        session.play("e7", "e5")

        session.stepBack()
        assertEquals(1, session.ui.reviewPly)
        session.stepBack()
        assertEquals(0, session.ui.reviewPly)
        session.stepBack()
        assertEquals(0, session.ui.reviewPly, "cannot step before the start")

        session.stepForward()
        assertEquals(1, session.ui.reviewPly)
        session.stepForward()
        assertFalse(session.ui.reviewing, "stepping past the last move returns to the live game")
        session.stepForward()
        assertFalse(session.ui.reviewing)
    }

    @Test
    fun `reviewing clears the selection and any hint`() {
        val session = ChessSession()
        session.play("e2", "e4")
        session.tap("e7")
        assertTrue(session.ui.targetSquares.isNotEmpty())

        session.reviewTo(0)
        assertEquals(-1, session.ui.selected)
        assertTrue(session.ui.targetSquares.isEmpty())
        assertNull(session.ui.hint)
    }

    @Test
    fun `positionAt rebuilds every position in the game`() {
        val game = Game()
        listOf("e2e4", "e7e5", "g1f3", "b8c6").forEach { uci ->
            assertTrue(game.play(game.legalMoves().first { it.uci() == uci }))
        }
        assertEquals(Position.START_FEN, game.positionAt(0).toFen())
        for (ply in 1..4) {
            assertEquals(game.history[ply - 1].fenAfter, game.positionAt(ply).toFen(), "ply $ply")
        }
    }

    @Test
    fun `pgn export lists the moves and the result`() {
        val game = Game()
        listOf("e2e4", "e7e5", "g1f3").forEach { uci ->
            game.play(game.legalMoves().first { it.uci() == uci })
        }
        val pgn = game.toPgn()
        assertTrue(pgn.startsWith("[Event "), pgn)
        assertTrue(pgn.contains("1. e4 e5"), pgn)
        assertTrue(pgn.contains("2. Nf3"), pgn)
        assertEquals("*", game.resultToken())
        assertTrue(pgn.trimEnd().endsWith("*"), pgn)
    }

    @Test
    fun `pgn export records the winner`() {
        val game = Game()
        listOf("f2f3", "e7e5", "g2g4", "d8h4").forEach { uci ->
            game.play(game.legalMoves().first { it.uci() == uci })
        }
        assertEquals("0-1", game.resultToken())
        val pgn = game.toPgn()
        assertTrue(pgn.contains("[Result \"0-1\"]"), pgn)
        assertTrue(pgn.contains("1. f3 e5 2. g4 Qh4#"), pgn)
    }

    @Test
    fun `settings flow into the ui snapshot`() {
        val session = ChessSession()
        assertTrue(session.ui.settings.moveHints)
        assertEquals(BoardTheme.SAGE, session.ui.settings.theme)

        session.updateSettings {
            it.copy(
                moveHints = false,
                coordinates = false,
                theme = BoardTheme.WALNUT,
                difficulty = Engine.Difficulty.EASY,
            )
        }

        assertFalse(session.ui.settings.moveHints)
        assertFalse(session.ui.settings.coordinates)
        assertEquals(BoardTheme.WALNUT, session.ui.settings.theme)
        assertEquals(Engine.Difficulty.EASY, session.difficulty)
    }

    @Test
    fun `hint request produces a legal move and is cleared by playing`() {
        val session = ChessSession()
        session.requestHint()
        assertTrue(session.ui.hintLoading)

        val suggestion = assertNotNull(Engine.bestMove(session.currentPosition(), timeMs = 400))
        session.showHint(suggestion)
        assertFalse(session.ui.hintLoading)

        val hint = assertNotNull(session.ui.hint)
        assertTrue(session.currentPosition().generateLegalMoves().any { it.sameAs(hint) })

        session.play("e2", "e4")
        assertNull(session.ui.hint)
    }

    @Test
    fun `hints are unavailable during the computer's turn`() {
        val session = ChessSession()
        session.setMode(PlayMode.VS_COMPUTER_BLACK)
        session.play("e2", "e4")
        assertTrue(session.computerToMove)
        assertFalse(session.ui.canHint)

        session.requestHint()
        assertFalse(session.ui.hintLoading, "hint must be ignored when it is not the human's turn")
    }

    @Test
    fun `glass is the only translucent theme`() {
        assertTrue(chromeFor(BoardTheme.GLASS).glass)
        assertFalse(chromeFor(BoardTheme.SAGE).glass)
        assertFalse(chromeFor(BoardTheme.WALNUT).glass)
        assertFalse(chromeFor(BoardTheme.SLATE).glass)

        // The board must stay see-through, and light squares lighter than dark ones.
        BoardTheme.entries.forEach { theme ->
            if (theme.glass) {
                assertTrue(theme.light.alpha < 1f, "glass light square should be translucent")
                assertTrue(theme.dark.alpha < 1f, "glass dark square should be translucent")
                assertTrue(theme.light.alpha > theme.dark.alpha, "light squares must be brighter")
            } else {
                assertTrue(theme.light.red > theme.dark.red, "${theme.label} light square should be lighter")
            }
        }
    }

    @Test
    fun `glass theme reaches the ui snapshot`() {
        val session = ChessSession()
        session.updateSettings { it.copy(theme = BoardTheme.GLASS) }
        assertEquals(BoardTheme.GLASS, session.ui.settings.theme)
        assertTrue(session.ui.settings.theme.glass)
    }

    @Test
    fun `reviewing keeps captures in step with the displayed position`() {
        val session = ChessSession()
        // 1. e4 d5 2. exd5
        session.play("e2", "e4")
        session.play("d7", "d5")
        session.play("e4", "d5")
        assertEquals(1, session.ui.capturedByWhite.size)

        session.reviewTo(2)
        assertTrue(session.ui.capturedByWhite.isEmpty(), "nothing captured yet after two plies")
        session.reviewTo(3)
        assertEquals(1, session.ui.capturedByWhite.size)
    }
}
