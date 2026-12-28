package com.castlefrog.agl.domains.shogi

import com.castlefrog.agl.domains.shogi.ShogiState.Companion.KING
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.ROOK
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sennichite cases where perpetual check does not decide the game: it is a draw. */
class ShogiSennichiteTest {

    private val simulator = ShogiSimulator()

    private fun black(type: Int): Byte = type.toByte()
    private fun white(type: Int): Byte = (-type).toByte()

    private fun sq(name: String): Pair<Int, Int> = (name[0] - '1') to (name[1] - 'a')

    private fun position(turn: Byte, pieces: Map<String, Byte>): ShogiState {
        val state = ShogiState(Array(ShogiState.SIZE) { ByteArray(ShogiState.SIZE) }, agentTurn = turn)
        for ((s, p) in pieces) sq(s).let { (x, y) -> state.set(x, y, p) }
        return state
    }

    private fun play(state: ShogiState, vararg moves: String): ShogiState {
        var s = state
        for (m in moves) {
            val a = ShogiAction.move(m[0] - '1', m[1] - 'a', m[2] - '1', m[3] - 'a')
            s = simulator.stateTransition(s, if (s.agentTurn.toInt() == 0) listOf(a, null) else listOf(null, a))
        }
        return s
    }

    private fun isOver(state: ShogiState): Boolean = simulator.calculateLegalActions(state).all { it.isEmpty() }

    @Test
    fun aQuietMoveInsideTheRepeatSpanMakesItADraw() {
        val start = position(ShogiState.TURN_BLACK, mapOf("9i" to black(KING), "1a" to white(KING), "2e" to black(ROOK)))
        // The rook checks on every move of this cycle...
        val checks = arrayOf("2e1e", "1a2a", "1e2e", "2a1a")
        // ...and on none of this one, where black's king steps out and back.
        val quiet = arrayOf("9i9h", "1a1b", "9h9i", "1b1a")
        val almost = play(start, *checks, *quiet, *checks.copyOfRange(0, 3))
        assertFalse(isOver(almost))
        val fourth = play(almost, checks[3])
        assertTrue(isOver(fourth))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(fourth))
    }

    @Test
    fun bothPlayersCheckingOnEveryMoveIsADraw() {
        // No short cycle of real moves has both sides check on every move, so the earlier
        // positions are given as history: black to move in check, then white to move in check,
        // in turn, with the current position occurring for the fourth time.
        val blackInCheck = position(
            ShogiState.TURN_BLACK,
            mapOf("9i" to black(KING), "1a" to white(KING), "9a" to white(ROOK))
        )
        val whiteInCheck = position(
            ShogiState.TURN_WHITE,
            mapOf("9i" to black(KING), "1a" to white(KING), "1i" to black(ROOK))
        )
        assertTrue(simulator.isInCheck(blackInCheck))
        assertTrue(simulator.isInCheck(whiteInCheck))
        val p = simulator.positionKey(blackInCheck)
        val q = simulator.positionKey(whiteInCheck)
        val filler = List(6) { "filler" }

        val bothChecked = blackInCheck.copy()
        bothChecked.positionHistory.addAll(filler + listOf(p, q, p, q, p, q))
        assertTrue(isOver(bothChecked))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(bothChecked))

        // Control: the same history with white never in check is perpetual check by white.
        val whiteNotInCheck = position(ShogiState.TURN_WHITE, mapOf("9i" to black(KING), "1a" to white(KING), "2i" to black(ROOK)))
        assertFalse(simulator.isInCheck(whiteNotInCheck))
        val r = simulator.positionKey(whiteNotInCheck)
        val onlyWhiteChecked = blackInCheck.copy()
        onlyWhiteChecked.positionHistory.addAll(filler + listOf(p, r, p, r, p, r))
        assertTrue(isOver(onlyWhiteChecked))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(onlyWhiteChecked))
    }
}
