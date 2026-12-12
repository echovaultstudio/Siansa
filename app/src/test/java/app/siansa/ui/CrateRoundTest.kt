package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The carousel goes round (issue #1593; the owner, 7 Dec: "infinite scroll, so it scrolls all the way to the end then
 * right back to the start").
 */
class CrateRoundTest {
    @Test fun afterTheLastSleeveComesTheFirstEitherWay() {
        val count = 5
        val start = crateStart(count, 1)
        assertEquals(1, crateRecord(start, count))  // it opens on the second, one on each side, as before
        assertEquals(listOf(1, 2, 3, 4, 0, 1, 2), (0..6).map { crateRecord(start + it, count) })
        assertEquals(listOf(1, 0, 4, 3, 2, 1), (0..5).map { crateRecord(start - it, count) })
    }

    @Test fun thereIsAsFarToGoEitherWay() {
        val count = 12
        val start = crateStart(count, 1)
        // Two hundred times round each way: neither end is reached by flicking.
        assertEquals(cratePages(count) / 2 + 1, start)
        assertEquals(count * CRATE_ROUNDS, cratePages(count))
        assertEquals(0, crateRecord(0, count))
        assertEquals(count - 1, crateRecord(cratePages(count) - 1, count))
    }

    @Test fun oneOrTwoSleevesDontComeRound() {
        // The same sleeve would show on both sides of itself.
        for (count in 1..2) {
            assertEquals(count, cratePages(count))
            assertEquals(0, crateStart(count, 0))
            assertEquals(count - 1, crateRecord(count - 1, count))
        }
        assertEquals(0, crateRecord(3, 0))
    }
}
