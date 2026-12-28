package app.siansa.ui

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** A page's own Back arrow, and a link on a phone without a browser. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun twoQuickTapsNeverLeaveAnEmptyScreen() {
        lateinit var nav: NavHostController
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = "home") {
                composable("home") { Box(androidx.compose.ui.Modifier) }
                composable("album") { Box(androidx.compose.ui.Modifier) }
            }
        }
        compose.runOnIdle { nav.navigate("album") }
        compose.runOnIdle {
            nav.back()
            nav.back()
        }
        compose.runOnIdle { assertEquals("home", nav.currentDestination?.route) }
    }

    @Test fun aPhoneWithoutABrowserDoesntCrash() {
        var asked = 0
        val none = object : ContextWrapper(compose.activity) {
            override fun startActivity(intent: Intent?) {
                asked++
                throw ActivityNotFoundException("none")
            }
        }
        openInBrowser(none as Context, "https://example.com/")
        assertEquals(1, asked)
    }
}
