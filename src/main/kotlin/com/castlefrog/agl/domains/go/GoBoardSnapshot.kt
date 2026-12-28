package com.castlefrog.agl.domains.go

/**
 * An immutable whole-board coloring, as kept in [GoState.positionHistory] for positional
 * superko. Because nothing can change it, copies of a state share their snapshots.
 *
 * Cells hold [GoState.LOCATION_EMPTY], [GoState.LOCATION_BLACK] or [GoState.LOCATION_WHITE].
 * Two snapshots are equal when they have the same size and the same cells.
 */
class GoBoardSnapshot private constructor(private val cells: ByteArray, val boardSize: Int) {

    /** Zobrist hash of the cells, so superko scans compare a number before the boards. */
    internal val zobrist: Long = zobristOf(cells)

    /** The color at ([x], [y]). */
    fun get(x: Int, y: Int): Byte {
        require(x in 0 until boardSize && y in 0 until boardSize) { "Off the board: ($x, $y)" }
        return cells[x * boardSize + y]
    }

    /** A copy of the cells, row-major by x: point ([x], [y]) is at `x * boardSize + y`. */
    fun toByteArray(): ByteArray = cells.copyOf()

    internal fun contentEquals(other: ByteArray): Boolean = cells.contentEquals(other)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GoBoardSnapshot) return false
        return boardSize == other.boardSize && zobrist == other.zobrist && cells.contentEquals(other.cells)
    }

    override fun hashCode(): Int = (zobrist xor (zobrist ushr 32)).toInt()

    override fun toString(): String {
        val sb = StringBuilder()
        for (y in boardSize - 1 downTo 0) {
            for (x in 0 until boardSize) {
                when (cells[x * boardSize + y]) {
                    GoState.LOCATION_BLACK -> sb.append('X')
                    GoState.LOCATION_WHITE -> sb.append('O')
                    else -> sb.append('.')
                }
                if (x < boardSize - 1) sb.append(' ')
            }
            if (y > 0) sb.append('\n')
        }
        return sb.toString()
    }

    companion object {

        /**
         * A snapshot of a copy of [cells], laid out as [toByteArray] returns them. The
         * length must be the square of a board size of at least 1.
         */
        fun of(cells: ByteArray): GoBoardSnapshot {
            val size = boardSizeOf(cells.size)
            for (c in cells) {
                require(c == GoState.LOCATION_EMPTY || c == GoState.LOCATION_BLACK || c == GoState.LOCATION_WHITE) {
                    "Invalid cell value: $c"
                }
            }
            return GoBoardSnapshot(cells.copyOf(), size)
        }

        /** Takes ownership of [cells]: the caller must not change or hand out the array afterwards. */
        internal fun wrap(cells: ByteArray, boardSize: Int): GoBoardSnapshot = GoBoardSnapshot(cells, boardSize)

        private fun boardSizeOf(length: Int): Int {
            val size = Math.sqrt(length.toDouble()).toInt()
            for (candidate in maxOf(1, size - 1)..size + 1) {
                if (candidate * candidate == length) return candidate
            }
            throw IllegalArgumentException("Not a square board of side 1 or more: $length cells")
        }

        /**
         * The key of a stone of [color] on point [p]: a fixed 64-bit mix (SplitMix64's
         * finalizer) of the point and color. It needs no table, so it works for any board
         * size a [GoState] can have and any cell value, and gives the same hashes every run.
         */
        internal fun zobristKey(p: Int, color: Byte): Long {
            var z = (p.toLong() shl 8 or (color.toLong() and 0xFF)) * -0x61c8864680b583ebL
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            return z xor (z ushr 31)
        }

        internal fun zobristOf(cells: ByteArray): Long {
            var h = 0L
            for (p in cells.indices) {
                val c = cells[p]
                if (c != GoState.LOCATION_EMPTY) h = h xor zobristKey(p, c)
            }
            return h
        }
    }
}

/**
 * The immutable list behind [GoState.positionHistory]. [plus] copies the references,
 * not the snapshots, so states share every earlier board.
 */
internal class GoHistory private constructor(private val items: Array<GoBoardSnapshot>) :
    AbstractList<GoBoardSnapshot>(), RandomAccess {

    override val size: Int get() = items.size

    override fun get(index: Int): GoBoardSnapshot = items[index]

    operator fun plus(snapshot: GoBoardSnapshot): GoHistory {
        val grown = items.copyOf(items.size + 1)
        grown[items.size] = snapshot
        @Suppress("UNCHECKED_CAST")
        return GoHistory(grown as Array<GoBoardSnapshot>)
    }

    companion object {
        val EMPTY = GoHistory(emptyArray())

        /** [list] itself if it is already a [GoHistory], else an immutable copy of it. */
        fun of(list: List<GoBoardSnapshot>): GoHistory =
            list as? GoHistory ?: if (list.isEmpty()) EMPTY else GoHistory(list.toTypedArray())
    }
}
