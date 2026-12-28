package com.castlefrog.agl.domains.hex

import com.castlefrog.agl.Action

/**
 * A stone placed at column [x] and row [y], both 0-based; row 0 is the bottom row
 * [HexState.toString] prints.
 *
 * [toString] gives the column as letters, `A` for 0 to `Z` for 25, then `AA`, `AB`
 * and so on, followed by the row counted from 1 at the bottom: `HexAction(0, 0)`
 * is `A1`, `HexAction(10, 10)` is `K11` and `HexAction(26, 0)` is `AA1`.
 */
data class HexAction(val x: Byte, val y: Byte) : Action {

    override fun toString(): String = columnName(x.toInt()) + (y + 1)

    companion object {
        private const val LETTERS = 26

        private fun columnName(x: Int): String {
            val name = StringBuilder()
            var n = x + 1
            while (n > 0) {
                n -= 1
                name.append('A' + n % LETTERS)
                n /= LETTERS
            }
            return name.reverse().toString()
        }

        fun generateActions(size: Int): Array<Array<HexAction>> {
            return Array(size) { i ->
                Array(size) { j ->
                    HexAction(i.toByte(), j.toByte())
                }
            }
        }
    }
}
