package app.siansa

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siansa.mix.SoundDial
import app.siansa.mix.VibeTuning
import app.siansa.ui.DayChips
import app.siansa.ui.SiansaTheme
import app.siansa.ui.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Even spacing, measured on a real screen: Home, its cards and rows, the source filter, mixes, vibes and discovery. Shared setup in [SpacingCheck]. */
@RunWith(AndroidJUnit4::class)
class SpacingHomeTest : SpacingCheck() {
    /** Home with the hour's vibe off: the card a page margin from both edges, its words as far in as its button, and Turn on gives that vibe. */
    @Test fun theVibeOffCardIsEvenAndTurnsItOn() {
        val vibe = app.siansa.data.Selector("day", "Daytime", 11, 17, guidance = "", baseQuery = "", enabled = false)
        var turnedOn: app.siansa.data.Selector? = null
        compose.setContent {
            SiansaTheme { Column(Modifier.fillMaxWidth()) { app.siansa.ui.NoVibeCard(app.siansa.data.NoVibe(vibe, allOff = true), onTurnOn = { turnedOn = it }, onVibes = {}) } }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        val card = compose.onNodeWithTag("noVibe").getBoundsInRoot()
        assertEven("The card's margins", card.left - screen.left, screen.right - card.right)
        val title = compose.onNodeWithText("Your vibes are off").getBoundsInRoot()
        val button = compose.onNodeWithText("Turn on").getBoundsInRoot()
        assertEven("In from the card's left edge", title.left - card.left, Space.Page)
        assertEven("The words and the button, as far in", title.left - card.left, card.right - button.right)
        assertEven("Above and below the button", button.top - card.top, card.bottom - button.bottom)
        compose.onNodeWithText("Turn on").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(vibe, turnedOn) }
    }

