package com.castlefrog.agl.domains.hex

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wins on a 5×5 board. Player 0 (black) joins x = 0 to x = 4 and player 1 (white) joins y = 0 to
 * y = 4. Each cell touches its four orthogonal neighbours and the diagonal ones at (+1, +1) and
 * (−1, −1), but not (+1, −1) or (−1, +1).
 */
class HexWinTest {

    private val simulator = HexSimulator(boardSize = 5)

    private fun board(location: Int, vararg cells: Pair<Int, Int>): HexState {
        val state = simulator.initialState
        for ((x, y) in cells) state.setLocation(x, y, location)
        return state
    }

    private fun assertOver(state: HexState) =
        assertTrue(simulator.calculateLegalActions(state).all { it.isEmpty() })

    @Test
    fun playerOneWinsByJoiningTheYSides() {
        val state = board(HexState.LOCATION_WHITE, 2 to 0, 2 to 1, 2 to 2, 2 to 3, 2 to 4)
        assertArrayEquals(intArrayOf(-1, 1), simulator.calculateRewards(state))
        assertOver(state)
    }

    @Test
    fun aChainThroughThePlusOnePlusOneDiagonalWins() {
        val state = board(HexState.LOCATION_BLACK, 0 to 0, 1 to 1, 2 to 2, 3 to 3, 4 to 4)
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(state))
        assertOver(state)
    }

    @Test
    fun aChainAlongThePlusOneMinusOneDiagonalDoesNotConnect() {
        val black = board(HexState.LOCATION_BLACK, 0 to 4, 1 to 3, 2 to 2, 3 to 1, 4 to 0)
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(black))
        val white = board(HexState.LOCATION_WHITE, 0 to 4, 1 to 3, 2 to 2, 3 to 1, 4 to 0)
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(white))
    }

    @Test
    fun playerZeroJoiningOnlyTheYSidesDoesNotWin() {
        val state = board(HexState.LOCATION_BLACK, 2 to 0, 2 to 1, 2 to 2, 2 to 3, 2 to 4)
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
        assertTrue(simulator.calculateLegalActions(state)[0].isNotEmpty())
    }

    @Test
    fun playerOneJoiningOnlyTheXSidesDoesNotWin() {
        val state = board(HexState.LOCATION_WHITE, 0 to 2, 1 to 2, 2 to 2, 3 to 2, 4 to 2)
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
    }
}
