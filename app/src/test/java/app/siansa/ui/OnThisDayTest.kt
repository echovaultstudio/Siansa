package app.siansa.ui

import app.siansa.data.HomeSection
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.mix.TimeListKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** On this day (the owner, 27 Nov: "similar to how photo apps show photos from the year before"). */
class OnThisDayTest {
    private fun list(kind: TimeListKind, title: String, line: String, songs: Int, month: Int? = null) =
        TimeCardList(kind.id, title, "TAG", line, (1..songs).map { "s$it" }, year = 2025, month = month)

    private val day = list(TimeListKind.DAY, "This day last year", "27 November 2025", 12, 11)
    private val month = list(TimeListKind.YEAR_AGO, "This time last year", "November 2025", 50, 11)
    private val lastMonth = list(TimeListKind.LAST_MONTH, "Last month", "October 2026", 50, 10)
    private val year = list(TimeListKind.LAST_YEAR, "Your 2025", "2025", 50)

    /**
     * The day, this month last year, last month (the owner, 1 Dec: "add a Last Month recap card") and last year, in
     * that order, whatever order the card keeps them in.
     */
    @Test fun itShowsTheFourInItsOrder() {
        val card = TimeCard("2026-11-27", listOf(month, day, lastMonth, year))
        assertEquals(listOf(day, month, lastMonth, year), OnThisDay.lists(card))
        // One missing (a day with nothing played): the others.
        assertEquals(listOf(month, lastMonth, year), OnThisDay.lists(card.copy(lists = listOf(month, lastMonth, year))))
        assertEquals(emptyList<TimeCardList>(), OnThisDay.lists(null))
    }

    @Test fun lastMonthSaysItsMonth() {
        val words = OnThisDay.words(lastMonth, Locale.ENGLISH)
        assertEquals(OnThisDay.Words("Last month", "October 2026", "LAST MONTH"), words)
        // It's no day's card: no ring.
        assertEquals(false, OnThisDay.isNew(lastMonth))
    }

    /** The owner, 1 Dec: "allow users what to show/hide from all on this day options". */
    @Test fun cardsHiddenInTheCogAreLeftOut() {
        val card = TimeCard("2026-11-27", listOf(month, day, lastMonth, year))
        assertEquals(listOf(day, lastMonth), OnThisDay.lists(card, hidden = setOf("year_ago", "last_year")))
        // Read back as saved; a kind it doesn't show is dropped.
        assertEquals(setOf("day", "last_month"), OnThisDay.hidden("day, last_month,two_years,nonsense"))
        assertEquals(emptySet<String>(), OnThisDay.hidden(null))
        // Hidden and shown again; the last card on stays.
        val three = OnThisDay.KINDS.take(3).map { it.id }.toSet()
        assertEquals(three, OnThisDay.withShown(three, OnThisDay.KINDS.last(), shown = false))
        assertEquals(setOf("day"), OnThisDay.withShown(emptySet(), TimeListKind.DAY, shown = false))
        assertEquals(emptySet<String>(), OnThisDay.withShown(setOf("day"), TimeListKind.DAY, shown = true))
        assertEquals(listOf("A year ago today", "This month last year", "Last month", "Last year"), OnThisDay.KINDS.map { OnThisDay.label(it) })
    }

    @Test fun eachCardSaysWhatItIs() {
        assertEquals(OnThisDay.Words("A year ago today", "27 Nov 2025", "1 YEAR AGO TODAY"), OnThisDay.words(day, Locale.UK))
        assertEquals(OnThisDay.Words("November, last year", "50 songs", "1 YEAR AGO"), OnThisDay.words(month, Locale.UK))
        assertEquals(OnThisDay.Words("Your 2025", "50 songs", "LAST YEAR"), OnThisDay.words(year, Locale.UK))
        assertEquals("1 song", OnThisDay.words(list(TimeListKind.LAST_YEAR, "Your 2025", "2025", 1)).line)
    }

    /** The day's card is the one new each morning. */
    @Test fun onlyTheDayIsNew() {
        assertTrue(OnThisDay.isNew(day))
        assertFalse(OnThisDay.isNew(month))
        assertFalse(OnThisDay.isNew(year))
    }

