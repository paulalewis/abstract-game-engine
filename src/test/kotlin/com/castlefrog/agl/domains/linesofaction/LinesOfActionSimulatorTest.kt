package com.castlefrog.agl.domains.linesofaction

import com.castlefrog.agl.IllegalActionException
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.BLACK
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.EMPTY
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.TURN_BLACK
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.TURN_WHITE
import com.castlefrog.agl.domains.linesofaction.LinesOfActionState.Companion.WHITE
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LinesOfActionSimulatorTest {

    private val simulator = LinesOfActionSimulator()

    // --- helpers ---

    private fun square(name: String): Pair<Int, Int> = (name[0] - 'a') to (name.substring(1).toInt() - 1)

    /** A move in algebraic notation, `b1-b3` or `b1xd3`. */
    private fun move(notation: String): LinesOfActionAction {
        val capture = 'x' in notation
        val (from, to) = notation.split('-', 'x')
        val (fx, fy) = square(from)
        val (tx, ty) = square(to)
        return LinesOfActionAction.move(fx, fy, tx, ty, capture)
    }

    /** An empty board with black pieces on [black] and white pieces on [white]. */
    private fun position(turn: Byte, black: List<String>, white: List<String>): LinesOfActionState {
        val state = LinesOfActionState(Array(LinesOfActionState.SIZE) { ByteArray(LinesOfActionState.SIZE) }, turn)
        for (name in black) square(name).let { (x, y) -> state.set(x, y, BLACK) }
        for (name in white) square(name).let { (x, y) -> state.set(x, y, WHITE) }
        return state
    }

    private fun at(state: LinesOfActionState, name: String): Byte = square(name).let { (x, y) -> state.get(x, y) }

    private fun legal(state: LinesOfActionState): Set<LinesOfActionAction> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    private fun movesFrom(state: LinesOfActionState, from: String): Set<String> {
        val (x, y) = square(from)
        return legal(state).filter { it.fromX == x && it.fromY == y }.map { it.toString() }.toSet()
    }

    private fun play(state: LinesOfActionState, vararg notations: String): LinesOfActionState {
        var s = state
        for (n in notations) {
            val a = if (n == "pass") LinesOfActionAction.pass() else move(n)
            s = simulator.stateTransition(s, if (s.agentTurn == TURN_BLACK) listOf(a, null) else listOf(null, a))
        }
        return s
    }

    private fun isOver(state: LinesOfActionState): Boolean = simulator.calculateLegalActions(state).all { it.isEmpty() }

    /**
     * Black d4 and h8, white a4, d1, d8 and g1. The lines through d4 hold 2 pieces on the
     * rank, 3 on the file, 2 on each diagonal.
     */
    private fun starPosition(): LinesOfActionState =
        position(TURN_BLACK, black = listOf("d4", "h8"), white = listOf("a4", "d1", "d8", "g1"))

    // --- start ---

    @Test
    fun blackMovesFirstWithThirtySixMoves() {
        val state = simulator.initialState
        val moves = legal(state)
        assertEquals(36, moves.size)
        assertTrue(simulator.calculateLegalActions(state)[1].isEmpty())
        // Each piece has one file move, one move along each diagonal that stays on the board,
        // and the corner pieces of each row a rank move of six over their own pieces.
        assertEquals(setOf("b1-b3", "b1-d3", "b1-h1"), movesFrom(state, "b1"))
        assertEquals(setOf("c1-c3", "c1-e3", "c1xa3"), movesFrom(state, "c1"))
        assertEquals(setOf("g8-g6", "g8-e6", "g8-a8"), movesFrom(state, "g8"))
        assertEquals(4, moves.count { it.isCapture })
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
        assertFalse(simulator.isTerminalState(state))
    }

    @Test
    fun whiteAlsoHasThirtySixMovesFromTheStart() {
        val state = simulator.initialState
        state.agentTurn = TURN_WHITE
        assertEquals(36, legal(state).size)
        assertEquals(setOf("a2-c2", "a2-c4", "a2-a8"), movesFrom(state, "a2"))
    }

    @Test
    fun startingSetupHasTwelvePiecesEachAndEmptyCorners() {
        val state = simulator.initialState
        val black = (1..6).flatMap { listOf(LinesOfActionState.squareName(it, 0), LinesOfActionState.squareName(it, 7)) }
        val white = (1..6).flatMap { listOf(LinesOfActionState.squareName(0, it), LinesOfActionState.squareName(7, it)) }
        black.forEach { assertEquals(it, BLACK, at(state, it)) }
        white.forEach { assertEquals(it, WHITE, at(state, it)) }
        listOf("a1", "a8", "h1", "h8").forEach { assertEquals(it, EMPTY, at(state, it)) }
    }

    // --- distance ---

    @Test
    fun distanceIsThePiecesOnTheLineInAllEightDirections() {
        val state = starPosition()
        assertEquals(
            setOf(
                "d4-f4", "d4-b4", // rank: a4, d4
                "d4-d7", "d4xd1", // file: d1, d4, d8
                "d4-f6", "d4-b2", // diagonal: d4, h8
                "d4-b6", "d4-f2" // anti-diagonal: d4, g1
            ),
            movesFrom(state, "d4")
        )
    }

    @Test
    fun distanceCountsPiecesBehindTheMover() {
        // On the file, d1 is behind the mover going up, yet d4 still moves three.
        val state = starPosition()
        assertTrue(simulator.isLegalAction(state, 0, move("d4-d7")))
        assertFalse(simulator.isLegalAction(state, 0, move("d4-d6")))
        assertFalse(simulator.isLegalAction(state, 0, move("d4-d5")))
        assertFalse(simulator.isLegalAction(state, 0, move("d4-e4")))
        assertFalse(simulator.isLegalAction(state, 0, move("d4-e6")))
    }

    // --- jumping, blocking, capturing ---

    @Test
    fun aPieceMayJumpItsOwnPieces() {
        val state = position(TURN_BLACK, black = listOf("a1", "b1", "h8"), white = listOf("e5", "g5"))
        assertTrue(movesFrom(state, "a1").contains("a1-c1"))
        // b1-h1 at the start jumps five of black's own pieces.
        assertTrue(legal(simulator.initialState).contains(move("b1-h1")))
    }

    @Test
    fun anOpposingPieceBlocks() {
        val state = position(TURN_BLACK, black = listOf("a1", "h8"), white = listOf("b2", "e8"))
        // The long diagonal holds a1, b2 and h8, so a1 would go to d4 over white's b2.
        assertFalse(movesFrom(state, "a1").contains("a1-d4"))
        assertFalse(simulator.isLegalAction(state, 0, move("a1-d4")))
        // h8 goes three the other way, over empty squares.
        assertTrue(movesFrom(state, "h8").contains("h8-e5"))
    }

    @Test
    fun aPieceCannotLandOnItsOwnPiece() {
        val state = position(TURN_BLACK, black = listOf("a1", "c1", "h8"), white = listOf("e5", "g5"))
        assertFalse(movesFrom(state, "a1").contains("a1-c1"))
        assertFalse(simulator.isLegalAction(state, 0, move("a1-c1")))
        assertFalse(simulator.isLegalAction(state, 0, move("a1xc1")))
    }

    @Test
    fun landingOnAnOpposingPieceCapturesIt() {
        val state = starPosition()
        val next = play(state, "d4xd1")
        assertEquals(BLACK, at(next, "d1"))
        assertEquals(EMPTY, at(next, "d4"))
        assertEquals(3, (0 until 8).sumOf { x -> (0 until 8).count { y -> next.get(x, y) == WHITE } })
        assertEquals(TURN_WHITE, next.agentTurn)
    }

    @Test
    fun theCaptureFlagMustMatchTheBoard() {
        val state = starPosition()
        assertFalse(simulator.isLegalAction(state, 0, move("d4-d1")))
        assertFalse(simulator.isLegalAction(state, 0, move("d4xd7")))
        assertThrows(IllegalActionException::class.java) { play(state, "d4-d1") }
    }

    @Test
    fun movingOutOfTurnOrAnOpposingPieceIsIllegal() {
        val state = starPosition()
        assertFalse(simulator.isLegalAction(state, 1, move("d4-d7")))
        assertFalse(simulator.isLegalAction(state, 0, move("a4-c4")))
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(state, listOf(null, move("d4-d7")))
        }
    }

    // --- winning ---

    @Test
    fun connectingAllPiecesWins() {
        val state = position(TURN_BLACK, black = listOf("a1", "b1", "d4"), white = listOf("h6", "h4"))
        assertFalse(isOver(state))
        val next = play(state, "d4-b2")
        assertTrue(isOver(next))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(next))
    }

    @Test
    fun connectingDiagonallyCounts() {
        val state = position(TURN_BLACK, black = listOf("a1", "b2", "c3"), white = listOf("h6", "h4"))
        assertTrue(simulator.isConnected(state, BLACK))
        assertTrue(isOver(state))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(state))
    }

    @Test
    fun aPlayerWithOnePieceHasWon() {
        val state = position(TURN_BLACK, black = listOf("e3", "h8", "a8"), white = listOf("a1", "e5"))
        val next = play(state, "e3xe5")
        assertTrue(simulator.isConnected(next, WHITE))
        assertFalse(simulator.isConnected(next, BLACK))
        assertTrue(isOver(next))
        assertArrayEquals(intArrayOf(-1, 1), simulator.calculateRewards(next))
    }

    @Test
    fun aCaptureThatLeavesTheCapturedPlayerConnectedLosesForTheMover() {
        val state = position(TURN_BLACK, black = listOf("e3", "h8", "a8"), white = listOf("a1", "a2", "e5"))
        assertFalse(isOver(state))
        val next = play(state, "e3xe5")
        assertTrue(isOver(next))
        assertArrayEquals(intArrayOf(-1, 1), simulator.calculateRewards(next))
    }

    @Test
    fun connectingBothSidesAtOnceIsADraw() {
        // e3xe5 joins black's e5 to d6 and leaves white's a8 and b8 as one group.
        val state = position(TURN_BLACK, black = listOf("e3", "d6"), white = listOf("a8", "b8", "e5"))
        assertFalse(isOver(state))
        val next = play(state, "e3xe5")
        assertTrue(simulator.isConnected(next, BLACK))
        assertTrue(simulator.isConnected(next, WHITE))
        assertTrue(isOver(next))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(next))
    }

    // --- passing ---

    /** Black's a1 and h8 are each hemmed in by white pieces in their corner. */
    private fun trappedPosition(): LinesOfActionState = position(
        TURN_BLACK,
        black = listOf("a1", "h8"),
        white = listOf("a2", "b1", "b2", "h7", "g8", "g7")
    )

    @Test
    fun aPlayerWithNoMoveMustPass() {
        val state = trappedPosition()
        assertEquals(setOf(LinesOfActionAction.pass()), legal(state))
        assertTrue(simulator.isLegalAction(state, 0, LinesOfActionAction.pass()))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
        val next = play(state, "pass")
        assertEquals(TURN_WHITE, next.agentTurn)
        assertEquals(state.toString(), next.toString())
        assertTrue(legal(next).isNotEmpty())
        assertFalse(legal(next).contains(LinesOfActionAction.pass()))
    }

    @Test
    fun passingIsIllegalWhenAMoveExists() {
        val state = simulator.initialState
        assertFalse(legal(state).contains(LinesOfActionAction.pass()))
        assertFalse(simulator.isLegalAction(state, 0, LinesOfActionAction.pass()))
        assertThrows(IllegalActionException::class.java) { play(state, "pass") }
    }

    // --- draws ---

    @Test
    fun thirdRepetitionIsADraw() {
        val start = starPosition()
        val cycle = arrayOf("d4-d7", "g1-e1", "d7-d4", "e1-g1")
        val twice = play(start, *cycle)
        assertEquals(start.positionKey(), twice.positionKey())
        assertFalse(isOver(twice))
        val almost = play(twice, *cycle.copyOfRange(0, 3))
        assertFalse(isOver(almost))
        val thrice = play(almost, cycle[3])
        assertTrue(isOver(thrice))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(thrice))
        assertFalse(simulator.isLegalAction(thrice, 0, move("d4-d7")))
    }

    @Test
    fun aCaptureClearsThePositionHistory() {
        val state = play(simulator.initialState, "b1-b3", "a2-c2")
        assertEquals(2, state.positionHistory.size)
        val next = play(state, "c1xa3")
        assertTrue(next.positionHistory.isEmpty())
    }

    @Test
    fun aConnectionWinsEvenOnARepeatedPosition() {
        val state = position(TURN_BLACK, black = listOf("a1", "b2"), white = listOf("h6", "h4"))
        state.positionHistory.add(state.positionKey())
        state.positionHistory.add(state.positionKey())
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(state))
    }

    @Test
    fun randomGamesEndAndIsTerminalStateAgreesWithLegalActions() {
        val random = kotlin.random.Random(7)
        repeat(20) {
            var state = simulator.initialState
            var plies = 0
            while (true) {
                assertEquals(isOver(state), simulator.isTerminalState(state))
                if (isOver(state)) break
                val action = legal(state).random(random)
                state = simulator.stateTransition(
                    state,
                    if (state.agentTurn == TURN_BLACK) listOf(action, null) else listOf(null, action)
                )
                plies += 1
                assertTrue("game ran past 2000 plies", plies < 2000)
            }
        }
    }
}
