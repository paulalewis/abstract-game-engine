package com.castlefrog.agl.domains.shogi

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Move generation against the published perft counts from the start position (30, 900, 25,470,
 * 719,731), to depth 4. No draw rule can end a game this short, so the
 * public [ShogiSimulator.calculateLegalActions] and [ShogiSimulator.stateTransition] give the
 * same counts as bare move generation.
 */
class ShogiPerftTest {

    private val simulator = ShogiSimulator()

    private fun perft(state: ShogiState, depth: Int): Long {
        val turn = state.agentTurn.toInt()
        val moves = simulator.calculateLegalActions(state)[turn]
        if (depth == 1) return moves.size.toLong()
        var n = 0L
        for (m in moves) {
            val actions = if (turn == 0) listOf(m, null) else listOf(null, m)
            n += perft(simulator.stateTransition(state, actions), depth - 1)
        }
        return n
    }

    @Test
    fun startPosition() {
        val counts = listOf(30L, 900L, 25470L, 719731L)
        for (d in counts.indices) assertEquals("depth ${d + 1}", counts[d], perft(ShogiState(), d + 1))
    }
}
