package com.castlefrog.agl.domains.grandchess

import com.castlefrog.agl.IllegalActionException
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.BISHOP
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.CARDINAL
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.KING
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.KNIGHT
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.MARSHAL
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.PAWN
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.QUEEN
import com.castlefrog.agl.domains.grandchess.GrandChessState.Companion.ROOK
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GrandChessSimulatorTest {

    private val simulator = GrandChessSimulator()

    // --- helpers ---

    private fun white(type: Int): Byte = type.toByte()
    private fun black(type: Int): Byte = (-type).toByte()

    /** Empty board with kings on [whiteKing] and [blackKing], plus [pieces] as (x, y, piece). */
    private fun position(
        turn: Byte = GrandChessState.TURN_WHITE,
        whiteKing: Pair<Int, Int> = 0 to 0,
        blackKing: Pair<Int, Int> = 9 to 9,
        vararg pieces: Triple<Int, Int, Byte>
    ): GrandChessState {
        val state = GrandChessState(Array(GrandChessState.SIZE) { ByteArray(GrandChessState.SIZE) }, turn)
        state.set(whiteKing.first, whiteKing.second, white(KING))
        state.set(blackKing.first, blackKing.second, black(KING))
        for ((x, y, p) in pieces) state.set(x, y, p)
        return state
    }

    private fun moves(state: GrandChessState): Set<GrandChessAction> =
        simulator.calculateLegalActions(state)[state.agentTurn.toInt()]

    private fun movesFrom(state: GrandChessState, x: Int, y: Int): Set<GrandChessAction> =
        moves(state).filter { it.fromX == x && it.fromY == y }.toSet()

    private fun play(state: GrandChessState, vararg actions: GrandChessAction): GrandChessState {
        var s = state
        for (a in actions) {
            s = simulator.stateTransition(s, if (s.agentTurn.toInt() == 0) listOf(a, null) else listOf(null, a))
        }
        return s
    }

    private fun isOver(state: GrandChessState): Boolean = simulator.calculateLegalActions(state).all { it.isEmpty() }

    // --- start position ---

    @Test
    fun startPositionHas65Moves() {
        val legal = moves(simulator.initialState)
        assertEquals(65, legal.size)
        assertTrue(legal.contains(GrandChessAction(4, 2, 4, 4))) // e3-e5
        assertTrue(legal.contains(GrandChessAction(0, 0, 0, 1))) // Ra1-a2
        assertTrue(legal.contains(GrandChessAction(0, 0, 8, 0))) // Ra1-i1
        assertTrue(simulator.calculateLegalActions(simulator.initialState)[1].isEmpty())
    }

    @Test
    fun startPositionIsNotOverOrInCheck() {
        assertFalse(simulator.isInCheck(simulator.initialState))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(simulator.initialState))
    }

    // --- pieces ---

    @Test
    fun marshalMovesAsRookAndKnight() {
        val state = position(pieces = arrayOf(Triple(4, 4, white(MARSHAL))))
        val targets = movesFrom(state, 4, 4).map { it.toX to it.toY }.toSet()
        // 9 along the file, 9 along the rank, 8 knight jumps.
        assertEquals(26, targets.size)
        assertTrue(targets.contains(4 to 9))
        assertTrue(targets.contains(0 to 4))
        assertTrue(targets.contains(5 to 6))
        assertFalse(targets.contains(5 to 5)) // no diagonal step
    }

    @Test
    fun cardinalMovesAsBishopAndKnight() {
        val state = position(blackKing = 9 to 0, pieces = arrayOf(Triple(4, 4, white(CARDINAL))))
        val targets = movesFrom(state, 4, 4).map { it.toX to it.toY }.toSet()
        // Diagonals from e5: 5 + 4 + 4 + 3 (a1 holds the own king), plus 8 knight jumps.
        assertEquals(24, targets.size)
        assertTrue(targets.contains(9 to 9))
        assertTrue(targets.contains(6 to 5))
        assertFalse(targets.contains(4 to 5)) // no orthogonal step
    }

    @Test
    fun marshalAndCardinalGiveCheckByKnightJump() {
        val byMarshal = position(GrandChessState.TURN_BLACK, pieces = arrayOf(Triple(7, 8, white(MARSHAL))))
        assertTrue(simulator.isInCheck(byMarshal))
        val byCardinal = position(GrandChessState.TURN_BLACK, pieces = arrayOf(Triple(8, 7, white(CARDINAL))))
        assertTrue(simulator.isInCheck(byCardinal))
    }

    @Test
    fun noCastling() {
        val state = position(whiteKing = 4 to 0, pieces = arrayOf(Triple(0, 0, white(ROOK)), Triple(9, 0, white(ROOK))))
        val kingTargets = movesFrom(state, 4, 0).map { it.toX }.toSet()
        assertEquals(setOf(3, 4, 5), kingTargets)
        assertTrue(movesFrom(state, 4, 0).none { abs(it.toX - it.fromX) > 1 })
    }

    private fun abs(v: Int) = kotlin.math.abs(v)

    // --- pawns ---

    @Test
    fun pawnStepsOneOrTwoFromThirdRankOnly() {
        var state = simulator.initialState
        assertEquals(setOf(GrandChessAction(4, 2, 4, 3), GrandChessAction(4, 2, 4, 4)), movesFrom(state, 4, 2))
        state = play(state, GrandChessAction(4, 2, 4, 3), GrandChessAction(4, 7, 4, 6))
        assertEquals(setOf(GrandChessAction(4, 3, 4, 4)), movesFrom(state, 4, 3))
    }

    @Test
    fun blackPawnStepsTwoFromItsThirdRank() {
        val state = play(simulator.initialState, GrandChessAction(0, 2, 0, 3))
        assertTrue(moves(state).contains(GrandChessAction(3, 7, 3, 5)))
    }

    @Test
    fun enPassantCapture() {
        // e3-e5, a8-a7, e5-e6, d8-d6: white's e-pawn takes en passant on d7.
        var state = play(
            simulator.initialState,
            GrandChessAction(4, 2, 4, 4),
            GrandChessAction(0, 7, 0, 6),
            GrandChessAction(4, 4, 4, 5),
            GrandChessAction(3, 7, 3, 5)
        )
        assertEquals(3, state.enPassantX)
        val ep = GrandChessAction(4, 5, 3, 6)
        assertTrue(moves(state).contains(ep))
        state = play(state, ep)
        assertEquals(GrandChessState.EMPTY, state.get(3, 5))
        assertEquals(white(PAWN), state.get(3, 6))
        assertEquals(0, state.halfmoveClock)
    }

    @Test
    fun enPassantOnlyImmediately() {
        var state = play(
            simulator.initialState,
            GrandChessAction(4, 2, 4, 4),
            GrandChessAction(0, 7, 0, 6),
            GrandChessAction(4, 4, 4, 5),
            GrandChessAction(3, 7, 3, 5),
            GrandChessAction(0, 2, 0, 3),
            GrandChessAction(0, 6, 0, 5)
        )
        assertFalse(moves(state).contains(GrandChessAction(4, 5, 3, 6)))
    }

    // --- promotion ---

    /** White pawn on (x, y) with every white piece but the kings and that pawn captured. */
    private fun pawnWithAllCaptured(x: Int, y: Int) = position(
        whiteKing = 0 to 0,
        blackKing = 9 to 0,
        pieces = arrayOf(Triple(x, y, white(PAWN)))
    )

    @Test
    fun promotionIsOptionalOnEighthRank() {
        val state = pawnWithAllCaptured(4, 6)
        assertEquals(
            setOf(
                GrandChessAction(4, 6, 4, 7),
                GrandChessAction(4, 6, 4, 7, QUEEN),
                GrandChessAction(4, 6, 4, 7, MARSHAL),
                GrandChessAction(4, 6, 4, 7, CARDINAL),
                GrandChessAction(4, 6, 4, 7, ROOK),
                GrandChessAction(4, 6, 4, 7, BISHOP),
                GrandChessAction(4, 6, 4, 7, KNIGHT)
            ),
            movesFrom(state, 4, 6)
        )
    }

    @Test
    fun promotionIsOptionalOnNinthRank() {
        val state = pawnWithAllCaptured(4, 7)
        assertTrue(movesFrom(state, 4, 7).contains(GrandChessAction(4, 7, 4, 8)))
        assertEquals(7, movesFrom(state, 4, 7).size)
    }

    @Test
    fun promotionIsForcedOnTenthRank() {
        val state = pawnWithAllCaptured(4, 8)
        val legal = movesFrom(state, 4, 8)
        assertEquals(6, legal.size)
        assertTrue(legal.all { it.promotion != 0 })
        val promoted = play(state, GrandChessAction(4, 8, 4, 9, MARSHAL))
        assertEquals(white(MARSHAL), promoted.get(4, 9))
    }

    @Test
    fun blackPromotesOnItsTenthRank() {
        val state = position(
            GrandChessState.TURN_BLACK,
            whiteKing = 0 to 9,
            blackKing = 9 to 9,
            pieces = arrayOf(Triple(4, 1, black(PAWN)), Triple(5, 5, black(QUEEN)))
        )
        val legal = movesFrom(state, 4, 1)
        // The black queen is still on the board, so she is not a choice.
        assertEquals(setOf(MARSHAL, CARDINAL, ROOK, BISHOP, KNIGHT), legal.map { it.promotion }.toSet())
        val promoted = play(state, GrandChessAction(4, 1, 4, 0, ROOK))
        assertEquals(black(ROOK), promoted.get(4, 0))
    }

    /**
     * White's full army apart from pawns, on rank 1 next to the king on a1, placed so that none
     * of it attacks e10 or j10.
     */
    private val whiteArmy = arrayOf(
        Triple(1, 0, white(KNIGHT)), Triple(2, 0, white(KNIGHT)), Triple(3, 0, white(BISHOP)),
        Triple(4, 0, white(BISHOP)), Triple(5, 0, white(ROOK)), Triple(6, 0, white(ROOK)),
        Triple(7, 0, white(QUEEN)), Triple(8, 0, white(MARSHAL)), Triple(9, 0, white(CARDINAL))
    )

    @Test
    fun promotionOnlyToCapturedPieces() {
        // The queen and one rook are missing from the white army.
        val pieces = whiteArmy.filter { it.first != 6 && it.first != 7 } + Triple(5, 6, white(PAWN))
        val state = position(pieces = pieces.toTypedArray())
        assertEquals(listOf(QUEEN, ROOK), simulator.promotionChoices(state, 0))
        assertEquals(
            setOf(GrandChessAction(5, 6, 5, 7), GrandChessAction(5, 6, 5, 7, QUEEN), GrandChessAction(5, 6, 5, 7, ROOK)),
            movesFrom(state, 5, 6)
        )
    }

    @Test
    fun pawnOnNinthRankIsStuckWithNothingCaptured() {
        // White pawn on a9 with the whole army on the board; a black rook on b10 to take.
        val state = position(pieces = whiteArmy + Triple(0, 8, white(PAWN)) + Triple(1, 9, black(ROOK)))
        assertTrue(simulator.promotionChoices(state, 0).isEmpty())
        assertTrue(movesFrom(state, 0, 8).isEmpty())
        assertFalse(simulator.isLegalAction(state, 0, GrandChessAction(0, 8, 0, 9, QUEEN)))
        assertFalse(simulator.isLegalAction(state, 0, GrandChessAction(0, 8, 1, 9, QUEEN)))
        assertFalse(simulator.isLegalAction(state, 0, GrandChessAction(0, 8, 0, 9)))
    }

    @Test
    fun stuckPawnStillGivesCheck() {
        // White pawn on d9 with nothing captured attacks e10, where the black king stands.
        val state = position(
            GrandChessState.TURN_BLACK,
            blackKing = 4 to 9,
            pieces = whiteArmy + Triple(3, 8, white(PAWN))
        )
        assertTrue(simulator.promotionChoices(state, 0).isEmpty())
        assertTrue(simulator.isInCheck(state))
        // The king may take the undefended pawn on d9, but not step to f10, on the rook's file.
        val kingMoves = movesFrom(state, 4, 9).map { it.toX to it.toY }.toSet()
        assertTrue(kingMoves.contains(3 to 8))
        assertFalse(kingMoves.contains(5 to 9))
        state.set(3, 8, GrandChessState.EMPTY)
        assertFalse(simulator.isInCheck(state))
    }

    @Test
    fun pieceCapturedThisGameBecomesAvailable() {
        // White pawn on b9, black queen on a10 and white queen still on board: no queen choice
        // until white's queen is taken.
        val withQueen = position(
            whiteKing = 9 to 0,
            blackKing = 9 to 9,
            pieces = arrayOf(Triple(1, 8, white(PAWN)), Triple(5, 4, white(QUEEN)), Triple(0, 9, black(ROOK)))
        )
        assertFalse(movesFrom(withQueen, 1, 8).any { it.promotion == QUEEN })
        withQueen.set(5, 4, GrandChessState.EMPTY)
        assertTrue(movesFrom(withQueen, 1, 8).contains(GrandChessAction(1, 8, 0, 9, QUEEN)))
    }

    // --- check, mate, draws ---

    @Test
    fun cannotLeaveKingInCheck() {
        val state = position(
            whiteKing = 4 to 0,
            pieces = arrayOf(Triple(4, 9, black(ROOK)), Triple(0, 5, white(KNIGHT)))
        )
        assertTrue(simulator.isInCheck(state))
        assertTrue(movesFrom(state, 0, 5).isEmpty())
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(state, listOf(GrandChessAction(0, 5, 1, 7), null))
        }
    }

    @Test
    fun checkmateWins() {
        // Black king j10, white rooks on a9 and b1: Rb1-b10 mates.
        val state = position(
            whiteKing = 0 to 0,
            blackKing = 9 to 9,
            pieces = arrayOf(Triple(0, 8, white(ROOK)), Triple(1, 1, white(ROOK)))
        )
        val mated = play(state, GrandChessAction(1, 1, 1, 9))
        assertTrue(simulator.isInCheck(mated))
        assertTrue(isOver(mated))
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(mated))
    }

    @Test
    fun stalemateDraws() {
        // Black king j10, white marshal on h8 covers i10 (knight) and the j-file? Use a queen on h9.
        val state = position(
            GrandChessState.TURN_BLACK,
            whiteKing = 0 to 0,
            blackKing = 9 to 9,
            pieces = arrayOf(Triple(7, 8, white(QUEEN)))
        )
        assertFalse(simulator.isInCheck(state))
        assertTrue(isOver(state))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
    }

    @Test
    fun fiftyMoveRuleDraws() {
        val state = position(pieces = arrayOf(Triple(5, 5, white(ROOK))))
        state.halfmoveClock = 99
        val next = play(state, GrandChessAction(5, 5, 5, 6))
        assertEquals(100, next.halfmoveClock)
        assertTrue(isOver(next))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(next))
        assertFalse(simulator.isLegalAction(next, 1, GrandChessAction(9, 9, 8, 9)))
    }

    @Test
    fun mateOnHundredthPlyWins() {
        val state = position(
            whiteKing = 0 to 0,
            blackKing = 9 to 9,
            pieces = arrayOf(Triple(0, 8, white(ROOK)), Triple(1, 1, white(ROOK)))
        )
        state.halfmoveClock = 99
        val mated = play(state, GrandChessAction(1, 1, 1, 9))
        assertEquals(100, mated.halfmoveClock)
        assertArrayEquals(intArrayOf(1, -1), simulator.calculateRewards(mated))
    }

    private val whiteKnightOut = GrandChessAction(1, 1, 0, 3) // Nb2-a4
    private val whiteKnightBack = GrandChessAction(0, 3, 1, 1)
    private val blackKnightOut = GrandChessAction(1, 8, 0, 6) // Nb9-a7
    private val blackKnightBack = GrandChessAction(0, 6, 1, 8)

    @Test
    fun threefoldRepetitionDraws() {
        val cycle = arrayOf(whiteKnightOut, blackKnightOut, whiteKnightBack, blackKnightBack)
        var state = play(simulator.initialState, *cycle)
        assertFalse(isOver(state))
        state = play(state, *cycle)
        assertEquals(8, state.positionHistory.size)
        assertTrue(simulator.isThreefoldRepetition(state))
        assertTrue(isOver(state))
        assertArrayEquals(intArrayOf(0, 0), simulator.calculateRewards(state))
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(state, listOf(whiteKnightOut, null))
        }
    }

    @Test
    fun pawnMoveClearsPositionHistory() {
        var state = play(simulator.initialState, whiteKnightOut, blackKnightOut, whiteKnightBack, blackKnightBack)
        assertEquals(4, state.positionHistory.size)
        state = play(state, GrandChessAction(4, 2, 4, 3))
        assertEquals(0, state.halfmoveClock)
        assertTrue(state.positionHistory.isEmpty())
    }

    @Test
    fun unusableEnPassantDoesNotMakePositionsDiffer() {
        // e3-e5 sets the en passant file, but no black pawn can take.
        var state = play(simulator.initialState, GrandChessAction(4, 2, 4, 4))
        assertEquals(4, state.enPassantX)
        val cycle = arrayOf(blackKnightOut, whiteKnightOut, blackKnightBack, whiteKnightBack)
        state = play(state, *cycle)
        assertFalse(isOver(state))
        state = play(state, *cycle)
        assertTrue(isOver(state))
    }

    @Test
    fun usableEnPassantMakesPositionsDiffer() {
        // White e-pawn on e6; black d8-d6 lets it take en passant.
        var state = play(
            simulator.initialState,
            GrandChessAction(4, 2, 4, 4),
            GrandChessAction(9, 7, 9, 6),
            GrandChessAction(4, 4, 4, 5),
            GrandChessAction(9, 6, 9, 5),
            GrandChessAction(9, 2, 9, 3),
            GrandChessAction(3, 7, 3, 5)
        )
        assertTrue(moves(state).contains(GrandChessAction(4, 5, 3, 6)))
        val cycle = arrayOf(whiteKnightOut, blackKnightOut, whiteKnightBack, blackKnightBack)
        state = play(state, *cycle)
        state = play(state, *cycle)
        // Same board three times, but only twice without en passant available.
        assertFalse(isOver(state))
        state = play(state, whiteKnightOut)
        assertTrue(isOver(state))
    }

    @Test
    fun emptyActionsThrows() {
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(simulator.initialState, listOf(null, null))
        }
    }

    @Test
    fun illegalMoveThrows() {
        assertThrows(IllegalActionException::class.java) {
            simulator.stateTransition(simulator.initialState, listOf(GrandChessAction(4, 2, 4, 5), null))
        }
    }

    @Test
    fun terminalTestAndRewardsAgreeWithFullMoveGenerationDuringRandomGames() {
        val random = kotlin.random.Random(75)
        repeat(15) {
            var state = simulator.initialState
            while (true) {
                val legalActions = simulator.calculateLegalActions(state)
                // The Simulator default: over when no player has a legal action.
                val defaultTerminal = legalActions.all { it.isEmpty() }
                assertEquals(defaultTerminal, simulator.isTerminalState(state))
                // The same position with the draw counters cleared lists every legal move.
                val drawFree = GrandChessState(
                    Array(GrandChessState.SIZE) { state.board[it].copyOf() },
                    state.agentTurn,
                    state.enPassantX,
                    0
                )
                val turn = state.agentTurn.toInt()
                val noMove = simulator.calculateLegalActions(drawFree)[turn].isEmpty()
                assertEquals(!noMove, simulator.hasLegalMove(state))
                val expected = when {
                    noMove && simulator.isInCheck(state) && turn == 0 -> intArrayOf(-1, 1)
                    noMove && simulator.isInCheck(state) -> intArrayOf(1, -1)
                    else -> intArrayOf(0, 0)
                }
                assertArrayEquals(expected, simulator.calculateRewards(state))
                if (defaultTerminal) break
                val action = legalActions[turn].random(random)
                state = simulator.stateTransition(state, if (turn == 0) listOf(action, null) else listOf(null, action))
            }
        }
    }
}
