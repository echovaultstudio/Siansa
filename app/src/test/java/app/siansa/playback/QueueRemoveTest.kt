package app.siansa.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What "Remove songs up to here" on a queue row takes out of the queue. */
class QueueRemoveTest {
    @Test fun everythingBeforeTheRow() {
        // Row 4 of 10 (index 3): the three songs before it go, and it becomes the first.
        assertEquals(0..2, queueRemoveUpTo(3, 10))
    }

    @Test fun theLastRowKeepsOnlyItself() {
        assertEquals(0..8, queueRemoveUpTo(9, 10))
    }

    @Test fun nothingBeforeTheFirstRow() {
        assertTrue(queueRemoveUpTo(0, 10).isEmpty())
    }

    @Test fun rowOutsideTheQueue() {
        assertTrue(queueRemoveUpTo(10, 10).isEmpty())
        assertTrue(queueRemoveUpTo(-1, 10).isEmpty())
        assertTrue(queueRemoveUpTo(2, 0).isEmpty())
    }

    // Swipe right in the queue (issue #915): the song plays straight after the one playing.
    @Test fun aLaterSongMovesToRightAfterTheOnePlaying() {
        assertEquals(3, queuePlayNextIndex(index = 7, current = 2, count = 10))
    }

    @Test fun anEarlierSongLandsWhereThePlayingSongWas() {
        // Taken out from before it, the song playing moves up one: at 4 it's straight after it.
        assertEquals(4, queuePlayNextIndex(index = 1, current = 4, count = 10))
    }

    @Test fun nothingMovesForThePlayingOrNextSongOrOutsideTheQueue() {
        assertNull(queuePlayNextIndex(index = 2, current = 2, count = 10))
        assertNull(queuePlayNextIndex(index = 3, current = 2, count = 10))
        assertNull(queuePlayNextIndex(index = 10, current = 2, count = 10))
        assertNull(queuePlayNextIndex(index = -1, current = 2, count = 10))
        assertNull(queuePlayNextIndex(index = 1, current = -1, count = 10))
    }

    // Several ticked songs (issue #2083).
    @Test fun tickedSongsGoAsRangesFromTheEnd() {
        assertEquals(listOf(7..7, 2..4), queueRemoveRanges(listOf(3, 2, 7, 4, 3, 12, -1), 10))
        assertEquals(listOf(0..4), queueRemoveRanges((0..4).toList(), 5))
        assertTrue(queueRemoveRanges(emptyList(), 10).isEmpty())
    }

    /** The queue 0, 1, 2… of [count] after [queuePlayNextMoves]. */
    private fun moved(indices: List<Int>, current: Int, count: Int): List<Int> {
        val queue = (0 until count).toMutableList()
        queuePlayNextMoves(indices, current, count).forEach { (from, n, to) ->
            // As the player moves a range: out first, then in at its new place.
            val run = List(n) { queue.removeAt(from) }
            queue.addAll(to, run)
        }
        return queue
    }

    @Test fun tickedSongsPlayNextInTheirOrder() {
        assertEquals(listOf(0, 1, 4, 6, 2, 3, 5, 7), moved(listOf(6, 4), current = 1, count = 8))
        // From before and after the one playing.
        assertEquals(listOf(1, 3, 0, 2, 5, 4), moved(listOf(0, 2, 5), current = 3, count = 6))
        // Several runs on both sides of it.
        assertEquals(listOf(2, 5, 0, 1, 3, 4, 7, 8, 6, 9), moved(listOf(0, 1, 3, 4, 7, 8), current = 5, count = 10))
        assertEquals("Neighbours go together", listOf(QueueMove(5, 40, 2)), queuePlayNextMoves((5 until 45).toList(), 1, 50))
        // The one playing stays, and those already next aren't moved.
        assertEquals(listOf(0, 1, 2, 3), moved(listOf(1, 2, 3), current = 1, count = 4))
        assertTrue(queuePlayNextMoves(listOf(1, 2, 3), 1, 4).isEmpty())
        assertTrue(queuePlayNextMoves(listOf(1), -1, 0).isEmpty())
    }
}
