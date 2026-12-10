package app.siansa.tvapp

import app.siansa.data.AppSettings
import app.siansa.data.HomeSection
import app.siansa.net.BeatsMixes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siansa Beats' rows on the TV's Home (issue #895): For now, Made for you, More of you, and a shown user's. */
class TvBeatsRowsTest {
    private fun mix(id: String) = BeatsMixes.BeatsMix(id, "Late light", "why", false, listOf("ambient"), emptyList(), null, listOf("s1"), 1, about = "Slow and warm")
    private val song = app.siansa.data.Song(id = "s1", title = "One")

    @Test fun aShownUsersRowKeepsTheirNameAndIsARowOfItsOwn() {
        val kids = TvRow("Made for Kids", listOf(TvItem.OfBeatsMix(mix("a"), listOf(song), 3, "Kids")))
        val max = TvRow("Made for Max", listOf(TvItem.OfBeatsMix(mix("a"), listOf(song), 3, "Max")))
        val k = arranged(kids, HomeSection.SHOWN_MADE, AppSettings())
        val m = arranged(max, HomeSection.SHOWN_MADE, AppSettings())
        assertEquals("Made for Kids", k.title)
        assertNotEquals(k.key, m.key)
        // Every other row has the phone's name, whatever it was read under.
        assertEquals("For now", arranged(TvRow("now", emptyList()), HomeSection.CAROUSEL, AppSettings()).title)
        assertEquals("More of you", arranged(TvRow("more", emptyList()), HomeSection.MORE_OF_YOU, AppSettings()).title)
    }

    @Test fun theSameMixOfTwoUsersAreTwoCards() {
        assertNotEquals(TvItem.OfBeatsMix(mix("a"), listOf(song), 3, "Kids").key, TvItem.OfBeatsMix(mix("a"), listOf(song), 3).key)
    }

    @Test fun theTvHasTheBeatsRows() {
        assertTrue(TV_SECTIONS.containsAll(listOf(HomeSection.CAROUSEL, HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU) + HomeSection.SHOWN))
    }
}
