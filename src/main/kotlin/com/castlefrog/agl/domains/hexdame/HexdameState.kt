package com.castlefrog.agl.domains.hexdame

import com.castlefrog.agl.State
import kotlin.math.abs

/**
 * Hexdame position on a hexagonal board of 61 cells, 5 to a side.
 *
 * A cell is (x, y): x is the letter file a to i and y the number file 1 to 9, both 0-based.
 * Each file is a line of cells running obliquely across the hexagon. The cells on the board
 * are those with `|x - y| <= 4`, held in a 9×9 array whose other entries are unused. The six
 * neighbours of a cell are (±1, 0), (0, ±1) and (+1, +1), (-1, -1). White's corner is a1 =
 * (0, 0) and black's is i9 = (8, 8).
 *
 * White's back rank is the 9 cells with x = 0 or y = 0, and black's the 9 with x = 8 or
 * y = 8. White starts with a man on each cell with x and y both at most 3 (a1 to d4), and
 * black on each with x and y both at least 5 (f6 to i9).
 *
 * When [mustContinueFromX] is non-negative, that piece must continue a multi-jump. Cells in
 * [pendingCaptures] still hold the jumped pieces until the sequence ends.
 *
 * The draw rules use [positionHistory] and [kingMoveCount]. They change only when a turn
 * ends, never in the middle of a multi-jump.
 */
class HexdameState(
    val board: Array<ByteArray> = initialBoard(),
    var agentTurn: Byte = TURN_WHITE,
    var mustContinueFromX: Int = -1,
    var mustContinueFromY: Int = -1,
    val pendingCaptures: MutableSet<Int> = mutableSetOf(),
    /**
     * [positionKey] of each earlier position, at the start of a turn, since the last man
     * move or capture. The current position is not included.
     */
    val positionHistory: MutableList<String> = mutableListOf(),
    /** Plies in a row that were king moves without a capture. */
    var kingMoveCount: Int = 0
) : State<HexdameState> {

    companion object {
        /** Width of the array holding the board: the number of letter and number files. */
        const val SIZE = 9

        /** Cells along each side of the hexagon. */
        const val SIDE = 5
        const val EMPTY: Byte = 0
        const val WHITE_MAN: Byte = 1
        const val WHITE_KING: Byte = 2
        const val BLACK_MAN: Byte = 3
        const val BLACK_KING: Byte = 4
        const val TURN_WHITE: Byte = 0
        const val TURN_BLACK: Byte = 1

        fun isCell(x: Int, y: Int): Boolean = x in 0 until SIZE && y in 0 until SIZE && abs(x - y) < SIDE

        fun initialBoard(): Array<ByteArray> {
            val board = Array(SIZE) { ByteArray(SIZE) }
            for (x in 0 until SIZE) {
                for (y in 0 until SIZE) {
                    when {
                        x <= 3 && y <= 3 -> board[x][y] = WHITE_MAN
                        x >= 5 && y >= 5 -> board[x][y] = BLACK_MAN
                    }
                }
            }
            return board
        }

        /** The cell's MindSports name, letter then number, such as `a1` or `i9`. */
        fun cellName(x: Int, y: Int): String = "${'a' + x}${y + 1}"

        fun captureKey(x: Int, y: Int): Int = x * SIZE + y
    }

    override fun copy(): HexdameState = HexdameState(
        Array(SIZE) { board[it].copyOf() },
        agentTurn,
        mustContinueFromX,
        mustContinueFromY,
        pendingCaptures.toMutableSet(),
        positionHistory.toMutableList(),
        kingMoveCount
    )

    /** The pieces on every cell and the player to move, as a string; equal keys are the same position. */
    fun positionKey(): String {
        val sb = StringBuilder(1 + SIZE * SIZE)
        sb.append(agentTurn.toInt())
        for (column in board) {
            for (cell in column) {
                sb.append(cell.toInt())
            }
        }
        return sb.toString()
    }

    fun isOnBoard(x: Int, y: Int): Boolean = isCell(x, y)

    fun get(x: Int, y: Int): Byte = board[x][y]

    fun set(x: Int, y: Int, value: Byte) {
        board[x][y] = value
    }

    fun isWhitePiece(p: Byte): Boolean = p == WHITE_MAN || p == WHITE_KING

    fun isBlackPiece(p: Byte): Boolean = p == BLACK_MAN || p == BLACK_KING

    fun isKing(p: Byte): Boolean = p == WHITE_KING || p == BLACK_KING

    fun isPendingCapture(x: Int, y: Int): Boolean = pendingCaptures.contains(captureKey(x, y))

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HexdameState) return false
        if (agentTurn != other.agentTurn) return false
        if (mustContinueFromX != other.mustContinueFromX || mustContinueFromY != other.mustContinueFromY) return false
        if (pendingCaptures != other.pendingCaptures) return false
        if (positionHistory != other.positionHistory || kingMoveCount != other.kingMoveCount) return false
        for (i in 0 until SIZE) {
            if (!board[i].contentEquals(other.board[i])) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = agentTurn.toInt()
        result = 31 * result + mustContinueFromX
        result = 31 * result + mustContinueFromY
        result = 31 * result + pendingCaptures.hashCode()
        result = 31 * result + positionHistory.hashCode()
        result = 31 * result + kingMoveCount
        for (i in 0 until SIZE) {
            result = 31 * result + board[i].contentHashCode()
        }
        return result
    }

    /**
     * One line per number file, 9 at the top down to 1, with letter files a to i left to right.
     * `w` and `b` are men, `W` and `B` kings, `.` an empty cell, and a space a position off the
     * board. Trailing spaces are dropped.
     */
    override fun toString(): String = (SIZE - 1 downTo 0).joinToString("\n") { y ->
        val sb = StringBuilder()
        for (x in 0 until SIZE) {
            sb.append(
                when {
                    !isCell(x, y) -> ' '
                    board[x][y] == WHITE_MAN -> 'w'
                    board[x][y] == WHITE_KING -> 'W'
                    board[x][y] == BLACK_MAN -> 'b'
                    board[x][y] == BLACK_KING -> 'B'
                    else -> '.'
                }
            )
            if (x < SIZE - 1) sb.append(' ')
        }
        sb.toString().trimEnd()
    }
}
