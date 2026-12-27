package com.castlefrog.agl.domains.grandchess

import com.castlefrog.agl.Action

/**
 * A Grand Chess move from (fromX, fromY) to (toX, toY).
 * Coordinates are 0-based files (x, a to j) and ranks (y, 1 to 10); white's back rank is y = 0.
 *
 * @param promotion the piece type a pawn becomes ([GrandChessState.KNIGHT], [GrandChessState.BISHOP],
 *        [GrandChessState.ROOK], [GrandChessState.QUEEN], [GrandChessState.MARSHAL] or
 *        [GrandChessState.CARDINAL]), always positive whatever the mover's color; 0 for a move that
 *        does not promote, including a pawn that reaches its 8th or 9th rank and stays a pawn.
 */
data class GrandChessAction(
    val fromX: Int,
    val fromY: Int,
    val toX: Int,
    val toY: Int,
    val promotion: Int = 0
) : Action {

    override fun toString(): String {
        val base = "${file(fromX)}${fromY + 1}${file(toX)}${toY + 1}"
        return if (promotion != 0) base + promotionChar(promotion) else base
    }

    companion object {
        private fun file(x: Int): Char = ('a' + x)

        private fun promotionChar(p: Int): Char = when (p) {
            GrandChessState.KNIGHT -> 'n'
            GrandChessState.BISHOP -> 'b'
            GrandChessState.ROOK -> 'r'
            GrandChessState.QUEEN -> 'q'
            GrandChessState.MARSHAL -> 'm'
            GrandChessState.CARDINAL -> 'c'
            else -> '?'
        }
    }
}
