package com.castlefrog.agl.domains.go

import com.castlefrog.agl.Action

/**
 * A stone placement on the board, or a pass.
 *
 * [toString] uses GTP coordinates: a column letter from `A`, skipping `I`, then the
 * row counted from 1 at the bottom, the row [GoState.toString] prints last; so
 * `place(0, 0)` is `A1` and `place(8, 18)` is `J19`. A pass is `pass`. Coordinates
 * that are not on any board, such as those of a default `GoAction()`, print as
 * `(x,y)`.
 *
 * @param x column in `0 until boardSize` (ignored when [isPass] is true)
 * @param y row in `0 until boardSize` (ignored when [isPass] is true)
 * @param isPass when true, the player passes
 */
data class GoAction(
    val x: Int = -1,
    val y: Int = -1,
    val isPass: Boolean = false
) : Action {

    override fun toString(): String {
        return when {
            isPass -> "pass"
            x in 0 until GTP_COLUMNS.length && y >= 0 -> "${GTP_COLUMNS[x]}${y + 1}"
            else -> "($x,$y)"
        }
    }

    companion object {
        private val PASS = GoAction(isPass = true)

        /** GTP column letters: `I` is skipped so it is not mistaken for `J` or `1`. */
        private const val GTP_COLUMNS = "ABCDEFGHJKLMNOPQRSTUVWXYZ"

        fun pass(): GoAction = PASS

        fun place(x: Int, y: Int): GoAction = GoAction(x, y, isPass = false)
    }
}
