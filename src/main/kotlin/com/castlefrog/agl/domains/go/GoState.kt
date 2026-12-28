package com.castlefrog.agl.domains.go

import com.castlefrog.agl.State

/**
 * Go position under Tromp–Taylor rules.
 *
 * Board cells: [LOCATION_EMPTY], [LOCATION_BLACK], [LOCATION_WHITE].
 * [positionHistory] is the sequence of whole-board colorings that have occurred
 * (positional superko). [consecutivePasses] counts successive passes (game ends at 2).
 */
class GoState(
    val boardSize: Int = DEFAULT_BOARD_SIZE,
    val board: Array<ByteArray> = Array(boardSize) { ByteArray(boardSize) },
    var agentTurn: Byte = TURN_BLACK,
    var consecutivePasses: Int = 0,
    var capturedByBlack: Int = 0,
    var capturedByWhite: Int = 0,
    positionHistory: List<GoBoardSnapshot> = emptyList()
) : State<GoState> {

    /**
     * The colorings that have occurred, oldest first. The list and its snapshots are
     * immutable, so [copy] shares them; a new coloring replaces the list with a longer one.
     * The constructor copies the list it is given.
     */
    var positionHistory: List<GoBoardSnapshot> = GoHistory.of(positionHistory)
        private set

    companion object {
        const val DEFAULT_BOARD_SIZE = 19
        const val LOCATION_EMPTY: Byte = 0
        const val LOCATION_BLACK: Byte = 1
        const val LOCATION_WHITE: Byte = 2
        const val TURN_BLACK: Byte = 0
        const val TURN_WHITE: Byte = 1
    }

    /** Copies the board; shares the immutable [positionHistory]. */
    override fun copy(): GoState = GoState(
        boardSize = boardSize,
        board = Array(boardSize) { board[it].copyOf() },
        agentTurn = agentTurn,
        consecutivePasses = consecutivePasses,
        capturedByBlack = capturedByBlack,
        capturedByWhite = capturedByWhite,
        positionHistory = positionHistory
    )

    fun isOnBoard(x: Int, y: Int): Boolean = x in 0 until boardSize && y in 0 until boardSize

    fun get(x: Int, y: Int): Byte = board[x][y]

    fun set(x: Int, y: Int, value: Byte) {
        board[x][y] = value
    }

    /** The current board coloring as an immutable snapshot. */
    fun boardSnapshot(): GoBoardSnapshot = GoBoardSnapshot.wrap(boardCells(), boardSize)

    /** A fresh flat copy of the board, indexed `x * boardSize + y`. */
    internal fun boardCells(): ByteArray {
        val cells = ByteArray(boardSize * boardSize)
        var i = 0
        for (x in 0 until boardSize) {
            System.arraycopy(board[x], 0, cells, i, boardSize)
            i += boardSize
        }
        return cells
    }

    /**
     * True if [snapshot] matches any coloring that has already occurred, including
     * the current board when it is not yet recorded in [positionHistory].
     */
    fun coloringHasOccurred(snapshot: GoBoardSnapshot): Boolean {
        if (positionHistory.contains(snapshot)) return true
        val current = boardSnapshot()
        return !isRecordedLast(current) && current == snapshot
    }

    /**
     * Records the current board if it is not already the last history entry.
     */
    fun recordCurrentColoring() {
        val current = boardSnapshot()
        if (!isRecordedLast(current)) {
            appendColoring(current)
        }
    }

    /** Whether [current], the current board, is the last entry of [positionHistory]. */
    private fun isRecordedLast(current: GoBoardSnapshot): Boolean =
        positionHistory.isNotEmpty() && positionHistory.last() == current

    internal fun appendColoring(snapshot: GoBoardSnapshot) {
        positionHistory = (positionHistory as GoHistory) + snapshot
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GoState) return false
        if (boardSize != other.boardSize || agentTurn != other.agentTurn) return false
        if (consecutivePasses != other.consecutivePasses) return false
        if (capturedByBlack != other.capturedByBlack || capturedByWhite != other.capturedByWhite) return false
        if (positionHistory != other.positionHistory) return false
        for (i in 0 until boardSize) {
            if (!board[i].contentEquals(other.board[i])) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = boardSize
        result = 31 * result + agentTurn
        result = 31 * result + consecutivePasses
        result = 31 * result + capturedByBlack
        result = 31 * result + capturedByWhite
        result = 31 * result + positionHistory.hashCode()
        for (i in 0 until boardSize) {
            result = 31 * result + board[i].contentHashCode()
        }
        return result
    }

    override fun toString(): String {
        val sb = StringBuilder()
        for (y in boardSize - 1 downTo 0) {
            for (x in 0 until boardSize) {
                when (board[x][y]) {
                    LOCATION_BLACK -> sb.append('X')
                    LOCATION_WHITE -> sb.append('O')
                    else -> sb.append('.')
                }
                if (x < boardSize - 1) sb.append(' ')
            }
            if (y > 0) sb.append('\n')
        }
        return sb.toString()
    }
}
