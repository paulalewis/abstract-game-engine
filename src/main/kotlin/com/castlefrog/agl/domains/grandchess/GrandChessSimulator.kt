package com.castlefrog.agl.domains.grandchess

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.domains.nextPlayerTurnSequential
import com.castlefrog.agl.requireLegalAction
import kotlin.math.abs

/**
 * Grand Chess (Christian Freeling, 1984): chess on a 10×10 board with a marshal (rook +
 * knight) and a cardinal (bishop + knight) on each side, and no castling.
 *
 * Pawns start on the third rank, may step one or two squares from there, and capture en
 * passant. A pawn reaching its 8th or 9th rank may promote or stay a pawn; on its 10th rank
 * it must promote. It may promote only to one of its own side's captured pieces, so a pawn
 * cannot move onto the 10th rank while none is captured. It still attacks, and gives check,
 * from the 9th rank.
 *
 * Checkmate wins. Stalemate, the fifty-move rule and threefold repetition are automatic
 * draws, as in [com.castlefrog.agl.domains.chess.ChessSimulator]; mate is checked first.
 *
 * Player 0 is white, player 1 is black.
 */
class GrandChessSimulator : Simulator<GrandChessState, GrandChessAction> {

    override val initialState: GrandChessState
        get() = GrandChessState()

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    override fun calculateRewards(state: GrandChessState): IntArray {
        val turn = state.agentTurn.toInt()
        if (!hasLegalMove(state) && isInCheck(state, turn)) {
            return if (turn == 0) AdversarialRewards.secondPlayerWins() else AdversarialRewards.firstPlayerWins()
        }
        // Stalemate, the fifty-move rule and threefold repetition are draws.
        return AdversarialRewards.neutral()
    }

    /**
     * Over when the side to move has no legal move or a draw rule holds, as the default works
     * out from [calculateLegalActions], but stopping at the first legal move.
     */
    override fun isTerminalState(state: GrandChessState): Boolean = !hasLegalMove(state) || isDrawByRule(state)

    override fun calculateLegalActions(state: GrandChessState): List<Set<GrandChessAction>> {
        val legal = listOf(mutableSetOf<GrandChessAction>(), mutableSetOf())
        val moves = generateLegalActions(state)
        // Checkmate and stalemate first: mate ends the game whatever the draw counters say.
        if (moves.isNotEmpty() && !isDrawByRule(state)) {
            legal[state.agentTurn.toInt()].addAll(moves)
        }
        return legal
    }

    /** True when the fifty-move rule or threefold repetition has ended the game. */
    internal fun isDrawByRule(state: GrandChessState): Boolean =
        state.halfmoveClock >= 100 || isThreefoldRepetition(state)

    /**
     * Checks [action] without generating every legal move: the draw counters, then the moving
     * piece's own pseudo-legal moves, then whether the move leaves the mover's king in check.
     */
    override fun isLegalAction(state: GrandChessState, agentTurn: Int, action: GrandChessAction): Boolean {
        val turn = state.agentTurn.toInt()
        if (agentTurn != turn) return false
        if (state.halfmoveClock >= 100) return false
        if (!state.isOnBoard(action.fromX, action.fromY)) return false
        if (!state.pieceBelongsToSide(state.get(action.fromX, action.fromY), turn)) return false
        val moves = ArrayList<GrandChessAction>()
        addPieceMoves(state, action.fromX, action.fromY, turn, moves)
        if (action !in moves) return false
        if (isInCheck(movePieces(state, action), turn)) return false
        return !isThreefoldRepetition(state)
    }

    override fun stateTransition(state: GrandChessState, actions: List<GrandChessAction?>): GrandChessState {
        val agentTurn = state.agentTurn.toInt()
        val action = requireLegalAction(actions, agentTurn, state) { isLegalAction(state, agentTurn, it) }
        val next = movePieces(state, action)
        // A pawn move or capture (clock reset) makes earlier positions unreachable: leave it empty.
        if (next.halfmoveClock != 0) {
            next.positionHistory.addAll(state.positionHistory)
            next.positionHistory.add(positionKey(state))
        }
        return next
    }

    /**
     * The piece types [turn]'s pawns may promote to: those with fewer of [turn]'s pieces on
     * the board than the side starts with. Strongest first.
     */
    fun promotionChoices(state: GrandChessState, turn: Int): List<Int> {
        val onBoard = IntArray(GrandChessState.CARDINAL + 1)
        for (x in 0 until GrandChessState.SIZE) {
            for (y in 0 until GrandChessState.SIZE) {
                val p = state.get(x, y)
                if (state.pieceBelongsToSide(p, turn)) onBoard[GrandChessState.type(p)]++
            }
        }
        return PROMOTION_TYPES.filter { onBoard[it] < startCount(it) }
    }

