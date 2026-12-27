package com.castlefrog.agl.domains.breakthrough

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.domains.nextPlayerTurnSequential
import com.castlefrog.agl.requireLegalAction
import kotlin.math.abs

/**
 * Breakthrough (Dan Troyka, 2000) on an 8×8 board (see [BreakthroughState]). White is
 * player 0 and moves first; passing is not allowed.
 *
 * A piece moves one square straight or diagonally forward: white towards higher ranks, black
 * towards lower. A straight move must land on an empty square. A diagonal move lands on an
 * empty square or captures the opposing piece there; captures are optional and single.
 *
 * A player wins by getting a piece onto the opponent's home rank, or by capturing every
 * opposing piece. There are no draws: the most advanced piece of the side to move always has a
 * diagonal move or capture, and every move advances a piece, so the game always ends.
 */
class BreakthroughSimulator : Simulator<BreakthroughState, BreakthroughAction> {

    override val initialState: BreakthroughState
        get() = BreakthroughState()

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    override fun calculateRewards(state: BreakthroughState): IntArray = when (winner(state)) {
        0 -> AdversarialRewards.firstPlayerWins()
        1 -> AdversarialRewards.secondPlayerWins()
        else -> AdversarialRewards.neutral()
    }

    override fun calculateLegalActions(state: BreakthroughState): List<Set<BreakthroughAction>> {
        val legal = listOf(mutableSetOf<BreakthroughAction>(), mutableSetOf())
        if (winner(state) >= 0) return legal
        val agentTurn = state.agentTurn.toInt()
        val own = BreakthroughState.pieceOf(agentTurn)
        val opponent = BreakthroughState.pieceOf(1 - agentTurn)
        val dy = forward(agentTurn)
        val moves = legal[agentTurn]
        for (x in 0 until BreakthroughState.SIZE) {
            for (y in 0 until BreakthroughState.SIZE) {
                if (state.get(x, y) != own) continue
                val toY = y + dy
                if (toY !in 0 until BreakthroughState.SIZE) continue
                for (dx in -1..1) {
                    val toX = x + dx
                    if (toX !in 0 until BreakthroughState.SIZE) continue
                    val target = state.get(toX, toY)
                    if (target == BreakthroughState.EMPTY) {
                        moves.add(BreakthroughAction(x, y, toX, toY))
                    } else if (dx != 0 && target == opponent) {
                        moves.add(BreakthroughAction(x, y, toX, toY, capture = true))
                    }
                }
            }
        }
        return legal
    }

    /** Checks the one action against the board, without generating every move. */
    override fun isLegalAction(state: BreakthroughState, agentTurn: Int, action: BreakthroughAction): Boolean {
        if (agentTurn != state.agentTurn.toInt()) return false
        val (fromX, fromY, toX, toY, capture) = action
        if (!state.isOnBoard(fromX, fromY) || !state.isOnBoard(toX, toY)) return false
        if (state.get(fromX, fromY) != BreakthroughState.pieceOf(agentTurn)) return false
        if (toY - fromY != forward(agentTurn)) return false
        val dx = toX - fromX
        if (abs(dx) > 1) return false
        val target = state.get(toX, toY)
        val legalTarget = if (capture) {
            dx != 0 && target == BreakthroughState.pieceOf(1 - agentTurn)
        } else {
            target == BreakthroughState.EMPTY
        }
        return legalTarget && winner(state) < 0
    }

    override fun stateTransition(state: BreakthroughState, actions: List<BreakthroughAction?>): BreakthroughState {
        val agentTurn = state.agentTurn.toInt()
        val action = requireLegalAction(actions, agentTurn, state) { isLegalAction(state, agentTurn, it) }
        val next = state.copy()
        next.set(action.toX, action.toY, next.get(action.fromX, action.fromY))
        next.set(action.fromX, action.fromY, BreakthroughState.EMPTY)
        next.agentTurn = nextPlayerTurnSequential(agentTurn, NUMBER_OF_PLAYERS).toByte()
        return next
    }

    /**
     * The winning player, or -1 while the game goes on. The player who just moved is checked
     * first, which matters only for positions play cannot reach where both sides have won.
     */
    private fun winner(state: BreakthroughState): Int {
        val lastMover = 1 - state.agentTurn.toInt()
        return when {
            hasWon(state, lastMover) -> lastMover
            hasWon(state, 1 - lastMover) -> 1 - lastMover
            else -> -1
        }
    }

    /** Whether [player] has a piece on the opponent's home rank or the opponent has no pieces. */
    private fun hasWon(state: BreakthroughState, player: Int): Boolean {
        val own = BreakthroughState.pieceOf(player)
        val opponent = BreakthroughState.pieceOf(1 - player)
        val farRank = if (player == 0) BreakthroughState.SIZE - 1 else 0
        var opponentHasPieces = false
        for (x in 0 until BreakthroughState.SIZE) {
            if (state.get(x, farRank) == own) return true
            if (!opponentHasPieces) {
                for (y in 0 until BreakthroughState.SIZE) {
                    if (state.get(x, y) == opponent) {
                        opponentHasPieces = true
                        break
                    }
                }
            }
        }
        return !opponentHasPieces
    }

    private fun forward(agentTurn: Int): Int = if (agentTurn == 0) 1 else -1

    companion object {
        private const val NUMBER_OF_PLAYERS = 2
    }
}
