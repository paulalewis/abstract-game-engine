package com.castlefrog.agl.domains.xiangqi

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.domains.nextPlayerTurnSequential
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.ADVISOR
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.CANNON
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.CHARIOT
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.ELEPHANT
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.EMPTY
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.FILES
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.GENERAL
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.HORSE
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.RANKS
import com.castlefrog.agl.domains.xiangqi.XiangqiState.Companion.SOLDIER
import com.castlefrog.agl.requireLegalAction

/**
 * Xiangqi (Chinese chess) on 9 files by 10 ranks.
 *
 * Red (player 0) moves first. Generals and advisors stay in their palace, elephants on their
 * own side of the river; an elephant is blocked by a piece on the point it crosses (its eye)
 * and a horse by a piece next to it in the direction it first steps (its leg). A cannon moves
 * like a chariot but captures by jumping exactly one piece of either colour. A soldier steps
 * forward, and also sideways once across the river. The two generals may not face each other
 * on an open file: a move that leaves them so is illegal, like one that leaves the mover's
 * general in check.
 *
 * A player with no legal move loses, checkmated or not. The same position (board and side to
 * move) for the third time is a draw, unless one player gave check with every move since the
 * position first occurred: that player loses. The game is also an automatic draw when neither
 * side has a piece that can cross the river (only generals, advisors and elephants are left),
 * and after [MAX_PLIES] plies. A player with no legal move still loses on those plies.
 * Perpetual chasing has no rule of its own: a repetition without perpetual check is a draw.
 */
class XiangqiSimulator : Simulator<XiangqiState, XiangqiAction> {

    override val initialState: XiangqiState
        get() = XiangqiState()

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    override fun calculateRewards(state: XiangqiState): IntArray {
        val turn = state.agentTurn.toInt()
        if (!hasLegalMove(state, turn)) return winsFor(1 - turn)
        val key = positionKey(state)
        val first = threefoldRepetitionStart(state, key)
        if (first >= 0) {
            val loser = perpetualChecker(state, key, first)
            if (loser >= 0) return winsFor(1 - loser)
        }
        // A repetition without perpetual check, a draw limit, or a game still under way.
        return AdversarialRewards.neutral()
    }

    /**
     * Over when the side to move has no legal move or a draw rule holds, as the default works
     * out from [calculateLegalActions], but stopping at the first legal move.
     */
    override fun isTerminalState(state: XiangqiState): Boolean =
        !hasLegalMove(state, state.agentTurn.toInt()) || isDrawByRule(state)

    override fun calculateLegalActions(state: XiangqiState): List<Set<XiangqiAction>> {
        val legal = listOf(mutableSetOf<XiangqiAction>(), mutableSetOf())
        val moves = legalMoves(state)
        // A player with no legal move loses whatever the draw rules say, so it is checked first.
        if (moves.isNotEmpty() && !isDrawByRule(state)) {
            legal[state.agentTurn.toInt()].addAll(moves)
        }
        return legal
    }

    /** True when repetition, the ply limit, or the lack of attacking pieces has ended the game. */
    internal fun isDrawByRule(state: XiangqiState): Boolean =
        state.plies >= MAX_PLIES || !hasAttackingPiece(state) ||
            // Skip building the key while the history is too short to hold a threefold repetition.
            (state.positionHistory.size >= 2 * MIN_REPETITION_CYCLE &&
                threefoldRepetitionStart(state, positionKey(state)) >= 0)

    /**
     * Checks [action] without generating every legal move: the moving piece's own moves, one
     * test that the mover's general is safe afterwards, then the draw rules.
     */
    override fun isLegalAction(state: XiangqiState, agentTurn: Int, action: XiangqiAction): Boolean {
        val turn = state.agentTurn.toInt()
        if (agentTurn != turn) return false
        if (!state.isOnBoard(action.fromX, action.fromY) || !state.isOnBoard(action.toX, action.toY)) return false
        if (!state.pieceBelongsToSide(state.get(action.fromX, action.fromY), turn)) return false
        val moves = ArrayList<XiangqiAction>()
        addPieceMoves(state, action.fromX, action.fromY, turn, moves)
        if (action !in moves) return false
        if (isGeneralAttacked(applyMove(state, action), turn)) return false
        return !isDrawByRule(state)
    }