    /** True when the current position has occurred for at least the third time. */
    internal fun isThreefoldRepetition(state: GrandChessState): Boolean {
        if (state.positionHistory.size < 2) return false
        val key = positionKey(state)
        return state.positionHistory.count { it == key } >= 2
    }

    /**
     * Key identifying a position for repetition: the piece on each square, the side to move,
     * and the en passant file, which counts only when a legal en passant capture exists. The
     * halfmove clock is not part of the key. There are no castling rights to include.
     */
    internal fun positionKey(state: GrandChessState): String {
        val n = GrandChessState.SIZE
        val sb = StringBuilder(n * n + 8)
        for (x in 0 until n) {
            for (y in 0 until n) {
                sb.append('0' + (state.get(x, y) + GrandChessState.CARDINAL))
            }
        }
        sb.append('/').append(state.agentTurn.toInt())
        sb.append('/').append(if (hasLegalEnPassant(state)) state.enPassantX else -1)
        return sb.toString()
    }

    private fun hasLegalEnPassant(state: GrandChessState): Boolean {
        val epX = state.enPassantX
        if (epX < 0) return false
        val turn = state.agentTurn.toInt()
        val pawn = if (turn == 0) GrandChessState.PAWN.toByte() else (-GrandChessState.PAWN).toByte()
        val fromY = if (turn == 0) WHITE_EP_FROM else BLACK_EP_FROM
        val toY = fromY + if (turn == 0) 1 else -1
        for (dx in intArrayOf(-1, 1)) {
            val fromX = epX + dx
            if (!state.isOnBoard(fromX, fromY) || state.get(fromX, fromY) != pawn) continue
            if (state.get(epX, toY) != GrandChessState.EMPTY) continue
            if (!isInCheck(movePieces(state, GrandChessAction(fromX, fromY, epX, toY)), turn)) return true
        }
        return false
    }

    private fun generateLegalActions(state: GrandChessState): List<GrandChessAction> {
        val turn = state.agentTurn.toInt()
        val moves = ArrayList<GrandChessAction>()
        for (x in 0 until GrandChessState.SIZE) {
            for (y in 0 until GrandChessState.SIZE) {
                if (state.pieceBelongsToSide(state.get(x, y), turn)) addPieceMoves(state, x, y, turn, moves)
            }
        }
        moves.removeAll { isInCheck(movePieces(state, it), turn) }
        return moves
    }

    /** Whether the side to move has a move that does not leave its king in check, stopping at the first. */
    internal fun hasLegalMove(state: GrandChessState): Boolean {
        val turn = state.agentTurn.toInt()
        val moves = ArrayList<GrandChessAction>()
        for (x in 0 until GrandChessState.SIZE) {
            for (y in 0 until GrandChessState.SIZE) {
                if (!state.pieceBelongsToSide(state.get(x, y), turn)) continue
                moves.clear()
                addPieceMoves(state, x, y, turn, moves)
                for (m in moves) {
                    if (!isInCheck(movePieces(state, m), turn)) return true
                }
            }
        }
        return false
    }

    /** Adds the pseudo-legal moves of [turn]'s piece on (x, y). */
    private fun addPieceMoves(state: GrandChessState, x: Int, y: Int, turn: Int, moves: MutableList<GrandChessAction>) {
        when (GrandChessState.type(state.get(x, y))) {
            GrandChessState.PAWN -> addPawnMoves(state, x, y, turn, moves)
            GrandChessState.KNIGHT -> addSteps(state, x, y, turn, KNIGHT_DIRS, moves)
            GrandChessState.BISHOP -> addSliding(state, x, y, turn, BISHOP_DIRS, moves)
            GrandChessState.ROOK -> addSliding(state, x, y, turn, ROOK_DIRS, moves)
            GrandChessState.QUEEN -> addSliding(state, x, y, turn, QUEEN_DIRS, moves)
            GrandChessState.KING -> addSteps(state, x, y, turn, QUEEN_DIRS, moves)
            GrandChessState.MARSHAL -> {
                addSliding(state, x, y, turn, ROOK_DIRS, moves)
                addSteps(state, x, y, turn, KNIGHT_DIRS, moves)
            }
            GrandChessState.CARDINAL -> {
                addSliding(state, x, y, turn, BISHOP_DIRS, moves)
                addSteps(state, x, y, turn, KNIGHT_DIRS, moves)
            }
        }
    }

