package com.castlefrog.agl.domains.breakthrough

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class BreakthroughStateTest {

    @Test
    fun initialPositionFillsTwoRanksEach() {
        val state = BreakthroughState()
        for (x in 0 until BreakthroughState.SIZE) {
            assertEquals(BreakthroughState.WHITE, state.get(x, 0))
            assertEquals(BreakthroughState.WHITE, state.get(x, 1))
            for (y in 2..5) assertEquals(BreakthroughState.EMPTY, state.get(x, y))
            assertEquals(BreakthroughState.BLACK, state.get(x, 6))
            assertEquals(BreakthroughState.BLACK, state.get(x, 7))
        }
        assertEquals(BreakthroughState.TURN_WHITE, state.agentTurn)
    }

    @Test
    fun toStringShowsRankEightFirst() {
        val lines = BreakthroughState().toString().lines()
        assertEquals(8, lines.size)
        assertEquals("b b b b b b b b", lines[0])
        assertEquals(". . . . . . . .", lines[4])
        assertEquals("w w w w w w w w", lines[7])
    }

    @Test
    fun copyIsDeep() {
        val state = BreakthroughState()
        val copy = state.copy()
        assertEquals(state, copy)
        assertEquals(state.hashCode(), copy.hashCode())
        assertNotSame(state.board, copy.board)
        assertNotSame(state.board[0], copy.board[0])
        copy.set(0, 0, BreakthroughState.EMPTY)
        assertNotEquals(state, copy)
        assertEquals(BreakthroughState.WHITE, state.get(0, 0))
    }

    @Test
    fun equalityIncludesTurn() {
        val other = BreakthroughState()
        other.agentTurn = BreakthroughState.TURN_BLACK
        assertNotEquals(BreakthroughState(), other)
    }

    @Test
    fun actionToStringUsesAlgebraicNotation() {
        assertEquals("b2-b3", BreakthroughAction(1, 1, 1, 2).toString())
        assertEquals("b2xc3", BreakthroughAction(1, 1, 2, 2, capture = true).toString())
        assertEquals("h7-g6", BreakthroughAction(7, 6, 6, 5).toString())
    }
}
