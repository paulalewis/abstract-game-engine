package com.castlefrog.agl.domains.xiangqi

import com.castlefrog.agl.IllegalActionException
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.ADVISOR
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.CANNON
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.CHARIOT
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.ELEPHANT
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.GENERAL
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.HORSE
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.SOLDIER
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class XiangqiSimulatorTest {

    private val simulator = XiangqiSimulator()

    // --- helpers ---

    private fun red(type: Int): Byte = type.toByte()
    private fun black(type: Int): Byte = (-type).toByte()

    /** (x, y) of an ICCS point such as "e0". */
    private fun sq(name: String): Pair<Int, Int> = (name[0] - 'a') to (name[1] - '0')

    private fun name(x: Int, y: Int): String = "${'a' + x}$y"

    /** An ICCS move such as "h2e2". */
    private fun iccs(s: String): XiangqiAction = XiangqiAction(s[0] - 'a', s[1] - '0', s[2] - 'a', s[3] - '0')

    /**
     * Board with the red general on [redGeneral], the black general on [blackGeneral], and
     * [pieces] as point to piece. The default generals stand on different files.
     */
    /** A soldier each on the a- and i-files, away from the action, so the game is not drawn for want of attackers. */
    private val farSoldiers = mapOf("a3" to red(SOLDIER), "i6" to black(SOLDIER))

    private fun position(
        turn: Byte = XiangqiState.TURN_RED,
        redGeneral: String = "d0",
        blackGeneral: String = "f9",
        pieces: Map<String, Byte> = emptyMap()
    ): XiangqiState {
        // With no piece that can cross the river the game is drawn at once, so callers add one.
        val state = XiangqiState(Array(XiangqiState.FILES) { ByteArray(XiangqiState.RANKS) }, turn)
        sq(redGeneral).let { (x, y) -> state.set(x, y, red(GENERAL)) }
        sq(blackGeneral).let { (x, y) -> state.set(x, y, black(GENERAL)) }
        for ((s, p) in pieces) sq(s).let { (x, y) -> state.set(x, y, p) }
        return state
    }

    private fun moves(state: XiangqiState): Set<XiangqiAction> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    private fun moveNames(state: XiangqiState): Set<String> = moves(state).map { it.toString() }.toSet()

    /** Points the piece on [from] may move to. */
    private fun targets(state: XiangqiState, from: String): Set<String> {
        val (x, y) = sq(from)
        return moves(state).filter { it.fromX == x && it.fromY == y }.map { name(it.toX, it.toY) }.toSet()
    }

    private fun play(state: XiangqiState, vararg moves: String): XiangqiState {
        var s = state
        for (m in moves) {
            val a = iccs(m)
            s = simulator.stateTransition(s, if (s.agentTurn.toInt() == 0) listOf(a, null) else listOf(null, a))
        }
        return s
    }

    private fun isOver(state: XiangqiState): Boolean = simulator.calculateLegalActions(state).all { it.isEmpty() }

    private fun pieceAt(state: XiangqiState, point: String): Byte = sq(point).let { (x, y) -> state.get(x, y) }

    /** A red [piece] on [point] with both generals out of the way; a black soldier keeps the game from a material draw. */
    private fun alone(point: String, piece: Byte, turn: Byte = XiangqiState.TURN_RED) =
        position(turn = turn, pieces = mapOf(point to piece, "a9" to black(SOLDIER)))

    // --- start position ---

    @Test
    fun startPositionHas44Moves() {
        val legal = moveNames(simulator.initialState)
        // Soldiers 5, chariots 2 + 2, horses 2 + 2, elephants 2 + 2, advisors 1 + 1, general 1, cannons 12 + 12.
        assertEquals(44, legal.size)
        assertTrue(legal.containsAll(listOf("h2e2", "b2b9", "h0g2", "c0e2", "e3e4", "a0a1", "d0e1", "e0e1")))
        assertTrue(simulator.calculateLegalActions(simulator.initialState)[1].isEmpty())
    }

    @Test
    fun startPositionIsNotOverOrInCheck() {
        assertFalse(simulator.isInCheck(simulator.initialState))
        assertFalse(isOver(simulator.initialState))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(simulator.initialState))
    }

    @Test
    fun blackMovesTowardRank0() {
        val state = play(simulator.initialState, "h2e2")
        val legal = moveNames(state)
        // 45, not 44: with the h2 cannon gone, Black's h7 cannon may no longer capture on h0,
        // but it gains the quiet moves to h2 and h1.
        assertEquals(45, legal.size)
        assertTrue(legal.containsAll(listOf("e6e5", "h7e7", "b9c7", "h7h1", "b7b0")))
    }

    @Test
    fun cannonCapturesHorseOverSoldierFromTheStart() {
        val state = play(simulator.initialState, "b2b9")
        assertEquals(red(CANNON), pieceAt(state, "b9"))
    }

    // --- piece moves ---

    @Test
    fun generalStaysInThePalace() {
        assertEquals(setOf("d1", "e0"), targets(position(redGeneral = "d0", pieces = farSoldiers), "d0"))
        // f1 would face the black general on the open f-file.
        assertEquals(setOf("d1", "e2", "e0"), targets(position(redGeneral = "e1", blackGeneral = "f9", pieces = farSoldiers), "e1"))
        assertEquals(setOf("e2", "d1"), targets(position(redGeneral = "d2", pieces = farSoldiers), "d2"))
        val blackGen = position(XiangqiState.TURN_BLACK, redGeneral = "d0", blackGeneral = "f7", pieces = farSoldiers)
        assertEquals(setOf("f8", "e7"), targets(blackGen, "f7"))
    }

    @Test
    fun advisorStaysOnThePalaceDiagonals() {
        fun advisor(point: String) = position(redGeneral = "e0", pieces = mapOf(point to red(ADVISOR), "a9" to black(SOLDIER)))
        assertEquals(setOf("e1"), targets(advisor("f0"), "f0"))
        assertEquals(setOf("d0", "f0", "d2", "f2"), targets(advisor("e1"), "e1"))
        assertEquals(setOf("e1"), targets(advisor("d2"), "d2"))
    }

    @Test
    fun elephantMovesTwoDiagonallyAndIsBlockedAtItsEye() {
        assertEquals(setOf("c0", "g0", "c4", "g4"), targets(alone("e2", red(ELEPHANT)), "e2"))
        val blocked = position(pieces = mapOf("e2" to red(ELEPHANT), "f3" to black(SOLDIER)))
        assertEquals(setOf("c0", "g0", "c4"), targets(blocked, "e2"))
    }

    @Test
    fun elephantCannotCrossTheRiver() {
        assertEquals(setOf("a2", "e2"), targets(alone("c4", red(ELEPHANT)), "c4"))
        val blackElephant = position(XiangqiState.TURN_BLACK, pieces = mapOf("c5" to black(ELEPHANT), "a0" to red(SOLDIER)))
        assertEquals(setOf("a7", "e7"), targets(blackElephant, "c5"))
    }

    @Test
    fun horseMovesOneStraightThenOneDiagonal() {
        assertEquals(setOf("c3", "c5", "g3", "g5", "d2", "f2", "d6", "f6"), targets(alone("e4", red(HORSE)), "e4"))
    }

    @Test
    fun horseIsBlockedAtItsLegByEitherColour() {
        val byRed = position(pieces = mapOf("e4" to red(HORSE), "e5" to red(SOLDIER), "a9" to black(SOLDIER)))
        assertEquals(setOf("c3", "c5", "g3", "g5", "d2", "f2"), targets(byRed, "e4"))
        val byBlack = position(pieces = mapOf("e4" to red(HORSE), "d4" to black(SOLDIER)))
        assertEquals(setOf("g3", "g5", "d2", "f2", "d6", "f6"), targets(byBlack, "e4"))
        // A piece on the diagonal point does not block.
        val diagonal = position(pieces = mapOf("e4" to red(HORSE), "d5" to black(SOLDIER)))
        assertEquals(8, targets(diagonal, "e4").size)
    }

    @Test
    fun chariotSlidesAndCaptures() {
        val state = position(pieces = mapOf("e4" to red(CHARIOT), "e7" to black(SOLDIER), "b4" to red(SOLDIER)))
        val t = targets(state, "e4")
        assertTrue(t.containsAll(listOf("e5", "e6", "e7", "c4", "d4", "i4", "e0")))
        assertFalse(t.contains("e8"))
        assertFalse(t.contains("b4"))
        assertFalse(t.contains("a4"))
    }

    @Test
    fun soldierStepsForwardOnlyBeforeTheRiver() {
        assertEquals(setOf("e4"), targets(alone("e3", red(SOLDIER)), "e3"))
        assertEquals(setOf("e5"), targets(alone("e4", red(SOLDIER)), "e4"))
        val blackSoldier = position(XiangqiState.TURN_BLACK, pieces = mapOf("e6" to black(SOLDIER)))
        assertEquals(setOf("e5"), targets(blackSoldier, "e6"))
    }

    @Test
    fun soldierAlsoStepsSidewaysAfterTheRiverButNeverBack() {
        assertEquals(setOf("e6", "d5", "f5"), targets(alone("e5", red(SOLDIER)), "e5"))
        val blackSoldier = position(XiangqiState.TURN_BLACK, pieces = mapOf("e4" to black(SOLDIER)))
        assertEquals(setOf("e3", "d4", "f4"), targets(blackSoldier, "e4"))
    }

    @Test
    fun soldierOnTheLastRankStepsSidewaysAndDoesNotPromote() {
        val state = position(pieces = mapOf("a9" to red(SOLDIER), "i6" to black(SOLDIER)))
        assertEquals(setOf("b9"), targets(state, "a9"))
        assertEquals(red(SOLDIER), pieceAt(play(state, "a9b9"), "b9"))
    }

    // --- cannon ---

    @Test
    fun cannonMovesLikeAChariotWithoutCapturing() {
        val state = position(pieces = mapOf("b2" to red(CANNON), "b6" to black(SOLDIER)))
        val t = targets(state, "b2")
        assertTrue(t.containsAll(listOf("b3", "b4", "b5", "b0", "a2", "i2")))
        assertFalse(t.contains("b6")) // no capture without a screen
        assertFalse(t.contains("b7")) // and no move past a piece
    }

    @Test
    fun cannonCapturesOverAScreenOfEitherColour() {
        val redScreen = position(pieces = mapOf("b2" to red(CANNON), "b4" to red(SOLDIER), "b8" to black(CHARIOT)))
        assertTrue(targets(redScreen, "b2").contains("b8"))
        val blackScreen = position(pieces = mapOf("b2" to red(CANNON), "b4" to black(SOLDIER), "b8" to black(CHARIOT)))
        assertTrue(targets(blackScreen, "b2").contains("b8"))
        assertFalse(targets(blackScreen, "b2").contains("b4"))
        assertTrue(targets(blackScreen, "b2").none { it in setOf("b5", "b6", "b7") }) // no quiet move past the screen
        assertEquals(red(CANNON), pieceAt(play(blackScreen, "b2b8"), "b8"))
    }

    @Test
    fun cannonCannotCaptureOverTwoPiecesOrItsOwnPiece() {
        val twoScreens = position(
            pieces = mapOf("b2" to red(CANNON), "b4" to red(SOLDIER), "b6" to black(SOLDIER), "b8" to black(CHARIOT))
        )
        assertFalse(targets(twoScreens, "b2").contains("b8"))
        assertTrue(targets(twoScreens, "b2").contains("b6")) // the first piece beyond the screen
        val own = position(pieces = mapOf("b2" to red(CANNON), "b4" to black(SOLDIER), "b8" to red(CHARIOT)))
        assertFalse(targets(own, "b2").contains("b8"))
        assertThrows(IllegalActionException::class.java) { play(twoScreens, "b2b8") }
    }

    @Test
    fun cannonGivesCheckOverAScreen() {
        val state = position(XiangqiState.TURN_BLACK, pieces = mapOf("f0" to red(CANNON), "f5" to red(SOLDIER)))
        assertTrue(simulator.isInCheck(state))
        val noScreen = position(XiangqiState.TURN_BLACK, pieces = mapOf("f0" to red(CANNON)))
        assertFalse(simulator.isInCheck(noScreen))
    }

    // --- check and the flying general ---

    @Test
    fun pieceBetweenTheGeneralsMayNotLeaveTheFile() {
        val state = position(redGeneral = "e0", blackGeneral = "e9", pieces = mapOf("e4" to red(CANNON)))
        assertEquals(setOf("e1", "e2", "e3", "e5", "e6", "e7", "e8"), targets(state, "e4"))
        assertFalse(simulator.isLegalAction(state, 0, iccs("e4d4")))
        assertThrows(IllegalActionException::class.java) { play(state, "e4d4") }
    }

    @Test
    fun generalMayNotStepOntoAnOpenFileFacingTheOther() {
        val state = position(redGeneral = "d0", blackGeneral = "e9", pieces = farSoldiers)
        assertEquals(setOf("d1"), targets(state, "d0"))
        assertFalse(simulator.isLegalAction(state, 0, iccs("d0e0")))
        val screened = position(redGeneral = "d0", blackGeneral = "e9", pieces = mapOf("e5" to black(SOLDIER)))
        assertEquals(setOf("d1", "e0"), targets(screened, "d0"))
    }

    @Test
    fun pinnedPieceMayNotExposeTheGeneral() {
        val state = position(redGeneral = "d0", pieces = mapOf("d3" to red(HORSE), "d8" to black(CHARIOT)))
        assertTrue(targets(state, "d3").isEmpty())
        assertThrows(IllegalActionException::class.java) { play(state, "d3e5") }
    }

    @Test
    fun aMoveMustAnswerCheck() {
        // Red general in check from a chariot on its rank: step off the rank, or block or capture with the horse.
        val state = position(redGeneral = "e0", blackGeneral = "f9", pieces = mapOf("a0" to black(CHARIOT), "b2" to red(HORSE)))
        assertTrue(simulator.isInCheck(state))
        assertEquals(setOf("e0e1", "b2a0", "b2c0"), moveNames(state))
    }

    @Test
    fun horseGivesCheckUnlessItsLegIsBlocked() {
        val state = position(XiangqiState.TURN_BLACK, blackGeneral = "e9", pieces = mapOf("d7" to red(HORSE)))
        assertTrue(simulator.isInCheck(state))
        val hobbled = position(XiangqiState.TURN_BLACK, blackGeneral = "e9", pieces = mapOf("d7" to red(HORSE), "d8" to black(ADVISOR)))
        assertFalse(simulator.isInCheck(hobbled))
    }

    // --- game end ---

    @Test
    fun checkmateWins() {
        // Chariot on a8 guards d8, the open e-file guards e9, and b0-b9 checks the general on d9.
        val state = position(redGeneral = "e0", blackGeneral = "d9", pieces = mapOf("a8" to red(CHARIOT), "b0" to red(CHARIOT)))
        val after = play(state, "b0b9")
        assertTrue(simulator.isInCheck(after))
        assertTrue(isOver(after))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(after))
    }

    @Test
    fun blackCheckmateWinsForBlack() {
        val state = position(XiangqiState.TURN_BLACK, redGeneral = "d0", blackGeneral = "e9", pieces = mapOf("a1" to black(CHARIOT), "b9" to black(CHARIOT)))
        val after = play(state, "b9b0")
        assertTrue(isOver(after))
        assertArrayEquals(intArrayOf(-1, 1), simulator.calculateRewards(after))
    }

    @Test
    fun playerWithNoLegalMoveLosesEvenWhenNotInCheck() {
        // Black's general on d9 may not go to d8 (chariot on a8) or e9 (facing the red general).
        val state = position(XiangqiState.TURN_BLACK, redGeneral = "e0", blackGeneral = "d9", pieces = mapOf("a8" to red(CHARIOT)))
        assertFalse(simulator.isInCheck(state))
        assertTrue(isOver(state))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(state))
    }

    @Test
    fun wrongTurnAndMalformedActionsAreIllegal() {
        val state = position(pieces = mapOf("e3" to red(SOLDIER), "a6" to black(SOLDIER)))
        assertFalse(simulator.isLegalAction(state, 1, iccs("a6a5")))
        assertFalse(simulator.isLegalAction(state, 0, iccs("a6a5")))
        assertFalse(simulator.isLegalAction(state, 0, XiangqiAction(4, 3, 4, 10)))
        assertFalse(simulator.isLegalAction(state, 0, XiangqiAction(-1, 3, 4, 4)))
        assertFalse(simulator.isLegalAction(state, 0, iccs("e3e5")))
        assertTrue(simulator.isLegalAction(state, 0, iccs("e3e4")))
    }

    // --- repetition ---

    /** Generals on d0 and f9 and a soldier each, far apart: only the generals move. */
    private fun quiet() = position(pieces = farSoldiers)

    @Test
    fun threefoldRepetitionIsADraw() {
        val cycle = arrayOf("d0d1", "f9f8", "d1d0", "f8f9")
        val almost = play(quiet(), *cycle, *cycle.copyOfRange(0, 3))
        assertFalse(isOver(almost))
        val third = play(almost, cycle[3])
        assertEquals(quiet().toString(), third.toString())
        assertTrue(isOver(third))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(third))
        assertFalse(simulator.isLegalAction(third, 0, iccs("d0d1")))
    }

    @Test
    fun captureOrSoldierAdvanceClearsTheHistory() {
        val cycle = arrayOf("d0d1", "f9f8", "d1d0", "f8f9")
        val once = play(quiet(), *cycle)
        assertEquals(4, once.positionHistory.size)
        val advanced = play(once, "a3a4")
        assertTrue(advanced.positionHistory.isEmpty())
        assertEquals(5, advanced.plies)
        val sideways = play(position(pieces = mapOf("a5" to red(SOLDIER), "i6" to black(SOLDIER))), "a5b5")
        assertEquals(1, sideways.positionHistory.size) // a sideways step can be undone
        val captured = play(position(pieces = mapOf("a3" to red(CHARIOT), "a6" to black(SOLDIER), "i6" to black(SOLDIER))), "a3a6")
        assertTrue(captured.positionHistory.isEmpty())
    }

    /** Red chariot checking the black general on f9 along its rank, back and forth. */
    private val redChecks = arrayOf("i8i9", "f9f8", "i9i8", "f8f9")

    @Test
    fun perpetualCheckLosesForTheCheckingPlayer() {
        val start = position(pieces = mapOf("i8" to red(CHARIOT)))
        val almost = play(start, *redChecks, *redChecks.copyOfRange(0, 3))
        assertFalse(isOver(almost))
        val third = play(almost, redChecks[3])
        assertTrue(isOver(third))
        assertArrayEquals(intArrayOf(-1, 1), simulator.calculateRewards(third))
    }

    @Test
    fun perpetualCheckByBlackLosesForBlack() {
        val start = position(XiangqiState.TURN_BLACK, pieces = mapOf("a1" to black(CHARIOT)))
        val cycle = arrayOf("a1a0", "d0d1", "a0a1", "d1d0")
        val third = play(start, *cycle, *cycle)
        assertTrue(isOver(third))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(third))
    }

    @Test
    fun repetitionWithAQuietMoveInTheSpanIsADraw() {
        // Red checks in the first cycle but not the second; the position still comes round three times.
        val start = position(pieces = mapOf("i8" to red(CHARIOT)))
        val quietCycle = arrayOf("d0d1", "f9e9", "d1d0", "e9f9")
        val third = play(start, *redChecks, *quietCycle)
        assertTrue(isOver(third))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(third))
    }

    @Test
    fun perpetualChaseIsADraw() {
        // Red's chariot chases an unprotected black horse without check: no chase rule, so a draw.
        val start = position(XiangqiState.TURN_BLACK, pieces = mapOf("b4" to red(CHARIOT), "b6" to black(HORSE)))
        val cycle = arrayOf("b6c8", "b4c4", "c8b6", "c4b4")
        val third = play(start, *cycle, *cycle)
        assertTrue(isOver(third))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(third))
    }

    // --- draw limits ---

    @Test
    fun noPieceThatCanCrossTheRiverIsADraw() {
        val defenders = mapOf(
            "e1" to red(ADVISOR), "c0" to red(ELEPHANT), "e8" to black(ADVISOR), "g9" to black(ELEPHANT)
        )
        val state = position(pieces = defenders)
        assertTrue(isOver(state))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
        assertFalse(simulator.isLegalAction(state, 0, iccs("c0e2")))
        // A soldier on either side, even one that has crossed, keeps the game going.
        assertFalse(isOver(position(pieces = defenders + ("e7" to red(SOLDIER)))))
        assertFalse(isOver(position(pieces = defenders + ("a6" to black(SOLDIER)))))
    }

    @Test
    fun capturingTheLastAttackerEndsTheGameDrawn() {
        val state = position(pieces = mapOf("e1" to red(ADVISOR), "d2" to black(SOLDIER)))
        val after = play(state, "e1d2")
        assertTrue(isOver(after))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(after))
    }

    @Test
    fun gameIsDrawnAtThePlyLimit() {
        val state = quiet()
        state.plies = XiangqiSimulator.MAX_PLIES - 1
        assertFalse(isOver(state))
        assertTrue(simulator.isLegalAction(state, 0, iccs("a3a4")))
        val atLimit = play(state, "a3a4")
        assertEquals(XiangqiSimulator.MAX_PLIES, atLimit.plies)
        assertTrue(isOver(atLimit))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(atLimit))
    }

    @Test
    fun checkmateOnTheLastPlyStillWins() {
        val state = position(redGeneral = "e0", blackGeneral = "d9", pieces = mapOf("a8" to red(CHARIOT), "b0" to red(CHARIOT)))
        state.plies = XiangqiSimulator.MAX_PLIES - 1
        val after = play(state, "b0b9")
        assertTrue(isOver(after))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(after))
    }

    @Test
    fun terminalTestAgreesWithTheDefaultDuringRandomGames() {
        val random = kotlin.random.Random(75)
        repeat(60) {
            var state = simulator.initialState
            while (true) {
                val legalActions = simulator.calculateLegalActions(state)
                // The Simulator default: over when no player has a legal action.
                val defaultTerminal = legalActions.all { it.isEmpty() }
                assertEquals(defaultTerminal, simulator.isTerminalState(state))
                if (defaultTerminal) break
                val turn = state.agentTurn.toInt()
                val action = legalActions[turn].random(random)
                state = simulator.stateTransition(state, if (turn == 0) listOf(action, null) else listOf(null, action))
            }
        }
    }
}
