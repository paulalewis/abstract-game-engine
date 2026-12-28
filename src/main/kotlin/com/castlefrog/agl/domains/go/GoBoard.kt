package com.castlefrog.agl.domains.go

import kotlin.random.Random

/**
 * One position's groups and liberties, for [GoSimulator] and [GoPlayoutPolicy] to check
 * and play moves fast.
 *
 * Built once per call with one pass over the board. [isLegal] and [play] then decide a
 * placement from the groups next to the point instead of a trial board and two
 * full-board capture scans, and test positional superko by Zobrist hash, building the
 * resulting board only when a hash matches. That relies on every group on the board
 * having a liberty, which holds in any position the simulator produces. If some group
 * has none, a placement clears every group without a liberty, opponent's first, by
 * scanning a trial board, as the rules say.
 *
 * Each instance belongs to one call on one thread; it holds scratch arrays.
 *
 * Points are indexed `x * boardSize + y`, the order of [GoBoardSnapshot.toByteArray].
 */
internal class GoBoard(private val state: GoState, private val rules: GoRules) {

    /**
     * A legal placement's result: the next board, the opponent stones it captured, and
     * whether the board before it still has to be recorded in the position history.
     */
    class Placement(val cells: ByteArray, val captured: Int, val currentUnrecorded: Boolean)

    private val n = state.boardSize
    private val cells: ByteArray = state.boardCells()
    private val turn = state.agentTurn.toInt()
    private val stone: Byte = if (turn == 0) GoState.LOCATION_BLACK else GoState.LOCATION_WHITE
    private val opponent: Byte = if (turn == 0) GoState.LOCATION_WHITE else GoState.LOCATION_BLACK

    /** The group of each stone, or -1 for an empty point. */
    private val groupOf = IntArray(cells.size) { -1 }
    private val libertyCount = IntArray(cells.size)
    private val lastLiberty = IntArray(cells.size)
    private val groupColor = ByteArray(cells.size)
    private val groupSize = IntArray(cells.size)
    private val groupHash = LongArray(cells.size)
    private var groupCount = 0
    private var hasGroupWithoutLiberty = false

    /** Zobrist hash of [cells]. */
    private var hash = 0L

    private val history = state.positionHistory
    private val historyHashes = LongArray(history.size) { history[it].zobrist }

    /** The current board counts for superko too when it is not the last recorded coloring. */
    private val currentUnrecorded = history.isEmpty() || !history.last().contentEquals(cells)

    /** Scratch space, so a candidate check builds no board unless a hash matches. */
    private val scratchNeighbours = IntArray(4)
    private val scratchGroups = IntArray(4)
    private val scratchStarts = IntArray(4)
    private var scratchStack: IntArray? = null

    private val empties = IntArray(cells.size)
    private var emptyCount = 0

    init {
        val stack = IntArray(cells.size)
        val libertyStamp = IntArray(cells.size)
        val neighbours = IntArray(4)
        for (p in cells.indices) {
            val color = cells[p]
            if (color == GoState.LOCATION_EMPTY) {
                empties[emptyCount++] = p
                continue
            }
            if (groupOf[p] != -1) continue
            val g = groupCount++
            val stamp = g + 1
            groupColor[g] = color
            groupOf[p] = g
            var top = 0
            stack[top++] = p
            var liberties = 0
            var last = -1
            var size = 0
            var h = 0L
            while (top > 0) {
                val q = stack[--top]
                size += 1
                h = h xor GoBoardSnapshot.zobristKey(q, color)
                for (i in 0 until neighbours(q, neighbours)) {
                    val r = neighbours[i]
                    val c = cells[r]
                    if (c == GoState.LOCATION_EMPTY) {
                        if (libertyStamp[r] != stamp) {
                            libertyStamp[r] = stamp
                            liberties += 1
                            last = r
                        }
                    } else if (c == color && groupOf[r] == -1) {
                        groupOf[r] = g
                        stack[top++] = r
                    }
                }
            }
            libertyCount[g] = liberties
            lastLiberty[g] = last
            groupSize[g] = size
            groupHash[g] = h
            hash = hash xor h
            if (liberties == 0) hasGroupWithoutLiberty = true
        }
    }

