package com.castlefrog.agl.domains.xiangqi

import com.castlefrog.agl.Action

/**
 * A Xiangqi move from (fromX, fromY) to (toX, toY). Coordinates are as in [XiangqiState]:
 * x is the file, a = 0 on Red's left, and y the rank counted from Red's side, 0 to 9.
 */
data class XiangqiAction(
    val fromX: Int,
    val fromY: Int,
    val toX: Int,
    val toY: Int
) : Action {

    /** ICCS coordinates, as UCCI engines use: `h2e2` is the central cannon opening. */
    override fun toString(): String = "${'a' + fromX}$fromY${'a' + toX}$toY"
}
