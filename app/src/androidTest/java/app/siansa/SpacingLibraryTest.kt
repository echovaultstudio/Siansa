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
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siansa.data.AlbumCategory
import app.siansa.ui.CollectionByline
import app.siansa.ui.FastScrollBar
import app.siansa.ui.MoreChipsHint
import app.siansa.ui.ReleaseTypeTabs
import app.siansa.ui.SectionTitle
import app.siansa.ui.SiansaTheme
import app.siansa.ui.Space
import app.siansa.ui.TABS_GAP
import app.siansa.ui.lastPlayedLine
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import org.junit.runner.RunWith

/** Even spacing, measured on a real screen: Your Library, artist, album, playlist and book pages, album grids, song rows and Downloads. Shared setup in [SpacingCheck]. */
@RunWith(AndroidJUnit4::class)
class SpacingLibraryTest : SpacingCheck() {
    /**
     * Artist page (issue #1029): the release types are tabs, the chosen one's line inside the row's own room, and with
     * many types, the chosen one is scrolled into view.
     */
    @Test fun releaseTypeTabsShowTheChosenOneOfMany() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    ReleaseTypeTabs(AlbumCategory.entries.toList(), AlbumCategory.OTHER) { }
                    // Not "Other releases": the chosen tab says that too.
                    SectionTitle("Releases", top = TABS_GAP)
                }
            }
        }
        compose.waitForIdle()
        val row = compose.onNodeWithTag("releaseTypeTabs").getBoundsInRoot()
        val chosen = compose.onNodeWithTag("releaseTypeTabChosen").getBoundsInRoot()
        assertTrue("the chosen tab is in view: $chosen in $row", chosen.left >= row.left && chosen.right <= row.right)
        assertTrue("the tabs are easy to tap: ${row.bottom - row.top}", row.bottom - row.top >= 44.dp)
        val title = compose.onNodeWithText("Releases").getBoundsInRoot()
        assertTrue("the heading comes under the tabs", title.top >= row.bottom)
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
                app.siansa.ui.ActionButtons(enabled = true, onQueue = {}, download = {}, onSimilar = {}, onShuffle = {}, onPlay = {})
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
     * Album page (the owner's layout, 7 Nov): the plus right in line with the details above, download beside it; similar
     * albums, shuffle and Play to the right, Play at the row's end; all on one line; nothing under Play.
     */
    @Test fun albumBarLinesUp() {
        compose.setContent {
            SiansaTheme {
                Column {
                    Text("Album · 2019", Modifier.testTag("details"))
                    app.siansa.ui.ActionButtons(
                        enabled = true, onQueue = {}, onSimilar = {}, onShuffle = {}, onPlay = {}, albumBar = true,
                        download = { androidx.compose.foundation.layout.Box(Modifier.size(48.dp).testTag("download")) },
                        resume = app.siansa.ui.PlayResume(7, "8") to 12,
                        onAddToPlaylist = {},
                        rowExtras = { androidx.compose.foundation.layout.Box(Modifier.size(48.dp).testTag("heart")) },
                    )
                }
            }
        }
        val details = compose.onNodeWithTag("details").getBoundsInRoot()
        val plus = compose.onNodeWithTag("albumAddToPlaylist").getBoundsInRoot()
        val similar = compose.onNodeWithTag("findSimilarAlbums").getBoundsInRoot()
        val shuffle = compose.onNodeWithTag("shuffleAll", useUnmergedTree = true).getBoundsInRoot()
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        // The plus's circle (ICON_SIZE, centred on the button, with 2 of its drawing's 24 units round it) starts where the
        // text above starts. From the button's middle: its bounds are the 40 dp button, not the 48 dp touch area.
        assertEven("The plus in line with the details", (plus.left + plus.right) / 2 - app.siansa.ui.ICON_SIZE / 2 + app.siansa.ui.ICON_SIZE * 2 / 24, details.left, 1.dp)
        val line = (play.top + play.bottom) / 2
        listOf(plus, similar, shuffle).forEach { assertEven("On Play's middle line", (it.top + it.bottom) / 2, line, 1.dp) }
        // The album's heart beside Download (the owner, 14 Nov): as far from it as Download is from the plus.
        val download = compose.onNodeWithTag("download").getBoundsInRoot()
        val heart = compose.onNodeWithTag("heart").getBoundsInRoot()
        assertEven("The heart on Play's middle line", (heart.top + heart.bottom) / 2, line, 1.dp)
        assertEven("Plus to Download as Download to the heart", (download.left + download.right) / 2 - (plus.left + plus.right) / 2, (heart.left + heart.right) / 2 - (download.left + download.right) / 2, 1.dp)
        assertTrue("The heart stays left of Similar albums", heart.right <= similar.left + 0.5.dp)
        assertTrue("Similar, shuffle, then Play, left to right", similar.right <= shuffle.left + 0.5.dp && shuffle.right <= play.left + 0.5.dp)
        assertTrue("Nothing hangs under Play", compose.onAllNodesWithTag("playFrom").fetchSemanticsNodes().isEmpty())
    }

    /**
     * The album's ⊕ (issue #1331): its plus opens the sheet and Download is in there, so the heart comes straight after
     * the plus, as far from it as it was from Download; and the sheet's one-line lines are all as tall, with no gaps between lines.
     */
    @Test fun albumSheetAndItsBarLineUp() {
        compose.setContent {
            SiansaTheme {
                Column {
                    app.siansa.ui.ActionButtons(
                        enabled = true, onQueue = {}, onSimilar = {}, onShuffle = {}, onPlay = {}, albumBar = true,
                        download = { androidx.compose.foundation.layout.Box(Modifier.size(48.dp).testTag("download")) },
                        onAddToPlaylist = {}, plusOpensSheet = true,
                        rowExtras = { androidx.compose.foundation.layout.Box(Modifier.size(48.dp).testTag("heart")) },
                    )
                    androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, _, _ -> androidx.compose.foundation.layout.Box(m) }) {
                        app.siansa.ui.AlbumActions(
                            app.siansa.data.Album("al1", "Glass Rivers", "Halden Vale", year = 2021), 12, stars = 3,
                            download = app.siansa.ui.AlbumDownload(false, 0, 12),
                            onRate = {}, onPlayNext = {}, onQueue = {}, onPlaylist = {}, onDownload = {}, onClearImages = {},
                        )
                    }
                }
            }
        }
        assertTrue("No Download on the bar", compose.onAllNodesWithTag("download").fetchSemanticsNodes().isEmpty())
        val plus = compose.onNodeWithTag("albumAddToPlaylist").getBoundsInRoot()
        val heart = compose.onNodeWithTag("heart").getBoundsInRoot()
        assertTrue("The heart right after the plus", heart.left >= plus.right - 0.5.dp && heart.left - plus.right < 24.dp)
        val lines = listOf("albumPlayNext", "albumQueue", "albumPlaylist", "albumDownload").map { compose.onNodeWithTag(it).getBoundsInRoot() }
        // The one-line lines are all as tall; Download has a note under it, so it's a two-line line and taller.
        val height = lines[0].bottom - lines[0].top
        lines.take(3).forEach { assertEven("The sheet's one-line lines as tall", it.bottom - it.top, height, 1.dp) }
        assertTrue("Download, with its note, at least as tall", lines[3].bottom - lines[3].top >= height - 0.5.dp)
        lines.zipWithNext().forEach { (a, b) -> assertEven("No gap between lines", b.top, a.bottom, 1.dp) }
        val stars = compose.onNodeWithTag("albumStars").getBoundsInRoot()
        val row = compose.onNodeWithTag("albumRating").getBoundsInRoot()
        assertEven("The stars in the middle of their line", (stars.top + stars.bottom) / 2, (row.top + row.bottom) / 2, 1.dp)
    }

    /** Album page (issue #240): room under the big Play button before the first song, marked when it's playing. */
    @Test fun roomBelowThePlayButton() {
        compose.setContent {
            SiansaTheme {
                Column {
                    app.siansa.ui.ActionButtons(enabled = true, onQueue = {}, download = {}, onSimilar = {}, onShuffle = {}, onPlay = {})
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

    /**
     * Liked songs and playlists (issue #257; the owner, 10 Nov: the arrows and menu of Your Library, not chips): the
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
     * A song's card (issue #1771): holding the row opens it, with a buzz first (issue #1794), and so does its ⋮.
     */
    @Test fun holdingASongOrItsDotsOpensItsCard() {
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
                SiansaTheme { Column { app.siansa.ui.SongRow(song, onClick = {}, showCover = false) } }
            }
        }
        compose.onNodeWithText("Harbour Lights", useUnmergedTree = true).performTouchInput { longClick() }
        compose.waitForIdle()
        assertTrue("A buzz on the hold: $buzzes", androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress in buzzes)
        val afterHold = buzzes.size
        compose.onNodeWithTag("songCard").assertExists()
        compose.onNodeWithTag("songPlayNext", useUnmergedTree = true).assertExists()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
        assertEquals("Closed", 0, compose.onAllNodesWithTag("songCard").fetchSemanticsNodes().size)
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

    /**
     * Artist page (the owner's layout, 9 Nov): the heart on the left, its drawing in line with the text above; Radio,
     * Shuffle and Play on the right, side by side; all on Play's middle line.
     */
    @Test fun artistBarLinesUp() {
        compose.setContent {
            SiansaTheme {
                Column {
                    Text("12 releases · 140 songs", Modifier.testTag("details"))
                    app.siansa.ui.ArtistButtons(
                        heart = { m -> app.siansa.ui.FavouriteHeart(on = false, modifier = m, iconSize = 28.dp) { } },
                        onRadio = {}, onShuffle = {}, playing = false, onPlay = {},
                    )
                }
            }
        }
        val details = compose.onNodeWithTag("details").getBoundsInRoot()
        val heart = compose.onNodeWithTag("favouriteArtist").getBoundsInRoot()
        val radio = compose.onNodeWithTag("artistRadio").getBoundsInRoot()
        val shuffle = compose.onNodeWithTag("shuffleAll").getBoundsInRoot()
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        // The heart's drawing (ICON_SIZE, centred on the 40 dp button, with 2 of its 24 units round it) starts where the
        // text above starts.
        assertEven("The heart in line with the details", (heart.left + heart.right) / 2 - app.siansa.ui.ICON_SIZE / 2 + app.siansa.ui.ICON_SIZE * 2 / 24, details.left, 1.dp)
        val line = (play.top + play.bottom) / 2
        listOf(heart, radio, shuffle).forEach { assertEven("On Play's middle line", (it.top + it.bottom) / 2, line, 1.dp) }
        assertTrue("Radio, shuffle, then Play, left to right", radio.right <= shuffle.left + 0.5.dp && shuffle.right <= play.left + 0.5.dp)
        assertTrue("Radio right next to Shuffle (${(shuffle.left - radio.right).value} dp)", shuffle.left - radio.right <= Space.Small + 0.5.dp)
    }

    /**
     * Artist page (the owner, 14 Nov): the release types are a bar of pills like Your Library's, starting at the page's
     * edge, close under the buttons; with more than fit, the › that scrolls on is centred under Play.
     */
    @Test fun releaseTypesMoreIsUnderPlay() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    Column(Modifier.padding(horizontal = Space.Page)) {
                        app.siansa.ui.ArtistButtons(
                            heart = { m -> app.siansa.ui.FavouriteHeart(on = false, modifier = m, iconSize = 28.dp) { } },
                            onRadio = {}, onShuffle = {}, playing = false, onPlay = {}, below = Space.Tight,
                        )
                    }
                    ReleaseTypeTabs(AlbumCategory.entries.toList(), null, moreInset = app.siansa.ui.ARTIST_MORE_INSET) { }
                }
            }
        }
        compose.waitForIdle()
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        val more = compose.onNodeWithTag("releaseTypesMore").getBoundsInRoot()
        val first = compose.onAllNodesWithTag("releaseTypeTabChosen")[0].getBoundsInRoot()
        assertEven("The › centred under Play", (more.left + more.right) / 2, (play.left + play.right) / 2, 1.dp)
        assertEven("The first pill at the page's edge", first.left, Space.Page, 1.dp)
        // 4 under the buttons, 4 of the bar's, and 6 of the pill's 48 dp touch area round its 36: 14 (the mockup had 12).
        assertEven("The pills close under the buttons", first.top - play.bottom, Space.Medium + 2.dp, 1.dp)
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

    /** Your Library (issue #497): a › shows while chips are hidden off the right edge, centred in the row, and goes at the end. */
    @Test fun moreChipsHintShowsUntilTheEnd() {
        lateinit var scroll: androidx.compose.foundation.ScrollState
        compose.setContent {
            SiansaTheme {
                scroll = androidx.compose.foundation.rememberScrollState()
                Box(Modifier.width(320.dp).testTag("chipRow")) {
                    Row(
                        Modifier.horizontalScroll(scroll).padding(horizontal = Space.Page, vertical = Space.Small),
                        horizontalArrangement = Arrangement.spacedBy(Space.Small),
                    ) { listOf("Playlists", "Music", "Mixes", "Favourites", "Your listening").forEach { FilterChip(selected = false, onClick = {}, label = { Text(it) }) } }
                    MoreChipsHint(scroll)
                }
            }
        }
        val row = compose.onNodeWithTag("chipRow").getBoundsInRoot()
        val more = compose.onNodeWithTag("chipsMore").getBoundsInRoot()
        assertEven("› centred in the row", more.top - row.top, row.bottom - more.bottom, 1.dp)
        compose.runOnIdle { scroll.dispatchRawDelta(scroll.maxValue.toFloat()) }
        compose.waitForIdle()
        assertTrue("› gone at the end", compose.onAllNodesWithTag("chipsMore").fetchSemanticsNodes().isEmpty())
    }

    /**
     * Your Library (#521): chips stay at full size; on a narrow phone the › button sits in its own clear space at the
     * row's end, no chip under it, and the fade's clear part is as wide as the button plus its edge.
     */
    @Test fun moreButtonSitsInClearSpaceAfterTheChips() {
        lateinit var scroll: androidx.compose.foundation.ScrollState
        compose.setContent {
            SiansaTheme {
                scroll = androidx.compose.foundation.rememberScrollState()
                Box(Modifier.width(360.dp).testTag("fitRow")) {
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
        val density = compose.density.density
        fun dp(px: Float) = (px / density).dp
        // Full size: the text keeps its 14 sp height, so the chips are as tall as a lone full-size chip.
        val tall = pills.map { dp(it.height.toFloat()) }.distinct()
        assertTrue("One chip height: $tall", tall.size == 1)
        val more = compose.onNodeWithTag("chipsMore").getBoundsInRoot()
        val fade = compose.onNodeWithTag("chipsMoreFade", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("Button inside the fade's clear half", more.left >= fade.left + (fade.right - fade.left) * 0.45f)
        val row = compose.onNodeWithTag("fitRow").getBoundsInRoot()
        assertEven("Button centred in the row", more.top - row.top, row.bottom - more.bottom, 1.dp)
    }

    /**
     * A book's page, laid out like an album's (#626): the cover centred, the words a page's gap from the left edge,
     * and the row of buttons ending in the big Play button a page's gap from the right edge.
     */
    @Test fun bookPageIsLaidOutLikeAnAlbum() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val book = app.siansa.data.Book(id = "b1", title = "A long title", authors = listOf("An author"), narrators = listOf("A reader"), description = "About the book.", durationSec = 3600)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme {
                    Box(Modifier.width(360.dp).testTag("bookHeader")) {
                        app.siansa.ui.BookPageHeader(book, Color.DarkGray, Color.Black, "Audiobook · 1 h", null) {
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
        // The page's own title has gone up under the title bar, whose title is in its middle (the glass bar, the
        // owner, 15 Nov), and what was under it comes up under the bar, with no empty band where the cover was.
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
     * A genre's page (the owner, 10 Nov): nothing on its cover; under it one row with the song count at the page
     * margin and the heart beside the radio at the right margin, the heart level with the radio; and once that row has
     * scrolled under the title bar, the bar has neither (the owner, 15 Nov: no Play and no heart up there), only the
     * genre's name in its middle.
     */
    @Test fun aGenresRadioSitsBesideItsHeartAndNeitherGoesToTheBar() {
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
                        header = { },
                        showTitle = false,
                        playAs = { },
                        radioColour = androidx.compose.ui.graphics.Color(0xFFE53935),
                        radioRow = {
                            Box(Modifier.weight(1f)) { app.siansa.ui.CollectionByline(null, null, null, "2,000 songs") }
                            Box(Modifier.size(Space.Section).testTag("pageHeartStandIn"))
                            androidx.compose.foundation.layout.Spacer(Modifier.width(Space.Small))
                        },
                    )
                }
            }
        }
        compose.waitForIdle()
        val cover = compose.onNodeWithTag("genreCover").getBoundsInRoot()
        val radio = compose.onNodeWithTag("genreRadioButton").getBoundsInRoot()
        val heart = compose.onNodeWithTag("pageHeartStandIn").getBoundsInRoot()
        val screen = compose.onRoot().getBoundsInRoot()
        assertTrue("The radio under the cover, not on it: $radio, cover $cover", radio.top >= cover.bottom)
        assertEven("The radio at the page margin", screen.right - radio.right, Space.Page, 1.dp)
        assertEven("The heart a step left of the radio", radio.left - heart.right, Space.Small, 1.dp)
        assertEven("The heart level with the radio", (heart.top + heart.bottom) / 2, (radio.top + radio.bottom) / 2, 1.dp)
        val count = compose.onNodeWithText("2,000 songs").getBoundsInRoot()
        assertEven("The count at the page margin", count.left - screen.left, Space.Page, 1.dp)
        assertEven("The count level with the radio", (count.top + count.bottom) / 2, (radio.top + radio.bottom) / 2, 1.dp)
        compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performScrollToIndex(20)
        compose.waitForIdle()
        compose.onAllNodesWithTag("barPlayButton").assertCountEquals(0)
        val bar = compose.onNodeWithTag("fadingTitleBar").getBoundsInRoot()
        val inBar = compose.onNodeWithTag("barTitle", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("The genre's name inside the bar: $inBar in $bar", inBar.top >= bar.top && inBar.bottom <= bar.bottom)
        assertEven("The genre's name in the middle", (inBar.left + inBar.right) / 2, (screen.left + screen.right) / 2, 1.dp)
    }
}
