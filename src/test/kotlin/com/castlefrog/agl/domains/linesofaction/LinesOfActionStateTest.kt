package com.castlefrog.agl.domains.linesofaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class LinesOfActionStateTest {

    @Test
    fun toStringShowsRanksFromEightDown() {
        val lines = LinesOfActionState().toString().lines()
        assertEquals(8, lines.size)
        assertEquals(". b b b b b b .", lines[0])
        assertEquals("w . . . . . . w", lines[3])
        assertEquals(". b b b b b b .", lines[7])
    }

    @Test
    fun copyIsDeep() {
        val state = LinesOfActionState()
        state.positionHistory.add("k")
        val copy = state.copy()
        assertEquals(state, copy)
        assertEquals(state.hashCode(), copy.hashCode())
        assertNotSame(state.board, copy.board)
        copy.set(1, 0, LinesOfActionState.EMPTY)
        copy.positionHistory.clear()
        assertNotEquals(state, copy)
        assertEquals(LinesOfActionState.BLACK, state.get(1, 0))
        assertEquals(listOf("k"), state.positionHistory)
    }

    @Test
    fun positionKeyIncludesTheSideToMove() {
        val black = LinesOfActionState()
        val white = LinesOfActionState(agentTurn = LinesOfActionState.TURN_WHITE)
        assertNotEquals(black.positionKey(), white.positionKey())
        assertNotEquals(black, white)
    }

    @Test
    fun actionToStringUsesAlgebraicNotation() {
        assertEquals("b1-b3", LinesOfActionAction.move(1, 0, 1, 2).toString())
        assertEquals("b1xd3", LinesOfActionAction.move(1, 0, 3, 2, isCapture = true).toString())
        assertEquals("pass", LinesOfActionAction.pass().toString())
    }
}
