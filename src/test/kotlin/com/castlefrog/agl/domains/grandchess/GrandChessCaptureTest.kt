package com.castlefrog.agl.domains.grandchess

import com.castlefrog.agl.IllegalActionException
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.BISHOP
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.CARDINAL
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.KING
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.KNIGHT
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.MARSHAL
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.PAWN
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.QUEEN
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.ROOK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GrandChessCaptureTest {

    private val simulator = GrandChessSimulator()

    private fun white(type: Int): Byte = type.toByte()
    private fun black(type: Int): Byte = (-type).toByte()

    private fun board(turn: Byte, vararg pieces: Triple<Int, Int, Byte>): GrandChessState {
        val state = GrandChessState(Array(GrandChessState.SIZE) { ByteArray(GrandChessState.SIZE) }, turn)
        for ((x, y, p) in pieces) state.set(x, y, p)
        return state
    }

    private fun moves(state: GrandChessState): Set<GrandChessAction> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    private fun play(state: GrandChessState, action: GrandChessAction): GrandChessState =
        simulator.stateTransition(state, if (state.agentTurn.toInt() == 0) listOf(action, null) else listOf(null, action))

    /**
     * White king on a6 and pawn on e6, black pawn just moved d8-d6, black rook on j6. Taking
     * en passant removes both pawns from the sixth rank.
     */
    private fun enPassantOnTheKingsRank(withRook: Boolean): GrandChessState {
        val pieces = mutableListOf(
            Triple(0, 5, white(KING)),
            Triple(4, 5, white(PAWN)),
            Triple(3, 5, black(PAWN)),
            Triple(9, 9, black(KING))
        )
        if (withRook) pieces += Triple(9, 5, black(ROOK))
        return board(GrandChessState.TURN_WHITE, *pieces.toTypedArray()).apply { enPassantX = 3 }
    }

    @Test
    fun enPassantThatExposesTheKingAlongTheRankIsIllegal() {
        val ep = GrandChessAction(4, 5, 3, 6)
        assertTrue(moves(enPassantOnTheKingsRank(withRook = false)).contains(ep))

        val state = enPassantOnTheKingsRank(withRook = true)
        assertFalse(simulator.isInCheck(state))
        assertFalse(moves(state).contains(ep))
        assertFalse(simulator.isLegalAction(state, 0, ep))
        assertThrows(IllegalActionException::class.java) { play(state, ep) }
        // The pawn may still step forward, since d6 keeps the rank closed.
        assertTrue(moves(state).contains(GrandChessAction(4, 5, 4, 6)))
    }

    @Test
    fun captureOntoTheLastRankPromotes() {
        // White has only its king and a pawn on e9, so every piece is a promotion choice. The
        // pawn may take the rook on f10, or step to e10, but must promote either way.
        val state = board(
            GrandChessState.TURN_WHITE,
            Triple(0, 0, white(KING)),
            Triple(4, 8, white(PAWN)),
            Triple(5, 9, black(ROOK)),
            Triple(9, 0, black(KING))
        )
        val captures = moves(state).filter { it.fromX == 4 && it.fromY == 8 && it.toX == 5 }.toSet()
        assertEquals(
            listOf(QUEEN, MARSHAL, CARDINAL, ROOK, BISHOP, KNIGHT).map { GrandChessAction(4, 8, 5, 9, it) }.toSet(),
            captures
        )
        assertFalse(simulator.isLegalAction(state, 0, GrandChessAction(4, 8, 5, 9)))

        val after = play(state, GrandChessAction(4, 8, 5, 9, CARDINAL))
        assertEquals(white(CARDINAL), after.get(5, 9))
        assertEquals(GrandChessState.EMPTY, after.get(4, 8))
        assertEquals(0, after.halfmoveClock)
        assertEquals(GrandChessState.TURN_BLACK, after.agentTurn)
    }
}
