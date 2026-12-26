package app.siansa.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import app.siansa.data.NavBarStyle
import app.siansa.data.TabNameColour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Navigation's Chosen tab's name: a choice of the Classic bar alone, which gives the open tab's name the theme's own
 * colour (Material's, left to its bar), the accent, or the colour of the page's words.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class TabNameColourShownTest {
    @get:Rule val compose = createComposeRule()

    @Test fun eachChoiceIsItsColour() {
        var colours = emptyMap<TabNameColour, Color>()
        var accent = Color.Unspecified
        var words = Color.Unspecified
        compose.setContent {
            SiansaTheme {
                colours = TabNameColour.entries.associateWith { tabNameColour(it) }
                accent = Accent
                words = MaterialTheme.colorScheme.onSurface
            }
        }
        compose.waitForIdle()
        // Left to Material's bar, which takes the theme's second colour.
        assertEquals(Color.Unspecified, colours[TabNameColour.THEME])
        assertEquals(accent, colours[TabNameColour.ACCENT])
        assertEquals(words, colours[TabNameColour.PLAIN])
        assertTrue("three colours, each another", setOf(accent, words, Color.Unspecified).size == 3)
    }

    @Test fun theChoiceIsTheClassicBarsAndPicksAColour() {
        var style by mutableStateOf(NavBarStyle.CLASSIC)
        var picked: TabNameColour? = null
        compose.setContent {
            SiansaTheme {
                NavBarChoice(style, labels = true, fold = true, swipe = true, onStyle = {}, onLabels = {}, onFold = {}, onSwipe = {}, onTabName = { picked = it })
            }
        }
        compose.onNodeWithTag("classicTabName-ACCENT").performClick()
        compose.waitForIdle()
        assertEquals(TabNameColour.ACCENT, picked)
        // The Floating bar's open tab is the accent all over: it has no such choice.
        style = NavBarStyle.FLOATING
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithTag("classicTabName").fetchSemanticsNodes().isEmpty())
    }
}
