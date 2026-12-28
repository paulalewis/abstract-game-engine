package com.castlefrog.agl.domains.havannah

import com.castlefrog.agl.domains.AdversarialRewards
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import kotlin.random.Random

/**
 * Checks [HavannahSimulator.calculateRewards] against [ReferenceWinCheck], a copy of the win check
 * it replaced, which scanned coordinate lists for every visited cell.
 */
class HavannahWinCheckTest {

    @Test
    fun agreesWithReferenceOnRandomGameStates() {
        for (base in listOf(3, 5, 8, 10)) {
            val simulator = HavannahSimulator(base = base)
            val reference = ReferenceWinCheck(base)
            val random = Random(base.toLong())
            var checked = 0
            repeat(GAMES) {
                var state = simulator.initialState
                // Play past the end of the game by placing stones directly, so states holding
                // wins of every kind, for either player and either turn, are checked too.
                while (true) {
                    assertAgrees(simulator, reference, state)
                    checked += 1
                    val empty = emptyCells(state)
                    if (empty.isEmpty()) {
                        break
                    }
                    val (x, y) = empty[random.nextInt(empty.size)]
                    state = state.copy()
                    state.locations[x][y] = (state.agentTurn + 1).toByte()
                    state.agentTurn = (1 - state.agentTurn).toByte()
                }
            }
            check(checked > 0)
        }
    }

    @Test
    fun agreesWithReferenceOnRandomBoards() {
        for (base in listOf(4, 6, 10)) {
            val simulator = HavannahSimulator(base = base)
            val reference = ReferenceWinCheck(base)
            val random = Random(100L + base)
            val size = 2 * base - 1
            repeat(BOARDS) {
                val fill = random.nextDouble()
                val locations = Array(size) { ByteArray(size) }
                for (y in 0 until size) {
                    val xMin = if (y >= base) y - base + 1 else 0
                    val xMax = if (y >= base) size else base + y
                    for (x in xMin until xMax) {
                        if (random.nextDouble() < fill) {
                            locations[x][y] = (1 + random.nextInt(2)).toByte()
                        }
                    }
                }
                val state = HavannahState(base, locations, random.nextInt(2).toByte())
                assertAgrees(simulator, reference, state)
            }
        }
    }

    private fun assertAgrees(simulator: HavannahSimulator, reference: ReferenceWinCheck, state: HavannahState) {
        val before = state.copy()
        assertArrayEquals(state.toString(), reference.calculateRewards(state), simulator.calculateRewards(state))
        check(state == before) { "calculateRewards changed its input" }
    }

    private fun emptyCells(state: HavannahState): List<Pair<Int, Int>> {
        val base = state.base
        val size = 2 * base - 1
        val cells = ArrayList<Pair<Int, Int>>()
        for (y in 0 until size) {
            val xMin = if (y >= base) y - base + 1 else 0
            val xMax = if (y >= base) size else base + y
            for (x in xMin until xMax) {
                if (state.isLocationEmpty(x, y)) {
                    cells.add(x to y)
                }
            }
        }
        return cells
    }

    /** The win check as it was before the per-cell tables, kept to compare against. */
    private class ReferenceWinCheck(val base: Int) {
        private val size = 2 * base - 1

        private val corners = arrayOf(
            intArrayOf(0, 0), intArrayOf(0, base - 1), intArrayOf(base - 1, 0),
            intArrayOf(base - 1, size - 1), intArrayOf(size - 1, base - 1), intArrayOf(size - 1, size - 1)
        )

        private val sides: Array<Array<IntArray>> = Array(6) { Array(base - 2) { IntArray(2) } }.also { sides ->
            for (i in 0..base - 3) {
                sides[0][i][0] = 0
                sides[0][i][1] = i + 1
                sides[1][i][0] = i + 1
                sides[1][i][1] = 0
                sides[2][i][0] = i + 1
                sides[2][i][1] = base + i
                sides[3][i][0] = base + i
                sides[3][i][1] = size - 1
                sides[4][i][0] = size - 1
                sides[4][i][1] = base + i
                sides[5][i][0] = base + i
                sides[5][i][1] = i + 1
            }
        }

