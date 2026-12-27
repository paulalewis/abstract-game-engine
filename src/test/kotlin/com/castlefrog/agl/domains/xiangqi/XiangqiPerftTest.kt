package com.castlefrog.agl.domains.xiangqi

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Move generation against the published perft counts on the Chess Programming Wiki's
 * "Chinese Chess Perft Results" page, to depth 3 to keep the test fast. Perft counts every
 * legal move, so draw rules are left out: it uses [XiangqiSimulator.legalMoves] directly.
 * Depth 5 from the start (133,312,995) was also checked once, outside the test suite.
 */
class XiangqiPerftTest {

    private val simulator = XiangqiSimulator()

    /** A position in Xiangqi FEN; `w` is Red to move. */
    private fun fen(s: String): XiangqiState {
        val parts = s.split(" ")
        val board = Array(XiangqiState.FILES) { ByteArray(XiangqiState.RANKS) }
        val rows = parts[0].split("/")
        for ((i, row) in rows.withIndex()) {
            val y = 9 - i
            var x = 0
            for (c in row) {
                if (c.isDigit()) {
                    x += c - '0'
                } else {
                    val t = "KAEHRCP".indexOf(c.uppercaseChar()) + 1
                    require(t > 0) { "bad $c" }
                    board[x][y] = (if (c.isUpperCase()) t else -t).toByte()
                    x++
                }
            }
        }
        return XiangqiState(board, if (parts[1] == "w") 0 else 1)
    }

    private fun perft(state: XiangqiState, depth: Int): Long {
        val moves = simulator.legalMoves(state)
        if (depth == 1) return moves.size.toLong()
        var n = 0L
        for (m in moves) n += perft(simulator.applyMove(state, m), depth - 1)
        return n
    }

    @Test
    fun startPosition() {
        val counts = listOf(44L, 1920L, 79666L)
        for (d in counts.indices) assertEquals("depth ${d + 1}", counts[d], perft(XiangqiState(), d + 1))
    }

    @Test
    fun otherPositions() {
        val cases = listOf(
            "r1ea1a3/4kh3/2h1e4/pHp1p1p1p/4c4/6P2/P1P2R2P/1CcC5/9/2EAKAE2 w - - 0 1" to listOf(38L, 1128L, 43929L),
            "1ceak4/9/h2a5/2p1p3p/5cp2/2h2H3/6PCP/3AE4/2C6/3A1K1H1 w - - 0 1" to listOf(7L, 281L, 8620L),
            "5a3/3k5/3aR4/9/5r3/5h3/9/3A1A3/5K3/2EC2E2 w - - 0 1" to listOf(25L, 424L, 9850L),
            "CRH1k1e2/3ca4/4ea3/9/2hr5/9/9/4E4/4A4/4KA3 w - - 0 1" to listOf(28L, 516L, 14808L),
            "R1H1k1e2/9/3aea3/9/2hr5/2E6/9/4E4/4A4/4KA3 w - - 0 1" to listOf(21L, 364L, 7626L),
            "C1hHk4/9/9/9/9/9/h1pp5/E3C4/9/3A1K3 w - - 0 1" to listOf(28L, 222L, 6241L),
            "4ka3/4a4/9/9/4H4/p8/9/4C3c/7h1/2EK5 w - - 0 1" to listOf(23L, 345L, 8124L),
            "2e1ka3/9/e3H4/4h4/9/9/9/4C4/2p6/2EK5 w - - 0 1" to listOf(21L, 195L, 3883L),
            "1C2ka3/9/C1Hae1h2/p3p3p/6p2/9/P3P3P/3AE4/3p2c2/c1EAK4 w - - 0 1" to listOf(30L, 830L, 22787L),
            "ChH1k1e2/c3a4/4ea3/9/2hr5/9/9/4C4/4A4/4KA3 w - - 0 1" to listOf(19L, 583L, 11714L)
        )
        for ((f, counts) in cases) {
            val s = fen(f)
            for (d in counts.indices) assertEquals("$f depth ${d + 1}", counts[d], perft(s, d + 1))
        }
    }
}
