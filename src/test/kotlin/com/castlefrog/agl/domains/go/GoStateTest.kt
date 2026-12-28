package com.castlefrog.agl.domains.go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GoStateTest {

    @Test
    fun copyEqualsAndIsDistinct() {
        val state = GoState(boardSize = 5)
        state.set(1, 1, GoState.LOCATION_BLACK)
        val copy = state.copy()
        assertEquals(state, copy)
        assertNotSame(state, copy)
        assertNotSame(state.board, copy.board)
        assertNotSame(state.board[0], copy.board[0])
    }

    @Test
    fun copyIsolation() {
        val state = GoState(boardSize = 5)
        val copy = state.copy()
        copy.set(0, 0, GoState.LOCATION_WHITE)
        assertNotEquals(state, copy)
        assertEquals(GoState.LOCATION_EMPTY, state.get(0, 0))
    }

    @Test
    fun toStringEmptyBoard() {
        val state = GoState(boardSize = 2)
        assertEquals(". .\n. .", state.toString())
    }

    @Test
    fun defaultBoardSizeIs19() {
        assertEquals(19, GoState().boardSize)
    }

    @Test
    fun copySharesTheImmutablePositionHistory() {
        val state = GoState(boardSize = 3)
        state.recordCurrentColoring()
        val copy = state.copy()
        assertEquals(state, copy)
        assertSame(state.positionHistory, copy.positionHistory)
        copy.set(0, 0, GoState.LOCATION_BLACK)
        copy.recordCurrentColoring()
        assertEquals(1, state.positionHistory.size)
        assertEquals(2, copy.positionHistory.size)
        assertEquals(GoState.LOCATION_EMPTY, state.positionHistory[0].get(0, 0))
    }

    @Test
    @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN", "UNCHECKED_CAST")
    fun positionHistoryCannotBeChangedThroughTheList() {
        val state = GoState(boardSize = 3)
        state.recordCurrentColoring()
        assertThrows(ClassCastException::class.java) { state.positionHistory as MutableList<GoBoardSnapshot> }
        val fromJava = state.positionHistory as java.util.List<GoBoardSnapshot>
        assertThrows(UnsupportedOperationException::class.java) { fromJava.add(state.boardSnapshot()) }
        assertThrows(UnsupportedOperationException::class.java) { fromJava.clear() }
        assertEquals(1, state.positionHistory.size)
    }

    @Test
    fun constructorCopiesTheGivenHistory() {
        val given = mutableListOf(GoState(boardSize = 3).boardSnapshot())
        val state = GoState(boardSize = 3, positionHistory = given)
        given.clear()
        assertEquals(1, state.positionHistory.size)
    }

    @Test
    fun snapshotIsAValueThatCallersCannotChange() {
        val state = GoState(boardSize = 3)
        state.set(2, 1, GoState.LOCATION_WHITE)
        val snapshot = state.boardSnapshot()
        state.set(2, 1, GoState.LOCATION_BLACK)
        assertEquals(GoState.LOCATION_WHITE, snapshot.get(2, 1))
        val bytes = snapshot.toByteArray()
        assertEquals(GoState.LOCATION_WHITE, bytes[2 * 3 + 1])
        bytes[0] = GoState.LOCATION_BLACK
        assertEquals(GoState.LOCATION_EMPTY, snapshot.get(0, 0))
        assertEquals(snapshot, GoBoardSnapshot.of(snapshot.toByteArray()))
        assertEquals(snapshot.hashCode(), GoBoardSnapshot.of(snapshot.toByteArray()).hashCode())
        assertNotEquals(snapshot, state.boardSnapshot())
    }

    @Test
    fun snapshotRejectsBadCells() {
        assertThrows(IllegalArgumentException::class.java) { GoBoardSnapshot.of(ByteArray(10)) }
        assertThrows(IllegalArgumentException::class.java) { GoBoardSnapshot.of(byteArrayOf(0, 0, 0, 3)) }
    }

    /** States can be built by hand at any size, so snapshots and hashes must not assume 19×19. */
    @Test
    fun snapshotsWorkOnBoardsLargerThanNineteen() {
        val state = GoState(boardSize = 25)
        state.set(24, 24, GoState.LOCATION_BLACK)
        state.set(0, 24, GoState.LOCATION_WHITE)
        val snapshot = state.boardSnapshot()
        assertEquals(25, snapshot.boardSize)
        assertEquals(GoState.LOCATION_BLACK, snapshot.get(24, 24))
        assertEquals(snapshot, GoBoardSnapshot.of(snapshot.toByteArray()))
        state.recordCurrentColoring()
        assertTrue(state.coloringHasOccurred(snapshot))
    }
}