    /** Its own row on Home, after Your listening; its look is its own, and it needs the day's lists made. */
    @Test fun itIsARowOfItsOwn() {
        val order = HomeSection.default
        assertEquals(order.indexOf(HomeSection.TIME_MACHINE) + 1, order.indexOf(HomeSection.ON_THIS_DAY))
        assertFalse(HomeSection.ON_THIS_DAY.lookable)
        assertTrue(HomeSection.ON_THIS_DAY.usesTimeCard)
        assertTrue(HomeSection.TIME_MACHINE.usesTimeCard)
        assertFalse(HomeSection.RADIOS.usesTimeCard)
        // A saved order from before gets it after Your listening.
        val saved = HomeSection.parse("quick,time_machine,radios")
        assertEquals(saved.indexOf(HomeSection.TIME_MACHINE) + 1, saved.indexOf(HomeSection.ON_THIS_DAY))
    }

    /** Its three styles from the mockup (the owner, 27 Nov), Stories as it comes; one unknown is Stories. */
    /** Artists' pictures with the switch on and artists in the library (the owner, 27 Nov), else the covers. */
    @Test fun itPicturesArtistsOrAlbums() {
        val faces = listOf(app.siansa.mix.CardArtist("One", 9, "ar1"), app.siansa.mix.CardArtist("Not in the library", 5), app.siansa.mix.CardArtist("Two", 3, "ar2", coverArt = "ar-2_x"))
        val withBoth = month.copy(covers = listOf("al-1", "al-2"), artists = faces)
        assertEquals(OnThisDay.Pictures(listOf("al-1", "al-2"), round = false), OnThisDay.pictures(withBoth, artists = false))
        assertEquals(OnThisDay.Pictures(listOf("ar-ar1", "ar-2_x"), round = true), OnThisDay.pictures(withBoth, artists = true))
        // A card made before it kept artists shows its covers either way.
        assertEquals(OnThisDay.Pictures(listOf("al-1"), round = false), OnThisDay.pictures(month.copy(covers = listOf("al-1")), artists = true))
    }

    /** Its pictures' layouts (the owner, 27 Nov: "some options"): Collage as it comes. */
    @Test fun itsPicturesAreAPhotoOrACollage() {
        assertEquals(listOf("Photo", "Collage"), MemoryPicture.entries.map { it.label })
        // The five there were for a day: Top one is Photo, the rest a collage; Photo as it comes.
        assertEquals(MemoryPicture.PHOTO, MemoryPicture.of("one"))
        assertEquals(listOf(MemoryPicture.COLLAGE, MemoryPicture.COLLAGE, MemoryPicture.COLLAGE, MemoryPicture.COLLAGE), listOf("collage", "grid", "fan", "own").map { MemoryPicture.of(it) })
        assertEquals(MemoryPicture.PHOTO, MemoryPicture.of(null))
        assertEquals(listOf("Albums", "Artists", "Colour"), MemoryOf.entries.map { it.label })
        // Both, there for an afternoon, is Artists.
        assertEquals(MemoryOf.ARTISTS, MemoryOf.of("both"))
        assertEquals(MemoryOf.ALBUMS, MemoryOf.of("nope"))
    }

    /** It needs Siansa Beats' history or Koito's (the owner, 29 Nov): hidden with Last.fm or the phone's history alone. */
    @Test fun itNeedsSiansaBeatsOrKoito() {
        val card = TimeCard("2026-11-27", listOf(month, day, year))
        assertEquals(emptyList<TimeCardList>(), OnThisDay.lists(card, history = false))
        val none = app.siansa.data.AppSettings()
        assertFalse(OnThisDay.hasHistory(none))
        val lastFm = none.copy(lastFmEnabled = true, lastFmApiKey = "key", lastFmUser = "me")
        assertFalse(OnThisDay.hasHistory(lastFm))
        assertFalse("ListenBrainz itself has no look back", OnThisDay.hasHistory(none.copy(listenBrainzEnabled = true, listenBrainzToken = "t", listenBrainzUrl = "https://api.listenbrainz.org")))
        assertTrue(OnThisDay.hasHistory(none.copy(listenBrainzEnabled = true, listenBrainzToken = "t", listenBrainzUrl = "https://koito.example")))
        assertTrue(OnThisDay.NEEDS.contains("Siansa Beats"))
    }

