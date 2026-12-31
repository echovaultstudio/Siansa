package app.siansa.log

import androidx.test.core.app.ApplicationProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** The copy of the log for the error tracker, with the list of words the build makes from the app's code. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LogCleanerTest {
    @get:Rule val folder = TemporaryFolder()

    private fun cleaner(vararg private: String) = LogCleaner.of(ApplicationProvider.getApplicationContext(), private.toList())

    @Test fun whatTheAppWroteStays() {
        val cleaner = cleaner()
        for (line in listOf(
            "Main thread free again after 512 ms",
            "Image cache: java.net.SocketTimeoutException timeout",
            "Couldn't read why the app last closed: timeout",
            "HTTP 500 in 86ms",
            "playback.first_audio",
        )) assertEquals(line.replace("Image cache: ", ""), cleaner.clean(line.replace("Image cache: ", "")))
    }

    @Test fun aServersAddressGoesHoweverItIsWritten() {
        val cleaner = cleaner()
        for (address in listOf(
            "music.example-home.org", "https://music.example-home.org:4533/navi/rest/ping.view?u=maxine&t=1", "192.168.178.20:4533", "192.168.178.20",
            "[fd00:1:2::beef]:4533", "nas-keller", "maxine@example-home.org", "a4:5e:60:c2:11:0f",
        )) {
            val cleaned = cleaner.clean("Signed in to Jellyfin with Quick Connect: $address failed")
            for (part in listOf("example", "home", "maxine", "168", "178", "keller", "beef", "5e", "c2", "navi")) assertFalse("$part in $cleaned", part in cleaned)
            assertTrue(cleaned, cleaned.startsWith("Signed in to Jellyfin with Quick Connect: ") && cleaned.endsWith(" failed"))
        }
    }

    @Test fun theSameServerIsTheSameNumber() {
        val cleaner = cleaner()
        assertEquals("GET [1]/rest/getAlbum.view → 200 in 12ms", cleaner.clean("GET music.example.org/rest/getAlbum.view → 200 in 12ms"))
        assertEquals("GET [2]/rest/getAlbum.view → 200 in 9ms", cleaner.clean("GET other.example.org/rest/getAlbum.view → 200 in 9ms"))
        assertEquals("GET [1]/rest/getAlbum.view → 500 in 40ms", cleaner.clean("GET music.example.org/rest/getAlbum.view → 500 in 40ms"))
    }

    @Test fun titlesGoWholeEvenWithWordsTheAppKnows() {
        // "Home", "Radio" and "Play" are the app's own words too.
        assertEquals("Not counted: [1] (heard 3s", cleaner().clean("Not counted: \"Home Radio\" (heard 3s"))
        assertEquals("Not counted: [1] (heard 3s", cleaner().clean("Not counted: \"Play \"Home\" Radio\" (heard 3s"))
        assertEquals("Search [1]", cleaner().clean("Search \"Radio that never ends"))
    }

    @Test fun aLoginNamedLikeAWordOfTheAppGoes() {
        assertEquals("Signed in to Jellyfin with Quick Connect as [1]", cleaner("Home").clean("Signed in to Jellyfin with Quick Connect as home"))
        assertEquals("[1]", cleaner("http://music:4533").clean("music"))
    }

    @Test fun theLoginsAndServersOfThisPhoneAreKnownAsPrivate() {
        val settings = app.siansa.data.AppSettings(navidromeUrl = "https://home:4533", navidromeUser = "Radio", lastFmUser = "Songs")
        val cleaner = cleaner(*LogCleaner.private(settings).toTypedArray())
        assertEquals("GET https://[1]/rest", cleaner.clean("GET https://home/rest"))
        assertEquals("[2] [3]", cleaner.clean("Radio Songs"))
    }

    @Test fun aStackKeepsItsCodeAndLosesItsWords() {
        val error = IOException("Unable to resolve host \"nas.example.org\"", IllegalStateException("no song called Yesterday"))
        val json = LogEvent(1_760_895_012_125, Level.WARN, "Player", "playback.error", "s1", "song-1234abcd", "OkHttp https://nas.example.org/...", "Failed", mapOf("host" to "nas.example.org", "duration_ms" to 12), error).toJson()
        val clean = cleaner().event(json)!!
        val text = clean.toString()
        for (part in listOf("nas", "example", "Yesterday", "OkHttp", "1234abcd")) assertFalse("$part in $text", part in text)
        val message = clean["message"]!!.jsonPrimitive.content
        assertTrue(message, "java.io.IOException" in message && "LogCleanerTest.kt" in message && "Caused by" in message)
        assertEquals("12", clean["fields"]!!.jsonObject["duration_ms"]!!.jsonPrimitive.content)
        assertEquals("warn", clean["level"]!!.jsonPrimitive.content)
    }

    @Test fun theCopyHoldsTheNewestDayWithoutFullRequests() {
        val now = 1_760_895_012_125
        fun line(message: String, atMs: Long = now, component: String = "Player") =
            LogEvent(atMs, Level.INFO, component, "log", "s1", null, "main", message).toJson() + "\n"
        val events = folder.newFile("events.jsonl").apply {
            writeText(line("Skipped 1", now - 30 * 3_600_000L) + "broken\n" + line("Skipped 2") + line("Skipped 3", component = "Net") + line("Skipped 4"))
        }
        val lines = cleaner().write(folder.newFile("out"), listOf(events), now).readLines().map { Json.parseToJsonElement(it).jsonObject }
        assertEquals(listOf("Skipped 2", "Skipped 4"), lines.map { it["message"]!!.jsonPrimitive.content })
        assertEquals(now / 1000.0, lines.first()["timestamp"]!!.jsonPrimitive.content.toDouble(), 0.001)
        assertNull(cleaner().event("broken"))
    }
}
