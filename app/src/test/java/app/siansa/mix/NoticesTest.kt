package app.siansa.mix

import app.siansa.data.HomeSection
import app.siansa.data.NoticeStore
import app.siansa.ui.noticesLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The chips row at the top of Home (issue #784): which notices show, in what order, and the settings for them. */
class NoticesTest {
    private val sync = Notice(NoticeKind.NEEDS_YOU, "needs:sync", "Library sync failed", "settings/connections")
    private val book = Notices.carryOn("b1", "Dune")
    private val albums = Notices.newAlbums(3, "a9")!!
    private val month = Notices.yourMonth(LocalDate.of(2026, 11, 2))!!
    private val artists = Notices.newArtists(4, LocalDate.of(2026, 11, 2))!!
    private val all = listOf(month, artists, albums, book, sync)

    @Test fun automaticPutsWhatNeedsYouFirstThenWhatYoureInThenWhatsNew() {
        val order = Notices.order(all, NoticePrefs(), emptyMap())
        assertEquals(listOf(sync, book, month, artists, albums), order)
    }

    @Test fun withinATierTheKindsYouTapMostComeFirst() {
        val order = Notices.order(all, NoticePrefs(), mapOf(NoticeKind.NEW_ALBUMS to 5, NoticeKind.NEW_ARTISTS to 2))
        assertEquals(listOf(sync, book, albums, artists, month), order)
    }

    @Test fun tapsDontLiftAKindAboveAHigherTier() {
        val order = Notices.order(all, NoticePrefs(), mapOf(NoticeKind.YOUR_MONTH to 99))
        assertEquals(listOf(sync, book), order.take(2))
    }

    @Test fun pinnedKindsComeFirstInTheOrderPinned() {
        val prefs = NoticePrefs().with(NoticeKind.YOUR_MONTH, NoticeMode.PINNED).with(NoticeKind.NEW_ALBUMS, NoticeMode.PINNED)
        val order = Notices.order(all, prefs, emptyMap())
        assertEquals(listOf(month, albums, sync, book, artists), order)
    }

    @Test fun offKindsAreLeftOut() {
        val prefs = NoticePrefs().with(NoticeKind.CARRY_ON, NoticeMode.OFF)
        val order = Notices.order(all, prefs, emptyMap())
        assertFalse(book in order)
        assertEquals(4, order.size)
    }

    @Test fun atMostFiveShow() {
        val many = all + Notices.carryOn("b2", "Emma")
        assertEquals(Notices.MAX, Notices.order(many, NoticePrefs(), emptyMap()).size)
    }

    @Test fun pinnedNoticesAlwaysShowAndAutomaticOnesFillTheRest() {
        val emma = Notices.carryOn("b2", "Emma")
        val prefs = NoticePrefs().with(NoticeKind.CARRY_ON, NoticeMode.PINNED).with(NoticeKind.NEW_ARTISTS, NoticeMode.PINNED)
        // Two books and the artists are pinned: they take three of the five places; sync and the month fill the rest.
        assertEquals(listOf(book, emma, artists, sync, month), Notices.order(all + emma, prefs, emptyMap()))
        // Pinned ones never get pushed out, even past the cap.
        val books = (1..6).map { Notices.carryOn("b$it", "Book $it") }
        val order = Notices.order(books + sync, NoticePrefs().with(NoticeKind.CARRY_ON, NoticeMode.PINNED), emptyMap())
        assertEquals(books, order)
        assertFalse(sync in order)
    }

    @Test fun nothingToSayShowsNothing() {
        assertTrue(Notices.order(emptyList(), NoticePrefs(), emptyMap()).isEmpty())
    }

    @Test fun modesRoundTripKeepingThePinnedOrder() {
        val prefs = NoticePrefs()
            .with(NoticeKind.NEW_ARTISTS, NoticeMode.PINNED)
            .with(NoticeKind.YOUR_MONTH, NoticeMode.OFF)
            .with(NoticeKind.CARRY_ON, NoticeMode.PINNED)
        assertEquals("artists:pinned,carry_on:pinned,month:off", prefs.format())
        val back = NoticePrefs.parse(prefs.format())
        assertEquals(prefs, back)
        assertEquals(listOf(NoticeKind.NEW_ARTISTS, NoticeKind.CARRY_ON), back.pinned)
    }

    @Test fun backToAutomaticForgetsTheKind() {
        val prefs = NoticePrefs().with(NoticeKind.CARRY_ON, NoticeMode.PINNED).with(NoticeKind.CARRY_ON, NoticeMode.AUTO)
        assertEquals(NoticePrefs(), prefs)
        assertEquals("", prefs.format())
        assertEquals(NoticeMode.AUTO, prefs.modeOf(NoticeKind.CARRY_ON))
    }

    @Test fun unknownSavedPartsAreDropped() {
        assertEquals(NoticePrefs(), NoticePrefs.parse(null))
        assertEquals(NoticePrefs(), NoticePrefs.parse(""))
        val prefs = NoticePrefs.parse("gone:pinned,month:loud,month:off,month:pinned")
        assertEquals(NoticeMode.OFF, prefs.modeOf(NoticeKind.YOUR_MONTH))
        assertTrue(prefs.pinned.isEmpty())
    }

    /** Issue #1945: "Update ready" is gone. What was set for it is dropped, and the other kinds keep theirs. */
    @Test fun whatWasSetForUpdateReadyIsDropped() {
        assertNull(NoticeKind.byId("update"))
        assertEquals("carry_on:pinned,month:off", NoticePrefs.parse("update:pinned,carry_on:pinned,month:off").format())
        assertEquals("liked:PINK", NoticeIconColours.parse("update:QUIET,liked:PINK").format())
        assertEquals(mapOf(NoticeKind.CARRY_ON to 5), NoticeStore.parseTaps("update:3,carry_on:5"))
    }

    @Test fun yourMonthShowsInTheFirstWeekOnly() {
        val notice = Notices.yourMonth(LocalDate.of(2026, 1, 3))
        assertNotNull(notice)
        assertEquals("month:2025-12", notice!!.key)
        assertEquals("report/last-month", notice.route)
        assertNotNull(Notices.yourMonth(LocalDate.of(2026, 3, Notices.MONTH_DAYS)))
        assertNull(Notices.yourMonth(LocalDate.of(2026, 3, Notices.MONTH_DAYS + 1)))
    }

    @Test fun newAlbumsCountsTheLast30Days() {
        val today = LocalDate.of(2026, 11, 1)
        val utc = java.time.ZoneId.of("UTC")
        // The last 30 days (issue #922) are today and the 29 before: 3 October to 1 November count, 2 October doesn't.
        val created = listOf("2026-11-01T08:00:00Z", "2026-10-03T10:00:00.000Z", "2026-10-02T10:00:00Z", null, "junk", "2026-11-05")
        assertEquals(2, Notices.newAlbumCount(created, today, utc))
        // Read on the phone's calendar: 23:30 UTC on 2 October is already the 3rd in Berlin (+2).
        assertEquals(1, Notices.newAlbumCount(listOf("2026-10-02T23:30:00Z"), today, java.time.ZoneId.of("Europe/Berlin")))
        assertEquals(0, Notices.newAlbumCount(listOf("2026-10-02T23:30:00Z"), today, utc))
        assertNull(Notices.newAlbums(0, "a"))
        assertEquals("1 new album", Notices.newAlbums(1, "a")!!.text)
        assertEquals("home/newest", albums.route)
    }

    @Test fun carryOnIsOnlyForBooksPlayedThisWeek() {
        val now = 100L * 24 * 60 * 60 * 1000
        assertTrue(Notices.recentlyPlayed(now - 60_000, now))
        assertFalse(Notices.recentlyPlayed(now - (Notices.CARRY_ON_DAYS + 1L) * 24 * 60 * 60 * 1000, now))
        assertFalse(Notices.recentlyPlayed(0, now))
        assertEquals("book/b1", book.route)
        assertEquals("Carry on: Dune", book.text)
    }

    @Test fun tapsRoundTrip() {
        val taps = mapOf(NoticeKind.YOUR_MONTH to 2, NoticeKind.CARRY_ON to 5)
        assertEquals("carry_on:5,month:2", NoticeStore.formatTaps(taps))
        assertEquals(taps, NoticeStore.parseTaps(NoticeStore.formatTaps(taps)))
        assertEquals(emptyMap<NoticeKind, Int>(), NoticeStore.parseTaps("gone:3,month:x,artists:-1"))
    }

    @Test fun noticesAreAtTheTopOfHomeAndHaveNoLook() {
        assertEquals(HomeSection.NOTICES, HomeSection.default.first())
        assertFalse(HomeSection.NOTICES.lookable)
        // An order saved before notices existed gets them back at the top.
        assertEquals(HomeSection.NOTICES, HomeSection.parse("quick,today").first())
    }

    @Test fun settingsLineSaysWhatsSet() {
        assertEquals("Hidden", noticesLine(false, NoticePrefs()))
        assertEquals("Shown", noticesLine(true, NoticePrefs()))
        val prefs = NoticePrefs().with(NoticeKind.CARRY_ON, NoticeMode.PINNED).with(NoticeKind.YOUR_MONTH, NoticeMode.OFF).with(NoticeKind.NEW_ARTISTS, NoticeMode.OFF)
        assertEquals("Shown · 1 pinned · 2 off", noticesLine(true, prefs))
    }

    @Test fun likedSongsIsOffUntilAdded() {
        // Issue #935: Liked songs is a notice you add yourself.
        assertEquals(NoticeMode.OFF, NoticePrefs().modeOf(NoticeKind.LIKED))
        assertEquals(emptyList<Notice>(), Notices.order(listOf(Notices.liked()), NoticePrefs(), emptyMap()))
        // Added as Automatic, it stays added, saved and read back.
        val auto = NoticePrefs().with(NoticeKind.LIKED, NoticeMode.AUTO)
        assertEquals(NoticeMode.AUTO, auto.modeOf(NoticeKind.LIKED))
        assertEquals("liked:auto", auto.format())
        assertEquals(NoticeMode.AUTO, NoticePrefs.parse(auto.format()).modeOf(NoticeKind.LIKED))
        assertEquals(listOf("liked"), Notices.order(listOf(Notices.liked()), auto, emptyMap()).map { it.route })
        // Turned off again, it's back at its default and nothing is saved for it.
        assertEquals("", auto.with(NoticeKind.LIKED, NoticeMode.OFF).format())
        // Pinned, it comes first.
        val pinned = NoticePrefs().with(NoticeKind.LIKED, NoticeMode.PINNED)
        assertEquals(NoticeKind.LIKED, Notices.order(listOf(sync, Notices.liked()), pinned, emptyMap()).first().kind)
        // It isn't counted as turned off while it's simply not added.
        assertEquals("Shown", noticesLine(true, NoticePrefs()))
    }

    @Test fun aNoticeOfYourOwnSaysHowManyItFoundAndOpensThem() {
        // Issue #1234: a pill from rules on the songs' or albums' details.
        assertEquals(null, Notices.custom("pin-1", "new releases", 0))
        val n = Notices.custom("pin-1", " new releases ", 12)!!
        assertEquals("12 new releases", n.text)
        assertEquals("pinned/pin-1", n.route)
        assertEquals(NoticeKind.CUSTOM, n.kind)
        assertEquals("a new count is a new notice", false, n.key == Notices.custom("pin-1", "new releases", 13)!!.key)
        assertEquals(NoticeMode.AUTO, NoticePrefs().modeOf(NoticeKind.CUSTOM))
        val notice = PinnedCard.new().copy(notice = true, rules = listOf(CardRule(RuleField.ADDED, RuleOp.WITHIN, "30")))
        assertEquals("Give the notice its words, like \"new releases\".", pinnedCardProblem(notice, audioMuseReady = false))
        assertEquals(null, pinnedCardProblem(notice.copy(title = "new releases"), audioMuseReady = false))
        assertEquals(false, PinnedCard.new().notice)
    }

    @Test fun aNoticeOfYourOwnCarriesItsIcon() {
        assertEquals("fire", Notices.custom("pin-1", "new releases", 3, "fire")!!.icon)
        assertEquals("", Notices.custom("pin-1", "new releases", 3)!!.icon)
    }

    /** Only the words, without the number: still shown only while it finds any. */
    @Test fun aNoticeCanHideItsNumber() {
        assertEquals("12 new releases", Notices.custom("pin-1", "new releases", 12)!!.text)
        assertEquals("New releases", Notices.custom("pin-1", " new releases ", 12, showCount = false)!!.text)
        assertEquals(null, Notices.custom("pin-1", "new releases", 0, showCount = false))
        assertEquals("a new count is still a new notice", false,
            Notices.custom("pin-1", "x", 12, showCount = false)!!.key == Notices.custom("pin-1", "x", 13, showCount = false)!!.key)
    }
}
