package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket

/** A book that isn't on the phone, opened while Audiobookshelf can't be reached. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class BookPageOfflineTest {
    @get:Rule val compose = createComposeRule()
    private val graph by lazy { AppGraph(RuntimeEnvironment.getApplication()) }

    @After fun close() = graph.history.close()

    @Test fun thePageSaysSoBelowTheBackArrowAndInWords() {
        val nobody = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort }
        graph.settings.save(graph.settings.current.copy(audiobookshelfUrl = "http://127.0.0.1:$nobody"))
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph) { SiansaTheme { BookScreen(rememberNavController(), "b1") } }
        }
        val said = hasText("Can't reach Audiobookshelf")
        compose.waitUntil(10_000) { compose.onAllNodes(said).fetchSemanticsNodes().isNotEmpty() }
        val back = compose.onNode(hasContentDescription("Back")).getBoundsInRoot()
        val text = compose.onNode(said).getBoundsInRoot()
        assertTrue("the arrow ends at ${back.bottom}, the text starts at ${text.top}", text.top >= back.bottom)
    }
}
