package app.siansa.ui

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.data.SettingsRepository
import app.siansa.data.TestKeyStore
import app.siansa.net.ApiException
import app.siansa.net.SourceKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Emby and Jellyfin accounts can have no password: they sign in, and a form with something missing says what. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NoPasswordLoginTest {
    @get:Rule val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val graph = AppGraph(context)
    private val logins = AtomicInteger()
    /** Held while a test types on as the server is asked. */
    private val mayAnswer = java.util.concurrent.Semaphore(1)
    private lateinit var nav: NavHostController

    /** Emby or Jellyfin with one account, "guest", that has no password. */
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val address = "http://127.0.0.1:${server.localPort}"

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) runCatching { server.accept().use(::answer) }
        }
    }

    private fun answer(call: Socket) {
        val sent = call.getInputStream().bufferedReader()
        val path = sent.readLine().split(' ')[1]
        val headers = generateSequence { sent.readLine().ifEmpty { null } }.toList()
        val length = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }?.substringAfter(':')?.trim()?.toInt()
        val (status, body) = when (path) {
            "/System/Info/Public" -> "200 OK" to """{"ProductName":"Test Server","Version":"1.0"}"""
            "/Users/AuthenticateByName" -> {
                val login = CharArray(length ?: 0).also { sent.read(it) }.concatToString()
                logins.incrementAndGet()
                mayAnswer.acquire()
                mayAnswer.release()
                if (login in listOf("""{"Username":"guest","Pw":""}""", """{"Username":"owner","Pw":"right"}""")) "200 OK" to """{"AccessToken":"t","User":{"Id":"u"}}""" else "401 Unauthorized" to "{}"
            }
            else -> "404 Not Found" to "{}"
        }
        call.getOutputStream().write("HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
    }

    @After fun close() {
        TestKeyStore.uninstall()
        server.close()
        graph.history.close()
    }

    private fun login(kind: SourceKind, user: String = "guest") = AppSettings(sourceKind = kind, navidromeUrl = address, navidromeUser = user)

    private fun firstRun(kind: SourceKind) {
        compose.setContent {
            nav = rememberNavController()
            CompositionLocalProvider(LocalGraph provides graph) {
                SiansaTheme {
                    NavHost(nav, startDestination = "form") {
                        composable("form") { ConnectionsScreen(nav, kind.name, SetupMixes.PLAYER) }
                        for (page in listOf("home", "sync", SETUP_CRASHES)) composable(page) { Text(page) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun type(box: String, text: String) =
        compose.onNode(hasSetTextAction() and hasText(box)).performScrollTo().performTextReplacement(text)

    private fun save() {
        compose.onAllNodesWithText("Save").onLast().performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun says(words: String) = compose.onAllNodesWithText(words).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(what: () -> Boolean) = compose.waitUntil(WAIT_MS, what)

    private fun page() = compose.runOnIdle { nav.currentDestination?.route }

    @Test fun anEmbyAccountWithoutAPasswordGetsThroughTheSetup() = setsUp(SourceKind.EMBY)

    @Test fun aJellyfinAccountWithoutAPasswordGetsThroughTheSetup() = setsUp(SourceKind.JELLYFIN)

    private fun setsUp(kind: SourceKind) {
        firstRun(kind)
        type("Server address", address)
        type("Username", "guest")
        save()
        waitFor { page() != "form" }
        assertTrue(graph.settings.current.navidromeReady)
        // Still signed in after a restart.
        val again = SettingsRepository(context).current
        assertEquals(kind, again.sourceKind)
        assertTrue(again.navidromeReady)
    }

    /** The boxes can be typed in while the server is asked: what is kept is the login that was checked. */
    @Test fun theLoginKeptIsTheOneThatWasChecked() {
        TestKeyStore.install()
        firstRun(SourceKind.EMBY)
        type("Server address", address)
        type("Username", "owner")
        type("Password", "right")
        mayAnswer.acquire()
        save()
        waitFor { logins.get() > 0 }
        type("Username", "someone else")
        mayAnswer.release()
        waitFor { page() != "form" }
        assertEquals("owner", graph.settings.current.navidromeUser)
    }

    @Test fun aPasswordForgottenIsSaidByTheServer() {
        firstRun(SourceKind.EMBY)
        type("Server address", address)
        type("Username", "max")
        save()
        waitFor { says("Siansa couldn't sign in: Emby refused the user name or password") }
        assertEquals("form", page())
        assertFalse(graph.settings.current.navidromeReady)
    }

    @Test fun theSetupSaysWhatIsMissing() {
        firstRun(SourceKind.OPENSUBSONIC)
        save()
        assertTrue(says("Enter the server address first"))
        type("Server address", address)
        save()
        assertTrue(says("Enter your username and password first, or an API key"))
        type("Username", "max")
        save()
        assertTrue(says("Enter your password first"))
        assertEquals("form", page())
        assertEquals("the server isn't asked yet", 0, logins.get())
    }

    @Test fun onlyAnAccountSavedAsHavingNoPasswordIsReadyWithoutOne() {
        for (kind in listOf(SourceKind.EMBY, SourceKind.JELLYFIN)) {
            // As a restored backup file leaves an account that has one: it is missing, and has to be asked for.
            assertFalse(login(kind).navidromeReady)
            assertTrue(login(kind).withPasswordAsTyped().navidromeReady)
            assertFalse(login(kind, user = "").withPasswordAsTyped().navidromeReady)
            assertFalse(login(kind).copy(navidromePassword = "sesame").withPasswordAsTyped().navidromeNoPassword)
        }
        assertFalse(login(SourceKind.OPENSUBSONIC).withPasswordAsTyped().navidromeReady)
        // Left over from Emby, it lets nobody into Navidrome.
        assertFalse(login(SourceKind.OPENSUBSONIC).copy(navidromeNoPassword = true).navidromeReady)
        val jellyfin = login(SourceKind.JELLYFIN).copy(jellyfinToken = "qc").withPasswordAsTyped()
        assertTrue(jellyfin.navidromeReady)
        assertFalse("Quick Connect isn't an account without a password", jellyfin.navidromeNoPassword)
    }

    @Test fun anEmptyPasswordIsKeptOnlyWhenTheServerTakesIt() = runBlocking {
        val kept = keyChecked(graph, login(SourceKind.EMBY), SourceKind.EMBY, null)
        assertTrue(kept.navidromeNoPassword)
        assertEquals(1, logins.get())
        // Saved, its other settings are kept without asking the server again.
        assertTrue(keyChecked(graph, kept.copy(audioMuseServer = "Den"), SourceKind.EMBY, kept).navidromeNoPassword)
        assertEquals(1, logins.get())
        // Another account is asked about, and one that has a password is refused.
        val refused = runCatching { keyChecked(graph, kept.copy(navidromeUser = "max"), SourceKind.EMBY, kept) }.exceptionOrNull()
        assertTrue("$refused", refused is ApiException)
        assertEquals(2, logins.get())
        // A password given to it later is an ordinary login again.
        assertFalse(keyChecked(graph, kept.copy(navidromePassword = "sesame"), SourceKind.EMBY, kept).navidromeNoPassword)
    }

    /** The page saves every login at once, so one with its password missing doesn't stop the rest. */
    @Test fun aMissingPasswordDoesntStopOtherChanges() = runBlocking {
        val missing = login(SourceKind.EMBY, user = "max")
        assertEquals(missing, keyChecked(graph, missing, SourceKind.EMBY, missing))
        assertEquals("nothing changed, nothing asked", 0, logins.get())
        val renamed = missing.copy(audioMuseServer = "Den")
        assertEquals(renamed, keyChecked(graph, renamed, SourceKind.EMBY, missing))
        // Signing out of Quick Connect leaves no password either, and can be saved.
        val signedIn = login(SourceKind.JELLYFIN, user = "max").copy(jellyfinToken = "qc")
        val signedOut = signedIn.copy(jellyfinToken = "")
        assertEquals(signedOut, keyChecked(graph, signedOut, SourceKind.JELLYFIN, signedIn))
        // A password taken out by hand is a change to the login itself: refused, with the reason.
        val refused = runCatching { keyChecked(graph, missing, SourceKind.EMBY, missing.copy(navidromePassword = "sesame")) }.exceptionOrNull()
        assertTrue("$refused", refused is ApiException)
    }

    private companion object {
        const val WAIT_MS = 20_000L
    }
}
