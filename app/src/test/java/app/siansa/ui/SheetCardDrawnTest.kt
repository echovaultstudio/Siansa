package app.siansa.ui

import android.app.Application
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The player's card stays drawn all the way up, before Android 13 as after (issue #1883). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 35], qualifiers = "w360dp-h740dp-xxhdpi", application = Application::class)
class SheetCardDrawnTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    // Drawn through the phone's own layers, as on a screen: a plain canvas redraws everything and can't show the fault.
    @Before fun drawAsAPhoneDoes() { System.setProperty(RENDER_MODE, "hardware") }

    @After fun drawAsBefore() { System.clearProperty(RENDER_MODE) }

    private var progress by mutableFloatStateOf(0f)

    private fun picture(at: Float): Bitmap {
        compose.runOnIdle { progress = at }
        compose.waitForIdle()
        val window = compose.activity.window
        val shot = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, shot, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("the screen was copied", PixelCopy.SUCCESS, result)
        return shot
    }

    @Test fun theCardIsDrawnAllTheWayUp() {
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color.Blue)) {
                Box(Modifier.fillMaxSize().graphicsLayer { sheetCard(progress, CORNER) }.background(Color.Red))
            }
        }
        // The corners start to shrink at the last CORNER px, where the card used to vanish.
        for (at in listOf(0.7f, 0.9f, 0.97f, 0.98f, 0.99f, 1f, 0.98f, 0.9f)) {
            val shot = picture(at)
            val x = shot.width / 2
            assertEquals("the card's middle at $at", Color.Red.toArgb(), shot.getPixel(x, shot.height * 3 / 4))
            // The top corners are rounded on the way: the page shows outside them.
            val top = sheetSlidePx(at, shot.height.toFloat()).toInt()
            if (top > CORNER) {
                assertEquals("top left at $at", Color.Blue.toArgb(), shot.getPixel(1, top + 1))
                assertEquals("top right at $at", Color.Blue.toArgb(), shot.getPixel(shot.width - 2, top + 1))
            }
            // The bottom corners are below the screen: the card reaches both of its lower corners.
            assertEquals("bottom left at $at", Color.Red.toArgb(), shot.getPixel(0, shot.height - 1))
            assertEquals("bottom right at $at", Color.Red.toArgb(), shot.getPixel(shot.width - 1, shot.height - 1))
        }
    }

    /** The outline is one every Android clips a layer to by itself: with only the top corners round it isn't, whatever Compose does about it. */
    @Test fun theOutlineIsAPlainRoundedRectangle() {
        for (i in 0..1000) {
            val at = i / 1000f
            val simple = when (val outline = sheetShape(at, 2220f, CORNER).createOutline(Size(1080f, 2220f), LayoutDirection.Ltr, Density(3f))) {
                is Outline.Rectangle -> true
                is Outline.Rounded -> outline.roundRect.isSimple
                is Outline.Generic -> false
            }
            assertTrue("at $at", simple)
        }
    }

    @Test fun aCornerIsNeverBiggerThanTheWayLeftToGo() {
        for (i in 0..1000) {
            val at = i / 1000f
            assertTrue("at $at", sheetCornerPx(at, 2220f, CORNER) <= sheetSlidePx(at, 2220f))
        }
    }

    private companion object {
        const val CORNER = 72f
        const val RENDER_MODE = "robolectric.pixelCopyRenderMode"
    }
}
