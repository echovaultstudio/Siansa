package app.siansa.ui

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.siansa.data.AppSettings
import app.siansa.data.Service
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Only the setup's pages until there's a server to play from, and none of them behind Home after. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SetupFirstTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var nav: NavHostController
    private var settingUp by mutableStateOf(true)

    private fun app(settingUpAtFirst: Boolean) {
        settingUp = settingUpAtFirst
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = remember { if (settingUp) SETUP else "home" }) {
                for (page in listOf(SETUP, RESTORE_CONNECT, SETUP_CRASHES, "home", "settings", "sync")) composable(page) { Text(page) }
            }
            KeepToSetup(nav, settingUp)
        }
        compose.waitForIdle()
    }

    private fun open(page: String) = compose.runOnIdle { nav.navigate(page) }

    /** The page that shows, then each one Back goes to before it leaves the app. */
    private fun pages(): List<String?> = compose.runOnIdle {
        generateSequence(nav.currentDestination?.route) { if (nav.popBackStack()) nav.currentDestination?.route else null }.toList()
    }

    @Test fun backLeavesTheAppFromTheSetupsFirstPage() {
        app(settingUpAtFirst = true)
        assertEquals(listOf(SETUP), pages())
    }

    @Test fun setUpBeforeItStartsOnHome() {
        app(settingUpAtFirst = false)
        assertEquals(listOf("home"), pages())
    }

    @Test fun afterTheSetupTheSyncShowsWithHomeUnderIt() {
        app(settingUpAtFirst = true)
        open(RESTORE_CONNECT)
        compose.runOnIdle {
            settingUp = false
            nav.homeAfterSetup(askCrashes = false)
        }
        compose.waitForIdle()
        assertEquals(listOf("sync", "home"), pages())
    }

    /** The question about crashes comes before the sync, once, and Back from either is Home. */
    @Test fun theSetupAsksAboutCrashesThenSyncs() {
        app(settingUpAtFirst = true)
        compose.runOnIdle {
            settingUp = false
            nav.homeAfterSetup(askCrashes = true)
        }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(SETUP_CRASHES, nav.currentDestination?.route) }
        compose.runOnIdle { nav.setupDone(askCrashes = false) }
        compose.waitForIdle()
        assertEquals(listOf("sync", "home"), pages())
    }

    @Test fun onlyAPhoneWithItOffIsAskedAboutCrashes() {
        assertTrue(asksAboutCrashes(AppSettings(), tv = false))
        assertFalse(asksAboutCrashes(AppSettings(sendCrashes = true), tv = false))
        assertFalse(asksAboutCrashes(AppSettings(), tv = true))
    }

    @Test fun aServerSetSomeOtherWayOpensHome() {
        app(settingUpAtFirst = true)
        open(RESTORE_CONNECT)
        compose.runOnIdle { settingUp = false }
        compose.waitForIdle()
        assertEquals(listOf("home"), pages())
    }

    @Test fun theLastServerClearedGoesBackToTheSetup() {
        app(settingUpAtFirst = false)
        open("settings")
        compose.runOnIdle { settingUp = true }
        compose.waitForIdle()
        assertEquals(listOf(SETUP), pages())
    }

    @Test fun aServerToPlayFromEndsTheSetup() {
        assertFalse(AppSettings().hasServer)
        assertFalse("an address alone, with no login", AppSettings(navidromeUrl = "http://music").hasServer)
        assertFalse("Siansa Beats has no music to play", AppSettings(beatsUrl = "http://beats:8090", beatsKey = "key").hasServer)
        assertTrue(AppSettings(navidromeUrl = "http://music", navidromeUser = "max", navidromePassword = "sesame").hasServer)
        // Audiobooks alone are something to play too, switched off for now or not.
        val books = AppSettings(audiobookshelfUrl = "http://books", audiobookshelfToken = "token")
        assertTrue(books.hasServer)
        assertTrue(books.copy(servicesOff = setOf(Service.BOOKS.id)).hasServer)
    }
}
