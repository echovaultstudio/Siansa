package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.playback.LoudnessSource
import app.siansa.playback.PluginProfiles
import app.siansa.playback.ProfileStore
import app.siansa.playback.measurer
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siansa Beats asked directly (Siansa Dev): its v1 API, the Test and the DJ check. */
class BeatsApiTest {
    private fun caps(api: Int = 1, grids: Int = 1200, loudness: Int = 900, server: String = "navidrome") = BeatsApi.Capabilities.parse(
        AppJson.parseToJsonElement(
            """{"service":"siansa-beats","version":"0.20.0","api":$api,"music_server":{"kind":"$server","set_up":true},
               "features":{"beat_grids":{"available":true,"songs":$grids},"loudness":{"available":true,"songs":$loudness},
               "genres":{"available":true,"styles":80},"similar":{"available":false},"something_new":{"available":true}}}""",
        ) as JsonObject,
    )

    @Test fun thePluginsPathsAreSiansaBeatsOwn() {
        assertEquals("/api/v1/profiles?ids=a,b", BeatsApi.fromPlugin(PluginProfiles.PATH + "?ids=a,b"))
        assertEquals("/api/v1/genre/about?name=Trance", BeatsApi.fromPlugin("/plugins/siansa_beats/api/genre/about?name=Trance"))
        assertEquals("/api/v1/genres?limit=400", BeatsApi.fromPlugin("/plugins/siansa_beats/api/genres?limit=400"))
        assertEquals("/api/v1/bad-blends", BeatsApi.fromPlugin(app.siansa.playback.LastBlend.PATH))
        assertEquals("/api/v1/similar/albums?track_id=t1", BeatsApi.fromPlugin(app.siansa.mix.SimilarPlugin.albumsQuery("t1")))
        assertEquals("/api/v1/similar/artists?artist=Daft+Punk", BeatsApi.fromPlugin(app.siansa.mix.SimilarPlugin.artistsQuery("Daft Punk")))
    }

    @Test fun capabilitiesAreRead() {
        val c = caps()
        assertEquals("0.20.0", c.version)
        assertEquals(1, c.api)
        assertEquals(1200, c.beatGrids)
        assertEquals(900, c.loudness)
        assertTrue(c.genres)
        assertEquals("navidrome", c.musicServer)
        // An empty answer reads as nothing there, not a crash.
        assertEquals(0, BeatsApi.Capabilities.parse(JsonObject(emptyMap())).beatGrids)
    }

    @Test fun theTestSaysWhatsMissing() {
        val ok = ProfileStore.beatsResult(caps(), SourceKind.OPENSUBSONIC)
        assertTrue(ok.message, ok.ok)
        assertTrue(ok.message, "1,200 songs with beat grids" in ok.message)
        assertFalse(ProfileStore.beatsResult(caps(grids = 0), SourceKind.OPENSUBSONIC).ok)
        assertTrue("too old" in ProfileStore.beatsResult(caps(api = 0), SourceKind.OPENSUBSONIC).message)
        val emby = ProfileStore.beatsResult(caps(), SourceKind.EMBY)
        assertFalse(emby.ok)
        assertTrue(emby.message, "doesn't read this Emby server yet" in emby.message)
        // Siansa Beats 0.23 reads Emby and Jellyfin too: working once its numbers are that server's.
        assertTrue(ProfileStore.beatsResult(caps(server = "emby"), SourceKind.EMBY).ok)
        assertTrue(ProfileStore.beatsResult(caps(server = "jellyfin"), SourceKind.JELLYFIN).ok)
    }

    @Test fun profilesComeFromSiansaBeatsWithoutAudioMuse() = runBlocking {
        val settings = AppSettings(beatsUrl = "http://beats:8090", loudnessSource = LoudnessSource.PLUGIN)
        val store = ProfileStore({ error("not asked") }, { settings }, beats = { caps() })
        assertTrue(store.active)
        assertTrue(store.check().ok)
        assertEquals("Siansa Beats", settings.measurer)
        assertEquals("the Siansa plugin", AppSettings(audioMuseUrl = "http://am:8000").measurer)
        assertFalse(ProfileStore({ error("not asked") }, { AppSettings(loudnessSource = LoudnessSource.PLUGIN) }).active)
    }

