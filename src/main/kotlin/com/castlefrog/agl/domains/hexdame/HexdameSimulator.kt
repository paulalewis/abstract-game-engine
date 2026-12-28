package com.castlefrog.agl.domains.hexdame

import com.castlefrog.agl.Simulator
import com.castlefrog.agl.domains.AdversarialRewards
import com.castlefrog.agl.domains.nextPlayerTurnSequential
import com.castlefrog.agl.requireLegalAction

/**
 * Hexdame (Christian Freeling, 1979): international draughts on a hexagonal board of 61
 * cells (see [HexdameState]).
 *
 * Men step one cell forward, in three directions: white towards higher x, higher y, or both;
 * black the opposite way. They capture forward and backward, in all six directions. Kings fly
 * along the six lines. Capturing is mandatory and the sequence that captures the most pieces
 * must be taken; a king counts as one piece. Jumped pieces stay on the board until the
 * sequence ends, and a piece cannot be jumped twice, which also rules out a 180° turn.
 * Multi-jumps continue on the same turn via [HexdameState.mustContinueFromX]. A man promotes
 * only when its move ends on the far back rank.
 *
 * A player with no legal move loses. Otherwise the game is an automatic draw (neutral
 * rewards, no legal actions) when:
 *
 * - Threefold repetition: the same pieces on the same cells, with the same player to move,
 *   occur for the third time. Only positions since the last man move or capture count; see
 *   [HexdameState.positionHistory].
 * - Twenty-five king moves: each player has made 25 moves in a row that were king moves
 *   without a capture (50 plies); see [HexdameState.kingMoveCount]. The Hexdame rules have no
 *   such limit; it is taken from international draughts so that games end.
 *
 * The no-move loss is checked first. Moves are counted when a turn ends: a multi-jump is one
 * move, and a position in the middle of one never counts.
 */
class HexdameSimulator : Simulator<HexdameState, HexdameAction> {

    override val initialState: HexdameState
        get() = HexdameState()

    override fun numberOfPlayers(): Int = NUMBER_OF_PLAYERS

    override fun calculateRewards(state: HexdameState): IntArray {
        if (collectMoves(state).isNotEmpty()) {
            // Still playing, or an automatic draw.
            return AdversarialRewards.neutral()
        }
        // The side to move has no move and loses, even if a draw rule also holds.
        return if (state.agentTurn.toInt() == 0) {
            AdversarialRewards.secondPlayerWins()
        } else {
            AdversarialRewards.firstPlayerWins()
        }
    }

    override fun calculateLegalActions(state: HexdameState): List<Set<HexdameAction>> {
        val legal = listOf(mutableSetOf<HexdameAction>(), mutableSetOf())
        if (isDraw(state)) return legal
        legal[state.agentTurn.toInt()].addAll(collectMoves(state))
        return legal
    }

    /**
     * Validates against every legal action, like draughts: the majority rule means checking
     * one capture already needs every capture found.
     */
    override fun stateTransition(state: HexdameState, actions: List<HexdameAction?>): HexdameState {
        val agentTurn = state.agentTurn.toInt()
        val legalActions = calculateLegalActions(state)
        val action = requireLegalAction(actions, agentTurn, legalActions[agentTurn], state)
        val next = state.copy()
        val piece = next.get(action.fromX, action.fromY)
        next.set(action.fromX, action.fromY, HexdameState.EMPTY)
        next.set(action.toX, action.toY, piece)

        val captured = findCapturedPiece(next, action)
        if (captured != null) {
            next.pendingCaptures.add(HexdameState.captureKey(captured.first, captured.second))
            next.mustContinueFromX = action.toX
            next.mustContinueFromY = action.toY
            if (collectCaptures(next).isNotEmpty()) return next
            clearPendingCaptures(next)
        }

        promoteIfOnLastRank(next, action.toX, action.toY)
        next.mustContinueFromX = -1
        next.mustContinueFromY = -1
        next.agentTurn = nextPlayerTurnSequential(agentTurn, NUMBER_OF_PLAYERS).toByte()
        updateDrawCounters(state, next, isIrreversible = captured != null || !state.isKing(piece))
        return next
    }

