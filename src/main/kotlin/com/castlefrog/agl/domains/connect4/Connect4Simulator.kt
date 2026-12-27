package com.castlefrog.agl.domains.connect4

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.requireLegalAction

class Connect4Simulator : Simulator<Connect4State, Connect4Action> {
    override val initialState: Connect4State
        get() = Connect4State()

    override fun calculateRewards(state: Connect4State): IntArray {
        for (i in 0 until NUMBER_OF_PLAYERS) {
            if (hasConnectFour(state.bitBoards[i])) {
                return if (i == 0) AdversarialRewards.firstPlayerWins() else AdversarialRewards.secondPlayerWins()
            }
        }
        return AdversarialRewards.neutral()
    }

    override fun calculateLegalActions(state: Connect4State): List<Set<Connect4Action>> {
        val legalActions: List<MutableSet<Connect4Action>> = listOf(mutableSetOf(), mutableSetOf())
        val rewards = calculateRewards(state)
        if (rewards.contentEquals(AdversarialRewards.neutral())) {
            val occupied = state.bitBoards[0] or state.bitBoards[1]
            (0 until Connect4State.WIDTH)
                .filter { isPlayableHeight(dropBit(occupied, it)) }
                .forEach { legalActions[state.agentTurn].add(Connect4Action.valueOf(it)) }
        }
        return legalActions
    }

    override fun stateTransition(state: Connect4State, actions: List<Connect4Action?>): Connect4State {
        val agentTurn = state.agentTurn
        val legalActions = calculateLegalActions(state)
        val action = requireLegalAction(actions, agentTurn, legalActions[agentTurn], state)
        val height = dropBit(state.bitBoards[0] or state.bitBoards[1], action.location)
        val nextState = state.copy()
        nextState.bitBoards[agentTurn] = nextState.bitBoards[agentTurn] xor (1L shl height)
        return nextState
    }

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    companion object {
        private const val NUMBER_OF_PLAYERS = 2

        private const val ALL_LOCATIONS = (1L shl (Connect4State.COLUMN_STRIDE * Connect4State.WIDTH)) - 1
        private const val FIRST_COLUMN = (1L shl Connect4State.COLUMN_STRIDE) - 1
        private const val BOTTOM_ROW = ALL_LOCATIONS / FIRST_COLUMN
        private const val ABOVE_TOP_ROW = BOTTOM_ROW shl Connect4State.HEIGHT

        private const val VERTICAL_SHIFT = 1
        private const val HORIZONTAL_SHIFT = Connect4State.COLUMN_STRIDE
        private const val DIAGONAL_SHIFT = Connect4State.HEIGHT
        private const val ANTIDIAGONAL_SHIFT = Connect4State.HEIGHT + 2

        private fun hasConnectFour(bitBoard: Long): Boolean {
            return connects(bitBoard, VERTICAL_SHIFT) ||
                connects(bitBoard, HORIZONTAL_SHIFT) ||
                connects(bitBoard, DIAGONAL_SHIFT) ||
                connects(bitBoard, ANTIDIAGONAL_SHIFT)
        }

        private fun connects(bitBoard: Long, shift: Int): Boolean {
            val pairs = bitBoard and (bitBoard shr shift)
            return (pairs and (pairs shr (2 * shift))) != 0L
        }

        /**
         * The bit index a piece dropped in [column] lands on, given the [occupied] bits.
         * Computed from its arguments alone, so one simulator can be shared across threads.
         */
        private fun dropBit(occupied: Long, column: Int): Int {
            var bit = Connect4State.COLUMN_STRIDE * column
            while ((occupied and (1L shl bit)) != 0L) {
                bit += 1
            }
            return bit
        }

        private fun isPlayableHeight(heightBit: Int): Boolean {
            return ((1L shl heightBit) and ABOVE_TOP_ROW) == 0L
        }
    }
}
