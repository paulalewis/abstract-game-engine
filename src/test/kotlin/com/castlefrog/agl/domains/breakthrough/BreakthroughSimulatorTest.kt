package com.castlefrog.agl.domains.breakthrough

import com.castlefrog.agl.IllegalActionException
import com.castlefrog.agl.domains.breakthrough.BreakthroughState.Companion.BLACK
import com.castlefrog.agl.domains.breakthrough.BreakthroughState.Companion.EMPTY
import com.castlefrog.agl.domains.breakthrough.BreakthroughState.Companion.TURN_BLACK
import com.castlefrog.agl.domains.breakthrough.BreakthroughState.Companion.TURN_WHITE
import com.castlefrog.agl.domains.breakthrough.BreakthroughState.Companion.WHITE
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class BreakthroughSimulatorTest {

    private val simulator = BreakthroughSimulator()

    // --- helpers ---

    /** (x, y) of a square named in algebraic notation, such as `b2`. */
    private fun square(name: String): Pair<Int, Int> = (name[0] - 'a') to (name.substring(1).toInt() - 1)

    private fun move(from: String, to: String): BreakthroughAction {
        val (fx, fy) = square(from)
        val (tx, ty) = square(to)
        return BreakthroughAction(fx, fy, tx, ty)
    }

    private fun capture(from: String, to: String): BreakthroughAction = move(from, to).copy(capture = true)

    /** An empty board with [pieces] placed by square name. */
    private fun position(turn: Byte, vararg pieces: Pair<String, Byte>): BreakthroughState {
        val state = BreakthroughState(Array(BreakthroughState.SIZE) { ByteArray(BreakthroughState.SIZE) }, turn)
        for ((name, piece) in pieces) {
            val (x, y) = square(name)
            state.set(x, y, piece)
        }
        return state
    }

    private fun at(state: BreakthroughState, name: String): Byte {
        val (x, y) = square(name)
        return state.get(x, y)
    }

    private fun legal(state: BreakthroughState): Set<BreakthroughAction> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    private fun actionsFor(state: BreakthroughState, action: BreakthroughAction): List<BreakthroughAction?> =
        if (state.agentTurn.toInt() == 0) listOf(action, null) else listOf(null, action)

    private fun play(state: BreakthroughState, vararg actions: BreakthroughAction): BreakthroughState {
        var s = state
        for (a in actions) s = simulator.stateTransition(s, actionsFor(s, a))
        return s
    }

    private fun assertIllegal(state: BreakthroughState, action: BreakthroughAction) {
        assertFalse(action.toString(), action in legal(state))
        assertFalse(action.toString(), simulator.isLegalAction(state, state.agentTurn.toInt(), action))
        assertThrows(IllegalActionException::class.java) { simulator.stateTransition(state, actionsFor(state, action)) }
    }

    private fun assertOver(state: BreakthroughState, rewards: IntArray) {
        assertTrue(simulator.isTerminalState(state))
        assertTrue(simulator.calculateLegalActions(state).all { it.isEmpty() })
        assertArrayEquals(rewards, simulator.calculateRewards(state))
    }

    // --- start ---

    @Test
    fun whiteMovesFirstWithTwentyTwoMoves() {
        val state = simulator.initialState
        val moves = legal(state)
        // 8 straight moves and 14 diagonal moves from rank 2; rank 1 is blocked.
        assertEquals(22, moves.size)
        assertEquals(8, moves.count { it.fromX == it.toX })
        assertTrue(moves.all { it.fromY == 1 && it.toY == 2 && !it.capture })
        assertTrue(move("b2", "b3") in moves)
        assertTrue(move("a2", "b3") in moves)
        assertFalse(move("a2", "a1") in moves)
        assertTrue(simulator.calculateLegalActions(state)[1].isEmpty())
        assertFalse(simulator.isTerminalState(state))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
    }

    @Test
    fun blackRepliesWithTwentyTwoMoves() {
        val state = play(simulator.initialState, move("d2", "d3"))
        assertEquals(TURN_BLACK, state.agentTurn)
        val moves = legal(state)
        assertEquals(22, moves.size)
        assertTrue(moves.all { it.fromY == 6 && it.toY == 5 })
        assertTrue(move("h7", "g6") in moves)
        assertTrue(simulator.calculateLegalActions(state)[0].isEmpty())
    }

    // --- moves ---

    @Test
    fun straightMoveIsBlockedByOwnPiece() {
        val state = position(TURN_WHITE, "d4" to WHITE, "d5" to WHITE, "a8" to BLACK)
        assertIllegal(state, move("d4", "d5"))
        assertIllegal(state, capture("d4", "d5"))
        assertTrue(move("d4", "c5") in legal(state))
        assertTrue(move("d4", "e5") in legal(state))
    }

    @Test
    fun straightMoveIsBlockedByOpponentAndCannotCapture() {
        val state = position(TURN_WHITE, "d4" to WHITE, "d5" to BLACK)
        assertIllegal(state, move("d4", "d5"))
        assertIllegal(state, capture("d4", "d5"))
        assertEquals(setOf(move("d4", "c5"), move("d4", "e5")), legal(state))

        val black = position(TURN_BLACK, "d5" to BLACK, "d4" to WHITE)
        assertIllegal(black, move("d5", "d4"))
        assertIllegal(black, capture("d5", "d4"))
        assertEquals(setOf(move("d5", "c4"), move("d5", "e4")), legal(black))
    }

    @Test
    fun pieceMovesStraightOrDiagonallyToEmptySquares() {
        val state = position(TURN_WHITE, "d4" to WHITE, "a8" to BLACK)
        assertEquals(setOf(move("d4", "c5"), move("d4", "d5"), move("d4", "e5")), legal(state))
        val next = play(state, move("d4", "e5"))
        assertEquals(WHITE, at(next, "e5"))
        assertEquals(EMPTY, at(next, "d4"))
        assertEquals(TURN_BLACK, next.agentTurn)
    }

    @Test
    fun edgePieceHasOneDiagonal() {
        val state = position(TURN_WHITE, "a4" to WHITE, "h8" to BLACK)
        assertEquals(setOf(move("a4", "a5"), move("a4", "b5")), legal(state))
        val black = position(TURN_BLACK, "h5" to BLACK, "a1" to WHITE)
        assertEquals(setOf(move("h5", "h4"), move("h5", "g4")), legal(black))
    }

    @Test
    fun blackMovesTowardRankOne() {
        val state = position(TURN_BLACK, "d5" to BLACK, "a1" to WHITE)
        assertEquals(setOf(move("d5", "c4"), move("d5", "d4"), move("d5", "e4")), legal(state))
    }

    @Test
    fun diagonalCaptureIsOptional() {
        val state = position(TURN_WHITE, "d4" to WHITE, "e5" to BLACK, "c5" to WHITE, "a8" to BLACK)
        val moves = legal(state)
        val expected = setOf(
            capture("d4", "e5"), move("d4", "d5"),
            move("c5", "b6"), move("c5", "c6"), move("c5", "d6")
        )
        assertEquals(expected, moves)
        assertIllegal(state, move("d4", "e5"))
        assertIllegal(state, move("d4", "c5"))
        assertIllegal(state, capture("d4", "c5"))

        val next = play(state, capture("d4", "e5"))
        assertEquals(WHITE, at(next, "e5"))
        assertEquals(EMPTY, at(next, "d4"))
        assertEquals(TURN_BLACK, next.agentTurn)
        assertFalse(simulator.isTerminalState(next))
    }

    @Test
    fun blackCapturesDiagonally() {
        val state = position(TURN_BLACK, "e5" to BLACK, "d4" to WHITE, "h1" to WHITE)
        assertEquals(setOf(capture("e5", "d4"), move("e5", "e4"), move("e5", "f4")), legal(state))
        val next = play(state, capture("e5", "d4"))
        assertEquals(BLACK, at(next, "d4"))
        assertEquals(EMPTY, at(next, "e5"))
    }

    @Test
    fun captureFlagMustMatchTarget() {
        val state = position(TURN_WHITE, "d4" to WHITE, "e5" to BLACK)
        // c5 is empty, so a capture there is illegal.
        assertIllegal(state, capture("d4", "c5"))
        // e5 holds a black piece, so a plain move there is illegal.
        assertIllegal(state, move("d4", "e5"))
    }

    @Test
    fun noBackwardOrSidewaysMoves() {
        val state = position(TURN_WHITE, "d4" to WHITE, "a8" to BLACK, "c3" to BLACK)
        for (to in listOf("d3", "e3", "c4", "e4", "d6", "f6")) assertIllegal(state, move("d4", to))
        assertIllegal(state, capture("d4", "c3"))

        val black = position(TURN_BLACK, "d5" to BLACK, "h1" to WHITE, "e6" to WHITE)
        for (to in listOf("d6", "c6", "c5", "e5")) assertIllegal(black, move("d5", to))
        assertIllegal(black, capture("d5", "e6"))
    }

    @Test
    fun onlyThePlayerToMoveMayMove() {
        val state = simulator.initialState
        assertIllegal(state, move("d7", "d6"))
        assertFalse(simulator.isLegalAction(state, 1, move("d2", "d3")))
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(state, listOf(null, move("d7", "d6")))
        }
        assertThrows(IllegalActionException::class.java) { simulator.stateTransition(state, emptyList()) }
    }

    // --- game end ---

    @Test
    fun whiteWinsByReachingRankEight() {
        val state = position(TURN_WHITE, "g7" to WHITE, "a8" to BLACK, "a2" to WHITE)
        val next = play(state, move("g7", "g8"))
        assertOver(next, intArrayOf(1, -1))
    }

    @Test
    fun whiteWinsByCapturingOntoRankEight() {
        val state = position(TURN_WHITE, "g7" to WHITE, "h8" to BLACK, "a5" to BLACK)
        val next = play(state, capture("g7", "h8"))
        assertOver(next, intArrayOf(1, -1))
    }

    @Test
    fun blackWinsByReachingRankOne() {
        val state = position(TURN_BLACK, "b2" to BLACK, "h1" to WHITE, "h7" to BLACK)
        val next = play(state, move("b2", "a1"))
        assertOver(next, intArrayOf(-1, 1))
    }

    @Test
    fun whiteWinsByCapturingEveryBlackPiece() {
        val state = position(TURN_WHITE, "d4" to WHITE, "e5" to BLACK, "a1" to WHITE)
        val next = play(state, capture("d4", "e5"))
        assertOver(next, intArrayOf(1, -1))
    }

    @Test
    fun blackWinsByCapturingEveryWhitePiece() {
        val state = position(TURN_BLACK, "e5" to BLACK, "d4" to WHITE, "h8" to BLACK)
        val next = play(state, capture("e5", "d4"))
        assertOver(next, intArrayOf(-1, 1))
    }

    @Test
    fun wonPositionAllowsNoMoves() {
        val state = position(TURN_BLACK, "c8" to WHITE, "d5" to BLACK)
        assertOver(state, intArrayOf(1, -1))
        assertIllegal(state, move("d5", "d4"))
    }

    @Test
    fun randomGamesAlwaysEndWithAWinner() {
        // Each move advances a piece one rank, so a side makes at most 16 * 6 moves before it
        // must win: 96 moves each and one winning move bound a game at 193 plies.
        val random = Random(66)
        repeat(300) {
            var state = simulator.initialState
            var plies = 0
            while (!simulator.isTerminalState(state)) {
                val moves = legal(state).toList()
                assertTrue("side to move has no move in\n$state", moves.isNotEmpty())
                state = play(state, moves[random.nextInt(moves.size)])
                plies++
                assertTrue(plies <= 193)
            }
            assertFalse(simulator.calculateRewards(state).contentEquals(intArrayOf(0, 0)))
        }
    }
}
