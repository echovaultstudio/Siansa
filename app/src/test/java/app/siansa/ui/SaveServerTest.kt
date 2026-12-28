package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Save on Settings › Your server and on a service's own page, with something in an address box that isn't an address. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class SaveServerTest {
    @get:Rule val compose = createComposeRule()
    private val graph = AppGraph(RuntimeEnvironment.getApplication())

    @After fun close() = graph.history.close()

    private fun open(card: String, only: String? = null) = compose.setContent {
        CompositionLocalProvider(LocalGraph provides graph, LocalBottomBarPadding provides BARS) {
            SiansaTheme {
                val nav = rememberNavController()
                NavHost(nav, "page") { composable("page") { ConnectionsHub(nav, open = card, only = only) } }
            }
        }
    }

    private fun typeAddress(text: String) =
        compose.onNode(hasSetTextAction() and hasText("Server address")).performScrollTo().performTextReplacement(text)

    /** The page says [reason] where it's seen, and nothing was kept. */
    private fun assertRefused(reason: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(reason, substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onNodeWithTag("saveProblem").assertIsDisplayed()
        // Clear of the mini player and the tabs, which are drawn over the page's end.
        val page = compose.onRoot().getUnclippedBoundsInRoot()
        val said = compose.onNodeWithTag("saveProblem").getUnclippedBoundsInRoot()
        assertTrue("${said.top} to ${said.bottom} on a page ${page.bottom} high", said.top >= page.top && said.bottom <= page.bottom - BARS)
        assertEquals("", graph.settings.current.navidromeUrl)
        assertEquals("", graph.settings.current.audioMuseUrl)
    }

    @Test fun aMistypedServerAddressIsSaidOnThePage() {
        open("server")
        for (typed in listOf("192.168.1.10:port", "my server.local", "192.168.1.10:99999")) {
            typeAddress(typed)
            compose.onNodeWithTag("connectionsSave").performClick()
            assertRefused("\"$typed\" isn't a valid server address")
        }
    }

    @Test fun aMistypedServiceAddressIsSaidOnItsPage() {
        open("audiomuse", only = "audiomuse")
        typeAddress("192.168.1.10: 8000")
        compose.onNodeWithTag("connectionsSave").performClick()
        assertRefused("\"192.168.1.10: 8000\" isn't a valid server address")
    }

    /** A server being added is named in the reason, as the page can have several address boxes open. */
    @Test fun aMistypedNewServerIsNamed() {
        open("none")
        compose.onNodeWithTag("addServer").performScrollTo().performClick()
        typeAddress("192.168.1.10:port")
        compose.onNodeWithTag("connectionsSave").performClick()
        assertRefused("New server: \"192.168.1.10:port\" isn't a valid server address")
    }

    /** Save on the card says it right above the button, and the tick at the top of the page; again when tapped again. */
    @Test fun aNewServerWithNothingFilledInSaysSoWhereSaveWasTapped() {
        open("none")
        compose.onNodeWithTag("addServer").performScrollTo().performClick()
        val reason = "New server: Enter the server address first"
        repeat(2) {
            compose.onNodeWithTag("saveNewServer").performScrollTo().performClick()
            assertRefused(reason)
            val gap = compose.onNodeWithTag("saveNewServer").getUnclippedBoundsInRoot().top - compose.onNodeWithTag("saveProblem").getUnclippedBoundsInRoot().bottom
            assertTrue("$gap above Save", gap in 0.dp..24.dp)
            val button = compose.onNodeWithTag("saveNewServer").getUnclippedBoundsInRoot().bottom
            assertTrue("Save is seen under it", button <= compose.onRoot().getUnclippedBoundsInRoot().bottom - BARS)
            compose.onNodeWithTag("connectionsSave").performClick()
            assertRefused(reason)
        }
    }

    private companion object {
        val BARS = 150.dp
    }
}
