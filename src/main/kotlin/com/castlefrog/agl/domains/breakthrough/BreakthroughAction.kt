package com.castlefrog.agl.domains.breakthrough

import com.castlefrog.agl.Action

/**
 * A Breakthrough move: one piece one square forward, from (fromX, fromY) to (toX, toY).
 * Coordinates are 0-based files (x, a to h) and ranks (y, 1 to 8); white's home rank is y = 0.
 *
 * @param capture whether the move takes the opposing piece on the target square. Only a
 *        diagonal move can capture. A diagonal move to the same square with the other flag is
 *        a different action, and only one of the two is legal in a given position.
 */
data class BreakthroughAction(
    val fromX: Int,
    val fromY: Int,
    val toX: Int,
    val toY: Int,
    val capture: Boolean = false
) : Action {

    /** Algebraic notation: `b2-b3` for a move, `b2xc3` for a capture. */
    override fun toString(): String =
        "${BreakthroughState.squareName(fromX, fromY)}${if (capture) 'x' else '-'}" +
            BreakthroughState.squareName(toX, toY)
}
