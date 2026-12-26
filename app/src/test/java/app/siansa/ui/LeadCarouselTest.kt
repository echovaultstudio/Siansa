package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.DpRect
import app.siansa.data.HomeLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Lead, the carousel with one large picture from the page's edge and a small one after it: whichever is at the front
 * starts at the page's edge, the small one ends at the other, and the last one ends there large. A wide screen has two
 * large ones, not one long band.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class LeadCarouselTest {
    @get:Rule val compose = createComposeRule()

    /** What's seen of a picture is cut by the carousel a little inside its bounds: a few dp of slack at a far side. */
    private val slack = 3f

    private fun show(count: Int) {
        val items = (1..count).map { HomeItem("a$it", "Album $it", "Artist $it", open = {}) }
        compose.setContent { SiansaTheme { Box(Modifier.fillMaxWidth()) { HomeLookRow(HomeLook.LEAD, "row", "Recently added", items) } } }
        compose.waitForIdle()
    }

    private fun carousel() = compose.onNodeWithTag(carouselTag(HomeLook.LEAD))

    private fun there(n: Int) = compose.onAllNodesWithText("Album $n", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Where the name on picture [n] stands: at the start of what's seen of its picture, and as wide as the picture. */
    private fun name(n: Int): DpRect {
        assertTrue("Album $n isn't on the page", there(n))
        return compose.onAllNodesWithText("Album $n", useUnmergedTree = true)[0].getBoundsInRoot()
    }

    private fun wide(at: DpRect): Float = (at.right - at.left).value

    @Test fun oneLargeFromThePagesEdgeAndASmallOneAfterIt() {
        show(5)
        val whole = carousel().getBoundsInRoot()
        val edge = Space.Page.value
        val large = leadWidth(5, whole.right - whole.left - Space.Page * 2).value

        assertEquals("the first starts at the page's edge", edge, (name(1).left - whole.left).value, 1f)
        assertEquals("and is the large one", large, wide(name(1)), slack)
        assertEquals("the second starts a step after it", Space.Small.value, (name(2).left - name(1).right).value, slack)

        // A short swipe: a long one drags more than one past before it's let go.
        carousel().performTouchInput { swipeLeft(startX = width * 0.6f, endX = width * 0.35f) }
        compose.waitForIdle()
        assertEquals("the second is at the front, at the page's edge", edge, (name(2).left - whole.left).value, slack)
        assertEquals("and is the large one now", large, wide(name(2)), slack)

        repeat(5) { carousel().performTouchInput { swipeLeft() }; compose.waitForIdle() }
        assertEquals("the last ends at the page's other edge", edge, (whole.right - name(5).right).value, slack)
        assertEquals("large", large, wide(name(5)), slack)
    }

    /** As a Strip's end: let go there while the finger still moves, the last one stays where it is. */
    @Test fun letGoPastItsEndItStaysWhereItIs() {
        show(5)
        compose.mainClock.autoAdvance = false
        carousel().performTouchInput { down(center) }
        repeat(100) {
            carousel().performTouchInput { moveBy(Offset(-40f, 0f)) }
            compose.mainClock.advanceTimeByFrame()
        }
        val held = name(5).left.value
        carousel().performTouchInput { up() }
        repeat(40) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals("the last one in frame $it after it's let go", held, name(5).left.value, 0.5f)
        }
    }

    @Test fun twoThingsAreALargeOneAndASmallOne() {
        show(2)
        val whole = carousel().getBoundsInRoot()
        assertEquals(leadWidth(2, whole.right - whole.left - Space.Page * 2).value, wide(name(1)), slack)
        assertTrue("the second peeks in after it", name(2).left > name(1).right && name(2).left < whole.right - Space.Page)
    }

    @Config(sdk = [35], application = Application::class, qualifiers = "w900dp-h600dp-420dpi")
    @Test fun aWideScreenHasTwoLargeOnesNotOneLongBand() {
        show(6)
        val whole = carousel().getBoundsInRoot()
        val high = (whole.bottom - whole.top).value
        assertEquals("the two are as wide", wide(name(1)), wide(name(2)), slack)
        assertTrue("about twice their height ($high) at most: ${wide(name(1))}", wide(name(1)) in high..high * 2 + slack)
        assertEquals("the third starts a step after them", Space.Small.value, (name(3).left - name(2).right).value, slack)
    }
}
