package com.castlefrog.agl.domains.amazons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class AmazonsStateTest {

    private fun squaresHolding(state: AmazonsState, value: Byte): Set<String> =
        (0 until AmazonsState.SIZE).flatMap { x -> (0 until AmazonsState.SIZE).map { y -> x to y } }
            .filter { (x, y) -> state.get(x, y) == value }
            .map { (x, y) -> AmazonsState.squareName(x, y) }
            .toSet()

    @Test
    fun initialPositionHasFourAmazonsEachAndWhiteToMove() {
        val state = AmazonsState()
        assertEquals(setOf("a4", "d1", "g1", "j4"), squaresHolding(state, AmazonsState.WHITE))
        assertEquals(setOf("a7", "d10", "g10", "j7"), squaresHolding(state, AmazonsState.BLACK))
        assertEquals(emptySet<String>(), squaresHolding(state, AmazonsState.ARROW))
        assertEquals(AmazonsState.TURN_WHITE, state.agentTurn)
    }

    @Test
    fun toStringShowsRanksTenToOne() {
        val state = AmazonsState()
        state.set(4, 4, AmazonsState.ARROW)
        val lines = state.toString().lines()
        assertEquals(10, lines.size)
        assertEquals(". . . B . . B . . .", lines[0]) // rank 10
        assertEquals(". . . . x . . . . .", lines[5]) // rank 5
        assertEquals(". . . W . . W . . .", lines[9]) // rank 1
    }

    @Test
    fun copyIsDeep() {
        val state = AmazonsState()
        val copy = state.copy()
        assertEquals(state, copy)
        assertEquals(state.hashCode(), copy.hashCode())
        assertNotSame(state.board, copy.board)
        assertNotSame(state.board[0], copy.board[0])
        copy.set(5, 5, AmazonsState.ARROW)
        assertNotEquals(state, copy)
        assertEquals(AmazonsState.EMPTY, state.get(5, 5))
    }

    @Test
    fun equalityIncludesTheSideToMove() {
        assertNotEquals(AmazonsState(), AmazonsState(agentTurn = AmazonsState.TURN_BLACK))
    }

    @Test
    fun actionToStringIsMoveThenArrow() {
        assertEquals("d1-d7/g7", AmazonsAction(3, 0, 3, 6, 6, 6).toString())
        assertEquals("a7-a10/j1", AmazonsAction(0, 6, 0, 9, 9, 0).toString())
    }
}
