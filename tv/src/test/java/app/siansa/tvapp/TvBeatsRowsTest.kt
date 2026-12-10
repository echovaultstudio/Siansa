package app.siansa.tvapp

import app.siansa.data.AppSettings
import app.siansa.data.HomeSection
import app.siansa.net.BeatsMixes
import app.siansa.data.Carousel
import app.siansa.data.CarouselMix
import app.siansa.data.Mix
import app.siansa.mix.MixGenerator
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
        assertEquals(RowSource.PHONE, rowSource(beats = false, HomeSection.MADE_FOR_YOU))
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

    @Test fun moreOfYouHasThePhonesMixesItCanMake() {
        assertEquals(listOf(MixGenerator.Personal.REPEAT, MixGenerator.Personal.DISCOVER, MixGenerator.Personal.SMOOTH), personalKinds(HomeSection.MORE_OF_YOU, soundReady = true, smoothOn = true))
        assertFalse(MixGenerator.Personal.SMOOTH in personalKinds(HomeSection.MORE_OF_YOU, soundReady = true, smoothOn = false))
        assertEquals(emptyList<MixGenerator.Personal>(), personalKinds(HomeSection.ADDED, soundReady = true, smoothOn = true))
    }

    private fun carousel(n: Int) = Carousel("c", "Evening", 18, 23, (1..n).map { CarouselMix("Mix $it", "sound $it") })

    @Test fun aCarouselWithTooFewMixesHasNoTiles() {
        assertEquals(emptyList<TvItem>(), carouselItems(carousel(Carousel.MIN - 1), emptyList(), "2026-12-10"))
    }

    @Test fun aCarouselMixMadeTodayIsPlayedAndTheRestAreMade() {
        val c = carousel(Carousel.MIN)
        val made = Mix("2026-12-10-${c.selectorFor(0).id}", c.selectorFor(0).id, "2026-12-10", "Mix 1", "", "", emptyList(), 0L, false)
        val yesterday = made.copy(id = "2026-12-09-${c.selectorFor(1).id}")
        val items = carouselItems(c, listOf(made, yesterday), "2026-12-10")
        assertEquals(Carousel.MIN, items.size)
        assertEquals(TvItem.OfMix(made), items[0])
        assertTrue(items.drop(1).all { it is TvItem.MakeVibe })
    }

    @Test fun theTvHasTheBeatsRows() {
        assertTrue(TV_SECTIONS.containsAll(listOf(HomeSection.CAROUSEL, HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU) + HomeSection.SHOWN))
    }
}
