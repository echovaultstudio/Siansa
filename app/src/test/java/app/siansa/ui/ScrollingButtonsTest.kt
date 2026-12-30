package app.siansa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A page's buttons work while any of them shows; faded out of sight they take no taps and aren't read out, until they're back. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class ScrollingButtonsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun goneTheyTakeNoTaps() {
        var bar by mutableFloatStateOf(-5_000f)
        var taps by mutableIntStateOf(0)
        compose.setContent {
            Box(Modifier.testTag("page")) {
                ScrollingButtons({ bar }) { Box(Modifier.size(60.dp).testTag("play").clickable { taps++ }) }
            }
        }
        fun tap(at: Float): Int {
            compose.runOnIdle { bar = at }
            compose.waitForIdle()
            compose.onNodeWithTag("page").performTouchInput { click() }
            return compose.runOnIdle { taps }
        }
        assertEquals("Far from the bar", 1, tap(-5_000f))
        assertEquals("Fading", 2, tap(0f))
        assertEquals("Gone", 2, tap(5_000f))
        compose.onAllNodesWithTag("play").assertCountEquals(0)
        assertEquals("Back again", 3, tap(-5_000f))
        compose.onAllNodesWithTag("play").assertCountEquals(1)
    }
}