    private fun addPawnMoves(state: GrandChessState, x: Int, y: Int, turn: Int, moves: MutableList<GrandChessAction>) {
        val dir = if (turn == 0) 1 else -1
        val startRank = if (turn == 0) 2 else GrandChessState.SIZE - 3
        val ny = y + dir
        if (!state.isOnBoard(x, ny)) return
        val choices = lazy { promotionChoices(state, turn) }
        if (state.get(x, ny) == GrandChessState.EMPTY) {
            addPawnArrival(x, y, x, ny, turn, choices, moves)
            if (y == startRank && state.get(x, y + 2 * dir) == GrandChessState.EMPTY) {
                moves.add(GrandChessAction(x, y, x, y + 2 * dir))
            }
        }
        for (dx in intArrayOf(-1, 1)) {
            val nx = x + dx
            if (!state.isOnBoard(nx, ny)) continue
            val target = state.get(nx, ny)
            if (state.pieceBelongsToSide(target, 1 - turn)) {
                addPawnArrival(x, y, nx, ny, turn, choices, moves)
            } else if (target == GrandChessState.EMPTY && state.enPassantX == nx &&
                y == (if (turn == 0) WHITE_EP_FROM else BLACK_EP_FROM)
            ) {
                moves.add(GrandChessAction(x, y, nx, ny))
            }
        }
    }

    /**
     * A pawn arriving on its 8th or 9th rank may stay a pawn or promote to any captured piece;
     * on its 10th it must promote, so with nothing captured it cannot arrive there at all.
     */
    private fun addPawnArrival(
        fx: Int,
        fy: Int,
        tx: Int,
        ty: Int,
        turn: Int,
        choices: Lazy<List<Int>>,
        moves: MutableList<GrandChessAction>
    ) {
        val relativeRank = if (turn == 0) ty else GrandChessState.SIZE - 1 - ty
        if (relativeRank < OPTIONAL_PROMOTION_RANK) {
            moves.add(GrandChessAction(fx, fy, tx, ty))
            return
        }
        if (relativeRank < GrandChessState.SIZE - 1) moves.add(GrandChessAction(fx, fy, tx, ty))
        for (t in choices.value) moves.add(GrandChessAction(fx, fy, tx, ty, t))
    }

    private fun addSteps(
        state: GrandChessState,
        x: Int,
        y: Int,
        turn: Int,
        dirs: List<Pair<Int, Int>>,
        moves: MutableList<GrandChessAction>
    ) {
        for ((dx, dy) in dirs) {
            val nx = x + dx
            val ny = y + dy
            if (!state.isOnBoard(nx, ny)) continue
            val t = state.get(nx, ny)
            if (t == GrandChessState.EMPTY || state.pieceBelongsToSide(t, 1 - turn)) {
                moves.add(GrandChessAction(x, y, nx, ny))
            }
        }
    }

    private fun addSliding(
        state: GrandChessState,
        x: Int,
        y: Int,
        turn: Int,
        dirs: List<Pair<Int, Int>>,
        moves: MutableList<GrandChessAction>
    ) {
        for ((dx, dy) in dirs) {
            var nx = x + dx
            var ny = y + dy
            while (state.isOnBoard(nx, ny)) {
                val t = state.get(nx, ny)
                if (t != GrandChessState.EMPTY) {
                    if (state.pieceBelongsToSide(t, 1 - turn)) moves.add(GrandChessAction(x, y, nx, ny))
                    break
                }
                moves.add(GrandChessAction(x, y, nx, ny))
                nx += dx
                ny += dy
            }
        }
    }

    /**
     * Plays [action] on a copy of [state] with an empty [GrandChessState.positionHistory], which
     * is all that legality checks need. [stateTransition] fills in the history.
     */
    private fun movePieces(state: GrandChessState, action: GrandChessAction): GrandChessState {
        val next = GrandChessState(
            Array(GrandChessState.SIZE) { state.board[it].copyOf() },
            state.agentTurn,
            state.enPassantX,
            state.halfmoveClock
        )
        val turn = next.agentTurn.toInt()
        val piece = next.get(action.fromX, action.fromY)
        val isPawn = GrandChessState.type(piece) == GrandChessState.PAWN
        var captured = next.get(action.toX, action.toY)
        next.set(action.fromX, action.fromY, GrandChessState.EMPTY)

        // En passant: a pawn moving diagonally onto an empty square takes the pawn beside it.
        if (isPawn && action.fromX != action.toX && captured == GrandChessState.EMPTY) {
            captured = next.get(action.toX, action.fromY)
            next.set(action.toX, action.fromY, GrandChessState.EMPTY)
        }

        val placed = if (action.promotion != 0) {
            (if (turn == 0) action.promotion else -action.promotion).toByte()
        } else {
            piece
        }
        next.set(action.toX, action.toY, placed)

        next.enPassantX = if (isPawn && abs(action.toY - action.fromY) == 2) action.fromX else -1
        next.halfmoveClock = if (isPawn || captured != GrandChessState.EMPTY) 0 else next.halfmoveClock + 1
        next.agentTurn = nextPlayerTurnSequential(turn, NUMBER_OF_PLAYERS).toByte()
        return next
    }

