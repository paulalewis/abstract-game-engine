package com.castlefrog.agl.domains.linesofaction

import com.castlefrog.agl.State

/**
 * Lines of Action position on an 8×8 board.
 *
 * A square is (x, y): x is the file a to h and y the rank 1 to 8, both 0-based. Black starts
 * on b1–g1 and b8–g8, white on a2–a7 and h2–h7, and the corners are empty. Black, player 0,
 * moves first.
 *
 * Threefold repetition uses [positionHistory].
 */
class LinesOfActionState(
    val board: Array<ByteArray> = initialBoard(),
    var agentTurn: Byte = TURN_BLACK,
    /**
     * [positionKey] of each earlier position since the last capture. The current position is
     * not included.
     */
    val positionHistory: MutableList<String> = mutableListOf()
) : State<LinesOfActionState> {

    companion object {
        const val SIZE = 8
        const val EMPTY: Byte = 0
        const val BLACK: Byte = 1
        const val WHITE: Byte = 2
        const val TURN_BLACK: Byte = 0
        const val TURN_WHITE: Byte = 1

        fun initialBoard(): Array<ByteArray> {
            val board = Array(SIZE) { ByteArray(SIZE) }
            for (i in 1 until SIZE - 1) {
                board[i][0] = BLACK
                board[i][SIZE - 1] = BLACK
                board[0][i] = WHITE
                board[SIZE - 1][i] = WHITE
            }
            return board
        }

        /** The square's algebraic name, such as `a1` or `h8`. */
        fun squareName(x: Int, y: Int): String = "${'a' + x}${y + 1}"

        /** The piece colour of [turn]: [BLACK] for player 0, [WHITE] for player 1. */
        fun colorOf(turn: Int): Byte = if (turn == TURN_BLACK.toInt()) BLACK else WHITE
    }

    override fun copy(): LinesOfActionState = LinesOfActionState(
        Array(SIZE) { board[it].copyOf() },
        agentTurn,
        positionHistory.toMutableList()
    )

    /** The pieces on every square and the player to move, as a string; equal keys are the same position. */
    fun positionKey(): String {
        val sb = StringBuilder(1 + SIZE * SIZE)
        sb.append(agentTurn.toInt())
        for (column in board) {
            for (square in column) {
                sb.append(square.toInt())
            }
        }
        return sb.toString()
    }

    fun get(x: Int, y: Int): Byte = board[x][y]

    fun set(x: Int, y: Int, value: Byte) {
        board[x][y] = value
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LinesOfActionState) return false
        if (agentTurn != other.agentTurn) return false
        if (positionHistory != other.positionHistory) return false
        for (i in 0 until SIZE) {
            if (!board[i].contentEquals(other.board[i])) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = agentTurn.toInt()
        result = 31 * result + positionHistory.hashCode()
        for (i in 0 until SIZE) {
            result = 31 * result + board[i].contentHashCode()
        }
        return result
    }

    /**
     * One line per rank, 8 at the top down to 1, with files a to h left to right. `b` is a
     * black piece, `w` a white one and `.` an empty square.
     */
    override fun toString(): String = (SIZE - 1 downTo 0).joinToString("\n") { y ->
        (0 until SIZE).joinToString(" ") { x ->
            when (board[x][y]) {
                BLACK -> "b"
                WHITE -> "w"
                else -> "."
            }
        }
    }
}
