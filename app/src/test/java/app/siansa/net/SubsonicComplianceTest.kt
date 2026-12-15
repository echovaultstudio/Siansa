package app.siansa.net

import app.siansa.data.Album
import app.siansa.data.AppSettings
import app.siansa.data.Song
import kotlinx.coroutines.runBlocking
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Navidrome and OpenSubsonic compliance (issue #206), against a pretend server. */
class SubsonicComplianceTest {
    /** One request as the server saw it: endpoint, method and all parameters (query or form). */
    data class Seen(val endpoint: String, val method: String, val params: List<Pair<String, String>>) {
        fun all(name: String) = params.filter { it.first == name }.map { it.second }
        fun one(name: String) = all(name).firstOrNull()
    }

    private class FakeServer(val answer: (Seen) -> String) {
        val seen = mutableListOf<Seen>()
        val client: OkHttpClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain -> respond(chain.request()) }).build()

        private fun respond(request: Request): Response {
            val endpoint = request.url.pathSegments.last()
            val raw = if (request.method == "POST") Buffer().also { request.body!!.writeTo(it) }.readUtf8() else request.url.encodedQuery.orEmpty()
            val params = raw.split('&').filter { it.contains('=') }.map {
                val (k, v) = it.split('=', limit = 2)
                java.net.URLDecoder.decode(k, "UTF-8") to java.net.URLDecoder.decode(v, "UTF-8")
            }
            val one = Seen(endpoint, request.method, params)
            seen += one
            return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(("""{"subsonic-response":""" + answer(one) + "}").toResponseBody("application/json".toMediaType()))
                .build()
        }
    }

    private val settings = AppSettings(navidromeUrl = "http://nd.local:4533", navidromeUser = "max", navidromePassword = "sesame")

    private fun ok(body: String = "") = """{"status":"ok","version":"1.16.1","openSubsonic":true${if (body.isEmpty()) "" else ",$body"}}"""
    private fun failed(code: Int, message: String) = """{"status":"failed","version":"1.16.1","error":{"code":$code,"message":"$message"}}"""
    private fun extensions(vararg e: Pair<String, String>) =
        ok(""""openSubsonicExtensions":[${e.joinToString(",") { """{"name":"${it.first}","versions":[${it.second}]}""" }}]""")

    private fun api(server: FakeServer) = SubsonicApi(server.client) { settings }

    @Test fun extensionsAreAskedOnceAndRead() = runBlocking {
        val server = FakeServer { if (it.endpoint == "getOpenSubsonicExtensions") extensions("formPost" to "1", "songLyrics" to "1,2") else ok() }
        val api = api(server)
        assertEquals(mapOf("formPost" to listOf(1), "songLyrics" to listOf(1, 2)), api.extensions())
        assertTrue(api.supports("songLyrics", 2))
        assertFalse(api.supports("apiKeyAuthentication"))
        assertEquals(1, server.seen.count { it.endpoint == "getOpenSubsonicExtensions" })
    }

    @Test fun lyricsOnlyUseWhatTheServerHas() = runBlocking {
        val song = Song(id = "s1", title = "T", artist = "A")
        for ((listed, expected) in listOf("" to null, "1" to "plain", "1,2" to "enhanced")) {
            val server = FakeServer {
                when (it.endpoint) {
                    "getOpenSubsonicExtensions" -> if (listed.isEmpty()) extensions() else extensions("songLyrics" to listed)
                    else -> ok()
                }
            }
            api(server).lyrics(song)
            val structured = server.seen.filter { it.endpoint == "getLyricsBySongId" }
            when (expected) {
                null -> assertTrue("no structured lyrics without songLyrics", structured.isEmpty())
                "plain" -> assertEquals(listOf<String?>(null), structured.map { it.one("enhanced") })
                else -> assertEquals(listOf<String?>("true"), structured.map { it.one("enhanced") })
            }
            assertTrue(server.seen.any { it.endpoint == "getLyrics" })
        }
    }

    @Test fun aNewSaltForEveryCall() = runBlocking {
        val server = FakeServer { if (it.endpoint == "getOpenSubsonicExtensions") extensions() else ok() }
        val api = api(server)
        api.ping()
        api.ping()
        val salts = server.seen.filter { it.endpoint == "ping" }.map { it.one("s")!! }
        assertNotEquals(salts[0], salts[1])
        assertTrue(salts.all { it.length >= 6 })
        // Each token is md5(password + its own salt), lowercase hex.
        server.seen.filter { it.endpoint == "ping" }.forEach { seen ->
            val expected = java.security.MessageDigest.getInstance("MD5").digest(("sesame" + seen.one("s")).toByteArray())
                .joinToString("") { "%02x".format(it) }
            assertEquals(expected, seen.one("t"))
        }
    }

    @Test fun songAndCoverAddressesStayTheSame() {
        val api = api(FakeServer { ok() })
        assertEquals(api.coverUrl("al-1", 300), api.coverUrl("al-1", 300))
        assertEquals(api.streamUrl("s1"), api.streamUrl("s1"))
    }

    @Test fun tokenRefusedThenThePasswordIsSent() = runBlocking {
        val server = FakeServer { seen ->
            when {
                seen.endpoint == "getOpenSubsonicExtensions" -> extensions()
                seen.one("t") != null -> failed(41, "Token authentication not supported for LDAP users")
                else -> ok()
            }
        }
        val api = api(server)
        api.ping()
        val pings = server.seen.filter { it.endpoint == "ping" }
        assertEquals(2, pings.size)
        assertEquals("enc:" + "sesame".toByteArray().joinToString("") { "%02x".format(it) }, pings[1].one("p"))
        assertEquals(null, pings[1].one("t"))
        // From then on, straight away, also in song addresses.
        api.ping()
        assertEquals(3, server.seen.count { it.endpoint == "ping" })
        assertTrue(api.streamUrl("s1").contains("p=enc%3A") || api.streamUrl("s1").contains("p=enc:"))
    }

    @Test fun longPlaylistsGoAsAFormPost() = runBlocking {
        val ids = (1..30).map { "song$it" }
        for (formPost in listOf(true, false)) {
            val server = FakeServer {
                when (it.endpoint) {
                    "getOpenSubsonicExtensions" -> if (formPost) extensions("formPost" to "1") else extensions()
                    else -> ok()
                }
            }
            api(server).createPlaylist("Long", ids)
            val create = server.seen.single { it.endpoint == "createPlaylist" }
            assertEquals(if (formPost) "POST" else "GET", create.method)
            assertEquals(ids, create.all("songId"))
            assertEquals("max", create.one("u"))
        }
        // A short one stays a plain GET.
        val server = FakeServer { if (it.endpoint == "getOpenSubsonicExtensions") extensions("formPost" to "1") else ok() }
        api(server).createPlaylist("Short", ids.take(3))
        assertEquals("GET", server.seen.single { it.endpoint == "createPlaylist" }.method)
    }

    @Test fun errorCodesBecomePlainMessages() = runBlocking {
        val server = FakeServer { if (it.endpoint == "getOpenSubsonicExtensions") extensions() else failed(70, "Song not found") }
        try {
            api(server).song("gone")
            fail("expected an error")
        } catch (e: ApiException) {
            assertEquals(70, e.code)
            assertEquals("Not found on your server. It may have been removed.", e.message)
        }
        assertEquals("Wrong username or password for your server.", SubsonicErrors.message(40, "Wrong username or password"))
        assertEquals("Something odd", SubsonicErrors.message(0, "Something odd"))
        assertEquals("Your server refused the request", SubsonicErrors.message(null, null))
    }

    @Test fun listsKeepToTheChosenLibraries() = runBlocking {
        val server = FakeServer { seen ->
            when (seen.endpoint) {
                "getOpenSubsonicExtensions" -> extensions()
                "getStarred2" -> ok(""""starred2":{"song":[{"id":"x${seen.one("musicFolderId")}","title":"t"},{"id":"both","title":"t"}]}""")
                else -> ok()
            }
        }
        val api = api(server).apply { chosenFolders = { setOf("1", "2") } }
        val songs = api.starredSongs()
        assertEquals(listOf("1", "2"), server.seen.filter { it.endpoint == "getStarred2" }.map { it.one("musicFolderId") })
        assertEquals(listOf("x1", "both", "x2"), songs.map { it.id })

        // None chosen: all libraries, no musicFolderId.
        val all = FakeServer { if (it.endpoint == "getOpenSubsonicExtensions") extensions() else ok() }
        api(all).starredSongs()
        assertEquals(listOf<String?>(null), all.seen.filter { it.endpoint == "getStarred2" }.map { it.one("musicFolderId") })
    }

    /** Favourite artists (issue #397): starred by artistId, and read from getStarred2 in each chosen library. */
    @Test fun favouriteArtistsUseTheArtistStar() = runBlocking {
        val server = FakeServer { seen ->
            when (seen.endpoint) {
                "getOpenSubsonicExtensions" -> extensions()
                "getStarred2" -> ok(""""starred2":{"artist":[{"id":"ar${seen.one("musicFolderId")}","name":"N","albumCount":3},{"id":"both","name":"B"}]}""")
                else -> ok()
            }
        }
        val api = api(server).apply { chosenFolders = { setOf("1", "2") } }
        api.starArtist("ar9")
        api.unstarArtist("ar9")
        assertEquals("ar9", server.seen.single { it.endpoint == "star" }.one("artistId"))
        assertEquals(null, server.seen.single { it.endpoint == "star" }.one("id"))
        assertEquals("ar9", server.seen.single { it.endpoint == "unstar" }.one("artistId"))
        val artists = api.starredArtists()
        assertEquals(listOf("ar1", "both", "ar2"), artists.map { it.id })
        assertEquals(3, artists.first().albumCount)
    }

    /** The music source layer (issue #113): sonic matching is offered only when the server has the extension. */
    @Test fun sonicMatchFollowsTheExtension() = runBlocking {
        val with: MusicSource = api(FakeServer { extensions("sonicSimilarity" to "1") })
        assertEquals(true, with.hasSonicMatch())
        val without: MusicSource = api(FakeServer { extensions() })
        assertEquals(false, without.hasSonicMatch())
    }

    @Test fun albumsFromSeveralLibrariesInOneOrder() {
        val a = Album(id = "a", name = "B side", created = "2026-01-01")
        val b = Album(id = "b", name = "a side", created = "2026-03-01")
        assertEquals(listOf("b", "a"), SubsonicApi.mergeAlbumLists("newest", listOf(a, b)).map { it.id })
        assertEquals(listOf("b", "a"), SubsonicApi.mergeAlbumLists("alphabeticalByName", listOf(a, b)).map { it.id })
    }

    /** Navidrome's sonic similarity (OpenSubsonic sonicSimilarity), issue #208. */
    @Test fun sonicMatchesFromNavidrome() = runBlocking {
        val server = FakeServer { seen ->
            when (seen.endpoint) {
                "getSonicSimilarTracks" -> ok(""""sonicMatch":[{"entry":{"id":"s2","title":"Two","artist":"A"},"similarity":0.95},{"entry":{"id":"s3","title":"Three"},"similarity":0.5}]""")
                "findSonicPath" -> ok(""""sonicMatch":[{"entry":{"id":"a","title":"A"},"similarity":1.0},{"entry":{"id":"m","title":"M"},"similarity":0.4},{"entry":{"id":"b","title":"B"},"similarity":0.0}]""")
                else -> extensions("sonicSimilarity" to "1")
            }
        }
        val api = api(server)
        val similar = api.sonicSimilar("s1", 2)
        assertEquals(listOf("s2" to 0.95, "s3" to 0.5), similar.map { it.first.id to it.second })
        assertEquals("2", server.seen.single { it.endpoint == "getSonicSimilarTracks" }.one("count"))
        assertEquals(listOf("a", "m", "b"), api.sonicPath("a", "b", 3).map { it.id })
        val path = server.seen.single { it.endpoint == "findSonicPath" }
        assertEquals(listOf("a", "b", "3"), listOf(path.one("startSongId"), path.one("endSongId"), path.one("count")))
    }

    /** On repeat (issue #495): the songs of the albums played lately, with their play counts and last-played dates. */
    @Test fun recentSongPlaysCarryCountsAndDates() = runBlocking {
        val server = FakeServer {
            when (it.endpoint) {
                "getAlbumList2" -> ok(""""albumList2":{"album":[{"id":"al1","name":"Even in Arcadia","artist":"Sleep Token"}]}""")
                "getAlbum" -> ok(
                    """"album":{"id":"al1","name":"Even in Arcadia","song":[""" +
                        """{"id":"s1","title":"Emergence","playCount":12,"played":"2026-10-20T21:04:22Z"},""" +
                        """{"id":"s2","title":"Caramel"}]}""",
                )
                else -> ok()
            }
        }
        val plays = api(server).recentSongPlays(10)
        assertEquals(listOf("s1", "s2"), plays.map { it.song.id })
        assertEquals(12L, plays[0].playCount)
        assertEquals(java.time.Instant.parse("2026-10-20T21:04:22Z").toEpochMilli(), plays[0].playedAt)
        assertEquals(0L, plays[1].playCount)
        assertEquals(null, plays[1].playedAt)
        assertTrue(server.seen.any { it.endpoint == "getAlbumList2" && it.params.contains("type" to "recent") })
    }

    /** Artist radio from their page: the songs of the artist's albums, with how often each was played. */
    @Test fun artistSongPlaysReadEachOfTheirAlbums() = runBlocking {
        val server = FakeServer {
            when (it.endpoint) {
                "getArtist" -> ok(""""artist":{"id":"ar1","name":"Sleep Token","album":[{"id":"al1","name":"Take Me Back to Eden"},{"id":"al2","name":"Even in Arcadia"}]}""")
                "getAlbum" -> if (it.one("id") == "al1") {
                    ok(""""album":{"id":"al1","name":"Take Me Back to Eden","song":[{"id":"s1","title":"Chokehold","playCount":7}]}""")
                } else {
                    ok(""""album":{"id":"al2","name":"Even in Arcadia","song":[{"id":"s2","title":"Emergence","playCount":12},{"id":"s3","title":"Caramel"}]}""")
                }
                else -> ok()
            }
        }
        val plays = api(server).artistSongPlays("ar1").associate { it.song.id to it.playCount }
        assertEquals(mapOf("s1" to 7L, "s2" to 12L, "s3" to 0L), plays)
        assertEquals("ar1", server.seen.single { it.endpoint == "getArtist" }.one("id"))
    }

    // ---- API keys (issue #493) ----

    private val withKey = settings.copy(navidromeUser = "", navidromePassword = "", navidromeApiKey = "k3y/+1")

    @Test fun authParametersForEachWayOfLoggingIn() {
        val key = SubsonicApi.authQuery(withKey, AuthMethod.API_KEY, "salt", "")
        assertEquals("apiKey=k3y%2F%2B1&v=1.16.1&c=siansa&f=json", key)
        assertEquals("u=max&t=abc&s=salt&v=1.16.1&c=siansa&f=json", SubsonicApi.authQuery(settings, AuthMethod.TOKEN, "salt", "abc"))
        assertEquals("u=max&p=enc:736573616d65&v=1.16.1&c=siansa&f=json", SubsonicApi.authQuery(settings, AuthMethod.PASSWORD, "salt", ""))
    }

    @Test fun theKeyIsUsedOnceTheServerTakesIt() {
        val both = settings.copy(navidromeApiKey = "k3y")
        // Known to take keys: always the key.
        assertEquals(AuthMethod.API_KEY, SubsonicApi.authMethod(both, keySupported = true, passwordOnly = false))
        assertEquals(AuthMethod.API_KEY, SubsonicApi.authMethod(both, keySupported = true, passwordOnly = true))
        // Not known yet, or not taken: the password while there is one.
        assertEquals(AuthMethod.TOKEN, SubsonicApi.authMethod(both, keySupported = null, passwordOnly = false))
        assertEquals(AuthMethod.TOKEN, SubsonicApi.authMethod(both, keySupported = false, passwordOnly = false))
        assertEquals(AuthMethod.PASSWORD, SubsonicApi.authMethod(both, keySupported = false, passwordOnly = true))
        // Only a key: nothing else to send.
        assertEquals(AuthMethod.API_KEY, SubsonicApi.authMethod(withKey, keySupported = null, passwordOnly = false))
        // No key, or a key for Emby (which has its own login): the token.
        assertEquals(AuthMethod.TOKEN, SubsonicApi.authMethod(settings, keySupported = true, passwordOnly = false))
        assertEquals(AuthMethod.TOKEN, SubsonicApi.authMethod(both.copy(sourceKind = SourceKind.EMBY), keySupported = true, passwordOnly = false))
    }

    @Test fun extensionCheckFindsApiKeys() {
        assertTrue(SubsonicApi.takesKeys(mapOf("apiKeyAuthentication" to listOf(1))))
        assertFalse(SubsonicApi.takesKeys(mapOf("formPost" to listOf(1))))
        assertFalse(SubsonicApi.takesKeys(mapOf("apiKeyAuthentication" to listOf(2))))
        assertFalse(SubsonicApi.takesKeys(emptyMap()))
    }

    @Test fun withAKeyEveryRequestSendsItAndNoUser() = runBlocking {
        val server = FakeServer {
            when (it.endpoint) {
                "getOpenSubsonicExtensions" -> extensions("apiKeyAuthentication" to "1")
                "tokenInfo" -> ok(""""tokenInfo":{"username":"max"}""")
                else -> ok()
            }
        }
        val login = settings.copy(navidromeApiKey = "k3y")
        val api = SubsonicApi(server.client) { login }
        api.ping()
        assertTrue(api.takesApiKey())
        assertEquals("max", api.keyUser())
        val calls = server.seen.filter { it.endpoint != "getOpenSubsonicExtensions" }
        assertEquals(listOf("ping", "tokenInfo"), calls.map { it.endpoint })
        for (seen in calls) {
            assertEquals("k3y", seen.one("apiKey"))
            assertEquals(null, seen.one("u"))
            assertEquals(null, seen.one("t"))
            assertEquals(null, seen.one("s"))
            assertEquals(null, seen.one("p"))
        }
        // Song and cover addresses too, once the server is known to take keys.
        val stream = api.streamUrl("s1")
        assertTrue(stream, stream.contains("apiKey=k3y"))
        assertFalse(stream, Regex("[?&][utsp]=").containsMatchIn(stream))
    }

    @Test fun aServerWithoutApiKeysKeepsThePassword() = runBlocking {
        val server = FakeServer { if (it.endpoint == "getOpenSubsonicExtensions") extensions("formPost" to "1") else ok() }
        val api = SubsonicApi(server.client) { settings.copy(navidromeApiKey = "k3y") }
        api.ping()
        assertFalse(api.takesApiKey())
        val ping = server.seen.single { it.endpoint == "ping" }
        assertEquals("max", ping.one("u"))
        assertEquals(null, ping.one("apiKey"))
    }

    @Test fun onlyAKeyAndAServerWithoutApiKeysSaysSoPlainly() = runBlocking {
        val server = FakeServer { if (it.endpoint == "getOpenSubsonicExtensions") extensions("formPost" to "1") else ok() }
        val api = SubsonicApi(server.client) { withKey }
        try {
            api.ping()
            fail("a server without API keys can't be asked with only a key")
        } catch (e: ApiException) {
            assertEquals(SubsonicApi.NO_API_KEYS, e.message)
        }
        assertTrue(server.seen.none { it.endpoint == "ping" })
    }

    @Test fun aWrongKeyIsSaidPlainly() = runBlocking {
        val server = FakeServer {
            if (it.endpoint == "getOpenSubsonicExtensions") extensions("apiKeyAuthentication" to "1") else failed(44, "Invalid API key")
        }
        try {
            SubsonicApi(server.client) { withKey }.ping()
            fail("a wrong key fails")
        } catch (e: ApiException) {
            assertEquals(44, e.code)
            assertEquals("Your server doesn't know this API key.", e.message)
        }
        // No other way of logging in is tried with the key (the token needs the password).
        assertEquals(1, server.seen.count { it.endpoint == "ping" })
    }
}
