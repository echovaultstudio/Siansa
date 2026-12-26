package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import app.siansa.data.HomeLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/**
 * A Strip let go while the finger is still moving comes to rest without shaking: at its end the row stays where it
 * is (it jumped back and forth for a moment), and after a flick it glides on one way and stops.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class StripEndTest {
    @get:Rule val compose = createComposeRule()

    private val strip = carouselTag(HomeLook.STRIP)

    /** Where each picture's name starts, for the pictures on the page. */
    private fun starts(count: Int): Map<Int, Float> = (1..count).mapNotNull { n ->
        val names = compose.onAllNodesWithText("Album $n", useUnmergedTree = true)
        if (names.fetchSemanticsNodes().isEmpty()) return@mapNotNull null
        names[0].getBoundsInRoot().takeIf { it.right > it.left }?.let { n to it.left.value }
    }.toMap()

    /** Where the last of [count] pictures' name starts; it has to be on the page. */
    private fun last(count: Int): Float = starts(count)[count] ?: throw AssertionError("picture $count isn't on the page: ${starts(count)}")

    private fun show(count: Int) {
        val items = (1..count).map { HomeItem("a$it", "Album $it", "Artist $it", open = {}) }
        compose.setContent { SiansaTheme { Box(Modifier.fillMaxWidth()) { HomeLookRow(HomeLook.STRIP, "row", "Recently added", items) } } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    /** The finger goes [frames] frames to the left, [step] px each, and lets go still moving. */
    private fun dragAndLetGo(frames: Int, step: Float) {
        compose.onNodeWithTag(strip).performTouchInput { down(center) }
        repeat(frames) {
            compose.onNodeWithTag(strip).performTouchInput { moveBy(Offset(-step, 0f)) }
            compose.mainClock.advanceTimeByFrame()
        }
    }

    @Test fun letGoPastItsEndTheRowStaysWhereItIs() = staysAtItsEnd(5)

    /** With more pictures than a few, the same. */
    @Test fun aLongRowLetGoPastItsEndStaysToo() = staysAtItsEnd(8)

    private fun staysAtItsEnd(count: Int) {
        show(count)
        // Far past the last picture: the row is at its end long before the finger stops.
        dragAndLetGo(frames = 150, step = 40f)
        val held = last(count)
        compose.onNodeWithTag(strip).performTouchInput { up() }
        val after = (1..40).map { compose.mainClock.advanceTimeByFrame(); last(count) }
        val moved = after.maxOf { abs(it - held) }
        assertTrue("$count pictures: the last one stays where it was held ($held), moved by $moved: $after", moved < 0.5f)
        // And that is its end: the last picture ends at the page's edge (its place is cut a little inside its bounds).
        val row = compose.onNodeWithTag(strip).getBoundsInRoot()
        val pictures = compose.onAllNodesWithTag("carouselPicture", useUnmergedTree = true)
        val ends = (0 until pictures.fetchSemanticsNodes().size).map { pictures[it].getBoundsInRoot() }.filter { it.right > it.left }.maxOf { it.right }
        assertEquals("the last picture ends at the page's edge", Space.Page.value, (row.right - ends).value, 2f)
    }

    /**
     * The pictures stand where they did when the gap was the carousel's own: the first at the page's edge, the second
     * a picture and a gap after it. Should Material size a Strip's places another way, this says so.
     */
    @Test fun thePicturesStandAPictureAndAGapApart() {
        show(5)
        val at = starts(5)
        assertEquals("the first picture starts at the page's edge", Space.Page.value, at.getValue(1), 1f)
        val step = at.getValue(2) - at.getValue(1)
        assertTrue("the second starts a picture and a gap after the first: $step dp", step in 156f..164f)
    }

    @Test fun afterAFlickItGlidesOnOneWayAndStops() {
        show(12)
        dragAndLetGo(frames = 6, step = 60f)
        var before = starts(12)
        val atLetGo = before
        compose.onNodeWithTag(strip).performTouchInput { up() }
        repeat(120) {
            compose.mainClock.advanceTimeByFrame()
            val now = starts(12)
            // Not a step back, for any picture seen in both frames.
            for ((n, at) in now) before[n]?.let { was -> assertTrue("picture $n went back from $was to $at in frame $it", at <= was + 0.1f) }
            before = now
        }
        val both = atLetGo.keys.intersect(before.keys)
        assertTrue("a picture seen when the finger let go is still on the page: $atLetGo, $before", both.isNotEmpty())
        val gone = both.maxOf { atLetGo.getValue(it) - before.getValue(it) }
        assertTrue("it glided on after the finger let go: $gone", gone > 20f)
        // And there it stays.
        val rest = before
        repeat(10) { compose.mainClock.advanceTimeByFrame() }
        assertEquals(rest, starts(12))
    }
}
