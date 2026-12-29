package app.siansa.ui

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The setup with AudioMuse-AI in Siansa Beats' place, when AudioMuse-AI's address is already there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SetupAudioMuseTest {
    @get:Rule val compose = createComposeRule()

    private val graph = AppGraph(RuntimeEnvironment.getApplication())
    private lateinit var nav: NavHostController

    @After fun close() = graph.history.close()

    private fun page() = compose.runOnIdle { nav.currentDestination?.route }

    @Test fun itsPageStaysOpenUntilYouLeaveIt() {
        graph.settings.save(graph.settings.current.copy(audioMuseUrl = "http://127.0.0.1:1"))
        compose.setContent {
            nav = rememberNavController()
            CompositionLocalProvider(LocalGraph provides graph) {
                SiansaTheme {
                    NavHost(nav, startDestination = "home") {
                        composable("home") { Text("Home") }
                        composable(SETUP_BEATS) { SetupBeatsScreen(nav) }
                        for (route in listOf("settings/connections/audiomuse", SETUP_MOMENT)) composable(route) { Text(route) }
                    }
                }
            }
        }
        compose.runOnIdle { nav.navigate(SETUP_BEATS) }
        assertEquals(SETUP_BEATS, page())
        compose.onNodeWithTag("setupAudioMuse").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("settings/connections/audiomuse", page())
        compose.runOnIdle { nav.popBackStack() }
        compose.waitForIdle()
        assertEquals(SETUP_MOMENT, page())
    }
}
