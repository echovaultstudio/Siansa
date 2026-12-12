package app.siansa.tvapp

import app.siansa.pairing.Pairing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/** The TV set up from the phone's one code (issue #1710): its pairing server, driven over a real socket. */
class TvPhoneSetupTest {
    private val setup = Pairing.Setup(listOf(Pairing.Server(Pairing.Login(url = "http://192.168.1.10:4533", user = "max", password = "pw"), inUse = true)))

    /** POSTs [body] to the server at [page]; the status and the body it answered. */
    private fun post(page: String, body: String): Pair<Int, String> {
        val port = page.substringAfter("127.0.0.1:").substringBefore('/')
        val c = URL("http://127.0.0.1:$port${Pairing.PATH}").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 2_000
        c.readTimeout = 5_000
        c.outputStream.use { it.write(body.toByteArray()) }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
        return code to text
    }

    private fun serving(server: PairingServer, block: (String) -> Unit) = runBlocking {
        val page = server.open("127.0.0.1")!!
        val served = async(Dispatchers.IO) { server.serve() }
        try {
            block(page)
        } finally {
            server.close()
            withTimeout(5_000) { served.await() }
        }
    }

    @Test fun aSetupSealedWithTheCodeIsTakenOnceAndAnsweredSealed() {
        val key = Pairing.newKey()
        var got: Pairing.Setup? = null
        val server = PairingServer(key, fromHome = { true }) { s -> got = s; Pairing.Reply("http://beats/add-tv", "123 456") }
        serving(server) { page ->
            val (code, body) = post(page, Pairing.sealSetup(setup, key))
            assertEquals(200, code)
            assertEquals(Pairing.Reply("http://beats/add-tv", "123 456"), Pairing.openReply(body, key))
            assertEquals(setup, got)
            assertTrue(server.taken)
            // Taken once: the server has closed.
            assertTrue(runCatching { post(page, Pairing.sealSetup(setup, key)) }.isFailure)
        }
    }

    @Test fun anotherKeyIsTurnedAwayAndTooManyCloseTheCode() {
        val key = Pairing.newKey()
        val server = PairingServer(key, fromHome = { true }) { Pairing.Reply() }
        serving(server) { page ->
            repeat(PairingServer.MAX_REFUSED) { assertEquals(403, post(page, Pairing.sealSetup(setup, Pairing.newKey())).first) }
            assertFalse(server.taken)
            assertTrue(runCatching { post(page, Pairing.sealSetup(setup, key)) }.isFailure)
        }
    }

    @Test fun onlyAPhoneOnTheHomeNetworkIsHeard() {
        val key = Pairing.newKey()
        var called = false
        // Loopback isn't a home-network address, so even a well-sealed setup from it is refused.
        val server = PairingServer(key) { called = true; Pairing.Reply() }
        serving(server) { page ->
            assertEquals(403, post(page, Pairing.sealSetup(setup, key)).first)
            assertFalse(called)
        }
        assertTrue(PairingServer.isHomeAddress("192.168.1.20"))
        assertFalse(PairingServer.isHomeAddress("127.0.0.1"))
        assertFalse(PairingServer.isHomeAddress("8.8.8.8"))
    }

    @Test fun aSetupThatFailsIsAnsweredSoAndTheCodeStaysOpen() {
        val key = Pairing.newKey()
        var tries = 0
        val server = PairingServer(key, fromHome = { true }) {
            tries++
            when (tries) {
                1 -> null
                2 -> error("broken")
                else -> Pairing.Reply()
            }
        }
        serving(server) { page ->
            assertEquals(500, post(page, Pairing.sealSetup(setup, key)).first)
            assertEquals(500, post(page, Pairing.sealSetup(setup, key)).first)
            assertFalse(server.taken)
            val (code, body) = post(page, Pairing.sealSetup(setup, key))
            assertEquals(200, code)
            assertNotNull(Pairing.openReply(body, key))
        }
    }

