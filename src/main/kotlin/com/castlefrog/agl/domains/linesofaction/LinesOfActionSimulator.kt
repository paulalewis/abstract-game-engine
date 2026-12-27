package com.castlefrog.agl.domains.linesofaction

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.domains.nextPlayerTurnSequential
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.EMPTY
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.SIZE
import com.castlefrog.agl.requireLegalAction
import kotlin.math.abs
import kotlin.math.max

/**
 * Lines of Action (Claude Soucie): a connection game on 8×8 (see [LinesOfActionState]).
 *
 * A piece moves in a straight line in any of the eight directions, exactly as many squares
 * as there are pieces, of both colours and itself included, on the whole line it moves along
 * (its rank, file or diagonal). It may pass over its own pieces but not over opposing ones,
 * and may land on an empty square or on an opposing piece, which it captures.
 *
 * A player whose pieces form one group, connected orthogonally or diagonally, has won; a
 * single piece is one group. Both players are checked after every move, since a capture can
 * leave the captured side connected. When both are connected at once the game is a draw.
 *
 * A player with no move must pass, with the single legal action [LinesOfActionAction.pass].
 *
 * Threefold repetition is an automatic draw (neutral rewards, no legal actions): the same
 * pieces on the same squares, with the same player to move, for the third time since the
 * last capture; see [LinesOfActionState.positionHistory]. A connection is checked first.
 */
class LinesOfActionSimulator : Simulator<LinesOfActionState, LinesOfActionAction> {

    override val initialState: LinesOfActionState
        get() = LinesOfActionState()

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    override fun calculateRewards(state: LinesOfActionState): IntArray {
        val black = isConnected(state, LinesOfActionState.BLACK)
        val white = isConnected(state, LinesOfActionState.WHITE)
        return when {
            black && !white -> AdversarialRewards.firstPlayerWins()
            white && !black -> AdversarialRewards.secondPlayerWins()
            else -> AdversarialRewards.neutral()
        }
    }

    override fun calculateLegalActions(state: LinesOfActionState): List<Set<LinesOfActionAction>> {
        val legal = listOf(mutableSetOf<LinesOfActionAction>(), mutableSetOf())
        if (isGameOver(state)) return legal
        val mine = legal[state.agentTurn.toInt()]
        mine.addAll(legalMoves(state))
        if (mine.isEmpty()) mine.add(LinesOfActionAction.pass())
        return legal
    }

    /**
     * Whether a connection or a repetition has ended the game. The same as having no legal
     * action, since a player with no move has a pass, but without generating moves.
     */
    override fun isTerminalState(state: LinesOfActionState): Boolean = isGameOver(state)

    /** Checks the one move: its line count, its path and its landing square. */
    override fun isLegalAction(state: LinesOfActionState, agentTurn: Int, action: LinesOfActionAction): Boolean {
        if (agentTurn != state.agentTurn.toInt() || isGameOver(state)) return false
        if (action.isPass) return action == LinesOfActionAction.pass() && legalMoves(state).isEmpty()
        return isLegalMove(state, action)
    }

    override fun stateTransition(
        state: LinesOfActionState,
        actions: List<LinesOfActionAction?>
    ): LinesOfActionState {
        val agentTurn = state.agentTurn.toInt()
        val action = requireLegalAction(actions, agentTurn, state) { isLegalAction(state, agentTurn, it) }
        val next = state.copy()
        if (!action.isPass) {
            val piece = next.get(action.fromX, action.fromY)
            next.set(action.fromX, action.fromY, EMPTY)
            next.set(action.toX, action.toY, piece)
        }
        next.agentTurn = nextPlayerTurnSequential(agentTurn, NUMBER_OF_PLAYERS).toByte()
        if (action.isCapture) {
            next.positionHistory.clear()
        } else {
            next.positionHistory.add(state.positionKey())
        }
        return next
    }

    /**
     * Whether all of [color]'s pieces form one group, connected orthogonally or diagonally.
     * A single piece is connected; no pieces is not.
     */
    fun isConnected(state: LinesOfActionState, color: Byte): Boolean {
        var own = 0L
        for (x in 0 until SIZE) {
            for (y in 0 until SIZE) {
                if (state.get(x, y) == color) own = own or (1L shl (x * SIZE + y))
            }
        }
        if (own == 0L) return false
        var group = own and -own
        while (true) {
            val grown = spread(group) and own
            if (grown == group) return group == own
            group = grown
        }
    }

    private fun isGameOver(state: LinesOfActionState): Boolean =
        isConnected(state, LinesOfActionState.BLACK) ||
            isConnected(state, LinesOfActionState.WHITE) ||
            isRepetition(state)

    private fun isRepetition(state: LinesOfActionState): Boolean {
        if (state.positionHistory.size < REPETITIONS_FOR_DRAW - 1) return false
        val key = state.positionKey()
        return state.positionHistory.count { it == key } >= REPETITIONS_FOR_DRAW - 1
    }

