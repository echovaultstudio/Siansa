package app.siansa

import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.compose.composable
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siansa.data.AlbumCategory
import app.siansa.ui.CollectionByline
import app.siansa.ui.FastScrollBar
import app.siansa.ui.MoreChipsHint
import app.siansa.ui.SectionTitle
import app.siansa.ui.SiansaTheme
import app.siansa.ui.Space
import app.siansa.ui.lastPlayedLine
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import org.junit.runner.RunWith

/** Even spacing, measured on a real screen: Your Library, artist, album, playlist and book pages, album grids, song rows and Downloads. Shared setup in [SpacingCheck]. */
@RunWith(AndroidJUnit4::class)
class SpacingLibraryTest : SpacingCheck() {
    /**
     * Artist page (issue #1029): the releases heading says what shows, with the grid / list switch at its end; tapped, the
     * pick list has All releases and each type with its count, and picking one shows it in the heading.
     */
    @Test fun releaseTypeHeadingPicksATypeFromItsList() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    var type by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<AlbumCategory?>(null) }
                    app.siansa.ui.ReleaseTypeHeading(
                        listOf(AlbumCategory.ALBUM, AlbumCategory.EP, AlbumCategory.SINGLE), type,
                        mapOf(AlbumCategory.ALBUM to 5, AlbumCategory.EP to 8, AlbumCategory.SINGLE to 9),
                        trailing = { app.siansa.ui.GridListToggle(true, onToggle = {}) },
                    ) { type = it }
                }
            }
        }
        compose.onNodeWithText("All releases").assertIsDisplayed()
        val heading = compose.onNodeWithTag("releaseTypeHeading").getBoundsInRoot()
        val toggle = compose.onNodeWithTag("gridListToggle").getBoundsInRoot()
        assertEven("The switch on the heading's line", (toggle.top + toggle.bottom) / 2, (heading.top + heading.bottom) / 2, 1.dp)
        compose.onNodeWithText("All releases").performClick()
        compose.onNodeWithText("22").assertIsDisplayed()
        compose.onNodeWithTag("releaseType-EP").performClick()
        compose.waitForIdle()
        assertEquals("EPs", compose.onNodeWithTag("releaseTypeShown", useUnmergedTree = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text)
    }

    /** Stations in Your Library (issue #353): a station's row has the same room above and below its picture, with its ⋮ menu. */
    @Test fun stationRowIsEvenlyPadded() {
        compose.setContent {
            SiansaTheme {
                Column {
                    app.siansa.ui.LibraryStationRowForTest("Radio Paradise", "Radio · On this phone", "own-1")
                }
            }
        }
        val row = compose.onNodeWithTag("libraryRow").getBoundsInRoot()
        val cover = compose.onNodeWithTag("libraryRowCover", useUnmergedTree = true).getBoundsInRoot()
        val menu = compose.onNodeWithTag("stationMenu").getBoundsInRoot()
        assertEven("Station row", cover.top - row.top, row.bottom - cover.bottom)
        // The ⋮ button sits centred with the picture.
        assertEven("Station row's ⋮", menu.top - cover.top, cover.bottom - menu.bottom)
    }

    /** Playlists in a list: even room over and under the picture, and the ⋮ centred with it, at the same place in both lists. */
    @Test fun playlistRowsHaveTheirDotsInTheMiddle() {
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, _, _ -> androidx.compose.foundation.layout.Box(m) }) {
                    Column {
                        app.siansa.ui.LibraryPlaylistRowForTest("Mornings", "Playlist · 12 songs")
                        app.siansa.ui.PlaylistRow(app.siansa.data.Playlist("p1", "Mornings", songCount = 12), onClick = {},
                            menu = { app.siansa.ui.PlaylistMoreButton(app.siansa.ui.PlaylistMore(), "p1") })
                    }
                }
            }
        }
        val dots = listOf(0, 1).map { compose.onAllNodesWithTag("playlistMore")[it].getBoundsInRoot() }
        listOf("libraryRow", "playlistRow").forEachIndexed { i, tag ->
            val row = compose.onNodeWithTag(tag).getBoundsInRoot()
            val cover = compose.onNodeWithTag("${tag}Cover", useUnmergedTree = true).getBoundsInRoot()
            assertEven("$tag", cover.top - row.top, row.bottom - cover.bottom)
            assertEven("$tag's ⋮", dots[i].top - cover.top, cover.bottom - dots[i].bottom)
        }
        assertEven("The ⋮ as far from the edge in both", dots[0].right, dots[1].right, 1.dp)
    }

    /** Downloads: Pause sits on the same line as the totals, centred with them, not squeezed into the buttons. */
    @Test fun downloadPauseSitsWithTheTotals() {
        compose.setContent {
            SiansaTheme {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.material3.Text("120 songs · 840 MB", modifier = Modifier.weight(1f))
                    app.siansa.ui.DownloadControlForTest()
                }
            }
        }
        val totals = compose.onNodeWithText("120 songs · 840 MB").getBoundsInRoot()
        val pause = compose.onNodeWithText("Pause").getBoundsInRoot()
        val centreGap = ((pause.top + pause.bottom) - (totals.top + totals.bottom)) / 2
        assertTrue("Pause is ${centreGap.value} dp off the totals' line", abs(centreGap.value) <= 2f)
    }

    /** Album page (issue #228): "Find similar albums" sits on the line of Shuffle, the same gap from it as Shuffle from Play. */
    @Test fun findSimilarSitsBesideShuffle() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}, onSimilar = {},
                    heart = { Box(Modifier.size(40.dp)) })
            }
        }
        val similar = compose.onNodeWithTag("findSimilarAlbums").getBoundsInRoot()
        val shuffle = compose.onNodeWithTag("shuffleAll").getBoundsInRoot()
        assertEven("Find similar and Shuffle, vertical centre", (similar.top + similar.bottom) / 2, (shuffle.top + shuffle.bottom) / 2, 1.dp)
        assertTrue("Find similar is left of Shuffle and doesn't overlap it", similar.right <= shuffle.left + 0.5.dp)
        // Icon buttons keep 4 dp of touch room on each side of their 40 dp, so neighbours sit 8 dp apart.
        assertTrue("Find similar right next to Shuffle (${(shuffle.left - similar.right).value} dp)", shuffle.left - similar.right <= app.siansa.ui.Space.Small + 0.5.dp)
    }

    /**
     * The dock (style kit › Page buttons): Play in the middle of the screen, + at the far left and Shuffle at the far
     * right, as far from Play on each side; the heart between + and Play, Similar between Play and Shuffle; every
     * button on Play's middle line; nothing under Play.
     */
    @Test fun dockLinesUp() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    app.siansa.ui.ActionButtons(
                        enabled = true, onPlus = {}, onSimilar = {}, onQueue = {}, onShuffle = {}, onPlay = {},
                        resume = app.siansa.ui.PlayResume(7, "8") to 12,
                        heart = { androidx.compose.foundation.layout.Box(Modifier.size(40.dp).testTag("heart")) },
                    )
                }
            }
        }
        val plus = compose.onNodeWithTag("pagePlus").getBoundsInRoot()
        val heart = compose.onNodeWithTag("heart").getBoundsInRoot()
        val similar = compose.onNodeWithTag("findSimilarAlbums").getBoundsInRoot()
        val shuffle = compose.onNodeWithTag("shuffleAll", useUnmergedTree = true).getBoundsInRoot()
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        val middle = (play.left + play.right) / 2
        assertEven("Play in the middle", middle, 180.dp, 1.dp)
        val line = (play.top + play.bottom) / 2
        listOf(plus, heart, similar, shuffle).forEach { assertEven("On Play's middle line", (it.top + it.bottom) / 2, line, 1.dp) }
        assertEven("+ and Shuffle as far from Play", middle - (plus.left + plus.right) / 2, (shuffle.left + shuffle.right) / 2 - middle, 1.dp)
        assertTrue("+, the heart, then Play", plus.right <= heart.left + 0.5.dp && heart.right <= play.left + 0.5.dp)
        assertTrue("Play, Similar, then Shuffle", play.right <= similar.left + 0.5.dp && similar.right <= shuffle.left + 0.5.dp)
        assertTrue("Nothing hangs under Play", compose.onAllNodesWithTag("playFrom").fetchSemanticsNodes().isEmpty())
    }

    /** A playlist's or mix's dock (+ | Shuffle) and an album's without Similar: Play still in the middle, + and Shuffle evenly round it. */
    @Test fun dockKeepsPlayInTheMiddle() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    Box(Modifier.testTag("playlist")) { app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}) }
                    Box(Modifier.testTag("album")) {
                        app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {},
                            heart = { androidx.compose.foundation.layout.Box(Modifier.size(40.dp)) })
                    }
                }
            }
        }
        listOf(0, 1).forEach { i ->
            val play = compose.onAllNodesWithTag("bigPlay")[i].getBoundsInRoot()
            val plus = compose.onAllNodesWithTag("pagePlus")[i].getBoundsInRoot()
            val shuffle = compose.onAllNodesWithTag("shuffleAll", useUnmergedTree = true)[i].getBoundsInRoot()
            val middle = (play.left + play.right) / 2
            assertEven("Play in the middle ($i)", middle, 180.dp, 1.dp)
            assertEven("+ and Shuffle as far from Play ($i)", middle - (plus.left + plus.right) / 2, (shuffle.left + shuffle.right) / 2 - middle, 1.dp)
        }
    }

    /** A genre's dock (nothing for the right): + | Play | heart, Play in the middle and the two as far from it. */
    @Test fun genreDockHasTheHeartRightOfPlay() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    app.siansa.ui.PlayDock(
                        onPlus = {},
                        heart = { androidx.compose.foundation.layout.Box(Modifier.size(40.dp).testTag("heart")) },
                        play = { app.siansa.ui.GenrePlayButton(app.siansa.ui.Accent, enabled = true) {} },
                    )
                }
            }
        }
        val plus = compose.onNodeWithTag("pagePlus").getBoundsInRoot()
        val heart = compose.onNodeWithTag("heart").getBoundsInRoot()
        val play = compose.onNodeWithTag("genrePlayButton").getBoundsInRoot()
        val dock = compose.onNodeWithTag("playDock").getBoundsInRoot()
        val middle = (play.left + play.right) / 2
        assertEven("Play in the middle", middle, 180.dp, 1.dp)
        assertTrue("+, Play, then the heart", plus.right <= play.left + 0.5.dp && play.right <= heart.left + 0.5.dp)
        assertEven("+ and the heart as far from Play", middle - (plus.left + plus.right) / 2, (heart.left + heart.right) / 2 - middle, 1.dp)
        assertEven("On Play's middle line", (heart.top + heart.bottom) / 2, (play.top + play.bottom) / 2, 1.dp)
        assertEven("The bar ends as far from each", plus.left - dock.left, dock.right - heart.right, 5.dp)
    }

    /** A page's head over the dock: its details centred on it, as Play is; New picks right of Play, in Similar's place. */
    @Test fun pageHeadIsCentredOnTheDock() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp).padding(horizontal = Space.Page)) {
                    androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalHeadCentred provides true) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                            app.siansa.ui.CollectionByline(null, null, null, "Mood radio · 30 songs")
                        }
                        app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}, onNewPicks = {},
                            heart = { Box(Modifier.size(40.dp)) })
                    }
                }
            }
        }
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        val middle = (play.left + play.right) / 2
        val details = compose.onNodeWithTag("collectionDetails").getBoundsInRoot()
        assertEven("The details over Play's middle", (details.left + details.right) / 2, middle, 1.dp)
        assertTrue("The details over the dock", details.bottom <= play.top + 0.5.dp)
        val newPicks = compose.onNodeWithTag("newPicks").getBoundsInRoot()
        assertTrue("New picks right of Play", newPicks.left >= play.right - 0.5.dp)
        assertEven("New picks on Play's middle line", (newPicks.top + newPicks.bottom) / 2, (play.top + play.bottom) / 2, 1.dp)
    }

    /** The mix controls' sheet: the heading, the pad and what's under it start on the page's left edge, Reset ends inside it. */
    @Test fun vibeMixControlsLineUp() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    app.siansa.ui.ShapeSound(busy = true, canReset = true, onReset = {}) {
                        app.siansa.ui.MoodShaper(app.siansa.mix.VibeTuning(), app.siansa.ui.MoodLook(0f, 0f), app.siansa.ui.MoodHold(), onChange = {}, traits = false, picker = {})
                    }
                }
            }
        }
        val heading = compose.onNodeWithText("Shape your sound").getBoundsInRoot()
        val pad = compose.onNodeWithTag("soundPad").getBoundsInRoot()
        val reset = compose.onNodeWithTag("vibeReset").getBoundsInRoot()
        assertEven("The heading over the pad's left edge", heading.left, pad.left, 1.dp)
        assertEven("The same room at both sides", pad.left, 360.dp - pad.right, 1.dp)
        assertEven("Reset ends at the pad's right edge", reset.right, pad.right, 1.dp)
        assertTrue("The heading's row is over the pad", reset.bottom <= pad.top + 0.5.dp)
    }

    /** The dock's + opens the page's sheet, and Download lives there, not on the dock. */
    @Test fun plusOpensTheSheetAndDownloadIsNotOnTheDock() {
        var opened = 0
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ActionButtons(enabled = true, onPlus = { opened++ }, onQueue = {}, onShuffle = {}, onPlay = {})
            }
        }
        compose.onNodeWithTag("pagePlus").performClick()
        compose.runOnIdle { assertEquals("The + opens the sheet", 1, opened) }
        assertEquals("No Download on the dock", 0, compose.onAllNodesWithTag("pageDownload").fetchSemanticsNodes().size)
    }

    /**
     * The +'s sheet (style kit › Page buttons): Add to Shortcuts, Pin as a card, Download, Add to queue and Add to playlist first, in that
     * order, with no gaps between lines; an album's own lines (Play next, its rating) after them.
     */
    @Test fun pageSheetLinesUp() {
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, _, _ -> androidx.compose.foundation.layout.Box(m) }) {
                    app.siansa.ui.AlbumActions(
                        app.siansa.data.Album("al1", "Glass Rivers", "Halden Vale", year = 2021), 12, stars = 3,
                        download = app.siansa.ui.AlbumDownload(false, 0, 12),
                        onRate = {}, onPlayNext = {}, onQueue = {}, onPlaylist = {}, onDownload = {}, onClearImages = {},
                        shortcut = app.siansa.ui.PinToggle(false) {}, card = app.siansa.ui.PinToggle(false) {},
                    )
                }
            }
        }
        val lines = listOf("pagePin", "pageCard", "pageDownload", "pageQueue", "pagePlaylist", "albumPlayNext").map { compose.onNodeWithTag(it).getBoundsInRoot() }
        lines.zipWithNext().forEach { (a, b) -> assertEven("No gap between lines", b.top, a.bottom, 1.dp) }
        // The one-line lines are all as tall; the pins and Download have a note under them, so they're taller.
        val height = lines[3].bottom - lines[3].top
        lines.drop(4).forEach { assertEven("The sheet's one-line lines as tall", it.bottom - it.top, height, 1.dp) }
        lines.take(3).forEach { assertTrue("A line with a note at least as tall", it.bottom - it.top >= height - 0.5.dp) }
        val stars = compose.onNodeWithTag("albumStars").getBoundsInRoot()
        val row = compose.onNodeWithTag("albumRating").getBoundsInRoot()
        assertEven("The stars in the middle of their line", (stars.top + stars.bottom) / 2, (row.top + row.bottom) / 2, 1.dp)
    }

    /** Album page (issue #240): room under the big Play button before the first song, marked when it's playing. */
    @Test fun roomBelowThePlayButton() {
        compose.setContent {
            SiansaTheme {
                Column {
                    app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}, onSimilar = {})
                    Box(Modifier.fillMaxWidth().height(60.dp).testTag("firstSong"))
                }
            }
        }
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        val song = compose.onNodeWithTag("firstSong").getBoundsInRoot()
        assertTrue("Only ${(song.top - play.bottom).value} dp under the Play button", song.top - play.bottom >= app.siansa.ui.Space.BelowPlayButton - 0.5.dp)
    }

    /** Playlist page (beta #18): the turning cog sits on the title bar's line, the size of the ⋮ button beside it. */
    @Test fun checkingCogSitsLevelWithTheMenuButton() {
        compose.setContent {
            SiansaTheme {
                androidx.compose.foundation.layout.Row {
                    app.siansa.ui.CheckingCog()
                    androidx.compose.material3.IconButton(onClick = { }, modifier = Modifier.testTag("menu")) {
                        androidx.compose.material3.Icon(Icons.Rounded.FavoriteBorder, "Menu")
                    }
                }
            }
        }
        val cog = compose.onNodeWithTag("checkingPlaylist").getBoundsInRoot()
        val menu = compose.onNodeWithTag("menu").getBoundsInRoot()
        assertEven("Cog and menu, vertical centre", (cog.top + cog.bottom) / 2, (menu.top + menu.bottom) / 2, 1.dp)
    }

    /** Downloads (issue #235): the ✕ that stops all downloads sits on the progress line's centre. */
    @Test fun stopAllSitsOnTheProgressLine() {
        compose.setContent { SiansaTheme { app.siansa.ui.ProgressWithStop(0.4f) { } } }
        val bar = compose.onNodeWithTag("downloadProgress").getBoundsInRoot()
        val stop = compose.onNodeWithTag("stopAllDownloads").getBoundsInRoot()
        assertEven("Stop all and the progress line, vertical centre", (bar.top + bar.bottom) / 2, (stop.top + stop.bottom) / 2, 1.dp)
        assertTrue("Stop all is right of the line", stop.left >= bar.right - 0.5.dp)
    }

    /** Downloading now: a download's line keeps the page's margins, and the next download follows evenly. */
    @Test fun aDownloadsLineKeepsThePageMargins() {
        fun row(key: String) = app.siansa.ui.ComingRow(key, "Song $key", "Artist", null, 5_000_000, 10_000_000, 0.5f, 1_000_000)
        compose.setContent {
            SiansaTheme {
                androidx.compose.foundation.layout.Column(Modifier.testTag("page")) {
                    for (key in listOf("a", "b", "c")) app.siansa.ui.ComingItem(row(key), onClick = null, picture = {})
                }
            }
        }
        val page = compose.onNodeWithTag("page").getBoundsInRoot()
        val lines = compose.onAllNodesWithTag("comingLine")
        val first = lines[0].getBoundsInRoot()
        assertEven("Left and right of a download's line", first.left - page.left, page.right - first.right, 1.dp)
        assertEven("From one line to the next", lines[1].getBoundsInRoot().top - first.top, lines[2].getBoundsInRoot().top - lines[1].getBoundsInRoot().top, 1.dp)
    }

    /**
     * Liked songs and playlists (issue #257; the arrows and menu of Your Library, not chips): the
     * sort's arrows start at the page margin, in line with the text above, and its menu lists every order.
     */
    @Test fun aListsSortStartsAtThePageMargin() {
        compose.setContent {
            SiansaTheme {
                androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = Space.Page)) {
                    androidx.compose.material3.Text("502 songs", Modifier.testTag("above"))
                    app.siansa.ui.SongSortPicker(app.siansa.data.ListSort.DEFAULT, "Recently liked") { }
                }
            }
        }
        val above = compose.onNodeWithTag("above").getBoundsInRoot()
        // The arrows themselves: the touch area round them reaches a step past the margin.
        val sort = compose.onNodeWithTag("sortArrows", useUnmergedTree = true).getBoundsInRoot()
        assertEven("The sort's arrows in line with the text above", sort.left, above.left, 1.dp)
        compose.onNodeWithText("Recently liked").assertIsDisplayed()
        compose.onNodeWithTag("sortPicker", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        listOf("Last played", "Date added", "Title", "Artist").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    /** Every grid of albums is three across, evenly spaced (issue #289). */
    @Test fun albumGridsAreThreeAcrossAndEven() {
        val albums = (1..6).map { app.siansa.data.Album("a$it", "Album $it", artist = "Artist") }
        // The tiles show covers, which need the app's graph.
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme { app.siansa.ui.AlbumsGridOrList(albums, page = "spacing-test", onOpen = {}) }
            }
        }
        val titles = (1..4).map { compose.onNodeWithText("Album $it").getBoundsInRoot() }
        // Albums 1–3 share a row; album 4 starts the next one, under album 1.
        assertEven("Same row", titles[0].top - titles[1].top, titles[1].top - titles[2].top, 1.dp)
        assertTrue("fourth starts a new row", titles[3].top > titles[0].top)
        assertEven("Even columns", titles[1].left - titles[0].left, titles[2].left - titles[1].left, 1.dp)
        assertEven("Fourth under first", titles[3].left - titles[0].left, 0.dp, 1.dp)
    }

    /** Long album grids (beta testers #24): the quick-scroll handle has room of its own, the columns stay even. */
    @Test fun longAlbumGridsMakeRoomForTheScrollHandle() {
        val albums = (1..40).map { app.siansa.data.Album("a$it", "Album $it", artist = "Artist $it") }
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme { app.siansa.ui.AlbumsGridOrList(albums, page = "spacing-test-long", onOpen = {}) }
            }
        }
        // The scroll bar shows only while the grid moves (issue #1780); its room on the right is there all the time.
        val page = compose.onRoot().getBoundsInRoot()
        val titles = (1..3).map { compose.onNodeWithText("Album $it").getBoundsInRoot() }
        assertTrue("The third column ends before the bar's room: ${titles[2].right} vs ${page.right}", titles[2].right <= page.right - app.siansa.ui.AlphabetBarWidth + 1.dp)
        assertEven("Even columns", titles[1].left - titles[0].left, titles[2].left - titles[1].left, 1.dp)
    }

    /** Song rows (issue #309): a long title stops a gap short of the song's length, and lengths line up. */
    @Test fun songLengthKeepsAGapAfterALongTitle() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val long = app.siansa.data.Song("1", "ID1 (from Hospital30: Hugh Hardie) a very long title that must be cut off", artist = "ID", durationSec = 153)
        val short = app.siansa.data.Song("2", "Short", artist = "ID", durationSec = 89)
        compose.setContent {
            // Song rows need the app's graph, a navigation controller (their ⋮ menu) and the snackbar ("Added to the queue").
            androidx.compose.runtime.CompositionLocalProvider(
                app.siansa.ui.LocalGraph provides graph,
                app.siansa.ui.LocalNav provides androidx.navigation.compose.rememberNavController(),
                app.siansa.ui.LocalSnack provides androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() },
            ) {
                SiansaTheme { Column { app.siansa.ui.SongRow(long, onClick = {}, leading = "1", showCover = false); app.siansa.ui.SongRow(short, onClick = {}, leading = "2", showCover = false) } }
            }
        }
        // The row is one clickable item, so its parts are only found in the unmerged tree.
        val lengths = compose.onAllNodesWithTag("songLength", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(2, lengths.size)
        assertEven("Lengths line up", with(compose.density) { lengths[0].right.toDp() }, with(compose.density) { lengths[1].right.toDp() }, 1.dp)
        val title = compose.onNodeWithText(long.title, substring = true, useUnmergedTree = true).getBoundsInRoot()
        assertTrue("A gap after the title: ${title.right} vs ${lengths[0].left}", title.right <= with(compose.density) { lengths[0].left.toDp() } - Space.Small + 1.dp)
    }

    /**
     * Holding a song ticks it, with a buzz (issue #2083), and nothing in the row moves; its ⋮ opens its card (issue #1771).
     */
    @Test fun holdingASongTicksItAndItsDotsOpenItsCard() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val song = app.siansa.data.Song("1", "Harbour Lights", artist = "Glass Harbour", album = "Low Tide", durationSec = 218)
        val buzzes = mutableListOf<androidx.compose.ui.hapticfeedback.HapticFeedbackType>()
        val haptics = object : androidx.compose.ui.hapticfeedback.HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: androidx.compose.ui.hapticfeedback.HapticFeedbackType) { buzzes += hapticFeedbackType }
        }
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalHapticFeedback provides haptics,
                app.siansa.ui.LocalGraph provides graph,
                app.siansa.ui.LocalNav provides androidx.navigation.compose.rememberNavController(),
                app.siansa.ui.LocalSnack provides androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() },
            ) {
                SiansaTheme {
                    val list = app.siansa.ui.rememberTickList("songs", listOf(song))
                    Column { app.siansa.ui.SongRow(song, onClick = {}, tick = app.siansa.ui.TickSpot(list, 0), leading = "1", showCover = false) }
                }
            }
        }
        val title = compose.onNodeWithText("Harbour Lights", useUnmergedTree = true).getBoundsInRoot()
        compose.onNodeWithText("Harbour Lights", useUnmergedTree = true).performTouchInput { longClick() }
        compose.waitForIdle()
        assertTrue("A buzz on the hold: $buzzes", androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress in buzzes)
        compose.onNodeWithTag("songTick", useUnmergedTree = true).assertExists()
        assertEquals("No card", 0, compose.onAllNodesWithTag("songCard").fetchSemanticsNodes().size)
        val ticked = compose.onNodeWithText("Harbour Lights", useUnmergedTree = true).getBoundsInRoot()
        assertEquals("The title stays where it is", title.left.value, ticked.left.value, 0.5f)
        assertEquals("And as high", title.top.value, ticked.top.value, 0.5f)
        // A tap unticks the only one, which ends it.
        compose.onNodeWithText("Harbour Lights", useUnmergedTree = true).performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithTag("songTick", useUnmergedTree = true).fetchSemanticsNodes().size)
        val afterHold = buzzes.size
        compose.onNodeWithTag("songMore").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("songCard").assertExists()
        assertEquals("No buzz on a tap of the ⋮", afterHold, buzzes.size)
    }

    /**
     * Go to artist in a song's card (issue #1786) opens the artist's page: the card closing must not cancel the lookup.
     */
    @Test fun goToArtistInASongsCardOpensTheArtist() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val song = app.siansa.data.Song(
            "1", "Harbour Lights", artist = "Glass Harbour", album = "Low Tide", durationSec = 218,
            artists = listOf(app.siansa.data.ArtistRef("artist-1", "Glass Harbour")),
        )
        compose.setContent {
            val nav = androidx.navigation.compose.rememberNavController()
            // Now playing's sheet as the app has it: its motion in the screen's own scope (with a frame clock).
            val sheetScope = androidx.compose.runtime.rememberCoroutineScope()
            val sheet = androidx.compose.runtime.remember { app.siansa.ui.PlayerSheet(sheetScope) }
            androidx.compose.runtime.CompositionLocalProvider(
                app.siansa.ui.LocalGraph provides graph,
                app.siansa.ui.LocalNav provides nav,
                app.siansa.ui.LocalPlayerSheet provides sheet,
                app.siansa.ui.LocalSnack provides androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() },
            ) {
                SiansaTheme {
                    androidx.navigation.compose.NavHost(nav, startDestination = "list") {
                        composable("list") { Column { app.siansa.ui.SongRow(song, onClick = {}, showCover = false) } }
                        composable("artist/{id}") { entry ->
                            Text("Artist ${entry.arguments?.getString("id")}", Modifier.testTag("artistPage"))
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("songMore").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("songArtist", useUnmergedTree = true).performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("artistPage").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Artist artist-1").assertExists()
        assertEquals("The card closed", 0, compose.onAllNodesWithTag("songCard").fetchSemanticsNodes().size)
    }

    /** Album tiles (issue #338): the artist sits straight under the album name, a step under the cover. */
    @Test fun albumTileKeepsTheArtistUnderTheName() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme {
                    app.siansa.ui.AlbumTile("Spacing album", "Spacing artist", null, onClick = {}, modifier = Modifier.padding(Space.Page))
                }
            }
        }
        val name = compose.onNodeWithText("Spacing album", useUnmergedTree = true).getBoundsInRoot()
        val artist = compose.onNodeWithText("Spacing artist", useUnmergedTree = true).getBoundsInRoot()
        val gap = artist.top - name.bottom
        assertTrue("Artist ${gap.value} dp under the name", gap.value >= -1f && gap.value <= Space.Tight.value)
    }

    /** Artist page: the same dock as every page, + and the heart left of Play, Radio and Shuffle right of it, all on one line. */
    @Test fun artistBarLinesUp() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    app.siansa.ui.ArtistButtons(
                        heart = { app.siansa.ui.DockHeart(false, "Favourite", "favouriteArtist") { } },
                        onPlus = {}, onRadio = {}, onShuffle = {}, playing = false, onPlay = {},
                    )
                }
            }
        }
        val plus = compose.onNodeWithTag("pagePlus").getBoundsInRoot()
        val heart = compose.onNodeWithTag("favouriteArtist").getBoundsInRoot()
        val radio = compose.onNodeWithTag("artistRadio").getBoundsInRoot()
        val shuffle = compose.onNodeWithTag("shuffleAll").getBoundsInRoot()
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        val line = (play.top + play.bottom) / 2
        listOf(plus, heart, radio, shuffle).forEach { assertEven("On Play's middle line", (it.top + it.bottom) / 2, line, 1.dp) }
        assertEven("Play in the middle", (play.left + play.right) / 2, 180.dp, 1.dp)
        assertTrue("+, the heart, Play, Radio, then Shuffle", plus.right <= heart.left + 0.5.dp && heart.right <= play.left + 0.5.dp &&
            play.right <= radio.left + 0.5.dp && radio.right <= shuffle.left + 0.5.dp)
    }

    /** Album page (issue #367): the last-played line is drawn behind its row, so the title keeps its even room. */
    @Test fun lastPlayedLineKeepsTheRowEven() {
        compose.setContent {
            SiansaTheme {
                Box(Modifier.lastPlayedLine(androidx.compose.ui.graphics.Color.Red).testTag("row")) {
                    Text("Shadow Box", Modifier.padding(vertical = Space.Small))
                }
            }
        }
        compose.onNodeWithTag("row").assertExists()
        val row = compose.onNodeWithTag("row").getBoundsInRoot()
        val text = compose.onNodeWithText("Shadow Box").getBoundsInRoot()
        assertEven("Room above and below the title", text.top - row.top, row.bottom - text.bottom, 1.dp)
    }

    /** Your Library (issue #497): while chips are hidden off the right edge the row's end blends out, with no arrow; the blend goes at the end. */
    @Test fun moreChipsBlendOutUntilTheEnd() {
        lateinit var scroll: androidx.compose.foundation.ScrollState
        compose.setContent {
            SiansaTheme {
                scroll = androidx.compose.foundation.rememberScrollState()
                Box(Modifier.width(320.dp).testTag("chipRow")) {
                    Row(
                        Modifier.horizontalScroll(scroll).padding(horizontal = Space.Page, vertical = Space.Small),
                        horizontalArrangement = Arrangement.spacedBy(Space.Small),
                    ) { listOf("Playlists", "Music", "Mixes", "Favourites", "Your listening").forEach { app.siansa.ui.LibraryPill(it, active = false) { } } }
                    MoreChipsHint(scroll)
                }
            }
        }
        // The chips' own size: their bounds on screen are clipped, so a chip scrolled out of the row measures 0.
        val pills = compose.onAllNodesWithTag("libraryPill", useUnmergedTree = true).fetchSemanticsNodes().map { it.size }
        assertTrue("One chip height: ${pills.map { it.height }.distinct()}", pills.map { it.height }.distinct().size == 1)
        val row = compose.onNodeWithTag("chipRow").getBoundsInRoot()
        val fade = compose.onNodeWithTag("chipsMoreFade", useUnmergedTree = true).getBoundsInRoot()
        assertEven("The blend ends at the row's end", fade.right, row.right, 1.dp)
        assertTrue("No arrow", compose.onAllNodesWithTag("chipsMore").fetchSemanticsNodes().isEmpty())
        compose.runOnIdle { scroll.dispatchRawDelta(scroll.maxValue.toFloat()) }
        compose.waitForIdle()
        assertTrue("The blend gone at the end", compose.onAllNodesWithTag("chipsMoreFade", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    /**
     * A book's page, laid out like an album's (#626): the cover centred, the words a page's gap from the left edge,
     * and the row of buttons ending in the big Play button a page's gap from the right edge.
     */
    @Test fun bookPageIsLaidOutLikeAnAlbum() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val book = app.siansa.data.Book(id = "b1", title = "A long title", authors = listOf("An author"), narrators = listOf("A reader"), description = "About the book.", durationSec = 3600)
        var scrolled by androidx.compose.runtime.mutableFloatStateOf(0f)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme {
                    Box(Modifier.width(360.dp).testTag("bookHeader")) {
                        app.siansa.ui.BookPageHeader(book, Color.DarkGray, Color.Black, "Audiobook · 1 h", null, scrolledPx = { scrolled }, barPx = { 0f }) {
                            app.siansa.ui.PlayButtonRow { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)); app.siansa.ui.BigPlayButton(true) {} }
                        }
                    }
                }
            }
        }
        val header = compose.onNodeWithTag("bookHeader").getBoundsInRoot()
        val cover = compose.onNodeWithTag("bookCover", useUnmergedTree = true).getBoundsInRoot()
        val words = compose.onNodeWithTag("bookWords", useUnmergedTree = true).getBoundsInRoot()
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        assertEven("The cover is centred", cover.left - header.left, header.right - cover.right, 1.dp)
        assertEven("A page's gap left of the words", words.left - header.left, Space.Page, 1.dp)
        assertEven("A page's gap right of Play", header.right - play.right, Space.Page, 1.dp)
        assertEven("A page's gap between cover and words", words.top - cover.bottom, Space.Page, 1.dp)
        // As the page scrolls the cover shrinks towards the words, which push it up: the gap stays.
        val half = with(compose.density) { ((cover.bottom - cover.top) / 2).toPx() }
        compose.runOnIdle { scrolled = half }
        compose.waitForIdle()
        val smaller = compose.onNodeWithTag("bookCover", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("The cover gets smaller", smaller.right - smaller.left < cover.right - cover.left)
        assertEven("The same gap once scrolled", words.top - smaller.bottom, Space.Page, 1.dp)
    }

    /**
     * The foot of an album's page (#558): the length line, the genres and the labels each a medium gap apart, the
     * page's gap at the left, and the tags a small gap below their heading.
     */
    @Test fun albumFootIsEvenlySpaced() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme {
                    Box(Modifier.width(360.dp).testTag("footBox")) {
                        app.siansa.ui.AlbumFootSection(
                            app.siansa.ui.AlbumFoot(listOf("Pop", "Folk"), listOf("Warner Music Japan"), "Deluxe", "16 songs · 1:05:35"),
                            androidx.navigation.compose.rememberNavController(),
                        )
                    }
                }
            }
        }
        val box = compose.onNodeWithTag("footBox").getBoundsInRoot()
        val length = compose.onNodeWithTag("albumLength", useUnmergedTree = true).getBoundsInRoot()
        val genres = compose.onNodeWithTag("albumGenres", useUnmergedTree = true).getBoundsInRoot()
        val labels = compose.onNodeWithTag("albumLabels", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Page gap at the left", length.left - box.left, Space.Page, 1.dp)
        assertEven("Length to genres", genres.top - length.bottom, Space.Medium, 1.dp)
        assertEven("Genres to labels", labels.top - genres.bottom, Space.Medium, 1.dp)
    }

    /**
     * Home's rows (#560): an album row and a genre row are spaced alike. The first tile starts at the page's edge,
     * the title is the same gap above it, and the tiles are a medium gap apart; album tiles add nothing around them.
     */
    @Test fun albumAndGenreRowsAreSpacedAlike() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme {
                    androidx.compose.foundation.layout.Column(Modifier.width(400.dp)) {
                        Box(Modifier.testTag("albumShelf")) {
                            app.siansa.ui.Shelf("Albums", listOf("a", "b", "c"), key = { it }) { id ->
                                app.siansa.ui.AlbumTile("Album $id", "Artist", null, {}, Modifier.width(150.dp))
                            }
                        }
                        Box(Modifier.testTag("genreShelf")) {
                            app.siansa.ui.Shelf("Genres", listOf("x", "y", "z"), key = { it }) { g ->
                                app.siansa.ui.GradientTile(g, Color.Red to Color.Blue, {}, size = 130.dp)
                            }
                        }
                    }
                }
            }
        }
        val albumBox = compose.onNodeWithTag("albumShelf").getBoundsInRoot()
        val genreBox = compose.onNodeWithTag("genreShelf").getBoundsInRoot()
        val covers = compose.onAllNodesWithTag("albumTileCover", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.left }
        val tiles = compose.onAllNodesWithTag("gradientTileArt", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.left }
        val density = compose.density.density
        fun dp(px: Float) = (px / density).dp
        assertEven("Album row starts at the page's edge", dp(covers[0].left) - albumBox.left, Space.Page, 1.dp)
        assertEven("Genre row starts at the page's edge", dp(tiles[0].left) - genreBox.left, Space.Page, 1.dp)
        assertEven("Gap between albums", dp(covers[1].left - covers[0].right), Space.Medium, 1.dp)
        assertEven("Gap between genres", dp(tiles[1].left - tiles[0].right), Space.Medium, 1.dp)
        assertEven("Title to the row, albums and genres alike", dp(covers[0].top) - albumBox.top, dp(tiles[0].top) - genreBox.top, 1.dp)
    }

    /**
     * Issue #1790: on a page with a header (the cover, Play), the bar doesn't show while the header is on screen, the
     * drag by the edge still scrolls from there, and the bar shows once the songs scroll by.
     */
    @Test fun theBarStaysOffTheHeader() {
        val state = androidx.compose.foundation.lazy.LazyListState()
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ListScrollBox(state, Modifier.height(600.dp).width(360.dp).testTag("edgePage"), top = 0.dp, headerItems = 1) {
                    androidx.compose.foundation.lazy.LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                        item { androidx.compose.material3.Text("Header", Modifier.height(300.dp)) }
                        items(200) { i -> androidx.compose.material3.Text("Row $i", Modifier.height(48.dp)) }
                    }
                }
            }
        }
        // A little way into the header: it's still on screen, so no bar.
        compose.onNodeWithTag("edgePage").performTouchInput {
            down(Offset(width / 2f, height / 2f)); moveBy(Offset(0f, -100f)); moveBy(Offset(0f, -10f))
        }
        compose.waitForIdle()
        assertEquals("Header on screen: ${state.firstVisibleItemIndex}", 0, state.firstVisibleItemIndex)
        assertEquals("No bar over the header", 0, compose.onAllNodesWithTag("scrollHandle").fetchSemanticsNodes().size)
        compose.onNodeWithTag("edgePage").performTouchInput { up() }
        // A drag by the edge from the header still scrolls the list; past the header the bar shows.
        compose.onNodeWithTag("edgePage").performTouchInput {
            down(Offset(width - 10f, 20f))
            repeat(20) { i -> moveTo(Offset(width - 10f, 20f + (height / 2f) * (i + 1) / 20f)) }
        }
        compose.waitForIdle()
        assertTrue("Scrolled past the header: ${state.firstVisibleItemIndex}", state.firstVisibleItemIndex >= 1)
        compose.onNodeWithTag("scrollHandle").assertExists()
        compose.onNodeWithTag("edgePage").performTouchInput { up() }
    }

    /**
     * The scroll bar by the edge (issue #1780): a drag down the right edge of a page, even starting on a row's ⋮, takes
     * the list from its top to its end and shows the bar while the finger drags.
     */
    @Test fun draggingTheRightEdgeScrollsTheWholeList() {
        val state = androidx.compose.foundation.lazy.LazyListState()
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ListScrollBox(state, Modifier.height(600.dp).width(360.dp).testTag("edgePage"), top = 0.dp) {
                    androidx.compose.foundation.lazy.LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                        items(200) { i -> androidx.compose.material3.Text("Row $i", Modifier.height(48.dp)) }
                    }
                }
            }
        }
        compose.onNodeWithTag("edgePage").performTouchInput {
            down(Offset(width - 10f, 20f))
            // To the bottom of the page: the end of the list (issue #1782).
            repeat(40) { i -> moveTo(Offset(width - 10f, 20f + (height - 24f) * (i + 1) / 40f)) }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("scrollHandle").assertExists()
        compose.onNodeWithTag("edgePage").performTouchInput { up() }
        compose.waitForIdle()
        assertTrue("At the end of the list: ${state.firstVisibleItemIndex}", state.firstVisibleItemIndex >= 185)
    }

    /** Issue #1798: an ordinary swipe through the list shows no bar; only a drag by the edge does. */
    @Test fun anOrdinarySwipeShowsNoBar() {
        val state = androidx.compose.foundation.lazy.LazyListState()
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ListScrollBox(state, Modifier.height(600.dp).width(360.dp).testTag("edgePage"), top = 0.dp) {
                    androidx.compose.foundation.lazy.LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                        items(200) { i -> androidx.compose.material3.Text("Row $i", Modifier.height(48.dp)) }
                    }
                }
            }
        }
        compose.onNodeWithTag("edgePage").performTouchInput {
            down(Offset(width / 2f, height - 40f))
            repeat(10) { i -> moveTo(Offset(width / 2f, height - 40f - 40f * (i + 1))) }
        }
        compose.waitForIdle()
        assertTrue("The list moved: ${state.firstVisibleItemIndex}", state.firstVisibleItemIndex >= 1)
        assertEquals("No bar for a swipe", 0, compose.onAllNodesWithTag("scrollHandle").fetchSemanticsNodes().size)
        compose.onNodeWithTag("edgePage").performTouchInput { up() }
        compose.waitForIdle()
        assertEquals("Nor after it", 0, compose.onAllNodesWithTag("scrollHandle").fetchSemanticsNodes().size)
    }

    /**
     * Issue #1782: a drag by the edge that starts halfway down the page, with the list already partway in, still reaches
     * the end of the list by the bottom of the page.
     */
    @Test fun aDragStartedHalfwayDownStillReachesTheEnd() {
        val state = androidx.compose.foundation.lazy.LazyListState(firstVisibleItemIndex = 40)
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ListScrollBox(state, Modifier.height(600.dp).width(360.dp).testTag("edgePage"), top = 0.dp) {
                    androidx.compose.foundation.lazy.LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                        items(200) { i -> androidx.compose.material3.Text("Row $i", Modifier.height(48.dp)) }
                    }
                }
            }
        }
        compose.onNodeWithTag("edgePage").performTouchInput {
            down(Offset(width - 10f, height / 2f))
            repeat(30) { i -> moveTo(Offset(width - 10f, height / 2f + (height / 2f - 4f) * (i + 1) / 30f)) }
            up()
        }
        compose.waitForIdle()
        assertTrue("At the end of the list: ${state.firstVisibleItemIndex}", state.firstVisibleItemIndex >= 185)
    }

    /** Your Library (issue #374): the quick-scroll handle is centred in its bar and reaches both ends. */
    @Test fun fastScrollHandleIsCentredAndReachesTheEnds() {
        var at by mutableFloatStateOf(0f)
        compose.setContent {
            SiansaTheme {
                Box(Modifier.height(300.dp)) { FastScrollBar(fraction = at, labelAt = { null }, onScroll = { }) }
            }
        }
        val bar = compose.onNodeWithTag("fastScroll").getBoundsInRoot()
        var thumb = compose.onNodeWithTag("fastScrollThumb", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Handle left and right", thumb.left - bar.left, bar.right - thumb.right, 1.dp)
        assertEven("Handle at the top", thumb.top, bar.top, 1.dp)
        at = 1f
        compose.waitForIdle()
        thumb = compose.onNodeWithTag("fastScrollThumb", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Handle at the bottom", thumb.bottom, bar.bottom, 1.dp)
    }

    /** Your Library's quick-scroll handle: while held, the thumb's middle (and the bubble) is right under the finger. */
    @Test fun fastScrollThumbSitsUnderTheFinger() {
        var asked = -1f
        compose.setContent {
            SiansaTheme {
                Box(Modifier.height(400.dp)) { FastScrollBar(fraction = 0f, labelAt = { "Mar 2025" }, onScroll = { asked = it }) }
            }
        }
        val bar = compose.onNodeWithTag("fastScroll").getBoundsInRoot()
        for (share in listOf(0.25f, 0.5f, 0.75f)) {
            asked = -1f
            compose.onNodeWithTag("fastScroll").performTouchInput { down(Offset(width / 2f, height * share)) }
            compose.waitForIdle()
            val thumb = compose.onNodeWithTag("fastScrollThumb", useUnmergedTree = true).getBoundsInRoot()
            val finger = bar.top + (bar.bottom - bar.top) * share
            assertEven("Thumb under the finger at $share", (thumb.top + thumb.bottom) / 2, finger, 1.dp)
            // The list goes where the thumb says: the thumb's top over the room it moves in.
            val shows = (thumb.top - bar.top) / ((bar.bottom - bar.top) - (thumb.bottom - thumb.top))
            assertEquals("The list goes where the thumb shows at $share", shows, asked, 0.01f)
            compose.onNodeWithTag("fastScroll").performTouchInput { up() }
            compose.waitForIdle()
        }
    }

    /** A page's bar by the edge: while a finger drags the edge, the thumb's middle follows the finger exactly. */
    @Test fun edgeThumbSitsUnderTheFinger() {
        val state = androidx.compose.foundation.lazy.LazyListState(firstVisibleItemIndex = 40)
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ListScrollBox(state, Modifier.height(600.dp).width(360.dp).testTag("edgePage"), top = 0.dp) {
                    androidx.compose.foundation.lazy.LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                        items(200) { i -> androidx.compose.material3.Text("Row $i", Modifier.height(48.dp)) }
                    }
                }
            }
        }
        val page = compose.onNodeWithTag("edgePage").getBoundsInRoot()
        compose.onNodeWithTag("edgePage").performTouchInput {
            down(Offset(width - 10f, height * 0.3f))
            repeat(10) { i -> moveTo(Offset(width - 10f, height * (0.3f + 0.03f * (i + 1)))) }
        }
        compose.waitForIdle()
        val thumb = compose.onNodeWithTag("scrollThumb", useUnmergedTree = true).getBoundsInRoot()
        val finger = page.top + (page.bottom - page.top) * 0.6f
        assertEven("Thumb under the finger", (thumb.top + thumb.bottom) / 2, finger, 1.dp)
        compose.onNodeWithTag("edgePage").performTouchInput { up() }
    }

    /**
     * A single's page (issue #723): scrolled to its end, its title comes up under the title bar like a long album's,
     * with no empty band left where the cover was. The spare room goes below its one song.
     */
    @Test fun aShortAlbumScrollsItsCoverAway() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val song = app.siansa.data.Song(id = "single-1", title = "The only song", artist = "Sunborn", album = "A single")
        compose.setContent {
            // The page's song rows need the navigation controller and the snackbar too (their ⋮ menu, "Added to the
            // queue"): without them the app crashes.
            val nav = androidx.navigation.compose.rememberNavController()
            androidx.compose.runtime.CompositionLocalProvider(
                app.siansa.ui.LocalGraph provides graph,
                app.siansa.ui.LocalNav provides nav,
                app.siansa.ui.LocalSnack provides androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() },
            ) {
                SiansaTheme {
                    app.siansa.ui.CollectionPage(
                        nav = nav,
                        title = "A single",
                        color = androidx.compose.ui.graphics.Color(0xFF3A3A44),
                        songs = listOf(song),
                        cover = { m -> Box(m.background(androidx.compose.ui.graphics.Color.Gray)) },
                        header = { androidx.compose.material3.Text("Sunborn") },
                        numbered = true,
                    )
                }
            }
        }
        compose.waitForIdle()
        // To the end of the page: the room after the song.
        compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performScrollToIndex(2)
        compose.waitForIdle()
        val bar = compose.onNodeWithTag("fadingTitleBar").getBoundsInRoot()
        // The page's own title has gone up under the title bar, whose title is in its middle (the glass bar), and what was under it comes up under the bar, with no empty band where the cover was.
        val inBar = compose.onNodeWithTag("barTitle", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("The bar's title is inside the bar: $inBar in $bar", inBar.top >= bar.top && inBar.bottom <= bar.bottom)
        val screen = compose.onRoot().getBoundsInRoot()
        assertEven("The bar's title in the middle", (inBar.left + inBar.right) / 2, (screen.left + screen.right) / 2, 1.dp)
        // (Scrolled right off the page it isn't there at all.)
        compose.onAllNodesWithTag("collectionTitle", useUnmergedTree = true).fetchSemanticsNodes().forEach { own ->
            val bottom = with(compose.density) { own.boundsInRoot.bottom.toDp() }
            assertTrue("The page's own title is under the bar: its bottom at ${bottom.value} dp, bar to ${bar.bottom.value} dp", bottom <= bar.bottom + 1.dp)
        }
        val byline = with(compose.density) { compose.onNodeWithText("Sunborn").fetchSemanticsNode().boundsInRoot.top.toDp() }
        assertTrue("What was under the title comes up under the bar: ${byline.value} dp vs bar ${bar.bottom.value} dp",
            byline - bar.bottom <= Space.Section * 2)
        compose.onNodeWithText("The only song").assertIsDisplayed()
    }

    /**
     * An album's page as it scrolls: the title pushes the cover up, a page's gap between them at every step, while the
     * cover gets smaller; the title never crosses it. The buttons fade out only at the title bar.
     */
    @Test fun theTitleNeverCrossesTheCoverAsThePageScrolls() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val songs = (1..40).map { app.siansa.data.Song(id = "c-$it", title = "Song $it", artist = "Artist", album = "Album") }
        compose.setContent {
            val nav = androidx.navigation.compose.rememberNavController()
            androidx.compose.runtime.CompositionLocalProvider(
                app.siansa.ui.LocalGraph provides graph,
                app.siansa.ui.LocalNav provides nav,
                app.siansa.ui.LocalSnack provides androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() },
            ) {
                SiansaTheme {
                    app.siansa.ui.CollectionPage(
                        nav = nav,
                        title = "Album",
                        color = Color(0xFF3A3A44),
                        songs = songs,
                        cover = { m -> Box(m.background(Color.Gray)) },
                        header = { androidx.compose.material3.Text("Artist") },
                    )
                }
            }
        }
        compose.waitForIdle()
        val list = compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
        val whole = compose.onNodeWithTag("collectionCover", useUnmergedTree = true).getBoundsInRoot()
        val step = with(compose.density) { ((whole.bottom - whole.top) / 6).toPx() }
        var last = whole.right - whole.left
        repeat(4) { i ->
            list.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, step) }
            compose.waitForIdle()
            val cover = compose.onNodeWithTag("collectionCover", useUnmergedTree = true).getBoundsInRoot()
            val title = compose.onNodeWithTag("collectionTitle", useUnmergedTree = true).getBoundsInRoot()
            assertEven("The gap between cover and title, step ${i + 1}", title.top - cover.bottom, Space.Page, 1.dp)
            assertTrue("The cover gets smaller, step ${i + 1}", cover.right - cover.left < last)
            last = cover.right - cover.left
        }
        // The buttons are still there, so there's no empty place, and fade out as they go under the title bar.
        val dock = compose.onNodeWithTag("playDock").getBoundsInRoot()
        val bar = compose.onNodeWithTag("fadingTitleBar").getBoundsInRoot()
        val under = with(compose.density) { (dock.top - bar.bottom + 50.dp).toPx() }
        list.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, under) }
        compose.waitForIdle()
        // Gone for a screen reader too: the merged tree is the one it reads (the unmerged one still lists hidden parts).
        compose.onAllNodesWithTag("playDock").assertCountEquals(0)
    }

    /**
     * A genre's page: nothing on its cover; under it the song count, centred, then the dock: + at the left, the heart
     * beside Play, Play (its radio) in the middle of the screen; and once that has scrolled under the title bar, the bar
     * has neither (no Play and no heart up there), only the genre's name in its middle.
     */
    @Test fun aGenresPlayIsInTheDockAndNeitherGoesToTheBar() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val songs = (1..40).map { app.siansa.data.Song(id = "g-$it", title = "Song $it", artist = "Artist", album = "Album") }
        compose.setContent {
            val nav = androidx.navigation.compose.rememberNavController()
            androidx.compose.runtime.CompositionLocalProvider(
                app.siansa.ui.LocalGraph provides graph,
                app.siansa.ui.LocalNav provides nav,
                app.siansa.ui.LocalSnack provides androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() },
            ) {
                SiansaTheme {
                    app.siansa.ui.CollectionPage(
                        nav = nav,
                        title = "Halftime",
                        color = androidx.compose.ui.graphics.Color(0xFF7A1F2B),
                        songs = songs,
                        cover = { m -> Box(m.background(androidx.compose.ui.graphics.Color.Gray).testTag("genreCover")) },
                        header = { app.siansa.ui.CollectionByline(null, null, null, "2,000 songs") },
                        showTitle = false,
                        playAs = { },
                        playColour = androidx.compose.ui.graphics.Color(0xFFE53935),
                        rowExtras = { Box(Modifier.size(Space.Section).testTag("pageHeartStandIn")) },
                    )
                }
            }
        }
        compose.waitForIdle()
        val cover = compose.onNodeWithTag("genreCover").getBoundsInRoot()
        val radio = compose.onNodeWithTag("genrePlayButton").getBoundsInRoot()
        val heart = compose.onNodeWithTag("pageHeartStandIn").getBoundsInRoot()
        val screen = compose.onRoot().getBoundsInRoot()
        val plus = compose.onNodeWithTag("pagePlus").getBoundsInRoot()
        val count = compose.onNodeWithText("2,000 songs").getBoundsInRoot()
        assertTrue("The count under the cover", count.top >= cover.bottom)
        assertTrue("The dock under the count", radio.top >= count.bottom - 0.5.dp)
        assertEven("Play in the middle of the screen", (radio.left + radio.right) / 2, (screen.left + screen.right) / 2, 1.dp)
        assertTrue("+, Play, then the heart", plus.right <= radio.left + 0.5.dp && radio.right <= heart.left + 0.5.dp)
        assertEven("The heart level with Play", (heart.top + heart.bottom) / 2, (radio.top + radio.bottom) / 2, 1.dp)
        assertEven("The count over Play's middle", (count.left + count.right) / 2, (radio.left + radio.right) / 2, 1.dp)
        compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performScrollToIndex(20)
        compose.waitForIdle()
        compose.onAllNodesWithTag("barPlayButton").assertCountEquals(0)
        val bar = compose.onNodeWithTag("fadingTitleBar").getBoundsInRoot()
        val inBar = compose.onNodeWithTag("barTitle", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("The genre's name inside the bar: $inBar in $bar", inBar.top >= bar.top && inBar.bottom <= bar.bottom)
        assertEven("The genre's name in the middle", (inBar.left + inBar.right) / 2, (screen.left + screen.right) / 2, 1.dp)
    }

    /**
     * A mix's page with the cover Siansa Beats drew: its name is on the cover, as on its card, with what's said of the mix
     * straight under it; opened from a row with the names under the pictures, it's the title between the two. Once either way,
     * as far under the cover.
     */
    @Test fun aMixesNameIsOnItsCoverOrUnderIt() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val name = "Kickdrum Freeway Relay"
        val said = "Relentless bass and rolling breaks"
        val songs = (1..20).map { app.siansa.data.Song(id = "mix-$it", title = "Song $it", artist = "Artist", album = "Album") }
        for (on in listOf(true, false)) {
            val mix = app.siansa.data.Mix("beats-on-$on", "beats-daily-1", java.time.LocalDate.now().toString(), name, said, "", songs, System.currentTimeMillis(), aiNamed = false)
            kotlinx.coroutines.runBlocking { graph.mixes.save(mix) }
            app.siansa.ui.MixPictures.note(mix.id, app.siansa.data.PictureStyle.BEATS, app.siansa.net.BeatsCovers.idOf("api/mixes/cover/flow-1?user=max&v=1", named = true), named = on)
        }
        var opened by androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            val nav = androidx.navigation.compose.rememberNavController()
            androidx.compose.runtime.CompositionLocalProvider(
                app.siansa.ui.LocalGraph provides graph,
                app.siansa.ui.LocalNav provides nav,
                app.siansa.ui.LocalSnack provides androidx.compose.runtime.remember { androidx.compose.material3.SnackbarHostState() },
                app.siansa.ui.LocalCoverDraw provides { _, _, modifier, _, _ -> Box(modifier.background(Color.Gray)) },
            ) {
                SiansaTheme { androidx.compose.runtime.key(opened) { app.siansa.ui.MixScreen(nav, "beats-on-$opened") } }
            }
        }
        /** Where [text] is on the page: once, not counting the title bar's. */
        fun once(text: String): androidx.compose.ui.unit.DpRect {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(said).fetchSemanticsNodes().isNotEmpty() }
            val there = compose.onAllNodes(androidx.compose.ui.test.hasText(text) and androidx.compose.ui.test.hasTestTag("barTitle").not(), useUnmergedTree = true)
            there.assertCountEquals(1)
            return there[0].getBoundsInRoot()
        }
        fun cover() = compose.onNodeWithTag("cardPicture-discs", useUnmergedTree = true).getBoundsInRoot()

        val line = once(said)
        val written = once(name)
        assertTrue("The name on the cover: $written on ${cover()}", written.top >= cover().top && written.bottom <= cover().bottom)
        assertEven("What's said of the mix, under the cover", line.top - cover().bottom, Space.Page, 1.dp)
        opened = false
        compose.waitForIdle()
        assertTrue("What's said of the mix, under the title", once(said).top >= once(name).bottom)
        assertEven("The title, under the cover", once(name).top - cover().bottom, Space.Page, 1.dp)
    }
}
