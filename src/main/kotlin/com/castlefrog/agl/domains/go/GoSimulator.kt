package com.castlefrog.agl.domains.go

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.domains.nextPlayerTurnSequential
import com.castlefrog.agl.requireLegalAction

/**
 * Go (logical rules), with a configurable square board and rule set.
 *
 * Default board is 19×19. A turn is a pass, or a play that does not repeat an
 * earlier whole-board coloring (positional superko). A play colors an empty
 * point, then clears opponent stones with no liberties, then own stones with
 * no liberties. Two consecutive passes end the game. Scoring is area (stones +
 * empty points that reach only that color). [komi] is added to white (7 by default).
 *
 * [rules] decides self-capture:
 * - [GoRules.TROMP_TAYLOR] (default): self-capture is legal when the resulting
 *   coloring is new; the mover's group with no liberties is removed.
 * - [GoRules.CHINESE]: self-capture is illegal. A play is legal only if, after
 *   opponent groups with no liberties are removed, the placed stone's group has a liberty.
 */
class GoSimulator(
    val boardSize: Int = GoState.DEFAULT_BOARD_SIZE,
    val komi: Double = DEFAULT_KOMI,
    val rules: GoRules = GoRules.TROMP_TAYLOR
) : Simulator<GoState, GoAction> {

    init {
        require(boardSize in MIN_BOARD_SIZE..MAX_BOARD_SIZE) {
            "Invalid board size: $boardSize"
        }
    }

    override val initialState: GoState
        get() {
            val state = GoState(boardSize = boardSize)
            state.recordCurrentColoring()
            return state
        }

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    override fun calculateRewards(state: GoState): IntArray {
        if (state.consecutivePasses < 2) {
            return AdversarialRewards.neutral()
        }
        val score = score(state)
        return when {
            score.black > score.white -> AdversarialRewards.firstPlayerWins()
            score.white > score.black -> AdversarialRewards.secondPlayerWins()
            else -> AdversarialRewards.neutral()
        }
    }

    /**
     * Area score of [state]: each side's stones and territory, with [komi] for white.
     * Works for any state, finished or not. [calculateRewards] compares these totals.
     */
    fun score(state: GoState): GoScore {
        var blackStones = 0
        var whiteStones = 0
        var blackTerritory = 0
        var whiteTerritory = 0
        val visited = Array(state.boardSize) { BooleanArray(state.boardSize) }
        for (x in 0 until state.boardSize) {
            for (y in 0 until state.boardSize) {
                when (state.get(x, y)) {
                    GoState.LOCATION_BLACK -> blackStones += 1
                    GoState.LOCATION_WHITE -> whiteStones += 1
                    GoState.LOCATION_EMPTY -> {
                        if (!visited[x][y]) {
                            val region = ArrayList<Pair<Int, Int>>()
                            val borders = HashSet<Byte>()
                            floodEmpty(state, x, y, visited, region, borders)
                            if (borders.size == 1) {
                                when (borders.first()) {
                                    GoState.LOCATION_BLACK -> blackTerritory += region.size
                                    GoState.LOCATION_WHITE -> whiteTerritory += region.size
                                }
                            }
                        }
                    }
                }
            }
        }
        return GoScore(blackStones, blackTerritory, whiteStones, whiteTerritory, komi)
    }

    override fun calculateLegalActions(state: GoState): List<Set<GoAction>> {
        val legal = listOf(mutableSetOf<GoAction>(), mutableSetOf())
        if (state.consecutivePasses >= 2) {
            return legal
        }
        val turn = state.agentTurn.toInt()
        legal[turn].add(GoAction.pass())
        val board = GoBoard(state, rules)
        for (x in 0 until state.boardSize) {
            for (y in 0 until state.boardSize) {
                if (board.isLegal(x * state.boardSize + y)) {
                    legal[turn].add(GoAction.place(x, y))
                }
            }
        }
        return legal
    }

    /**
     * Checks [action] alone: one map of the position's groups and a superko check by
     * hash, instead of every empty point as in [calculateLegalActions].
     */
    override fun isLegalAction(state: GoState, agentTurn: Int, action: GoAction): Boolean {
        if (!isLegalShape(state, agentTurn, action)) {
            return false
        }
        return action.isPass || GoBoard(state, rules).isLegal(action.x * state.boardSize + action.y)
    }

    /** Everything [isLegalAction] checks except the placement rules and superko. */
    private fun isLegalShape(state: GoState, agentTurn: Int, action: GoAction): Boolean {
        if (state.consecutivePasses >= 2 || agentTurn != state.agentTurn.toInt()) {
            return false
        }
        if (action.isPass) {
            return action == GoAction.pass()
        }
        return state.isOnBoard(action.x, action.y) && state.get(action.x, action.y) == GoState.LOCATION_EMPTY
    }

    /**
     * A pass is legal whenever the game is on, so the game is over exactly when the
     * last two turns were passes.
     */
    override fun isTerminalState(state: GoState): Boolean = state.consecutivePasses >= 2

    /** Validates and plays the move in one pass: the board built to check it becomes the next board. */
    override fun stateTransition(state: GoState, actions: List<GoAction?>): GoState {
        val agentTurn = state.agentTurn.toInt()
        var placement: GoBoard.Placement? = null
        val action = requireLegalAction(actions, agentTurn, state) {
            if (!isLegalShape(state, agentTurn, it)) {
                false
            } else if (it.isPass) {
                true
            } else {
                placement = GoBoard(state, rules).play(it.x * state.boardSize + it.y)
                placement != null
            }
        }
        val nextTurn = nextPlayerTurnSequential(agentTurn, NUMBER_OF_PLAYERS).toByte()
        if (action.isPass) {
            val next = state.copy()
            next.consecutivePasses += 1
            next.agentTurn = nextTurn
            return next
        }
        val played = checkNotNull(placement)
        val n = state.boardSize
        val next = GoState(
            boardSize = n,
            board = Array(n) { x -> played.cells.copyOfRange(x * n, x * n + n) },
            agentTurn = nextTurn,
            consecutivePasses = 0,
            capturedByBlack = state.capturedByBlack + if (agentTurn == 0) played.captured else 0,
            capturedByWhite = state.capturedByWhite + if (agentTurn == 0) 0 else played.captured,
            positionHistory = state.positionHistory
        )
        if (played.currentUnrecorded) {
            next.appendColoring(state.boardSnapshot())
        }
        // The placement's board is not used again, so the snapshot can keep it.
        next.appendColoring(GoBoardSnapshot.wrap(played.cells, n))
        return next
    }

    private fun floodEmpty(
        state: GoState,
        x: Int,
        y: Int,
        visited: Array<BooleanArray>,
        region: MutableList<Pair<Int, Int>>,
        borders: MutableSet<Byte>
    ) {
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.add(x to y)
        visited[x][y] = true
        while (stack.isNotEmpty()) {
            val (cx, cy) = stack.removeFirst()
            region.add(cx to cy)
            for ((dx, dy) in ORTHO) {
                val nx = cx + dx
                val ny = cy + dy
                if (!state.isOnBoard(nx, ny)) continue
                val v = state.get(nx, ny)
                if (v == GoState.LOCATION_EMPTY) {
                    if (!visited[nx][ny]) {
                        visited[nx][ny] = true
                        stack.add(nx to ny)
                    }
                } else {
                    borders.add(v)
                }
            }
        }
    }

    companion object {
        private const val NUMBER_OF_PLAYERS = 2
        private const val MIN_BOARD_SIZE = 2
        private const val MAX_BOARD_SIZE = 19
        private const val DEFAULT_KOMI = 7.0
        private val ORTHO = listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)
    }
}