    override fun stateTransition(state: XiangqiState, actions: List<XiangqiAction?>): XiangqiState {
        val agentTurn = state.agentTurn.toInt()
        val action = requireLegalAction(actions, agentTurn, state) { isLegalAction(state, agentTurn, it) }
        val next = applyMove(state, action)
        next.plies = state.plies + 1
        // A capture or a forward soldier step can never be undone, so no earlier position can recur.
        val captured = state.get(action.toX, action.toY) != EMPTY
        val soldierAdvanced = XiangqiState.type(state.get(action.fromX, action.fromY)) == SOLDIER &&
            action.fromY != action.toY
        if (!captured && !soldierAdvanced) {
            next.positionHistory.addAll(state.positionHistory)
            next.positionHistory.add(positionKey(state))
        }
        return next
    }

    /**
     * Whether the side to move in [state] is in check: an enemy piece attacks its general, or
     * the enemy general faces it on an open file. A pinned piece still gives check. True at
     * checkmate.
     */
    fun isInCheck(state: XiangqiState): Boolean = isGeneralAttacked(state, state.agentTurn.toInt())

    /**
     * Key identifying a position for repetition: the piece on each point, the side to move,
     * and last whether the side to move is in check. The check flag follows from the rest of
     * the key, so it does not change which positions are equal; it is kept so that the
     * perpetual-check test does not have to rebuild earlier positions.
     */
    internal fun positionKey(state: XiangqiState): String {
        val sb = StringBuilder(FILES * RANKS + 2)
        for (x in 0 until FILES) {
            for (y in 0 until RANKS) {
                sb.append('A' + (state.get(x, y) + SOLDIER))
            }
        }
        val turn = state.agentTurn.toInt()
        sb.append('0' + turn)
        sb.append(if (isGeneralAttacked(state, turn)) '1' else '0')
        return sb.toString()
    }

    /**
     * The legal moves of the side to move, ignoring the draw rules. This is the move list
     * behind [calculateLegalActions].
     */
    internal fun legalMoves(state: XiangqiState): List<XiangqiAction> {
        val turn = state.agentTurn.toInt()
        val moves = ArrayList<XiangqiAction>()
        for (x in 0 until FILES) {
            for (y in 0 until RANKS) {
                if (state.pieceBelongsToSide(state.get(x, y), turn)) addPieceMoves(state, x, y, turn, moves)
            }
        }
        moves.removeAll { isGeneralAttacked(applyMove(state, it), turn) }
        return moves
    }

    /** Whether [turn] has any legal move, stopping at the first one found. */
    private fun hasLegalMove(state: XiangqiState, turn: Int): Boolean {
        val moves = ArrayList<XiangqiAction>()
        for (x in 0 until FILES) {
            for (y in 0 until RANKS) {
                if (!state.pieceBelongsToSide(state.get(x, y), turn)) continue
                moves.clear()
                addPieceMoves(state, x, y, turn, moves)
                for (m in moves) {
                    if (!isGeneralAttacked(applyMove(state, m), turn)) return true
                }
            }
        }
        return false
    }

    /** Whether either side has a chariot, horse, cannon or soldier: a piece that can reach the enemy general. */
    private fun hasAttackingPiece(state: XiangqiState): Boolean {
        for (x in 0 until FILES) {
            for (y in 0 until RANKS) {
                val t = XiangqiState.type(state.get(x, y))
                if (t == CHARIOT || t == HORSE || t == CANNON || t == SOLDIER) return true
            }
        }
        return false
    }

    /**
     * The index in [XiangqiState.positionHistory] where the current position, [key], first
     * occurred, if it has now occurred three times; otherwise -1.
     */
    private fun threefoldRepetitionStart(state: XiangqiState, key: String): Int {
        val history = state.positionHistory
        if (history.size < 2 * MIN_REPETITION_CYCLE) return -1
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
        return if (count >= 2) first else -1
    }

