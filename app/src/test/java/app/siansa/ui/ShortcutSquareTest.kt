package app.siansa.ui

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The square of a shortcut without a cover (a radio): its own colours where the row has none, in every layout of the tiles. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class ShortcutSquareTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private val radio = GridTile("k", "Folk", null, Color.Red to Color.Blue, onClick = {})

    /** How far the colour near each square's corner is from grey, two a row and then slim, with [colour] and [grey] pictures. */
    private fun strengths(colour: PictureColours, grey: Boolean = false, strength: CardStrength = CardStrength.FULL): List<Int> {
        compose.setContent {
            SiansaTheme {
                CompositionLocalProvider(LocalPictureColours provides colour, LocalBlackWhite provides grey, LocalCardStrength provides strength) {
                    Column { for (variant in listOf(null, LookVariant.WIDE)) ShortcutTiles(listOf(radio), variant) }
                }
            }
        }
        val squares = compose.onAllNodesWithTag("noCoverSquare", useUnmergedTree = true)
        assertEquals(2, squares.fetchSemanticsNodes().size)
        return (0..1).map { i ->
            val file = File(folder.root, "$i.png")
            squares[i].captureRoboImage(file.path, RoborazziOptions(taskType = RoborazziTaskType.Record))
            val picture = BitmapFactory.decodeFile(file.path)
            val p = picture.getPixel(picture.width / 2, picture.height / 5)
            val parts = listOf(android.graphics.Color.red(p), android.graphics.Color.green(p), android.graphics.Color.blue(p))
            parts.max() - parts.min()
        }
    }

    @Test fun aRadiosSquareKeepsItsColourWithoutARowColour() {
        val found = strengths(PictureColours.NONE)
        assertTrue("$found", found.all { it > COLOURED })
    }

    /** Home's Intensity is for its cards' colour: a square standing in for a cover doesn't fade with it. */
    @Test fun itDoesNotFadeWithHomesIntensity() {
        val found = strengths(PictureColours.NONE, strength = CardStrength.of(0))
        assertTrue("$found", found.all { it > COLOURED })
    }

    @Test fun itIsGreyWhereTheRowIsBlackAndWhite() {
        val found = strengths(PictureColours.NONE, grey = true)
        assertTrue("$found", found.all { it < GREY })
    }

    /** Large text makes a slim card taller: the square goes from its top to its foot, with no strip of the card over or under it. */
    @Test fun itFillsASlimCardMadeTallerByLargeText() {
        compose.setContent {
            SiansaTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalPictureColours provides PictureColours.NONE, LocalDensity provides Density(density.density, 1.6f)) {
                    ShortcutTiles(listOf(radio.copy(subtitle = "Radio")), LookVariant.WIDE)
                }
            }
        }
        val card = compose.onNodeWithTag("slimCard", useUnmergedTree = true).fetchSemanticsNode().size
        val square = compose.onNodeWithTag("noCoverSquare", useUnmergedTree = true).fetchSemanticsNode().size
        assertTrue("$card, $square", card.height > square.width)
        assertEquals(card.height, square.height)
    }

    private companion object {
        const val COLOURED = 80
        const val GREY = 20
    }
}
