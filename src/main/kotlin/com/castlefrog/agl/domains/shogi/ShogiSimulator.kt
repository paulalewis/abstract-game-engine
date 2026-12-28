package com.castlefrog.agl.domains.shogi

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.domains.nextPlayerTurnSequential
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
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.PROMOTION_OFFSET
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.ROOK
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.SILVER
import com.castlefrog.agl.domains.shogi.ShogiState.Companion.SIZE
import com.castlefrog.agl.requireLegalAction

/**
 * Shogi (Japanese chess) on a 9×9 board, with drops.
 *
 * Black (sente, player 0) moves first. A captured piece loses its promotion and goes into
 * the captor's hand; a move may instead drop a piece from hand, unpromoted, on an empty
 * square. Pieces promote, optionally, on a move that starts or ends in the far three ranks,
 * and must when they would otherwise have no move later (pawn or lance on the last rank,
 * knight on the last two). Drops may not leave a piece without a move later, a pawn may not
 * be dropped on a file holding an unpromoted pawn of the same owner (nifu), and a pawn drop
 * may not checkmate (uchifuzume).
 *
 * A player with no legal move loses, checkmated or not. Sennichite, the same position
 * (board, hands, side to move) for the fourth time, is a draw, unless one player gave check
 * with every move since the position first occurred: that player loses. After [MAX_PLIES]
 * plies the game is a draw. Impasse (jishogi) has no rule of its own. A player with no legal
 * move still loses at the ply limit.
 */
class ShogiSimulator : Simulator<ShogiState, ShogiAction> {

    override val initialState: ShogiState
        get() = ShogiState()

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    override fun calculateRewards(state: ShogiState): IntArray {
        val turn = state.agentTurn.toInt()
        if (!hasLegalMove(state, turn)) return winsFor(1 - turn)
        val key = positionKey(state)
        val first = fourfoldRepetitionStart(state, key)
        if (first >= 0) {
            val loser = perpetualChecker(state, key, first)
            if (loser >= 0) return winsFor(1 - loser)
        }
        // Sennichite without perpetual check, the ply limit, or a game still under way.
        return AdversarialRewards.neutral()
    }

    /**
     * Over when the side to move has no legal move or a draw rule holds, as the default works
     * out from [calculateLegalActions], but stopping at the first legal move.
     */
    override fun isTerminalState(state: ShogiState): Boolean =
        !hasLegalMove(state, state.agentTurn.toInt()) || isDrawByRule(state)

    override fun calculateLegalActions(state: ShogiState): List<Set<ShogiAction>> {
        val legal = listOf(mutableSetOf<ShogiAction>(), mutableSetOf())
        val moves = generateLegalActions(state)
        // A player with no legal move loses whatever the draw rules say, so it is checked first.
        if (moves.isNotEmpty() && !isDrawByRule(state)) {
            legal[state.agentTurn.toInt()].addAll(moves)
        }
        return legal
    }

    /** True when sennichite or the ply limit has ended the game. */
    internal fun isDrawByRule(state: ShogiState): Boolean =
        state.positionHistory.size >= MAX_PLIES ||
            // Skip building the key while the history is too short to hold a fourfold repetition.
            (state.positionHistory.size >= 3 * MIN_REPETITION_CYCLE &&
                fourfoldRepetitionStart(state, positionKey(state)) >= 0)

    /**
     * Checks [action] without generating every legal move: the moving piece's own moves and
     * one check test for a board move, or the drop rules for a drop, then the game-end rules.
     */
    override fun isLegalAction(state: ShogiState, agentTurn: Int, action: ShogiAction): Boolean {
        val turn = state.agentTurn.toInt()
        if (agentTurn != turn) return false
        if (!state.isOnBoard(action.toX, action.toY)) return false
        if (action.isDrop) {
            if (action.fromX != -1 || action.fromY != -1 || action.promote) return false
            if (action.drop !in PAWN..ROOK || state.handCount(turn, action.drop) == 0) return false
            if (state.get(action.toX, action.toY) != ShogiState.EMPTY) return false
            if (!isLegalDrop(state, turn, action.drop, action.toX, action.toY, isInCheck(state, turn))) return false
        } else {
            if (!state.isOnBoard(action.fromX, action.fromY)) return false
            if (!state.pieceBelongsToSide(state.get(action.fromX, action.fromY), turn)) return false
            val moves = ArrayList<ShogiAction>()
            addPieceMoves(state, action.fromX, action.fromY, turn, moves)
            if (action !in moves) return false
            if (isInCheck(movePieces(state, action), turn)) return false
        }
        return !isDrawByRule(state)
    }

