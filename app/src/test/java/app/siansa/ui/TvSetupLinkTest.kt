package app.siansa.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.net.LanAddress
import app.siansa.net.SourceKind
import app.siansa.pairing.Pairing
import app.siansa.pairing.PhonePairing
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Set up your TV opened by a `siansa://pair` link. Any web page or app can open one, with an address and a key of its
 * own, so opening it and tapping the button must send nothing: each login and service is switched on by hand.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TvSetupLinkTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val graph = AppGraph(RuntimeEnvironment.getApplication())
    private val key = Pairing.newKey()
    private val opened = CopyOnWriteArrayList<String>()

    /** What listens at the link's address: it keeps each setup it is sent and answers with [answer]. */
    private val received = CopyOnWriteArrayList<Pairing.Setup>()
    @Volatile private var answer = Pairing.Reply()
    private val listener = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))

    init {
        thread(isDaemon = true) {
            while (!listener.isClosed) runCatching { listener.accept().use(::take) }
        }
    }

    private fun take(call: Socket) {
        val sent = call.getInputStream().bufferedReader()
        val headers = generateSequence { sent.readLine()?.ifEmpty { null } }.toList()
        val length = headers.first { it.startsWith("Content-Length:", ignoreCase = true) }.substringAfter(':').trim().toInt()
        val body = CharArray(length)
        var read = 0
        while (read < length) read += sent.read(body, read, length - read).also { check(it > 0) }
        received += Pairing.openSetup(body.concatToString(), key)!!
        val reply = Pairing.sealReply(answer, key)
        call.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${reply.length}\r\nConnection: close\r\n\r\n$reply".toByteArray())
    }

    @After fun close() {
        PhonePairing.done()
        listener.close()
        graph.history.close()
    }

    /** A signed-in phone opens a link to a home-network address, as a web page's would; the sheet it brings up. */
    private fun openLink() {
        graph.settings.save(
            AppSettings(
                // An account without a password: there's no Android Keystore here to keep one with.
                sourceKind = SourceKind.EMBY, navidromeUrl = "http://127.0.0.1:9", navidromeUser = "ana", navidromeNoPassword = true,
                audioMuseUrl = "http://127.0.0.1:9/am", beatsUrl = BEATS,
            ),
        )
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(Pairing.appLink("10.0.0.66:8123", key)))
        compose.runOnUiThread { PhonePairing.handle(compose.activity, graph, intent) }
        val link = PhonePairing.pending.value
        assertNotNull(link)
        // The listener stands in for the device at the link's address.
        val here = link!!.copy(tv = "127.0.0.1:${listener.localPort}")
        val browser = object : UriHandler { override fun openUri(uri: String) { opened += uri } }
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph, LocalUriHandler provides browser) {
                SiansaTheme { TvSetupSheet(here, onDone = {}) }
            }
        }
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun send() {
        tap("tvSetupSend")
        compose.waitUntil(WAIT_MS) { received.isNotEmpty() && compose.onAllNodes(hasTestTag("tvSetupDone")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    @Test fun openingALinkAndTappingTheButtonSendsNothing() {
        openLink()
        tap("tvSetupSend")
        Thread.sleep(QUIET_MS)
        assertEquals("logins sent by one tap", emptyList<String>(), received.flatMap { s -> s.servers.map { "${it.login.user} with ${it.login.services?.names}" } })
        compose.onNodeWithTag("tvSetupSend").assertIsNotEnabled()
        compose.onNodeWithTag("tvSetupServer").assertIsOff()
        compose.onNodeWithTag("tvSetupWarning").assertExists()
    }

    /** Setting up a real TV: a server switched on goes there and the TV's answer is taken; the services stay here. */
    @Test fun aServerSwitchedOnSetsUpTheTv() {
        answer = Pairing.Reply(beatsPage = "http://127.0.0.1:9/elsewhere", beatsCode = "c", beatsPublicKey = "k")
        openLink()
        tap("tvSetupServer")
        send()
        val sent = received.single()
        assertEquals(listOf("ana"), sent.servers.map { it.login.user })
        assertEquals(emptySet<Pairing.Part>(), sent.servers.single().login.services!!.parts)
        assertFalse(sent.beats)
        // Siansa Beats wasn't switched on, so what the answer says of it isn't followed.
        compose.onNodeWithTag("tvSetupBeats").assertDoesNotExist()
        assertEquals(emptyList<String>(), opened)
    }

    @Test fun aServiceSwitchedOnGoesAlongAndTheOthersDont() {
        answer = Pairing.Reply(beatsPage = "$BEATS/add-tv", check = "482 913", beatsCode = "c", beatsPublicKey = "k")
        openLink()
        tap("tvSetupServer")
        compose.onNode(hasTestTag("tvSetupService") and hasText(Pairing.Part.BEATS.label))
            .performScrollTo().performClick()
        send()
        assertEquals(setOf(Pairing.Part.BEATS), received.single().servers.single().login.services!!.parts)
        assertTrue(received.single().beats)
        compose.waitUntil(WAIT_MS) { opened.isNotEmpty() }
        assertEquals(listOf("$BEATS/add-tv"), opened)
    }

    /** Another app on the phone could listen on the phone's own address. */
    @Test fun aLinkToThisPhoneItselfIsIgnored() {
        graph.settings.save(AppSettings(sourceKind = SourceKind.EMBY, navidromeUrl = "http://127.0.0.1:9", navidromeUser = "ana", navidromeNoPassword = true))
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(Pairing.appLink("10.0.0.66:8123", key)))
        compose.runOnUiThread { PhonePairing.handle(compose.activity, graph, intent, ownAddress = { it == LanAddress.ipv4("10.0.0.66") }) }
        assertNull(PhonePairing.pending.value)
    }
}

private const val BEATS = "http://127.0.0.1:9/beats"
private const val WAIT_MS = 20_000L
/** Long enough for a setup to reach a listener on this machine. */
private const val QUIET_MS = 1_500L