    /**
     * A capture of an opponent group in atari, or else a move that gives one of the
     * mover's groups in atari at least two liberties; legal and not an own eye. Null if
     * there is none.
     */
    fun tacticalMove(random: Random): GoAction? {
        val captures = IntArray(groupCount)
        var captureCount = 0
        val escapes = IntArray(groupCount)
        var escapeCount = 0
        val neighbours = IntArray(4)
        for (g in 0 until groupCount) {
            if (libertyCount[g] != 1) continue
            val q = lastLiberty[g]
            if (groupColor[g] == opponent) {
                captures[captureCount++] = q
            } else {
                var emptyNeighbours = 0
                for (i in 0 until neighbours(q, neighbours)) {
                    if (cells[neighbours[i]] == GoState.LOCATION_EMPTY) emptyNeighbours += 1
                }
                if (emptyNeighbours >= 2) escapes[escapeCount++] = q
            }
        }
        return pickLegal(captures, captureCount, random) ?: pickLegal(escapes, escapeCount, random)
    }

    /** A random empty point that is legal and not an own eye, or null if there is none. */
    fun randomMove(random: Random): GoAction? = pickLegal(empties, emptyCount, random)

    /** Tries the first [count] points of [points] in random order; reorders the array. */
    private fun pickLegal(points: IntArray, count: Int, random: Random): GoAction? {
        var remaining = count
        while (remaining > 0) {
            val j = random.nextInt(remaining)
            val p = points[j]
            points[j] = points[remaining - 1]
            points[remaining - 1] = p
            remaining -= 1
            val x = p / n
            val y = p % n
            if (!GoPlayoutPolicy.isOwnEye(state, x, y, stone) && isLegal(p)) {
                return GoAction.place(x, y)
            }
        }
        return null
    }

    /** Whether the mover may place a stone on [p], by the simulator's rules. */
    fun isLegal(p: Int): Boolean {
        if (cells[p] != GoState.LOCATION_EMPTY) return false
        if (hasGroupWithoutLiberty) return trialPlacement(p) != null
        val local = analyse(p) ?: return false
        return !hasOccurred(local, p)
    }

    /** The result of the mover placing a stone on [p], or null if that is illegal. */
    fun play(p: Int): Placement? {
        if (cells[p] != GoState.LOCATION_EMPTY) return null
        if (hasGroupWithoutLiberty) return trialPlacement(p)
        val local = analyse(p) ?: return null
        val result = resultOf(local, p)
        if (occurredAs(local.hash, result)) return null
        return Placement(result, local.captured, currentUnrecorded)
    }

    /**
     * What a stone on [p] does, from the groups next to it, without building the board;
     * null if the rules forbid it before superko. Fills [scratchGroups] with the groups
     * that come off, captured opponent groups or the mover's own groups on self-capture,
     * and [scratchStarts] with a stone of each.
     */
    private fun analyse(p: Int): Local? {
        val neighbours = scratchNeighbours
        val count = neighbours(p, neighbours)
        var captures = false
        var hasLiberty = false
        for (i in 0 until count) {
            val r = neighbours[i]
            when (cells[r]) {
                GoState.LOCATION_EMPTY -> hasLiberty = true
                opponent -> if (libertyCount[groupOf[r]] == 1) captures = true
                else -> if (libertyCount[groupOf[r]] >= 2) hasLiberty = true
            }
        }
        // Captured stones next to p become its liberties.
        val survives = hasLiberty || captures
        if (!survives && rules == GoRules.CHINESE) return null
        // Tromp–Taylor self-capture: the stone and its groups come off, p stays empty.
        val removedColor = if (survives) opponent else stone
        var h = if (survives) hash xor GoBoardSnapshot.zobristKey(p, stone) else hash
        var removed = 0
        var captured = 0
        for (i in 0 until count) {
            val r = neighbours[i]
            if (cells[r] != removedColor) continue
            val g = groupOf[r]
            if (survives && libertyCount[g] != 1) continue
            var seen = false
            for (k in 0 until removed) {
                if (scratchGroups[k] == g) seen = true
            }
            if (seen) continue
            scratchStarts[removed] = r
            scratchGroups[removed++] = g
            h = h xor groupHash[g]
            if (survives) captured += groupSize[g]
        }
        return Local(survives, removed, captured, h)
    }