    @Test fun requestsCarryTheKeyAndErrorsSayWhy() {
        val seen = mutableListOf<okhttp3.Request>()
        val answers = ArrayDeque(listOf(
            200 to """{"service":"siansa-beats","version":"0.20.0","api":1,"features":{"beat_grids":{"available":true,"songs":3}}}""",
            401 to """{"error":"password or API key needed"}""",
            404 to """{"error":"not found"}""",
            200 to "{}",
        ))
        val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            seen += chain.request()
            val (code, body) = answers.removeFirst()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }).build()
        var settings = AppSettings(beatsUrl = "http://beats:8090", beatsKey = "k3y")
        val api = BeatsApi(http) { settings }
        assertEquals(3, runBlocking { api.capabilities() }.beatGrids)  // an older Siansa Beats: no servers to name
        assertEquals("http://beats:8090/api/v1/capabilities", seen[0].url.toString())
        assertEquals("Bearer k3y", seen[0].header("Authorization"))
        val denied = runCatching { runBlocking { api.get("/api/v1/profiles?ids=a") } }.exceptionOrNull()
        assertTrue(denied?.message, denied?.message.orEmpty().contains("API key or password"))
        val old = runCatching { runBlocking { api.get("/api/v1/profiles?ids=a") } }.exceptionOrNull()
        assertTrue(old?.message, old?.message.orEmpty().contains("doesn't have this yet"))
        settings = settings.copy(beatsKey = "")
        runBlocking { api.get("/api/v1/genres") }
        assertEquals(null, seen[3].header("Authorization"))
        settings = AppSettings()
        assertTrue(runCatching { runBlocking { api.get("/api/v1/genres") } }.exceptionOrNull()?.message.orEmpty().contains("isn't set up"))
    }

    private fun server(id: String, kind: String, url: String, user: String, default: Boolean = false) =
        BeatsApi.MusicServer(id, kind, id, url, user, default)

    @Test fun theServerThisAppPlaysFromIsFoundAmongSiansaBeats() {
        val servers = listOf(
            server("main", "navidrome", "http://192.168.1.106:30043", "max", default = true),
            server("navidrome", "navidrome", "http://192.168.1.106:30043", "anna"),
            server("emby", "emby", "http://192.168.1.106:8096", "max"),
        )
        fun pick(kind: SourceKind, url: String, user: String) = BeatsApi.serverFor(servers, kind, url, user)
        assertEquals("emby", pick(SourceKind.EMBY, "https://emby.example.org", "max"))
        assertEquals(null, pick(SourceKind.JELLYFIN, "http://192.168.1.106:8097", "max"))
        // Two users of one Navidrome: by the user, whatever address the phone knows it by.
        assertEquals("navidrome", pick(SourceKind.OPENSUBSONIC, "https://music.example.org", "Anna"))
        assertEquals("main", pick(SourceKind.OPENSUBSONIC, "http://192.168.1.106:30043", "max"))
        // A user Siansa Beats doesn't have: the default one of that server.
        assertEquals("main", pick(SourceKind.OPENSUBSONIC, "http://192.168.1.106:30043", "guest"))
        assertEquals(null, BeatsApi.serverFor(emptyList(), SourceKind.OPENSUBSONIC, "http://x", "max"))
        assertEquals("/api/v1/genre?name=Trance&server=living+room", BeatsApi.withServer("/api/v1/genre?name=Trance", "living room"))
        assertEquals("/api/v1/genres?server=emby", BeatsApi.withServer("/api/v1/genres", "emby"))
    }

    @Test fun everyRequestNamesTheServerOnceItsKnown() {
        val seen = mutableListOf<String>()
        val caps = """{"service":"siansa-beats","version":"0.23.0","api":1,"music_server":{"kind":"KIND","set_up":true,"id":"ID"},
            "servers":[{"id":"main","kind":"navidrome","name":"Navidrome","url":"http://nas:4533","user":"max","default":true,"songs":9},
                       {"id":"emby","kind":"emby","name":"Emby","url":"http://nas:8096","user":"max","default":false,"songs":9}],
            "features":{"beat_grids":{"available":true,"songs":GRIDS}}}"""
        val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val url = chain.request().url
            seen += url.encodedPath + (url.encodedQuery?.let { "?$it" } ?: "")
            val emby = url.queryParameter("server") == "emby"
            val body = if (url.encodedPath.endsWith("/capabilities")) caps.replace("GRIDS", if (emby) "7" else "9")
                .replace("KIND", if (emby) "emby" else "navidrome").replace("\"ID\"", if (emby) "\"emby\"" else "\"main\"") else "{}"
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }).build()
        var settings = AppSettings(beatsUrl = "http://beats:8090", sourceKind = SourceKind.EMBY, navidromeUrl = "http://nas:8096", navidromeUser = "max")
        val api = BeatsApi(http) { settings }
        runBlocking { api.get("/api/v1/profiles?ids=a") }
        runBlocking { api.get("/api/v1/genres") }
        runBlocking { api.post("/api/v1/bad-blends", "{}") }
        // Similar music's server is AudioMuse's own name for one: left as it is.
        runBlocking { api.get("/api/v1/similar/artists?artist=X&server=Home") }
        assertEquals(listOf("/api/v1/capabilities", "/api/v1/profiles?ids=a&server=emby", "/api/v1/genres?server=emby",
            "/api/v1/bad-blends?server=emby", "/api/v1/similar/artists?artist=X&server=Home"), seen)
        // The Test and the DJ check read this server's numbers, not the default's.
        val mine = runBlocking { api.capabilities() }
        assertEquals("emby", mine.musicServer)
        assertEquals(7, mine.beatGrids)
        assertTrue(ProfileStore.beatsResult(mine, SourceKind.EMBY).ok)
        // Another server in the app: looked up again; one Siansa Beats doesn't read is asked without a name.
        seen.clear()
        settings = settings.copy(sourceKind = SourceKind.JELLYFIN)
        runBlocking { api.get("/api/v1/genres") }
        assertEquals(listOf("/api/v1/capabilities", "/api/v1/genres"), seen)
        assertFalse(ProfileStore.beatsResult(runBlocking { api.capabilities() }, SourceKind.JELLYFIN).ok)
        seen.clear()
        settings = settings.copy(sourceKind = SourceKind.OPENSUBSONIC, navidromeUrl = "http://nas:4533")
        runBlocking { api.get("/api/v1/genres") }
        assertEquals(listOf("/api/v1/capabilities", "/api/v1/genres?server=main"), seen)
    }

    /** As the app opens, much of it asks Siansa Beats at once: each asked which server is the app's, all at the same time. */
    @Test fun requestsAtOnceAskWhichServerOnlyOnce() {
        app.siansa.servers.EveryServer.all.forEach { server ->
            val seen = java.util.Collections.synchronizedList(mutableListOf<String>())
            val kind = BeatsApi.kindName(server.kind)
            val caps = """{"service":"siansa-beats","version":"1.9.0","api":1,"music_server":{"kind":"$kind","set_up":true,"id":"main"},
                "servers":[{"id":"main","kind":"$kind","name":"Main","url":"${server.settings.navidromeUrl}","user":"max","default":true,"songs":9}],"features":{}}"""
            var answers = true
            val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val u = chain.request().url
                seen += u.encodedPath + (u.encodedQuery?.let { "?$it" } ?: "")
                val capabilities = u.encodedPath.endsWith("/capabilities")
                if (capabilities) Thread.sleep(100)
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (capabilities && !answers) 503 else 200).message("x")
                    .body((if (capabilities) caps else "{}").toResponseBody("application/json".toMediaType())).build()
            }).build()
            val settings = server.settings.copy(beatsUrl = "http://beats:8090", navidromeUser = "max")
            fun opened(first: suspend (BeatsApi) -> Unit): Int {
                seen.clear()
                val api = BeatsApi(http) { settings }
                runBlocking {
                    launch(start = CoroutineStart.UNDISPATCHED) { first(api) }
                    repeat(7) { launch { api.get("/api/v1/genres?n=$it") } }
                }
                return seen.count { it.endsWith("/capabilities") }
            }
            assertEquals("$server", 1, opened { it.get("/api/v1/genres") })
            assertEquals("$server: each names it", 8, seen.count { "server=main" in it })
            assertEquals("$server: the app's own ask does for them too", 1, opened { it.capabilities() })
            assertEquals("$server", 7, seen.count { "server=main" in it })
            // It can't say: told to all of them as well, not asked for by each in turn.
            answers = false
            assertEquals("$server: no answer", 1, opened { it.get("/api/v1/genres") })
            assertEquals("$server: no answer to the app's own ask", 1, opened { runCatching { it.capabilities() } })
            // One that's called off leaves the others an answer.
            answers = true
            assertEquals("$server: called off", 2, opened { withTimeoutOrNull(20) { it.get("/api/v1/genres") } })
            assertEquals("$server: called off", 7, seen.count { "server=main" in it })
        }
    }

    /** The one that asks is called off while Siansa Beats takes its time: its ask is stopped, and the next one's goes out. */
    @Test fun anAskThatsCalledOffIsStoppedForTheNext() {
        app.siansa.servers.EveryServer.all.forEach { server ->
            val asks = java.util.concurrent.atomic.AtomicInteger()
            val stopped = java.util.concurrent.atomic.AtomicBoolean()
            val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                if (chain.request().url.encodedPath.endsWith("/capabilities") && asks.incrementAndGet() == 1) {
                    val until = System.nanoTime() + 5_000_000_000
                    while (!chain.call().isCanceled() && System.nanoTime() < until) Thread.sleep(5)
                    stopped.set(chain.call().isCanceled())
                    throw java.io.IOException("Canceled")
                }
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("x")
                    .body("{}".toResponseBody("application/json".toMediaType())).build()
            }).build()
            val api = BeatsApi(http) { server.settings.copy(beatsUrl = "http://beats:8090") }
            runBlocking {
                launch(start = CoroutineStart.UNDISPATCHED) { withTimeoutOrNull(50) { api.capabilities() } }
                launch { api.get("/api/v1/genres") }
            }
            assertTrue("$server", stopped.get())
            assertEquals("$server", 2, asks.get())
        }
    }

    /** Siansa Beats can't be asked, long after it last couldn't: that's shared too. What it said before isn't forgotten for it. */
    @Test fun aFailureIsSharedAgainLaterAndForgetsNothing() {
        app.siansa.servers.EveryServer.all.forEach { server ->
            var clock = 1_000_000L
            var answers = false
            val asks = java.util.concurrent.atomic.AtomicInteger()
            val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val capabilities = chain.request().url.encodedPath.endsWith("/capabilities")
                if (capabilities) asks.incrementAndGet()
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (capabilities && !answers) 503 else 200).message("x")
                    .body("{}".toResponseBody("application/json".toMediaType())).build()
            }).build()
            val settings = server.settings.copy(beatsUrl = "http://beats:8090")
            val api = BeatsApi(http, now = { clock }) { settings }
            runBlocking {
                api.get("/api/v1/genres")
                clock += 3_600_000
                asks.set(0)
                runCatching { api.capabilities() }
                repeat(3) { api.get("/api/v1/genres?n=$it") }
                assertEquals("$server", 1, asks.get())
                // One server, which it doesn't name (before 0.23): known still after the next ask fails.
                answers = true
                api.capabilities()
                answers = false
                runCatching { api.capabilities() }
                api.getAs(settings, "/api/v1/mixes")
            }
        }
    }

    /** Kids shown beside the main login, and a Kids album's similar albums were the main login's. */
    @Test fun aShownUsersSongsAreAskedAboutUnderThatUsersLogin() {
        val seen = mutableListOf<String>()
        var version = "0.44.1"
        fun caps() = """{"service":"siansa-beats","version":"$version","api":1,"music_server":{"kind":"navidrome","set_up":true,"id":"main"},
            "servers":[{"id":"main","kind":"navidrome","name":"Navidrome","url":"http://nas:4533","user":"max","default":true,"songs":9},
                       {"id":"kids","kind":"navidrome","name":"Kids","url":"http://nas:4533","user":"kids","default":false,"songs":3}],
            "features":{"beat_grids":{"available":true,"songs":9}}}"""
        val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val url = chain.request().url
            seen += url.encodedPath + (url.encodedQuery?.let { "?$it" } ?: "")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("x")
                .body((if (url.encodedPath.endsWith("/capabilities")) caps() else "{}").toResponseBody("application/json".toMediaType())).build()
        }).build()
        val max = AppSettings(beatsUrl = "http://beats:8090", navidromeUrl = "http://nas:4533", navidromeUser = "max")
        val kids = AppSettings(navidromeUrl = "http://nas:4533", navidromeUser = "kids")  // a shown user has no Siansa Beats of their own
        fun api() = BeatsApi(http, whoseSongs = { ids -> if (ids.any { it.startsWith("k") }) kids else max }) { max }
        val now = api()
        runBlocking { now.get("/api/v1/similar/albums?track_id=k1") }
        runBlocking { now.get("/api/v1/similar/albums?track_id=m1") }
        runBlocking { now.get("/api/v1/similar/artists?artist=Tractor+Ted") }  // no song to go by: the user in use
        runBlocking { now.post("/api/v1/profiles", """{"ids":["k1","k2"]}""") }
        assertEquals(listOf(
            "/api/v1/capabilities", "/api/v1/similar/albums?track_id=k1&server=kids",
            "/api/v1/capabilities", "/api/v1/similar/albums?track_id=m1&server=main",
            "/api/v1/similar/artists?artist=Tractor+Ted&server=main",
            "/api/v1/profiles?server=kids",
        ), seen)
        // Before 0.43 similar albums and artists went on to AudioMuse-AI, whose server names are its own: not named.
        seen.clear(); version = "0.42.3"
        val before = api()
        runBlocking { before.get("/api/v1/similar/albums?track_id=k1") }
        runBlocking { before.get("/api/v1/genres?ids=k1") }
        assertEquals(listOf("/api/v1/capabilities", "/api/v1/similar/albums?track_id=k1", "/api/v1/genres?ids=k1&server=kids"), seen)
        assertTrue(BeatsApi.atLeast("0.44.1", "0.43.0"))
        assertTrue(BeatsApi.atLeast("0.43.0", "0.43.0"))
        assertFalse(BeatsApi.atLeast("0.42.9", "0.43.0"))
        assertFalse(BeatsApi.atLeast("?", "0.43.0"))
        assertEquals(listOf("a", "b", "c"), songIdsInBody("""{"ids":["a","b"],"track_id":"c","limit":5}"""))
    }

    /**
     * Issue #1788: your history is under your own server in Siansa Beats. With your own music hidden and one user shown,
     * a request with no songs goes to that user's server, but the history is asked as yours ([BeatsApi.getAs]).
     */
    @Test fun yourHistoryIsAskedOnYourOwnServerWhoeverIsShown() {
        app.siansa.servers.EveryServer.all.forEach { server ->
            val seen = mutableListOf<String>()
            val kind = BeatsApi.kindName(server.kind)
            val url = server.settings.navidromeUrl
            val caps = """{"service":"siansa-beats","version":"0.53.0","api":1,"music_server":{"kind":"$kind","set_up":true,"id":"main"},
                "servers":[{"id":"main","kind":"$kind","name":"Main","url":"$url","user":"max","default":true,"songs":9},
                           {"id":"kids","kind":"$kind","name":"Kids","url":"$url","user":"kids","default":false,"songs":3}],
                "features":{}}"""
            val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val u = chain.request().url
                seen += u.encodedPath + (u.encodedQuery?.let { "?$it" } ?: "")
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("x")
                    .body((if (u.encodedPath.endsWith("/capabilities")) caps else "{}").toResponseBody("application/json".toMediaType())).build()
            }).build()
            val max = server.settings.copy(beatsUrl = "http://beats:8090")
            val kids = server.settings.copy(navidromeUser = "kids")
            // Your own music hidden, Kids shown: a question with no songs is Kids'.
            val api = BeatsApi(http, whoseSongs = { kids }) { max }
            runBlocking { api.get("/api/v1/genres") }
            assertEquals("$server: a question with no songs", "/api/v1/genres?server=kids", seen.last())
            val history = BeatsHistory({ path -> api.getAs(max, path) }, { max })
            runBlocking { runCatching { history.top("songs", 1, 2, 5) } }
            assertEquals("$server: your history", "/api/v1/listens/top?user=max&kind=songs&from=1&to=2&limit=5&server=main", seen.last())
        }
        // The app asks its history this way.
        val graph = listOf(java.io.File("src/main/java/app/siansa/AppGraph.kt"), java.io.File("app/src/main/java/app/siansa/AppGraph.kt")).first { it.isFile }.readText()
        assertTrue(graph.contains("BeatsHistory({ path -> beats.getAs(settings.current, path) }"))
    }

    /**
     * A shown user is never asked about without their server where Siansa Beats has several: it answered from its
     * default one, and Home showed that user mixes made of the user in use's songs.
     */
    @Test fun aShownUserIsNeverAskedAboutWithoutTheirServer() {
        app.siansa.servers.EveryServer.all.forEach { server ->
            val seen = mutableListOf<String>()
            val kind = BeatsApi.kindName(server.kind)
            val url = server.settings.navidromeUrl
            fun caps(servers: String) = """{"service":"siansa-beats","version":"1.5.3","api":1,"music_server":{"kind":"$kind","set_up":true,"id":"main"},
                "servers":[$servers],"features":{}}"""
            val main = """{"id":"main","kind":"$kind","name":"Main","url":"$url","user":"max","default":true,"songs":9}"""
            val second = """{"id":"second","kind":"$kind","name":"Kids","url":"$url","user":"Kids","default":false,"songs":3}"""
            var answer: String? = caps("$main,$second")
            val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                val u = chain.request().url
                seen += u.encodedPath + (u.encodedQuery?.let { "?$it" } ?: "")
                val capabilities = u.encodedPath.endsWith("/capabilities")
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (capabilities && answer == null) 503 else 200).message("x")
                    .body((if (capabilities) answer ?: "{}" else "{}").toResponseBody("application/json".toMediaType())).build()
            }).build()
            val max = server.settings.copy(beatsUrl = "http://beats:8090", navidromeUser = "max")
            val kids = server.settings.copy(navidromeUser = "kids")
            val mixes = "/api/v1/mixes?user=kids"
            fun asked(): Result<Any> { seen.clear(); return runBlocking { runCatching { BeatsApi(http) { max }.getAs(kids, mixes) } } }

            // Their server is named, whatever the capitals of its login.
            assertTrue("$server: asked", asked().isSuccess)
            assertEquals("$server", listOf("/api/v1/capabilities", "$mixes&server=second"), seen)
            // Siansa Beats couldn't say which servers it has: nothing is asked without one.
            answer = null
            assertEquals("$server", "Siansa Beats didn't say which of its servers is kids's", asked().exceptionOrNull()?.message)
            assertEquals("$server: only the servers were asked for", listOf("/api/v1/capabilities"), seen)
            // It reads no server of theirs (only the main login's): not asked either.
            answer = caps(main.replace("\"$kind\"", "\"other\""))
            assertEquals("$server", "Siansa Beats doesn't read kids's server", asked().exceptionOrNull()?.message)
            assertEquals("$server", listOf("/api/v1/capabilities"), seen)
            // Several servers and none with their login: the default one is someone else's, so nothing is asked.
            answer = caps("$main," + second.replace("\"Kids\"", "\"Ada\""))
            assertEquals("$server", "None of Siansa Beats' servers has kids's login", asked().exceptionOrNull()?.message)
            assertEquals("$server", listOf("/api/v1/capabilities"), seen)
            // What isn't about a shown user still names the nearest server, and keeps it when it can't be looked up again.
            var clock = 1_000_000L
            val plain = BeatsApi(http, whoseSongs = { kids }, now = { clock }) { max }
            fun genres(): List<String> { seen.clear(); runBlocking { plain.get("/api/v1/genres") }; return seen.toList() }
            assertEquals("$server", listOf("/api/v1/capabilities", "/api/v1/genres?server=main"), genres())
            val before = answer
            answer = null
            clock += BeatsApi.AGAIN_MS
            assertEquals("$server: the pick stays", listOf("/api/v1/capabilities", "/api/v1/genres?server=main"), genres())
            assertEquals("$server: not asked again at once", listOf("/api/v1/genres?server=main"), genres())
            answer = before
            // Their server is added to Siansa Beats: found by the same app once a minute has gone by, not at once.
            val same = BeatsApi(http, now = { clock }) { max }
            fun again(): Result<Any> { seen.clear(); return runBlocking { runCatching { same.getAs(kids, mixes) } } }
            assertTrue("$server: refused first", again().isFailure)
            answer = caps("$main,$second")
            assertTrue("$server: not looked up again yet", again().isFailure)
            assertEquals("$server", emptyList<String>(), seen)
            clock += BeatsApi.AGAIN_MS
            assertTrue("$server: found once it's there", again().isSuccess)
            assertEquals("$server", listOf("/api/v1/capabilities", "$mixes&server=second"), seen)
            clock += 10 * BeatsApi.AGAIN_MS
            assertTrue("$server", again().isSuccess)
            assertEquals("$server: theirs is kept", listOf("$mixes&server=second"), seen)
            // One server for everyone who plays from it (one login of Siansa Beats' own): theirs too.
            answer = caps(main)
            assertTrue("$server: one server", asked().isSuccess)
            assertEquals("$server", listOf("/api/v1/capabilities", "$mixes&server=main"), seen)
            // One that names no servers has a single one: asked as it is.
            answer = caps("")
            assertTrue("$server: a single server", asked().isSuccess)
            assertEquals("$server", listOf("/api/v1/capabilities", mixes), seen)
        }
    }
}
