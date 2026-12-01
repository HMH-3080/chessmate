package chess.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import chess.engine.parseSquare
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * End-to-end check of the wiring: tapping a move on the board must make the running App ask the
 * sound layer for the right effect. Rendering is headless, so nothing is actually played.
 */
class SoundWiringTest {

    private fun pump() {
        repeat(8) {
            runCatching { java.awt.EventQueue.invokeAndWait { } }
            Thread.sleep(5)
        }
    }

    private fun renderApp(session: ChessSession, frames: Int = 2) {
        val scene = ImageComposeScene(width = 900, height = 700, density = Density(1f)) {
            ChessTheme(session.ui.settings.theme) { App(session) }
        }
        try {
            repeat(frames) {
                scene.render()
                pump()
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun `moving a piece asks the app for a move sound`() {
        val session = ChessSession()
        renderApp(session)
        Sounds.resetRequestTracking()

        session.tapSquare(parseSquare("e2"))
        session.tapSquare(parseSquare("e4"))
        renderApp(session, frames = 3)

        assertEquals(SoundEvent.MOVE, Sounds.lastRequested, "the app never requested a sound for the move")
    }

    @Test
    fun `a capture asks for the capture sound`() {
        val session = ChessSession()
        renderApp(session)
        session.tapSquare(parseSquare("e2")); session.tapSquare(parseSquare("e4"))
        session.tapSquare(parseSquare("d7")); session.tapSquare(parseSquare("d5"))
        renderApp(session)
        Sounds.resetRequestTracking()

        session.tapSquare(parseSquare("e4")); session.tapSquare(parseSquare("d5"))
        renderApp(session, frames = 3)

        assertEquals(SoundEvent.CAPTURE, Sounds.lastRequested)
    }
}
