package app.siansa.ui

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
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
import app.siansa.data.Users
import app.siansa.net.EmbyApi
import app.siansa.net.SourceKind
import app.siansa.net.SubsonicApi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Settings › Your server with a server that answers: Test, Save, another login, API keys and Quick Connect. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class SignInTest {
    // The "v2" rule: the page's work goes on on the main thread after the server answers, as on a phone.
    @get:Rule val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private lateinit var graph: AppGraph
    private lateinit var nav: NavHostController
    private val server = LoginServer()

    @Before fun start() {
        TestKeyStore.install()
        graph = AppGraph(context)
    }

    @After fun close() {
        server.close()
        graph.history.close()
        TestKeyStore.uninstall()
    }

    /** The page, opened from Settings, with [saved] as the login in use. */
    private fun open(saved: AppSettings? = null, card: String = "server") {
        if (saved != null) graph.settings.save(saved)
        compose.setContent {
            nav = rememberNavController()
            CompositionLocalProvider(LocalGraph provides graph) {
                SiansaTheme {
                    NavHost(nav, "settings") {
                        composable("settings") { Text("Settings page") }
                        composable("page") { ConnectionsHub(nav, open = card) }
                    }
                }
            }
        }
        compose.runOnIdle { nav.navigate("page") }
        compose.waitForIdle()
    }

    private fun type(box: String, text: String) =
        compose.onNode(hasSetTextAction() and hasText(box)).performScrollTo().performTextReplacement(text)

    private fun tap(words: String) = compose.onAllNodesWithText(words).onFirst().performScrollTo().performClick()

    private fun says(words: String) = compose.waitUntil(WAIT_MS) {
        compose.onAllNodesWithText(words, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun save() = compose.onNodeWithTag("connectionsSave").performClick()

    /** Save went through: the page closed. */
    private fun waitForSaved() = compose.waitUntil(WAIT_MS) { compose.runOnIdle { nav.currentDestination?.route } == "settings" }

    private fun login(kind: SourceKind, password: String = "sesame") = AppSettings(kind, server.address, "listener", password)

    private fun afterRestart(user: Int = Users.active) = SettingsRepository(context, user).current

    // ---- Test ----

    @Test fun testSaysWhetherNavidromeTakesTheLogin() = testsTheLogin(SourceKind.OPENSUBSONIC)

    @Test fun testSaysWhetherEmbyTakesTheLogin() = testsTheLogin(SourceKind.EMBY)

    @Test fun testSaysWhetherJellyfinTakesTheLogin() = testsTheLogin(SourceKind.JELLYFIN)

    private fun testsTheLogin(kind: SourceKind) {
        val saved = login(kind, password = "wrong")
        open(saved)
        tap("Test")
        says("✗ ")
        assertTrue(compose.onAllNodesWithText("Connected to", substring = true).fetchSemanticsNodes().isEmpty())
        type("Password", "sesame")
        tap("Test")
        says("✓ Connected to ")
        assertEquals("Test keeps nothing", "wrong", afterRestart().navidromePassword)
    }

    @Test fun testSaysWhenNothingAnswers() {
        open(login(SourceKind.OPENSUBSONIC))
        server.close()
        tap("Test")
        says("✗ ")
    }

    // ---- Save ----

    @Test fun aNewPasswordIsKept() {
        open(login(SourceKind.OPENSUBSONIC, password = "old"))
        type("Password", "sesame")
        save()
        waitForSaved()
        assertEquals("sesame", graph.settings.current.navidromePassword)
        assertEquals("sesame", afterRestart().navidromePassword)
    }

    @Test fun anAddedServerIsAnotherLoginAndTheOneInUseStays() {
        val mine = login(SourceKind.OPENSUBSONIC)
        open(mine, card = "none")
        val before = Users.ids(context)
        compose.onNodeWithTag("addServer").performScrollTo().performClick()
        compose.onNodeWithTag("serverKind-${SourceKind.EMBY.name}").performScrollTo().performClick()
        compose.onNodeWithTag("saveNewServer").performScrollTo().performClick()
        says("New server: ")
        assertEquals("nothing added before its login is complete", before, Users.ids(context))
        type("Server address", server.address)
        type("Username", "kids")
        type("Password", "kids-pass")
        type("Name shown in Siansa", "Kids room")
        compose.onNodeWithTag("saveNewServer").performScrollTo().performClick()
        compose.waitUntil(WAIT_MS) { Users.ids(context).size == before.size + 1 }
        val added = (Users.ids(context) - before.toSet()).single()
        val kept = afterRestart(added)
        assertEquals(SourceKind.EMBY, kept.sourceKind)
        assertEquals("kids", kept.navidromeUser)
        assertEquals("kids-pass", kept.navidromePassword)
        assertEquals("Kids room", Users.all(context).single { it.id == added }.serverName)
        assertEquals("the login in use is as it was", mine.navidromeUser, afterRestart().navidromeUser)
        assertEquals(mine.navidromePassword, afterRestart().navidromePassword)
        assertEquals(before.single(), Users.active)
    }

    @Test fun anotherLoginIsChangedWithoutTouchingTheOneInUse() {
        val other = Users.add(context) { SettingsRepository(context, it).save(login(SourceKind.OPENSUBSONIC).copy(navidromeUser = "kids", navidromePassword = "old")) }
        open(login(SourceKind.OPENSUBSONIC), card = "user-$other")
        type("Password", "new")
        save()
        waitForSaved()
        assertEquals("new", afterRestart(other).navidromePassword)
        assertEquals("kids", afterRestart(other).navidromeUser)
        assertEquals("sesame", afterRestart().navidromePassword)
        assertEquals("listener", afterRestart().navidromeUser)
    }

    // ---- API keys ----

    @Test fun anApiKeyFillsInWhoseItIs() {
        server.takesKeys = true
        open()
        type("Server address", server.address)
        type("API key", "good-key")
        tap("Test")
        says("with the API key as listener")
        save()
        waitForSaved()
        assertEquals("listener", afterRestart().navidromeUser)
        assertEquals("good-key", afterRestart().navidromeApiKey)
        assertTrue(afterRestart().navidromeReady)
    }

    @Test fun anApiKeyTheServerDoesntKnowIsNotKept() {
        server.takesKeys = true
        open()
        type("Server address", server.address)
        type("API key", "bad-key")
        save()
        compose.waitUntil(WAIT_MS) { compose.onAllNodesWithTag("saveProblem").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("", afterRestart().navidromeApiKey)
    }

    @Test fun anApiKeyForAServerWithoutThemIsSaid() {
        open()
        type("Server address", server.address)
        type("API key", "good-key")
        save()
        says(SubsonicApi.NO_API_KEYS)
        assertEquals("", afterRestart().navidromeApiKey)
    }

    // ---- Quick Connect ----

    private fun quickConnect() = compose.onNodeWithTag("quickConnectStart").performScrollTo().performClick()

    private fun openJellyfin() {
        open(login(SourceKind.JELLYFIN))
        quickConnect()
        says("482913")
    }

    @Test fun anApprovedCodeSignsInWithoutAPassword() {
        openJellyfin()
        compose.waitUntil(WAIT_MS) { "/QuickConnect/Connect" in server.asked }
        assertFalse("not before it's approved", "/Users/AuthenticateWithQuickConnect" in server.asked)
        server.approved = true
        says("✓ Signed in as listener. Save to keep it.")
        assertEquals("the code is gone", 0, compose.onAllNodesWithTag("quickConnectCode").fetchSemanticsNodes().size)
        assertEquals("not kept before Save", "", afterRestart().jellyfinToken)
        save()
        waitForSaved()
        assertEquals("qc-token", afterRestart().jellyfinToken)
        assertEquals("", afterRestart().navidromePassword)
        assertTrue(afterRestart().navidromeReady)
    }

    @Test fun aCancelledCodeSignsNobodyIn() {
        openJellyfin()
        compose.onNodeWithTag("quickConnectCancel").performClick()
        compose.waitForIdle()
        server.approved = true
        val asked = server.asked.size
        // Several rounds of asking, each with real time for the server to get it.
        repeat(5) {
            compose.mainClock.advanceTimeBy(3_100)
            Thread.sleep(100)
        }
        assertEquals("Jellyfin isn't asked any more", asked, server.asked.size)
        assertEquals(0, compose.onAllNodesWithTag("quickConnectCode").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Signed in", substring = true).fetchSemanticsNodes().size)
    }

    /** The token is only that server's, so it isn't kept for another address. */
    @Test fun anAddressChangedWhileWaitingSignsNobodyIn() {
        openJellyfin()
        type("Server address", "http://192.168.1.99:8096")
        server.approved = true
        says("✗ The server address changed while waiting: start again")
        assertEquals(0, compose.onAllNodesWithText("Signed in", substring = true).fetchSemanticsNodes().size)
    }

    @Test fun quickConnectSwitchedOffSaysSo() {
        server.quickConnect = false
        open(login(SourceKind.JELLYFIN))
        quickConnect()
        says(EmbyApi.QUICK_CONNECT_OFF)
    }

    @Test fun quickConnectNeedsAnAddressFirst() {
        open(AppSettings(sourceKind = SourceKind.JELLYFIN))
        quickConnect()
        says("✗ Enter the server address first")
        assertTrue(server.asked.isEmpty())
    }

    @Test fun signingOutOfQuickConnectForgetsIt() {
        open(login(SourceKind.JELLYFIN, password = "").copy(jellyfinToken = "qc-token"))
        says("Signed in with Quick Connect as listener")
        compose.onNodeWithTag("quickConnectSignOut").performScrollTo().performClick()
        type("Password", "sesame")
        save()
        waitForSaved()
        assertEquals("", afterRestart().jellyfinToken)
        assertEquals("sesame", afterRestart().navidromePassword)
    }

    private companion object {
        const val WAIT_MS = 20_000L
    }
}

/** Navidrome, Emby and Jellyfin in one, as far as signing in goes: "listener" with "sesame", or the key "good-key". */
private class LoginServer {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val address = "http://127.0.0.1:${socket.localPort}"
    /** The path of each request, in order. */
    val asked = CopyOnWriteArrayList<String>()
    @Volatile var takesKeys = false
    @Volatile var quickConnect = true
    /** Whether the Quick Connect code was approved on another device. */
    @Volatile var approved = false

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) runCatching {
                val call = socket.accept()
                thread(isDaemon = true) { runCatching { call.use(::answer) } }
            }
        }
    }

    fun close() = socket.close()

    private fun answer(call: Socket) {
        val sent = call.getInputStream().bufferedReader()
        val address = sent.readLine().split(' ')[1]
        val headers = generateSequence { sent.readLine()?.ifEmpty { null } }.toList()
        val length = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }?.substringAfter(':')?.trim()?.toInt() ?: 0
        val body = CharArray(length).also { sent.read(it) }.concatToString()
        val path = address.substringBefore('?')
        asked += path
        val params = address.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
        val (status, answer) = if (path.startsWith("/rest/")) "200 OK" to subsonic(path, params) else emby(path, body)
        val bytes = answer.toByteArray()
        call.getOutputStream().write("HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes)
    }

    private fun subsonic(path: String, params: Map<String, String>): String {
        fun ok(more: String = "") = """{"subsonic-response":{"status":"ok","version":"1.16.1","type":"navidrome","serverVersion":"0.60.0"$more}}"""
        fun no(code: Int) = """{"subsonic-response":{"status":"failed","version":"1.16.1","error":{"code":$code,"message":"No"}}}"""
        val method = path.substringAfterLast('/').removeSuffix(".view")
        if (method == "getOpenSubsonicExtensions") {
            return ok(""","openSubsonicExtensions":[${if (takesKeys) """{"name":"apiKeyAuthentication","versions":[1]}""" else ""}]""")
        }
        val key = params["apiKey"]
        val signedIn = if (key != null) takesKeys && key == "good-key"
        else params["u"] == "listener" && params["t"] == SubsonicApi.md5("sesame" + params["s"])
        return when {
            !signedIn -> no(if (key != null) 44 else 40)
            method == "tokenInfo" -> ok(""","tokenInfo":{"username":"listener"}""")
            else -> ok()
        }
    }

    private fun emby(path: String, body: String): Pair<String, String> = when (path) {
        "/System/Info/Public" -> "200 OK" to """{"ProductName":"Test Server","Version":"1.0"}"""
        "/Users/AuthenticateByName" ->
            if (""""Username":"listener","Pw":"sesame"""" in body) "200 OK" to """{"AccessToken":"t","User":{"Id":"u"}}""" else "401 Unauthorized" to "{}"
        "/QuickConnect/Enabled" -> "200 OK" to "$quickConnect"
        "/QuickConnect/Initiate" -> "200 OK" to """{"Secret":"s3cr3t","Code":"482913","Authenticated":false}"""
        "/QuickConnect/Connect" -> "200 OK" to """{"Secret":"s3cr3t","Authenticated":$approved}"""
        "/Users/AuthenticateWithQuickConnect" -> "200 OK" to """{"AccessToken":"qc-token","User":{"Id":"u","Name":"listener"}}"""
        else -> "404 Not Found" to "{}"
    }
}
