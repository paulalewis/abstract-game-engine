package com.castlefrog.agl.domains.hexdame

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HexdameStateTest {

    private fun cells(): List<Pair<Int, Int>> =
        (0 until HexdameState.SIZE).flatMap { x -> (0 until HexdameState.SIZE).map { y -> x to y } }
            .filter { (x, y) -> HexdameState.isCell(x, y) }

    @Test
    fun boardHas61CellsAndNineCellBackRanks() {
        val all = cells()
        assertEquals(61, all.size)
        assertEquals(9, all.count { (x, y) -> x == 0 || y == 0 })
        assertEquals(9, all.count { (x, y) -> x == 8 || y == 8 })
        // Corners of the hexagon.
        for ((x, y) in listOf(0 to 0, 0 to 4, 4 to 0, 8 to 8, 8 to 4, 4 to 8)) assertTrue(HexdameState.isCell(x, y))
        assertEquals(false, HexdameState.isCell(0, 5))
        assertEquals(false, HexdameState.isCell(5, 0))
    }

    @Test
    fun initialPositionIsTheRhombusInEachCorner() {
        val state = HexdameState()
        val white = cells().filter { (x, y) -> state.get(x, y) == HexdameState.WHITE_MAN }
            .map { (x, y) -> HexdameState.cellName(x, y) }.toSet()
        val black = cells().filter { (x, y) -> state.get(x, y) == HexdameState.BLACK_MAN }
            .map { (x, y) -> HexdameState.cellName(x, y) }.toSet()
        val expectedWhite = "abcd".flatMap { l -> (1..4).map { "$l$it" } }.toSet()
        val expectedBlack = "fghi".flatMap { l -> (6..9).map { "$l$it" } }.toSet()
        assertEquals(expectedWhite, white)
        assertEquals(expectedBlack, black)
        assertEquals(29, cells().count { (x, y) -> state.get(x, y) == HexdameState.EMPTY })
    }

    @Test
    fun toStringShowsCellsAndGaps() {
        val lines = HexdameState().toString().lines()
        assertEquals(9, lines.size)
        assertEquals("        . b b b b", lines[0]) // number file 9: e9 to i9
        assertEquals("w w w w .", lines[8]) // number file 1: a1 to e1
    }

    @Test
    fun copyIsDeep() {
        val state = HexdameState()
        state.pendingCaptures.add(HexdameState.captureKey(4, 4))
        state.positionHistory.add("k")
        val copy = state.copy()
        assertEquals(state, copy)
        assertEquals(state.hashCode(), copy.hashCode())
        assertNotSame(state.board, copy.board)
        copy.set(0, 0, HexdameState.EMPTY)
        copy.pendingCaptures.clear()
        copy.positionHistory.clear()
        assertNotEquals(state, copy)
        assertEquals(HexdameState.WHITE_MAN, state.get(0, 0))
        assertEquals(1, state.pendingCaptures.size)
        assertEquals(listOf("k"), state.positionHistory)
    }

    @Test
    fun actionToStringUsesCellNames() {
        assertEquals("f4-g5", HexdameAction(5, 3, 6, 4).toString())
        assertEquals("a1-i9", HexdameAction(0, 0, 8, 8).toString())
    }
}
