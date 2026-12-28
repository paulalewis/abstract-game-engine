package com.castlefrog.agl.domains.go

import org.junit.Test
import kotlin.test.assertEquals

class GoActionTest {

    @Test
    fun cornersUseGtpCoordinates() {
        assertEquals("A1", GoAction.place(0, 0).toString())
        assertEquals("T1", GoAction.place(18, 0).toString())
        assertEquals("A19", GoAction.place(0, 18).toString())
        assertEquals("T19", GoAction.place(18, 18).toString())
    }

    @Test
    fun columnsSkipI() {
        assertEquals("H3", GoAction.place(7, 2).toString())
        assertEquals("J3", GoAction.place(8, 2).toString())
        assertEquals("K10", GoAction.place(9, 9).toString())
    }

    @Test
    fun rowOneIsTheBottomRowTheBoardPrints() {
        val simulator = GoSimulator(boardSize = 3)
        val state = simulator.stateTransition(simulator.initialState, listOf(GoAction.place(0, 0), null))
        assertEquals(". . .\n. . .\nX . .", state.toString())
        assertEquals("A1", GoAction.place(0, 0).toString())
    }

    @Test
    fun passPrintsAsPass() {
        assertEquals("pass", GoAction.pass().toString())
    }

    @Test
    fun offBoardCoordinatesPrintRaw() {
        assertEquals("(-1,-1)", GoAction().toString())
    }
}