        fun calculateRewards(state: HavannahState): IntArray {
            val visited = Array(size) { BooleanArray(size) }
            for (y in 0 until size) {
                for (x in 0 until size) {
                    if (!state.isLocationEmpty(x, y) && !visited[x][y]) {
                        var result = dfsCornersSides(x, y, state, visited)
                        var nCorners = 0
                        for (k in 0..5) {
                            if (result % 2 == 1) {
                                nCorners += 1
                            }
                            result = result shr 1
                        }
                        var nSides = 0
                        for (k in 0..5) {
                            if (result % 2 == 1) {
                                nSides += 1
                            }
                            result = result shr 1
                        }
                        if (nCorners >= 2 || nSides >= 3) {
                            return if (state.locations[x][y] == HavannahState.LOCATION_BLACK) {
                                AdversarialRewards.firstPlayerWins()
                            } else {
                                AdversarialRewards.secondPlayerWins()
                            }
                        }
                    }
                }
            }

            val otherState = state.copy()
            for (y in otherState.locations.indices) {
                val xMin = if (y >= state.base) y - state.base + 1 else 0
                val xMax = if (y >= state.base) size else state.base + y
                for (x in xMin until xMax) {
                    if (otherState.isLocationEmpty(x, y) ||
                        otherState.locations[x][y] == (otherState.agentTurn + 1).toByte()
                    ) {
                        otherState.locations[x][y] = HavannahState.LOCATION_BLACK
                    } else {
                        otherState.locations[x][y] = HavannahState.LOCATION_EMPTY
                    }
                }
            }

            val visited2 = Array(size) { BooleanArray(size) }
            for (y in 0 until size) {
                for (x in 0 until size) {
                    if (!otherState.isLocationEmpty(x, y) && !visited2[x][y]) {
                        if (dfsCornersSides(x, y, otherState, visited2) == 0) {
                            return if (otherState.agentTurn == HavannahState.TURN_BLACK) {
                                AdversarialRewards.secondPlayerWins()
                            } else {
                                AdversarialRewards.firstPlayerWins()
                            }
                        }
                    }
                }
            }

            val moverStone = (2 - state.agentTurn).toByte()
            for (y in 0 until size) {
                val xMin = if (y >= state.base) y - state.base + 1 else 0
                val xMax = if (y >= state.base) size else state.base + y
                for (x in xMin until xMax) {
                    if (isSurroundedBy(x, y, moverStone, state)) {
                        return if (moverStone == HavannahState.LOCATION_BLACK) {
                            AdversarialRewards.firstPlayerWins()
                        } else {
                            AdversarialRewards.secondPlayerWins()
                        }
                    }
                }
            }
            return AdversarialRewards.neutral()
        }

        private fun dfsCornersSides(x0: Int, y0: Int, state: HavannahState, visited: Array<BooleanArray>): Int {
            var value = 0
            val stack = ArrayDeque<Pair<Int, Int>>()
            stack.addFirst(x0 to y0)
            visited[x0][y0] = true
            while (!stack.isEmpty()) {
                val (x, y) = stack.removeFirst()
                value = value or (getCornerMask(x, y) or getSideMask(x, y))
                for (i in -1..1) {
                    for (j in -1..1) {
                        val xi = x + i
                        val yi = y + j
                        if (i + j != 0 && xi >= 0 && yi >= 0 &&
                            xi < size && yi < size &&
                            (yi < state.base && xi < state.base + yi || yi >= state.base && xi > yi - state.base)
                        ) {
                            if (!visited[xi][yi] && state.locations[xi][yi] == state.locations[x][y]) {
                                stack.addFirst(xi to yi)
                                visited[xi][yi] = true
                            }
                        }
                    }
                }
            }
            return value
        }

        private fun isSurroundedBy(x: Int, y: Int, stone: Byte, state: HavannahState): Boolean {
            for (i in -1..1) {
                for (j in -1..1) {
                    if (i + j != 0) {
                        val xi = x + i
                        val yi = y + j
                        val onBoard = xi >= 0 && yi >= 0 && xi < size && yi < size &&
                            (yi < state.base && xi < state.base + yi || yi >= state.base && xi > yi - state.base)
                        if (!onBoard || state.locations[xi][yi] != stone) {
                            return false
                        }
                    }
                }
            }
            return true
        }

        private fun getCornerMask(x: Int, y: Int): Int =
            corners.indices.firstOrNull { corners[it][0] == x && corners[it][1] == y }?.let { 1 shl it } ?: 0

        private fun getSideMask(x: Int, y: Int): Int {
            for (i in sides.indices) {
                for (j in sides[i].indices) {
                    if (sides[i][j][0] == x && sides[i][j][1] == y) {
                        return 1 shl i + 6
                    }
                }
            }
            return 0
        }
    }

    private companion object {
        const val GAMES = 30
        const val BOARDS = 2000
    }
}