    private fun collectMoves(state: HexdameState): Set<HexdameAction> {
        val captures = collectCaptures(state)
        return captures.ifEmpty { collectQuietMoves(state) }
    }

    /** Whether a draw rule ends the game. Never true in the middle of a multi-jump. */
    private fun isDraw(state: HexdameState): Boolean {
        if (state.mustContinueFromX >= 0) return false
        // Too short a history cannot hold a repetition, so skip building the key.
        if (state.positionHistory.size >= REPETITIONS_FOR_DRAW - 1) {
            val key = state.positionKey()
            if (state.positionHistory.count { it == key } >= REPETITIONS_FOR_DRAW - 1) return true
        }
        return state.kingMoveCount >= KING_MOVE_PLIES_FOR_DRAW
    }

    /** Called once per turn, when [previous] was the position at the start of the turn just ended. */
    private fun updateDrawCounters(previous: HexdameState, next: HexdameState, isIrreversible: Boolean) {
        if (isIrreversible) {
            next.positionHistory.clear()
            next.kingMoveCount = 0
        } else {
            next.positionHistory.add(previous.positionKey())
            next.kingMoveCount = previous.kingMoveCount + 1
        }
    }

    private fun collectCaptures(state: HexdameState): Set<HexdameAction> {
        var bestLen = 0
        val best = mutableSetOf<HexdameAction>()
        forEachOwnPiece(state) { x, y, piece ->
            for (jump in generateJumps(state, x, y, piece)) {
                val captured = state.pendingCaptures.toMutableSet()
                captured.add(HexdameState.captureKey(jump.capX, jump.capY))
                val len = 1 + maxCaptureLength(state, jump.toX, jump.toY, piece, captured, x, y)
                if (len > bestLen) {
                    bestLen = len
                    best.clear()
                    best.add(jump.action)
                } else if (len == bestLen) {
                    best.add(jump.action)
                }
            }
        }
        return best
    }

    private fun collectQuietMoves(state: HexdameState): Set<HexdameAction> {
        val result = mutableSetOf<HexdameAction>()
        forEachOwnPiece(state) { x, y, piece ->
            if (state.isKing(piece)) {
                for ((dx, dy) in DIRECTIONS) {
                    var tx = x + dx
                    var ty = y + dy
                    while (state.isOnBoard(tx, ty) && state.get(tx, ty) == HexdameState.EMPTY) {
                        result.add(HexdameAction(x, y, tx, ty))
                        tx += dx
                        ty += dy
                    }
                }
            } else {
                val forward = if (state.isWhitePiece(piece)) WHITE_FORWARD else BLACK_FORWARD
                for ((dx, dy) in forward) {
                    val tx = x + dx
                    val ty = y + dy
                    if (state.isOnBoard(tx, ty) && state.get(tx, ty) == HexdameState.EMPTY) {
                        result.add(HexdameAction(x, y, tx, ty))
                    }
                }
            }
        }
        return result
    }

    private fun maxCaptureLength(
        state: HexdameState,
        x: Int,
        y: Int,
        piece: Byte,
        captured: Set<Int>,
        originX: Int,
        originY: Int
    ): Int {
        var best = 0
        for (jump in generateJumps(state, x, y, piece, captured, originX, originY)) {
            val nextCaptured = captured.toMutableSet()
            nextCaptured.add(HexdameState.captureKey(jump.capX, jump.capY))
            val len = 1 + maxCaptureLength(state, jump.toX, jump.toY, piece, nextCaptured, originX, originY)
            if (len > best) best = len
        }
        return best
    }

