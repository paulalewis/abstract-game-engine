package com.castlefrog.agl.domains.shogi

import com.castlefrog.agl.IllegalActionException
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.BISHOP
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.DRAGON
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.GOLD
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.HORSE
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.KING
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.KNIGHT
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.LANCE
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.PAWN
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.PROMOTED_KNIGHT
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.PROMOTED_LANCE
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.PROMOTED_PAWN
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.PROMOTED_SILVER
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.ROOK
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.SILVER
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ShogiSimulatorTest {

    private val simulator = ShogiSimulator()

    // --- helpers ---

    private fun black(type: Int): Byte = type.toByte()
    private fun white(type: Int): Byte = (-type).toByte()

    /** (x, y) of a USI square such as "5e". */
    private fun sq(name: String): Pair<Int, Int> = (name[0] - '1') to (name[1] - 'a')

    private fun name(x: Int, y: Int): String = "${x + 1}${'a' + y}"

    /** A USI move such as "7g7f", "8h2b+" or "P*5e". */
    private fun usi(s: String): ShogiAction {
        if (s[1] == '*') {
            val type = "PLNSGBR".indexOf(s[0]) + 1
            return ShogiAction.drop(type, s[2] - '1', s[3] - 'a')
        }
        return ShogiAction.move(s[0] - '1', s[1] - 'a', s[2] - '1', s[3] - 'a', s.endsWith("+"))
    }

    /**
     * Board with the black king on [blackKing], the white king on [whiteKing], and [pieces]
     * as square to piece. [blackHand] and [whiteHand] are piece type to count.
     */
    private fun position(
        turn: Byte = ShogiState.TURN_BLACK,
        blackKing: String = "9i",
        whiteKing: String = "1a",
        pieces: Map<String, Byte> = emptyMap(),
        blackHand: Map<Int, Int> = emptyMap(),
        whiteHand: Map<Int, Int> = emptyMap()
    ): ShogiState {
        val state = ShogiState(Array(ShogiState.SIZE) { ByteArray(ShogiState.SIZE) }, agentTurn = turn)
        sq(blackKing).let { (x, y) -> state.set(x, y, black(KING)) }
        sq(whiteKing).let { (x, y) -> state.set(x, y, white(KING)) }
        for ((s, p) in pieces) sq(s).let { (x, y) -> state.set(x, y, p) }
        for ((t, n) in blackHand) state.hands[0][t] = n
        for ((t, n) in whiteHand) state.hands[1][t] = n
        return state
    }

    private fun moves(state: ShogiState): Set<ShogiAction> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    private fun moveNames(state: ShogiState): Set<String> = moves(state).map { it.toString() }.toSet()

    /** Squares the piece on [from] may move to, promoting or not. */
    private fun targets(state: ShogiState, from: String): Set<String> {
        val (x, y) = sq(from)
        return moves(state).filter { !it.isDrop && it.fromX == x && it.fromY == y }.map { name(it.toX, it.toY) }.toSet()
    }

    private fun play(state: ShogiState, vararg moves: String): ShogiState {
        var s = state
        for (m in moves) {
            val a = usi(m)
            s = simulator.stateTransition(s, if (s.agentTurn.toInt() == 0) listOf(a, null) else listOf(null, a))
        }
        return s
    }

    private fun isOver(state: ShogiState): Boolean = simulator.calculateLegalActions(state).all { it.isEmpty() }

    private fun pieceAt(state: ShogiState, square: String): Byte = sq(square).let { (x, y) -> state.get(x, y) }

    // --- start position ---

    @Test
    fun startPositionHas30Moves() {
        val legal = moveNames(simulator.initialState)
        // 9 pawns, rook 6, lances 2, silvers 2 + 2, golds 3 + 3, king 3.
        assertEquals(30, legal.size)
        assertTrue(legal.containsAll(listOf("7g7f", "2h3h", "2h7h", "9i9h", "5i4h", "6i7h", "7i6h", "3i3h")))
        assertTrue(simulator.calculateLegalActions(simulator.initialState)[1].isEmpty())
    }

    @Test
    fun startPositionIsNotOverOrInCheck() {
        assertFalse(simulator.isInCheck(simulator.initialState))
        assertFalse(isOver(simulator.initialState))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(simulator.initialState))
    }

    @Test
    fun whiteMovesTowardRankI() {
        val state = play(simulator.initialState, "7g7f")
        val legal = moveNames(state)
        assertEquals(30, legal.size)
        assertTrue(legal.contains("3c3d"))
        assertTrue(legal.contains("8b3b"))
    }

    // --- piece moves (black pieces on 5e, outside the promotion zone except where noted) ---

    private fun alone(square: String, piece: Byte, turn: Byte = ShogiState.TURN_BLACK) =
        position(turn = turn, blackKing = "9h", whiteKing = "1b", pieces = mapOf(square to piece))

    @Test
    fun kingStepsOneSquareAnyWay() {
        val state = position(blackKing = "5e", whiteKing = "1a")
        assertEquals(setOf("4d", "5d", "6d", "4e", "6e", "4f", "5f", "6f"), targets(state, "5e"))
    }

    @Test
    fun goldStepsOrthogonallyOrDiagonallyForward() {
        assertEquals(setOf("4d", "5d", "6d", "4e", "6e", "5f"), targets(alone("5e", black(GOLD)), "5e"))
    }

    @Test
    fun promotedMinorPiecesMoveAsGold() {
        val gold = setOf("4d", "5d", "6d", "4e", "6e", "5f")
        for (t in listOf(PROMOTED_PAWN, PROMOTED_LANCE, PROMOTED_KNIGHT, PROMOTED_SILVER)) {
            val state = alone("5e", black(t))
            assertEquals("type $t", gold, targets(state, "5e"))
            assertTrue("type $t does not promote again", moves(state).none { it.promote })
        }
    }

    @Test
    fun silverStepsDiagonallyOrStraightForward() {
        assertEquals(setOf("4d", "5d", "6d", "4f", "6f"), targets(alone("5e", black(SILVER)), "5e"))
    }

    @Test
    fun whitePiecesMoveTowardRankI() {
        val state = alone("5e", white(SILVER), ShogiState.TURN_WHITE)
        assertEquals(setOf("4f", "5f", "6f", "4d", "6d"), targets(state, "5e"))
    }

    @Test
    fun pawnStepsOneForwardAndCapturesThatWay() {
        assertEquals(setOf("5d"), targets(alone("5e", black(PAWN)), "5e"))
        val capture = position(blackKing = "9h", whiteKing = "1b", pieces = mapOf("5e" to black(PAWN), "5d" to white(GOLD)))
        assertEquals(setOf("5d"), targets(capture, "5e"))
        val blocked = position(blackKing = "9h", whiteKing = "1b", pieces = mapOf("5e" to black(PAWN), "5d" to black(GOLD)))
        assertEquals(emptySet<String>(), targets(blocked, "5e"))
    }

    @Test
    fun knightJumpsOnlyForwardOverPieces() {
        val state = position(
            blackKing = "9h",
            whiteKing = "1b",
            pieces = mapOf("5f" to black(KNIGHT), "5e" to black(PAWN), "4e" to black(PAWN), "6e" to white(PAWN))
        )
        assertEquals(setOf("4d", "6d"), targets(state, "5f"))
    }

    @Test
    fun lanceSlidesStraightForward() {
        val state = position(blackKing = "9h", whiteKing = "1b", pieces = mapOf("5g" to black(LANCE), "5b" to white(PAWN)))
        assertEquals(setOf("5f", "5e", "5d", "5c", "5b"), targets(state, "5g"))
    }

    @Test
    fun bishopAndRookSlide() {
        assertEquals(16, targets(alone("5e", black(BISHOP)), "5e").size)
        assertFalse(targets(alone("5e", black(BISHOP)), "5e").contains("5d"))
        assertEquals(16, targets(alone("5e", black(ROOK)), "5e").size)
        assertFalse(targets(alone("5e", black(ROOK)), "5e").contains("4d"))
    }

    @Test
    fun horseAddsOrthogonalStepsAndDragonDiagonalSteps() {
        val horse = targets(alone("5e", black(HORSE)), "5e")
        assertEquals(20, horse.size)
        assertTrue(horse.containsAll(listOf("5d", "4e", "6e", "5f")))
        assertFalse(horse.contains("5c"))
        val dragon = targets(alone("5e", black(DRAGON)), "5e")
        assertEquals(20, dragon.size)
        assertTrue(dragon.containsAll(listOf("4d", "6d", "4f", "6f")))
        assertFalse(dragon.contains("3c"))
    }

    // --- promotion ---

    @Test
    fun promotionIsOptionalEnteringTheZone() {
        val legal = moveNames(alone("5d", black(SILVER)))
        assertTrue(legal.contains("5d5c"))
        assertTrue(legal.contains("5d5c+"))
        assertFalse(legal.contains("5d6e+")) // stays outside the zone
    }

    @Test
    fun promotionIsOptionalLeavingTheZone() {
        val legal = moveNames(alone("5c", black(SILVER)))
        assertTrue(legal.contains("5c4d"))
        assertTrue(legal.contains("5c4d+"))
    }

    @Test
    fun noPromotionOutsideTheZone() {
        assertTrue(moves(alone("5e", black(SILVER))).none { it.promote })
    }

    @Test
    fun goldAndKingNeverPromote() {
        assertTrue(moves(alone("5c", black(GOLD))).none { it.promote })
        assertTrue(moves(position(blackKing = "5c", whiteKing = "1a")).none { it.promote })
    }

    @Test
    fun pawnAndLanceMustPromoteOnTheLastRank() {
        val pawn = moveNames(alone("5b", black(PAWN)))
        assertTrue(pawn.contains("5b5a+"))
        assertFalse(pawn.contains("5b5a"))
        val lance = moveNames(alone("5c", black(LANCE)))
        assertTrue(lance.contains("5c5a+"))
        assertFalse(lance.contains("5c5a"))
        assertTrue(lance.contains("5c5b"))
        assertTrue(lance.contains("5c5b+"))
    }

    @Test
    fun knightMustPromoteOnTheLastTwoRanks() {
        val toB = moveNames(alone("5d", black(KNIGHT))).filter { it.startsWith("5d") }.toSet()
        assertEquals(setOf("5d4b+", "5d6b+"), toB)
        val toC = moveNames(alone("5e", black(KNIGHT))).filter { it.startsWith("5e") }.toSet()
        assertEquals(setOf("5e4c", "5e4c+", "5e6c", "5e6c+"), toC)
    }

    @Test
    fun whitePawnMustPromoteOnRankI() {
        val legal = moveNames(alone("5h", white(PAWN), ShogiState.TURN_WHITE))
        assertTrue(legal.contains("5h5i+"))
        assertFalse(legal.contains("5h5i"))
    }

    @Test
    fun promotedPieceChangesType() {
        val state = play(alone("5d", black(SILVER)), "5d5c+")
        assertEquals(black(PROMOTED_SILVER), pieceAt(state, "5c"))
    }

    // --- captures and drops ---

    @Test
    fun bishopExchangeOnOpeningPutsBishopInHand() {
        val state = play(simulator.initialState, "7g7f", "3c3d", "8h2b+")
        assertEquals(black(HORSE), pieceAt(state, "2b"))
        assertEquals(1, state.handCount(0, BISHOP))
        val recaptured = play(state, "3a2b")
        assertEquals(1, recaptured.handCount(1, BISHOP)) // the horse goes to hand as a bishop
        assertTrue(moveNames(recaptured).contains("B*5e"))
    }

    @Test
    fun capturedPromotedPieceGoesToHandUnpromoted() {
        val state = position(
            blackKing = "9i",
            whiteKing = "1a",
            pieces = mapOf("5e" to black(ROOK), "5c" to white(DRAGON), "4e" to white(PROMOTED_PAWN))
        )
        val afterDragon = play(state, "5e5c")
        assertEquals(1, afterDragon.handCount(0, ROOK))
        val afterTokin = play(state, "5e4e")
        assertEquals(1, afterTokin.handCount(0, PAWN))
    }

    @Test
    fun dropsGoOnEmptySquaresAndLeaveTheHand() {
        val state = position(blackKing = "5i", whiteKing = "5a", blackHand = mapOf(GOLD to 2))
        val drops = moves(state).filter { it.isDrop }
        assertEquals(79, drops.size)
        assertFalse(drops.contains(usi("G*5a")))
        val after = play(state, "G*5e")
        assertEquals(black(GOLD), pieceAt(after, "5e"))
        assertEquals(1, after.handCount(0, GOLD))
    }

    @Test
    fun dropInTheZoneDoesNotPromote() {
        val state = play(position(blackKing = "5i", whiteKing = "1a", blackHand = mapOf(SILVER to 1)), "S*5b")
        assertEquals(black(SILVER), pieceAt(state, "5b"))
        assertTrue(moveNames(position(blackHand = mapOf(ROOK to 1))).none { it.endsWith("+") })
    }

    @Test
    fun noDropWherePieceCouldNeverMove() {
        val pawns = position(blackKing = "5i", whiteKing = "5a", blackHand = mapOf(PAWN to 1))
        assertEquals(71, moves(pawns).count { it.isDrop }) // not on the 8 empty squares of rank a
        assertTrue(moves(pawns).none { it.isDrop && it.toY == 0 })
        val lances = position(blackKing = "5i", whiteKing = "5a", blackHand = mapOf(LANCE to 1))
        assertEquals(71, moves(lances).count { it.isDrop })
        val knights = position(blackKing = "5i", whiteKing = "5a", blackHand = mapOf(KNIGHT to 1))
        assertEquals(62, moves(knights).count { it.isDrop }) // not on ranks a or b
        assertTrue(moves(knights).none { it.isDrop && it.toY <= 1 })
        val whitePawns = position(ShogiState.TURN_WHITE, blackKing = "5i", whiteKing = "5a", whiteHand = mapOf(PAWN to 1))
        assertEquals(71, moves(whitePawns).count { it.isDrop })
        assertTrue(moves(whitePawns).none { it.isDrop && it.toY == 8 })
    }

    @Test
    fun noPawnDropOnAFileWithAnUnpromotedOwnPawn() {
        val state = position(
            blackKing = "9i",
            whiteKing = "1a",
            pieces = mapOf("5e" to black(PAWN), "3e" to black(PROMOTED_PAWN), "4e" to white(PAWN)),
            blackHand = mapOf(PAWN to 1)
        )
        val drops = moveNames(state).filter { it.startsWith("P*") }
        assertTrue(drops.none { it[2] == '5' }) // nifu
        assertTrue(drops.contains("P*3d")) // a tokin does not count
        assertTrue(drops.contains("P*4f")) // nor does an enemy pawn
        assertFalse(simulator.isLegalAction(state, 0, usi("P*5g")))
    }

    /** White king on 1a boxed in by a black silver on 2c and knight on 3c, not in check. */
    private fun boxedKing(turn: Byte, blackHand: Map<Int, Int> = emptyMap(), extra: Map<String, Byte> = emptyMap()) =
        position(
            turn = turn,
            blackKing = "9i",
            whiteKing = "1a",
            pieces = mapOf("2c" to black(SILVER), "3c" to black(KNIGHT)) + extra,
            blackHand = blackHand
        )

    @Test
    fun pawnDropMayNotCheckmate() {
        val state = boxedKing(ShogiState.TURN_BLACK, blackHand = mapOf(PAWN to 1))
        assertFalse(moveNames(state).contains("P*1b"))
        assertFalse(simulator.isLegalAction(state, 0, usi("P*1b")))
        assertThrows(IllegalActionException::class.java) { play(state, "P*1b") }
        assertTrue(moveNames(state).contains("P*1c"))
    }

    @Test
    fun pawnDropCheckThatIsNotMateIsAllowed() {
        // Without the knight the king escapes to 2a.
        val state = position(
            blackKing = "9i",
            whiteKing = "1a",
            pieces = mapOf("2c" to black(SILVER)),
            blackHand = mapOf(PAWN to 1)
        )
        val after = play(state, "P*1b")
        assertTrue(simulator.isInCheck(after))
        assertEquals(setOf("1a2a"), moveNames(after))
    }

    @Test
    fun checkmateByAMovedPawnIsAllowed() {
        val state = boxedKing(ShogiState.TURN_BLACK, extra = mapOf("1c" to black(PAWN)))
        assertTrue(moveNames(state).containsAll(listOf("1c1b", "1c1b+")))
        val after = play(state, "1c1b")
        assertTrue(isOver(after))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(after))
    }

    @Test
    fun checkmateByAnotherDroppedPieceIsAllowed() {
        val state = boxedKing(ShogiState.TURN_BLACK, blackHand = mapOf(LANCE to 1))
        val after = play(state, "L*1b")
        assertTrue(isOver(after))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(after))
    }

    @Test
    fun dropMustAnswerCheck() {
        // Black king on 5i checked by a lance on 5a: a drop must block on the file.
        val state = position(
            blackKing = "5i",
            whiteKing = "1a",
            pieces = mapOf("5a" to white(LANCE), "4h" to black(GOLD), "6h" to black(GOLD), "4i" to black(GOLD), "6i" to black(GOLD)),
            blackHand = mapOf(SILVER to 1)
        )
        assertTrue(simulator.isInCheck(state))
        val drops = moveNames(state).filter { it.contains('*') }.toSet()
        assertEquals(setOf("S*5b", "S*5c", "S*5d", "S*5e", "S*5f", "S*5g", "S*5h"), drops)
    }

    // --- check and game end ---

    @Test
    fun pinnedPieceMayNotExposeTheKing() {
        val state = position(blackKing = "5i", whiteKing = "1a", pieces = mapOf("5f" to black(GOLD), "5a" to white(ROOK)))
        assertTrue(targets(state, "5f").all { it[0] == '5' })
        assertThrows(IllegalActionException::class.java) { play(state, "5f4f") }
    }

    @Test
    fun headGoldDropIsCheckmate() {
        val state = position(blackKing = "5i", whiteKing = "5a", pieces = mapOf("5c" to black(SILVER)), blackHand = mapOf(GOLD to 1))
        val after = play(state, "G*5b")
        assertTrue(simulator.isInCheck(after))
        assertTrue(isOver(after))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(after))
    }

    @Test
    fun playerWithNoLegalMoveLosesEvenWhenNotInCheck() {
        val state = boxedKing(ShogiState.TURN_WHITE)
        assertFalse(simulator.isInCheck(state))
        assertTrue(isOver(state))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(state))
    }

    @Test
    fun aPieceInHandIsALegalMove() {
        val state = position(
            ShogiState.TURN_WHITE,
            blackKing = "9i",
            whiteKing = "1a",
            pieces = mapOf("2c" to black(SILVER), "3c" to black(KNIGHT)),
            whiteHand = mapOf(GOLD to 1)
        )
        assertFalse(isOver(state))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
    }

    @Test
    fun wrongTurnAndMalformedActionsAreIllegal() {
        val state = position(blackKing = "5i", whiteKing = "5a", blackHand = mapOf(PAWN to 1))
        assertFalse(simulator.isLegalAction(state, 1, usi("5a5b")))
        assertFalse(simulator.isLegalAction(state, 0, ShogiAction(4, 8, 4, 4, false, PAWN)))
        assertFalse(simulator.isLegalAction(state, 0, ShogiAction(-1, -1, 4, 4, true, PAWN)))
        assertFalse(simulator.isLegalAction(state, 0, ShogiAction.drop(KING, 4, 4)))
        assertFalse(simulator.isLegalAction(state, 0, ShogiAction.drop(GOLD, 4, 4)))
        assertTrue(simulator.isLegalAction(state, 0, ShogiAction.drop(PAWN, 4, 4)))
    }

    // --- sennichite ---

    @Test
    fun fourfoldRepetitionIsADraw() {
        val start = position(blackKing = "9i", whiteKing = "1a", pieces = mapOf("5g" to black(GOLD), "5c" to white(GOLD)))
        val cycle = arrayOf("5g5f", "5c5d", "5f5g", "5d5c")
        val third = play(start, *cycle, *cycle)
        val almost = play(third, *cycle.copyOfRange(0, 3))
        assertFalse(isOver(almost))
        val fourth = play(almost, cycle[3])
        assertEquals(start.toString(), fourth.toString())
        assertTrue(isOver(fourth))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(fourth))
        assertFalse(simulator.isLegalAction(fourth, 0, usi("5g5f")))
    }

    @Test
    fun repetitionComparesHands() {
        val pieces = mapOf("5g" to black(GOLD), "5c" to white(GOLD))
        val withPawn = position(blackKing = "9i", whiteKing = "1a", pieces = pieces, blackHand = mapOf(PAWN to 1))
        val without = position(blackKing = "9i", whiteKing = "1a", pieces = pieces)
        val filler = List(9) { "filler" }
        // The same board three times before, but with a pawn in hand: not a repetition.
        without.positionHistory.addAll(filler + List(3) { simulator.positionKey(withPawn) })
        assertFalse(isOver(without))
        val repeated = position(blackKing = "9i", whiteKing = "1a", pieces = pieces)
        repeated.positionHistory.addAll(filler + List(3) { simulator.positionKey(without) })
        assertTrue(isOver(repeated))
    }

    @Test
    fun perpetualCheckLosesForTheCheckingPlayer() {
        val start = position(blackKing = "9i", whiteKing = "1a", pieces = mapOf("2e" to black(ROOK)))
        val cycle = arrayOf("2e1e", "1a2a", "1e2e", "2a1a")
        val almost = play(start, *cycle, *cycle, *cycle.copyOfRange(0, 3))
        assertFalse(isOver(almost))
        val fourth = play(almost, cycle[3])
        assertTrue(isOver(fourth))
        assertArrayEquals(intArrayOf(-1, 1), simulator.calculateRewards(fourth))
    }

    @Test
    fun perpetualCheckByWhiteLosesForWhite() {
        val start = position(ShogiState.TURN_WHITE, blackKing = "9i", whiteKing = "1a", pieces = mapOf("8e" to white(ROOK)))
        val cycle = arrayOf("8e9e", "9i8i", "9e8e", "8i9i")
        val fourth = play(start, *cycle, *cycle, *cycle)
        assertTrue(isOver(fourth))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(fourth))
    }

    // --- draw limit and impasse ---

    @Test
    fun gameIsDrawnAtThePlyLimit() {
        val state = position(blackKing = "5i", whiteKing = "5a", pieces = mapOf("5g" to black(PAWN)))
        repeat(ShogiSimulator.MAX_PLIES - 1) { state.positionHistory.add("filler") }
        assertFalse(isOver(state))
        assertTrue(simulator.isLegalAction(state, 0, usi("5g5f")))
        val atLimit = play(state, "5g5f")
        assertEquals(ShogiSimulator.MAX_PLIES, atLimit.positionHistory.size)
        assertTrue(isOver(atLimit))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(atLimit))
    }

    @Test
    fun checkmateOnTheLastPlyStillWins() {
        val state = position(blackKing = "5i", whiteKing = "5a", pieces = mapOf("5c" to black(SILVER)), blackHand = mapOf(GOLD to 1))
        repeat(ShogiSimulator.MAX_PLIES - 1) { state.positionHistory.add("filler") }
        val after = play(state, "G*5b")
        assertTrue(isOver(after))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(after))
    }

    @Test
    fun bothKingsInTheEnemyCampDoesNotEndTheGame() {
        // No impasse rule: play goes on, and the ply limit ends it if nothing else does.
        val state = position(
            blackKing = "5b",
            whiteKing = "5h",
            pieces = mapOf("9a" to black(ROOK), "1i" to white(ROOK)),
            blackHand = mapOf(PAWN to 3),
            whiteHand = mapOf(PAWN to 3)
        )
        assertFalse(isOver(state))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
        assertFalse(isOver(play(state, "5b4b", "5h6h")))
    }

    @Test
    fun terminalTestAgreesWithTheDefaultDuringRandomGames() {
        val random = kotlin.random.Random(75)
        repeat(20) {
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
