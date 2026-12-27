package com.castlefrog.agl.domains.amazons

import com.castlefrog.agl.Action

/**
 * A whole Amazons turn: the amazon on (fromX, fromY) moves to (toX, toY), then shoots an
 * arrow from there onto (arrowX, arrowY).
 *
 * Coordinates are 0-based: x is the file (a to j) and y the rank (1 to 10), so (0, 0) is a1,
 * in white's left corner.
 */
data class AmazonsAction(
    val fromX: Int,
    val fromY: Int,
    val toX: Int,
    val toY: Int,
    val arrowX: Int,
    val arrowY: Int
) : Action {

    /** The usual notation, move then arrow, such as `d1-d7/g7`. */
    override fun toString(): String =
        "${AmazonsState.squareName(fromX, fromY)}-${AmazonsState.squareName(toX, toY)}/" +
            AmazonsState.squareName(arrowX, arrowY)
}
