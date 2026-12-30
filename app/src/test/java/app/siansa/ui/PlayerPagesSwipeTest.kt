package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A swipe between the cover and the second page, however short, slow or quick, always comes to rest on one of the two.
 * What's launched waits its turn here ([StandardTestDispatcher]), as it does on a phone: run at once, as a test's
 * launches otherwise are, a move that arrives after the finger let go can't be seen.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class PlayerPagesSwipeTest {
    @get:Rule val compose = createComposeRule(StandardTestDispatcher())

    private lateinit var pages: PlayerPages

    /** Now playing's two pages with the name under them, as the player lays them out. */
    private fun player(moves: Boolean = true, name: Modifier = Modifier.height(80.dp)) {
        compose.setContent {
            val scope = rememberCoroutineScope()
            pages = remember { PlayerPages(scope) }
            pages.moves = moves
            pages.slidePx = SLIDE
            Column(Modifier.fillMaxSize()) {
                CoverPages(pages, cover = { Box(Modifier.fillMaxSize()) }) { Box(Modifier.fillMaxSize().testTag("info")) }
                Box(name) { Box(Modifier.fillMaxWidth().height(80.dp).pageDrag(pages).testTag("name")) }
            }
        }
        compose.waitForIdle()
    }

    private fun startOn(page: Int) {
        compose.runOnIdle { pages.show(page) }
        restsOn(page, "to start with")
    }

    private fun touch(tag: String, block: TouchInjectionScope.() -> Unit) { compose.onNodeWithTag(tag).performTouchInput(block) }

    /** A swipe of [px] (to the left below zero) in [steps] moves, [ms] apart. */
    private fun swipe(px: Float, steps: Int, ms: Long, on: String = "name") = touch(on) {
        down(Offset(if (px < 0) width * 0.9f else width * 0.1f, centerY))
        repeat(steps) { moveBy(Offset(px / steps, 0f), ms) }
        up()
    }

    /** Until nothing moves any more: a frame for what waits its turn, which isn't counted as movement yet, then the rest. */
    private fun settle() {
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    private fun restsOn(page: Int, what: String) {
        settle()
        assertEquals(what, page.toFloat(), pages.at, 0f)
        assertEquals(what, page == 1, pages.onSecond)
    }

    @Test fun aQuickShortSwipeGoesItsWay() {
        player()
        swipe(-280f, steps = 4, ms = 8)
        restsOn(1, "left")
        swipe(280f, steps = 4, ms = 8)
        restsOn(0, "right")
    }

    @Test fun aSlowShortSwipeGoesBack() {
        player()
        swipe(-200f, steps = 10, ms = 60)
        restsOn(0, "from the cover")
        startOn(1)
        swipe(200f, steps = 10, ms = 60)
        restsOn(1, "from the second page")
    }

    @Test fun everySwipeRestsOnAPage() {
        player()
        for (from in 0..1) for (px in listOf(30, 60, 120, 250, 450, 700)) for (way in listOf(-1, 1)) for ((steps, ms) in listOf(1 to 8L, 3 to 8L, 5 to 16L, 8 to 90L)) {
            startOn(from)
            swipe(px.toFloat() * way, steps, ms)
            settle()
            assertTrue("$px px $way from $from in $steps moves of $ms ms: rests at ${pages.at}", pages.at == 0f || pages.at == 1f)
        }
    }

    @Test fun theSecondPageSwipedAwayLeavesNothingBehind() {
        // It leaves the screen as the cover comes back, while the glide it started is still under way.
        player()
        for (ms in listOf(4L, 8L, 16L)) {
            startOn(1)
            swipe(300f, steps = 4, ms = ms, on = "info")
            restsOn(0, "$ms ms")
            compose.onNodeWithTag("info").assertDoesNotExist()
        }
    }

    @Test fun aPageCaughtWhileItGlidesFollowsTheFingerAndGlidesOn() {
        player()
        compose.mainClock.autoAdvance = false
        swipe(-280f, steps = 4, ms = 8)
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        assertTrue("on its way: ${pages.at}", pages.at > 0.2f && pages.at < 1f)
        touch("name") { down(Offset(width * 0.1f, centerY)); repeat(4) { moveBy(Offset(100f, 0f), 8) } }
        val held = pages.at
        repeat(10) { compose.mainClock.advanceTimeByFrame() }
        assertEquals("held by the finger", held, pages.at, 0f)
        touch("name") { up() }
        compose.mainClock.autoAdvance = true
        restsOn(0, "let go to the right")
    }

    @Test fun drawnSmallerThePagesStayUnderTheFinger() {
        // Drawn at half its size, the name itself measures twice what the finger does on the screen.
        player(name = Modifier.height(40.dp).shrinkToFit())
        touch("name") { down(Offset(width * 0.9f, centerY)); moveBy(Offset(-200f, 0f), 60) }
        val before = pages.at
        touch("name") { moveBy(Offset(-200f, 0f), 60) }
        compose.runOnIdle { assertEquals(200f / SLIDE, pages.at - before, 0.002f) }
        touch("name") { up() }
        settle()
        swipe(-280f, steps = 8, ms = 60)
        restsOn(0, "a slow short swipe is no flick")
    }

    @Test fun withoutMotionItIsThereAtOnce() {
        player(moves = false)
        swipe(-280f, steps = 4, ms = 8)
        restsOn(1, "left")
        compose.runOnIdle { pages.reset() }
        restsOn(0, "no second page any more")
    }

    private companion object {
        const val SLIDE = 1080f
    }
}
