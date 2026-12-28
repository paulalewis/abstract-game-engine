package com.castlefrog.agl.domains.hexdame

import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.BLACK_KING
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.TURN_BLACK
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.TURN_WHITE
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.WHITE_KING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HexdameRepetitionTest {

    private val simulator = HexdameSimulator()

    private fun cell(name: String): Pair<Int, Int> = (name[0] - 'a') to (name.substring(1).toInt() - 1)

    private fun move(from: String, to: String): HexdameAction {
        val (fx, fy) = cell(from)
        val (tx, ty) = cell(to)
        return HexdameAction(fx, fy, tx, ty)
    }

    private fun at(state: HexdameState, name: String): Byte = cell(name).let { (x, y) -> state.get(x, y) }

    private fun isOver(state: HexdameState): Boolean = simulator.calculateLegalActions(state).all { it.isEmpty() }

    @Test
    fun repetitionNeedsTheSamePlayerToMove() {
        val start = HexdameState(Array(HexdameState.SIZE) { ByteArray(HexdameState.SIZE) }, TURN_WHITE)
        cell("a3").let { (x, y) -> start.set(x, y, WHITE_KING) }
        cell("i6").let { (x, y) -> start.set(x, y, BLACK_KING) }
        // White's king goes round the triangle a3-a4-b4 in three moves while black's shuffles
        // i6-i7 in two. The start board recurs after 5 plies with black to move, then after 12
        // plies with white to move: three times, but only twice with white to move.
        var state = start
        for (ply in 0 until 12) {
            val action = if (state.agentTurn == TURN_WHITE) {
                when {
                    at(state, "a3") == WHITE_KING -> move("a3", "a4")
                    at(state, "a4") == WHITE_KING -> move("a4", "b4")
                    else -> move("b4", "a3")
                }
            } else {
                if (at(state, "i6") == BLACK_KING) move("i6", "i7") else move("i7", "i6")
            }
            val turn = state.agentTurn.toInt()
            assertTrue("ply $ply: $action", simulator.calculateLegalActions(state)[turn].contains(action))
            state = simulator.stateTransition(state, if (turn == 0) listOf(action, null) else listOf(null, action))
            if (ply == 4) {
                assertTrue(state.board.indices.all { state.board[it].contentEquals(start.board[it]) })
                assertEquals(TURN_BLACK, state.agentTurn)
            }
            assertFalse("ply $ply", isOver(state))
        }
        assertEquals(start.positionKey(), state.positionKey())
        assertTrue(simulator.calculateLegalActions(state)[0].isNotEmpty())
    }
}