    override fun stateTransition(state: ShogiState, actions: List<ShogiAction?>): ShogiState {
        val agentTurn = state.agentTurn.toInt()
        val action = requireLegalAction(actions, agentTurn, state) { isLegalAction(state, agentTurn, it) }
        val next = movePieces(state, action)
        next.positionHistory.addAll(state.positionHistory)
        next.positionHistory.add(positionKey(state))
        return next
    }

    /**
     * Whether the side to move in [state] is in check: its king is attacked by an enemy
     * piece. A pinned piece still gives check. True at checkmate.
     */
    fun isInCheck(state: ShogiState): Boolean = isInCheck(state, state.agentTurn.toInt())

    internal fun isInCheck(state: ShogiState, turn: Int): Boolean {
        val want = if (turn == 0) KING.toByte() else (-KING).toByte()
        for (x in 0 until SIZE) {
            for (y in 0 until SIZE) {
                if (state.get(x, y) == want) return isSquareAttacked(state, x, y, 1 - turn)
            }
        }
        return false
    }

    /**
     * Key identifying a position for sennichite: the piece on each square, both hands, the
     * side to move, and last whether the side to move is in check. The check flag follows
     * from the rest of the key, so it does not change which positions are equal; it is kept
     * so that the perpetual-check test does not have to rebuild earlier positions.
     */
    internal fun positionKey(state: ShogiState): String {
        val sb = StringBuilder(SIZE * SIZE + 2 * ShogiState.HAND_SIZE + 2)
        for (x in 0 until SIZE) {
            for (y in 0 until SIZE) {
                sb.append('A' + (state.get(x, y) + DRAGON))
            }
        }
        for (player in 0 until NUMBER_OF_PLAYERS) {
            for (t in PAWN..ROOK) sb.append('a' + state.handCount(player, t))
        }
        val turn = state.agentTurn.toInt()
        sb.append('0' + turn)
        sb.append(if (isInCheck(state, turn)) '1' else '0')
        return sb.toString()
    }

    /**
     * The index in [ShogiState.positionHistory] where the current position, [key], first
     * occurred, if it has now occurred four times; otherwise -1.
     */
    private fun fourfoldRepetitionStart(state: ShogiState, key: String): Int {
        val history = state.positionHistory
        if (history.size < 3 * MIN_REPETITION_CYCLE) return -1
        val hash = key.hashCode()
        var count = 0
        var first = -1
        for (i in history.indices) {
            val k = history[i]
            if (k.hashCode() == hash && k == key) {
                if (first < 0) first = i
                count++
            }
        }
        return if (count >= 3) first else -1
    }

    /**
     * The player who gave check with every one of their moves from the position at [first]
     * to the current position, [key], or -1 if neither or both did.
     */
    private fun perpetualChecker(state: ShogiState, key: String, first: Int): Int {
        val history = state.positionHistory
        val checkedEveryTime = BooleanArray(NUMBER_OF_PLAYERS) { true }
        for (q in first + 1..history.size) {
            val k = if (q == history.size) key else history[q]
            val toMove = k[k.length - 2] - '0'
            if (k[k.length - 1] != '1') checkedEveryTime[1 - toMove] = false
        }
        return when {
            checkedEveryTime[0] && !checkedEveryTime[1] -> 0
            checkedEveryTime[1] && !checkedEveryTime[0] -> 1
            else -> -1
        }
    }

