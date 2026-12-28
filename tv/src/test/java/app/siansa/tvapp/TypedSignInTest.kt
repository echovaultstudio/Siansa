package app.siansa.tvapp

import app.siansa.data.AppSettings
import app.siansa.net.EmbyApi
import app.siansa.net.MusicSource
import app.siansa.net.SourceKind
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The login typed on the TV signs in to every kind of server, each asked in its own way. */
class TypedSignInTest {
    /** Settings of a TV that had a server of another kind before, with [kind]'s typed login in them. */
    private fun typed(kind: SourceKind): AppSettings {
        val before = AppSettings(sourceKind = SourceKind.entries.first { it != kind })
        return typedLogin(kind, " http://192.168.1.10:8096 ", " max ", "sesame")!!.into(before)
    }

    @Test fun theLoginIsForTheKindPicked() {
        for (kind in SourceKind.entries) {
            val s = typed(kind)
            assertEquals(kind, s.sourceKind)
            assertEquals("http://192.168.1.10:8096", s.navidromeUrl)
            assertEquals("max", s.navidromeUser)
            assertEquals("sesame", s.navidromePassword)
            assertTrue("$kind is signed in with it", s.navidromeReady)
        }
    }

    @Test fun eachKindIsAskedItsOwnWay() {
        val login = mapOf(
            SourceKind.OPENSUBSONIC to "/rest/ping",
            SourceKind.JELLYFIN to "/Users/AuthenticateByName",
            SourceKind.EMBY to "/Users/AuthenticateByName",
        )
        for (kind in SourceKind.entries) {
            val asked = mutableListOf<String>()
            val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val path = chain.request().url.encodedPath
                asked += path
                val body = when {
                    path.startsWith("/rest/") -> """{"subsonic-response":{"status":"ok","version":"1.16.1","type":"navidrome"}}"""
                    path == "/Users/AuthenticateByName" -> """{"AccessToken":"t","User":{"Id":"u1"}}"""
                    else -> """{"Version":"10.10"}"""
                }
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(body.toResponseBody("application/json".toMediaType())).build()
            }).build()
            val s = typed(kind)
            val source: MusicSource = if (s.sourceKind.embyLike) EmbyApi(http, { s }, jellyfin = s.sourceKind == SourceKind.JELLYFIN) else SubsonicApi(http) { s }
            runBlocking { source.ping() }
            assertTrue("$kind asked $asked", asked.any { it.startsWith(login.getValue(kind)) })
        }
    }

    @Test fun somethingLeftOutIsNoLogin() {
        for (kind in SourceKind.entries) {
            assertNull(typedLogin(kind, " ", "max", "sesame"))
            assertNull(typedLogin(kind, "http://192.168.1.10", " ", "sesame"))
            assertNotNull(typedLogin(kind, "http://192.168.1.10", "max", "sesame"))
        }
    }

    @Test fun anEmptyPasswordIsAnAccountWithoutOneOnEmbyAndJellyfinOnly() {
        for (kind in SourceKind.entries.filter { it.embyLike }) {
            val s = typedLogin(kind, "http://192.168.1.10", "max", " ")!!.into(AppSettings())
            assertEquals("", s.navidromePassword)
            assertTrue("$kind signs in without a password", s.navidromeReady)
            assertTrue("$kind asks for a password only if there is one", "if your account has one" in typedLoginMissing(kind))
            assertFalse(typedLogin(kind, "http://192.168.1.10", "max", "sesame")!!.noPassword)
        }
        assertNull(typedLogin(SourceKind.OPENSUBSONIC, "http://192.168.1.10", "max", ""))
        assertEquals("Fill in the address, username and password.", typedLoginMissing(SourceKind.OPENSUBSONIC))
    }

    @Test fun theExampleAddressHasTheKindsUsualPort() {
        assertEquals("192.168.1.10:4533", addressExample(SourceKind.OPENSUBSONIC))
        assertEquals("192.168.1.10:8096", addressExample(SourceKind.JELLYFIN))
        assertEquals("192.168.1.10:8096", addressExample(SourceKind.EMBY))
    }
}
