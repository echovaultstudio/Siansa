package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import app.siansa.data.HomeEdge
import app.siansa.data.HomeLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A row's Edge: edge to edge, a row that's swiped starts at the very edge of the screen, the page's edge further out
 * than in line; its title stays where it was, and so does a row with nothing to swipe.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class HomeEdgeShownTest {
    @get:Rule val compose = createComposeRule()

    private var edge by mutableStateOf(HomeEdge.IN_LINE)
    private var density = 1f

    private fun show(look: HomeLook, count: Int) {
        val items = (1..count).map { HomeItem("a$it", "Album $it", "Artist $it", open = {}) }
        compose.setContent {
            SiansaTheme {
                density = androidx.compose.ui.platform.LocalDensity.current.density
                CompositionLocalProvider(LocalRowInset provides insetOf(edge)) { Box(Modifier.fillMaxWidth()) { HomeLookRow(look, "row", "Recently added", items) } }
            }
        }
        compose.waitForIdle()
    }

    /** Where the row's title starts. */
    private fun title(): Float = compose.onAllNodesWithText("Recently added", useUnmergedTree = true)[0].getBoundsInRoot().left.value

    /**
     * Where the row's cards start: the left of its first card, by what each card type has to go by. A list's panes; a
     * carousel's first name, which stands at the start of what's seen of its picture (a carousel's picture is cut to
     * what's seen, so where it's laid out isn't where it shows); else the leftmost thing a tap opens.
     */
    private fun cards(look: HomeLook): Float {
        if (look in HomeLook.MATERIAL - HomeLook.PLAIN) return compose.onAllNodesWithText("Album 1", useUnmergedTree = true)[0].getBoundsInRoot().left.value
        val tag = if (look == HomeLook.LIST) "listPane" else null
        val all = if (tag != null) compose.onAllNodesWithTag(tag, useUnmergedTree = true) else compose.onAllNodes(hasClickAction(), useUnmergedTree = true)
        val starts = all.fetchSemanticsNodes().filter { it.size.width > 0 }.map { it.positionInRoot.x }
        assertTrue("$look: the row has cards", starts.isNotEmpty())
        return starts.min() / density
    }

    /** How far the row's first card moves out, and its title, from in line to edge to edge. */
    private fun moved(look: HomeLook, count: Int = 9): Pair<Float, Float> {
        show(look, count)
        val card = cards(look)
        val title = title()
        edge = HomeEdge.EDGE
        compose.waitForIdle()
        if (edged(look) && count > 4) assertEquals("$look: edge to edge its first card starts at the screen's edge", 0f, cards(look), 1f)
        return (card - cards(look)) to (title - title())
    }

    private fun startsAtTheEdge(look: HomeLook) {
        val (card, title) = moved(look)
        assertEquals("$look: its first card is the page's edge further out", Space.Page.value, card, 1f)
        assertEquals("$look: its title stays in line", 0f, title, 0.01f)
    }

    private fun staysInLine(look: HomeLook, count: Int) {
        val (card, title) = moved(look, count)
        assertEquals("$look with $count: its first card stays where it was", 0f, card, 0.01f)
        assertEquals("$look with $count: its title stays in line", 0f, title, 0.01f)
    }

    @Test fun tilesStartAtTheEdge() = startsAtTheEdge(HomeLook.TILES)
    @Test fun aListStartsAtTheEdge() = startsAtTheEdge(HomeLook.LIST)
    @Test fun storiesStartAtTheEdge() = startsAtTheEdge(HomeLook.STORIES)
    @Test fun spotlightStartsAtTheEdge() = startsAtTheEdge(HomeLook.SPOTLIGHT)
    @Test fun wideStartsAtTheEdge() = startsAtTheEdge(HomeLook.WIDE)
    @Test fun browseStartsAtTheEdge() = startsAtTheEdge(HomeLook.BROWSE)
    @Test fun stripStartsAtTheEdge() = startsAtTheEdge(HomeLook.STRIP)
    @Test fun centreStartsAtTheEdge() = startsAtTheEdge(HomeLook.CENTRE)
    @Test fun leadStartsAtTheEdge() = startsAtTheEdge(HomeLook.LEAD)
    @Test fun plainStartsAtTheEdge() = startsAtTheEdge(HomeLook.PLAIN)

    /** Its front cover is in the middle of the screen either way. */
    @Test fun aCarouselStaysAsItIs() = staysInLine(HomeLook.CAROUSEL, 9)

    /** Nothing to swipe: a grid is in line with the page. */
    @Test fun aGridStaysInLine() = staysInLine(HomeLook.COVER_GRID, 9)

    /** One card as wide as the page has nothing to swipe either. */
    @Test fun oneSpotlightCardStaysInLine() = staysInLine(HomeLook.SPOTLIGHT, 1)
    @Test fun aListOfOneCardStaysInLine() = staysInLine(HomeLook.LIST, 3)

    @Test fun everyCardTypeIsOneOrTheOther() {
        val edged = HomeLook.OFFERED.filter(::edged).toSet()
        assertEquals(setOf(HomeLook.TILES, HomeLook.LIST, HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE, HomeLook.BROWSE, HomeLook.STRIP, HomeLook.CENTRE, HomeLook.LEAD, HomeLook.PLAIN), edged)
        assertFalse(edged(HomeLook.CAROUSEL))
        assertEquals(Space.Page, insetOf(HomeEdge.IN_LINE))
        assertEquals(0f, insetOf(HomeEdge.EDGE).value, 0f)
    }

    /** Edge to edge a Lead's large picture takes the room the page's edges had: the small one after it stays as wide, and ends at the screen's edge. */
    @Test fun aLeadsLargePictureTakesThePagesEdges() {
        show(HomeLook.LEAD, 6)
        fun name(n: Int) = compose.onAllNodesWithText("Album $n", useUnmergedTree = true)[0].getBoundsInRoot()
        val inLine = (name(1).right - name(1).left).value
        edge = HomeEdge.EDGE
        compose.waitForIdle()
        assertEquals("the large one is both of the page's edges wider", inLine + Space.Page.value * 2, (name(1).right - name(1).left).value, 1f)
        assertEquals("the small one starts a step after it", Space.Small.value, (name(2).left - name(1).right).value, 3f)
        assertEquals("and has the rest, to the screen's edge", 56f, 411f - name(2).left.value, 3f)
    }

    /** Edge to edge a Strip's last picture ends at the screen's edge, its gap past it; in line it ends at the page's edge. */
    @Test fun aStripEndsAtTheScreensEdge() {
        edge = HomeEdge.EDGE
        show(HomeLook.STRIP, 6)
        val strip = carouselTag(HomeLook.STRIP)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(strip).performTouchInput { down(center) }
        repeat(150) {
            compose.onNodeWithTag(strip).performTouchInput { moveBy(Offset(-40f, 0f)) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.onNodeWithTag(strip).performTouchInput { up() }
        repeat(40) { compose.mainClock.advanceTimeByFrame() }
        val row = compose.onNodeWithTag(strip).getBoundsInRoot()
        val pictures = compose.onAllNodesWithTag("carouselPicture", useUnmergedTree = true)
        val ends = (0 until pictures.fetchSemanticsNodes().size).map { pictures[it].getBoundsInRoot() }.filter { it.right > it.left }.maxOf { it.right }
        assertEquals("the row is as wide as the screen", 411f, (row.right - row.left).value, 1f)
        assertEquals("the last picture ends at the screen's edge", 0f, (row.right - ends).value, 2f)
        assertTrue("and it is the last one", compose.onAllNodesWithText("Album 6", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