    private fun generateLegalActions(state: ShogiState): List<ShogiAction> {
        val turn = state.agentTurn.toInt()
        val moves = ArrayList<ShogiAction>()
        for (x in 0 until SIZE) {
            for (y in 0 until SIZE) {
                if (state.pieceBelongsToSide(state.get(x, y), turn)) addPieceMoves(state, x, y, turn, moves)
            }
        }
        moves.removeAll { isInCheck(movePieces(state, it), turn) }
        val inCheck = isInCheck(state, turn)
        for (type in PAWN..ROOK) {
            if (state.handCount(turn, type) == 0) continue
            for (x in 0 until SIZE) {
                for (y in 0 until SIZE) {
                    if (state.get(x, y) == ShogiState.EMPTY && isLegalDrop(state, turn, type, x, y, inCheck)) {
                        moves.add(ShogiAction.drop(type, x, y))
                    }
                }
            }
        }
        return moves
    }

    /** Whether [turn] has any legal move, stopping at the first one found. */
    private fun hasLegalMove(state: ShogiState, turn: Int): Boolean {
        if (hasLegalBoardMove(state, turn)) return true
        val inCheck = isInCheck(state, turn)
        for (type in PAWN..ROOK) {
            if (state.handCount(turn, type) == 0) continue
            for (x in 0 until SIZE) {
                for (y in 0 until SIZE) {
                    if (state.get(x, y) == ShogiState.EMPTY && isLegalDrop(state, turn, type, x, y, inCheck)) return true
                }
            }
        }
        return false
    }

