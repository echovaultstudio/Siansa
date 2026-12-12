package app.siansa.tvapp

import app.siansa.data.AppSettings
import app.siansa.data.HomeSection
import app.siansa.net.BeatsMixes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun theSameMixOfTwoUsersHasTwoKeys() {
        // Rows and focus go by key, so the same mix in your row and a shown user's are two cards, not one.
        assertNotEquals(TvItem.OfBeatsMix(mix("a"), listOf(song), 3, "Kids").key, TvItem.OfBeatsMix(mix("a"), listOf(song), 3).key)
    }

    @Test fun beatsMakesTheRowsThatHaveAShelfAndShownUsersOnlyWithIt() {
        assertEquals(RowSource.BEATS, rowSource(beats = true, HomeSection.MADE_FOR_YOU))
        assertEquals(RowSource.BEATS, rowSource(beats = true, HomeSection.CAROUSEL))
        // Without Siansa Beats, no mixes of the phone's own on the TV (issue #1670).
        assertEquals(RowSource.NONE, rowSource(beats = false, HomeSection.MADE_FOR_YOU))
        assertEquals(RowSource.NONE, rowSource(beats = false, HomeSection.MORE_OF_YOU))
        assertEquals(RowSource.NONE, rowSource(beats = false, HomeSection.CAROUSEL))
        // A row with no Siansa Beats shelf stays the phone's either way.
        assertEquals(RowSource.PHONE, rowSource(beats = true, HomeSection.ADDED))
        assertEquals(RowSource.SHOWN_USERS, rowSource(beats = true, HomeSection.SHOWN_MADE))
        assertEquals(RowSource.NONE, rowSource(beats = false, HomeSection.SHOWN_MADE))
    }

    @Test fun twoOtherUsersShownAreTwoRowsInOrderAndYoursIsNotOne() {
        assertEquals(listOf(1, 3), otherShownUsers(setOf(3, 0, 1), active = 0))
        assertEquals(emptyList<Int>(), otherShownUsers(setOf(0), active = 0))
    }

    @Test fun aMixWithNoSongsInTheLibraryIsLeftOut() {
        assertFalse(beatsMixShown(songCount = 0, hasPeople = false, forgottenFound = false, mine = false))
        assertTrue(beatsMixShown(songCount = 2, hasPeople = false, forgottenFound = false, mine = false))
    }

    @Test fun forgottenArtistsFoundInTheLibraryAreLeftOutUnlessArtistRadiosAreYours() {
        assertFalse(beatsMixShown(songCount = 2, hasPeople = true, forgottenFound = true, mine = false))
        assertTrue(beatsMixShown(songCount = 2, hasPeople = true, forgottenFound = true, mine = true))
        // Their artists aren't in the library: it stays, as on the phone.
        assertTrue(beatsMixShown(songCount = 2, hasPeople = true, forgottenFound = false, mine = false))
    }

}