    /** Home's menu button with the login's picture: the picture fills the circle exactly, so the rings sit round it. */
    @Test fun thePictureFillsTheMenuButton() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.HomeMenuButton(
                    app.siansa.ui.rememberHomeMenuState(), casting = true, filterActive = true, onPick = {},
                    picture = { app.siansa.ui.ProfilePicture("", "KM", "", app.siansa.ui.MENU_CIRCLE) },
                )
            }
        }
        val button = compose.onNodeWithTag("homeMenu").getBoundsInRoot()
        val picture = compose.onNodeWithTag("profilePicture", useUnmergedTree = true).getBoundsInRoot()
        assertEven("The picture's width", picture.right - picture.left, button.right - button.left, tolerance = 0.dp)
        assertEven("The picture's height", picture.bottom - picture.top, button.bottom - button.top, tolerance = 0.dp)
        assertEven("The picture's left edge", picture.left, button.left, tolerance = 0.dp)
    }

    /**
     * The top of Home (issues #784, #872): the notice chips a small gap apart from the page margin, and Home's menu
     * button a circle exactly a chip's height, its top and bottom in line with the chips', a page margin from the
     * right edge. At the normal text size and a larger one, where a fixed-size circle would fall out of line.
     */
    @Test fun noticeChipsAndTheMenuButtonSitInLine() {
        // One content (a test may set it only once), its text size changed between the checks.
        var scale by androidx.compose.runtime.mutableFloatStateOf(1f)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, fontScale = scale),
            ) {
                SiansaTheme {
                    app.siansa.ui.HomeTopBar(
                        listOf(app.siansa.mix.Notices.carryOn("b", "Dune"), app.siansa.mix.Notices.newAlbums(2, "a")!!),
                        onOpen = {},
                    ) {
                        app.siansa.ui.HomeMenuButton(app.siansa.ui.rememberHomeMenuState(), casting = true, filterActive = false, onPick = {})
                    }
                }
            }
        }
        for (fontScale in listOf(1f, 1.3f)) {
            scale = fontScale
            compose.waitForIdle()
            val screen = compose.onRoot().getBoundsInRoot()
            val first = compose.onNodeWithTag("notice-carry_on").getBoundsInRoot()
            val second = compose.onNodeWithTag("notice-new_albums").getBoundsInRoot()
            val button = compose.onNodeWithTag("homeMenu").getBoundsInRoot()
            assertEven("Notices: from the left edge ($fontScale)", first.left - screen.left, Space.Page, 1.dp)
            assertEven("Notices: between chips ($fontScale)", second.left - first.right, Space.Small, 1.dp)
            assertEven("Menu button: a chip's height ($fontScale)", button.bottom - button.top, first.bottom - first.top, 0.5.dp)
            assertEven("Menu button: round ($fontScale)", button.right - button.left, button.bottom - button.top, 0.5.dp)
            assertEven("Menu button: top in line with the chips ($fontScale)", button.top, first.top, 0.5.dp)
            assertEven("Menu button: bottom in line with the chips ($fontScale)", button.bottom, first.bottom, 0.5.dp)
            assertEven("Menu button: a page margin from the right edge ($fontScale)", screen.right - button.right, Space.Page, 1.dp)
        }
    }

    /** Only downloaded music on or off: its pill takes the notices' place and size, and what is below doesn't move. */
    @Test fun onlyDownloadedPillMovesNothing() {
        var on by mutableStateOf(false)
        compose.setContent {
            SiansaTheme {
                Column(Modifier.width(360.dp)) {
                    app.siansa.ui.HomeTopBar(listOf(app.siansa.mix.Notices.liked()), onOpen = {}, onDownloadedOnly = if (on) ({}) else null) {
                        app.siansa.ui.HomeMenuButton(app.siansa.ui.rememberHomeMenuState(), casting = false, filterActive = on, onPick = {})
                    }
                    Box(Modifier.size(20.dp).testTag("below"))
                }
            }
        }
        val notice = compose.onNodeWithTag("notice-liked").getBoundsInRoot()
        val before = compose.onNodeWithTag("below").getBoundsInRoot().top
        on = true
        compose.waitForIdle()
        val pill = compose.onNodeWithTag("downloadedOnlyPill").getBoundsInRoot()
        assertEquals("The notices give way", 0, compose.onAllNodesWithTag("notice-liked").fetchSemanticsNodes().size)
        assertEven("Pill: where the notices start", pill.left, notice.left, 0.5.dp)
        assertEven("Pill: a notice's top", pill.top, notice.top, 0.5.dp)
        assertEven("Pill: a notice's height", pill.bottom - pill.top, notice.bottom - notice.top, 0.5.dp)
        assertEven("Below, switched on", compose.onNodeWithTag("below").getBoundsInRoot().top, before, 0.5.dp)
        on = false
        compose.waitForIdle()
        assertEven("Below, switched off again", compose.onNodeWithTag("below").getBoundsInRoot().top, before, 0.5.dp)
    }

    /** What's new after an update: the title and the headlines start a page margin in, the two buttons end the same room from the edges. */
    @Test fun whatsNewSheetIsEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Box(Modifier.width(360.dp)) {
                    app.siansa.ui.WhatsNewPanel(app.siansa.ui.UpdateSummary("1.6.0", listOf("Siansa Beats", "Star ratings for songs"), more = 3), onOpenAll = {}, onDone = {})
                }
            }
        }
        val panel = compose.onNodeWithTag("whatsNewPanel").getBoundsInRoot()
        val title = compose.onNodeWithTag("whatsNewTitle").getBoundsInRoot()
        val line = compose.onNodeWithTag("whatsNewLine-0").getBoundsInRoot()
        val all = compose.onNodeWithTag("whatsNewAll").getBoundsInRoot()
        val done = compose.onNodeWithTag("whatsNewDone").getBoundsInRoot()
        assertEven("The title and the first headline, one left edge", title.left, line.left, tolerance = 1.dp)
        assertEven("The headlines, full width", line.left - panel.left, panel.right - line.right, tolerance = 1.dp)
        assertEven("The buttons, the same room at both edges", all.left - panel.left, panel.right - done.right, tolerance = 1.dp)
        assertEven("The buttons, in line", all.top + (all.bottom - all.top) / 2, done.top + (done.bottom - done.top) / 2, tolerance = 1.dp)
    }

    /**
     * Stories, Spotlight and Wide, for On this day and any other row: the first card at the page's edge, the cards one size
     * and an even gap apart, and their names the same room in from each card's left, at a larger text size.
     */
    @Test fun storiesSpotlightAndWideSitEvenly() {
        val items = listOf("A year ago today" to "27 Nov 2025", "November, last year" to "50 songs", "Your 2025" to "50 songs")
            .mapIndexed { i, (name, line) -> app.siansa.ui.HomeItem("m$i", name, line, open = {}, kicker = "1 YEAR AGO", tag = "27 NOV", fresh = i == 0) }
        var look by androidx.compose.runtime.mutableStateOf(app.siansa.data.HomeLook.STORIES)
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, fontScale = 1.3f),
            ) {
                SiansaTheme { Box(Modifier.fillMaxWidth()) { app.siansa.ui.HomeLookRow(look, "memories", "On this day", items) } }
            }
        }
        for ((one, inside) in listOf(app.siansa.data.HomeLook.STORIES to Space.Medium, app.siansa.data.HomeLook.SPOTLIGHT to Space.Page, app.siansa.data.HomeLook.WIDE to Space.Page)) {
            look = one
            compose.waitForIdle()
            val row = compose.onNodeWithTag("pictureCards").getBoundsInRoot()
            val cardNodes = compose.onAllNodesWithTag("pictureCard")
            val nameNodes = compose.onAllNodesWithTag("pictureCardTitle", useUnmergedTree = true)
            val cards = (0 until cardNodes.fetchSemanticsNodes().size).map { cardNodes[it].getBoundsInRoot() }
            val names = (0 until nameNodes.fetchSemanticsNodes().size).map { nameNodes[it].getBoundsInRoot() }
            assertTrue("$one, two cards at least: ${cards.size}", cards.size >= 2)
            assertEven("$one, the first at the page's edge", cards[0].left - row.left, Space.Page, tolerance = 1.dp)
            // The next card peeks in past the screen's edge: only its left edge and height are whole.
            assertEven("$one, cards one height", cards[0].bottom - cards[0].top, cards[1].bottom - cards[1].top, tolerance = 1.dp)
            assertEven("$one, the gap between cards", cards[1].left - cards[0].right, Space.Medium, tolerance = 1.dp)
            names.zip(cards).forEach { (name, card) -> assertEven("$one, its name's room in", name.left - card.left, inside, tolerance = 1.dp) }
        }
    }

    /**
     * The pieces tagged [tag] that are on the page, as they sit from the left. Material lists a carousel's pictures in
     * an order of its own (since Material 3 1.4, ones waiting beyond the screen come first, without a size), so the
     * first listed isn't the first seen. [merged] for a piece that is a whole card found by its own tag (a picture that
     * takes the tap); otherwise the piece is looked for inside a card, among its parts.
     */
    private fun fromTheLeft(tag: String, merged: Boolean = false): List<androidx.compose.ui.unit.DpRect> {
        val all = compose.onAllNodesWithTag(tag, useUnmergedTree = !merged)
        return (0 until all.fetchSemanticsNodes().size).map { all[it].getBoundsInRoot() }
            .filter { it.right > it.left && it.bottom > it.top }
            .sortedBy { it.left }
    }

    /** Material's own card types: the first at the page's edge, one height, the same gap between them. */
    @Test fun materialTypesSitEvenly() {
        val items = (1..5).map { app.siansa.ui.HomeItem("a$it", "Album $it", "Artist $it", open = {}) }
        var look by androidx.compose.runtime.mutableStateOf(app.siansa.data.HomeLook.BROWSE)
        compose.setContent { SiansaTheme { Box(Modifier.fillMaxWidth()) { app.siansa.ui.HomeLookRow(look, "row", "Recently added", items) } } }
        for ((one, row, piece, gap) in listOf(
            listOf(app.siansa.data.HomeLook.BROWSE, "browseCarousel", "carouselPicture", Space.Small),
            listOf(app.siansa.data.HomeLook.STRIP, "stripCarousel", "carouselPicture", Space.Small),
            listOf(app.siansa.data.HomeLook.CENTRE, "centreCarousel", "carouselPicture", Space.Small),
            listOf(app.siansa.data.HomeLook.LEAD, "leadCarousel", "carouselPicture", Space.Small),
            listOf(app.siansa.data.HomeLook.PLAIN, "plainCards", "plainCard", Space.Medium),
        )) {
            look = one as app.siansa.data.HomeLook
            compose.waitForIdle()
            val whole = compose.onNodeWithTag(row as String).getBoundsInRoot()
            val pieces = fromTheLeft(piece as String, merged = true)
            assertTrue("$one, two at least: ${pieces.size}", pieces.size >= 2)
            // What's seen of a carousel's picture is cut by its mask, a little inside its bounds: its name starts where
            // the mask does.
            val seenFrom = if (one == app.siansa.data.HomeLook.PLAIN) pieces[0].left else fromTheLeft("carouselName")[0].left
            assertEven("$one, the first at the page's edge", seenFrom - whole.left, Space.Page, tolerance = 1.dp)
            assertEven("$one, one height", pieces[0].bottom - pieces[0].top, pieces[1].bottom - pieces[1].top, tolerance = 1.dp)
            // A carousel's pictures are as wide as their largest: what's seen of one is cut by its mask, so only a Plain
            // card's gap is its bounds'.
            if (one == app.siansa.data.HomeLook.PLAIN) assertEven("$one, the gap between cards", pieces[1].left - pieces[0].right, gap as androidx.compose.ui.unit.Dp, tolerance = 1.dp)
        }
    }

    /**
     * A carousel's names under its pictures: they start where the picture is seen from, at the page's edge for the
     * first, one small step under the picture, and the row is as high as its picture and words, with nothing left over.
     */
    @Test fun aCarouselsWordsUnderItsPicturesSitEvenly() {
        val items = (1..5).map { app.siansa.ui.HomeItem("a$it", "Album $it", "Artist $it", open = {}) }
        var look by androidx.compose.runtime.mutableStateOf(app.siansa.data.HomeLook.BROWSE)
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCardNames provides app.siansa.data.CardNames.UNDER) {
                    Box(Modifier.fillMaxWidth()) { app.siansa.ui.HomeLookRow(look, "row", "Recently added", items) }
                }
            }
        }
        for ((one, row) in listOf(app.siansa.data.HomeLook.BROWSE to "browseCarousel", app.siansa.data.HomeLook.STRIP to "stripCarousel", app.siansa.data.HomeLook.CENTRE to "centreCarousel", app.siansa.data.HomeLook.LEAD to "leadCarousel")) {
            look = one
            compose.waitForIdle()
            val whole = compose.onNodeWithTag(row).getBoundsInRoot()
            val picture = fromTheLeft("carouselPicture")[0]
            val words = fromTheLeft("carouselWords")[0]
            assertEven("$one, the first words at the page's edge", words.left - whole.left, Space.Page, tolerance = 1.dp)
            assertEven("$one, the words under their picture", words.top - picture.bottom, Space.Small, tolerance = 1.dp)
            assertEven("$one, nothing under the words", whole.bottom - words.bottom, 0.dp, tolerance = 1.dp)
            assertTrue("$one, no name on the picture", compose.onAllNodesWithTag("carouselName", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        }
    }

    /** A shortcut's small picture has the same room on every side of it, in its square at the tile's start. */
    @Test fun aShortcutsSmallPictureSitsInTheMiddle() {
        compose.setContent {
            SiansaTheme {
                // A cover drawn here: there's no server to ask for one.
                val cover: app.siansa.ui.CoverDraw = { _, _, modifier, _, _ -> Box(modifier) }
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalLookVariant provides app.siansa.data.LookVariant.INSET, app.siansa.ui.LocalCoverDraw provides cover) {
                    app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.GRID, "row", "Shortcuts", (1..2).map { app.siansa.ui.HomeItem("a$it", "Album $it", "Artist", "cover", open = {}) })
                }
            }
        }
        // One thing alone would be a hero: two, and the first of them measured.
        val square = compose.onAllNodesWithTag("quickTileInset", useUnmergedTree = true)[0].getBoundsInRoot()
        val picture = compose.onAllNodesWithTag("quickTileInsetPicture", useUnmergedTree = true)[0].getBoundsInRoot()
        assertEven("left and right of the small picture", picture.left - square.left, square.right - picture.right, tolerance = 1.dp)
        assertEven("above and below the small picture", picture.top - square.top, square.bottom - picture.bottom, tolerance = 1.dp)
        assertEven("beside it as above it", picture.left - square.left, picture.top - square.top, tolerance = 1.dp)
    }

    /** Home's notice chips are Your Library's pills (issue #794): the same height, so Home and the library match. */
    @Test fun noticeChipsMatchTheLibrarysPills() {
        compose.setContent {
            SiansaTheme {
                Column {
                    app.siansa.ui.LibraryPill("Books", active = false) {}
                    app.siansa.ui.HomeTopBar(listOf(app.siansa.mix.Notices.newAlbums(2, "a")!!), onOpen = {}) {}
                }
            }
        }
        val pill = compose.onNodeWithTag("libraryPill").getBoundsInRoot()
        val notice = compose.onNodeWithTag("notice-new_albums").getBoundsInRoot()
        assertEven("Notice chip as tall as a library pill", notice.bottom - notice.top, pill.bottom - pill.top, 2.dp)
    }

    /** Arrange Home (issue #694): the spacing step's name stays on one line, even "Compact", with a larger font. */
    @Test fun homeSpacingLabelIsOneLine() {
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, fontScale = 1.3f),
            ) {
                SiansaTheme { Box(Modifier.width(360.dp)) { app.siansa.ui.SpacingRow(gap = 1) { } } }
            }
        }
        val label = compose.onNodeWithTag("homeSpacingLabel").getBoundsInRoot()
        val title = compose.onNodeWithText("Spacing").getBoundsInRoot()
        // "Spacing" is one line of a larger style: the label is no taller.
        assertTrue("\"Compact\" wraps: ${label.bottom - label.top} tall", label.bottom - label.top <= title.bottom - title.top)
        assertEven("Spacing label centred on the title's line", (label.top + label.bottom) / 2, (title.top + title.bottom) / 2)
    }

    /** Radios (issue #697): "Melancholy" on a tile stays one whole word, even with a larger font. */
    @Test fun tileTitleKeepsWholeWords() {
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, fontScale = 1.3f),
            ) {
                SiansaTheme { app.siansa.ui.GradientTile("Melancholy", Color(0xFF445566) to Color(0xFF223344), onClick = {}, size = 130.dp) }
            }
        }
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithText("Melancholy", useUnmergedTree = true)
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val box = compose.onNodeWithTag("gradientTileTitle", useUnmergedTree = true).getBoundsInRoot()
        // What was measured, so a failure says why (issue #738).
        val sizes = "lines=${layout.lineCount}, word ${layout.getLineRight(0)} px wide in ${layout.size.width} px, " +
            "font ${layout.layoutInput.style.fontSize}, box ${box.right - box.left} wide, ellipsis=${layout.isLineEllipsized(0)}, " +
            "too tall=${layout.didOverflowHeight}"
        // One whole line, no "…", and the word's last letter inside the text's width. (hasVisualOverflow also counts a
        // paragraph a fraction of a pixel wider than its box, with every letter showing: issue #738.)
        val fits = layout.lineCount == 1 && !layout.isLineEllipsized(0) && layout.getLineRight(0) <= layout.size.width && !layout.didOverflowHeight
        assertTrue("\"Melancholy\" doesn't fit on one line: $sizes", fits)
    }

    /** Made for you tiles (issue #338): with only the track count, it sits the same step under the tile. */
    @Test fun gradientTileCaptionSitsAStepUnderTheTile() {
        compose.setContent {
            SiansaTheme {
                Column {
                    app.siansa.ui.GradientTile("Count only", app.siansa.ui.Brand.AmberDeep to app.siansa.ui.Brand.VioletDeep, onClick = {}, caption = "25 tracks")
                    app.siansa.ui.GradientTile("With subtitle", app.siansa.ui.Brand.AmberDeep to app.siansa.ui.Brand.VioletDeep, onClick = {}, subtitle = "For you")
                }
            }
        }
        val tiles = compose.onAllNodesWithTag("gradientTileArt", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(2, tiles.size)
        val caption = compose.onNodeWithText("25 tracks", useUnmergedTree = true).getBoundsInRoot()
        val subtitle = compose.onNodeWithText("For you", useUnmergedTree = true).getBoundsInRoot()
        val captionGap = caption.top - with(compose.density) { tiles[0].bottom.toDp() }
        val subtitleGap = subtitle.top - with(compose.density) { tiles[1].bottom.toDp() }
        assertEven("Gap under the tile", captionGap, subtitleGap, 1.dp)
        assertEven("Gap under the tile", captionGap, Space.Small, 1.dp)
    }

    /**
     * Home's menu: a pill in the top row, exactly the chips' and the button's height, the four places
     * along it an even distance apart and centred on the row.
     */
    @Test fun homeMenuPillIsTheRowsHeightWithEvenPlaces() {
        compose.setContent {
            SiansaTheme {
                val state = app.siansa.ui.rememberHomeMenuState().also { it.open = true }
                val info = app.siansa.ui.HomeMenuInfo(app.siansa.ui.PlayOnLine("Playing on SHIELD", "Chromecast", true), "Downloaded only", true)
                app.siansa.ui.HomeTopBar(
                    listOf(app.siansa.mix.Notices.newAlbums(24, "a")!!), onOpen = {}, menuOpen = 1f,
                    menuBar = { app.siansa.ui.HomeMenuBar(state, info, app.siansa.data.HomeMenuItem.default, open = 1f, onPick = {}) },
                ) { app.siansa.ui.HomeMenuButton(state, casting = true, filterActive = true, onPick = {}) }
            }
        }
        val button = compose.onNodeWithTag("homeMenu").getBoundsInRoot()
        val pill = compose.onNodeWithTag("homeMenuPanel").getBoundsInRoot()
        assertEven("Menu: the pill's height is the button's", pill.bottom - pill.top, button.bottom - button.top, 0.5.dp)
        assertEven("Menu: the pill's top is the button's", pill.top, button.top, 0.5.dp)
        assertEven("Menu: the room before the button", button.left - pill.right, Space.Small, 0.5.dp)
        val places = listOf("dice", "play_on", "sources", "arrange").map { compose.onNodeWithTag("homeMenu-$it", useUnmergedTree = true).getBoundsInRoot() }
        val circles = compose.onAllNodesWithTag("homeMenuCircle", useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("The four pills are drawn", circles.size == 4)
        val width = places[0].right - places[0].left
        places.forEachIndexed { i, p ->
            assertEven("Menu: place $i as wide as the first", p.right - p.left, width, 0.5.dp)
            assertEven("Menu: place $i the pill's height", p.bottom - p.top, pill.bottom - pill.top, 0.5.dp)
        }
        // A pill each: a small step between them, the four filling the chips' room.
        for (i in 1 until places.size) assertEven("Menu: the gap after place ${i - 1}", places[i].left - places[i - 1].right, Space.Small, 0.5.dp)
        assertEven("Menu: the pills fill the room", places.last().right - places.first().left, pill.right - pill.left, 0.5.dp)
    }

    /**
     * The shortcut grid look: two tiles a row a page margin from both edges, the same small gap
     * between the two of a row as between rows.
     */
    @Test fun tileGridHasEvenMarginsAndGaps() {
        val tiles = (1..4).map { i -> app.siansa.ui.GridTile("t$i", "Tile $i with a long name to cut", null, Color.Red to Color.Blue, onClick = {}) }
        compose.setContent { SiansaTheme { Column { app.siansa.ui.TileGrid("Recently played", tiles, 4) } } }
        val screen = compose.onRoot().getBoundsInRoot()
        val boxes = compose.onAllNodesWithTag("tileGridTile").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(4, boxes.size)
        val d = compose.density
        fun dp(px: Float) = with(d) { px.toDp() }
        assertEven("Grid margins", dp(boxes[0].left) - screen.left, screen.right - dp(boxes[1].right), 1.dp)
        assertEven("Grid left margin is the page margin", dp(boxes[0].left) - screen.left, Space.Page, 1.dp)
        assertEven("Gap across and gap down", dp(boxes[1].left - boxes[0].right), dp(boxes[2].top - boxes[0].bottom), 1.dp)
        assertEven("The gap is a small step", dp(boxes[1].left - boxes[0].right), Space.Small, 1.dp)
    }

    /** A hero with the row's next three under it: the page's margins beside it, and everything in it a page margin inside. */
    @Test fun heroSitsEvenlyWithItsRows() {
        val items = (1..5).map { i -> app.siansa.ui.HomeItem(key = "h$i", title = "Mix $i with a long name", subtitle = "Calm music", open = {}, play = {}) }
        compose.setContent { SiansaTheme { Column { app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.BANNER, "now", "For now", items) } } }
        val screen = compose.onRoot().getBoundsInRoot()
        val hero = compose.onNodeWithTag("homeHero").getBoundsInRoot()
        val play = compose.onNodeWithTag("homeHeroPlay", useUnmergedTree = true).getBoundsInRoot()
        val rows = compose.onAllNodesWithTag("homeHeroRow").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(3, rows.size)
        assertEven("The hero's left margin is the page margin", hero.left - screen.left, Space.Page, 1.dp)
        assertEven("The hero's margins left and right", hero.left - screen.left, screen.right - hero.right, 1.dp)
        assertEven("Play sits a page margin from the hero's edge", hero.right - play.right, Space.Page, 1.dp)
        assertEven("The rows' margins in the hero", rows[0].left.toDp() - hero.left, hero.right - rows[0].right.toDp(), 1.dp)
        assertEven("The rows' left margin in the hero", rows[0].left.toDp() - hero.left, Space.Page, 1.dp)
        assertEven("The rows stand evenly", (rows[1].top - rows[0].top).toDp(), (rows[2].top - rows[1].top).toDp(), 1.dp)
        // Every ▶ takes a press over 48 dp.
        for (small in compose.onAllNodesWithTag("homeHeroRowPlay").fetchSemanticsNodes()) assertTrue("A row's Play is big enough to tap", small.boundsInRoot.height.toDp() >= 47.dp)
    }

    /** Your listening's card (issue #1343): the hero's margins, its pages a page margin inside it, its look back squares evenly spread. */
    @Test fun listeningCardSitsAsTheHeroWithEvenPages() {
        fun list(kind: app.siansa.mix.TimeListKind, title: String, tag: String) = app.siansa.mix.TimeCardList(kind.id, title, tag, "November 2025", listOf("a", "b", "c"), listOf(3, 2, 1), year = 2025)
        val card = app.siansa.mix.TimeCard("2026-11-23", listOf(
            list(app.siansa.mix.TimeListKind.YEAR_AGO, "This time last year", "NOV 2025"), list(app.siansa.mix.TimeListKind.DAY, "This day last year", "23 NOV"),
            list(app.siansa.mix.TimeListKind.LAST_MONTH, "Last month", "OCT"), list(app.siansa.mix.TimeListKind.LAST_YEAR, "Your 2025", "2025"),
        ), app.siansa.mix.TIME_CARD_MAKE)
        var air = 0.dp
        compose.setContent { SiansaTheme { air = app.siansa.ui.headingAir(); Column(Modifier.testTag("top")) { app.siansa.ui.ListeningCard(card, app.siansa.mix.ListenRange.MONTH,
            app.siansa.ui.ListeningActions({ emptyList() }, { _, _, _ -> }, {}, {}, {})) } } }
        val screen = compose.onRoot().getBoundsInRoot()
        val d = compose.density
        fun dp(px: Float) = with(d) { px.toDp() }
        val whole = compose.onNodeWithTag("listeningCard").fetchSemanticsNode().boundsInRoot
        assertEven("Your listening: its left margin is the page margin", dp(whole.left) - screen.left, Space.Page, 1.dp)
        assertEven("Your listening: margins left and right", dp(whole.left) - screen.left, screen.right - dp(whole.right), 1.dp)
        // Its top where a title's letters would be: Home's gap and the air above a title's letters.
        // The tag is inside the card's own room at its top (Space.Section): its edge is that much above.
        assertEven("Your listening: the gap above it", dp(whole.top - compose.onNodeWithTag("top").fetchSemanticsNode().boundsInRoot.top) - Space.Section, app.siansa.ui.SECTION_GAP + air, 1.dp)
        val squares = compose.onAllNodesWithTag("listeningBack").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(4, squares.size)
        assertEven("Your listening: its lists' outer edges sit evenly", dp(squares.first().left - whole.left), dp(whole.right - squares.last().right), 1.dp)
        assertEven("Your listening: its lists' left margin in the card", dp(squares.first().left - whole.left), Space.Page, 1.dp)
        assertEven("Your listening: the gaps between its lists", dp(squares[1].left - squares[0].right), dp(squares[3].left - squares[2].right), 0.5.dp)
        assertEven("Your listening: the gap between lists is a small step", dp(squares[1].left - squares[0].right), Space.Small, 1.dp)
    }

    /** An artist's round photo (issue #1355): centred in its picture, the same room on every side, and as wide as it's tall. */
    @Test fun anArtistsRoundPhotoIsCentredInItsPicture() {
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, modifier, _, _ -> androidx.compose.foundation.layout.Box(modifier) }) {
                    // In a box with a tag of its own: the picture's tag names its look, which follows the row's Pictures.
                    androidx.compose.foundation.layout.Box(Modifier.size(200.dp).testTag("roundCard")) {
                        app.siansa.ui.CardPicture(listOf("photo"), "photo", app.siansa.ui.tileColors("artist"), "Artist radio", Modifier.size(200.dp), round = true)
                    }
                }
            }
        }
        val whole = compose.onNodeWithTag("roundCard", useUnmergedTree = true).getBoundsInRoot()
        val photo = compose.onNodeWithTag("cardPictureRound", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Round photo: as wide as it's tall", photo.right - photo.left, photo.bottom - photo.top, 0.5.dp)
        assertEven("Round photo: room left and right", photo.left - whole.left, whole.right - photo.right, 0.5.dp)
        assertEven("Round photo: room above and below", photo.top - whole.top, whole.bottom - photo.bottom, 0.5.dp)
    }

    /** A cover grid with one featured: the gap under the big square is the gap between all of them. */
    @Test fun featuredCoverGridHasEvenGaps() {
        val items = (1..6).map { i -> app.siansa.ui.HomeItem(key = "f$i", title = "Mix $i with a long name", subtitle = "Calm music", open = {}) }
        compose.setContent { SiansaTheme { Column { app.siansa.ui.HomeFeaturedGrid("Made for you", items) } } }
        val big = compose.onNodeWithTag("homeFeatured").fetchSemanticsNode().boundsInRoot
        val cells = compose.onAllNodesWithTag("homeCoverGridCell").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(5, cells.size)
        val d = compose.density
        fun dp(px: Float) = with(d) { px.toDp() }
        assertEven("The featured square ends with the two beside it", dp(big.bottom), dp(cells[1].bottom), 0.5.dp)
        assertEven("Gap beside and gap under the featured square", dp(cells[0].left - big.right), dp(cells[2].top - big.bottom), 0.5.dp)
        assertEven("Gap between the two beside it and in the row under", dp(cells[1].top - cells[0].bottom), dp(cells[3].left - cells[2].right), 0.5.dp)
        assertEven("The row under ends where the two beside it do", dp(cells[4].right), dp(cells[0].right), 0.5.dp)
    }

    /**
     * A row as one wide card (issue #730): its picture fills the card's start, top to bottom, its name sits a step from
     * it, and ▶ is big enough to tap.
     */
    @Test fun aSlimCardIsEven() {
        val item = app.siansa.ui.HomeItem("a1", "Shuffle it", "24 songs", open = {})
        compose.setContent { SiansaTheme { Column { app.siansa.ui.SlimCard(item, Modifier.padding(horizontal = Space.Page), onPlay = {}) } } }
        val box = compose.onNodeWithTag("slimCard").getBoundsInRoot()
        val name = compose.onNode(hasText("Shuffle it"), useUnmergedTree = true).getBoundsInRoot()
        val play = compose.onNodeWithTag("slimCardPlay", useUnmergedTree = true).getBoundsInRoot()
        assertEven("The name sits a step from the square picture", name.left - box.left - (box.bottom - box.top), Space.Medium, 1.dp)
        assertEven("Play is in the middle of the card's height", play.top - box.top, box.bottom - play.bottom, 1.dp)
        assertTrue("Play is big enough to tap", play.bottom - play.top >= 47.dp)
    }

    /** Home's rows without a title over them (issue #655): a hero and a wide card sit a page margin from both edges. */
    @Test fun homeLookCardsHaveEvenPageMargins() {
        val items = (1..6).map { app.siansa.ui.HomeItem("a$it", "Album $it", "Artist", open = {}) }
        compose.setContent {
            SiansaTheme {
                Column {
                    app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.BANNER, "recent", "Recently played", items, openAll = {})
                    androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalLookVariant provides app.siansa.data.LookVariant.WIDE) {
                        app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.GRID, "added", "Recently added", items, openAll = {})
                    }
                }
            }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        for ((label, tag) in listOf("Hero" to "homeHero", "Slim card" to "slimCard")) {
            val card = compose.onNodeWithTag(tag).getBoundsInRoot()
            assertEven("$label margins", card.left - screen.left, screen.right - card.right, 1.dp)
            assertEven("$label left margin is the page margin", card.left - screen.left, Space.Page, 1.dp)
        }
    }

    /** Arrange Home's Colour, open: the sample cards, the swatches and the slider between the page's margins, evenly spread, with even gaps from one to the next. */
    @Test fun homesColourPartIsEven() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.HomeColourPart(app.siansa.data.PictureColours.GLOW, 60, {}, {}, Modifier.padding(horizontal = Space.Page), apart = 2, opened = true)
            }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        val samples = compose.onNodeWithTag("homeColourSamples").getBoundsInRoot()
        assertEven("Samples: left margin", samples.left - screen.left, Space.Page, 1.dp)
        assertEven("Samples: right margin", screen.right - samples.right, Space.Page, 1.dp)
        val swatches = app.siansa.data.PictureColours.OFFERED.map { compose.onNodeWithTag("homeColour-${it.id}").getBoundsInRoot() }
        assertEvenSwatches("Home's colours", swatches, samples.left, samples.right)
        val slider = compose.onNodeWithTag("homeIntensity").getBoundsInRoot()
        // A swatch has the same small step inside it above and below, so the slider's is one of its own.
        assertEven("The swatches under the samples", swatches[0].top - samples.bottom, slider.top - compose.onNodeWithTag("homeColours").getBoundsInRoot().bottom, 1.dp)
        assertEven("The slider's margins", slider.left - screen.left, screen.right - slider.right, 1.dp)
    }

    private fun assertEvenSwatches(what: String, cells: List<androidx.compose.ui.unit.DpRect>, left: androidx.compose.ui.unit.Dp, right: androidx.compose.ui.unit.Dp) {
        val width = cells[0].right - cells[0].left
        cells.forEach { assertEven("$what: each as wide as the first", it.right - it.left, width, 1.dp) }
        cells.zipWithNext { a, b -> assertEven("$what: the gap between them", b.left - a.right, Space.Small, 1.dp) }
        assertEven("$what: the first starts at the edge", cells.first().left, left, 1.dp)
        assertEven("$what: the last ends at the edge", cells.last().right, right, 1.dp)
    }

    /** A mix's tile with its name on the cover Siansa Beats drew: the line under it stands where a name would, and the name once. */
    @Test fun aLineUnderACoverWithItsNameOnItKeepsTheTilesGap() {
        val draw: app.siansa.ui.CoverDraw = { _, _, modifier, shape, _ -> androidx.compose.foundation.layout.Box(modifier.clip(shape).background(androidx.compose.ui.graphics.Color.DarkGray)) }
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw, app.siansa.ui.LocalPictureStyle provides app.siansa.data.PictureStyle.BEATS,
                    app.siansa.ui.LocalCardNames provides app.siansa.data.CardNames.ON) {
                    app.siansa.ui.HomeItemTile(app.siansa.ui.HomeItem("m1", "Velvet Undertow", "Calm ambient", mosaic = listOf("c1"), open = {},
                        own = app.siansa.net.BeatsCovers.idOf("api/mixes/cover/k?user=max&v=1", named = true)))
                }
            }
        }
        val picture = compose.onNodeWithTag("cardPicture-discs", useUnmergedTree = true).getBoundsInRoot()
        val line = compose.onNodeWithText("Calm ambient", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Drawn cover: the gap over its line", line.top - picture.bottom, Space.Small, 1.dp)
        // The name is written once, on the picture.
        val name = compose.onNodeWithText("Velvet Undertow", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("The name is on the picture", name.top >= picture.top && name.bottom <= picture.bottom)
    }

    /** A row's Colour under its cog: As Home and its own three on one line, evenly spread. */
    @Test fun aRowsColoursAreEvenSwatches() {
        compose.setContent {
            SiansaTheme { Column(Modifier.padding(horizontal = Space.Page)) { app.siansa.ui.RowColourPicker(null, app.siansa.data.PictureColours.COVERS) {} } }
        }
        val all = compose.onNodeWithTag("rowColours").getBoundsInRoot()
        val cells = listOf("home", "none", "cover", "glow").map { compose.onNodeWithTag("rowColour-$it").getBoundsInRoot() }
        assertEvenSwatches("Row colours", cells, all.left, all.right)
        cells.forEach { assertEven("Row colours: on one line", it.top, cells[0].top, 0.5.dp) }
    }

    /** A slider of choices: each name centred under its stop, the outer two inside the edges. */
    @Test fun stopSliderNamesSitUnderTheirStops() {
        val shapes = listOf("Two a row", "Three a row", "Big tiles", "Pill chips")
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Section)) {
                    app.siansa.ui.StopSlider(shapes, shapes[1], { it }, { "stop-" + shapes.indexOf(it) }) {}
                }
            }
        }
        val row = compose.onNodeWithTag("stopLabels").getBoundsInRoot()
        val names = shapes.indices.map { compose.onNodeWithTag("stop-$it").getBoundsInRoot() }
        val width = row.right - row.left
        assertEven("Stop slider: the first name starts at the edge", names[0].left, row.left, 1.dp)
        assertEven("Stop slider: the last name ends at the edge", names[3].right, row.right, 1.dp)
        assertEven("Stop slider: the second name is centred on its stop", (names[1].left + names[1].right) / 2 - row.left, width / 3, 1.dp)
        assertEven("Stop slider: the third name is centred on its stop", (names[2].left + names[2].right) / 2 - row.left, width * 2 / 3, 1.dp)
    }

    /** With only the chosen name shown: it alone, centred under its stop. */
    @Test fun stopSliderShowsOnlyTheChosenNameUnderItsStop() {
        val shapes = listOf("Two a row", "Three a row", "Big tiles", "Pill chips")
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Section)) {
                    app.siansa.ui.StopSlider(shapes, shapes[2], { it }, { "stop-" + shapes.indexOf(it) }, onlyChosen = true) {}
                }
            }
        }
        val row = compose.onNodeWithTag("stopLabels").getBoundsInRoot()
        val name = compose.onNodeWithTag("stop-2").getBoundsInRoot()
        assertEven("Stop slider: the one name is centred on its stop", (name.left + name.right) / 2 - row.left, (row.right - row.left) * 2 / 3, 1.dp)
        listOf(0, 1, 3).forEach { compose.onNodeWithTag("stop-$it").assertDoesNotExist() }
    }

    /** A row's cog: its lines one height and with the same margin on both sides, in the same places in every row's. */
    @Test fun everyRowsCogIsEven() {
        val rows = listOf(app.siansa.data.HomeSection.MADE_FOR_YOU, app.siansa.data.HomeSection.QUICK, app.siansa.data.HomeSection.ON_THIS_DAY, app.siansa.data.HomeSection.TIME_MACHINE)
        var row by androidx.compose.runtime.mutableStateOf(rows[0])
        compose.setContent {
            SiansaTheme {
                val of = app.siansa.ui.RowOf(row)
                app.siansa.ui.RowSheet(of, app.siansa.ui.cameAs(of), onRow = {}, onDismiss = {}, own = app.siansa.ui.RowOwn().linesOf(row), sheet = false)
            }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        fun lines() = listOf("rowOnHome", "rowLayout", "rowAmount", "rowPicture", "rowNames", "rowColour", "homeTitleShown", "homeCardLines").map { compose.onNodeWithTag(it).getBoundsInRoot() }
        val first = lines()
        for (one in rows) {
            row = one
            compose.waitForIdle()
            lines().zip(first).forEach { (line, same) ->
                assertEven("$one: each line as tall as the first", line.bottom - line.top, first[0].bottom - first[0].top, 1.dp)
                assertEven("$one: a line's margins", line.left - screen.left, screen.right - line.right, 1.dp)
                assertEven("$one: a line's left margin", line.left - screen.left, Space.Section, 1.dp)
                assertEven("$one: a line where the first row's is", line.top, same.top, 1.dp)
            }
        }
    }

    /** The card types to swipe through: the first a page's margin from the edge, each the same size, the same gap between them, and even inside. */
    @Test fun theCardTypesExamplesAreEven() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(horizontal = Space.Section)) {
                    app.siansa.ui.LookStrip(app.siansa.data.HomeLook.BANNER, emptyList(), blackWhite = false, margin = Space.Section) {}
                }
            }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        val (first, second) = listOf("banner", "carousel").map { compose.onNodeWithTag("homeLook-$it").getBoundsInRoot() }
        assertEven("The first example's margin", first.left - screen.left, Space.Section, 1.dp)
        assertEven("Between two examples", second.left - first.right, Space.Small, 1.dp)
        assertEven("One height", second.bottom - second.top, first.bottom - first.top, 1.dp)
    }

    /** Home's rows as a list (issue #655): a pane of four lines of one height, whatever each says, and the next pane's edge. */
    @Test fun aListsLinesAreEven() {
        val items = (1..8).map { app.siansa.ui.HomeItem("a$it", "Album $it", if (it == 2) "A line long enough to need two of them on every phone there is" else "Artist", open = {}, play = {}) }
        compose.setContent { SiansaTheme { Column { app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.LIST, "added", "Recently added", items, openAll = {}) } } }
        val screen = compose.onRoot().getBoundsInRoot()
        val panes = compose.onAllNodesWithTag("listPane").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEven("The first pane's left margin", panes[0].left.toDp() - screen.left, Space.Page, 1.dp)
        assertEven("Between two panes", (panes[1].left - panes[0].right).toDp(), Space.Small, 1.dp)
        val lines = compose.onAllNodesWithTag("listLine").fetchSemanticsNodes().take(4).map { it.boundsInRoot }
        lines.forEach { assertEven("A line's height", it.height.toDp(), lines[0].height.toDp(), 1.dp) }
        lines.zipWithNext { a, b -> (b.top - a.bottom).toDp() }.forEach { assertEven("Between two lines", it, 1.dp, 1.dp) }
        assertEven("In the pane, left and right", (lines[0].left - panes[0].left).toDp(), (panes[0].right - lines[0].right).toDp(), 1.dp)
    }

    /** A custom card's rule (issue #663): its ways of comparing sit evenly between its name and its value. */
    @Test fun cardRuleChipsAreEvenlySpaced() {
        val rule = app.siansa.mix.CardRule(app.siansa.mix.RuleField.LABEL, app.siansa.mix.RuleOp.CONTAINS, "Ninja Tune")
        compose.setContent { SiansaTheme { Column { app.siansa.ui.RuleEditor(rule, app.siansa.ui.RuleChoices(), null, onChange = {}) {} } } }
        val first = compose.onNodeWithTag("op-CONTAINS").getBoundsInRoot()
        val second = compose.onNodeWithTag("op-NOT_CONTAINS").getBoundsInRoot()
        assertEven("Rule chips", second.left - first.right, 8.dp)
    }

    /** Sources: a user's libraries sit their gap below the name, and start under it, past the round mark. */
    @Test fun sourceRowLibrariesSitUnderTheName() {
        compose.setContent { SiansaTheme { app.siansa.ui.SourceCardForTest() } }
        val name = compose.onNodeWithText("anna on music.example.com").getBoundsInRoot()
        val nameRow = compose.onNodeWithTag("source-name").getBoundsInRoot()
        // The chip merges its tick and name, so its text node is the whole chip.
        val chipBox = compose.onNodeWithText("albums").getBoundsInRoot()
        assertEven("Libraries below the name", chipBox.top - nameRow.bottom, app.siansa.ui.SOURCE_CARD_GAP)
        assertEven("Libraries start under the name", chipBox.left - name.left, 0.dp)
    }

    /** Source filter (issue #693): the sync line starts under the source's name, and its libraries keep their gap below it. */
    @Test fun sourceSyncLineSitsUnderTheName() {
        compose.setContent { SiansaTheme { app.siansa.ui.SourceCardForTest(syncLine = "Synced · 12 books") } }
        val name = compose.onNodeWithText("anna on music.example.com").getBoundsInRoot()
        val line = compose.onNodeWithText("Synced · 12 books").getBoundsInRoot()
        val chip = compose.onNodeWithText("albums").getBoundsInRoot()
        val strip = compose.onNodeWithTag("source-sync-progress").getBoundsInRoot()
        val tick = compose.onNodeWithTag("source-sync-done", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Sync line starts under the name", tick.left - name.left, 0.dp)
        assertTrue("The line sits above the libraries", line.bottom <= chip.top)
        assertEven("Libraries below the sync line", chip.top - strip.bottom, app.siansa.ui.SOURCE_CARD_GAP)
    }

    /** Mix pages: the dock's + and Shuffle on Play's middle line, + left of Play and Shuffle right of it. */
    @Test fun mixDockLinesUp() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onShuffle = {}, onPlay = {})
            }
        }
        val plus = compose.onNodeWithTag("pagePlus").getBoundsInRoot()
        val shuffle = compose.onNodeWithTag("shuffleAll").getBoundsInRoot()
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        val line = (play.top + play.bottom) / 2
        listOf(plus, shuffle).forEach { assertEven("On Play's middle line", (it.top + it.bottom) / 2, line, 1.dp) }
        assertTrue("+, Play, then Shuffle", plus.right <= play.left + 0.5.dp && play.right <= shuffle.left + 0.5.dp)
    }

    /** Flow's mood pad (15 Nov): the same gap between the pad, the mood's name, each heading and what's under it. */
    @Test fun theMoodShaperIsEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.MoodShaper(
                    VibeTuning(energy = 1, sounds = listOf(SoundDial("piano", 3), SoundDial("Drone", -3, genre = true))),
                    app.siansa.ui.MoodLook(0.5f, 0f), app.siansa.ui.MoodHold(), onChange = { }, traits = false, picker = { },
                )
            }
        }
        val pad = compose.onNodeWithTag("soundPad").getBoundsInRoot()
        val words = compose.onNodeWithTag("moodWords").getBoundsInRoot()
        val labels = compose.onAllNodesWithTag("moodLabel")
        val sounds = labels[0].getBoundsInRoot()
        val artists = labels[1].getBoundsInRoot()
        val picks = compose.onNodeWithTag("moodPicks").getBoundsInRoot()
        val choice = compose.onNodeWithTag("moodArtists").getBoundsInRoot()
        assertEven("Pad to the mood's name, and the picks to Artists", words.top - pad.bottom, choice.top - artists.bottom, 1.dp)
        assertEven("Each heading to what's under it", picks.top - sounds.bottom, choice.top - artists.bottom, 1.dp)
        assertEven("Above each heading", sounds.top - words.bottom, artists.top - picks.bottom, 1.dp)
        val chips = compose.onAllNodesWithTag("moodPick")
        val add = compose.onNodeWithTag("moodAdd").getBoundsInRoot()
        assertEven("Picks and Add are as tall", chips[0].getBoundsInRoot().let { it.bottom - it.top }, add.bottom - add.top, 0.5.dp)
        assertEven("Between the picks, and before Add", chips[1].getBoundsInRoot().left - chips[0].getBoundsInRoot().right, add.left - chips[1].getBoundsInRoot().right, 1.dp)
    }

    /** Flow's line under the pad: right under it, in the middle, and the mood's name as far below it as below the pad without it. */
    @Test fun thePadsNoteIsCentredRightUnderIt() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.MoodShaper(VibeTuning(), app.siansa.ui.MoodLook(0f, 0f), app.siansa.ui.MoodHold(), onChange = { }, padNote = app.siansa.ui.FLOW_PAD_NOTE, traits = false, picker = { })
            }
        }
        val pad = compose.onNodeWithTag("soundPad").getBoundsInRoot()
        val note = compose.onNodeWithTag("padNote").getBoundsInRoot()
        val words = compose.onNodeWithTag("moodWords").getBoundsInRoot()
        assertEven("The note right under the pad", note.top - pad.bottom, app.siansa.ui.Space.Tight, 1.dp)
        assertEven("The note as wide as the pad, its words in the middle", note.left + note.right, pad.left + pad.right, 1.dp)
        assertEven("The mood's name under the note", words.top - note.bottom, app.siansa.ui.Space.Medium, 1.dp)
    }

    /** Vibes panel (issue #247): the "Use the moment" switch rows are the same distance apart. */
    @Test fun situationSwitchesAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme { app.siansa.ui.SituationSwitches(app.siansa.situation.SituationOptions(weather = true)) { } }
        }
        val names = listOf("Weather", "Movement", "Light", "Charging", "Listening device")
        val rows = names.map { compose.onNodeWithTag("situation-$it").getBoundsInRoot() }
        // The tag sits inside each row's padding, so the gaps are the padding: the same between every pair of rows.
        val gaps = rows.zipWithNext().map { (a, b) -> b.top - a.bottom }
        gaps.zipWithNext().forEach { (a, b) -> assertEven("Gap between switch rows", a, b, 1.dp) }
    }

    /** Use the moment's page with Siansa Beats' words on each switch: the rows are still the same distance apart, and as wide. */
    @Test fun situationSwitchesWithSiansaBeatsWordsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme { app.siansa.ui.SituationSwitches(app.siansa.situation.SituationOptions(weather = true), beats = true) { } }
        }
        val rows = listOf("Weather", "Movement", "Light", "Charging", "Listening device").map { compose.onNodeWithTag("situation-$it").getBoundsInRoot() }
        val gaps = rows.zipWithNext().map { (a, b) -> b.top - a.bottom }
        gaps.zipWithNext().forEach { (a, b) -> assertEven("Gap between switch rows", a, b, 1.dp) }
        rows.zipWithNext().forEach { (a, b) ->
            assertEven("Switch rows start in line", a.left, b.left, 1.dp)
            assertEven("Switch rows end in line", a.right, b.right, 1.dp)
        }
    }

    /** Use the moment's page with permissions missing: the rows that allow them line up, one under the other, above the switches. */
    @Test fun missingPermissionsLineUpAboveTheSwitches() {
        compose.setContent {
            SiansaTheme {
                androidx.compose.foundation.layout.Column {
                    app.siansa.ui.MomentParts(
                        app.siansa.situation.SituationOptions(weather = true, movement = true), beats = true, note = null,
                        missing = app.siansa.ui.MomentPermission.entries,
                    ) { }
                }
            }
        }
        val switches = compose.onNodeWithTag("situationSwitches").getBoundsInRoot()
        val (weather, movement) = listOf("WEATHER", "MOVEMENT").map { compose.onNodeWithTag("momentAllow-$it").getBoundsInRoot() }
        assertEven("Allow buttons end in line", weather.right, movement.right, 1.dp)
        assertTrue("One under the other, above the switches", movement.top >= weather.bottom && switches.top >= movement.bottom)
    }

    /** Daily vibes (issue #348): the day chips sit one even gap apart. */
    @Test fun dayChipsAreEvenlySpaced() {
        compose.setContent { SiansaTheme { DayChips(setOf(5)) { } } }
        val chips = (1..4).map { compose.onNodeWithTag("day-$it").getBoundsInRoot() }
        val gaps = chips.zipWithNext { a, b -> b.left - a.right }
        gaps.forEach { assertEven("Day chips", gaps[0], it, 1.dp) }
    }

    /** Days (issue #512): "All week" sits in the row of days with the same gap as between the days. */
    @Test fun allWeekChipIsEvenlySpacedWithTheDays() {
        compose.setContent {
            SiansaTheme { Box(Modifier.width(480.dp)) { app.siansa.ui.DayChips(setOf(6, 7), onAllWeek = { }) { } } }
        }
        val all = compose.onNodeWithTag("day-all").getBoundsInRoot()
        val mon = compose.onNodeWithTag("day-1").getBoundsInRoot()
        val tue = compose.onNodeWithTag("day-2").getBoundsInRoot()
        assertEven("Gaps between chips", mon.left - all.right, tue.left - mon.right, 1.dp)
        assertEven("Chip tops", all.top, mon.top, 1.dp)
    }

    /** A list swiped to its last pane stops with that pane's right edge a page margin in (issue #800's row). */
    @Test fun aListStopsAtItsLastPane() {
        fun a(i: Int) = app.siansa.ui.CoverRowAction(
            app.siansa.mix.CoverRow("$i", app.siansa.mix.CoverRow.Kind.ALBUM, null, "Artist $i", "Album $i", "11 songs"),
            false, {}, {}, emptyList(),
        )
        compose.setContent { SiansaTheme { Column { app.siansa.ui.ListShelf("Keep listening", (1..6).map(::a)) {} } } }
        compose.onAllNodesWithTag("listPane").onFirst().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val screen = compose.onRoot().getBoundsInRoot()
        val last = compose.onAllNodesWithTag("listPane").fetchSemanticsNodes().maxBy { it.boundsInRoot.right }.boundsInRoot
        assertEven("The last pane's right margin", screen.right - last.right.toDp(), Space.Page, 1.dp)
    }

    private fun Float.toDp() = with(compose.density) { this@toDp.toDp() }

    /** A section shown without its title keeps the same gap above its row as a titled one has above its title (issue #961). */
    @Test fun aHiddenTitleKeepsTheGap() {
        var shown by androidx.compose.runtime.mutableStateOf(true)
        var air = 0.dp
        compose.setContent {
            SiansaTheme {
                air = app.siansa.ui.headingAir()
                Column(Modifier.testTag("top")) {
                    androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalSectionTitleShown provides shown) {
                        app.siansa.ui.Shelf("Your evening", listOf(1, 2), key = { it }) { Box(Modifier.size(60.dp).testTag("tile")) }
                    }
                }
            }
        }
        val titled = compose.onAllNodesWithTag("tile").onFirst().getBoundsInRoot().top - compose.onNodeWithTag("top").getBoundsInRoot().top
        shown = false
        compose.waitForIdle()
        val untitled = compose.onAllNodesWithTag("tile").onFirst().getBoundsInRoot().top - compose.onNodeWithTag("top").getBoundsInRoot().top
        assertTrue("the title takes no room once hidden", untitled < titled)
        // To where the title's letters were (a row with no title over it looked closer).
        assertEven("Gap above the row, hidden title", untitled, app.siansa.ui.SECTION_GAP + air, 1.dp)
        assertTrue("no title text", compose.onAllNodes(hasText("Your evening")).fetchSemanticsNodes().isEmpty())
    }

    /**
     * The floating bar: every tab the same width, and the lit tab's pill with the same room above
     * and below it inside the bar, with names and without.
     */
    @Test fun floatingTabsAreEvenlySpaced() {
        var labels by androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            SiansaTheme {
                Box(Modifier.width(360.dp)) {
                    app.siansa.ui.FloatingTabs(app.siansa.data.NavTab.default, "home", labels = labels, onTab = {})
                }
            }
        }
        listOf(true, false).forEach { named ->
            labels = named
            compose.waitForIdle()
            val bar = compose.onNodeWithTag("floatingTabs").getBoundsInRoot()
            val tabs = app.siansa.data.NavTab.default.map { compose.onNodeWithTag("floatingTab-${it.route}").getBoundsInRoot() }
            val widths = tabs.map { it.right - it.left }
            widths.forEach { assertEven("Tab width, names $named", widths.first(), it, 1.dp) }
            val lit = tabs.first()
            assertEven("Room above and below the tab, names $named", lit.top - bar.top, bar.bottom - lit.bottom, 1.dp)
            val pill = compose.onNodeWithTag("floatingTabPill", useUnmergedTree = true).getBoundsInRoot()
            assertEven("The lit pill centred in its tab, names $named", pill.left - lit.left, lit.right - pill.right, 1.dp)
        }
    }
}
