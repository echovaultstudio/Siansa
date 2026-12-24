package app.siansa.net

import app.siansa.data.AppSettings
import app.siansa.data.AppJson
import app.siansa.data.Song
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Jellyfin as a music source (issue #703): the Emby client in its Jellyfin mode, with Jellyfin's own calls. */
class JellyfinApiTest {
    private data class Seen(val method: String, val path: String, val query: Map<String, String>, val auth: String?, val embyHeaders: Boolean, val body: String)

    /** Answers like a Jellyfin server; [answer] gets each request after the login. */
    private class FakeJellyfin(val answer: (Seen) -> Pair<Int, String>) {
        val seen = mutableListOf<Seen>()
        val client: OkHttpClient = OkHttpClient.Builder().addInterceptor(Interceptor { respond(it.request()) }).build()

        private fun respond(request: Request): Response {
            val body = request.body?.let { b -> Buffer().also { b.writeTo(it) }.readUtf8() }.orEmpty()
            val query = (0 until request.url.querySize).associate { request.url.queryParameterName(it) to request.url.queryParameterValue(it).orEmpty() }
            val one = Seen(
                request.method, request.url.encodedPath, query, request.header("Authorization"),
                request.header("X-Emby-Authorization") != null || request.header("X-Emby-Token") != null, body,
            )
            seen += one
            val (code, text) = when (one.path) {
                "/Users/AuthenticateByName" -> 200 to """{"AccessToken":"jt1","User":{"Id":"u1"}}"""
                else -> answer(one)
            }
            return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(text.toResponseBody("application/json".toMediaType())).build()
        }
    }

    private val settings = AppSettings(navidromeUrl = "http://jelly.local:8096", navidromeUser = "max", navidromePassword = "sesame", sourceKind = SourceKind.JELLYFIN)
    private fun api(server: FakeJellyfin) = EmbyApi(server.client, { settings }, jellyfin = true)

    private val songJson = """{"Id":"s1","Name":"Archangel","Type":"Audio","Album":"Untrue","AlbumId":"a1","Artists":["Burial"],
        "ArtistItems":[{"Id":"ar1","Name":"Burial"}],"RunTimeTicks":2410000000,"IndexNumber":2,"UserData":{"IsFavorite":false}}"""

    @Test fun logsInWithTheStandardHeaderOnly() = runBlocking {
        val server = FakeJellyfin { 200 to """{"Items":[$songJson]}""" }
        val a = api(server)
        assertEquals(SourceKind.JELLYFIN, a.kind)
        a.starredSongs()
        val login = server.seen.first { it.path == "/Users/AuthenticateByName" }
        assertTrue(login.auth!!.startsWith("MediaBrowser Client=\"Siansa\""))
        assertFalse(login.auth!!.contains("Token="))
        val list = server.seen.last()
        assertTrue(list.auth!!.startsWith("MediaBrowser ") && list.auth!!.contains("Token=\"jt1\""))
        // Jellyfin 12.0 dropped Emby's headers.
        assertFalse(server.seen.any { it.embyHeaders })
    }

    @Test fun theUsersItemsAreAskedTheJellyfinWay() = runBlocking {
        val server = FakeJellyfin { seen ->
            when (seen.path) {
                "/UserViews" -> 200 to """{"Items":[{"Id":"v1","Name":"Music","CollectionType":"music"},{"Id":"v2","Name":"Films","CollectionType":"movies"}]}"""
                "/Items/s1" -> 200 to songJson
                else -> 200 to """{"Items":[$songJson]}"""
            }
        }
        val a = api(server)
        a.songsPage(0, 50, "lib1")
        val page = server.seen.last()
        assertEquals("/Items", page.path)
        assertEquals("u1", page.query["userId"])
        assertEquals("lib1", page.query["ParentId"])
        assertEquals("Audio", page.query["IncludeItemTypes"])
        assertEquals("Only fields Jellyfin has", EmbyApi.FIELDS, page.query["Fields"])
        assertEquals(listOf("Music"), a.musicFolders().map { it.name })
        assertEquals("u1", server.seen.last().query["userId"])
        assertEquals("Archangel", a.song("s1").title)
        assertEquals("/Items/s1", server.seen.last().path)
        assertEquals("u1", server.seen.last().query["userId"])
    }

    @Test fun addressesCarryApiKey() = runBlocking {
        val server = FakeJellyfin { 200 to """{"Items":[]}""" }
        val a = api(server)
        a.starredSongs()
        val stream = a.streamUrl("s1")
        assertTrue(stream, stream.startsWith("http://jelly.local:8096/Audio/s1/stream?") && stream.contains("ApiKey=jt1"))
        assertFalse(stream.contains("api_key"))
        assertTrue(a.coverUrl("al-a1", 300).contains("/Items/a1/Images/Primary?") && a.coverUrl("a1", 300).contains("ApiKey=jt1"))
    }

    @Test fun favouritesAndPlaysUseTheUserCalls() = runBlocking {
        val server = FakeJellyfin { 200 to "" }
        val a = api(server)
        a.star("s1")
        assertEquals("POST", server.seen.last().method)
        assertEquals("/UserFavoriteItems/s1", server.seen.last().path)
        assertEquals("u1", server.seen.last().query["userId"])
        a.unstar("s1")
        assertEquals("DELETE", server.seen.last().method)
        a.scrobble("s1", submission = true, timeMs = 1_700_000_000_000L)
        val played = server.seen.last()
        assertEquals("/UserPlayedItems/s1", played.path)
        assertEquals("2023-11-14T22:13:20Z", played.query["datePlayed"])
        // Now playing: the song is its own media source.
        a.scrobble("s1", submission = false, timeMs = null)
        val playing = AppJson.parseToJsonElement(server.seen.last().body) as JsonObject
        assertEquals("/Sessions/Playing", server.seen.last().path)
        assertEquals("s1", playing.str("MediaSourceId"))
    }

    @Test fun lyricsComeFromTheirOwnCall() = runBlocking {
        val server = FakeJellyfin { seen ->
            if (seen.path == "/Audio/s1/Lyrics") 200 to """{"Metadata":{},"Lyrics":[{"Text":"First line","Start":0},{"Text":"Second line","Start":52000000}]}"""
            else 404 to ""
        }
        val a = api(server)
        val lyrics = a.lyrics(Song(id = "s1", title = "Archangel"))!!
        assertTrue(lyrics.synced)
        assertEquals(listOf(0L, 5200L), lyrics.lines.map { it.startMs })
        assertEquals("Second line", lyrics.lines[1].text)
        // A song without lyrics: Jellyfin answers 404.
        assertNull(a.lyrics(Song(id = "s2", title = "Ghost Hardware")))
    }

    @Test fun plainLyricsHaveNoTimes() {
        val o = AppJson.parseToJsonElement("""{"Lyrics":[{"Text":"One"},{"Text":"Two"}]}""") as JsonObject
        val lyrics = EmbyApi.readJellyfinLyrics(o)!!
        assertFalse(lyrics.synced)
        assertEquals(listOf<Long?>(null, null), lyrics.lines.map { it.startMs })
        assertNull(EmbyApi.readJellyfinLyrics(AppJson.parseToJsonElement("""{"Lyrics":[]}""") as JsonObject))
    }

    @Test fun playlistsAreMadeAndRenamedTheJellyfinWay() = runBlocking {
        val server = FakeJellyfin { seen -> if (seen.path == "/Playlists" && seen.method == "POST") 200 to """{"Id":"p9"}""" else 200 to "" }
        val a = api(server)
        assertEquals("p9", a.createPlaylist("Night", listOf("s1", "s2"))?.id)
        val made = AppJson.parseToJsonElement(server.seen.last().body) as JsonObject
        assertEquals("Night", made.str("Name"))
        assertEquals("u1", made.str("UserId"))
        assertEquals(2, (made["Ids"] as kotlinx.serialization.json.JsonArray).size)
        a.renamePlaylist("p9", "Late night")
        val rename = server.seen.last { it.method == "POST" }
        assertEquals("/Playlists/p9", rename.path)
        assertEquals("Late night", (AppJson.parseToJsonElement(rename.body) as JsonObject).str("Name"))
    }

    /** Jellyfin 12 and Emby 4.10 can put a playlist's old name back right after songs were removed: it's renamed again. */
    @Test fun aRenameTheServerUndoesIsSentAgain() = runBlocking {
        var renames = 0
        val server = FakeJellyfin { seen ->
            when {
                seen.path == "/Playlists/p9" && seen.method == "POST" -> { renames++; 204 to "" }
                seen.path == "/Items/p9" -> 200 to """{"Id":"p9","Name":"${if (renames < 2) "Night" else "Late night"}"}"""
                else -> 200 to ""
            }
        }
        api(server).renamePlaylist("p9", "Late night")
        assertEquals(2, renames)
    }

    @Test fun theConnectionTestNamesJellyfin() = runBlocking {
        val server = FakeJellyfin { seen -> if (seen.path == "/System/Info/Public") 200 to """{"ProductName":"Jellyfin Server","Version":"12.0.1"}""" else 200 to "" }
        assertEquals("Jellyfin Server 12.0.1", api(server).ping())
    }

    @Test fun behindAProxyLoginTheProxyKeepsTheAuthorizationHeader() = runBlocking {
        val server = FakeJellyfin { 200 to """{"Items":[]}""" }
        val proxied = settings.copy(proxyUser = "gate", proxyPassword = "pw")
        EmbyApi(server.client, { proxied }, jellyfin = true).starredSongs()
        val list = server.seen.last()
        // Left free for the proxy's Basic login (added by the app's HTTP client); the token goes as ApiKey instead.
        assertNull(list.auth)
        assertTrue(list.embyHeaders)
        assertEquals("jt1", list.query["ApiKey"])
        assertEquals("u1", list.query["userId"])
    }

    // ---- Quick Connect: a code approved in Jellyfin on another device, and the token it gives this phone ----

    @Test fun quickConnectShowsACodeAndKeepsTheTokenItGives() = runBlocking {
        var asked = 0
        val server = FakeJellyfin { seen ->
            when (seen.path) {
                "/QuickConnect/Enabled" -> 200 to "true"
                "/QuickConnect/Initiate" -> 200 to """{"Secret":"s3cr3t","Code":"482913","Authenticated":false}"""
                "/QuickConnect/Connect" -> { asked++; 200 to """{"Secret":"${seen.query["secret"]}","Authenticated":${asked >= 2}}""" }
                "/Users/AuthenticateWithQuickConnect" -> 200 to """{"AccessToken":"qc-token","User":{"Id":"u7","Name":"Max"}}"""
                else -> 404 to ""
            }
        }
        val a = EmbyApi(server.client, { settings.copy(navidromeUser = "", navidromePassword = "") }, deviceId = { "phone-1" }, jellyfin = true)
        assertTrue(a.quickConnectOn())
        val code = a.quickConnectStart()
        assertEquals(EmbyApi.QuickConnectCode("482913", "s3cr3t"), code)
        assertFalse(a.quickConnectApproved(code.secret))
        assertTrue(a.quickConnectApproved(code.secret))
        assertEquals(EmbyApi.QuickConnectLogin("Max", "qc-token"), a.quickConnectFinish(code.secret))
        val start = server.seen.first { it.path == "/QuickConnect/Initiate" }
        assertEquals("POST", start.method)
        assertTrue(start.auth!!.contains("DeviceId=\"phone-1\"") && !start.auth!!.contains("Token="))  // the token is this phone's
        assertTrue(server.seen.first { it.path == "/Users/AuthenticateWithQuickConnect" }.body.contains("\"Secret\":\"s3cr3t\""))
        assertFalse(server.seen.any { it.path == "/Users/AuthenticateByName" })
    }

    @Test fun anOpenSubsonicKeyLeftOverIsNoQuickConnectSignIn() = runBlocking {
        // A server once set up as OpenSubsonic with an API key, now Jellyfin with a password: the password is used.
        val server = FakeJellyfin { 200 to """{"Items":[$songJson]}""" }
        val switched = settings.copy(navidromeApiKey = "navidrome-key")
        assertFalse(switched.hasQuickConnect)
        EmbyApi(server.client, { switched }, jellyfin = true).starredSongs()
        assertTrue(server.seen.any { it.path == "/Users/AuthenticateByName" })
        assertFalse(server.seen.any { it.path == "/Users/Me" })
    }

    @Test fun otherTroubleIsNotCalledQuickConnectOff() = runBlocking {
        val server = FakeJellyfin { 500 to "boom" }
        val a = api(server)
        assertEquals("Jellyfin answered HTTP 500", runCatching { a.quickConnectOn() }.exceptionOrNull()?.message)
        assertEquals("Jellyfin answered HTTP 500", runCatching { a.quickConnectStart() }.exceptionOrNull()?.message)
    }

    @Test fun quickConnectOffSaysWhereToTurnItOn() = runBlocking {
        val server = FakeJellyfin { seen -> if (seen.path == "/QuickConnect/Enabled") 200 to "false" else 401 to "Quick connect is disabled" }
        val a = api(server)
        assertFalse(a.quickConnectOn())
        assertEquals(EmbyApi.QUICK_CONNECT_OFF, runCatching { a.quickConnectStart() }.exceptionOrNull()?.message)
    }

    @Test fun aQuickConnectTokenIsUsedWithoutAPassword() = runBlocking {
        val server = FakeJellyfin { seen ->
            when (seen.path) {
                "/Users/Me" -> 200 to """{"Id":"u7","Name":"Max"}"""
                else -> 200 to """{"Items":[$songJson]}"""
            }
        }
        val signedIn = settings.copy(navidromeUser = "Max", navidromePassword = "", jellyfinToken = "qc-token")
        assertTrue(signedIn.hasQuickConnect && signedIn.navidromeReady && !signedIn.hasApiKey)
        EmbyApi(server.client, { signedIn }, jellyfin = true).songsPage(0, 50, "lib1")
        assertFalse(server.seen.any { it.path == "/Users/AuthenticateByName" })
        val page = server.seen.last()
        assertTrue(page.auth!!.contains("Token=\"qc-token\""))
        assertEquals("u7", page.query["userId"])
    }

    @Test fun aQuickConnectTokenJellyfinNoLongerTakesAsksToSignInAgain() = runBlocking {
        val server = FakeJellyfin { 401 to "" }
        val signedIn = settings.copy(navidromeUser = "Max", navidromePassword = "", jellyfinToken = "gone")
        val message = runCatching { EmbyApi(server.client, { signedIn }, jellyfin = true).starredSongs() }.exceptionOrNull()?.message
        assertEquals(EmbyApi.QUICK_CONNECT_AGAIN, message)
        assertFalse(server.seen.any { it.path == "/Users/AuthenticateByName" })
    }

    @Test fun aTokenIsKeptOnlyForTheServerItCameFrom() {
        assertTrue(app.siansa.ui.sameServer("http://jelly.local:8096/", "http://jelly.local:8096"))
        assertTrue(app.siansa.ui.sameServer("http://Jelly.local:8096", "http://jelly.local:8096"))
        assertFalse(app.siansa.ui.sameServer("http://other.local:8096", "http://jelly.local:8096"))
        assertFalse(app.siansa.ui.sameServer("", "http://jelly.local:8096"))
    }

    @Test fun onlyJellyfinHasQuickConnect() = runBlocking {
        val emby = settings.copy(sourceKind = SourceKind.EMBY, jellyfinToken = "x", navidromePassword = "")
        assertFalse(emby.hasQuickConnect)
        assertFalse(emby.navidromeReady)
        val server = FakeJellyfin { 200 to "true" }
        assertFalse(EmbyApi(server.client, { emby }).quickConnectOn())
        assertTrue(server.seen.isEmpty())
    }
}
