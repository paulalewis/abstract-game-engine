package com.castlefrog.agl.domains.hexdame

import com.castlefrog.agl.IllegalActionException
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.BLACK_KING
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.BLACK_MAN
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.EMPTY
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.TURN_BLACK
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.TURN_WHITE
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.WHITE_KING
import com.castlefrog.agl.domains.hexdame.HexdameState.Companion.WHITE_MAN
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HexdameSimulatorTest {

    private val simulator = HexdameSimulator()

    // --- helpers ---

    /** (x, y) of a cell named in MindSports notation, such as `f4`. */
    private fun cell(name: String): Pair<Int, Int> = (name[0] - 'a') to (name.substring(1).toInt() - 1)

    private fun move(from: String, to: String): HexdameAction {
        val (fx, fy) = cell(from)
        val (tx, ty) = cell(to)
        return HexdameAction(fx, fy, tx, ty)
    }

    /** An empty board with [pieces] placed by cell name. */
    private fun position(turn: Byte, vararg pieces: Pair<String, Byte>): HexdameState {
        val state = HexdameState(Array(HexdameState.SIZE) { ByteArray(HexdameState.SIZE) }, turn)
        for ((name, piece) in pieces) {
            val (x, y) = cell(name)
            require(HexdameState.isCell(x, y)) { "$name is off the board" }
            state.set(x, y, piece)
        }
        return state
    }

    private fun at(state: HexdameState, name: String): Byte {
        val (x, y) = cell(name)
        return state.get(x, y)
    }

    private fun legal(state: HexdameState): Set<HexdameAction> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    private fun play(state: HexdameState, vararg actions: HexdameAction): HexdameState {
        var s = state
        for (a in actions) {
            s = simulator.stateTransition(s, if (s.agentTurn.toInt() == 0) listOf(a, null) else listOf(null, a))
        }
        return s
    }

    private fun isOver(state: HexdameState): Boolean = simulator.calculateLegalActions(state).all { it.isEmpty() }

    // --- start ---

    @Test
    fun whiteMovesFirstWithFifteenMoves() {
        val state = simulator.initialState
        val moves = legal(state)
        assertEquals(15, moves.size)
        assertTrue(moves.contains(move("d4", "e5")))
        assertTrue(moves.contains(move("d4", "d5")))
        assertTrue(moves.contains(move("d1", "e1")))
        assertTrue(simulator.calculateLegalActions(state)[1].isEmpty())
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
    }

    @Test
    fun blackRepliesWithFifteenMoves() {
        val state = play(simulator.initialState, move("d1", "e1"))
        assertEquals(TURN_BLACK, state.agentTurn)
        assertEquals(15, legal(state).size)
        assertTrue(legal(state).contains(move("f6", "e6")))
    }

    @Test
    fun openingOnD4E5MustBeTaken() {
        // e5 sits next to f6 with d4 now empty behind it.
        val state = play(simulator.initialState, move("d4", "e5"))
        assertEquals(setOf(move("f6", "d4")), legal(state))
    }

    // --- men ---

    @Test
    fun menStepOnlyForward() {
        val white = position(TURN_WHITE, "e5" to WHITE_MAN, "i9" to BLACK_MAN)
        assertEquals(setOf(move("e5", "f5"), move("e5", "e6"), move("e5", "f6")), legal(white))
        val black = position(TURN_BLACK, "e5" to BLACK_MAN, "a1" to WHITE_MAN)
        assertEquals(setOf(move("e5", "d5"), move("e5", "e4"), move("e5", "d4")), legal(black))
    }

    @Test
    fun menCaptureInAllSixDirections() {
        val directions = listOf(1 to 0, 0 to 1, 1 to 1, -1 to 0, 0 to -1, -1 to -1)
        for ((dx, dy) in directions) {
            val state = position(TURN_WHITE, "e5" to WHITE_MAN)
            state.set(4 + dx, 4 + dy, BLACK_MAN)
            assertEquals(
                "direction ($dx, $dy)",
                setOf(HexdameAction(4, 4, 4 + 2 * dx, 4 + 2 * dy)),
                legal(state)
            )
        }
    }

    @Test
    fun captureIsMandatory() {
        // White can step with a5 or capture e4 backward with e5.
        val state = position(TURN_WHITE, "a5" to WHITE_MAN, "e5" to WHITE_MAN, "e4" to BLACK_MAN)
        assertEquals(setOf(move("e5", "e3")), legal(state))
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(state, listOf(move("a5", "b5"), null))
        }
    }

    @Test
    fun mostCapturesMustBeTaken() {
        // a5 can take one piece (b5); c3 can take two (d4, then f5).
        val state = position(
            TURN_WHITE,
            "a5" to WHITE_MAN, "b5" to BLACK_MAN,
            "c3" to WHITE_MAN, "d4" to BLACK_MAN, "f5" to BLACK_MAN
        )
        assertEquals(setOf(move("c3", "e5")), legal(state))
    }

    @Test
    fun kingCountsAsOnePiece() {
        // e5 may take the king on e6 or the man on f5: one piece either way, so both are legal.
        val state = position(TURN_WHITE, "e5" to WHITE_MAN, "e6" to BLACK_KING, "f5" to BLACK_MAN)
        assertEquals(setOf(move("e5", "e7"), move("e5", "g5")), legal(state))
    }

    @Test
    fun multiJumpRemovesPiecesOnlyAtTheEnd() {
        val start = position(TURN_WHITE, "c3" to WHITE_MAN, "d4" to BLACK_MAN, "f5" to BLACK_MAN, "i9" to BLACK_MAN)
        val mid = play(start, move("c3", "e5"))
        assertEquals(TURN_WHITE, mid.agentTurn)
        assertEquals(4, mid.mustContinueFromX)
        assertEquals(4, mid.mustContinueFromY)
        assertEquals(BLACK_MAN, at(mid, "d4")) // still on the board
        assertTrue(mid.isPendingCapture(3, 3))
        assertEquals(setOf(move("e5", "g5")), legal(mid))
        assertFalse(isOver(mid))

        val end = play(mid, move("e5", "g5"))
        assertEquals(TURN_BLACK, end.agentTurn)
        assertEquals(EMPTY, at(end, "d4"))
        assertEquals(EMPTY, at(end, "f5"))
        assertTrue(end.pendingCaptures.isEmpty())
        assertEquals(-1, end.mustContinueFromX)
    }

    @Test
    fun capturedPieceCannotBeJumpedAgainSoNoTurningBack() {
        // The king takes g5 and lands on h5 or i5; jumping back over g5 is not allowed.
        val state = position(TURN_WHITE, "e5" to WHITE_KING, "g5" to BLACK_MAN, "a1" to BLACK_MAN)
        assertEquals(setOf(move("e5", "h5"), move("e5", "i5")), legal(state))
        val next = play(state, move("e5", "h5"))
        assertEquals(TURN_BLACK, next.agentTurn)
        assertEquals(EMPTY, at(next, "g5"))
    }

    @Test
    fun capturedPieceStillBlocksTheLine() {
        // After e5 takes d4, the man on d4 stays until the end and blocks the line back to c3 and b2.
        // The only continuation is f5, so e5 must take d4 then f5; b2 is never reached.
        val state = position(
            TURN_WHITE,
            "c3" to WHITE_MAN, "d4" to BLACK_MAN, "f5" to BLACK_MAN, "b2" to BLACK_MAN
        )
        val mid = play(state, move("c3", "e5"))
        assertEquals(setOf(move("e5", "g5")), legal(mid))
    }

    // --- kings ---

    @Test
    fun kingFliesAlongSixLines() {
        val state = position(TURN_WHITE, "e5" to WHITE_KING, "g4" to BLACK_MAN)
        val moves = legal(state)
        assertEquals(24, moves.size)
        assertTrue(moves.contains(move("e5", "i9")))
        assertTrue(moves.contains(move("e5", "a1")))
        assertTrue(moves.contains(move("e5", "e9")))
        assertTrue(moves.contains(move("e5", "i5")))
    }

    @Test
    fun kingCapturesFromADistanceAndChoosesItsLanding() {
        val state = position(TURN_WHITE, "a5" to WHITE_KING, "d5" to BLACK_MAN)
        assertEquals(
            setOf(move("a5", "e5"), move("a5", "f5"), move("a5", "g5"), move("a5", "h5"), move("a5", "i5")),
            legal(state)
        )
    }

    @Test
    fun kingMustLandWhereTheCaptureContinues() {
        // From h5 the king can go on to take h6; from i5 it cannot.
        val state = position(TURN_WHITE, "e5" to WHITE_KING, "g5" to BLACK_MAN, "h6" to BLACK_MAN)
        assertEquals(setOf(move("e5", "h5")), legal(state))
        val mid = play(state, move("e5", "h5"))
        assertEquals(setOf(move("h5", "h7"), move("h5", "h8"), move("h5", "h9")), legal(mid))
    }

    // --- promotion ---

    @Test
    fun manPromotesOnTheFarBackRank() {
        val byNumber = play(position(TURN_WHITE, "h8" to WHITE_MAN, "a1" to BLACK_MAN), move("h8", "h9"))
        assertEquals(WHITE_KING, at(byNumber, "h9"))
        val byLetter = play(position(TURN_WHITE, "h8" to WHITE_MAN, "a1" to BLACK_MAN), move("h8", "i8"))
        assertEquals(WHITE_KING, at(byLetter, "i8"))
        val black = play(position(TURN_BLACK, "b2" to BLACK_MAN, "i9" to WHITE_MAN), move("b2", "a2"))
        assertEquals(BLACK_KING, at(black, "a2"))
    }

    @Test
    fun captureEndingOnBackRankPromotes() {
        val state = position(TURN_WHITE, "g7" to WHITE_MAN, "g8" to BLACK_MAN, "a1" to BLACK_MAN)
        val next = play(state, move("g7", "g9"))
        assertEquals(TURN_BLACK, next.agentTurn)
        assertEquals(WHITE_KING, at(next, "g9"))
    }

    @Test
    fun capturePassingThroughBackRankDoesNotPromote() {
        // g7 takes g8 landing on g9 (back rank), then f8 landing on e7.
        val state = position(TURN_WHITE, "g7" to WHITE_MAN, "g8" to BLACK_MAN, "f8" to BLACK_MAN, "a1" to BLACK_MAN)
        val mid = play(state, move("g7", "g9"))
        assertEquals(WHITE_MAN, at(mid, "g9"))
        assertEquals(setOf(move("g9", "e7")), legal(mid))
        val end = play(mid, move("g9", "e7"))
        assertEquals(WHITE_MAN, at(end, "e7"))
        assertEquals(TURN_BLACK, end.agentTurn)
    }

    // --- end of game ---

    @Test
    fun capturingTheLastPieceWins() {
        val state = position(TURN_WHITE, "e5" to WHITE_MAN, "e6" to BLACK_MAN)
        val next = play(state, move("e5", "e7"))
        assertTrue(isOver(next))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(next))
    }

    @Test
    fun noLegalMoveLoses() {
        // Black's man on c3 is hemmed in: its forward cells are white, and every landing beyond them is taken.
        val state = position(
            TURN_BLACK,
            "c3" to BLACK_MAN,
            "b3" to WHITE_MAN, "c2" to WHITE_MAN, "b2" to WHITE_MAN,
            "a3" to WHITE_MAN, "c1" to WHITE_MAN, "a1" to WHITE_MAN
        )
        assertTrue(isOver(state))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(state))
    }

    @Test
    fun threefoldRepetitionDraws() {
        val start = position(TURN_WHITE, "a3" to WHITE_KING, "i6" to BLACK_KING)
        val cycle = arrayOf(move("a3", "a4"), move("i6", "i7"), move("a4", "a3"), move("i7", "i6"))
        var state = play(start, *cycle)
        assertFalse(isOver(state))
        state = play(state, *cycle)
        assertEquals(8, state.positionHistory.size)
        assertTrue(isOver(state))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(state, listOf(move("a3", "a4"), null))
        }
    }

    @Test
    fun manMoveClearsRepetitionHistory() {
        val start = position(TURN_WHITE, "a3" to WHITE_KING, "b1" to WHITE_MAN, "i6" to BLACK_KING)
        var state = play(start, move("a3", "a4"), move("i6", "i7"))
        assertEquals(2, state.positionHistory.size)
        state = play(state, move("b1", "c1"))
        assertTrue(state.positionHistory.isEmpty())
        assertEquals(0, state.kingMoveCount)
    }

    @Test
    fun twentyFiveKingMovesEachDraws() {
        val state = position(TURN_WHITE, "a3" to WHITE_KING, "i6" to BLACK_KING)
        state.kingMoveCount = 49
        val next = play(state, move("a3", "a4"))
        assertEquals(50, next.kingMoveCount)
        assertTrue(isOver(next))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(next))
    }

    @Test
    fun countersDoNotChangeInTheMiddleOfAMultiJump() {
        val start = position(TURN_WHITE, "c3" to WHITE_KING, "d4" to BLACK_MAN, "f5" to BLACK_MAN, "i9" to BLACK_KING)
        start.kingMoveCount = 7
        start.positionHistory.add("x")
        val mid = play(start, move("c3", "e5"))
        assertEquals(7, mid.kingMoveCount)
        assertEquals(listOf("x"), mid.positionHistory)
    }
}
