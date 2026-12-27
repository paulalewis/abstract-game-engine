package com.castlefrog.agl.domains.xiangqi

import com.castlefrog.agl.State

/**
 * Xiangqi position: a board of 9 files by 10 ranks, the side to move, the plies played, and
 * the earlier positions since the last irreversible move.
 *
 * Coordinates follow ICCS: x is the file (a = 0, on Red's left) and y the rank counted from
 * Red's side (0 to 9). Red (player 0) starts on ranks 0 to 3; the river lies between ranks 4
 * and 5. Each palace is files d to f (x 3 to 5) on its owner's first three ranks.
 *
 * Pieces are signed bytes: positive = Red, negative = Black. Absolute values are [GENERAL],
 * [ADVISOR], [ELEPHANT], [HORSE], [CHARIOT], [CANNON] and [SOLDIER].
 *
 * [plies] counts every ply of the game, for the ply limit. [positionHistory] holds the keys
 * of the earlier positions since the last capture or forward soldier step, oldest first, not
 * including the current one, for repetition. Keys are made by [XiangqiSimulator.positionKey].
 */
class XiangqiState(
    val board: Array<ByteArray> = initialBoard(),
    var agentTurn: Byte = TURN_RED,
    var plies: Int = 0,
    val positionHistory: MutableList<String> = ArrayList()
) : State<XiangqiState> {

    companion object {
        const val FILES = 9
        const val RANKS = 10
        const val EMPTY: Byte = 0
        const val GENERAL = 1
        const val ADVISOR = 2
        const val ELEPHANT = 3
        const val HORSE = 4
        const val CHARIOT = 5
        const val CANNON = 6
        const val SOLDIER = 7
        const val TURN_RED: Byte = 0
        const val TURN_BLACK: Byte = 1

        /**
         * Rank 0: chariot, horse, elephant, advisor, general, advisor, elephant, horse,
         * chariot; cannons on b2 and h2; soldiers on a3, c3, e3, g3 and i3. Black mirrors
         * this on ranks 9, 7 and 6.
         */
        fun initialBoard(): Array<ByteArray> {
            val b = Array(FILES) { ByteArray(RANKS) }
            val back = intArrayOf(CHARIOT, HORSE, ELEPHANT, ADVISOR, GENERAL, ADVISOR, ELEPHANT, HORSE, CHARIOT)
            for (x in 0 until FILES) {
                b[x][0] = back[x].toByte()
                b[x][RANKS - 1] = (-back[x]).toByte()
            }
            for (x in intArrayOf(1, 7)) {
                b[x][2] = CANNON.toByte()
                b[x][RANKS - 3] = (-CANNON).toByte()
            }
            for (x in 0 until FILES step 2) {
                b[x][3] = SOLDIER.toByte()
                b[x][RANKS - 4] = (-SOLDIER).toByte()
            }
            return b
        }

        fun type(piece: Byte): Int = kotlin.math.abs(piece.toInt())

        /** Letters as in Xiangqi FEN: k general, a advisor, e elephant, h horse, r chariot, c cannon, p soldier. */
        internal fun pieceLetter(type: Int): Char = when (type) {
            GENERAL -> 'K'
            ADVISOR -> 'A'
            ELEPHANT -> 'E'
            HORSE -> 'H'
            CHARIOT -> 'R'
            CANNON -> 'C'
            SOLDIER -> 'P'
            else -> '?'
        }
    }

    override fun copy(): XiangqiState = XiangqiState(
        Array(FILES) { board[it].copyOf() },
        agentTurn,
        plies,
        ArrayList(positionHistory)
    )

    fun isOnBoard(x: Int, y: Int): Boolean = x in 0 until FILES && y in 0 until RANKS

    fun get(x: Int, y: Int): Byte = board[x][y]

    fun set(x: Int, y: Int, value: Byte) {
        board[x][y] = value
    }

    fun pieceBelongsToSide(piece: Byte, turn: Int): Boolean =
        if (turn == 0) piece > 0 else piece < 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is XiangqiState) return false
        if (agentTurn != other.agentTurn || plies != other.plies || positionHistory != other.positionHistory) return false
        for (i in 0 until FILES) {
            if (!board[i].contentEquals(other.board[i])) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = agentTurn.toInt()
        result = 31 * result + plies
        result = 31 * result + positionHistory.hashCode()
        for (i in 0 until FILES) {
            result = 31 * result + board[i].contentHashCode()
        }
        return result
    }

    /**
     * Ranks 9 (top, Black's side) to 0, files a (left) to i, one character a point: Red in
     * upper case, Black in lower case, `.` for an empty point.
     */
    override fun toString(): String {
        val sb = StringBuilder()
        for (y in RANKS - 1 downTo 0) {
            for (x in 0 until FILES) {
                val p = board[x][y]
                sb.append(
                    when {
                        p == EMPTY -> '.'
                        p > 0 -> pieceLetter(type(p))
                        else -> pieceLetter(type(p)).lowercaseChar()
                    }
                )
            }
            if (y > 0) sb.append('\n')
        }
        return sb.toString()
    }
}