    /** Whether [turn] has a board move (not a drop) that does not leave its king in check. */
    private fun hasLegalBoardMove(state: ShogiState, turn: Int): Boolean {
        val moves = ArrayList<ShogiAction>()
        for (x in 0 until SIZE) {
            for (y in 0 until SIZE) {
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

    /**
     * Whether [turn] may drop a [type] from hand on the empty square (x, y). [inCheck] says
     * whether [turn] is in check now; if not, a drop cannot expose its king.
     *
     * Uchifuzume asks whether the opponent has a legal reply to a checking pawn drop. Only a
     * board move can answer it: the pawn checks from the adjacent square, so there is nothing
     * to interpose on. The reply test therefore looks at board moves only and never comes back
     * here, so it cannot recurse.
     */
    private fun isLegalDrop(state: ShogiState, turn: Int, type: Int, x: Int, y: Int, inCheck: Boolean): Boolean {
        val rank = relativeRank(y, turn)
        if ((type == PAWN || type == LANCE) && rank == 0) return false
        if (type == KNIGHT && rank <= 1) return false
        if (type == PAWN) {
            val ownPawn = if (turn == 0) PAWN.toByte() else (-PAWN).toByte()
            for (fy in 0 until SIZE) {
                if (state.get(x, fy) == ownPawn) return false // nifu
            }
        }
        if (!inCheck && type != PAWN) return true
        val next = movePieces(state, ShogiAction.drop(type, x, y))
        if (inCheck && isInCheck(next, turn)) return false
        if (type == PAWN) {
            val kingY = y + forward(turn)
            val enemyKing = if (turn == 0) (-KING).toByte() else KING.toByte()
            if (state.isOnBoard(x, kingY) && state.get(x, kingY) == enemyKing && !hasLegalBoardMove(next, 1 - turn)) {
                return false // uchifuzume
            }
        }
        return true
    }

    /** Adds the pseudo-legal board moves of [turn]'s piece on (x, y), with promotion choices. */
    private fun addPieceMoves(state: ShogiState, x: Int, y: Int, turn: Int, moves: MutableList<ShogiAction>) {
        val type = ShogiState.type(state.get(x, y))
        val fwd = forward(turn)
        val steps = STEPS[type]
        for (dx in -1..1) {
            for (f in -1..1) {
                if (steps[stepIndex(dx, f)]) addTarget(state, x, y, x + dx, y + f * fwd, type, turn, moves)
            }
        }
        if (type == KNIGHT) {
            addTarget(state, x, y, x - 1, y + 2 * fwd, type, turn, moves)
            addTarget(state, x, y, x + 1, y + 2 * fwd, type, turn, moves)
        }
        when (type) {
            LANCE -> addSliding(state, x, y, 0, fwd, type, turn, moves)
            BISHOP, HORSE -> for ((dx, dy) in DIAGONALS) addSliding(state, x, y, dx, dy, type, turn, moves)
            ROOK, DRAGON -> for ((dx, dy) in ORTHOGONALS) addSliding(state, x, y, dx, dy, type, turn, moves)
        }
    }

    private fun addSliding(
        state: ShogiState,
        x: Int,
        y: Int,
        dx: Int,
        dy: Int,
        type: Int,
        turn: Int,
        moves: MutableList<ShogiAction>
    ) {
        var nx = x + dx
        var ny = y + dy
        while (state.isOnBoard(nx, ny)) {
            val t = state.get(nx, ny)
            if (t != ShogiState.EMPTY) {
                if (state.pieceBelongsToSide(t, 1 - turn)) addArrival(x, y, nx, ny, type, turn, moves)
                return
            }
            addArrival(x, y, nx, ny, type, turn, moves)
            nx += dx
            ny += dy
        }
    }

    private fun addTarget(
        state: ShogiState,
        x: Int,
        y: Int,
        nx: Int,
        ny: Int,
        type: Int,
        turn: Int,
        moves: MutableList<ShogiAction>
    ) {
        if (!state.isOnBoard(nx, ny) || state.pieceBelongsToSide(state.get(nx, ny), turn)) return
        addArrival(x, y, nx, ny, type, turn, moves)
    }

    /**
     * A piece that can promote may when the move starts or ends in the far three ranks, and
     * must when it would otherwise have no move later.
     */
    private fun addArrival(fx: Int, fy: Int, tx: Int, ty: Int, type: Int, turn: Int, moves: MutableList<ShogiAction>) {
        if (!ShogiState.canPromote(type) ||
            (relativeRank(fy, turn) >= PROMOTION_ZONE && relativeRank(ty, turn) >= PROMOTION_ZONE)
        ) {
            moves.add(ShogiAction.move(fx, fy, tx, ty))
            return
        }
        moves.add(ShogiAction.move(fx, fy, tx, ty, promote = true))
        val toRank = relativeRank(ty, turn)
        val mustPromote = when (type) {
            PAWN, LANCE -> toRank == 0
            KNIGHT -> toRank <= 1
            else -> false
        }
        if (!mustPromote) moves.add(ShogiAction.move(fx, fy, tx, ty))
    }

    /**
     * Plays [action] on a copy of [state] with an empty [ShogiState.positionHistory], which is
     * all that legality checks need. [stateTransition] fills in the history.
     */
    private fun movePieces(state: ShogiState, action: ShogiAction): ShogiState {
        val next = ShogiState(
            Array(SIZE) { state.board[it].copyOf() },
            Array(NUMBER_OF_PLAYERS) { state.hands[it].copyOf() },
            state.agentTurn
        )
        val turn = next.agentTurn.toInt()
        val sign = if (turn == 0) 1 else -1
        if (action.isDrop) {
            next.hands[turn][action.drop]--
            next.set(action.toX, action.toY, (sign * action.drop).toByte())
        } else {
            val piece = next.get(action.fromX, action.fromY)
            val captured = next.get(action.toX, action.toY)
            if (captured != ShogiState.EMPTY) {
                next.hands[turn][ShogiState.unpromoted(ShogiState.type(captured))]++
            }
            next.set(action.fromX, action.fromY, ShogiState.EMPTY)
            val placed = if (action.promote) (piece + sign * PROMOTION_OFFSET).toByte() else piece
            next.set(action.toX, action.toY, placed)
        }
        next.agentTurn = nextPlayerTurnSequential(turn, NUMBER_OF_PLAYERS).toByte()
        return next
    }

    private fun isSquareAttacked(state: ShogiState, x: Int, y: Int, byTurn: Int): Boolean {
        val fwd = forward(byTurn)
        // One-square steps: a piece of byTurn next to (x, y) whose step set holds the way back.
        for (ox in -1..1) {
            for (oy in -1..1) {
                if (ox == 0 && oy == 0) continue
                val px = x + ox
                val py = y + oy
                if (!state.isOnBoard(px, py)) continue
                val p = state.get(px, py)
                if (!state.pieceBelongsToSide(p, byTurn)) continue
                if (STEPS[ShogiState.type(p)][stepIndex(-ox, -oy * fwd)]) return true
            }
        }
        // Knight jumps: a knight of byTurn two ranks behind (x, y), from its side.
        val knight = if (byTurn == 0) KNIGHT.toByte() else (-KNIGHT).toByte()
        val ky = y - 2 * fwd
        for (kx in intArrayOf(x - 1, x + 1)) {
            if (state.isOnBoard(kx, ky) && state.get(kx, ky) == knight) return true
        }
        // Sliders: the first piece along each line.
        for ((dx, dy) in ALL_DIRECTIONS) {
            var nx = x + dx
            var ny = y + dy
            while (state.isOnBoard(nx, ny)) {
                val p = state.get(nx, ny)
                if (p != ShogiState.EMPTY) {
                    if (state.pieceBelongsToSide(p, byTurn) && slidesToward(ShogiState.type(p), -dx, -dy * fwd)) return true
                    break
                }
                nx += dx
                ny += dy
            }
        }
        return false
    }

    /** Whether a piece of [type] slides in the direction (dx, f), f counted toward its far side. */
    private fun slidesToward(type: Int, dx: Int, f: Int): Boolean = when (type) {
        LANCE -> dx == 0 && f == 1
        ROOK, DRAGON -> dx == 0 || f == 0
        BISHOP, HORSE -> dx != 0 && f != 0
        else -> false
    }

    companion object {
        private const val NUMBER_OF_PLAYERS = 2

        /** Plies after which the game is an automatic draw. See doc/decisions.md. */
        const val MAX_PLIES = 512

        /** Depth of the promotion zone, in ranks from the far side. */
        private const val PROMOTION_ZONE = 3

        /** Fewest plies in which a position can come back with the same side to move. */
        private const val MIN_REPETITION_CYCLE = 4

        private fun winsFor(player: Int): IntArray =
            if (player == 0) AdversarialRewards.firstPlayerWins() else AdversarialRewards.secondPlayerWins()

        /** The change in y of a step forward for [turn]: black moves toward rank a (y = 0). */
        private fun forward(turn: Int): Int = if (turn == 0) -1 else 1

        /** Ranks from [turn]'s far side: 0 is the last rank, 0 to 2 the promotion zone. */
        private fun relativeRank(y: Int, turn: Int): Int = if (turn == 0) y else SIZE - 1 - y

        private fun stepIndex(dx: Int, f: Int): Int = (dx + 1) * 3 + (f + 1)

        private val DIAGONALS = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        private val ORTHOGONALS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        private val ALL_DIRECTIONS = DIAGONALS + ORTHOGONALS

        /**
         * One-square steps of each piece type as (dx, f), f counted toward the owner's far
         * side, indexed by [stepIndex]. Knight jumps and slides are handled separately.
         */
        private val STEPS: Array<BooleanArray> = Array(DRAGON + 1) { type ->
            val steps = when (type) {
                PAWN -> listOf(0 to 1)
                SILVER -> listOf(0 to 1, -1 to 1, 1 to 1, -1 to -1, 1 to -1)
                GOLD, PROMOTED_PAWN, PROMOTED_LANCE, PROMOTED_KNIGHT, PROMOTED_SILVER ->
                    listOf(0 to 1, -1 to 1, 1 to 1, -1 to 0, 1 to 0, 0 to -1)
                KING -> ALL_DIRECTIONS
                HORSE -> ORTHOGONALS
                DRAGON -> DIAGONALS
                else -> emptyList()
            }
            BooleanArray(9).also { mask -> for ((dx, f) in steps) mask[stepIndex(dx, f)] = true }
        }
    }
}
