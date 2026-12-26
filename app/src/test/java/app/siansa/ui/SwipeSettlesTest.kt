package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A swipe on a song's row acts once, when the row is let go past the line and has come to rest there: never while it
 * is still under the finger, however often it's dragged across the middle (which ran "play next" and "remove" over and
 * over), and the row comes back to be swiped again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class SwipeSettlesTest {
    @get:Rule val compose = createComposeRule()

    private var removed = 0
    private var next = 0

    private fun row(playNext: Boolean = true) {
        compose.setContent {
            SiansaTheme {
                Box(Modifier.width(360.dp).testTag("queued")) {
                    QueueSwipes(rowColour = QUEUE_ROW, onRemove = { removed++ }, onPlayNext = if (playNext) ({ next++ }) else null) { background ->
                        Box(Modifier.then(background).fillMaxWidth().height(56.dp))
                    }
                }
            }
        }
    }

    @Test fun rightThenLeftEachActsOnce() {
        row()
        compose.onNodeWithTag("queued").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals("play next after a right swipe", 1 to 0, next to removed)
        compose.onNodeWithTag("queued").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals("taken out after a left swipe, not moved again", 1 to 1, next to removed)
    }

    @Test fun draggedBackAndForthNothingRunsUntilItIsLetGo() {
        row()
        compose.onNodeWithTag("queued").performTouchInput {
            down(center)
            // Far to the right, far to the left, and again: past the middle each way, the finger still down.
            repeat(3) {
                repeat(10) { moveBy(Offset(width * 0.08f, 0f), delayMillis = 16) }
                repeat(20) { moveBy(Offset(-width * 0.08f, 0f), delayMillis = 16) }
                repeat(10) { moveBy(Offset(width * 0.08f, 0f), delayMillis = 16) }
            }
        }
        compose.waitForIdle()
        assertEquals("nothing while the finger is down", 0 to 0, next to removed)
        // Brought back to where it started and let go: still nothing.
        compose.onNodeWithTag("queued").performTouchInput { up() }
        compose.waitForIdle()
        assertEquals("nothing when let go in place", 0 to 0, next to removed)
    }

    @Test fun letGoPastTheLineAfterWanderingActsOnce() {
        row()
        compose.onNodeWithTag("queued").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(-width * 0.08f, 0f), delayMillis = 16) }
            repeat(20) { moveBy(Offset(width * 0.08f, 0f), delayMillis = 16) }  // ends well to the right
            up()
        }
        compose.waitForIdle()
        assertEquals("play next once, nothing taken out", 1 to 0, next to removed)
    }

    /** A row with only one way to swipe: the other way does nothing and doesn't stand in the one way's way. */
    @Test fun aWayWithNoActionDoesNothing() {
        row(playNext = false)
        compose.onNodeWithTag("queued").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals("nothing after a right swipe, which this row doesn't have", 0 to 0, next to removed)
        compose.onNodeWithTag("queued").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals("taken out by the left swipe after it", 0 to 1, next to removed)
    }
}