    private class Local(val survives: Boolean, val removed: Int, val captured: Int, val hash: Long)

    /** The board after [local], the analysed placement on [p]. */
    private fun resultOf(local: Local, p: Int): ByteArray {
        val result = cells.copyOf()
        if (local.survives) result[p] = stone
        for (k in 0 until local.removed) {
            removeGroup(result, scratchGroups[k], scratchStarts[k])
        }
        return result
    }

    /** Empties group [g] in [result] by a flood fill from [start], one of its stones. */
    private fun removeGroup(result: ByteArray, g: Int, start: Int) {
        val stack = scratchStack ?: IntArray(cells.size).also { scratchStack = it }
        val color = groupColor[g]
        val neighbours = IntArray(4)
        var top = 0
        stack[top++] = start
        result[start] = GoState.LOCATION_EMPTY
        while (top > 0) {
            val q = stack[--top]
            for (i in 0 until neighbours(q, neighbours)) {
                val r = neighbours[i]
                if (result[r] == color && groupOf[r] == g) {
                    result[r] = GoState.LOCATION_EMPTY
                    stack[top++] = r
                }
            }
        }
    }

    /** Superko for [local] on [p]: builds the board only if some earlier hash matches. */
    private fun hasOccurred(local: Local, p: Int): Boolean {
        if (!hashMatches(local.hash)) return false
        return occurredAs(local.hash, resultOf(local, p))
    }

    private fun hashMatches(h: Long): Boolean {
        if (currentUnrecorded && h == hash) return true
        for (previous in historyHashes) {
            if (previous == h) return true
        }
        return false
    }

    /** [GoState.coloringHasOccurred] for [result], whose Zobrist hash is [h]. */
    private fun occurredAs(h: Long, result: ByteArray): Boolean {
        if (currentUnrecorded && h == hash && cells.contentEquals(result)) return true
        for (i in historyHashes.indices) {
            if (historyHashes[i] == h && history[i].contentEquals(result)) return true
        }
        return false
    }

    /**
     * The rules played out on a trial board, for positions with a group that has no
     * liberty: place, clear every opponent group without a liberty, then every own group.
     */
    private fun trialPlacement(p: Int): Placement? {
        val trial = cells.copyOf()
        trial[p] = stone
        val captured = clearColor(trial, opponent)
        clearColor(trial, stone)
        // Own stones with no liberties are cleared last, so a self-capture leaves p empty.
        if (rules == GoRules.CHINESE && trial[p] == GoState.LOCATION_EMPTY) return null
        if (occurredAs(GoBoardSnapshot.zobristOf(trial), trial)) return null
        return Placement(trial, captured, currentUnrecorded)
    }

    /** Empties every group of [color] in [board] with no liberty; returns the stones removed. */
    private fun clearColor(board: ByteArray, color: Byte): Int {
        val group = IntArray(board.size)
        val visited = BooleanArray(board.size)
        val toRemove = IntArray(board.size)
        var removeCount = 0
        val neighbours = IntArray(4)
        for (p in board.indices) {
            if (board[p] != color || visited[p]) continue
            var size = 0
            var hasLiberty = false
            visited[p] = true
            group[size++] = p
            var i = 0
            while (i < size) {
                val q = group[i++]
                for (k in 0 until neighbours(q, neighbours)) {
                    val r = neighbours[k]
                    val c = board[r]
                    if (c == GoState.LOCATION_EMPTY) {
                        hasLiberty = true
                    } else if (c == color && !visited[r]) {
                        visited[r] = true
                        group[size++] = r
                    }
                }
            }
            if (!hasLiberty) {
                System.arraycopy(group, 0, toRemove, removeCount, size)
                removeCount += size
            }
        }
        for (k in 0 until removeCount) {
            board[toRemove[k]] = GoState.LOCATION_EMPTY
        }
        return removeCount
    }

    /** Writes the on-board orthogonal neighbours of [p] into [out] and returns how many. */
    private fun neighbours(p: Int, out: IntArray): Int {
        val x = p / n
        val y = p % n
        var count = 0
        if (x > 0) out[count++] = p - n
        if (x < n - 1) out[count++] = p + n
        if (y > 0) out[count++] = p - 1
        if (y < n - 1) out[count++] = p + 1
        return count
    }
}
