package app.siansa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.layout.size
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siansa.ui.SiansaTheme
import app.siansa.ui.Space
import app.siansa.ui.StateButton
import app.siansa.ui.biggestSquare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Even spacing, measured on a real screen: Now playing, the queue's mix, playing on a speaker and the audiobook player. Shared setup in [SpacingCheck]. */
@RunWith(AndroidJUnit4::class)
class SpacingPlayerTest : SpacingCheck() {
    /** A pixel of a page drawn at a quarter of its size ([playerPage]), in that page's dp: places are rounded to whole ones. */
    private val onePixel = 2.dp

    /** Now playing's ⋮ menu: every row the same height, so the list reads evenly. */
    @Test fun menuRowsAreOneHeight() {
        assertEven("Menu rows", app.siansa.ui.MENU_ROW_HEIGHT, 48.dp, tolerance = 0.dp)
    }

    /**
     * Star ratings (issue #1043): in About this song the line under the stars has the same gap above and below, and
     * "Rate" in the menu is a row as tall as the others.
     */
    @Test fun theStarsAreEvenlySpaced() {
        compose.setContent {
            androidx.compose.material3.MaterialTheme(colorScheme = app.siansa.ui.playerColors()) {
                Column(Modifier.width(296.dp)) {
                    app.siansa.ui.AboutRating(4, line = true) { }
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(24.dp).testTag("cells"))
                    app.siansa.ui.RateRow(4) { }
                }
            }
        }
        val row = compose.onNodeWithTag("aboutRating").getBoundsInRoot()
        val line = compose.onNodeWithTag("aboutRatingLine").getBoundsInRoot()
        val cells = compose.onNodeWithTag("cells").getBoundsInRoot()
        assertEven("The line under the stars", line.top - row.bottom, cells.top - line.bottom, tolerance = 1.dp)
        val rate = compose.onNodeWithTag("rateRow").getBoundsInRoot()
        assertEven("Rate, as tall as a menu row", rate.bottom - rate.top, app.siansa.ui.MENU_ROW_HEIGHT, tolerance = 1.dp)
    }

    /**
     * Now playing's second page: the thin line sits evenly between the artist and the song, and both start at the
     * page's left edge with no box round them.
     */
    @Test fun theLineSitsEvenlyBetweenTheArtistAndTheSong() {
        compose.setContent {
            androidx.compose.material3.MaterialTheme(colorScheme = app.siansa.ui.playerColors()) {
                app.siansa.ui.PlayerInfoPanes(
                    app.siansa.ui.ArtistInfo("The Quiet Tide", null, "9 albums", "A band from a harbour town. ".repeat(20)),
                    app.siansa.ui.SongInfo(listOf("Format" to "FLAC", "Plays" to "212"), stars = null, stream = null),
                    Modifier.width(296.dp).height(600.dp),
                )
            }
        }
        val artist = compose.onNodeWithTag("aboutArtist").getBoundsInRoot()
        val line = compose.onNodeWithTag("playerInfoLine").getBoundsInRoot()
        val song = compose.onNodeWithTag("aboutSong").getBoundsInRoot()
        assertEven("The line, from the artist and from the song", line.top - artist.bottom, song.top - line.bottom, tolerance = 1.dp)
        assertEven("The gap is a page step", line.top - artist.bottom, app.siansa.ui.Space.Page, tolerance = 1.dp)
        assertEven("Their left edges", artist.left, song.left, tolerance = 0.dp)
    }

    /** File → Playing (issue #1038): one box, its two sides one height, with the same room inside it all round. */
    @Test fun fileAndPlayingAreEvenlySpaced() {
        compose.setContent {
            androidx.compose.material3.MaterialTheme(colorScheme = app.siansa.ui.playerColors()) {
                Column(Modifier.width(296.dp)) {
                    app.siansa.ui.StreamPath("FLAC" to "2,116 kbit/s", app.siansa.playback.PlayingAs.of(null, null, 256, cached = false, wifi = false))
                }
            }
        }
        val file = compose.onNodeWithTag("streamFile").getBoundsInRoot()
        val now = compose.onNodeWithTag("streamPlaying").getBoundsInRoot()
        assertEven("File and Playing, one height", file.bottom - file.top, now.bottom - now.top, tolerance = 1.dp)
        assertEven("File and Playing, one top", file.top, now.top, tolerance = 1.dp)
        val box = compose.onNodeWithTag("streamPath").getBoundsInRoot()
        assertEven("The box, left and right inside", file.left - box.left, box.right - now.right, tolerance = 1.dp)
        assertEven("The box, above and below inside", file.top - box.top, box.bottom - file.bottom, tolerance = 1.dp)
        // Their labels on one line, as their first lines.
        assertEven("FILE and PLAYING, one line", compose.onNodeWithText("FILE").getBoundsInRoot().top, compose.onNodeWithText("PLAYING").getBoundsInRoot().top, tolerance = 1.dp)
    }

    /** A menu row whose label wraps (issue #778) grows to fit it, with the same gap above and below; a short one stays 48 dp. */
    @Test fun aWrappedMenuLabelFitsItsRow() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(280.dp)) {
                    app.siansa.ui.MenuRow(Icons.Rounded.Palette, "Short") { }
                    app.siansa.ui.MenuRow(Icons.Rounded.Palette, "Sleep at the end of the chapter, uncharacteristically", badge = "on") { }
                }
            }
        }
        val short = compose.onNode(hasClickAction() and hasAnyDescendant(hasText("Short")), useUnmergedTree = true).getBoundsInRoot()
        assertEven("Short row", short.bottom - short.top, 48.dp, 1.dp)
        val row = compose.onNode(hasClickAction() and hasAnyDescendant(hasText("Sleep", substring = true)), useUnmergedTree = true).getBoundsInRoot()
        val label = compose.onNodeWithText("Sleep", substring = true, useUnmergedTree = true).getBoundsInRoot()
        assertTrue("The label (${label.top}..${label.bottom}) fits its row (${row.top}..${row.bottom})", label.top >= row.top && label.bottom <= row.bottom)
        assertEven("Wrapped label centred", label.top - row.top, row.bottom - label.bottom, 2.dp)
    }

    /**
     * The queue's swipes (issue #915): right to left takes the song out, the way a song is swiped into the queue, once
     * the bin has shaken; left to right moves it to play next.
     */
    @Test fun aQueuedSongIsRemovedBySwipingLeftAndPlaysNextBySwipingRight() {
        var removed = 0
        var next = 0
        compose.setContent {
            SiansaTheme {
                Box(Modifier.width(360.dp).testTag("queued")) {
                    app.siansa.ui.QueueSwipes(rowColour = app.siansa.ui.QUEUE_ROW, onRemove = { removed++ }, onPlayNext = { next++ }) { background ->
                        Box(Modifier.then(background).fillMaxWidth().height(56.dp))
                    }
                }
            }
        }
        compose.onNodeWithTag("queued").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals("A right swipe moves the song to play next", 1, next)
        assertEquals("A right swipe doesn't take it out", 0, removed)
        compose.onNodeWithTag("queued").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals("A left swipe takes the song out", 1, removed)
        assertEquals("A left swipe doesn't move it", 1, next)
    }

    /** Without play next (the song playing), a right swipe in the queue does nothing; a left one still takes it out. */
    @Test fun thePlayingSongOnlySwipesOut() {
        var removed = 0
        compose.setContent {
            SiansaTheme {
                Box(Modifier.width(360.dp).testTag("queued")) {
                    app.siansa.ui.QueueSwipes(rowColour = app.siansa.ui.QUEUE_ROW, onRemove = { removed++ }, onPlayNext = null) { background ->
                        Box(Modifier.then(background).fillMaxWidth().height(56.dp))
                    }
                }
            }
        }
        compose.onNodeWithTag("queued").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(0, removed)
        compose.onNodeWithTag("queued").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(1, removed)
    }

    /**
     * Shape your mix: open, the glide bar sits as far under the heading as the hint under it, and
     * the Surprises bar is the glide bar's height, under its label.
     */
    @Test fun mixShapePanelIsEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                androidx.compose.foundation.layout.Box(Modifier.width(360.dp)) {
                    app.siansa.ui.MixShapePanel(
                        app.siansa.ui.DjBarPlaces(app.siansa.ui.DjBarSpot.default, starting = false),
                        app.siansa.mix.MixShape.BUILD, 55, open = true, onOpen = {}, onPlace = {}, onSurprise = {},
                    )
                }
            }
        }
        val heading = compose.onNodeWithTag("mixShapeHeading").getBoundsInRoot()
        val bar = compose.onNodeWithTag("djBar").getBoundsInRoot()
        val hint = compose.onNodeWithTag("mixShapeHint").getBoundsInRoot()
        val label = compose.onNodeWithTag("mixSurpriseLabel").getBoundsInRoot()
        val surprises = compose.onNodeWithTag("mixSurprise").getBoundsInRoot()
        assertEven("Glide bar under the heading", bar.top - heading.bottom, 0.dp)
        assertEven("Surprises bar as tall as the glide bar", surprises.bottom - surprises.top, bar.bottom - bar.top)
        assertEven("Hint and Surprises label gaps", hint.top - bar.bottom, surprises.top - label.bottom)
        // Some surprises: its place is the chosen one.
        compose.onNodeWithContentDescription("Surprises: Some").assertExists()
        compose.onNodeWithTag("surpriseChosen", useUnmergedTree = true).assertExists()
    }

    /** Now playing (issue #370): an active button's dot sits centred under its icon, a small step above the edge. */
    @Test fun activeButtonDotIsCentred() {
        compose.setContent {
            SiansaTheme {
                StateButton(Icons.Rounded.Palette, "Repeat all", on = true, tag = "repeatButton") { }
            }
        }
        val button = compose.onNodeWithTag("repeatButton").getBoundsInRoot()
        val dot = compose.onNodeWithTag("repeatButton-on", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Dot left and right", dot.left - button.left, button.right - dot.right, 1.dp)
        assertEven("Dot above the edge", button.bottom - dot.bottom, Space.Tight, 1.dp)
    }

    /** Play on (beta testers #23): a DLNA row with its settings cog is as tall as the others, the cog centred in it. */
    @Test fun castRowsWithACogKeepTheirHeight() {
        compose.setContent {
            SiansaTheme {
                Column {
                    Box(Modifier.testTag("plain")) { app.siansa.ui.TargetRow(Icons.Rounded.Palette, "Living Room", "Chromecast", selected = false) { } }
                    Box(Modifier.testTag("withCog")) { app.siansa.ui.TargetRow(Icons.Rounded.Palette, "JBL BAR 800MK2", "DLNA · JBL", selected = true, onSettings = { }) { } }
                }
            }
        }
        val plain = compose.onNodeWithTag("plain").getBoundsInRoot()
        val withCog = compose.onNodeWithTag("withCog").getBoundsInRoot()
        assertEven("Row heights", plain.bottom - plain.top, withCog.bottom - withCog.top, 1.dp)
        val cog = compose.onNodeWithTag("dlnaSettings", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Room above and below the cog", cog.top - withCog.top, withCog.bottom - cog.bottom, 1.dp)
    }

    /**
     * The book player (issue #521, now in now playing's style, #542): the real controls row at a phone's width.
     * The skips sit evenly either side of play, the chapter buttons evenly outside them, all centred on one line.
     */
    @Test fun bookPlayerControlsAreEvenlySpaced() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        val book = app.siansa.data.Book(id = "b1", title = "A book", durationSec = 3600, chapters = listOf(app.siansa.data.Chapter(0, "One", 0.0, 1800.0), app.siansa.data.Chapter(1, "Two", 1800.0, 3600.0)))
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme {
                    Box(Modifier.width(360.dp).padding(horizontal = Space.Section)) {
                        app.siansa.ui.BookControls(app.siansa.playback.BookPlayerState(book = book, positionSec = 10.0), backSec = 10, forwardSec = 30)
                    }
                }
            }
        }
        val prev = compose.onNodeWithTag("bookPrevChapter").getBoundsInRoot()
        val back = compose.onNodeWithTag("bookSkipBack").getBoundsInRoot()
        val play = compose.onNodeWithTag("bookPlayPause").getBoundsInRoot()
        val fwd = compose.onNodeWithTag("bookSkipForward").getBoundsInRoot()
        val next = compose.onNodeWithTag("bookNextChapter").getBoundsInRoot()
        assertEven("Gaps either side of play", play.left - back.right, fwd.left - play.right, 1.dp)
        assertEven("Gaps outside the skips", back.left - prev.right, next.left - fwd.right, 1.dp)
        listOf(prev, back, fwd, next).forEach { assertEven("Centred on play", (it.top + it.bottom) / 2 - (play.top + play.bottom) / 2, 0.dp, 1.dp) }
    }


    /** Song radio's choices (issue #916): two rows of the same height, each name centred in its row beside its icon. */
    @Test fun radioChoicesAreEvenRows() {
        compose.setContent { SiansaTheme { Box(Modifier.width(320.dp)) { app.siansa.ui.RadioModeChoices {} } } }
        val steady = compose.onNodeWithTag("radioMode-steady").getBoundsInRoot()
        val dj = compose.onNodeWithTag("radioMode-dj").getBoundsInRoot()
        assertEven("Row heights", steady.bottom - steady.top, dj.bottom - dj.top, 1.dp)
        for ((row, name) in listOf(steady to "Steady", dj to "DJ")) {
            val label = compose.onNodeWithText(name, useUnmergedTree = true).getBoundsInRoot()
            assertEven("$name above and below", label.top - row.top, row.bottom - label.bottom, 2.dp)
        }
    }

    /**
     * Sliding from the play button (issue #919): up runs up's choice, a way with Nothing on it does nothing, a tap still
     * plays and pauses, and pressing and holding still stops.
     */
    @Test fun playButtonSlidesTapsAndHolds() {
        val slid = mutableListOf<app.siansa.ui.PlaySlide>()
        var toggled = 0
        var stopped = 0
        compose.setContent {
            SiansaTheme {
                Box(Modifier.size(300.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    app.siansa.ui.PlayButton(
                        playing = true,
                        slides = app.siansa.ui.PlaySlides(left = app.siansa.ui.PlaySlide.NOTHING),
                        djMix = false,
                        onToggle = { toggled++ },
                        onStop = { stopped++ },
                        onSlide = { slid += it },
                    )
                }
            }
        }
        compose.onNodeWithTag("playButton", useUnmergedTree = true).performTouchInput { swipe(center, center + Offset(0f, -height.toFloat())) }
        compose.waitForIdle()
        assertEquals(listOf(app.siansa.ui.PlaySlide.DJ_MIX), slid)
        compose.onNodeWithTag("playButton", useUnmergedTree = true).performTouchInput { swipe(center, center + Offset(width.toFloat(), 0f)) }
        compose.waitForIdle()
        assertEquals(listOf(app.siansa.ui.PlaySlide.DJ_MIX, app.siansa.ui.PlaySlide.SONIC_MATCH), slid)
        compose.onNodeWithTag("playButton", useUnmergedTree = true).performTouchInput { swipe(center, center + Offset(-width.toFloat(), 0f)) }
        compose.waitForIdle()
        assertEquals("Nothing on left", 2, slid.size)
        assertEquals("No slide plays or pauses", 0, toggled)
        compose.onNodeWithTag("playButton", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(1, toggled)
        compose.onNodeWithTag("playButton", useUnmergedTree = true).performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(1, stopped)
        assertEquals("A hold doesn't play or pause", 1, toggled)
    }

    /** A slide's choice sits the same gap from the play button's edge, up and to the side (issue #919). */
    @Test fun slideChoicesAreEvenlyAway() {
        var way by androidx.compose.runtime.mutableStateOf(app.siansa.ui.SlideWay.UP)
        compose.setContent {
            SiansaTheme {
                Box(Modifier.size(300.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    app.siansa.ui.PlayButton(
                        playing = false, slides = app.siansa.ui.PlaySlides(), djMix = false,
                        onToggle = {}, onStop = {}, onSlide = {},
                        preview = app.siansa.ui.SlideState(way, armed = true),
                    )
                }
            }
        }
        val button = compose.onNodeWithTag("playButton", useUnmergedTree = true).getBoundsInRoot()
        val up = compose.onNodeWithTag("slideChoice-up", useUnmergedTree = true).getBoundsInRoot()
        val upGap = button.top - (up.top + up.bottom) / 2
        way = app.siansa.ui.SlideWay.LEFT
        compose.waitForIdle()
        val left = compose.onNodeWithTag("slideChoice-left", useUnmergedTree = true).getBoundsInRoot()
        val leftGap = button.left - (left.left + left.right) / 2
        assertEven("Up and left", upGap, leftGap, 1.dp)
    }

    /** A slide's name sits in the middle of the cover, out from under the thumb (issue #933). */
    @Test fun slideNameIsCentredInTheCover() {
        compose.setContent {
            SiansaTheme {
                Box(Modifier.size(300.dp)) {
                    app.siansa.ui.SlideCoverLabel(
                        app.siansa.ui.SlideLabel(app.siansa.ui.PlaySlide.DJ_MIX, app.siansa.ui.SlideWay.UP, armed = true),
                        Modifier.fillMaxSize(),
                    )
                }
            }
        }
        compose.waitForIdle()
        val cover = compose.onNodeWithTag("slideLabel", useUnmergedTree = true).getBoundsInRoot()
        val name = compose.onNodeWithTag("slideName", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Left and right of the name", name.left - cover.left, cover.right - name.right, 1.dp)
    }

    /** Given the seek bar's place, the up choice's centre is exactly that far above the button's (issue #963). */
    @Test fun upChoiceSitsOnTheSeekBar() {
        val reachPx = 300
        compose.setContent {
            SiansaTheme {
                Box(Modifier.size(400.dp), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                    app.siansa.ui.PlayButton(
                        playing = false, slides = app.siansa.ui.PlaySlides(), djMix = false,
                        onToggle = {}, onStop = {}, onSlide = {},
                        preview = app.siansa.ui.SlideState(app.siansa.ui.SlideWay.UP, armed = true),
                        upReachPx = reachPx,
                    )
                }
            }
        }
        val button = compose.onNodeWithTag("playButton", useUnmergedTree = true).getBoundsInRoot()
        val up = compose.onNodeWithTag("slideChoice-up", useUnmergedTree = true).getBoundsInRoot()
        val gap = (button.top + button.bottom) / 2 - (up.top + up.bottom) / 2
        val expected = with(compose.density) { reachPx.toDp() }
        assertEven("Up choice above the button's centre", gap, expected, 1.dp)
    }

    /** Now playing: the top row sits exactly halfway between the top and the cover's top edge. */
    @Test fun topRowSitsHalfwayToTheCover() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.height(700.dp).width(360.dp)) {
                    app.siansa.ui.PlayerTop(
                        topGap = 20.dp,
                        row = { Box(Modifier.fillMaxWidth().height(48.dp).testTag("row")) },
                        cover = { Box(Modifier.fillMaxWidth().aspectRatio(1f).testTag("cover")) },
                        belowCover = {},
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
        val top = compose.onNodeWithTag("playerTop").getBoundsInRoot()
        val row = compose.onNodeWithTag("row").getBoundsInRoot()
        val cover = compose.onNodeWithTag("cover").getBoundsInRoot()
        assertEven("Gap above the row and gap below it", row.top - top.top, cover.top - row.bottom, 1.dp)
        assertTrue("The row is clear of the cover", row.bottom <= cover.top)
    }

    /** A player's page on a window [width] by [height] dp, drawn small so it fits the phone: a square cover and plain controls. */
    private fun playerPage(width: Int, height: Int, controls: Int = 260, beside: Boolean = app.siansa.ui.playerSideBySide(width, height)) = compose.setContent {
        val density = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density * 0.25f, 1f)) {
            app.siansa.ui.PlayerPage(
                beside = beside,
                topGap = 20.dp,
                topRow = { Box(Modifier.fillMaxWidth().height(48.dp).testTag("row")) },
                modifier = Modifier.width(width.dp).height(height.dp).testTag("page"),
                cover = { place, row ->
                    Column(place) {
                        row?.invoke()
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            Box(Modifier.biggestSquare().testTag("cover"))
                        }
                    }
                },
            ) {
                Box(Modifier.fillMaxWidth().height((controls - 48).dp).testTag("controls"))
                Box(Modifier.fillMaxWidth().height(48.dp).testTag("lastRow"))
            }
        }
    }

    /** On a tablet on its side the cover stands beside the buttons: never over them, both whole, the same room at each side. */
    @Test fun onAWideScreenTheCoverIsBesideTheButtons() {
        playerPage(1280, 800)
        val page = compose.onNodeWithTag("page").getBoundsInRoot()
        val row = compose.onNodeWithTag("row").getBoundsInRoot()
        val cover = compose.onNodeWithTag("cover").getBoundsInRoot()
        val controls = compose.onNodeWithTag("controls").getBoundsInRoot()
        assertTrue("The cover is under the top row", cover.top >= row.bottom)
        assertTrue("The cover ends before the buttons", cover.right < controls.left)
        assertTrue("The buttons are on the page", controls.bottom <= page.bottom)
        assertEven("Room at the left and at the right", cover.left - page.left, page.right - controls.right, onePixel)
        assertEven("The cover is square", cover.right - cover.left, cover.bottom - cover.top, onePixel)
    }

    /** A small phone on its side is too low for all the buttons at their size: they're drawn smaller, the last row whole. */
    @Test fun onALowScreenEveryButtonIsStillThere() {
        playerPage(780, 330, controls = 320)
        val page = compose.onNodeWithTag("page").getBoundsInRoot()
        val row = compose.onNodeWithTag("row").getBoundsInRoot()
        val controls = compose.onNodeWithTag("controls").getBoundsInRoot()
        val last = compose.onNodeWithTag("lastRow").getBoundsInRoot()
        assertTrue("The buttons are under the top row", controls.top >= row.bottom - onePixel)
        assertTrue("The last row is on the page", last.bottom <= page.bottom + onePixel)
        val shrunk = (last.bottom - last.top) / (controls.bottom - controls.top)
        assertEquals("The last row is as much smaller as the rest", 48f / 272f, shrunk, 0.02f)
    }

    /** On the narrowest window with the cover beside them, with a bar at its side, the buttons keep the room they need. */
    @Test fun onANarrowScreenTheButtonsKeepTheirRoom() {
        playerPage(504, 340, beside = true)
        val cover = compose.onNodeWithTag("cover").getBoundsInRoot()
        val controls = compose.onNodeWithTag("controls").getBoundsInRoot()
        assertTrue("Room for five buttons: ${controls.right - controls.left}", controls.right - controls.left >= 276.dp)
        assertTrue("The cover ends before the buttons", cover.right < controls.left)
        assertTrue("There is still a cover", cover.right - cover.left > 100.dp)
    }

    /** On an upright tablet the player is one column in the middle, the buttons under the cover. */
    @Test fun onAnUprightTabletThePlayerIsInTheMiddle() {
        playerPage(800, 1280)
        val page = compose.onNodeWithTag("page").getBoundsInRoot()
        val cover = compose.onNodeWithTag("cover").getBoundsInRoot()
        val controls = compose.onNodeWithTag("controls").getBoundsInRoot()
        assertTrue("The buttons are under the cover", controls.top >= cover.bottom)
        assertEven("Room at the left and at the right", controls.left - page.left, page.right - controls.right, onePixel)
        assertTrue("Not as wide as the screen", controls.left > page.left)
    }

    /**
     * The DJ mix bar (issues #1033, #1035): open, as tall as it's meant to be, slim, with symbols only, and the place under
     * the finger centred in it, the same room above and below.
     */
    @Test fun djMixBarIsEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Box(Modifier.width(312.dp)) {
                    app.siansa.ui.DjBar(app.siansa.ui.DjBarSpot.default, chosen = 1, now = app.siansa.ui.DjBarSpot.EUPHORIC, starting = false, open = 1f)
                }
            }
        }
        val bar = compose.onNodeWithTag("djBarPill").getBoundsInRoot()
        assertEven("DJ mix bar's height", bar.bottom - bar.top, app.siansa.ui.DJ_BAR_HEIGHT, 1.dp)
        val chosen = compose.onNodeWithTag("djBarChosenCircle", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Room above and below the chosen place", chosen.top - bar.top, bar.bottom - chosen.bottom, 1.dp)
    }

    /**
     * A preview in the mini player's place: as high as the floating mini player at its size, with
     * Stop in the middle, the same room above and below it.
     */
    @Test fun aPreviewInTheMiniPlayersPlaceIsEven() {
        val playing = app.siansa.playback.PreviewPlayer.Playing("a", "Ravage · Novelists", loading = false, lengthMs = 30_000)
        compose.setContent {
            app.siansa.ui.SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    app.siansa.ui.PreviewMini(playing, app.siansa.ui.FloatingMini(swipe = false, onHold = {}, leading = {}, size = 1f), at = 0.5f) {}
                }
            }
        }
        val mini = compose.onNodeWithTag("previewMini").getBoundsInRoot()
        val stop = compose.onNodeWithTag("previewStop").getBoundsInRoot()
        assertEven("Room above and below Stop", stop.top - mini.top, mini.bottom - stop.bottom, tolerance = 1.dp)
        assertTrue("as high as the mini player: ${mini.bottom - mini.top}", mini.bottom - mini.top >= app.siansa.ui.miniSize(1f).height - 1.dp)
    }
}