    /**
     * Jumps available to [piece] on (x, y). Pieces in [captured] are still on the board, so they
     * block a line, and cannot be jumped again. (originX, originY) is where a sequence being
     * searched began; the piece has left it, so it counts as empty.
     */
    private fun generateJumps(
        state: HexdameState,
        x: Int,
        y: Int,
        piece: Byte,
        captured: Set<Int> = state.pendingCaptures,
        originX: Int = -1,
        originY: Int = -1
    ): List<Jump> {
        val jumps = mutableListOf<Jump>()
        val turn = state.agentTurn.toInt()
        val flies = state.isKing(piece)
        for ((dx, dy) in DIRECTIONS) {
            var cx = x + dx
            var cy = y + dy
            if (flies) {
                while (state.isOnBoard(cx, cy) && isClear(state, cx, cy, originX, originY)) {
                    cx += dx
                    cy += dy
                }
            }
            if (!isOpponent(state, cx, cy, turn)) continue
            if (captured.contains(HexdameState.captureKey(cx, cy))) continue
            var lx = cx + dx
            var ly = cy + dy
            while (state.isOnBoard(lx, ly) && isClear(state, lx, ly, originX, originY)) {
                jumps.add(Jump(x, y, lx, ly, cx, cy))
                if (!flies) break
                lx += dx
                ly += dy
            }
        }
        return jumps
    }

    /** The cell holds no piece, or is where the searched sequence began. */
    private fun isClear(state: HexdameState, x: Int, y: Int, originX: Int, originY: Int): Boolean =
        (x == originX && y == originY) || state.get(x, y) == HexdameState.EMPTY

    private fun forEachOwnPiece(state: HexdameState, body: (x: Int, y: Int, piece: Byte) -> Unit) {
        val turn = state.agentTurn.toInt()
        for (x in 0 until HexdameState.SIZE) {
            for (y in 0 until HexdameState.SIZE) {
                if (!state.isOnBoard(x, y)) continue
                if (state.mustContinueFromX >= 0 && (x != state.mustContinueFromX || y != state.mustContinueFromY)) {
                    continue
                }
                val p = state.get(x, y)
                if (turn == 0 && !state.isWhitePiece(p)) continue
                if (turn == 1 && !state.isBlackPiece(p)) continue
                body(x, y, p)
            }
        }
    }

    private fun isOpponent(state: HexdameState, x: Int, y: Int, turn: Int): Boolean {
        if (!state.isOnBoard(x, y)) return false
        val p = state.get(x, y)
        return if (turn == 0) state.isBlackPiece(p) else state.isWhitePiece(p)
    }

    /** The piece between the action's cells, if any; actions only ever run along one of the six lines. */
    private fun findCapturedPiece(state: HexdameState, action: HexdameAction): Pair<Int, Int>? {
        val dx = Integer.signum(action.toX - action.fromX)
        val dy = Integer.signum(action.toY - action.fromY)
        var x = action.fromX + dx
        var y = action.fromY + dy
        while (x != action.toX || y != action.toY) {
            if (state.get(x, y) != HexdameState.EMPTY) return x to y
            x += dx
            y += dy
        }
        return null
    }

    private fun clearPendingCaptures(state: HexdameState) {
        for (key in state.pendingCaptures) {
            state.set(key / HexdameState.SIZE, key % HexdameState.SIZE, HexdameState.EMPTY)
        }
        state.pendingCaptures.clear()
    }

    private fun promoteIfOnLastRank(state: HexdameState, x: Int, y: Int) {
        val last = HexdameState.SIZE - 1
        val piece = state.get(x, y)
        if (piece == HexdameState.WHITE_MAN && (x == last || y == last)) {
            state.set(x, y, HexdameState.WHITE_KING)
        } else if (piece == HexdameState.BLACK_MAN && (x == 0 || y == 0)) {
            state.set(x, y, HexdameState.BLACK_KING)
        }
    }

    private data class Jump(
        val fromX: Int,
        val fromY: Int,
        val toX: Int,
        val toY: Int,
        val capX: Int,
        val capY: Int
    ) {
        val action: HexdameAction get() = HexdameAction(fromX, fromY, toX, toY)
    }

    companion object {
        private const val NUMBER_OF_PLAYERS = 2
        private const val REPETITIONS_FOR_DRAW = 3
        private const val KING_MOVE_PLIES_FOR_DRAW = 50
        private val WHITE_FORWARD = listOf(1 to 0, 0 to 1, 1 to 1)
        private val BLACK_FORWARD = listOf(-1 to 0, 0 to -1, -1 to -1)
        private val DIRECTIONS = WHITE_FORWARD + BLACK_FORWARD
    }
}
