package com.castlefrog.agl

import java.util.Collections

/**
 * Keeps track of state transition history.
 *
 * ## Actions
 * Each node stores actions in the same shape as [Simulator.stateTransition]:
 * a [List] of length equal to the number of players (or empty for the root),
 * with `null` meaning that player took no action.
 */
class History<A : Action> {
    private val nodeList: MutableList<Node<A>> = mutableListOf()

    /**
     * Read-only view of history nodes in chronological order (root first). It
     * cannot be cast back to a mutable list, and it reflects later [add] calls.
     */
    val nodes: List<Node<A>> = Collections.unmodifiableList(nodeList)

    /**
     * One step in the trajectory: the state after applying [actions], or the
     * root state when [actions] is empty.
     *
     * @param actions actions taken by each player to reach this state from the
     *        previous node; empty for the root
     */
    data class Node<out A>(val actions: List<A?>)

    /**
     * Appends a defensive copy of [actions].
     *
     * @param actions actions taken by each player to reach this state from the
     *        previous node
     */
    fun add(actions: List<A?>) {
        nodeList.add(Node(actions.toList()))
    }
}
