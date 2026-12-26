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
        val held = starts(count).getValue(count)
        compose.onNodeWithTag(strip).performTouchInput { up() }
        val after = (1..40).map { compose.mainClock.advanceTimeByFrame(); starts(count).getValue(count) }
        val moved = after.maxOf { abs(it - held) }
        assertTrue("$count pictures: the last one stays where it was held ($held), moved by $moved: $after", moved < 0.5f)
        // And that is its end: the first picture has gone, the last one is whole.
        assertTrue("the first picture is off the page", 1 !in starts(count))
    }

    @Test fun afterAFlickItGlidesOnOneWayAndStops() {
        show(12)
        dragAndLetGo(frames = 6, step = 60f)
        var before = starts(12)
        val let = before
        compose.onNodeWithTag(strip).performTouchInput { up() }
        repeat(120) {
            compose.mainClock.advanceTimeByFrame()
            val now = starts(12)
            // Not a step back, for any picture seen in both frames.
            for ((n, at) in now) before[n]?.let { was -> assertTrue("picture $n went back from $was to $at in frame $it", at <= was + 0.1f) }
            before = now
        }
        val gone = let.keys.intersect(before.keys).maxOfOrNull { let.getValue(it) - before.getValue(it) } ?: Float.MAX_VALUE
        assertTrue("it glided on after the finger let go: $gone", gone > 20f)
        // And there it stays.
        val rest = before
        repeat(10) { compose.mainClock.advanceTimeByFrame() }
        assertEquals(rest, starts(12))
    }
}