    /**
     * Whether the side to move in [state] is in check: its king is attacked by an enemy piece.
     * A pinned piece still gives check, and so does a pawn on its 9th rank that could not move
     * onto the 10th for want of a captured piece. True at checkmate, false at stalemate.
     */
    fun isInCheck(state: GrandChessState): Boolean = isInCheck(state, state.agentTurn.toInt())

    internal fun isInCheck(state: GrandChessState, turn: Int): Boolean {
        val want = if (turn == 0) GrandChessState.KING.toByte() else (-GrandChessState.KING).toByte()
        for (x in 0 until GrandChessState.SIZE) {
            for (y in 0 until GrandChessState.SIZE) {
                if (state.get(x, y) == want) return isSquareAttacked(state, x, y, 1 - turn)
            }
        }
        return false
    }

    private fun isSquareAttacked(state: GrandChessState, x: Int, y: Int, byTurn: Int): Boolean {
        // Pawns attack diagonally forward: a pawn of byTurn one rank behind (x, y), from its side.
        val py = y - if (byTurn == 0) 1 else -1
        for (dx in intArrayOf(-1, 1)) {
            if (pieceAt(state, x + dx, py, byTurn, PAWN_ONLY)) return true
        }
        for ((dx, dy) in KNIGHT_DIRS) {
            if (pieceAt(state, x + dx, y + dy, byTurn, KNIGHT_JUMPERS)) return true
        }
        for ((dx, dy) in QUEEN_DIRS) {
            if (pieceAt(state, x + dx, y + dy, byTurn, KING_ONLY)) return true
        }
        return slidingAttack(state, x, y, byTurn, BISHOP_DIRS, DIAGONAL_SLIDERS) ||
            slidingAttack(state, x, y, byTurn, ROOK_DIRS, ORTHOGONAL_SLIDERS)
    }

    private fun pieceAt(state: GrandChessState, x: Int, y: Int, byTurn: Int, types: Set<Int>): Boolean {
        if (!state.isOnBoard(x, y)) return false
        val p = state.get(x, y)
        return state.pieceBelongsToSide(p, byTurn) && GrandChessState.type(p) in types
    }

    private fun slidingAttack(
        state: GrandChessState,
        x: Int,
        y: Int,
        byTurn: Int,
        dirs: List<Pair<Int, Int>>,
        types: Set<Int>
    ): Boolean {
        for ((dx, dy) in dirs) {
            var nx = x + dx
            var ny = y + dy
            while (state.isOnBoard(nx, ny)) {
                val p = state.get(nx, ny)
                if (p != GrandChessState.EMPTY) {
                    if (state.pieceBelongsToSide(p, byTurn) && GrandChessState.type(p) in types) return true
                    break
                }
                nx += dx
                ny += dy
            }
        }
        return false
    }

    companion object {
        private const val NUMBER_OF_PLAYERS = 2

        /** 0-based relative rank of a side's 8th rank, where promotion becomes possible. */
        private const val OPTIONAL_PROMOTION_RANK = 7

        /** The rank a pawn must stand on to capture en passant: beside a pawn that moved two squares. */
        private const val WHITE_EP_FROM = 5
        private const val BLACK_EP_FROM = 4

        private val PROMOTION_TYPES = listOf(
            GrandChessState.QUEEN,
            GrandChessState.MARSHAL,
            GrandChessState.CARDINAL,
            GrandChessState.ROOK,
            GrandChessState.BISHOP,
            GrandChessState.KNIGHT
        )

        private fun startCount(type: Int): Int = when (type) {
            GrandChessState.ROOK, GrandChessState.BISHOP, GrandChessState.KNIGHT -> 2
            else -> 1
        }

        private val KNIGHT_DIRS = listOf(
            1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2
        )
        private val BISHOP_DIRS = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        private val ROOK_DIRS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        private val QUEEN_DIRS = BISHOP_DIRS + ROOK_DIRS

        private val PAWN_ONLY = setOf(GrandChessState.PAWN)
        private val KING_ONLY = setOf(GrandChessState.KING)
        private val KNIGHT_JUMPERS = setOf(GrandChessState.KNIGHT, GrandChessState.MARSHAL, GrandChessState.CARDINAL)
        private val DIAGONAL_SLIDERS = setOf(GrandChessState.BISHOP, GrandChessState.QUEEN, GrandChessState.CARDINAL)
        private val ORTHOGONAL_SLIDERS = setOf(GrandChessState.ROOK, GrandChessState.QUEEN, GrandChessState.MARSHAL)
    }
}
