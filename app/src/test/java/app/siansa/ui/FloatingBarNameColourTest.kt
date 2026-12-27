package app.siansa.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.siansa.data.NavTab
import app.siansa.data.TabNameColour
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The Floating bar draws the open tab's name in the colour Navigation's Chosen tab's name says: the accent as it comes,
 * the theme's second colour, or the colour of the page's words. The other tabs' names stay as they were.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class FloatingBarNameColourTest {
    @get:Rule val compose = createComposeRule()

    private var theme = Color.Unspecified
    private var accent = Color.Unspecified
    private var words = Color.Unspecified
    private var quiet = Color.Unspecified

    private fun far(a: Color, b: Color) = abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)

    /** The colour [tab]'s name is written in: of all it's drawn with, the one furthest from the bar behind it. */
    private fun nameOf(tab: NavTab): Color {
        // Drawn to a picture of its own and read back: the test's own way to take a picture of a node needs a screen.
        val file = java.io.File.createTempFile("floating-name-${tab.route}", ".png").apply { deleteOnExit() }
        compose.onNodeWithText(tab.label, useUnmergedTree = true).captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
        val picture = android.graphics.BitmapFactory.decodeFile(file.path)
        val behind = Color(picture.getPixel(0, 0))
        var furthest = behind
        for (x in 0 until picture.width) for (y in 0 until picture.height) {
            val here = Color(picture.getPixel(x, y))
            if (far(here, behind) > far(furthest, behind)) furthest = here
        }
        return furthest
    }

    /** The open tab's name and another tab's, with the bar's choice [name]; with none, as the bar comes. */
    private fun drawn(name: TabNameColour?): Pair<Color, Color> {
        compose.setContent {
            SiansaTheme(ThemeChoice(mode = ThemeMode.DARK)) {
                theme = MaterialTheme.colorScheme.secondary
                accent = Accent
                words = MaterialTheme.colorScheme.onSurface
                quiet = MaterialTheme.colorScheme.onSurfaceVariant
                if (name == null) FloatingTabs(NavTab.default, NavTab.LIBRARY.route, labels = true, onTab = {})
                else FloatingTabs(NavTab.default, NavTab.LIBRARY.route, labels = true, onTab = {}, name = name)
            }
        }
        compose.waitForIdle()
        return nameOf(NavTab.LIBRARY) to nameOf(NavTab.HOME)
    }

    private fun assertNear(what: String, got: Color, want: Color) = assertTrue("$what: $got, not $want", far(got, want) < 0.12f)

    @Test fun asItComesTheNameIsTheAccent() {
        val (open, other) = drawn(null)
        assertNear("the open tab's name is the accent", open, accent)
        assertNear("another tab's name is quiet", other, quiet)
    }

    @Test fun themeIsTheThemesSecondColour() {
        val (open, other) = drawn(TabNameColour.THEME)
        assertNear("the open tab's name is the theme's second colour", open, theme)
        assertTrue("and no longer the accent: $open", far(open, accent) > 0.3f)
        assertNear("another tab's name is quiet", other, quiet)
    }

    @Test fun plainIsTheColourOfThePagesWords() {
        val (open, other) = drawn(TabNameColour.PLAIN)
        assertNear("the open tab's name is the colour of the page's words", open, words)
        assertTrue("and no longer the accent: $open", far(open, accent) > 0.3f)
        assertNear("another tab's name is quiet", other, quiet)
    }
}
