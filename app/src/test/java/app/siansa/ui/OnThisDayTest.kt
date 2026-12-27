package app.siansa.ui

import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.PictureStyle
import app.siansa.mix.CardArtist
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.mix.TimeListKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** On this day. */
class OnThisDayTest {
    private fun list(kind: TimeListKind, title: String, line: String, songs: Int, month: Int? = null) =
        TimeCardList(kind.id, title, "TAG", line, (1..songs).map { "s$it" }, year = 2025, month = month)

    private val day = list(TimeListKind.DAY, "This day last year", "27 November 2025", 12, 11)
    private val month = list(TimeListKind.YEAR_AGO, "This time last year", "November 2025", 50, 11)
    private val lastMonth = list(TimeListKind.LAST_MONTH, "Last month", "October 2026", 50, 10)
    private val year = list(TimeListKind.LAST_YEAR, "Your 2025", "2025", 50)

    /**
     * The day, this month last year, last month and last year, in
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
        assertEquals(OnThisDay.Words("Last month", "Oct 2026", "LAST MONTH"), words)
        // It's no day's card: no ring.
        assertEquals(false, OnThisDay.isNew(lastMonth))
    }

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

    /** Its own row on Home, after Your listening, that comes as Stories; it needs the day's lists made. */
    @Test fun itIsARowOfItsOwn() {
        val order = HomeSection.default
        assertEquals(order.indexOf(HomeSection.TIME_MACHINE) + 1, order.indexOf(HomeSection.ON_THIS_DAY))
        assertTrue(HomeSection.ON_THIS_DAY.lookable)
        assertEquals(HomeLook.STORIES, HomeLook.default(HomeSection.ON_THIS_DAY))
        assertTrue(HomeSection.ON_THIS_DAY.usesTimeCard)
        assertTrue(HomeSection.TIME_MACHINE.usesTimeCard)
        assertFalse(HomeSection.RADIOS.usesTimeCard)
        // A saved order from before gets it after Your listening.
        val saved = HomeSection.parse("quick,time_machine,radios")
        assertEquals(saved.indexOf(HomeSection.TIME_MACHINE) + 1, saved.indexOf(HomeSection.ON_THIS_DAY))
    }

    private fun item(list: TimeCardList, pictures: PictureStyle = PictureStyle.AUTO, seen: Boolean = false, open: () -> Unit = {}, play: () -> Unit = {}) =
        OnThisDay.item(list, pictures, seen, open, play, Locale.ENGLISH)

    /** Its covers, its most played artist, or its colour alone, as its row's Pictures say. */
    @Test fun aCardPicturesItsCoversItsArtistOrNothing() {
        val list = month.copy(covers = listOf("al-1", "al-2"), artists = listOf(CardArtist("Not in the library", 9), CardArtist("Two", 5, "ar2", coverArt = "ar-2_x"), CardArtist("Three", 3, "ar3")))
        for (covers in listOf(PictureStyle.AUTO, PictureStyle.MOSAIC, PictureStyle.COVER)) {
            assertEquals("$covers", Triple(listOf<String?>("al-1", "al-2"), "al-1", false), item(list, covers).let { Triple(it.mosaic, it.coverArt, it.round) })
        }
        // The first one in the library, round, with no covers beside it.
        assertEquals(Triple(emptyList<String?>(), "ar-2_x", true), item(list, PictureStyle.ARTISTS).let { Triple(it.mosaic, it.coverArt, it.round) })
        assertEquals("ar-ar1", OnThisDay.face(month.copy(artists = listOf(CardArtist("One", 9, "ar1")))))
        // A card made before it kept artists shows its covers.
        assertEquals("al-1", item(month.copy(covers = listOf("al-1")), PictureStyle.ARTISTS).coverArt)
        assertEquals(Triple(emptyList<String?>(), null, false), item(list, PictureStyle.PLAIN).let { Triple(it.mosaic, it.coverArt, it.round) })
    }

