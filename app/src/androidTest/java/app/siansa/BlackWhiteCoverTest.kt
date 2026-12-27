package app.siansa

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.siansa.ui.Cover
import app.siansa.ui.LocalBlackWhite
import app.siansa.ui.LocalGraph
import app.siansa.ui.SiansaTheme
import app.siansa.ui.coverMemoryKey
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.memory.MemoryCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A cover as the app draws it, from Coil's memory: grey in a row in black and white, in its colour anywhere else. */
@RunWith(AndroidJUnit4::class)
class BlackWhiteCoverTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aCoverLosesItsColourOnlyInARowInBlackAndWhite() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val graph = (context.applicationContext as SiansaApp).graph
        val red = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 40, 60)) }
        SingletonImageLoader.get(context).memoryCache!![MemoryCache.Key(coverMemoryKey("al-red", 300))] = MemoryCache.Value(red.asImage())
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph) {
                SiansaTheme {
                    Column {
                        Cover("al-red", 300, Modifier.size(80.dp).testTag("plain"))
                        CompositionLocalProvider(LocalBlackWhite provides true) { Cover("al-red", 300, Modifier.size(80.dp).testTag("grey")) }
                    }
                }
            }
        }
        compose.waitForIdle()
        fun middle(tag: String) = compose.onNodeWithTag(tag).captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] }
        val plain = middle("plain")
        assertTrue("in its colour: $plain", plain.red - plain.green > 0.4f)
        val grey = middle("grey")
        assertEquals("no colour: $grey", grey.red, grey.green, 0.02f)
        assertEquals("no colour: $grey", grey.red, grey.blue, 0.02f)
        assertTrue("the cover, not an empty box: $grey", grey.red in 0.2f..0.45f)
    }
}
