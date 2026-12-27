package com.castlefrog.agl.domains.amazons

import com.castlefrog.agl.State

/**
 * Game of the Amazons position on a 10×10 board.
 *
 * A square is (x, y): x is the file a to j and y the rank 1 to 10, both 0-based, held as
 * `board[x][y]`. White starts with amazons on a4, d1, g1 and j4, black on a7, d10, g10 and
 * j7. Each square holds [EMPTY], an amazon ([WHITE] or [BLACK]) or an [ARROW].
 *
 * The board and the player to move are the whole state: the game has no draw rules and no
 * turn that spans more than one action.
 */
class AmazonsState(
    val board: Array<ByteArray> = initialBoard(),
    var agentTurn: Byte = TURN_WHITE
) : State<AmazonsState> {

    companion object {
        const val SIZE = 10
        const val EMPTY: Byte = 0
        const val WHITE: Byte = 1
        const val BLACK: Byte = 2
        const val ARROW: Byte = 3
        const val TURN_WHITE: Byte = 0
        const val TURN_BLACK: Byte = 1

        fun isSquare(x: Int, y: Int): Boolean = x in 0 until SIZE && y in 0 until SIZE

        fun initialBoard(): Array<ByteArray> {
            val board = Array(SIZE) { ByteArray(SIZE) }
            for ((x, y) in listOf(0 to 3, 3 to 0, 6 to 0, 9 to 3)) {
                board[x][y] = WHITE
                board[x][SIZE - 1 - y] = BLACK
            }
            return board
        }

        /** The square's name, file then rank, such as `a1` or `j10`. */
        fun squareName(x: Int, y: Int): String = "${'a' + x}${y + 1}"
    }

    override fun copy(): AmazonsState = AmazonsState(Array(SIZE) { board[it].copyOf() }, agentTurn)

    fun get(x: Int, y: Int): Byte = board[x][y]

    fun set(x: Int, y: Int, value: Byte) {
        board[x][y] = value
    }

    /** The amazon of the player to move. */
    val ownAmazon: Byte get() = if (agentTurn == TURN_WHITE) WHITE else BLACK

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AmazonsState) return false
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
     * One line per rank, 10 at the top down to 1, with files a to j left to right.
     * `W` and `B` are amazons, `x` an arrow and `.` an empty square.
     */
    override fun toString(): String = (SIZE - 1 downTo 0).joinToString("\n") { y ->
        (0 until SIZE).joinToString(" ") { x ->
            when (board[x][y]) {
                WHITE -> "W"
                BLACK -> "B"
                ARROW -> "x"
                else -> "."
            }
        }
    }
}
