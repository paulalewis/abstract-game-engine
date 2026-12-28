package com.castlefrog.agl.domains.draughts

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The "Turkish strike" rule: a piece already jumped stays on the board until the capture ends,
 * and it blocks the line, so it cannot be jumped again or passed over.
 */
class DraughtsTurkishStrikeTest {

    private val simulator = DraughtsSimulator()

    private fun emptyBoard(): DraughtsState {
        val state = DraughtsState()
        for (x in 0 until DraughtsState.SIZE) {
            for (y in 0 until DraughtsState.SIZE) {
                state.set(x, y, DraughtsState.EMPTY)
            }
        }
        return state
    }

    private fun legal(state: DraughtsState): Set<DraughtsAction> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    private fun play(state: DraughtsState, action: DraughtsAction): DraughtsState {
        val actions = if (state.agentTurn == DraughtsState.TURN_WHITE) listOf(action, null) else listOf(null, action)
        return simulator.stateTransition(state, actions)
    }

    @Test
    fun aJumpedPieceStillOnTheBoardBlocksTheKingsLastCapture() {
        // The king on (2,2) takes (4,4), (8,6) and (7,3). From (6,2), the line to the man on
        // (3,5) runs over (4,4), already jumped: were it gone, a fourth capture would follow.
        val state = emptyBoard()
        state.set(2, 2, DraughtsState.WHITE_KING)
        state.set(4, 4, DraughtsState.BLACK_MAN)
        state.set(8, 6, DraughtsState.BLACK_MAN)
        state.set(7, 3, DraughtsState.BLACK_MAN)
        state.set(3, 5, DraughtsState.BLACK_MAN)
        state.agentTurn = DraughtsState.TURN_WHITE

        assertEquals(setOf(DraughtsAction(2, 2, 7, 7)), legal(state))
        var s = play(state, DraughtsAction(2, 2, 7, 7))
        assertEquals(setOf(DraughtsAction(7, 7, 9, 5)), legal(s))
        s = play(s, DraughtsAction(7, 7, 9, 5))
        assertEquals(DraughtsState.BLACK_MAN, s.get(4, 4))
        // Every landing ends the capture, so (6,2) is not forced.
        assertEquals(
            setOf(DraughtsAction(9, 5, 6, 2), DraughtsAction(9, 5, 5, 1), DraughtsAction(9, 5, 4, 0)),
            legal(s)
        )
        s = play(s, DraughtsAction(9, 5, 6, 2))
        assertEquals(DraughtsState.TURN_BLACK, s.agentTurn)
        assertEquals(DraughtsState.WHITE_KING, s.get(6, 2))
        assertEquals(DraughtsState.EMPTY, s.get(4, 4))
        assertEquals(DraughtsState.EMPTY, s.get(8, 6))
        assertEquals(DraughtsState.EMPTY, s.get(7, 3))
        assertEquals(DraughtsState.BLACK_MAN, s.get(3, 5))
    }
}
