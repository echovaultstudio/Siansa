package app.siansa.log

import app.siansa.situation.OpenMeteo
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #180: every request logged in full, without its secrets. */
class NetLogTest {
    private val request = Request.Builder()
        .url("http://192.168.1.20:4533/rest/stream?id=59oa&u=max&t=abc123token&s=salt99&v=1.16.1&c=Siansa&f=json&maxBitRate=0")
        .header("Authorization", "Basic bWF4OnNlY3JldA==")
        .header("X-Reporter", "reporterkey123")
        .header("X-Report", "reportwords456")
        .header("Range", "bytes=0-")
        .header("Cookie", "audiomuse_jwt=eyJhbGciOi")
        .header("X-Siansa-Animation", "1")
        .build()

    private fun response(code: Int = 206, length: String? = "68500000") = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("Partial Content")
        .header("Content-Type", "audio/flac")
        .header("Content-Range", "bytes 0-68499999/68500000")
        .apply { length?.let { header("Content-Length", it) } }
        .body("".toResponseBody("audio/flac".toMediaType()))
        .build()

    @Test fun showsWhereItWentAndWhatCameBack() {
        val text = NetLog.describe(request, response(), "192.168.1.20:4533", "http/1.1", 326)
        assertTrue(text, text.startsWith("→ GET http://192.168.1.20:4533/rest/stream?id=59oa"))
        assertTrue(text, text.contains("(to 192.168.1.20:4533 · http/1.1)"))
        assertTrue(text, text.contains("v=1.16.1") && text.contains("maxBitRate=0"))
        assertTrue(text, text.contains("Range: bytes=0-"))
        assertTrue(text, text.contains("← 206 Partial Content · audio/flac · 65.3 MB · range bytes 0-68499999/68500000 · in 326ms"))
    }

    @Test fun leavesOutSecrets() {
        val text = NetLog.describe(request, response(), "192.168.1.20:4533", null, 1)
        for (secret in listOf("abc123token", "salt99", "bWF4OnNlY3JldA", "eyJhbGciOi", "reporterkey123", "reportwords456", "u=max")) {
            assertFalse("$secret in: $text", text.contains(secret))
        }
        assertTrue(text, text.contains("Authorization: •••") && text.contains("Cookie: •••"))
        assertFalse("Siansa's own markers aren't sent anywhere: $text", text.contains("X-Siansa"))
    }

    @Test fun sizeNotSentIsSaid() {
        assertTrue(NetLog.describe(request, response(200, null), null, null, 5).contains("size not sent"))
    }

    @Test fun requestBodySizeIsLogged() {
        val post = Request.Builder().url("https://scrobble.example/apis/listenbrainz/1/submit-listens?token=xyz")
            .post("{\"listen_type\":\"single\"}".toRequestBody("application/json".toMediaType())).build()
        val text = NetLog.sent(post, "10.0.0.5:443", "h2")
        assertTrue(text, text.contains("body 24 B"))
        assertFalse(text, text.contains("xyz"))
    }

    @Test fun sizes() {
        assertEquals("512 B", NetLog.size(512))
        assertEquals("1.5 KB", NetLog.size(1536))
        assertEquals("2.0 MB", NetLog.size(2 * 1_048_576))
    }

    @Test fun moreSecretParametersAreRedacted() {
        val text = AppLog.redact("https://ws.audioscrobbler.com/2.0/?method=track.scrobble&sk=SESSION&api_sig=SIG&api_key=KEY")
        assertFalse(text, text.contains("SESSION") || text.contains("SIG") || text.contains("KEY"))
        assertTrue(text, text.contains("method=track.scrobble"))
    }

    @Test fun hidesWhereThePhoneIs() {
        val address = OpenMeteo.url(52.52, -13.41)
        val redacted = AppLog.redact("GET $address failed: SocketTimeoutException: timeout")
        assertFalse(redacted, redacted.contains("52.5") || redacted.contains("13.4"))
        assertTrue(redacted, redacted.startsWith("GET https://api.open-meteo.com/v1/forecast?latitude=•••&longitude=•••&current="))
        val full = NetLog.sent(Request.Builder().url(address).build(), "10.0.0.5:443", "h2")
        assertFalse(full, full.contains("52.5") || full.contains("13.4"))
    }

    @Test fun hidesOpenSubsonicApiKeys() {
        // Issue #493: the key is in every address and form body, first or not.
        for (text in listOf(
            "http://nd.local:4533/rest/stream?apiKey=K3Y-s3cret&v=1.16.1&c=siansa&f=json&id=s1",
            "http://nd.local:4533/rest/ping?v=1.16.1&apiKey=K3Y-s3cret",
            "apiKey=K3Y-s3cret&v=1.16.1&c=siansa&f=json&playlistId=p1",
        )) {
            val redacted = AppLog.redact(text)
            assertFalse(redacted, redacted.contains("K3Y-s3cret"))
            assertTrue(redacted, redacted.contains("apiKey=•••"))
        }
    }

    @Test fun hidesEmbysLoginToken() {
        val emby = Request.Builder()
            .url("http://192.168.1.20:8096/Sessions/Playing")
            .header("X-Emby-Authorization", "Emby Client=\"Siansa\", Device=\"Android\", Version=\"1\", Token=\"94b8dc154124\"")
            .header("X-Emby-Token", "94b8dc154124")
            .build()
        val text = NetLog.sent(emby, "192.168.1.20:8096", "http/1.1")
        assertFalse(text, text.contains("94b8dc154124"))
        assertTrue(text, text.contains("Client=\"Siansa\""))
        assertTrue(text, text.contains("X-Emby-Token: •••"))
        assertFalse(AppLog.redact("X-Emby-Token: 94b8dc154124 · Host: x").contains("94b8dc154124"))
    }
}
