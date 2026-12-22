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
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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

/** The Portal's names and its three pages: they go with the finger, and a row on a page keeps its own swipes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PortalTopTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var pager: PagerState
    private lateinit var row: LazyListState

    /** The Portal with a row of tiles and a plain part under it on its first page, and nothing on the others. */
    private fun portal(tiles: Int = 8, theme: ThemeMode = ThemeMode.DARK) {
        compose.setContent {
            SiansaTheme(ThemeChoice(mode = theme)) {
                pager = rememberPagerState { PortalPanel.entries.size }
                PortalPages(pager) { panel, top ->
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
        compose.onNodeWithTag("portalPanel-${panel.id}", useUnmergedTree = true).assertIsSelected()
    }

    @Test fun thePagesAreSwipedAndTheirNamesTapped() {
        portal()
        on(PortalPanel.SOUND, "to begin with")
        compose.onNodeWithTag("portalPanel-vibe").assertIsNotSelected()
        swipe("plain-sound", -250)
        on(PortalPanel.VIBE, "swiped on")
        swipe("plain-vibe", 250)
        on(PortalPanel.SOUND, "swiped back")
        compose.onNodeWithTag("portalPanel-vibe").performClick()
        compose.waitForIdle()
        on(PortalPanel.VIBE, "its name tapped")
        // The next name has come into view.
        compose.onNodeWithTag("portalPanel-time").performClick()
        compose.waitForIdle()
        on(PortalPanel.TIME, "the last name tapped")
        // And the ones before it stay in reach, one at a time.
        compose.onNodeWithTag("portalPanel-vibe").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("portalPanel-sound").performClick()
        compose.waitForIdle()
        on(PortalPanel.SOUND, "back by the names")
    }

    @Test fun theNamesCanBeSwipedToo() {
        portal()
        swipe("portalTop", -120, steps = 4, ms = 8)
        on(PortalPanel.VIBE, "flicked on")
        swipe("portalTop", -60, steps = 20, ms = 60)
        on(PortalPanel.VIBE, "a slow short drag goes back")
        swipe("portalTop", 120, steps = 4, ms = 8)
        on(PortalPanel.SOUND, "flicked back")
    }

    @Test fun theLineIsUnderTheNameOfThePage() {
        portal()
        fun under(panel: PortalPanel) {
            val name = compose.onNodeWithTag("portalPanel-${panel.id}", useUnmergedTree = true).getBoundsInRoot()
            val line = compose.onNodeWithTag("portalLine", useUnmergedTree = true).getBoundsInRoot()
            assertEquals("$panel", name.left.value, line.left.value, 1f)
            assertEquals("$panel", name.right.value, line.right.value, 1f)
        }
        under(PortalPanel.SOUND)
        assertEquals("at the page's edge", Space.Page.value, compose.onNodeWithTag("portalLine", useUnmergedTree = true).getBoundsInRoot().left.value, 1f)
        swipe("plain-sound", -250)
        under(PortalPanel.VIBE)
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

    @Test fun theLineStretchesFromNameToName() {
        val places = NamePlaces.of(listOf(100, 200, 150), gap = 20)
        assertEquals(listOf(0f, 120f, 340f), places.lefts)
        assertEquals(0f..100f, places.line(0f))
        assertEquals(120f..320f, places.line(1f))
        assertEquals(340f..490f, places.line(2f))
        // Half way its front edge is most of the way there and its back edge has hardly left.
        assertEquals(30f..265f, places.line(0.5f))
        // Never past either end.
        assertEquals(places.line(0f), places.line(-0.3f))
        assertEquals(places.line(2f), places.line(2.4f))
        // The names move over to have the page's in the middle, but not past the first one or the last.
        assertEquals(listOf(0f, 35f, 70f, 190f), listOf(0f, 0.5f, 1f, 2f).map { places.shift(it, room = 300) })
        assertEquals(0f, places.shift(2f, room = 600), 0f)
    }

    @Test fun aSwipeOfTheNamesLandsWhereItWasGoing() {
        assertEquals(1, pageToLandOn(0.2f, flicked = 900f, count = 3))
        assertEquals(0, pageToLandOn(0.2f, flicked = 0f, count = 3))
        assertEquals(1, pageToLandOn(0.6f, flicked = 0f, count = 3))
        assertEquals(0, pageToLandOn(0.8f, flicked = -900f, count = 3))
        assertEquals(1, pageToLandOn(1.8f, flicked = -900f, count = 3))
        assertEquals(2, pageToLandOn(2f, flicked = 900f, count = 3))
        assertEquals(0, pageToLandOn(0f, flicked = -900f, count = 3))
    }

    @Test fun theNamesAreLightOverTheTimeMachineAlone() {
        assertEquals(listOf(400f, 400f, 200f, 0f), listOf(0f, 1f, 1.5f, 2f).map { darkFrom(it, 400f) })
        assertEquals(1f, nameStrength(1f, 1), 0f)
        assertEquals(0.8f, nameStrength(0.5f, 1), 0.001f)
        assertEquals(0.6f, nameStrength(0f, 2), 0.001f)
        // In a light theme the names are drawn a second time for it, and still there once to be found.
        portal(theme = ThemeMode.LIGHT)
        compose.onNodeWithTag("portalPanel-sound").assertIsSelected()
    }
}
