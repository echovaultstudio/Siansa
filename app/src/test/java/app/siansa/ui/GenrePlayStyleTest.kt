package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.siansa.data.GlassLook
import app.siansa.data.PlayStyle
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
 * A genre page's Play is drawn in the look's Play style, as every big Play: solid in the genre's colour, or glass with
 * that colour for its mark. It was always solid, whatever the Design lab's Play button said.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class GenrePlayStyleTest {
    @get:Rule val compose = createComposeRule()

    private val genre = Color(0xFFC62828)

    /** The disc's colour beside its mark, and the mark's colour, with Play in [style] on a black page. */
    private fun drawn(style: PlayStyle): Pair<Color, Color> {
        compose.setContent {
            SiansaTheme(ThemeChoice(mode = ThemeMode.DARK)) {
                Surface(color = Color.Black, contentColor = Color.White) {
                    CompositionLocalProvider(LocalGlassLook provides GlassLook(playStyle = style)) { Box { BigRadioButton(genre, enabled = true) {} } }
                }
            }
        }
        // Drawn to a picture of its own and read back: the test's own way to take a picture of a node needs a screen.
        val file = java.io.File.createTempFile("genre-play-$style", ".png").apply { deleteOnExit() }
        compose.onNodeWithTag("genreRadioButton").captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
        val picture = android.graphics.BitmapFactory.decodeFile(file.path)
        // A fifth of the way in, level with the middle: on the disc, clear of its mark and its edge. The middle: the mark.
        return Color(picture.getPixel(picture.width / 5, picture.height / 2)) to Color(picture.getPixel(picture.width / 2, picture.height / 2))
    }

    private fun near(a: Color, b: Color) = abs(a.red - b.red) < 0.06f && abs(a.green - b.green) < 0.06f && abs(a.blue - b.blue) < 0.06f

    @Test fun solidIsADiscInTheGenresColourWithAWhiteMark() {
        val (disc, mark) = drawn(PlayStyle.SOLID)
        assertTrue("the disc is the genre's colour: $disc", near(disc, genre))
        assertTrue("the mark is white: $mark", near(mark, Color.White))
    }

    @Test fun glassIsAClearDiscWithTheGenresColourForItsMark() {
        val (disc, mark) = drawn(PlayStyle.GLASS)
        assertTrue("the disc is no longer filled with the genre's colour: $disc", !near(disc, genre))
        assertTrue("the disc is glass on the black page, dark and grey: $disc", disc.red < 0.3f && abs(disc.red - disc.blue) < 0.05f)
        assertTrue("the mark is red, the genre's colour made to stand out: $mark", mark.red > 0.6f && mark.red > mark.green + 0.2f && mark.red > mark.blue + 0.2f)
    }
}
