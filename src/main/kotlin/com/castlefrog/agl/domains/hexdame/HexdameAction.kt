package com.castlefrog.agl.domains.hexdame

import com.castlefrog.agl.Action

/**
 * A single step or jump from one cell to another. Multi-jumps are played as successive
 * actions while [HexdameState.mustContinueFromX] makes the same piece keep capturing.
 * Kings may slide or jump any distance.
 *
 * Coordinates are 0-based: x is the letter file (a to i) and y the number file (1 to 9),
 * so (0, 0) is a1, white's corner. See [HexdameState] for the board's shape.
 */
data class HexdameAction(
    val fromX: Int,
    val fromY: Int,
    val toX: Int,
    val toY: Int
) : Action {

    /** The two cells in MindSports notation, such as `f4-g5`. */
    override fun toString(): String = "${HexdameState.cellName(fromX, fromY)}-${HexdameState.cellName(toX, toY)}"
}
