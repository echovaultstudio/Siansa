package app.siansa.ui

import android.app.Application
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On the TV, a row of small chips on a wide page is a stop for the remote: pressed down, it goes to the first of them, never past the row. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi", application = Application::class)
class TvFocusGroupTest {
    // The newer rule: a scope's work is posted, as in the app. The older one ran it at once, within the key press.
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Composable private fun Chip(name: String) = Box(Modifier.size(90.dp, 32.dp).clickable {}.testTag(name))
    @Composable private fun Wide(name: String) = Box(Modifier.fillMaxWidth().height(56.dp).clickable {}.testTag(name))

    private fun focused() = compose.onAllNodes(isFocused()).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.TestTag) }.singleOrNull()

    /** What the focus is on after each of [keys]. */
    private fun press(vararg keys: Int): List<String?> = keys.map { key ->
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) compose.runOnUiThread { compose.activity.dispatchKeyEvent(KeyEvent(action, key)) }
        compose.waitForIdle()
        focused()
    }

    @Test fun theRemoteStopsAtEveryRowOfChips() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.setContent {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Chip("back")
                // As the settings pages have them: a row that scrolls, one that doesn't, and one button on its own.
                Row(Modifier.tvFocusGroup(tv = true).horizontalScroll(rememberScrollState())) { for (i in 1..5) Chip("a$i") }
                Wide("wide1")
                Row(Modifier.tvFocusGroup(tv = true)) { for (i in 1..3) Chip("b$i") }
                Wide("wide2")
                Box(Modifier.tvFocusGroup(tv = true)) { Chip("c1") }
            }
        }
        compose.onNodeWithTag("back").requestFocus()
        val down = KeyEvent.KEYCODE_DPAD_DOWN
        val up = KeyEvent.KEYCODE_DPAD_UP
        assertEquals(listOf("a1", "wide1", "b1", "wide2", "c1", "c1"), press(down, down, down, down, down, down))
        assertEquals(listOf("wide2", "b1", "b2", "b3", "wide1", "a1"), press(up, up, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, up, up))
    }
}
