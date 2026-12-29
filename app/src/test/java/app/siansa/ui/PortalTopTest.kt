package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Portal's title and its three pages: they go with the finger, and a row on a page keeps its own swipes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PortalTopTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var pager: PagerState
    private lateinit var row: LazyListState
    private val inView = mutableMapOf<PortalPanel, () -> Boolean>()

    /** The Portal with a row of tiles and a plain part under it on its first page, and nothing on the others. */
    private fun portal(tiles: Int = 8, theme: ThemeMode = ThemeMode.DARK) {
        compose.setContent {
            SiansaTheme(ThemeChoice(mode = theme)) {
                pager = rememberPagerState { PortalPanel.entries.size }
                PortalPages(pager) { panel, top ->
                    inView[panel] = LocalPageInView.current
                    Column(Modifier.fillMaxSize().padding(top = top).testTag("page-${panel.id}")) {
                        if (panel == PortalPanel.SOUND) {
                            row = rememberLazyListState()
                            LazyRow(state = row, modifier = Modifier.fillMaxWidth().testTag("row")) { items(tiles) { Box(Modifier.size(150.dp).background(Color.Red)) } }
                        }
                        Box(Modifier.fillMaxWidth().height(300.dp).testTag("plain-${panel.id}"))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun swipe(tag: String, dp: Int, steps: Int = 8, ms: Long = 16) {
        compose.onNodeWithTag(tag).performTouchInput {
            down(Offset(if (dp < 0) width * 0.95f else width * 0.05f, centerY))
            repeat(steps) { moveBy(Offset(dp.dp.toPx() / steps, 0f), ms) }
            up()
        }
        compose.waitForIdle()
    }

    private fun on(panel: PortalPanel, what: String) {
        assertEquals(what, panel.ordinal, pager.currentPage)
        assertEquals(what, 0f, pager.currentPageOffsetFraction, 0.001f)
        // Its name is the title, at the page's edge, and no other name is in sight.
        assertEquals(what, Space.Page.value, compose.onNodeWithTag("portalTitle-${panel.id}").getBoundsInRoot().left.value, 1f)
        for (each in PortalPanel.entries) compose.onNodeWithTag("portalTitle-${each.id}").run { if (each == panel) assertIsDisplayed() else assertIsNotDisplayed() }
        compose.onNodeWithTag("portalMarks").assertContentDescriptionEquals("Page ${panel.ordinal + 1} of 3")
    }

    /** What TalkBack offers on the marks: the other pages by name. */
    private fun ways() = compose.onNodeWithTag("portalMarks").fetchSemanticsNode().config[SemanticsActions.CustomActions]

    @Test fun thePagesAreSwiped() {
        portal()
        on(PortalPanel.SOUND, "to begin with")
        swipe("plain-sound", -250)
        on(PortalPanel.VIBE, "swiped on")
        swipe("plain-vibe", 250)
        on(PortalPanel.SOUND, "swiped back")
        swipe("plain-sound", -250)
        swipe("plain-vibe", -250)
        on(PortalPanel.TIME, "swiped to the last")
        swipe("plain-time", -250)
        on(PortalPanel.TIME, "and no further")
    }

    @Test fun talkBackGoesToAnyPage() {
        portal()
        assertEquals(listOf("Go to Create a Vibe", "Go to Time Machine"), ways().map { it.label })
        compose.runOnIdle { ways()[1].action() }
        compose.waitForIdle()
        on(PortalPanel.TIME, "straight to the last")
        assertEquals(listOf("Go to Your Sound", "Go to Create a Vibe"), ways().map { it.label })
    }

    @Test fun halfWayEachNameIsOnItsOwnPage() {
        portal()
        compose.runOnIdle { pager.requestScrollToPage(0, 0.4f) }
        compose.waitForIdle()
        fun left(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.x
        for (panel in listOf(PortalPanel.SOUND, PortalPanel.VIBE)) {
            val edge = with(compose.density) { Space.Page.toPx() }
            assertEquals("$panel", left("page-${panel.id}") + edge, left("portalTitle-${panel.id}"), 2f)
        }
    }

    @Test fun theOtherPagesAreMadeOnceTheFirstIsIn() {
        compose.mainClock.autoAdvance = false
        portal()
        compose.onNodeWithTag("page-sound").assertExists()
        compose.onNodeWithTag("page-time").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        for (panel in PortalPanel.entries) compose.onNodeWithTag("page-${panel.id}").assertExists()
        // They're out of sight, and only the one in view answers a tap on the tab.
        compose.onNodeWithTag("page-time").assertIsNotDisplayed()
        assertEquals(mapOf(PortalPanel.SOUND to true, PortalPanel.VIBE to false, PortalPanel.TIME to false), inView.mapValues { it.value() })
    }

    @Test fun theTitleCanBeSwipedToo() {
        portal()
        swipe("portalTop", -120, steps = 4, ms = 8)
        on(PortalPanel.VIBE, "flicked on")
        swipe("portalTop", -60, steps = 20, ms = 60)
        on(PortalPanel.VIBE, "a slow short drag goes back")
        swipe("portalTop", 120, steps = 4, ms = 8)
        on(PortalPanel.SOUND, "flicked back")
    }

    @Test fun aRowKeepsItsSwipeUntilItIsAtItsEnd() {
        portal()
        swipe("row", -300)
        on(PortalPanel.SOUND, "the row moved")
        assertTrue(row.canScrollBackward)
        // Nearly at its end: the swipe that gets it there stops there.
        compose.onNodeWithTag("row").performScrollToIndex(6)
        compose.onNodeWithTag("row").performTouchInput { down(center); moveBy(Offset(40.dp.toPx(), 0f)); up() }
        compose.waitForIdle()
        swipe("row", -350)
        assertFalse("the row is at its end", row.canScrollForward)
        on(PortalPanel.SOUND, "the row's own swipe doesn't turn the page")
        swipe("row", -250)
        on(PortalPanel.VIBE, "a new one does")
    }

    @Test fun aRowThatFitsLetsThePageTurn() {
        portal(tiles = 1)
        swipe("row", -250)
        on(PortalPanel.VIBE, "nothing to scroll")
    }

    @Test fun aRowsLongestWordsMoveNothingUnderIt() {
        val lines = listOf("Short", "Short", "Short", "Short", "Rolling breaks and weighty sub bass for the way home, late", "Short", "Short")
        compose.setContent {
            SiansaTheme {
                CompositionLocalProvider(LocalCoverDraw provides { _, _, m, _, _ -> Box(m) }) {
                    Column {
                        MixTiles(lines.mapIndexed { i, line -> CrateRecord("m$i", "Mix $i", line, listOf("a", "b", "c", "d"), emptyList(), onOpen = {}, own = "beats-cover:api/mixes/cover/k$i#named") })
                        Box(Modifier.fillMaxWidth().height(40.dp).testTag("below"))
                    }
                }
            }
        }
        fun below() = compose.onNodeWithTag("below").getBoundsInRoot().top
        val before = below()
        for (i in listOf(4, 6, 0)) {
            compose.onNodeWithTag("portalRow").performScrollToIndex(i)
            assertEquals("at $i", before, below())
        }
    }

    /** A part of the Portal is laid out as a row of Home: the title, the first tile and the gaps where Home's are, with a pin or without. */
    @Test fun aPartIsSpacedAsARowOfHome() {
        val mixes = (1..3).map { CrateRecord("m$it", "Mix $it", "Rolling breaks", listOf("a"), emptyList(), onOpen = {}) }
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(LocalCoverDraw provides { _, _, m, _, _ -> androidx.compose.foundation.layout.Box(m) }) {
                    AsHomeIs(app.siansa.data.AppSettings(homeGap = 4)) {
                        Column {
                            Column(Modifier.testTag("home")) { Shelf("Home", mixes, key = { it.key }) { MixMosaicTile(it) } }
                            Column(Modifier.testTag("portal")) { PartTitle("Portal", PartPin(false, "x") {}); MixTiles(mixes) }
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

    @Test fun yourSoundTakesHomesColourIntensityAndSpacing() {
        var seen: Triple<app.siansa.data.PictureColours, CardStrength, androidx.compose.ui.unit.Dp>? = null
        compose.setContent {
            AsHomeIs(app.siansa.data.AppSettings(homeColour = app.siansa.data.PictureColours.GLOW, homeIntensity = 40, homeGap = 0)) {
                seen = Triple(LocalPictureColours.current, LocalCardStrength.current, LocalSectionGap.current)
            }
        }
        compose.waitForIdle()
        assertEquals(Triple(app.siansa.data.PictureColours.GLOW, CardStrength.of(40), Space.Small), seen)
    }

    @Test fun theMarksChangeOverWithTheFinger() {
        assertEquals(listOf(1f, 0f, 0f), (0..2).map { markHere(0f, it) })
        assertEquals(listOf(0.75f, 0.25f, 0f), (0..2).map { markHere(0.25f, it) })
        assertEquals(listOf(0f, 0f, 1f), (0..2).map { markHere(2f, it) })
    }

    @Test fun aSwipeOfTheTitleLandsWhereItWasGoing() {
        assertEquals(1, pageToLandOn(0.2f, flicked = 900f, count = 3))
        assertEquals(0, pageToLandOn(0.2f, flicked = 0f, count = 3))
        assertEquals(1, pageToLandOn(0.6f, flicked = 0f, count = 3))
        assertEquals(0, pageToLandOn(0.8f, flicked = -900f, count = 3))
        assertEquals(1, pageToLandOn(1.8f, flicked = -900f, count = 3))
        assertEquals(2, pageToLandOn(2f, flicked = 900f, count = 3))
        assertEquals(0, pageToLandOn(0f, flicked = -900f, count = 3))
    }

    @Test fun theMarksAreLightOverTheTimeMachineAlone() {
        assertEquals(listOf(400f, 400f, 200f, 0f), listOf(0f, 1f, 1.5f, 2f).map { darkFrom(it, 400f) })
        portal(theme = ThemeMode.LIGHT)
        on(PortalPanel.SOUND, "in a light theme")
    }
}
