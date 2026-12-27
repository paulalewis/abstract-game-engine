package com.castlefrog.agl.domains.xiangqi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class XiangqiStateTest {

    @Test
    fun initialPositionMatchesStandardSetup() {
        val lines = XiangqiState().toString().lines()
        assertEquals(10, lines.size)
        assertEquals("rheakaehr", lines[0])
        assertEquals(".........", lines[1])
        assertEquals(".c.....c.", lines[2])
        assertEquals("p.p.p.p.p", lines[3])
        assertEquals(".........", lines[4])
        assertEquals(".........", lines[5])
        assertEquals("P.P.P.P.P", lines[6])
        assertEquals(".C.....C.", lines[7])
        assertEquals(".........", lines[8])
        assertEquals("RHEAKAEHR", lines[9])
    }

    @Test
    fun piecesStartOnTheirIccsPoints() {
        val state = XiangqiState()
        assertEquals(XiangqiState.GENERAL.toByte(), state.get(4, 0)) // e0
        assertEquals((-XiangqiState.GENERAL).toByte(), state.get(4, 9)) // e9
        assertEquals(XiangqiState.CANNON.toByte(), state.get(7, 2)) // h2
        assertEquals((-XiangqiState.CANNON).toByte(), state.get(1, 7)) // b7
        assertEquals(XiangqiState.SOLDIER.toByte(), state.get(0, 3)) // a3
        assertEquals((-XiangqiState.SOLDIER).toByte(), state.get(8, 6)) // i6
        assertEquals(XiangqiState.TURN_RED, state.agentTurn)
    }

    @Test
    fun copyIsolatesTheBoard() {
        val state = XiangqiState()
        val copy = state.copy()
        assertEquals(state, copy)
        assertNotSame(state.board, copy.board)
        copy.set(0, 3, XiangqiState.EMPTY)
        assertNotEquals(state, copy)
        assertEquals(XiangqiState.SOLDIER.toByte(), state.get(0, 3))
    }

    @Test
    fun copyEqualsAndHashCodeIncludeHistoryAndPlies() {
        val state = XiangqiState()
        state.positionHistory.add("a")
        state.plies = 3
        val copy = state.copy()
        assertEquals(state, copy)
        assertEquals(state.hashCode(), copy.hashCode())
        assertNotSame(state.positionHistory, copy.positionHistory)
        copy.positionHistory.add("b")
        assertEquals(listOf("a"), state.positionHistory)
        assertNotEquals(state, copy)
        val later = state.copy()
        later.plies = 4
        assertNotEquals(state, later)
    }

    @Test
    fun actionToStringUsesIccsCoordinates() {
        assertEquals("h2e2", XiangqiAction(7, 2, 4, 2).toString())
        assertEquals("b0c2", XiangqiAction(1, 0, 2, 2).toString())
        assertEquals("e9e8", XiangqiAction(4, 9, 4, 8).toString())
    }
}
