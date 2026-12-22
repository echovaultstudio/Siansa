package app.siansa.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Back with now playing open over a page (seen in issue #1883): it closes the player and leaves the page alone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SheetBackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var nav: NavHostController
    private lateinit var sheet: PlayerSheet
    private var queueOpen by mutableStateOf(false)

    /** The pages in a Scaffold and the player over them, as the app's root has them. */
    private fun app() {
        compose.setContent {
            nav = rememberNavController()
            val scope = rememberCoroutineScope()
            sheet = remember { PlayerSheet(scope) }
            Box(Modifier.fillMaxSize()) {
                Scaffold { padding ->
                    NavHost(nav, startDestination = "home", modifier = Modifier.padding(padding)) {
                        composable("home") { Box(Modifier.fillMaxSize()) }
                        composable("album") { Box(Modifier.fillMaxSize()) }
                    }
                }
                if (sheet.isVisible) {
                    SheetBack(sheet)
                    BackHandler(enabled = queueOpen) { queueOpen = false }
                }
            }
        }
        compose.runOnIdle { nav.navigate("album") }
        compose.waitForIdle()
    }

    private fun open() {
        compose.runOnIdle { sheet.open() }
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun page() = compose.runOnIdle { nav.currentDestination?.route }

    @Test fun backClosesThePlayerThenThePage() {
        app()
        open()
        back()
        assertFalse("the player is closed", sheet.isOpen)
        assertEquals("the page behind stays", "album", page())
        back()
        assertEquals("then Back leaves the page", "home", page())
    }

    @Test fun whatIsOpenInThePlayerClosesFirst() {
        app()
        open()
        compose.runOnIdle { queueOpen = true }
        back()
        assertFalse("the queue is closed", queueOpen)
        assertTrue("the player is still open", sheet.isOpen)
        back()
        assertFalse("then the player", sheet.isOpen)
        assertEquals("album", page())
    }

    @Test fun openedAgainWhileItWasClosingBackStillClosesThePlayer() {
        app()
        open()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { sheet.close() }
        compose.mainClock.advanceTimeBy(48)
        compose.runOnUiThread { sheet.open() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        back()
        assertFalse(sheet.isOpen)
        assertEquals("album", page())
    }
}