    /** One Siansa Beats made has the cover it drew, whatever the row shows of it, and its own page the picture its card has. */
    @Test fun aListFromSiansaBeatsHasItsCover() {
        val drawn = "beats-cover:api/mixes/cover/2026-11-27-memory-year_ago?user=max&colour=none#named"
        val list = month.copy(covers = listOf("al-1", "al-2", "al-3", "al-4", "al-5"), cover = drawn)
        assertEquals(drawn to "al-1", item(list, PictureStyle.BEATS).let { it.own to it.coverArt })
        assertEquals(null, item(month).own)
        assertTrue(OnThisDay.byBeats(listOf(month, list)))
        assertFalse(OnThisDay.byBeats(listOf(month, day)))
        // Its pictures fill it, as a daily mix's do: they aren't taken out of it as discs.
        assertFalse(beatsDiscs(drawn))
        for (row in listOf(PictureStyle.AUTO, PictureStyle.BEATS)) assertEquals("$row", listOf(drawn), OnThisDay.pagePictures(list, row))
        for (row in listOf(PictureStyle.MOSAIC, PictureStyle.PLAIN)) assertEquals("$row", listOf("al-1", "al-2", "al-3", "al-4"), OnThisDay.pagePictures(list, row))
        assertEquals(listOf("al-1"), OnThisDay.pagePictures(month.copy(covers = listOf("al-1")), PictureStyle.AUTO))
    }

    /** A row Siansa Beats made shows the covers it drew, but not in place of the artists or the colour alone its row chose. */
    @Test fun siansaBeatsCoversGiveWayToTheRowsOwnPictures() {
        for (style in PictureStyle.entries) assertEquals("$style", style !in PictureStyle.MEMORIES, OnThisDay.drawnByBeats(true, style))
        for (style in PictureStyle.entries) assertFalse("$style", OnThisDay.drawnByBeats(false, style))
    }

    /** What any card type needs of it: its words, its date, its songs, and what a tap and a hold do. */
    @Test fun aCardIsAThingLikeAnyOtherRows() {
        val did = mutableListOf<String>()
        val card = item(day.copy(tag = "27 NOV", artists = listOf("Deftones", "Moderat", "Bicep").map { CardArtist(it, 1) }), open = { did += "open" }, play = { did += "play" })
        assertEquals(listOf("A year ago today", "27 Nov 2025", "Deftones, Moderat and 1 more"), listOf(card.title, card.subtitle, card.meta))
        assertEquals("1 YEAR AGO TODAY" to "27 NOV", card.kicker to card.tag)
        assertEquals(day.songIds, card.songIdList)
        assertEquals("timelist/day", card.page)
        assertTrue(card.fresh)
        card.open(); card.play!!()
        assertEquals(listOf("open", "play"), did)
        // Only the day's is new, until it's opened or played.
        assertFalse(item(day, seen = true).fresh)
        assertFalse(item(month).fresh)
    }

    /** It needs Siansa Beats' history or Koito's: hidden with Last.fm or the phone's history alone. */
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

    /** NEW goes once today's card was opened or played, and comes back with the next day's card. */
    @Test fun newGoesOnceSeen() {
        assertTrue(OnThisDay.isNew(day))
        assertFalse(OnThisDay.isNew(day, seen = true))
        assertFalse(OnThisDay.isNew(month))
        assertTrue(OnThisDay.seen("2026-11-27", "2026-11-27"))
        assertFalse(OnThisDay.seen("2026-11-26", "2026-11-27"))
        assertFalse(OnThisDay.seen("", "2026-11-27"))
        assertFalse(OnThisDay.seen("", null))
    }

    @Test fun aCardSaysWhoIsOnIt() {
        fun with(vararg names: String) = OnThisDay.who(month.copy(artists = names.map { CardArtist(it, 1) }))
        assertEquals("", with())
        assertEquals("Deftones", with("Deftones"))
        assertEquals("Deftones and Moderat", with("Deftones", "Moderat"))
        assertEquals("Deftones, Moderat and 2 more", with("Deftones", "Moderat", "Bicep", "Burial"))
    }
}