    @Test fun siansaBeatsIsTheTvsOwnOrElseThePhones() {
        assertEquals("http://tv-beats", TvPhoneSetup.beatsAddress("http://tv-beats", "http://phone-beats"))
        assertEquals("http://phone-beats", TvPhoneSetup.beatsAddress("", "http://phone-beats"))
        assertEquals("", TvPhoneSetup.beatsAddress("", ""))
    }

    @Test fun theTvShowsSiansaBeatsNumberFirstThing() {
        val waiting = tvBeatsNumberWords(TvPhoneSetup.Beats.Waiting("066 929"))
        assertEquals("066 929", waiting.number)
        assertTrue(waiting.line.contains("check it shows this number"))
        assertEquals("Hide", waiting.button)
        val problem = tvBeatsNumberWords(TvPhoneSetup.Beats.Waiting("066 929", "Siansa Beats isn't answering."))
        assertTrue(problem.line.endsWith("\nSiansa Beats isn't answering."))
        val added = tvBeatsNumberWords(TvPhoneSetup.Beats.Added("Siansa TV (SHIELD)"))
        assertEquals(null, added.number)
        assertEquals("✓ This TV was added as Siansa TV (SHIELD).", added.line)
        assertEquals(null, tvBeatsNumberWords(TvPhoneSetup.Beats.Failed("No word.")).number)
        // A hidden number stays hidden while it's waiting, even as a problem comes and goes; being added shows again.
        assertEquals(tvBeatsNumberKey(TvPhoneSetup.Beats.Waiting("066 929")), tvBeatsNumberKey(TvPhoneSetup.Beats.Waiting("066 929", "x")))
        assertTrue(tvBeatsNumberKey(TvPhoneSetup.Beats.Waiting("066 929")) != tvBeatsNumberKey(TvPhoneSetup.Beats.Added("TV")))
    }

    @Test fun aClosedNumberStaysClosedUntilSomethingNewHappens() {
        val waiting = TvPhoneSetup.Beats.Waiting("066 929")
        assertFalse(tvBeatsNumberShows(null, null))
        assertTrue(tvBeatsNumberShows(waiting, null))
        val closed = tvBeatsNumberKey(waiting)
        assertFalse(tvBeatsNumberShows(waiting, closed))
        assertFalse(tvBeatsNumberShows(TvPhoneSetup.Beats.Waiting("066 929", "Siansa Beats isn't answering."), closed))
        assertTrue(tvBeatsNumberShows(TvPhoneSetup.Beats.Added("TV"), closed))
        assertTrue(tvBeatsNumberShows(TvPhoneSetup.Beats.Waiting("123 456"), closed))
        assertFalse(tvBeatsNumberShows(TvPhoneSetup.Beats.Added("TV"), tvBeatsNumberKey(TvPhoneSetup.Beats.Added("TV"))))
    }

    @Test fun theNumberShowsOverEveryScreen() {
        val dir = listOf(java.io.File("src/main/java/app/siansa/tvapp"), java.io.File("tv/src/main/java/app/siansa/tvapp")).first { it.isDirectory }
        val root = java.io.File(dir, "TvRoot.kt").readText()
        // Before the sign-in screen's early return, so it shows over that and over Home alike.
        assertTrue(root.indexOf("TvBeatsNumber()") in 0 until root.indexOf("TvSignIn()"))
    }

    @Test fun theBeatsPageSaysWhereAddingFromThePhoneIs() {
        assertEquals(
            "Adding this TV from your phone. If Siansa Beats' page opened there, check it shows 123 456 and tap Add this TV.",
            tvBeatsFromPhoneLine(TvPhoneSetup.Beats.Waiting("123 456")),
        )
        assertTrue(tvBeatsFromPhoneLine(TvPhoneSetup.Beats.Waiting("123 456", "Siansa Beats isn't answering.")).endsWith("isn't answering."))
        assertEquals("Added from your phone as Siansa TV (SHIELD).", tvBeatsFromPhoneLine(TvPhoneSetup.Beats.Added("Siansa TV (SHIELD)")))
    }
}
