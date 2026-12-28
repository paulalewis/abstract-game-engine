package com.castlefrog.agl.domains.shogi

import com.castlefrog.agl.IllegalActionException
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.GOLD
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.KING
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.KNIGHT
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.PAWN
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.ROOK
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.SILVER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** A pawn drop may give check but not checkmate (uchifuzume). */
class ShogiUchifuzumeTest {

    private val simulator = ShogiSimulator()

    private fun black(type: Int): Byte = type.toByte()
    private fun white(type: Int): Byte = (-type).toByte()

    /** (x, y) of a USI square such as "5e". */
    private fun sq(name: String): Pair<Int, Int> = (name[0] - '1') to (name[1] - 'a')

    /** A USI move such as "2a1b" or "P*1b". */
    private fun usi(s: String): ShogiAction {
        if (s[1] == '*') return ShogiAction.drop("PLNSGBR".indexOf(s[0]) + 1, s[2] - '1', s[3] - 'a')
        return ShogiAction.move(s[0] - '1', s[1] - 'a', s[2] - '1', s[3] - 'a', s.endsWith("+"))
    }

    private fun position(turn: Byte, pieces: Map<String, Byte>, hand: Pair<Int, Int>): ShogiState {
        val state = ShogiState(Array(ShogiState.SIZE) { ByteArray(ShogiState.SIZE) }, agentTurn = turn)
        for ((s, p) in pieces) sq(s).let { (x, y) -> state.set(x, y, p) }
        state.hands[turn.toInt()][hand.first] = hand.second
        return state
    }

    private fun moveNames(state: ShogiState): Set<String> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()].map { it.toString() }.toSet()

    private fun play(state: ShogiState, move: String): ShogiState {
        val a = usi(move)
        return simulator.stateTransition(state, if (state.agentTurn.toInt() == 0) listOf(a, null) else listOf(null, a))
    }

    /**
     * White king on 1a with a white gold on 2a. Black's silver on 2c covers 2b and 1b, and the
     * knight on 3c covers 2a, so after P*1b the king cannot move and only the gold can take.
     */
    private fun goldDefends(extra: Map<String, Byte> = emptyMap()) = position(
        ShogiState.TURN_BLACK,
        mapOf(
            "9i" to black(KING),
            "1a" to white(KING),
            "2a" to white(GOLD),
            "2c" to black(SILVER),
            "3c" to black(KNIGHT)
        ) + extra,
        PAWN to 1
    )

    @Test
    fun pawnDropIsLegalWhenADefenderCanTakeThePawn() {
        val state = goldDefends()
        assertTrue(moveNames(state).contains("P*1b"))
        assertTrue(simulator.isLegalAction(state, 0, usi("P*1b")))
        val after = play(state, "P*1b")
        assertTrue(simulator.isInCheck(after))
        assertEquals(setOf("2a1b"), moveNames(after))
    }

    @Test
    fun pawnDropIsIllegalWhenTheDefenderIsPinned() {
        // A black rook on 3a pins the gold to the king along rank a.
        val state = goldDefends(mapOf("3a" to black(ROOK)))
        assertFalse(simulator.isInCheck(state))
        assertFalse(moveNames(state).contains("P*1b"))
        assertFalse(simulator.isLegalAction(state, 0, usi("P*1b")))
        assertThrows(IllegalActionException::class.java) { play(state, "P*1b") }
        assertTrue(moveNames(state).contains("P*1c"))
    }

    @Test
    fun pawnDropMateByWhiteIsIllegal() {
        // Black king on 9i boxed in by a white silver on 8g and knight on 7g: P*9h would mate.
        val state = position(
            ShogiState.TURN_WHITE,
            mapOf("9i" to black(KING), "1a" to white(KING), "8g" to white(SILVER), "7g" to white(KNIGHT)),
            PAWN to 1
        )
        assertFalse(moveNames(state).contains("P*9h"))
        assertFalse(simulator.isLegalAction(state, 1, usi("P*9h")))
        assertThrows(IllegalActionException::class.java) { play(state, "P*9h") }
        assertTrue(moveNames(state).contains("P*9g"))
    }
}
