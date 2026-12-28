package com.castlefrog.agl.domains.hex

import org.junit.Test
import kotlin.test.assertEquals

class HexActionTest {

    private fun action(x: Int, y: Int) = HexAction(x.toByte(), y.toByte())

    @Test
    fun columnIsALetterAndRowIsOneBased() {
        assertEquals("A1", action(0, 0).toString())
        assertEquals("B1", action(1, 0).toString())
        assertEquals("A2", action(0, 1).toString())
        assertEquals("I9", action(8, 8).toString())
        assertEquals("K11", action(10, 10).toString())
    }

    @Test
    fun columnsPastZUseTwoLetters() {
        assertEquals("Z1", action(25, 0).toString())
        assertEquals("AA1", action(26, 0).toString())
        assertEquals("AZ1", action(51, 0).toString())
        assertEquals("BA1", action(52, 0).toString())
        assertEquals("DW127", action(126, 126).toString())
    }

    @Test
    fun rowOneIsTheBottomRowTheBoardPrints() {
        val state = HexState(3)
        state.setLocation(0, 0, HexState.LOCATION_BLACK)
        assertEquals("X - -", state.toString().lines().last().trim())
        assertEquals("A1", action(0, 0).toString())
    }
}
