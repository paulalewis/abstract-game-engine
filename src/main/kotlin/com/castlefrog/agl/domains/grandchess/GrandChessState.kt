package com.castlefrog.agl.domains.grandchess

import com.castlefrog.agl.State

/**
 * Grand Chess position on a 10×10 board.
 *
 * Pieces are signed bytes: positive = white, negative = black. Absolute values: [PAWN],
 * [KNIGHT], [BISHOP], [ROOK], [QUEEN], [KING], [MARSHAL] (rook + knight) and [CARDINAL]
 * (bishop + knight).
 *
 * [enPassantX] is the file of a pawn that has just moved two squares (-1 if none); the
 * capture square is implied by [agentTurn].
 *
 * There is no castling, so there are no castling rights. The pieces a pawn may promote to
 * are not stored: they are the mover's pieces missing from the board (see
 * [GrandChessSimulator.promotionChoices]).
 *
 * [halfmoveClock] implements the fifty-move rule and [positionHistory] threefold
 * repetition, as in chess.
 */
class GrandChessState(
    val board: Array<ByteArray> = initialBoard(),
    var agentTurn: Byte = TURN_WHITE,
    var enPassantX: Int = -1,
    /**
     * Number of half-moves (plies) since the last pawn move or capture. When it reaches 100,
     * [GrandChessSimulator] treats the position as a draw (neutral rewards, no legal actions).
     */
    var halfmoveClock: Int = 0,
    /**
     * Position keys of the earlier positions since the last pawn move or capture, oldest
     * first, not including the current position. When the current position's key already
     * occurs twice, the position has occurred three times and [GrandChessSimulator] treats it
     * as a draw. Keys are made by [GrandChessSimulator.positionKey].
     */
    val positionHistory: MutableList<String> = ArrayList()
) : State<GrandChessState> {

    companion object {
        const val SIZE = 10
        const val EMPTY: Byte = 0
        const val PAWN = 1
        const val KNIGHT = 2
        const val BISHOP = 3
        const val ROOK = 4
        const val QUEEN = 5
        const val KING = 6
        const val MARSHAL = 7
        const val CARDINAL = 8
        const val TURN_WHITE: Byte = 0
        const val TURN_BLACK: Byte = 1

        /**
         * Rooks alone on the back rank in the corners; knight, bishop, queen, king, marshal,
         * cardinal, bishop, knight on files b to i of the second rank; pawns on the third.
         */
        fun initialBoard(): Array<ByteArray> {
            val b = Array(SIZE) { ByteArray(SIZE) }
            val second = intArrayOf(KNIGHT, BISHOP, QUEEN, KING, MARSHAL, CARDINAL, BISHOP, KNIGHT)
            for (x in 0 until SIZE) {
                b[x][2] = PAWN.toByte()
                b[x][SIZE - 3] = (-PAWN).toByte()
            }
            for (x in 1..8) {
                b[x][1] = second[x - 1].toByte()
                b[x][SIZE - 2] = (-second[x - 1]).toByte()
            }
            for (x in intArrayOf(0, SIZE - 1)) {
                b[x][0] = ROOK.toByte()
                b[x][SIZE - 1] = (-ROOK).toByte()
            }
            return b
        }

        fun isWhite(piece: Byte): Boolean = piece > 0
        fun isBlack(piece: Byte): Boolean = piece < 0
        fun type(piece: Byte): Int = kotlin.math.abs(piece.toInt())
    }

    override fun copy(): GrandChessState = GrandChessState(
        Array(SIZE) { board[it].copyOf() },
        agentTurn,
        enPassantX,
        halfmoveClock,
        ArrayList(positionHistory)
    )

    fun isOnBoard(x: Int, y: Int): Boolean = x in 0 until SIZE && y in 0 until SIZE

    fun get(x: Int, y: Int): Byte = board[x][y]

    fun set(x: Int, y: Int, value: Byte) {
        board[x][y] = value
    }

    fun pieceBelongsToSide(piece: Byte, turn: Int): Boolean =
        if (turn == 0) isWhite(piece) else isBlack(piece)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GrandChessState) return false
        if (agentTurn != other.agentTurn || enPassantX != other.enPassantX) return false
        if (halfmoveClock != other.halfmoveClock || positionHistory != other.positionHistory) return false
        for (i in 0 until SIZE) {
            if (!board[i].contentEquals(other.board[i])) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = agentTurn.toInt()
        result = 31 * result + enPassantX
        result = 31 * result + halfmoveClock
        result = 31 * result + positionHistory.hashCode()
        for (i in 0 until SIZE) {
            result = 31 * result + board[i].contentHashCode()
        }
        return result
    }

    /** Ranks from 10 down to 1, files a to j; white in upper case, `.` for an empty square. */
    override fun toString(): String {
        val sb = StringBuilder()
        for (y in SIZE - 1 downTo 0) {
            for (x in 0 until SIZE) {
                sb.append(pieceChar(board[x][y]))
                if (x < SIZE - 1) sb.append(' ')
            }
            if (y > 0) sb.append('\n')
        }
        return sb.toString()
    }

    private fun pieceChar(p: Byte): Char {
        val c = when (type(p)) {
            PAWN -> 'p'
            KNIGHT -> 'n'
            BISHOP -> 'b'
            ROOK -> 'r'
            QUEEN -> 'q'
            KING -> 'k'
            MARSHAL -> 'm'
            CARDINAL -> 'c'
            else -> '.'
        }
        return if (isWhite(p)) c.uppercaseChar() else c
    }
}
