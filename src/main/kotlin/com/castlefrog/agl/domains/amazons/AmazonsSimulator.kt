package com.castlefrog.agl.domains.amazons

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.domains.nextPlayerTurnSequential
import com.castlefrog.agl.requireLegalAction

/**
 * Game of the Amazons (Walter Zamkauskas, 1988) on a 10×10 board (see [AmazonsState]).
 *
 * A turn is one [AmazonsAction]: the mover moves one of its amazons like a chess queen, any
 * distance along a row, column or diagonal over empty squares, then that amazon shoots an
 * arrow from where it landed, also like a queen, onto an empty square. The arrow may pass
 * over or land on the square the amazon just left. Arrows stay for the rest of the game and
 * block amazons and arrows. There are no captures and no passing.
 *
 * A player who cannot complete a turn loses. That happens exactly when none of its amazons
 * can move: after any move, the square just left is empty and the path back to it is clear,
 * so there is always a shot. Each turn fills a square, so a game ends within 92 turns and is
 * never drawn.
 */
class AmazonsSimulator : Simulator<AmazonsState, AmazonsAction> {

    override val initialState: AmazonsState
        get() = AmazonsState()

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    override fun calculateRewards(state: AmazonsState): IntArray {
        if (canMove(state)) return AdversarialRewards.neutral()
        return if (state.agentTurn == AmazonsState.TURN_WHITE) {
            AdversarialRewards.secondPlayerWins()
        } else {
            AdversarialRewards.firstPlayerWins()
        }
    }

    override fun isTerminalState(state: AmazonsState): Boolean = !canMove(state)

    override fun calculateLegalActions(state: AmazonsState): List<Set<AmazonsAction>> {
        val legal = listOf(mutableSetOf<AmazonsAction>(), mutableSetOf())
        val result = legal[state.agentTurn.toInt()]
        val own = state.ownAmazon
        for (fx in 0 until AmazonsState.SIZE) {
            for (fy in 0 until AmazonsState.SIZE) {
                if (state.get(fx, fy) != own) continue
                for ((dx, dy) in DIRECTIONS) {
                    var tx = fx + dx
                    var ty = fy + dy
                    while (AmazonsState.isSquare(tx, ty) && state.get(tx, ty) == AmazonsState.EMPTY) {
                        addShots(state, fx, fy, tx, ty, result)
                        tx += dx
                        ty += dy
                    }
                }
            }
        }
        return legal
    }

    /** Every shot from (tx, ty) once the amazon has left (fx, fy). */
    private fun addShots(state: AmazonsState, fx: Int, fy: Int, tx: Int, ty: Int, result: MutableSet<AmazonsAction>) {
        for ((dx, dy) in DIRECTIONS) {
            var ax = tx + dx
            var ay = ty + dy
            while (AmazonsState.isSquare(ax, ay) && isClearAfterMove(state, ax, ay, fx, fy)) {
                result.add(AmazonsAction(fx, fy, tx, ty, ax, ay))
                ax += dx
                ay += dy
            }
        }
    }

    /** Checks the one action: the amazon, its path, and the arrow's path. */
    override fun isLegalAction(state: AmazonsState, agentTurn: Int, action: AmazonsAction): Boolean {
        if (agentTurn != state.agentTurn.toInt()) return false
        val (fx, fy, tx, ty, ax, ay) = action
        if (!AmazonsState.isSquare(fx, fy) || !AmazonsState.isSquare(tx, ty) || !AmazonsState.isSquare(ax, ay)) {
            return false
        }
        if (state.get(fx, fy) != state.ownAmazon) return false
        return isQueenPathClear(state, fx, fy, tx, ty, fx, fy) && isQueenPathClear(state, tx, ty, ax, ay, fx, fy)
    }

    override fun stateTransition(state: AmazonsState, actions: List<AmazonsAction?>): AmazonsState {
        val agentTurn = state.agentTurn.toInt()
        val action = requireLegalAction(actions, agentTurn, state) { isLegalAction(state, agentTurn, it) }
        val next = state.copy()
        next.set(action.fromX, action.fromY, AmazonsState.EMPTY)
        next.set(action.toX, action.toY, state.ownAmazon)
        next.set(action.arrowX, action.arrowY, AmazonsState.ARROW)
        next.agentTurn = nextPlayerTurnSequential(agentTurn, NUMBER_OF_PLAYERS).toByte()
        return next
    }

    /** Whether an amazon of the player to move has an empty square next to it. */
    private fun canMove(state: AmazonsState): Boolean {
        val own = state.ownAmazon
        for (x in 0 until AmazonsState.SIZE) {
            for (y in 0 until AmazonsState.SIZE) {
                if (state.get(x, y) != own) continue
                for ((dx, dy) in DIRECTIONS) {
                    val nx = x + dx
                    val ny = y + dy
                    if (AmazonsState.isSquare(nx, ny) && state.get(nx, ny) == AmazonsState.EMPTY) return true
                }
            }
        }
        return false
    }

    /**
     * Whether (x2, y2) is a queen move from (x1, y1), a different square on one line, with
     * every square after (x1, y1) up to and including (x2, y2) clear. (vacatedX, vacatedY)
     * counts as clear.
     */
    private fun isQueenPathClear(
        state: AmazonsState,
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        vacatedX: Int,
        vacatedY: Int
    ): Boolean {
        val ddx = x2 - x1
        val ddy = y2 - y1
        if (ddx == 0 && ddy == 0) return false
        if (ddx != 0 && ddy != 0 && Math.abs(ddx) != Math.abs(ddy)) return false
        val dx = Integer.signum(ddx)
        val dy = Integer.signum(ddy)
        var x = x1
        var y = y1
        do {
            x += dx
            y += dy
            if (!isClearAfterMove(state, x, y, vacatedX, vacatedY)) return false
        } while (x != x2 || y != y2)
        return true
    }

    /** The square is empty, or is the one the moving amazon has just left. */
    private fun isClearAfterMove(state: AmazonsState, x: Int, y: Int, vacatedX: Int, vacatedY: Int): Boolean =
        (x == vacatedX && y == vacatedY) || state.get(x, y) == AmazonsState.EMPTY

    companion object {
        private const val NUMBER_OF_PLAYERS = 2
        private val DIRECTIONS = listOf(
            1 to 0, -1 to 0, 0 to 1, 0 to -1,
            1 to 1, 1 to -1, -1 to 1, -1 to -1
        )
    }
}
