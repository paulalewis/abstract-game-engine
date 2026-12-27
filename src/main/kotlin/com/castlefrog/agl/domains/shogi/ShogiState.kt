package com.castlefrog.agl.domains.shogi

import com.castlefrog.agl.State

/**
 * Shogi position: a 9×9 board, both players' hands, the side to move, and the earlier
 * positions of the game.
 *
 * Coordinates follow USI: x is the file minus one (file 1, on black's right, is x = 0) and
 * y is the rank letter's index (rank a, white's back rank, is y = 0). Black (sente, player 0)
 * starts on ranks g to i and moves toward y = 0.
 *
 * Pieces are signed bytes: positive = black, negative = white. Absolute values are [PAWN],
 * [LANCE], [KNIGHT], [SILVER], [GOLD], [BISHOP], [ROOK], [KING], and the promoted types
 * [PROMOTED_PAWN] (tokin), [PROMOTED_LANCE], [PROMOTED_KNIGHT], [PROMOTED_SILVER], [HORSE]
 * and [DRAGON], each the unpromoted type plus [PROMOTION_OFFSET].
 *
 * [hands] holds, for each player, the number of pieces in hand by unpromoted type ([PAWN]
 * to [ROOK]); index 0 and [KING] are unused.
 *
 * [positionHistory] holds the keys of every earlier position of the game, oldest first, not
 * including the current one. It is used for sennichite and the ply limit (its size is the
 * number of plies played). Keys are made by [ShogiSimulator.positionKey].
 */
class ShogiState(
    val board: Array<ByteArray> = initialBoard(),
    val hands: Array<IntArray> = Array(2) { IntArray(HAND_SIZE) },
    var agentTurn: Byte = TURN_BLACK,
    val positionHistory: MutableList<String> = ArrayList()
) : State<ShogiState> {

    companion object {
        const val SIZE = 9
        const val EMPTY: Byte = 0
        const val PAWN = 1
        const val LANCE = 2
        const val KNIGHT = 3
        const val SILVER = 4
        const val GOLD = 5
        const val BISHOP = 6
        const val ROOK = 7
        const val KING = 8
        const val PROMOTION_OFFSET = 8
        const val PROMOTED_PAWN = PAWN + PROMOTION_OFFSET
        const val PROMOTED_LANCE = LANCE + PROMOTION_OFFSET
        const val PROMOTED_KNIGHT = KNIGHT + PROMOTION_OFFSET
        const val PROMOTED_SILVER = SILVER + PROMOTION_OFFSET
        const val HORSE = BISHOP + PROMOTION_OFFSET
        const val DRAGON = ROOK + PROMOTION_OFFSET
        const val TURN_BLACK: Byte = 0
        const val TURN_WHITE: Byte = 1

        /** Size of each hand array: indices [PAWN] to [ROOK] are used. */
        const val HAND_SIZE = KING

        /**
         * Back rank L N S G K G S N L, bishop in front of the owner's left knight and rook in
         * front of the right knight, pawns on the third rank.
         */
        fun initialBoard(): Array<ByteArray> {
            val b = Array(SIZE) { ByteArray(SIZE) }
            val back = intArrayOf(LANCE, KNIGHT, SILVER, GOLD, KING, GOLD, SILVER, KNIGHT, LANCE)
            for (x in 0 until SIZE) {
                b[x][SIZE - 1] = back[x].toByte()
                b[x][0] = (-back[x]).toByte()
                b[x][SIZE - 3] = PAWN.toByte()
                b[x][2] = (-PAWN).toByte()
            }
            // Black's bishop on 8h, rook on 2h; white's bishop on 2b, rook on 8b.
            b[7][SIZE - 2] = BISHOP.toByte()
            b[1][SIZE - 2] = ROOK.toByte()
            b[1][1] = (-BISHOP).toByte()
            b[7][1] = (-ROOK).toByte()
            return b
        }

        fun type(piece: Byte): Int = kotlin.math.abs(piece.toInt())

        fun isPromoted(type: Int): Boolean = type > PROMOTION_OFFSET

        /** The type a piece reverts to when captured. */
        fun unpromoted(type: Int): Int = if (isPromoted(type)) type - PROMOTION_OFFSET else type

        /** Pawn, lance, knight, silver, bishop and rook promote; gold and king do not. */
        fun canPromote(type: Int): Boolean = type in PAWN..ROOK && type != GOLD

        internal fun pieceLetter(type: Int): Char = when (unpromoted(type)) {
            PAWN -> 'P'
            LANCE -> 'L'
            KNIGHT -> 'N'
            SILVER -> 'S'
            GOLD -> 'G'
            BISHOP -> 'B'
            ROOK -> 'R'
            KING -> 'K'
            else -> '?'
        }
    }

    override fun copy(): ShogiState = ShogiState(
        Array(SIZE) { board[it].copyOf() },
        Array(2) { hands[it].copyOf() },
        agentTurn,
        ArrayList(positionHistory)
    )

    fun isOnBoard(x: Int, y: Int): Boolean = x in 0 until SIZE && y in 0 until SIZE

    fun get(x: Int, y: Int): Byte = board[x][y]

    fun set(x: Int, y: Int, value: Byte) {
        board[x][y] = value
    }

    fun handCount(player: Int, type: Int): Int = hands[player][type]

    fun pieceBelongsToSide(piece: Byte, turn: Int): Boolean =
        if (turn == 0) piece > 0 else piece < 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ShogiState) return false
        if (agentTurn != other.agentTurn || positionHistory != other.positionHistory) return false
        for (p in 0 until 2) {
            if (!hands[p].contentEquals(other.hands[p])) return false
        }
        for (i in 0 until SIZE) {
            if (!board[i].contentEquals(other.board[i])) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = agentTurn.toInt()
        result = 31 * result + positionHistory.hashCode()
        for (p in 0 until 2) {
            result = 31 * result + hands[p].contentHashCode()
        }
        for (i in 0 until SIZE) {
            result = 31 * result + board[i].contentHashCode()
        }
        return result
    }

    /**
     * Ranks a (top) to i, files 9 (left) to 1, two characters a square: `+` before a promoted
     * piece, black in upper case, white in lower case, `.` for an empty square. The last line
     * gives the hands in SFEN form (count before letter, black upper case, `-` if both empty).
     */
    override fun toString(): String {
        val sb = StringBuilder()
        for (y in 0 until SIZE) {
            for (x in SIZE - 1 downTo 0) {
                val p = board[x][y]
                val t = type(p)
                sb.append(if (isPromoted(t)) '+' else ' ')
                sb.append(if (p == EMPTY) '.' else if (p > 0) pieceLetter(t) else pieceLetter(t).lowercaseChar())
            }
            sb.append('\n')
        }
        sb.append("hands ").append(sfenHands())
        return sb.toString()
    }

    private fun sfenHands(): String {
        val sb = StringBuilder()
        for (player in 0 until 2) {
            for (t in intArrayOf(ROOK, BISHOP, GOLD, SILVER, KNIGHT, LANCE, PAWN)) {
                val n = hands[player][t]
                if (n == 0) continue
                if (n > 1) sb.append(n)
                sb.append(if (player == 0) pieceLetter(t) else pieceLetter(t).lowercaseChar())
            }
        }
        return if (sb.isEmpty()) "-" else sb.toString()
    }
}
