package app.siansa

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siansa.ui.SiansaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Even spacing, measured on a real screen: Search, Your listening, the sonic fingerprint and the Time machine. Shared setup in [SpacingCheck]. */
@RunWith(AndroidJUnit4::class)
class SpacingListeningTest : SpacingCheck() {
    /** Your listening: its Play and Shuffle sit on one line, Shuffle after Play, both inside the card. */
    @Test fun yourListeningPlayAndShuffleShareALine() {
        val month = app.siansa.mix.ListenRange.MONTH
        val top = app.siansa.mix.TimeCardList(month.listKind, "Top songs", "", month.label, (1..50).map { "s$it" }, (1..50).map { 60 - it }, listOf("a"), year = 2025)
        val card = app.siansa.mix.TimeCard("2026-11-23", emptyList(), app.siansa.mix.TIME_CARD_MAKE, listOf(app.siansa.mix.RangeData(month.id, top, emptyList(), emptyList())))
        val actions = app.siansa.ui.ListeningActions(
            { ids -> ids.mapIndexed { i, id -> app.siansa.data.Song(id = id, title = "Song ${i + 1}", artist = "Artist ${i + 1}") } }, { _, _, _ -> }, {}, {}, {},
        )
        // Stand-in covers: there is no server to ask.
        val draw: app.siansa.ui.CoverDraw = { _, _, modifier, _, _ -> androidx.compose.foundation.layout.Box(modifier) }
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
                    Column(Modifier.testTag("listeningCardHolder")) { app.siansa.ui.ListeningCard(card, month, actions) }
                }
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("listeningPlay").fetchSemanticsNodes().isNotEmpty() }
        val play = compose.onNodeWithTag("listeningPlay").getBoundsInRoot()
        val shuffle = compose.onNodeWithTag("listeningShuffle").getBoundsInRoot()
        val holder = compose.onNodeWithTag("listeningCardHolder").getBoundsInRoot()
        assertEven("Your listening: Play and Shuffle on one line", (play.top + play.bottom) / 2, (shuffle.top + shuffle.bottom) / 2, tolerance = 1.dp)
        assertTrue("Shuffle comes after Play: ${play.right} then ${shuffle.left}", shuffle.left >= play.right)
        assertTrue("Shuffle stays inside the card: ${shuffle.right} of ${holder.right}", shuffle.right <= holder.right)
    }

    /** Time machine: the year and the month chips are one even gap apart (issue #186). */
    @Test fun timeMachinePickerIsEvenlySpaced() {
        compose.setContent {
            SiansaTheme { app.siansa.ui.TimePicker(2025, 3, java.time.LocalDate.of(2026, 10, 18), onYear = {}, onMonth = {}) }
        }
        val year = compose.onNodeWithTag("year").getBoundsInRoot()
        val months = compose.onNodeWithTag("months").getBoundsInRoot()
        assertEven("Year to months", months.top - year.bottom, app.siansa.ui.TIME_MACHINE_GAP, tolerance = 1.dp)
    }

    /** Your listening: the page's name, the period and the range chips are one even gap apart, as on the time machine. */
    @Test fun reportHeaderIsEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ReportTitle("Your October", "October 2026") {
                    androidx.compose.material3.FilterChip(selected = true, onClick = {}, label = { androidx.compose.material3.Text("This month") })
                }
            }
        }
        val name = compose.onNodeWithTag("reportName").getBoundsInRoot()
        val title = compose.onNodeWithTag("reportTitle").getBoundsInRoot()
        val ranges = compose.onNodeWithTag("ranges").getBoundsInRoot()
        assertEven("Name to title", title.top - name.bottom, app.siansa.ui.TIME_MACHINE_GAP, tolerance = 1.dp)
        assertEven("Title to ranges", ranges.top - title.bottom, app.siansa.ui.TIME_MACHINE_GAP, tolerance = 1.dp)
    }

    /** Your Sound's cards: one even gap between your sides, the same room at both edges, and the cover of Next steps level with its numbers. */
    @Test fun yourSoundsCardsAreEvenlySpaced() {
        fun mix(id: String) = app.siansa.net.BeatsMixes.BeatsMix(id, "Lively mix", "", false, listOf("Drum n Bass", "UK Garage"), emptyList(), 0.5, listOf("s1"), 1)
        fun record(id: String) = app.siansa.ui.CrateRecord(id, "Lively mix", "Faster, mostly new to you", listOf("a"), emptyList(), onOpen = {}, onPlay = {})
        val sides = (1..3).map { app.siansa.net.BeatsPortal.Side(mix("side-$it"), 0.3, 173.0, "Weekday afternoons", 0f, 0f, 0.6) }
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, _, _ -> androidx.compose.foundation.layout.Box(m) }) {
                    Column(Modifier.fillMaxSize()) {
                        app.siansa.ui.HeadingCard("Where you're heading", app.siansa.net.BeatsPortal.Heading("Faster", 118.0 to 128.0, 0.4 to 0.6, 0.6 to 0.4, mix("next")), record("next"), pin = null)
                        app.siansa.ui.SideCards(sides, sides.map { record(it.mix.id) })
                    }
                }
            }
        }
        val page = compose.onRoot().getBoundsInRoot()
        val cards = compose.onAllNodesWithTag("portalSide").let { all -> (0..2).map { all[it].getBoundsInRoot() } }
        for (card in cards + compose.onNodeWithTag("portalHeading").getBoundsInRoot()) assertEven("Edges", card.left - page.left, page.right - card.right, tolerance = 1.dp)
        assertEven("Between sides", cards[1].top - cards[0].bottom, cards[2].top - cards[1].bottom, tolerance = 1.dp)
        assertEquals(app.siansa.ui.Space.Small.value, (cards[1].top - cards[0].bottom).value, 1f)
        val cover = compose.onNodeWithTag("portalHeadingCover", useUnmergedTree = true).getBoundsInRoot()
        val tempo = compose.onNodeWithText("Tempo", useUnmergedTree = true).getBoundsInRoot()
        val mood = compose.onNodeWithText("60% → 40%", useUnmergedTree = true).getBoundsInRoot()
        assertEven("The numbers beside the cover", tempo.top - cover.top, cover.bottom - mood.bottom)
    }

    /** A part of the Portal is laid out as a row of Home: the title, the first tile and the gaps where Home's are, with a pin or without. */
    @Test fun aPartOfThePortalIsSpacedAsARowOfHome() {
        val mixes = (1..3).map { app.siansa.ui.CrateRecord("m$it", "Mix $it", "Rolling breaks", listOf("a"), emptyList(), onOpen = {}) }
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, _, _ -> androidx.compose.foundation.layout.Box(m) }) {
                    app.siansa.ui.AsHomeIs(app.siansa.data.AppSettings(homeGap = 4)) {
                        Column {
                            Column(Modifier.testTag("home")) { app.siansa.ui.Shelf("Home", mixes, key = { it.key }) { app.siansa.ui.MixMosaicTile(it) } }
                            Column(Modifier.testTag("portal")) { app.siansa.ui.PartTitle("Portal", app.siansa.ui.PartPin(false, "x") {}); app.siansa.ui.MixTiles(mixes) }
                        }
                    }
                }
            }
        }
        val rows = listOf("home", "portal").map { compose.onNodeWithTag(it).getBoundsInRoot() }
        val tiles = compose.onAllNodesWithTag("mixMosaicTile").let { all -> (0 until all.fetchSemanticsNodes().size).map { all[it].getBoundsInRoot() } }.partition { it.top < rows[1].top }.toList()
        assertEquals("one height", (rows[0].bottom - rows[0].top).value, (rows[1].bottom - rows[1].top).value, 1f)
        assertEquals("title to tiles and all over it", (tiles[0][0].top - rows[0].top).value, (tiles[1][0].top - rows[1].top).value, 1f)
        for (n in 0..1) {
            assertEquals("tile $n's edge", tiles[0][n].left.value, tiles[1][n].left.value, 0.5f)
            assertEquals("tile $n's width", (tiles[0][n].right - tiles[0][n].left).value, (tiles[1][n].right - tiles[1][n].left).value, 0.5f)
        }
    }

    /**
     * Discover (issue #1600): the row of your artists, Map or List and the map are one even gap apart, and every server
     * chip is a finger high.
     */
    @Test fun discoverIsEvenlySpaced() {
        val seeds = listOf(app.siansa.ui.Discover.Seed("Viagra Boys", 96, 2), app.siansa.ui.Discover.Seed("Northlane", 3, 1))
        val around = listOf("Royal Blood", "Test Icicles").map { app.siansa.mix.SuggestedArtist(it, "", because = listOf("Viagra Boys")) }
        compose.setContent {
            SiansaTheme {
                Column {
                    app.siansa.ui.ServerChips(listOf(app.siansa.ui.Discover.Server(0, "Main", true), app.siansa.ui.Discover.Server(2, "Kids", false))) {}
                    app.siansa.ui.DiscoverArtists(seeds, seeds[0], emptyMap(), around, emptyMap(), map = true, onView = {}, onPick = {}) {}
                }
            }
        }
        val row = compose.onNodeWithTag("discoverSeeds").getBoundsInRoot()
        val bar = compose.onNodeWithTag("discoverView-map").getBoundsInRoot()
        val map = compose.onNodeWithTag("discoverMap").getBoundsInRoot()
        val list = compose.onNodeWithTag("discoverView-list").getBoundsInRoot()
        // The bar's own edge and padding are around its cells: the same above the cell as below it.
        assertEven("Your artists to Map or List, and on to the map", bar.top - row.bottom, map.top - bar.bottom, tolerance = 1.dp)
        assertEquals("Map and List are one height", (bar.bottom - bar.top).value, (list.bottom - list.top).value, 0.5f)
        listOf(0, 2).forEach { id ->
            val chip = compose.onNodeWithTag("discoverServer-$id").getBoundsInRoot()
            assertTrue("a server chip is a finger high: ${chip.bottom - chip.top}", chip.bottom - chip.top >= 48.dp)
        }
        assertEquals(2, compose.onAllNodesWithTag("discoverNode").fetchSemanticsNodes().size)
    }

    /**
     * Search's static bar (issues #1612, #1620): the Discover pill sits in the middle of the bar on Search and on
     * Discover, where it has grown to most of the bar and the box is still the same height.
     */
    @Test fun searchAndDiscoverBarIsEvenlySpaced() {
        var progress by androidx.compose.runtime.mutableFloatStateOf(0f)
        compose.setContent { SiansaTheme { app.siansa.ui.SearchBox("", {}, active = false, onDiscover = {}, progress = { progress }) } }
        val box = compose.onNodeWithTag("searchField").getBoundsInRoot()
        val pill = compose.onNodeWithTag("searchTab-discover").getBoundsInRoot()
        assertEven("The Discover pill in the search box", pill.top - box.top, box.bottom - pill.bottom, tolerance = 1.dp)
        compose.onNodeWithTag("searchHint", useUnmergedTree = true).assertExists()
        progress = 1f
        compose.waitForIdle()
        val on = compose.onNodeWithTag("searchField").getBoundsInRoot()
        val grown = compose.onNodeWithTag("searchTab-discover").getBoundsInRoot()
        assertEquals("The bar keeps its height", (box.bottom - box.top).value, (on.bottom - on.top).value, 0.5f)
        assertEven("The grown pill in the bar", grown.top - on.top, on.bottom - grown.bottom, tolerance = 1.dp)
        assertTrue("on Discover the pill is most of the bar: ${grown.right - grown.left} of ${on.right - on.left}", (grown.right - grown.left) > (on.right - on.left) * 0.5f)
        assertTrue("and wider than on Search", grown.right - grown.left > pill.right - pill.left)
    }

    /** Recent searches: the rows are one height, follow each other without gaps, and their words sit in the middle (issue #177). */
    @Test fun recentSearchRowsAreEvenlySpaced() {
        val searches = listOf("alt-j", "bonobo", "vance joy").map { app.siansa.data.RecentSearch(it) }
        compose.setContent { SiansaTheme { app.siansa.ui.RecentSearchList(searches, onPick = {}, onRemove = {}, onClear = {}) } }
        val rows = compose.onAllNodesWithTag("recent", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue("three rows: ${rows.size}", rows.size == 3)
        val density = compose.density.density
        fun dp(px: Float) = (px / density).dp
        assertEven("Row heights", dp(rows[0].height), dp(rows[1].height), tolerance = 1.dp)
        assertEven("Gap between rows", dp(rows[1].top - rows[0].bottom), 0.dp, tolerance = 1.dp)
        val text = compose.onNodeWithText("bonobo", useUnmergedTree = true).getBoundsInRoot()
        val row = rows[1]
        assertEven("Words in the row", text.top - dp(row.top), dp(row.bottom) - text.bottom)
    }

    /** The sonic fingerprint's own page (issue #255): its stat tiles sit the same distance apart. */
    @Test fun fingerprintStatTilesAreEvenlySpaced() {
        val p = app.siansa.mix.FingerprintProfile("d", listOf("happy" to 0.6), emptyList(), 120, "minor", listOf("1", "2"))
        compose.setContent { SiansaTheme { app.siansa.ui.FingerprintStats(p) } }
        val tiles = compose.onAllNodesWithTag("fingerprint-stat").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(4, tiles.size)
        val gaps = tiles.zipWithNext().map { (a, b) -> with(compose.density) { (b.left - a.right).toDp() } }
        gaps.zipWithNext().forEach { (a, b) -> assertEven("Gap between fingerprint tiles", a, b, 1.dp) }
    }

    /** The sonic fingerprint's card on the Portal: as far from both edges, and its numbers as far from its sides and top. */
    @Test fun fingerprintCardIsEvenlySpaced() {
        val p = app.siansa.mix.FingerprintProfile("d", listOf("happy" to 0.6, "sad" to 0.2), listOf("house"), 120, "minor", listOf("1", "2"))
        compose.setContent { SiansaTheme { app.siansa.ui.FingerprintCard(p, emptyList(), open = {}, play = {}) } }
        val page = compose.onRoot().getBoundsInRoot()
        val card = compose.onNodeWithTag("portalFingerprint").getBoundsInRoot()
        assertEven("Edges", card.left - page.left, page.right - card.right, tolerance = 1.dp)
        val tiles = compose.onAllNodesWithTag("fingerprint-stat", useUnmergedTree = true).let { all -> listOf(all[0], all[2]).map { it.getBoundsInRoot() } }
        assertEven("Numbers to the card's sides", tiles[0].left - card.left, card.right - tiles[1].right, tolerance = 1.dp)
        assertEven("Numbers to its top and side", tiles[0].top - card.top, tiles[0].left - card.left, tolerance = 1.dp)
    }

    /**
     * Pages that load their content (issue #488: search's "Albums for …" started under the title bar): once loaded,
     * the page starts below its title bar, and nothing reaches past the screen's left or right edge.
     */
    @Test fun loadedPagesStartBelowTheTitleBarAndStayOnScreen() {
        val albums = (1..9).map { app.siansa.data.Album("a$it", "Album $it", artist = "Artist") }
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme {
                    app.siansa.ui.Screen("Albums for test", nav = null) { padding ->
                        app.siansa.ui.LoadBox(app.siansa.ui.Load.Ok(albums), Modifier.padding(top = padding.calculateTopPadding())) { list ->
                            app.siansa.ui.AlbumsGridOrList(list, page = "spacing-loaded", onOpen = {}, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        val title = compose.onNodeWithText("Albums for test").getBoundsInRoot()
        val grid = compose.onNodeWithTag("albumsGridOrList").getBoundsInRoot()
        assertTrue("The page starts below the title bar: ${grid.top} vs ${title.bottom}", grid.top >= title.bottom)
        val screen = compose.onRoot().getBoundsInRoot()
        (1..3).forEach { i ->
            val t = compose.onNodeWithText("Album $i").getBoundsInRoot()
            assertTrue("Album $i on screen: ${t.left}..${t.right} of ${screen.left}..${screen.right}", t.left >= screen.left && t.right <= screen.right + 1.dp)
        }
    }

    /** Your listening's stat tiles (issue #325): the same height with or without a line under the label. */
    @Test fun statTilesAreTheSameSize() {
        compose.setContent {
            SiansaTheme {
                Column {
                    Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                        app.siansa.ui.StatTile("2,241", "minutes listened", "37 hours", Modifier.weight(1f).fillMaxHeight(), app.siansa.ui.Accent)
                        app.siansa.ui.StatTile("585", "plays", null, Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                        app.siansa.ui.StatTile("430", "artists", "95 new to you", Modifier.weight(1f).fillMaxHeight())
                        app.siansa.ui.StatTile("471", "different songs", null, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
        val tiles = compose.onAllNodesWithTag("statTile").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(4, tiles.size)
        val heights = tiles.map { with(compose.density) { it.height.toDp() } }
        heights.drop(1).forEach { assertEven("Tile heights", heights[0], it, 1.dp) }
    }

    /** Search (beta #21): a section's title and its "show all" arrow sit on one line. */
    @Test fun searchSectionArrowSitsOnTheTitlesLine() {
        compose.setContent { SiansaTheme { app.siansa.ui.SearchSectionTitle("Albums") { } } }
        val row = compose.onNodeWithTag("searchMore-Albums").getBoundsInRoot()
        val title = compose.onNodeWithText("Albums").getBoundsInRoot()
        val arrow = compose.onNodeWithContentDescription("Show all").getBoundsInRoot()
        assertEven("Title and arrow, vertical centre", (title.top + title.bottom) / 2, (arrow.top + arrow.bottom) / 2, 1.dp)
        assertTrue("Arrow inside the row", arrow.right <= row.right + 0.5.dp)
    }

    /** Time machine (issue #496): the chosen month's chip is scrolled into view, even far to the right. */
    @Test fun chosenMonthChipIsOnScreen() {
        compose.setContent {
            SiansaTheme { app.siansa.ui.TimePicker(2025, 10, java.time.LocalDate.of(2026, 10, 18), onYear = {}, onMonth = {}) }
        }
        compose.waitForIdle()
        val screen = compose.onRoot().getBoundsInRoot()
        val october = compose.onNodeWithTag("month-10", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("October on screen: ${october.left}..${october.right} of ${screen.right}", october.left >= screen.left && october.right <= screen.right + 1.dp)
    }
}
