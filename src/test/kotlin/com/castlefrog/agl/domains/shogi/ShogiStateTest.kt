package com.castlefrog.agl.domains.shogi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class ShogiStateTest {

    @Test
    fun initialPositionMatchesStandardSetup() {
        val lines = ShogiState().toString().lines()
        assertEquals(10, lines.size)
        assertEquals(" l n s g k g s n l", lines[0])
        assertEquals(" . r . . . . . b .", lines[1])
        assertEquals(" p p p p p p p p p", lines[2])
        assertEquals(" . . . . . . . . .", lines[3])
        assertEquals(" P P P P P P P P P", lines[6])
        assertEquals(" . B . . . . . R .", lines[7])
        assertEquals(" L N S G K G S N L", lines[8])
        assertEquals("hands -", lines[9])
    }

    @Test
    fun piecesStartOnTheirUsiSquares() {
        val state = ShogiState()
        assertEquals(ShogiState.KING.toByte(), state.get(4, 8)) // 5i
        assertEquals((-ShogiState.KING).toByte(), state.get(4, 0)) // 5a
        assertEquals(ShogiState.BISHOP.toByte(), state.get(7, 7)) // 8h
        assertEquals(ShogiState.ROOK.toByte(), state.get(1, 7)) // 2h
        assertEquals((-ShogiState.BISHOP).toByte(), state.get(1, 1)) // 2b
        assertEquals((-ShogiState.ROOK).toByte(), state.get(7, 1)) // 8b
    }

    @Test
    fun toStringShowsPromotionsAndHands() {
        val state = ShogiState(Array(ShogiState.SIZE) { ByteArray(ShogiState.SIZE) })
        state.set(0, 0, (-ShogiState.DRAGON).toByte())
        state.set(8, 8, ShogiState.PROMOTED_PAWN.toByte())
        state.hands[0][ShogiState.PAWN] = 2
        state.hands[0][ShogiState.ROOK] = 1
        state.hands[1][ShogiState.SILVER] = 1
        val lines = state.toString().lines()
        assertEquals(" . . . . . . . .+r", lines[0])
        assertEquals("+P . . . . . . . .", lines[8])
        assertEquals("hands R2Ps", lines[9])
    }

    @Test
    fun copyIsolatesBoardAndHands() {
        val state = ShogiState()
        val copy = state.copy()
        assertEquals(state, copy)
        assertNotSame(state.board, copy.board)
        assertNotSame(state.hands, copy.hands)
        copy.set(0, 6, ShogiState.EMPTY)
        assertNotEquals(state, copy)
        assertEquals(ShogiState.PAWN.toByte(), state.get(0, 6))

        val handCopy = state.copy()
        handCopy.hands[1][ShogiState.GOLD] = 1
        assertNotEquals(state, handCopy)
        assertEquals(0, state.handCount(1, ShogiState.GOLD))
    }

    @Test
    fun copyEqualsAndHashCodeIncludePositionHistory() {
        val state = ShogiState()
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
    fun actionToStringUsesUsiNotation() {
        assertEquals("7g7f", ShogiAction.move(6, 6, 6, 5).toString())
        assertEquals("8h2b+", ShogiAction.move(7, 7, 1, 1, promote = true).toString())
        assertEquals("P*5e", ShogiAction.drop(ShogiState.PAWN, 4, 4).toString())
        assertEquals("N*1c", ShogiAction.drop(ShogiState.KNIGHT, 0, 2).toString())
    }
}
