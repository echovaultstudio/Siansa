package app.siansa.tvapp

import app.siansa.data.HomeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Books and podcasts on the TV (issue #895). */
class TvBooksTest {
    @Test fun theNowPlayingChipOpensTheBookPlayerWhileABookIsOn() {
        assertTrue(opensBookPlayer(bookLoaded = true, bookPlaying = true, musicPlaying = false))
        // A book paused and no music: still the book.
        assertTrue(opensBookPlayer(bookLoaded = true, bookPlaying = false, musicPlaying = false))
        // Music playing over a paused book: the music.
        assertFalse(opensBookPlayer(bookLoaded = true, bookPlaying = false, musicPlaying = true))
        assertFalse(opensBookPlayer(bookLoaded = false, bookPlaying = false, musicPlaying = false))
    }

    @Test fun windingStaysInsideTheBook() {
        assertEquals(70.0, bookWind(60.0, 10_000, 3_600), 0.001)
        assertEquals(0.0, bookWind(5.0, -30_000, 3_600), 0.001)
        assertEquals(3_599.0, bookWind(3_590.0, 60_000, 3_600), 0.001)
    }

    @Test fun theGuideSaysTheSkips() {
        val guide = bookGuide(10, 30)
        assertTrue("10 s back" in guide && "30 s forward" in guide)
    }

    @Test fun theTvHasTheBookRows() {
        assertTrue(TV_SECTIONS.containsAll(listOf(HomeSection.BOOKS, HomeSection.PODCASTS)))
    }
}
