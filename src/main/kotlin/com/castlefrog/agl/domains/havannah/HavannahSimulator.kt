package com.castlefrog.agl.domains.havannah

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.domains.nextPlayerTurnSequential
import com.castlefrog.agl.requireLegalAction

class HavannahSimulator(
    val base: Int = 10,
    val pieRule: Boolean = true
) : Simulator<HavannahState, HavannahAction> {

    init {
        if (base !in MIN_BASE..MAX_BASE) {
            throw IllegalArgumentException("Invalid base: $base")
        }
    }

    private val size = 2 * base - 1
    private val actions: Array<Array<HavannahAction>> = HavannahAction.generateActions(size)

    /** Number of cells in the square array behind the hexagon; cell (x, y) has index x * size + y. */
    private val cellCount = size * size

    /** True for each cell index that is a cell of the hexagon. */
    private val onBoard = BooleanArray(cellCount)

    /** On-board cell indices in the order the win check scans them: y outer, x inner. */
    private val boardCells: IntArray

    /** Per cell, bit k (0..5) for corner k and bit 6 + k for side k; 0 for inner cells. */
    private val edgeMask = IntArray(cellCount)

    /** Per cell, its on-board neighbours at [cell * 6] onward; [neighbourCount] says how many. */
    private val neighbours = IntArray(cellCount * 6)
    private val neighbourCount = IntArray(cellCount)

    init {
        for (x in 0 until size) {
            for (y in 0 until size) {
                onBoard[x * size + y] = isOnBoard(x, y)
            }
        }
        val cells = ArrayList<Int>()
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (onBoard[x * size + y]) {
                    cells.add(x * size + y)
                }
            }
        }
        boardCells = cells.toIntArray()

        val corners = arrayOf(
            0 to 0, 0 to base - 1, base - 1 to 0,
            base - 1 to size - 1, size - 1 to base - 1, size - 1 to size - 1
        )
        for ((k, corner) in corners.withIndex()) {
            edgeMask[corner.first * size + corner.second] = 1 shl k
        }
        for (i in 0..base - 3) {
            val sides = arrayOf(
                0 to i + 1, i + 1 to 0, i + 1 to base + i,
                base + i to size - 1, size - 1 to base + i, base + i to i + 1
            )
            for ((k, side) in sides.withIndex()) {
                edgeMask[side.first * size + side.second] = 1 shl (k + 6)
            }
        }

        for (cell in boardCells) {
            val x = cell / size
            val y = cell % size
            for ((dx, dy) in NEIGHBOUR_OFFSETS) {
                val xi = x + dx
                val yi = y + dy
                if (isOnBoard(xi, yi)) {
                    neighbours[cell * 6 + neighbourCount[cell]] = xi * size + yi
                    neighbourCount[cell] += 1
                }
            }
        }
    }

    override val initialState: HavannahState
        get() = HavannahState(base, Array(2 * base - 1) { ByteArray(2 * base - 1) }, HavannahState.TURN_BLACK)

    override fun calculateRewards(state: HavannahState): IntArray {
        // Scratch memory is local to the call so one simulator can be shared across threads.
        val board = ByteArray(cellCount)
        for (x in 0 until size) {
            val column = state.locations[x]
            for (y in 0 until size) {
                if (onBoard[x * size + y]) {
                    board[x * size + y] = column[y]
                }
            }
        }
        val visited = BooleanArray(cellCount)
        val stack = IntArray(cellCount)

        // A group of one colour touching two corners is a bridge, three sides a fork.
        for (cell in boardCells) {
            val stone = board[cell]
            if (stone != HavannahState.LOCATION_EMPTY && !visited[cell]) {
                val mask = floodEdgeMask(cell, board, visited, stack, stone, matchStone = true)
                if (Integer.bitCount(mask and CORNER_BITS) >= 2 || Integer.bitCount(mask shr 6) >= 3) {
                    return if (stone == HavannahState.LOCATION_BLACK) {
                        AdversarialRewards.firstPlayerWins()
                    } else {
                        AdversarialRewards.secondPlayerWins()
                    }
                }
            }
        }

        val moverStone = (nextPlayerTurnSequential(state.agentTurn.toInt(), NUMBER_OF_PLAYERS) + 1).toByte()
        val moverWins = if (moverStone == HavannahState.LOCATION_BLACK) {
            AdversarialRewards.firstPlayerWins()
        } else {
            AdversarialRewards.secondPlayerWins()
        }

        // A ring: an area of cells that are not the mover's stones, touching no corner or side.
        visited.fill(false)
        for (cell in boardCells) {
            if (board[cell] != moverStone && !visited[cell]) {
                if (floodEdgeMask(cell, board, visited, stack, moverStone, matchStone = false) == 0) {
                    return moverWins
                }
            }
        }

        // The check above misses a ring whose enclosed cells all hold the mover's stones. Every
        // such cell has six neighbours holding the mover's stones, and those six form a ring.
        for (cell in boardCells) {
            if (isSurroundedBy(cell, moverStone, board)) {
                return moverWins
            }
        }
        return AdversarialRewards.neutral()
    }

    override fun calculateLegalActions(state: HavannahState): List<Set<HavannahAction>> {
        val legalActions = arrayListOf<MutableSet<HavannahAction>>(mutableSetOf(), mutableSetOf())
        val rewards = calculateRewards(state)
        if (rewards.contentEquals(AdversarialRewards.neutral())) {
            var count = 0
            var tempAction: HavannahAction? = null
            for (y in 0 until size) {
                val xMin = if (y >= state.base) y - state.base + 1 else 0
                val xMax = if (y >= state.base) size else state.base + y

                for (x in xMin until xMax) {
                    if (state.isLocationEmpty(x, y)) {
                        legalActions[state.agentTurn.toInt()].add(actions[x][y])
                    } else if (pieRule && count == 0 && state.agentTurn == HavannahState.TURN_WHITE) {
                        count = 1
                        tempAction = actions[x][y]
                    } else if (pieRule && count == 1 && state.agentTurn == HavannahState.TURN_WHITE) {
                        count = 2
                        tempAction = null
                    }
                }
            }
            if (tempAction != null) {
                legalActions[state.agentTurn.toInt()].add(tempAction)
            }
        }
        return legalActions
    }

    override fun isLegalAction(state: HavannahState, agentTurn: Int, action: HavannahAction): Boolean {
        if (agentTurn != state.agentTurn.toInt()) {
            return false
        }
        val x = action.x.toInt()
        val y = action.y.toInt()
        if (!isOnBoard(x, y)) {
            return false
        }
        if (!state.isLocationEmpty(x, y) && !isSwapAllowed(state)) {
            return false
        }
        return calculateRewards(state).contentEquals(AdversarialRewards.neutral())
    }

    override fun stateTransition(state: HavannahState, actions: List<HavannahAction?>): HavannahState {
        val agentTurn = state.agentTurn.toInt()
        val action = requireLegalAction(actions, agentTurn, state) { isLegalAction(state, agentTurn, it) }
        val nextState = state.copy()
        nextState.locations[action.x.toInt()][action.y.toInt()] = (nextState.agentTurn + 1).toByte()
        nextState.agentTurn = nextPlayerTurnSequential(nextState.agentTurn.toInt(), NUMBER_OF_PLAYERS).toByte()
        return nextState
    }

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    /** True if ([x], [y]) is a cell of the hexagon, the cells [calculateLegalActions] scans. */
    private fun isOnBoard(x: Int, y: Int): Boolean {
        if (x !in 0 until size || y !in 0 until size) {
            return false
        }
        return if (y < base) x < base + y else x > y - base
    }

    /**
     * True if white may take black's stone under the pie rule: the rule is on, it is white's
     * turn, and exactly one cell of the hexagon holds a stone.
     */
    private fun isSwapAllowed(state: HavannahState): Boolean {
        if (!pieRule || state.agentTurn != HavannahState.TURN_WHITE) {
            return false
        }
        var count = 0
        for (y in 0 until size) {
            val xMin = if (y >= state.base) y - state.base + 1 else 0
            val xMax = if (y >= state.base) size else state.base + y
            for (x in xMin until xMax) {
                if (!state.isLocationEmpty(x, y)) {
                    count += 1
                    if (count > 1) {
                        return false
                    }
                }
            }
        }
        return count == 1
    }

    /**
     * Flood-fills from [start] over cells that hold [stone] if [matchStone], or that do not if not,
     * marking them in [visited]; returns the OR of their edge masks. [stack] is scratch space.
     */
    private fun floodEdgeMask(
        start: Int,
        board: ByteArray,
        visited: BooleanArray,
        stack: IntArray,
        stone: Byte,
        matchStone: Boolean
    ): Int {
        var mask = 0
        var top = 0
        stack[top++] = start
        visited[start] = true
        while (top > 0) {
            val cell = stack[--top]
            mask = mask or edgeMask[cell]
            val first = cell * 6
            for (n in first until first + neighbourCount[cell]) {
                val next = neighbours[n]
                if (!visited[next] && (board[next] == stone) == matchStone) {
                    visited[next] = true
                    stack[top++] = next
                }
            }
        }
        return mask
    }

    /** True if [cell] has six on-board neighbours and all hold [stone]. */
    private fun isSurroundedBy(cell: Int, stone: Byte, board: ByteArray): Boolean {
        if (neighbourCount[cell] != 6) {
            return false
        }
        val first = cell * 6
        for (n in first until first + 6) {
            if (board[neighbours[n]] != stone) {
                return false
            }
        }
        return true
    }

    companion object {
        private const val NUMBER_OF_PLAYERS = 2
        private const val MIN_BASE = 2
        /** Largest base whose coordinates (0 until 2 * base - 1) fit in [HavannahAction]'s signed bytes. */
        private const val MAX_BASE = (Byte.MAX_VALUE + 2) / 2

        /** Corner bits of an edge mask. */
        private const val CORNER_BITS = 0x3F

        /** (dx, dy) of the six neighbours of a cell. */
        private val NEIGHBOUR_OFFSETS = arrayOf(-1 to -1, -1 to 0, 0 to -1, 0 to 1, 1 to 0, 1 to 1)
    }
}
