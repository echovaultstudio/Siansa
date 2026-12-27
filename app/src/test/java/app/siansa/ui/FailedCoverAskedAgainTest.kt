package app.siansa.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.siansa.covers.StandIns
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.ImageRequest
import coil3.size.Size
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A picture that couldn't be had is asked for again while it's on screen ([AskedAgain]), and one that came isn't. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FailedCoverAskedAgainTest {
    @get:Rule val compose = createComposeRule()

    /** What the test server is asked for. */
    private object Picture

    /** How many times the server was asked, and how many of those it can't answer. */
    private var asked = 0
    private var failures = 0
    private var onScreen by mutableStateOf(true)

    @Before fun show() {
        compose.mainClock.autoAdvance = false
    }

    private fun cover(failing: Int) {
        failures = failing
        val context = ApplicationProvider.getApplicationContext<Application>()
        val loader = ImageLoader.Builder(context)
            .coroutineContext(Dispatchers.Main.immediate)
            .interceptorCoroutineContext(Dispatchers.Main.immediate)
            .fetcherCoroutineContext(Dispatchers.Main.immediate)
            .decoderCoroutineContext(Dispatchers.Main.immediate)
            .components {
                add(Fetcher.Factory<Picture> { _, _, _ ->
                    Fetcher {
                        asked++
                        if (asked <= failures) throw IOException("HTTP 404")
                        ImageFetchResult(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).asImage(), false, DataSource.NETWORK)
                    }
                }, Picture::class)
            }.build()
        val request = ImageRequest.Builder(context).data(Picture).size(Size(4, 4)).build()
        compose.setContent { if (onScreen) AskedAgain(request, loader, null, Modifier.size(40.dp)) }
        pass(100)
    }

    private fun pass(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    @Test fun `asked again soon, then less often, until it comes`() {
        cover(failing = 3)
        assertEquals(1, asked)
        pass(StandIns.SOON_MS[0] - 1_000)
        assertEquals("before its time", 1, asked)
        pass(1_500)
        assertEquals(2, asked)
        pass(StandIns.SOON_MS[1] + 500)
        assertEquals(3, asked)
        pass(StandIns.AGAIN_MS + 500)
        assertEquals(4, asked)
        pass(StandIns.AGAIN_MS * 3)
        assertEquals("it came: not asked for again", 4, asked)
    }

    @Test fun `one that came is asked for once`() {
        cover(failing = 0)
        pass(StandIns.AGAIN_MS * 2)
        assertEquals(1, asked)
    }

    @Test fun `one that left the screen isn't asked for`() {
        cover(failing = 9)
        onScreen = false
        pass(StandIns.AGAIN_MS * 2)
        assertEquals(1, asked)
    }
}
