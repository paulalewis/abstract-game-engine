package com.castlefrog.agl

/**
 * Thrown by [Simulator.stateTransition] when the actions list is invalid for the
 * given state: too short to hold an entry for the player to move, null for the
 * player to move, or an action that is not legal. Only the entry for the player
 * to move is checked; extra entries are ignored.
 *
 * Callers implementing generic agent/simulator loops can catch this type alone
 * for “illegal transition” errors across all domains.
 */
class IllegalActionException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)