    /** Every move for the player to move, ignoring whether the game is over. */
    private fun legalMoves(state: LinesOfActionState): Set<LinesOfActionAction> {
        val rows = IntArray(SIZE)
        val columns = IntArray(SIZE)
        val diagonals = IntArray(2 * SIZE - 1)
        val antiDiagonals = IntArray(2 * SIZE - 1)
        for (x in 0 until SIZE) {
            for (y in 0 until SIZE) {
                if (state.get(x, y) != EMPTY) {
                    columns[x] += 1
                    rows[y] += 1
                    diagonals[x - y + SIZE - 1] += 1
                    antiDiagonals[x + y] += 1
                }
            }
        }
        val own = LinesOfActionState.colorOf(state.agentTurn.toInt())
        val moves = mutableSetOf<LinesOfActionAction>()
        for (x in 0 until SIZE) {
            for (y in 0 until SIZE) {
                if (state.get(x, y) != own) continue
                for ((dx, dy) in DIRECTIONS) {
                    val distance = when {
                        dy == 0 -> rows[y]
                        dx == 0 -> columns[x]
                        dx == dy -> diagonals[x - y + SIZE - 1]
                        else -> antiDiagonals[x + y]
                    }
                    addMoveIfLegal(state, own, x, y, dx, dy, distance, moves)
                }
            }
        }
        return moves
    }

    private fun addMoveIfLegal(
        state: LinesOfActionState,
        own: Byte,
        x: Int,
        y: Int,
        dx: Int,
        dy: Int,
        distance: Int,
        moves: MutableSet<LinesOfActionAction>
    ) {
        val tx = x + dx * distance
        val ty = y + dy * distance
        if (!isOnBoard(tx, ty)) return
        val target = state.get(tx, ty)
        if (target == own || !isPathClear(state, own, x, y, dx, dy, distance)) return
        moves.add(LinesOfActionAction.move(x, y, tx, ty, isCapture = target != EMPTY))
    }

    private fun isLegalMove(state: LinesOfActionState, action: LinesOfActionAction): Boolean {
        val (fromX, fromY, toX, toY) = action
        if (!isOnBoard(fromX, fromY) || !isOnBoard(toX, toY)) return false
        val own = LinesOfActionState.colorOf(state.agentTurn.toInt())
        if (state.get(fromX, fromY) != own) return false
        val ddx = toX - fromX
        val ddy = toY - fromY
        if (ddx == 0 && ddy == 0) return false
        if (ddx != 0 && ddy != 0 && abs(ddx) != abs(ddy)) return false
        val dx = Integer.signum(ddx)
        val dy = Integer.signum(ddy)
        val distance = max(abs(ddx), abs(ddy))
        if (distance != piecesOnLine(state, fromX, fromY, dx, dy)) return false
        val target = state.get(toX, toY)
        if (target == own || action.isCapture != (target != EMPTY)) return false
        return isPathClear(state, own, fromX, fromY, dx, dy, distance)
    }

    /** No opposing piece on the squares strictly between the start and the landing square. */
    private fun isPathClear(state: LinesOfActionState, own: Byte, x: Int, y: Int, dx: Int, dy: Int, distance: Int): Boolean {
        for (i in 1 until distance) {
            val p = state.get(x + dx * i, y + dy * i)
            if (p != EMPTY && p != own) return false
        }
        return true
    }

    /** Pieces of both colours on the whole line through (x, y) along (dx, dy), the piece on (x, y) included. */
    private fun piecesOnLine(state: LinesOfActionState, x: Int, y: Int, dx: Int, dy: Int): Int {
        var count = 0
        for (sign in intArrayOf(1, -1)) {
            var cx = x + sign * dx
            var cy = y + sign * dy
            while (isOnBoard(cx, cy)) {
                if (state.get(cx, cy) != EMPTY) count += 1
                cx += sign * dx
                cy += sign * dy
            }
        }
        return if (state.get(x, y) != EMPTY) count + 1 else count
    }

    private fun isOnBoard(x: Int, y: Int): Boolean = x in 0 until SIZE && y in 0 until SIZE

    /**
     * [bits] plus every square next to one of them, on a board whose bit `x * 8 + y` is
     * square (x, y): shifting by 1 changes the rank and by 8 the file.
     */
    private fun spread(bits: Long): Long {
        val vertical = bits or ((bits and NOT_RANK_8) shl 1) or ((bits and NOT_RANK_1) ushr 1)
        return vertical or (vertical shl SIZE) or (vertical ushr SIZE)
    }

    companion object {
        private const val NUMBER_OF_PLAYERS = 2
        private const val REPETITIONS_FOR_DRAW = 3
        private const val RANK_1 = 0x0101010101010101L
        private const val NOT_RANK_1 = RANK_1.inv()
        private const val NOT_RANK_8 = (RANK_1 shl (SIZE - 1)).inv()
        private val DIRECTIONS = listOf(
            1 to 0, -1 to 0, 0 to 1, 0 to -1,
            1 to 1, -1 to -1, 1 to -1, -1 to 1
        )
    }
}
