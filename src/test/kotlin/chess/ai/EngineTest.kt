package chess.ai

import chess.engine.Position
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EngineTest {

    @Test
    fun `returns a legal move from the opening position`() {
        val start = Position.start()
        val move = assertNotNull(Engine.bestMove(start, timeMs = 400, maxDepth = 3))
        assertTrue(Position.start().generateLegalMoves().any { it.sameAs(move) })
    }

    @Test
    fun `takes a mate in one`() {
        // Back-rank mate: any rook move to the eighth rank mates the black king.
        val position = Position.fromFen("6k1/5ppp/8/8/8/8/5PPP/1R4K1 w - - 0 1")
        val move = assertNotNull(Engine.bestMove(position, timeMs = 900, maxDepth = 3))

        val after = position.copy()
        after.makeMove(move)
        assertTrue(after.generateLegalMoves().isEmpty(), "expected mate after ${move.uci()}")
        assertTrue(after.inCheck(after.side))
    }

    @Test
    fun `never returns a move in a finished position`() {
        val checkmated = Position.fromFen("7k/6Q1/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(Engine.bestMove(checkmated, timeMs = 200, maxDepth = 2) == null)
    }
}
