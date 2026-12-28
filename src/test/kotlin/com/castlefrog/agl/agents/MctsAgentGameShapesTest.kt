package com.castlefrog.agl.agents

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.State
import com.castlefrog.agl.TestAction
import com.castlefrog.agl.requireLegalAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** [MctsAgent] on games other than two-player turn-based ones, and its final move choice. */
class MctsAgentGameShapesTest {

    /** The actions taken so far, one entry per step; each entry has one slot per player. */
    private data class Picks(val steps: List<List<Int?>> = emptyList()) : State<Picks> {
        override fun copy(): Picks = this // immutable
    }

    /**
     * Both players pick 0 or 1 at once, and the game ends. Player 0 scores 1 for picking 1;
     * otherwise 0 if player 1 picked 0, or -1 if player 1 picked 1. Player 1 is the mirror
     * image, scoring 1 for picking 0. Whatever the other does, 1 is better for player 0 and 0 is
     * better for player 1.
     */
    private val dominantActions = object : Simulator<Picks, TestAction> {
        override val initialState = Picks()
        override fun numberOfPlayers() = 2
        override fun calculateLegalActions(state: Picks): List<Set<TestAction>> =
            List(2) { if (state.steps.isEmpty()) setOf(TestAction(0), TestAction(1)) else emptySet() }

        override fun calculateRewards(state: Picks): IntArray {
            if (state.steps.isEmpty()) return intArrayOf(0, 0)
            val (a, b) = state.steps[0]
            return intArrayOf(
                if (a == 1) 1 else if (b == 0) 0 else -1,
                if (b == 0) 1 else if (a == 1) 0 else -1
            )
        }

        override fun stateTransition(state: Picks, actions: List<TestAction?>): Picks {
            val legal = calculateLegalActions(state)
            val a = requireLegalAction(actions, 0, legal[0], state)
            val b = requireLegalAction(actions, 1, legal[1], state)
            return Picks(state.steps + listOf(listOf(a.value, b.value)))
        }
    }

    @Test
    fun simultaneousMovePlayersEachPlayTheirDominantAction() {
        val start = dominantActions.initialState
        assertEquals(2, dominantActions.calculateLegalActions(start).count { it.isNotEmpty() })
        for (seed in 0 until 5) {
            val agent = MctsAgent(MctsConfig(iterations = 300), Random(seed))
            assertEquals("seed $seed", TestAction(1), agent.selectAction(0, start, dominantActions))
            assertEquals("seed $seed", TestAction(0), agent.selectAction(1, start, dominantActions))
        }
    }

    /**
     * Players 0, 1 and 2 each pick 0 or 1 in turn. Player 2 scores by copying player 1, player 1
     * by making player 2's pick differ from player 0's, and player 0 by player 2 picking 1. So
     * player 2 copies, player 1 picks the opposite of player 0, and player 0 must pick 0: it
     * gains only if the search treats each player as maximizing its own reward.
     */
    private val threePlayerChain = object : Simulator<Picks, TestAction> {
        override val initialState = Picks()
        override fun numberOfPlayers() = 3
        override fun calculateLegalActions(state: Picks): List<Set<TestAction>> {
            val turn = state.steps.size
            return List(3) { if (it == turn) setOf(TestAction(0), TestAction(1)) else emptySet() }
        }

        override fun calculateRewards(state: Picks): IntArray {
            if (state.steps.size < 3) return intArrayOf(0, 0, 0)
            val (a0, a1, a2) = state.steps.mapIndexed { i, step -> step[i]!! }
            fun score(win: Boolean) = if (win) 1 else -1
            return intArrayOf(score(a2 == 1), score(a2 != a0), score(a2 == a1))
        }

        override fun stateTransition(state: Picks, actions: List<TestAction?>): Picks {
            val turn = state.steps.size
            val action = requireLegalAction(actions, turn, calculateLegalActions(state)[turn], state)
            return Picks(state.steps + listOf(List(3) { if (it == turn) action.value else null }))
        }
    }

    private fun Picks.then(player: Int, value: Int) = Picks(steps + listOf(List(3) { if (it == player) value else null }))

    @Test
    fun threePlayerTurnBasedSearchModelsEachPlayersOwnReward() {
        for (seed in 0 until 5) {
            val agent = { MctsAgent(MctsConfig(iterations = 500), Random(seed)) }
            val start = threePlayerChain.initialState
            assertEquals("seed $seed", TestAction(0), agent().selectAction(0, start, threePlayerChain))
            val afterZero = start.then(0, 0)
            assertEquals("seed $seed", TestAction(1), agent().selectAction(1, afterZero, threePlayerChain))
            val afterOne = start.then(0, 1)
            assertEquals("seed $seed", TestAction(0), agent().selectAction(1, afterOne, threePlayerChain))
            assertEquals("seed $seed", TestAction(1), agent().selectAction(2, afterZero.then(1, 1), threePlayerChain))
        }
    }

    /** One player picks one of 20 moves, all scored the same, and the game ends. */
    private val twentyMoves = object : Simulator<Picks, TestAction> {
        private val moves = (0 until 20).map { TestAction(it) }.toSet()
        override val initialState = Picks()
        override fun numberOfPlayers() = 1
        override fun calculateLegalActions(state: Picks) = listOf(if (state.steps.isEmpty()) moves else emptySet())
        override fun calculateRewards(state: Picks) = intArrayOf(0)
        override fun stateTransition(state: Picks, actions: List<TestAction?>): Picks {
            val action = requireLegalAction(actions, 0, calculateLegalActions(state)[0], state)
            return Picks(state.steps + listOf(listOf(action.value)))
        }
    }

    @Test
    fun withTemperatureAnUnvisitedMoveIsNeverChosen() {
        // Five iterations visit five of the twenty moves; the other fifteen have weight 0.
        for (temperature in listOf(0.5, 1.0, 100.0)) {
            for (seed in 0 until 200) {
                val agent = MctsAgent(MctsConfig(iterations = 5, temperature = temperature), Random(seed))
                val result = agent.search(0, twentyMoves.initialState, twentyMoves)
                assertEquals(15, result.visits.values.count { it == 0 })
                assertTrue(
                    "temperature $temperature seed $seed chose ${result.action} with visits ${result.visits}",
                    result.visits.getValue(result.action!!) > 0
                )
            }
        }
    }
}
