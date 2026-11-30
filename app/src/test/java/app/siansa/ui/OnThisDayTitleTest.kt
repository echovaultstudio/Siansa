package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.siansa.mix.TimeCardList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** On this day's title can be hidden from its cog, like every other row's (the owner, 30 Nov). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class OnThisDayTitleTest {
    @get:Rule val compose = createComposeRule()

    private val lists = listOf(TimeCardList("day", "A year ago today", "30 NOV 2025", "12 songs", listOf("a", "b"), year = 2025))

    @Test fun theCogHasATitleSwitch() {
        var look by mutableStateOf(MemoryChoices())
        compose.setContent { SiansaTheme { MemoryStyleDialog(MemoryStyle.STORIES, {}, look = look, onLook = { look = it }) {} } }
        compose.onNodeWithTag("memoryTitle").performScrollTo().assertIsOn().performClick()
        assertEquals(false, look.title)
        compose.onNodeWithTag("memoryTitle").assertIsOff().performClick()
        assertEquals(true, look.title)
    }

    @Test fun offHidesTheHeadingAndKeepsTheCards() {
        var title by mutableStateOf(true)
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(LocalMemoryMoodPaint provides { null }) {
                    Column { OnThisDayRow(lists, {}, {}, title = title) }
                }
            }
        }
        assertEquals(1, compose.onAllNodesWithTag("sectionTitle").fetchSemanticsNodes().size)
        val top = compose.onNodeWithTag("onThisDayCard").fetchSemanticsNode().boundsInRoot.top
        title = false
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithTag("sectionTitle").fetchSemanticsNodes().size)
        // The gap above the row stays; the cards move up by the title's own height.
        val now = compose.onNodeWithTag("onThisDayCard").fetchSemanticsNode().boundsInRoot.top
        assert(now < top && now > 0f) { "cards at $now, were at $top" }
    }
}