    /**
     * The player who gave check with every one of their moves from the position at [first]
     * to the current position, [key], or -1 if neither or both did.
     */
    private fun perpetualChecker(state: XiangqiState, key: String, first: Int): Int {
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

    /** Adds the pseudo-legal moves of [turn]'s piece on (x, y): legal except for the safety of its general. */
    private fun addPieceMoves(state: XiangqiState, x: Int, y: Int, turn: Int, moves: MutableList<XiangqiAction>) {
        when (XiangqiState.type(state.get(x, y))) {
            GENERAL -> for ((dx, dy) in ORTHOGONALS) {
                if (inPalace(x + dx, y + dy, turn)) addTarget(state, x, y, x + dx, y + dy, turn, moves)
            }
            ADVISOR -> for ((dx, dy) in DIAGONALS) {
                if (inPalace(x + dx, y + dy, turn)) addTarget(state, x, y, x + dx, y + dy, turn, moves)
            }
            ELEPHANT -> for ((dx, dy) in DIAGONALS) {
                val nx = x + 2 * dx
                val ny = y + 2 * dy
                if (state.isOnBoard(nx, ny) && onOwnSide(ny, turn) && state.get(x + dx, y + dy) == EMPTY) {
                    addTarget(state, x, y, nx, ny, turn, moves)
                }
            }
            HORSE -> for ((dx, dy) in ORTHOGONALS) {
                val lx = x + dx
                val ly = y + dy
                if (!state.isOnBoard(lx, ly) || state.get(lx, ly) != EMPTY) continue
                // One step out to the leg, then one diagonal step further away.
                if (dx == 0) {
                    addTarget(state, x, y, lx - 1, ly + dy, turn, moves)
                    addTarget(state, x, y, lx + 1, ly + dy, turn, moves)
                } else {
                    addTarget(state, x, y, lx + dx, ly - 1, turn, moves)
                    addTarget(state, x, y, lx + dx, ly + 1, turn, moves)
                }
            }
            CHARIOT -> for ((dx, dy) in ORTHOGONALS) addChariotLine(state, x, y, dx, dy, turn, moves)
            CANNON -> for ((dx, dy) in ORTHOGONALS) addCannonLine(state, x, y, dx, dy, turn, moves)
            SOLDIER -> {
                addTarget(state, x, y, x, y + forward(turn), turn, moves)
                if (!onOwnSide(y, turn)) {
                    addTarget(state, x, y, x - 1, y, turn, moves)
                    addTarget(state, x, y, x + 1, y, turn, moves)
                }
            }
        }
    }

    private fun addChariotLine(
        state: XiangqiState,
        x: Int,
        y: Int,
        dx: Int,
        dy: Int,
        turn: Int,
        moves: MutableList<XiangqiAction>
    ) {
        var nx = x + dx
        var ny = y + dy
        while (state.isOnBoard(nx, ny)) {
            val p = state.get(nx, ny)
            if (p != EMPTY) {
                if (state.pieceBelongsToSide(p, 1 - turn)) moves.add(XiangqiAction(x, y, nx, ny))
                return
            }
            moves.add(XiangqiAction(x, y, nx, ny))
            nx += dx
            ny += dy
        }
    }

    /** Empty points up to the first piece, the screen; then a capture of the first piece beyond it, if an enemy. */
    private fun addCannonLine(
        state: XiangqiState,
        x: Int,
        y: Int,
        dx: Int,
        dy: Int,
        turn: Int,
        moves: MutableList<XiangqiAction>
    ) {
        var nx = x + dx
        var ny = y + dy
        while (state.isOnBoard(nx, ny) && state.get(nx, ny) == EMPTY) {
            moves.add(XiangqiAction(x, y, nx, ny))
            nx += dx
            ny += dy
        }
        nx += dx
        ny += dy
        while (state.isOnBoard(nx, ny)) {
            val p = state.get(nx, ny)
            if (p != EMPTY) {
                if (state.pieceBelongsToSide(p, 1 - turn)) moves.add(XiangqiAction(x, y, nx, ny))
                return
            }
            nx += dx
            ny += dy
        }
    }

    private fun addTarget(
        state: XiangqiState,
        x: Int,
        y: Int,
        nx: Int,
        ny: Int,
        turn: Int,
        moves: MutableList<XiangqiAction>
    ) {
        if (!state.isOnBoard(nx, ny) || state.pieceBelongsToSide(state.get(nx, ny), turn)) return
        moves.add(XiangqiAction(x, y, nx, ny))
    }

    /**
     * Plays [action] on a copy of [state] with the same ply count and an empty
     * [XiangqiState.positionHistory], which is all that legality checks need.
     * [stateTransition] fills in the history and the ply count.
     */
    internal fun applyMove(state: XiangqiState, action: XiangqiAction): XiangqiState {
        val next = XiangqiState(Array(FILES) { state.board[it].copyOf() }, state.agentTurn, state.plies)
        next.set(action.toX, action.toY, next.get(action.fromX, action.fromY))
        next.set(action.fromX, action.fromY, EMPTY)
        next.agentTurn = nextPlayerTurnSequential(state.agentTurn.toInt(), NUMBER_OF_PLAYERS).toByte()
        return next
    }

    /**
     * Whether [turn]'s general is attacked by the other side, counting the enemy general on
     * the same file with nothing between as an attack (the flying-general rule). Only the
     * attackers that can reach a palace are tested: advisors and elephants never leave their
     * own side, so they cannot attack the enemy general.
     */
    private fun isGeneralAttacked(state: XiangqiState, turn: Int): Boolean {
        val own = if (turn == 0) GENERAL.toByte() else (-GENERAL).toByte()
        var gx = -1
        var gy = -1
        search@ for (x in PALACE_FILES) {
            for (y in 0 until RANKS) {
                if (state.get(x, y) == own) {
                    gx = x
                    gy = y
                    break@search
                }
            }
        }
        if (gx < 0) return false
        val enemy = 1 - turn
        // Lines: a chariot, or a facing general, is the first piece; a cannon is the second.
        for ((dx, dy) in ORTHOGONALS) {
            var nx = gx + dx
            var ny = gy + dy
            var screened = false
            while (state.isOnBoard(nx, ny)) {
                val p = state.get(nx, ny)
                if (p != EMPTY) {
                    if (screened) {
                        if (state.pieceBelongsToSide(p, enemy) && XiangqiState.type(p) == CANNON) return true
                        break
                    }
                    if (state.pieceBelongsToSide(p, enemy)) {
                        val t = XiangqiState.type(p)
                        if (t == CHARIOT || (t == GENERAL && dx == 0)) return true
                    }
                    screened = true
                }
                nx += dx
                ny += dy
            }
        }
        // Horses: a horse at offset (a, b) from the general has its leg at (sign a, sign b).
        val horse = if (enemy == 0) HORSE.toByte() else (-HORSE).toByte()
        for ((a, b) in HORSE_OFFSETS) {
            val hx = gx + a
            val hy = gy + b
            if (state.isOnBoard(hx, hy) && state.get(hx, hy) == horse &&
                state.get(gx + Integer.signum(a), gy + Integer.signum(b)) == EMPTY
            ) {
                return true
            }
        }
        // Soldiers: one point behind the general from the soldier's side, or beside it once
        // across the river.
        val soldier = if (enemy == 0) SOLDIER.toByte() else (-SOLDIER).toByte()
        val sy = gy - forward(enemy)
        if (state.isOnBoard(gx, sy) && state.get(gx, sy) == soldier) return true
        if (!onOwnSide(gy, enemy)) {
            for (sx in intArrayOf(gx - 1, gx + 1)) {
                if (state.isOnBoard(sx, gy) && state.get(sx, gy) == soldier) return true
            }
        }
        return false
    }

    companion object {
        private const val NUMBER_OF_PLAYERS = 2

        /** Plies after which the game is an automatic draw. See doc/decisions.md. */
        const val MAX_PLIES = 512

        /** Fewest plies in which a position can come back with the same side to move. */
        private const val MIN_REPETITION_CYCLE = 4

        private val PALACE_FILES = 3..5

        private fun winsFor(player: Int): IntArray =
            if (player == 0) AdversarialRewards.firstPlayerWins() else AdversarialRewards.secondPlayerWins()

        /** The change in y of a step forward for [turn]: Red moves toward rank 9. */
        private fun forward(turn: Int): Int = if (turn == 0) 1 else -1

        /** Whether rank [y] is on [turn]'s side of the river. */
        private fun onOwnSide(y: Int, turn: Int): Boolean = if (turn == 0) y <= 4 else y >= 5

        private fun inPalace(x: Int, y: Int, turn: Int): Boolean =
            x in PALACE_FILES && if (turn == 0) y in 0..2 else y in RANKS - 3 until RANKS

        private val DIAGONALS = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        private val ORTHOGONALS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        private val HORSE_OFFSETS = listOf(
            1 to 2, -1 to 2, 1 to -2, -1 to -2,
            2 to 1, -2 to 1, 2 to -1, -2 to -1
        )
    }
}
