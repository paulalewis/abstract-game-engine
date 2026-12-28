package com.castlefrog.agl.domains.chess

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Move generation against the published counts on the Chess Programming Wiki's "Perft Results"
 * page, kept shallow so the test stays fast. Perft counts every legal move; the positions are too
 * few plies deep for the fifty-move rule or threefold repetition to end them, so the public
 * [ChessSimulator.calculateLegalActions] and [ChessSimulator.stateTransition] give the same counts.
 */
class ChessPerftTest {

    private val simulator = ChessSimulator()

    /** A position in FEN. The halfmove clock and move number are ignored. */
    private fun fen(s: String): ChessState {
        val parts = s.split(" ")
        val board = Array(ChessState.SIZE) { ByteArray(ChessState.SIZE) }
        for ((i, row) in parts[0].split("/").withIndex()) {
            val y = ChessState.SIZE - 1 - i
            var x = 0
            for (c in row) {
                if (c.isDigit()) {
                    x += c - '0'
                } else {
                    val type = "PNBRQK".indexOf(c.uppercaseChar()) + 1
                    require(type > 0) { "bad piece $c in $s" }
                    board[x][y] = (if (c.isUpperCase()) type else -type).toByte()
                    x++
                }
            }
        }
        var castling = 0
        if ('K' in parts[2]) castling = castling or 0b0001
        if ('Q' in parts[2]) castling = castling or 0b0010
        if ('k' in parts[2]) castling = castling or 0b0100
        if ('q' in parts[2]) castling = castling or 0b1000
        val enPassantX = if (parts[3] == "-") -1 else parts[3][0] - 'a'
        val turn = if (parts[1] == "w") ChessState.TURN_WHITE else ChessState.TURN_BLACK
        return ChessState(board, turn, castling, enPassantX)
    }

    private fun perft(state: ChessState, depth: Int): Long {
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

    private fun assertPerft(fen: String, vararg counts: Long) {
        val state = fen(fen)
        for (d in counts.indices) assertEquals("$fen depth ${d + 1}", counts[d], perft(state, d + 1))
    }

    @Test
    fun kiwipete() = assertPerft(
        "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq -",
        48, 2039, 97862
    )

    @Test
    fun position3() = assertPerft("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 14, 191, 2812, 43238)

    @Test
    fun position4() = assertPerft("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 6, 264, 9467)

    @Test
    fun position4Mirrored() = assertPerft("r2q1rk1/pP1p2pp/Q4n2/bbp1p3/Np6/1B3NBn/pPPP1PPP/R3K2R b KQ - 0 1", 6, 264, 9467)

    @Test
    fun position5() = assertPerft("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 44, 1486, 62379)

    @Test
    fun position6() = assertPerft(
        "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10",
        46, 2079, 89890
    )
}
