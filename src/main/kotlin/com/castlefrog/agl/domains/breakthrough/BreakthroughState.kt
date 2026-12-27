package com.castlefrog.agl.domains.breakthrough

import com.castlefrog.agl.State

/**
 * Breakthrough position on an 8×8 board.
 *
 * [board] is indexed `board[x][y]`: x is the file (a to h) and y the rank (1 to 8), both
 * 0-based. White's home rank is y = 0 and black's is y = [SIZE] - 1. White starts on ranks 1
 * and 2, black on ranks 7 and 8.
 */
class BreakthroughState(
    val board: Array<ByteArray> = initialBoard(),
    var agentTurn: Byte = TURN_WHITE
) : State<BreakthroughState> {

    companion object {
        const val SIZE = 8
        const val EMPTY: Byte = 0
        const val WHITE: Byte = 1
        const val BLACK: Byte = 2
        const val TURN_WHITE: Byte = 0
        const val TURN_BLACK: Byte = 1

        fun initialBoard(): Array<ByteArray> {
            val board = Array(SIZE) { ByteArray(SIZE) }
            for (x in 0 until SIZE) {
                board[x][0] = WHITE
                board[x][1] = WHITE
                board[x][SIZE - 2] = BLACK
                board[x][SIZE - 1] = BLACK
            }
            return board
        }

        /** The square's algebraic name, such as `a1` or `h8`. */
        fun squareName(x: Int, y: Int): String = "${'a' + x}${y + 1}"

        /** The piece belonging to player [agentTurn]: [WHITE] for 0, [BLACK] for 1. */
        fun pieceOf(agentTurn: Int): Byte = if (agentTurn == 0) WHITE else BLACK
    }

    override fun copy(): BreakthroughState = BreakthroughState(Array(SIZE) { board[it].copyOf() }, agentTurn)

    fun isOnBoard(x: Int, y: Int): Boolean = x in 0 until SIZE && y in 0 until SIZE

    fun get(x: Int, y: Int): Byte = board[x][y]

    fun set(x: Int, y: Int, value: Byte) {
        board[x][y] = value
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BreakthroughState) return false
        if (agentTurn != other.agentTurn) return false
        for (i in 0 until SIZE) {
            if (!board[i].contentEquals(other.board[i])) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = agentTurn.toInt()
        for (i in 0 until SIZE) {
            result = 31 * result + board[i].contentHashCode()
        }
        return result
    }

    /**
     * One line per rank, 8 at the top down to 1, files a to h left to right: `w` white,
     * `b` black, `.` empty.
     */
    override fun toString(): String = (SIZE - 1 downTo 0).joinToString("\n") { y ->
        (0 until SIZE).joinToString(" ") { x ->
            when (board[x][y]) {
                WHITE -> "w"
                BLACK -> "b"
                else -> "."
            }
        }
    }
}
