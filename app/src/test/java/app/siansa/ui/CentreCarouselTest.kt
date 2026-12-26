package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import app.siansa.data.HomeLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Centre, the carousel with one large picture in the middle: the first one starts at the page's edge with the ones
 * beside it peeking in, a swipe brings the next one to the middle with as much room at its left as at its right, and
 * the last one ends at the page's other edge. A wide screen has two large ones, not one long band.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class CentreCarouselTest {
    @get:Rule val compose = createComposeRule()

    /** Where the name on picture [n] stands: at the start of what's seen of its picture, and as wide as the picture. */
    private fun name(n: Int): DpRect {
        val names = compose.onAllNodesWithText("Album $n", useUnmergedTree = true)
        assertTrue("Album $n isn't on the page", names.fetchSemanticsNodes().isNotEmpty())
        return names[0].getBoundsInRoot()
    }

    private fun near(what: String, expected: Float, actual: Float, by: Float) = assertEquals(what, expected, actual, by)

    @Test fun oneLargeInTheMiddleFromEdgeToEdge() {
        val items = (1..5).map { HomeItem("a$it", "Album $it", "Artist $it", open = {}) }
        compose.setContent { SiansaTheme { Box(Modifier.fillMaxWidth()) { HomeLookRow(HomeLook.CENTRE, "row", "Recently added", items) } } }
        compose.waitForIdle()
        val whole = compose.onNodeWithTag(carouselTag(HomeLook.CENTRE)).getBoundsInRoot()
        val edge = Space.Page.value
        // What's seen of a picture is cut by the carousel a little inside its bounds: a few dp of slack at a far side.
        val slack = 3f

        // As it comes: the first one large, from the page's edge, and the second peeking in after it.
        val first = name(1)
        near("the first starts at the page's edge", edge, (first.left - whole.left).value, 1f)
        assertTrue("the first is the large one: ${first.right - first.left}", first.right - first.left > (whole.right - whole.left) / 2)
        assertTrue("the second peeks in at its side", name(2).left >= first.right - slack.dp && name(2).left < whole.right - Space.Page)

        // One swipe: the second is the large one, in the middle, with room for the first and the third at its sides.
        // A short swipe: a long one drags more than one past before it's let go.
        compose.onNodeWithTag(carouselTag(HomeLook.CENTRE)).performTouchInput { swipeLeft(startX = width * 0.6f, endX = width * 0.35f) }
        compose.waitForIdle()
        val second = name(2)
        near("the second has as much room at its left as at its right", (second.left - whole.left).value, (whole.right - second.right).value, slack)
        assertTrue("room at its sides for the ones beside it: ${second.left - whole.left}", second.left - whole.left > Space.Page + Space.Small)
        assertTrue("one swipe moves one along, no further: ${second.right - second.left}", second.right - second.left > (whole.right - whole.left) / 2)

        // Swiped to the end, and on: the carousel stops at its last one, large, up to the page's other edge.
        repeat(items.size) { compose.onNodeWithTag(carouselTag(HomeLook.CENTRE)).performTouchInput { swipeLeft() }; compose.waitForIdle() }
        near("the last ends at the page's edge", edge, (whole.right - name(5).right).value, slack)
    }

    /** A wide screen: no long band that cuts most of a cover away, but two large ones, each about twice its height at most. */
    @Config(sdk = [35], application = Application::class, qualifiers = "w900dp-h600dp-420dpi")
    @Test fun aWideScreenHasTwoLargeOnesNotOneLongBand() {
        val items = (1..6).map { HomeItem("a$it", "Album $it", "Artist $it", open = {}) }
        compose.setContent { SiansaTheme { Box(Modifier.fillMaxWidth()) { HomeLookRow(HomeLook.CENTRE, "row", "Recently added", items) } } }
        compose.waitForIdle()
        val seen = (1..6).filter { compose.onAllNodesWithText("Album $it", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }.map { name(it) }
        val whole = compose.onNodeWithTag(carouselTag(HomeLook.CENTRE)).getBoundsInRoot()
        val high = (whole.bottom - whole.top).value
        val wide = seen.map { (it.right - it.left).value }
        for (one in wide) assertTrue("about twice its height ($high) at most: $wide", one <= high * 2 + 3f)
        assertEquals("two large ones, the rest peeking in: $wide", 2, wide.count { it > high })
    }
}
