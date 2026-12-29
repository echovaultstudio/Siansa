package app.siansa

import android.Manifest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import app.siansa.data.AppSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The first setup in the app itself, against the test library's Navidrome: only the setup's pages, with no bar to leave
 * them by, until a server is set; then the library's sync with Home under it. And the setup again once the last server
 * is cleared.
 */
@RunWith(AndroidJUnit4::class)
class SetupDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val notifications: GrantPermissionRule =
        if (android.os.Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    private val graph = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
    private val url = InstrumentationRegistry.getArguments().getString("navidromeUrl") ?: "http://10.0.2.2:5533"
    private val before = graph.settings.current
    private lateinit var app: ActivityScenario<MainActivity>

    /** [this] with nothing to play from. */
    private fun AppSettings.noServer() = copy(
        navidromeUrl = "", navidromeUser = "", navidromePassword = "", navidromeApiKey = "", audiobookshelfUrl = "", audiobookshelfToken = "",
    )

    @After fun asItWas() {
        graph.sync.cancel()
        graph.settings.save(before)
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** Waits for [what], and says what was on the screen instead when it never comes. */
    private fun waitFor(what: String, comes: () -> Boolean = { shows(what) }) = try {
        compose.waitUntil(20_000, comes)
    } catch (e: ComposeTimeoutException) {
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
        throw AssertionError("$what: not in 20 s. On screen: " + texts.joinToString(" | ") { it.config[SemanticsProperties.Text].joinToString(" / ") }, e)
    }

    private fun back() {
        app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Whether the bar along the bottom is there: no page of the setup says "Your Library". */
    private fun bar() = shows("Your Library")

    private fun type(box: String, text: String) = compose.onNode(hasSetTextAction() and hasText(box)).performScrollTo().performTextReplacement(text)

    @Test fun onlyTheSetupUntilAServerIsSetAndAgainOnceItIsCleared() {
        graph.settings.save(before.noServer())
        app = ActivityScenario.launch(MainActivity::class.java)
        app.use {
            waitFor("Where's your music?")
            compose.onNodeWithTag("source-OPENSUBSONIC").assertIsDisplayed()
            compose.onNodeWithTag("source-beatsBackup").assertIsDisplayed()
            assertEquals("no bar on the first page", false, bar())

            // The other way in, and back out of it.
            compose.onNodeWithTag("source-beatsBackup").performClick()
            waitFor("Show my backups")
            compose.onNodeWithTag("restoreShow").performScrollTo().assertIsNotEnabled()
            assertEquals("no bar on the backup's page", false, bar())
            back()
            waitFor("Where's your music?")

            // A server, as someone new sets it: its kind, a player, its address and login, Save.
            compose.onNodeWithTag("source-OPENSUBSONIC").performClick()
            waitFor("Your mixes")
            compose.onNodeWithTag("mixes-SMART").assertIsDisplayed()
            assertEquals("no bar while the mixes are picked", false, bar())
            compose.onNodeWithTag("mixes-PLAYER").performClick()
            waitFor("Connect your servers")
            assertEquals("no bar while its login is typed", false, bar())
            type("Server address", url)
            type("Username", "admin")
            // A mistyped password is said on the page, and the setup stays.
            type("Password", "not the password")
            compose.onAllNodesWithText("Save").onLast().performScrollTo().performClick()
            waitFor("why it couldn't sign in") { compose.onAllNodesWithText("Siansa couldn't sign in", substring = true).fetchSemanticsNodes().isNotEmpty() }
            assertEquals("still setting up", false, bar())
            type("Password", "admin")
            compose.onAllNodesWithText("Save").onLast().performScrollTo().performClick()
            // Asked once whether crashes are sent; a no goes on to the sync.
            waitFor("Help fix problems")
            assertEquals("no bar while it asks", false, bar())
            compose.onNodeWithTag("crashesNo").performScrollTo().performClick()
            waitFor("Library sync")
            assertEquals("a no is kept", false, graph.settings.current.sendCrashes)
            waitFor("the bar, once there's a server") { bar() }
            // Home is under the sync, and none of the setup.
            back()
            waitFor("Home, under the sync") { !shows("Library sync") && bar() }
            assertEquals("the setup isn't behind it", false, shows("Connect your servers"))

            // The last server cleared: the setup again, with nothing of the app behind it.
            graph.settings.save(graph.settings.current.noServer())
            waitFor("Where's your music?")
            waitFor("no bar again") { !bar() }
        }
    }
}
