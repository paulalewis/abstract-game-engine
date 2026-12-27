package com.castlefrog.agl.domains.amazons

import com.castlefrog.agl.IllegalActionException
import com.castlefrog.agl.domains.amazons.AmazonsState.Companion.ARROW
import com.castlefrog.agl.domains.amazons.AmazonsState.Companion.BLACK
import com.castlefrog.agl.domains.amazons.AmazonsState.Companion.EMPTY
import com.castlefrog.agl.domains.amazons.AmazonsState.Companion.TURN_BLACK
import com.castlefrog.agl.domains.amazons.AmazonsState.Companion.TURN_WHITE
import com.castlefrog.agl.domains.amazons.AmazonsState.Companion.WHITE
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AmazonsSimulatorTest {

    private val simulator = AmazonsSimulator()

    // --- helpers ---

    /** (x, y) of a square named like `d1` or `j10`. */
    private fun square(name: String): Pair<Int, Int> = (name[0] - 'a') to (name.substring(1).toInt() - 1)

    /** An action from notation such as `d1-d7/g7`. */
    private fun turn(notation: String): AmazonsAction {
        val (move, arrow) = notation.split('/')
        val (from, to) = move.split('-')
        val (fx, fy) = square(from)
        val (tx, ty) = square(to)
        val (ax, ay) = square(arrow)
        return AmazonsAction(fx, fy, tx, ty, ax, ay)
    }

    /** An empty board with [pieces] placed by square name. */
    private fun position(turn: Byte, vararg pieces: Pair<String, Byte>): AmazonsState {
        val state = AmazonsState(Array(AmazonsState.SIZE) { ByteArray(AmazonsState.SIZE) }, turn)
        for ((name, piece) in pieces) {
            val (x, y) = square(name)
            state.set(x, y, piece)
        }
        return state
    }

    private fun at(state: AmazonsState, name: String): Byte {
        val (x, y) = square(name)
        return state.get(x, y)
    }

    private fun legal(state: AmazonsState): Set<AmazonsAction> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    private fun play(state: AmazonsState, vararg notations: String): AmazonsState {
        var s = state
        for (n in notations) {
            val a = turn(n)
            s = simulator.stateTransition(s, if (s.agentTurn.toInt() == 0) listOf(a, null) else listOf(null, a))
        }
        return s
    }

    /** Landing squares of the amazon on [from], as names. */
    private fun landings(state: AmazonsState, from: String): Set<String> {
        val (fx, fy) = square(from)
        return legal(state).filter { it.fromX == fx && it.fromY == fy }
            .map { AmazonsState.squareName(it.toX, it.toY) }.toSet()
    }

    /** Arrow squares after the amazon on [from] moves to [to], as names. */
    private fun shots(state: AmazonsState, from: String, to: String): Set<String> {
        val (fx, fy) = square(from)
        val (tx, ty) = square(to)
        return legal(state).filter { it.fromX == fx && it.fromY == fy && it.toX == tx && it.toY == ty }
            .map { AmazonsState.squareName(it.arrowX, it.arrowY) }.toSet()
    }

    // --- start ---

    @Test
    fun whiteMovesFirstWith2176Turns() {
        val state = simulator.initialState
        val legal = simulator.calculateLegalActions(state)
        assertEquals(2176, legal[0].size)
        assertTrue(legal[1].isEmpty())
        assertTrue(legal[0].contains(turn("d1-d7/g7")))
        assertFalse(simulator.isTerminalState(state))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
    }

    @Test
    fun blackAlsoHas2176TurnsInTheMirroredStart() {
        val state = AmazonsState(agentTurn = TURN_BLACK)
        assertEquals(2176, legal(state).size)
    }

    @Test
    fun aTurnMovesTheAmazonAndLeavesAnArrow() {
        val state = play(simulator.initialState, "d1-d7/g7")
        assertEquals(TURN_BLACK, state.agentTurn)
        assertEquals(EMPTY, at(state, "d1"))
        assertEquals(WHITE, at(state, "d7"))
        assertEquals(ARROW, at(state, "g7"))
        assertTrue(simulator.calculateLegalActions(state)[0].isEmpty())
    }

    // --- moves and shots ---

    @Test
    fun amazonMovesLikeAQueenOnAnOpenBoard() {
        val state = position(TURN_WHITE, "e5" to WHITE, "a10" to BLACK)
        // 9 squares along the rank, 9 along the file, 9 on the a1-j10 diagonal and 8 on the a9-i1 diagonal.
        val expected = mutableSetOf<String>()
        for (x in 0 until 10) if (x != 4) expected.add(AmazonsState.squareName(x, 4))
        for (y in 0 until 10) if (y != 4) expected.add(AmazonsState.squareName(4, y))
        for (d in -4..5) if (d != 0) expected.add(AmazonsState.squareName(4 + d, 4 + d))
        for (d in -4..4) if (d != 0) expected.add(AmazonsState.squareName(4 + d, 4 - d))
        assertEquals(expected, landings(state, "e5"))
        assertEquals(35, expected.size)
    }

    @Test
    fun amazonsAndArrowsBlockMoves() {
        val state = position(
            TURN_WHITE,
            "e5" to WHITE,
            "e7" to BLACK, // file up: only e6
            "g5" to ARROW, // rank right: only f5
            "f6" to WHITE, // own amazon blocks the up-right diagonal
            "c3" to ARROW // down-left diagonal: only d4
        )
        val fromE5 = landings(state, "e5")
        assertTrue(fromE5.contains("e6"))
        assertFalse(fromE5.contains("e7"))
        assertFalse(fromE5.contains("e8"))
        assertTrue(fromE5.contains("f5"))
        assertFalse(fromE5.contains("g5"))
        assertFalse(fromE5.contains("h5"))
        assertFalse(fromE5.contains("f6"))
        assertFalse(fromE5.contains("g7"))
        assertTrue(fromE5.contains("d4"))
        assertFalse(fromE5.contains("c3"))
        assertFalse(fromE5.contains("b2"))
        // Not a queen line.
        assertFalse(fromE5.contains("f7"))
        assertFalse(simulator.isLegalAction(state, 0, turn("e5-f7/f8")))
        assertFalse(simulator.isLegalAction(state, 0, turn("e5-e8/e9")))
    }

    @Test
    fun amazonsAndArrowsBlockShots() {
        val state = position(TURN_WHITE, "a1" to WHITE, "c3" to BLACK, "a4" to ARROW, "j10" to BLACK)
        // From b2 the c3 amazon blocks the diagonal, while the b-file is open.
        val fromB2 = shots(state, "a1", "b2")
        assertFalse(fromB2.contains("c3"))
        assertFalse(fromB2.contains("d4"))
        assertTrue(fromB2.contains("b10"))
        // From a2 the arrow on a4 blocks the file.
        val fromA2 = shots(state, "a1", "a2")
        assertTrue(fromA2.contains("a3"))
        assertFalse(fromA2.contains("a4"))
        assertFalse(fromA2.contains("a5"))
        assertFalse(simulator.isLegalAction(state, 0, turn("a1-a2/a5")))
        assertFalse(simulator.isLegalAction(state, 0, turn("a1-b2/d4")))
        // An arrow can't land where it starts, on the amazon itself.
        assertFalse(simulator.isLegalAction(state, 0, turn("a1-b2/b2")))
    }

    @Test
    fun arrowMayLandOnOrPassThroughTheSquareJustLeft() {
        val state = position(TURN_WHITE, "d4" to WHITE, "j10" to BLACK)
        val back = shots(state, "d4", "d6")
        assertTrue(back.contains("d4"))
        assertTrue(back.contains("d3"))
        assertTrue(back.contains("d1"))
        val next = play(state, "d4-d6/d1")
        assertEquals(ARROW, at(next, "d1"))
        assertEquals(EMPTY, at(next, "d4"))
        assertEquals(WHITE, at(next, "d6"))
        assertEquals(TURN_BLACK, next.agentTurn)
        assertTrue(simulator.isLegalAction(state, 0, turn("d4-g7/d4")))
    }

    @Test
    fun arrowsStayForTheRestOfTheGame() {
        var state = play(simulator.initialState, "d1-d7/g7")
        val random = Random(1)
        repeat(20) {
            val legal = legal(state)
            // Nothing may move onto, shoot onto, or cross g7.
            for (a in legal) {
                assertFalse(a.toX == 6 && a.toY == 6)
                assertFalse(a.arrowX == 6 && a.arrowY == 6)
            }
            state = simulator.stateTransition(
                state,
                if (state.agentTurn.toInt() == 0) listOf(legal.random(random), null) else listOf(null, legal.random(random))
            )
            assertEquals(ARROW, at(state, "g7"))
        }
        // The g10 amazon can't pass g7 down the g-file.
        val blocked = position(TURN_BLACK, "g10" to BLACK, "g7" to ARROW, "a1" to WHITE)
        assertTrue(landings(blocked, "g10").containsAll(setOf("g9", "g8")))
        assertFalse(landings(blocked, "g10").any { it.startsWith("g") && it.substring(1).toInt() < 7 })
    }

    @Test
    fun onlyTheSideToMoveHasActions() {
        val state = simulator.initialState
        assertFalse(simulator.isLegalAction(state, 1, turn("d10-d4/d10")))
        // A black amazon can't be moved by white.
        assertFalse(simulator.isLegalAction(state, 0, turn("d10-d4/d10")))
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(state, listOf(null, turn("d10-d4/d10")))
        }
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(state, listOf(turn("d1-d10/d9"), null))
        }
    }

    @Test
    fun offBoardActionsAreIllegal() {
        val state = simulator.initialState
        assertFalse(simulator.isLegalAction(state, 0, AmazonsAction(3, 0, 3, -1, 3, 1)))
        assertFalse(simulator.isLegalAction(state, 0, AmazonsAction(3, 0, 3, 5, 3, 10)))
    }

    // --- end ---

    @Test
    fun sideToMoveLosesWhenNoAmazonCanMove() {
        // White's only amazon is boxed into a1; black can still move.
        val state = position(TURN_WHITE, "a1" to WHITE, "a2" to ARROW, "b1" to ARROW, "b2" to BLACK, "j10" to BLACK)
        assertTrue(legal(state).isEmpty())
        assertTrue(simulator.isTerminalState(state))
        assertArrayEquals(intArrayOf(-1, 1), simulator.calculateRewards(state))
        assertTrue(simulator.calculateLegalActions(state).all { it.isEmpty() })

        val blackStuck = position(TURN_BLACK, "j10" to BLACK, "j9" to ARROW, "i10" to ARROW, "i9" to ARROW, "a1" to WHITE)
        assertTrue(simulator.isTerminalState(blackStuck))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(blackStuck))
    }

    @Test
    fun anAmazonThatCanMoveAlwaysHasAShotBack() {
        // White's amazon can only step to b1, and every square around b1 but a1 is filled. The shot back
        // onto a1 completes the turn, so a player who can move can never be stuck without a shot.
        val state = position(
            TURN_WHITE,
            "a1" to WHITE, "a2" to ARROW, "b2" to ARROW, "c2" to ARROW, "c1" to ARROW,
            "j10" to BLACK
        )
        assertEquals(setOf(turn("a1-b1/a1")), legal(state))
        assertFalse(simulator.isTerminalState(state))
        val next = play(state, "a1-b1/a1")
        assertEquals(ARROW, at(next, "a1"))
        assertEquals(TURN_BLACK, next.agentTurn)
        // Now white is boxed in on b1, but it is black's turn and black can move.
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(next))
        val whiteAgain = play(next, "j10-j9/j10")
        assertTrue(simulator.isTerminalState(whiteAgain))
        assertArrayEquals(intArrayOf(-1, 1), simulator.calculateRewards(whiteAgain))
    }

    @Test
    fun randomGamesEndWithinNinetyTwoTurnsWithAWinner() {
        val random = Random(7)
        repeat(5) {
            var state = simulator.initialState
            var turns = 0
            while (!simulator.isTerminalState(state)) {
                val legal = legal(state)
                assertTrue(legal.isNotEmpty())
                val a = legal.random(random)
                state = simulator.stateTransition(
                    state,
                    if (state.agentTurn.toInt() == 0) listOf(a, null) else listOf(null, a)
                )
                turns += 1
            }
            assertTrue(turns <= 92)
            assertTrue(simulator.calculateLegalActions(state).all { it.isEmpty() })
            val rewards = simulator.calculateRewards(state)
            val loser = state.agentTurn.toInt()
            assertEquals(-1, rewards[loser])
            assertEquals(1, rewards[1 - loser])
        }
    }
}
