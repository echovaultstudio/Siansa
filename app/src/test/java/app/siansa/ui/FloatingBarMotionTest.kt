package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.siansa.data.NavTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A change of tab on the Floating bar moves as the Classic bar's does: the pill grows from its middle on the tab chosen
 * and shrinks away on the one left, instead of jumping from one to the other.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class FloatingBarMotionTest {
    @get:Rule val compose = createComposeRule()

    private fun pill(tab: NavTab) = compose.onNodeWithTag("floatingTabPillFill-${tab.route}", useUnmergedTree = true).getBoundsInRoot()
    private fun wide(tab: NavTab) = pill(tab).let { (it.right - it.left).value }

    @Test fun thePillGrowsOnTheTabChosenAndShrinksOnTheOneLeft() {
        var current by mutableStateOf(NavTab.HOME.route)
        compose.setContent { SiansaTheme { FloatingTabs(NavTab.default, current, labels = true, onTab = {}) } }
        compose.waitForIdle()
        val full = wide(NavTab.HOME)
        assertEquals("the open tab's pill is whole", 56f, full, 0.5f)
        assertEquals("another tab has none", 0f, wide(NavTab.SEARCH), 0.5f)
        val middle = compose.onNodeWithTag("floatingTab-${NavTab.SEARCH.route}", useUnmergedTree = true).getBoundsInRoot().let { (it.left + it.right) / 2 }

        // Another tab, and a moment later: both pills are on their way, neither whole nor gone.
        compose.mainClock.autoAdvance = false
        current = NavTab.SEARCH.route
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(96)
        val growing = wide(NavTab.SEARCH)
        val shrinking = wide(NavTab.HOME)
        assertTrue("the chosen tab's pill is growing: $growing", growing > 2f && growing < full - 2f)
        assertTrue("the pill of the tab left is shrinking: $shrinking", shrinking > 2f && shrinking < full - 2f)
        assertEquals("it grows from the middle of its tab", middle.value, pill(NavTab.SEARCH).let { (it.left + it.right) / 2 }.value, 0.6f)

        // Come to rest: whole on the tab chosen, gone from the one left.
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("whole on the tab chosen", full, wide(NavTab.SEARCH), 0.5f)
        assertEquals("gone from the tab left", 0f, wide(NavTab.HOME), 0.5f)
    }
}
