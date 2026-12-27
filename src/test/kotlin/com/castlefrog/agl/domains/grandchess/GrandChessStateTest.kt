package com.castlefrog.agl.domains.grandchess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class GrandChessStateTest {

    @Test
    fun initialPositionMatchesFreelingSetup() {
        val lines = GrandChessState().toString().lines()
        assertEquals(10, lines.size)
        assertEquals("r . . . . . . . . r", lines[0])
        assertEquals(". n b q k m c b n .", lines[1])
        assertEquals("p p p p p p p p p p", lines[2])
        assertEquals(". . . . . . . . . .", lines[3])
        assertEquals("P P P P P P P P P P", lines[7])
        assertEquals(". N B Q K M C B N .", lines[8])
        assertEquals("R . . . . . . . . R", lines[9])
    }

    @Test
    fun kingsStartOnE2AndE9() {
        val state = GrandChessState()
        assertEquals(GrandChessState.KING.toByte(), state.get(4, 1))
        assertEquals((-GrandChessState.KING).toByte(), state.get(4, 8))
    }

    @Test
    fun copyIsolation() {
        val state = GrandChessState()
        val copy = state.copy()
        assertEquals(state, copy)
        assertNotSame(state.board, copy.board)
        copy.set(0, 2, GrandChessState.EMPTY)
        assertNotEquals(state, copy)
        assertEquals(GrandChessState.PAWN.toByte(), state.get(0, 2))
    }

    @Test
    fun copyEqualsAndHashCodeIncludePositionHistory() {
        val state = GrandChessState()
        state.positionHistory.add("a")
        val copy = state.copy()
        assertEquals(state, copy)
        assertEquals(state.hashCode(), copy.hashCode())
        assertNotSame(state.positionHistory, copy.positionHistory)
        copy.positionHistory.add("b")
        assertEquals(listOf("a"), state.positionHistory)
        assertNotEquals(state, copy)
    }

    @Test
    fun actionToStringUsesTenFilesAndRanks() {
        assertEquals("e3e5", GrandChessAction(4, 2, 4, 4).toString())
        assertEquals("j9j10m", GrandChessAction(9, 8, 9, 9, GrandChessState.MARSHAL).toString())
        assertEquals("a8a9", GrandChessAction(0, 7, 0, 8).toString())
    }
}
