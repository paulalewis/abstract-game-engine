package com.castlefrog.agl.domains.linesofaction

import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.BLACK
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.TURN_BLACK
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.TURN_WHITE
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.WHITE
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When neither player can move, their passes repeat the position and the game ends by repetition. */
class LinesOfActionStuckPlayersTest {

    private val simulator = LinesOfActionSimulator()

    private fun square(name: String): Pair<Int, Int> = (name[0] - 'a') to (name.substring(1).toInt() - 1)

    /**
     * Twelve pieces each in a lattice, neither side connected. Every line is long enough that each
     * move would run off the board, onto an own piece, or over an opposing piece.
     */
    private fun bothStuck(): LinesOfActionState {
        val state = LinesOfActionState(Array(LinesOfActionState.SIZE) { ByteArray(LinesOfActionState.SIZE) }, TURN_BLACK)
        val black = listOf("e7", "b6", "d6", "f6", "h6", "e5", "e3", "b2", "d2", "f2", "h2", "e1")
        val white = listOf("c7", "g7", "c5", "g5", "b4", "d4", "f4", "h4", "c3", "g3", "c1", "g1")
        for (name in black) square(name).let { (x, y) -> state.set(x, y, BLACK) }
        for (name in white) square(name).let { (x, y) -> state.set(x, y, WHITE) }
        return state
    }

    private fun pass(state: LinesOfActionState): LinesOfActionState {
        val actions = if (state.agentTurn == TURN_BLACK) listOf(LinesOfActionAction.pass(), null) else listOf(null, LinesOfActionAction.pass())
        return simulator.stateTransition(state, actions)
    }

    private fun legal(state: LinesOfActionState) = simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    @Test
    fun twoStuckPlayersPassUntilTheThirdRepetitionDraws() {
        var state = bothStuck()
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
        for (ply in 0 until 3) {
            assertEquals("ply $ply", setOf(LinesOfActionAction.pass()), legal(state))
            assertFalse("ply $ply", simulator.isTerminalState(state))
            state = pass(state)
        }
        assertEquals(TURN_WHITE, state.agentTurn)
        assertEquals(setOf(LinesOfActionAction.pass()), legal(state))
        state = pass(state)
        // Black to move in the start position for the third time.
        assertEquals(bothStuck().positionKey(), state.positionKey())
        assertTrue(simulator.isTerminalState(state))
        assertTrue(simulator.calculateLegalActions(state).all { it.isEmpty() })
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
    }
}
