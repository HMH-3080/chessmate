package chess.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The sound the session asks for after each kind of move. */
class SoundCueTest {

    private fun ChessSession.play(from: String, to: String) {
        tapSquare(chess.engine.parseSquare(from))
        tapSquare(chess.engine.parseSquare(to))
    }

    @Test
    fun `quiet moves and captures have distinct cues`() {
        val session = ChessSession()
        session.play("e2", "e4")
        assertEquals(SoundEvent.MOVE, session.ui.soundCue?.event)

        session.play("d7", "d5")
        assertEquals(SoundEvent.MOVE, session.ui.soundCue?.event)

        session.play("e4", "d5")
        assertEquals(SoundEvent.CAPTURE, session.ui.soundCue?.event)
    }

    @Test
    fun `castling has its own cue`() {
        val session = ChessSession("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        session.play("e1", "g1")
        assertEquals(SoundEvent.CASTLE, session.ui.soundCue?.event)
    }

    @Test
    fun `check and checkmate outrank the piece sounds`() {
        val check = ChessSession()
        check.play("e2", "e4")
        check.play("f7", "f6")
        check.play("d1", "h5")
        assertEquals(SoundEvent.CHECK, check.ui.soundCue?.event)

        val mate = ChessSession()
        listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")
            .forEach { (from, to) -> mate.play(from, to) }
        assertEquals(SoundEvent.GAME_END, mate.ui.soundCue?.event)
    }

    @Test
    fun `promotion has its own cue`() {
        val session = ChessSession("8/P6k/8/8/8/8/8/K7 w - - 0 1")
        session.play("a7", "a8")
        session.choosePromotion(chess.engine.PieceType.QUEEN)
        assertEquals(SoundEvent.PROMOTE, session.ui.soundCue?.event)
    }

    @Test
    fun `repeated events still retrigger`() {
        val session = ChessSession()
        session.play("e2", "e4")
        val first = assertNotNull(session.ui.soundCue)
        session.play("e7", "e5")
        val second = assertNotNull(session.ui.soundCue)

        assertEquals(SoundEvent.MOVE, second.event)
        assertTrue(second.id > first.id, "sequence number must advance so playback retriggers")
    }

    @Test
    fun `the sound flag can be turned off and on`() {
        val session = ChessSession()
        assertTrue(session.ui.settings.sound)

        session.updateSettings { it.copy(sound = false) }
        assertTrue(!session.ui.settings.sound)

        session.updateSettings { it.copy(sound = true) }
        assertTrue(session.ui.settings.sound)
    }
}
