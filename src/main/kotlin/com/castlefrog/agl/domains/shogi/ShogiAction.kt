package com.castlefrog.agl.domains.shogi

import com.castlefrog.agl.Action

/**
 * A Shogi move: either a board move from (fromX, fromY) to (toX, toY), promoting if
 * [promote], or a drop of a piece from hand onto (toX, toY). Coordinates are as in
 * [ShogiState]: x is the file minus one, y the rank letter's index (a = 0).
 *
 * Build actions with [move] and [drop]. A drop has [drop] set to the unpromoted piece type
 * ([ShogiState.PAWN] to [ShogiState.ROOK]), `fromX = fromY = -1` and `promote = false`; a
 * board move has `drop = 0`.
 */
data class ShogiAction(
    val fromX: Int,
    val fromY: Int,
    val toX: Int,
    val toY: Int,
    val promote: Boolean = false,
    val drop: Int = 0
) : Action {

    val isDrop: Boolean get() = drop != 0

    /** USI notation: `7g7f`, `8h2b+`, `P*5e`. */
    override fun toString(): String {
        val to = "${toX + 1}${'a' + toY}"
        if (isDrop) return "${ShogiState.pieceLetter(drop)}*$to"
        val base = "${fromX + 1}${'a' + fromY}$to"
        return if (promote) "$base+" else base
    }

    companion object {
        fun move(fromX: Int, fromY: Int, toX: Int, toY: Int, promote: Boolean = false): ShogiAction =
            ShogiAction(fromX, fromY, toX, toY, promote)

        fun drop(type: Int, toX: Int, toY: Int): ShogiAction = ShogiAction(-1, -1, toX, toY, false, type)
    }
}
