package app.siansa.ui

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Portal's Time Machine starts over each time the Portal is come to from another tab, and only then ([FreshEachVisit]). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TimeMachineFreshTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var nav: NavHostController
    private var fresh = ""
    private var kept = ""
    private var pick: () -> Unit = {}

    private fun app() {
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = "home") {
                composable("home") { Text("home") }
                composable("artist") { Text("artist") }
                composable("dscvr") {
                    var other by rememberSaveable { mutableStateOf("start") }
                    kept = other
                    FreshEachVisit {
                        var month by rememberSaveable { mutableStateOf("this month") }
                        fresh = month
                        pick = { month = "March 2019"; other = "picked" }
                    }
                }
            }
        }
        go { switchTab("dscvr") }
        compose.runOnIdle { pick() }
        compose.waitForIdle()
        assertEquals("March 2019", fresh)
    }

    private fun go(step: NavHostController.() -> Unit) {
        compose.runOnIdle { nav.step() }
        compose.waitForIdle()
    }

    @Test fun anotherTabAndBackStartsOver() {
        app()
        go { switchTab("home") }
        go { switchTab("dscvr") }
        assertEquals("this month", fresh)
        // The rest of the Portal is where it was left.
        assertEquals("picked", kept)
    }

    @Test fun aPageOpenedFromItAndBackKeepsTheMonth() {
        app()
        go { navigate("artist") }
        go { popBackStack() }
        assertEquals("March 2019", fresh)
    }
}
