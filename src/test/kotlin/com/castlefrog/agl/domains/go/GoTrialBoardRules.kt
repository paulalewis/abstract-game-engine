package com.castlefrog.agl.domains.go

/**
 * The Go placement rules written the slow, obvious way, as [GoSimulator] did before #77:
 * copy the board, place the stone, clear every opponent group with no liberty, then
 * every own group with no liberty, then compare the result with every earlier coloring.
 * Tests use it as an oracle for the simulator's one-pass placement.
 */
internal object GoTrialBoardRules {

    /** The board after the mover plays ([x], [y]) and the opponent stones captured, or null if illegal. */
    fun play(state: GoState, rules: GoRules, x: Int, y: Int): Pair<GoState, Int>? {
        if (state.get(x, y) != GoState.LOCATION_EMPTY) return null
        val stone = if (state.agentTurn == GoState.TURN_BLACK) GoState.LOCATION_BLACK else GoState.LOCATION_WHITE
        val opponent = if (stone == GoState.LOCATION_BLACK) GoState.LOCATION_WHITE else GoState.LOCATION_BLACK
        val trial = GoState(boardSize = state.boardSize, board = Array(state.boardSize) { state.board[it].copyOf() })
        trial.set(x, y, stone)
        val captured = clearColor(trial, opponent)
        clearColor(trial, stone)
        if (rules == GoRules.CHINESE && trial.get(x, y) == GoState.LOCATION_EMPTY) return null
        if (state.coloringHasOccurred(trial.boardSnapshot())) return null
        return trial to captured
    }

    fun isLegal(state: GoState, rules: GoRules, x: Int, y: Int): Boolean = play(state, rules, x, y) != null

    private fun clearColor(state: GoState, color: Byte): Int {
        val toRemove = ArrayList<Pair<Int, Int>>()
        val visited = Array(state.boardSize) { BooleanArray(state.boardSize) }
        for (x in 0 until state.boardSize) {
            for (y in 0 until state.boardSize) {
                if (state.get(x, y) != color || visited[x][y]) continue
                val group = ArrayList<Pair<Int, Int>>()
                val stack = ArrayDeque<Pair<Int, Int>>()
                stack.add(x to y)
                visited[x][y] = true
                var hasLiberty = false
                while (stack.isNotEmpty()) {
                    val (cx, cy) = stack.removeFirst()
                    group.add(cx to cy)
                    for ((dx, dy) in listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)) {
                        val nx = cx + dx
                        val ny = cy + dy
                        if (!state.isOnBoard(nx, ny)) continue
                        val c = state.get(nx, ny)
                        if (c == GoState.LOCATION_EMPTY) {
                            hasLiberty = true
                        } else if (c == color && !visited[nx][ny]) {
                            visited[nx][ny] = true
                            stack.add(nx to ny)
                        }
                    }
                }
                if (!hasLiberty) toRemove.addAll(group)
            }
        }
        for ((gx, gy) in toRemove) {
            state.set(gx, gy, GoState.LOCATION_EMPTY)
        }
        return toRemove.size
    }
}
