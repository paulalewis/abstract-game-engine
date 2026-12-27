package com.castlefrog.agl.domains.linesofaction

import com.castlefrog.agl.Action

/**
 * A move of one piece from (fromX, fromY) to (toX, toY), or a pass.
 *
 * Coordinates are 0-based: x is the file (a to h) and y the rank (1 to 8), so (0, 0) is a1.
 * [isCapture] is true when the move lands on an opposing piece. It is part of the action so
 * that [toString] can write the move in algebraic notation; a move whose flag does not match
 * the board is illegal.
 *
 * A pass is legal only when the player to move has no move; see [LinesOfActionSimulator].
 */
data class LinesOfActionAction(
    val fromX: Int = -1,
    val fromY: Int = -1,
    val toX: Int = -1,
    val toY: Int = -1,
    val isCapture: Boolean = false,
    val isPass: Boolean = false
) : Action {

    /** `b1-b3` for a move, `b1xd3` for a capture, `pass` for a pass. */
    override fun toString(): String = if (isPass) {
        "pass"
    } else {
        LinesOfActionState.squareName(fromX, fromY) + (if (isCapture) "x" else "-") +
            LinesOfActionState.squareName(toX, toY)
    }

    companion object {
        private val PASS = LinesOfActionAction(isPass = true)

        fun pass(): LinesOfActionAction = PASS

        fun move(fromX: Int, fromY: Int, toX: Int, toY: Int, isCapture: Boolean = false): LinesOfActionAction =
            LinesOfActionAction(fromX, fromY, toX, toY, isCapture)
    }
}
