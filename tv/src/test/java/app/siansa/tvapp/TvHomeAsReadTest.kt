package app.siansa.tvapp

import org.junit.Assert.assertEquals
import org.junit.Test

/** Home shows each row once it's read, in Home's order (issue #1666), instead of waiting for the slowest one. */
class TvHomeAsReadTest {
    private fun row(title: String, items: Int = 1) = TvRow(title, (1..items).map { TvItem.OfGenre(app.siansa.data.Genre("$title $it", it)) })

    @Test fun aRowReadBeforeTheOnesAboveItShowsInItsOwnPlace() {
        val shortcuts = row("Shortcuts")
        val rediscover = row("Rediscover")
        val genres = row("Your genres")
        // Rediscover is slow: Shortcuts and Your genres show without it, in Home's order.
        assertEquals(listOf(shortcuts, genres), readSoFar(listOf(listOf(shortcuts), null, listOf(genres))))
        assertEquals(listOf(shortcuts, rediscover, genres), readSoFar(listOf(listOf(shortcuts), listOf(rediscover), listOf(genres))))
    }

    @Test fun nothingReadYetIsNothingShown() {
        assertEquals(emptyList<TvRow>(), readSoFar(listOf(null, null)))
    }

    @Test fun anEmptyRowOrAFailedOneIsLeftOut() {
        val shortcuts = row("Shortcuts")
        assertEquals(listOf(shortcuts), readSoFar(listOf(listOf(shortcuts), listOf(row("Playlists", items = 0)), emptyList())))
    }

    @Test fun aSectionOfSeveralRowsKeepsThemTogether() {
        val kids = row("Made for Kids")
        val max = row("Made for Max")
        assertEquals(listOf(kids, max), readSoFar(listOf(null, listOf(kids, max))))
    }

    @Test fun openedWithNothingShownEachRowShowsAsItsRead() {
        val shortcuts = row("Shortcuts")
        val genres = row("Your genres")
        assertEquals(null, rowsWhileReading(opening = true, current = null, soFar = emptyList()))
        assertEquals(listOf(shortcuts), rowsWhileReading(opening = true, current = null, soFar = listOf(shortcuts)))
        assertEquals(listOf(shortcuts, genres), rowsWhileReading(opening = true, current = listOf(shortcuts), soFar = listOf(shortcuts, genres)))
    }

    @Test fun readAgainTheRowsShownStayUntilAllAreRead() {
        val shown = listOf(row("Shortcuts"), row("Rediscover"), row("Your genres"))
        // Only Shortcuts read again so far: Rediscover and Your genres don't blink out.
        assertEquals(shown, rowsWhileReading(opening = false, current = shown, soFar = listOf(row("Shortcuts"))))
        assertEquals(shown, rowsWhileReading(opening = false, current = shown, soFar = emptyList()))
    }

    @Test fun aRowThatFailsDoesntTakeAwayTheOnesAlreadyShownWhileOpening() {
        val shortcuts = row("Shortcuts")
        // A later read with nothing new (a row failed) keeps what's shown.
        assertEquals(listOf(shortcuts), rowsWhileReading(opening = true, current = listOf(shortcuts), soFar = listOf(shortcuts)))
    }
}