    /** Albums, artists, or colour alone (the owner, 29 Nov): no pictures then. */
    @Test fun aCardShowsAlbumsArtistsOrColour() {
        val list = month.copy(covers = listOf("al-1", "al-2"), artists = listOf(app.siansa.mix.CardArtist("One", 9, "ar1")))
        assertEquals(OnThisDay.Pictures(listOf("al-1", "al-2"), round = false), OnThisDay.shown(list, MemoryOf.ALBUMS))
        assertEquals(OnThisDay.Pictures(listOf("ar-ar1"), round = true), OnThisDay.shown(list, MemoryOf.ARTISTS))
        assertEquals(OnThisDay.Pictures(emptyList(), round = false), OnThisDay.shown(list, MemoryOf.COLOUR))
    }

    /** By mood (the owner, 29 Nov): the card says the mood its colour is of. */
    @Test fun aCardSaysItsMood() {
        assertEquals("1 YEAR AGO · RELAXED", OnThisDay.withMood("1 YEAR AGO", "Relaxed"))
        assertEquals("1 YEAR AGO", OnThisDay.withMood("1 YEAR AGO", null))
        assertEquals("RELAXED · 1 YEAR AGO", OnThisDay.withMood("1 YEAR AGO", "Relaxed", moodFirst = true))
        // The name is the mood whose colour the paint was made from, however bright it was made.
        for (mood in MOODS) {
            val songs = listOf(app.siansa.net.TrackFeatures("s", "a", null, null, null, moods = mapOf(mood.keys.first() to 0.9), genres = emptyMap()))
            assertEquals(mood.label, moodName(moodPaint(songs)!!))
        }
    }


    /** NEW goes once today's card was opened or played (the owner, 27 Nov), and comes back with the next day's card. */
    @Test fun newGoesOnceSeen() {
        assertTrue(OnThisDay.isNew(day))
        assertFalse(OnThisDay.isNew(day, seen = true))
        assertFalse(OnThisDay.isNew(month))
        assertTrue(OnThisDay.seen("2026-11-27", "2026-11-27"))
        assertFalse(OnThisDay.seen("2026-11-26", "2026-11-27"))
        assertFalse(OnThisDay.seen("", "2026-11-27"))
        assertFalse(OnThisDay.seen("", null))
    }

    @Test fun itHasThreeStyles() {
        assertEquals(listOf("Stories", "Spotlight", "Wide"), MemoryStyle.entries.map { it.label })
        assertEquals(MemoryStyle.STORIES, MemoryStyle.of(null))
        assertEquals(MemoryStyle.STORIES, MemoryStyle.of("nope"))
        assertEquals(MemoryStyle.SPOTLIGHT, MemoryStyle.of("spotlight"))
        // Prints, which Spotlight took the place of, is Spotlight.
        assertEquals(MemoryStyle.SPOTLIGHT, MemoryStyle.of("prints"))
        assertEquals(MemoryStyle.WIDE, MemoryStyle.of("wide"))
    }

    /** Spotlight (the owner, 27 Nov): the date huge behind, NEW while new, and who's on it under the title. */
    @Test fun spotlightSaysWhatAndWho() {
        assertEquals("27", OnThisDay.backdrop(day.copy(tag = "27 NOV")))
        assertEquals("NOV", OnThisDay.backdrop(month.copy(tag = "NOV 2025")))
        assertEquals("2025", OnThisDay.backdrop(year.copy(tag = "2025")))
        assertEquals("NEW · 27 NOV 2025", OnThisDay.spotlightKicker(day, locale = Locale.ENGLISH))
        assertEquals("1 YEAR AGO TODAY", OnThisDay.spotlightKicker(day, seen = true, locale = Locale.ENGLISH))
        assertEquals("1 YEAR AGO", OnThisDay.spotlightKicker(month, locale = Locale.ENGLISH))
        fun with(vararg names: String) = month.copy(artists = names.map { app.siansa.mix.CardArtist(it, 1) })
        assertEquals("50 songs", OnThisDay.spotlightLine(month, Locale.ENGLISH))
        assertEquals("12 songs", OnThisDay.spotlightLine(day, Locale.ENGLISH))
        assertEquals("Deftones", OnThisDay.spotlightLine(with("Deftones"), Locale.ENGLISH))
        assertEquals("Deftones and Moderat", OnThisDay.spotlightLine(with("Deftones", "Moderat"), Locale.ENGLISH))
        assertEquals("Deftones, Moderat and 2 more", OnThisDay.spotlightLine(with("Deftones", "Moderat", "Bicep", "Burial"), Locale.ENGLISH))
    }
}
