package app.siansa.net

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the app tells Siansa Beats about itself, for its request log (Siansa Beats 0.95). */
class BeatsHeadersTest {
    @Test fun onlySiansaBeatsAddressGetsThem() {
        val beats = "http://192.168.1.106:8090/"
        assertTrue(BeatsHeaders.isBeats(beats, "http://192.168.1.106:8090/api/v1/mixes?user=max".toHttpUrl()))
        assertFalse(BeatsHeaders.isBeats(beats, "http://192.168.1.106:30043/rest/stream?id=1".toHttpUrl()))  // the music server
        assertFalse(BeatsHeaders.isBeats("", "http://192.168.1.106:8090/api/v1/mixes".toHttpUrl()))
        assertFalse(BeatsHeaders.isBeats("not an address", "http://192.168.1.106:8090/".toHttpUrl()))
    }

    @Test fun theAppSaysItsNameVersionAndDevice() {
        assertEquals("Siansa/1.4.2 (Pixel 8)", BeatsHeaders.userAgent("1.4.2", "Pixel 8"))
        assertEquals("SiansaTV/1.4.2 (SHIELD Android TV)", BeatsHeaders.userAgent("1.4.2", "SHIELD Android TV", tv = true))
        // The TV build's own version name (issue #1811) stays one word, as a User-Agent product version must.
        assertEquals("SiansaTV/1.11.0-tv (SHIELD Android TV)", BeatsHeaders.userAgent("1.11.0-tv", "SHIELD Android TV", tv = true))
        assertEquals("Siansa/1.4.2", BeatsHeaders.userAgent("1.4.2", null))
        assertEquals("Siansa/1.4.2 (odd name)", BeatsHeaders.userAgent("1.4.2", "odd)name"))  // no bracket breaks it
        // A name OkHttp would refuse in a header (Gitar, #1639): only its printable ASCII is kept.
        assertEquals("Siansa/1.4.2 (Redmi Note 12)", BeatsHeaders.userAgent("1.4.2", "Redmi Note 12 青春版"))
        assertEquals("Siansa/1.4.2", BeatsHeaders.userAgent("1.4.2", "青春版"))
        assertEquals("Siansa/1.4.2 (a b)", BeatsHeaders.userAgent("1.4.2", "a\tb\u0007"))
        okhttp3.Request.Builder().url("http://x/").header("User-Agent", BeatsHeaders.userAgent("1.4.2", "Mi 青春版 ©\n")).build()
    }

    @Test fun eachRequestGetsAShortId() {
        val a = BeatsHeaders.newId(kotlin.random.Random(1))
        assertEquals(6, a.length)
        assertTrue(a.all { it.isLetterOrDigit() })
        assertNotEquals(a, BeatsHeaders.newId(kotlin.random.Random(2)))
    }
}
