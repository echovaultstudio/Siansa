package app.siansa.servers

import app.siansa.data.AppSettings
import app.siansa.data.Song
import app.siansa.net.ApiException
import app.siansa.net.EmbyApi
import app.siansa.net.MusicSource
import app.siansa.net.SourceKind
import app.siansa.net.SubsonicApi
import app.siansa.playback.songCacheKey
import app.siansa.playback.streamSongId
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Siansa's own server code against real Navidrome, Emby and Jellyfin servers holding the same small library
 * (scripts/servers/: start.sh and library.py), so code written with one server in mind is checked on the others
 * (issue #903). Every test runs once per server. They're skipped unless SIANSA_TEST_SERVERS names the servers
 * (`navidrome=http://…,emby=…,jellyfin=…`) and SIANSA_TEST_LIBRARY points at library.json: CI's Servers workflow
 * sets both. To run them at home: `scripts/servers/start.sh`, then the environment it prints, then
 * `gradle :app:testDebugUnitTest --tests 'app.siansa.servers.RealServersTest'`.
 */
@RunWith(Parameterized::class)
class RealServersTest(private val server: String) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}")
        fun servers() = listOf("navidrome", "emby", "jellyfin")

        private val addresses: Map<String, String> = System.getenv("SIANSA_TEST_SERVERS").orEmpty().split(',')
            .mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() } }
            .toMap()

        /** What library.py made: each song's title, tags, length and file size. */
        private val library: List<JsonObject> by lazy {
            Json.parseToJsonElement(File(System.getenv("SIANSA_TEST_LIBRARY")).readText())
                .jsonObject["songs"]!!.jsonArray.map { it.jsonObject }
        }

        private val http = OkHttpClient.Builder().readTimeout(30, TimeUnit.SECONDS).build()

        /** One client per server for the whole run, as the app has: Emby and Jellyfin log in once. */
        private val clients = mutableMapOf<String, MusicSource>()
    }

    private fun source(): MusicSource {
        val url = addresses[server]
        assumeTrue("$server isn't running (set SIANSA_TEST_SERVERS)", url != null && System.getenv("SIANSA_TEST_LIBRARY") != null)
        return clients.getOrPut(server) {
            val kind = when (server) {
                "emby" -> SourceKind.EMBY
                "jellyfin" -> SourceKind.JELLYFIN
                else -> SourceKind.OPENSUBSONIC
            }
            val settings = AppSettings(navidromeUrl = url!!, navidromeUser = "max", navidromePassword = "sesame", sourceKind = kind)
            if (kind.embyLike) EmbyApi(http, { settings }, jellyfin = kind == SourceKind.JELLYFIN) else SubsonicApi(http) { settings }
        }
    }

    private fun expected(title: String) = library.first { it.text("title") == title }
    private fun JsonObject.text(key: String) = this[key]!!.jsonPrimitive.content
    private fun JsonObject.number(key: String) = this[key]!!.jsonPrimitive.int

    private suspend fun allSongs(): List<Song> = source().songsPage(0, 500)
    private suspend fun song(title: String): Song = allSongs().firstOrNull { it.title == title } ?: error("$server has no song \"$title\"")

    private fun get(url: String, range: String? = null) =
        http.newCall(Request.Builder().url(url).apply { range?.let { header("Range", it) } }.build()).execute()

    @Test fun answers() = runBlocking {
        source().ping()
        assertTrue("$server lists its music folders", source().musicFolders().isNotEmpty())
    }

    /** Emby and Jellyfin accounts can have no password: an empty one signs them in, and only them. */
    @Test fun anAccountWithoutAPasswordSignsIn() = runBlocking {
        val kind = source().kind
        assumeTrue("$server accounts always have a password", kind.embyLike)
        fun login(user: String) = EmbyApi(http, { AppSettings(navidromeUrl = addresses[server]!!, navidromeUser = user, sourceKind = kind) }, jellyfin = kind == SourceKind.JELLYFIN)
        login("guest").ping()
        val refused = runCatching { login("max").ping() }.exceptionOrNull()
        assertTrue("$server: an account with a password isn't signed in without it: $refused", refused is ApiException)
    }

    @Test fun everySongIsInTheLibraryWithItsTags() = runBlocking {
        val songs = allSongs()
        assertEquals("$server: songs", library.map { it.text("title") }.sorted(), songs.map { it.title }.sorted())
        songs.forEach { s ->
            val e = expected(s.title)
            assertEquals("$server ${s.title}: artist", e.text("artist"), s.artist)
            assertEquals("$server ${s.title}: album", e.text("album"), s.album)
            assertEquals("$server ${s.title}: track", e.number("track"), s.track)
            assertEquals("$server ${s.title}: disc", e.number("disc"), s.disc ?: 1)
            assertEquals("$server ${s.title}: year", e.number("year"), s.year)
            assertEquals("$server ${s.title}: genre", e.text("genre"), s.genre)
            assertTrue("$server ${s.title}: ${s.durationSec}s long, should be ${e.number("seconds")}s", abs(s.durationSec - e.number("seconds")) <= 1)
            assertNotNull("$server ${s.title}: album id", s.albumId)
        }
    }

    @Test fun albumsHoldTheirSongsInOrder() = runBlocking {
        val albums = source().albums("alphabeticalByName", 50, 0)
        assertEquals("$server: albums", library.map { it.text("album") }.distinct().sorted(), albums.map { it.name }.sorted())
        val discs = source().album(albums.first { it.name == "Two Discs" }.id)
        assertEquals("$server: Two Discs in order", listOf("Upstairs", "Landing", "Downstairs"), discs.songs.map { it.title })
        assertEquals("$server: Two Discs' discs", listOf(1, 1, 2), discs.songs.map { it.disc ?: 1 })
        val mixed = albums.first { it.name == "Mixed Bag" }
        assertEquals("$server: the compilation's album artist", "Various Artists", mixed.artist)
        assertEquals("$server: the compilation's songs", listOf("Aurora Test", "Cleo Sample"), source().album(mixed.id).songs.map { it.artist })
    }

    @Test fun artistsHaveTheirAlbums() = runBlocking {
        val artists = source().artists()
        listOf("Aurora Test", "Bram Example", "Cleo Sample").forEach { name ->
            assertTrue("$server lists $name: ${artists.map { it.name }}", artists.any { it.name == name })
        }
        val aurora = source().artist(artists.first { it.name == "Aurora Test" }.id)
        assertTrue("$server: Aurora Test's albums ${aurora.albums.map { it.name }}", aurora.albums.any { it.name == "First Light" })
    }

    @Test fun searchFindsSongsAlbumsAndArtists() = runBlocking {
        assertTrue("$server: search for a song", source().search("Morning Tone").songs.any { it.title == "Morning Tone" })
        assertTrue("$server: search for an album", source().search("First Light").albums.any { it.name == "First Light" })
        assertTrue("$server: search for an artist", source().search("Bram Example").artists.any { it.name == "Bram Example" })
    }

    @Test fun everySongStreamsWholeAndCanBeSeekedInto() = runBlocking {
        allSongs().forEach { s ->
            val url = source().streamUrl(s.id)
            // The player, downloads and the song cache all find the song from its address (issue #903).
            assertEquals("$server ${s.title}: the song in its address", s.id, streamSongId(url))
            assertTrue("$server ${s.title}: cache key ${songCacheKey(url)}", songCacheKey(url).startsWith("song:${s.id}:"))
            val size = get(url).use { r ->
                assertEquals("$server ${s.title}: stream", 200, r.code)
                r.body!!.bytes().size.toLong()
            }
            assertEquals("$server ${s.title}: the whole file", expected(s.title)["bytes"]!!.jsonPrimitive.long, size)
            // Seeking into a song that isn't loaded yet asks for part of the file.
            get(url, "bytes=1000-1999").use { r ->
                assertEquals("$server ${s.title}: part of the file", 206, r.code)
                assertEquals("$server ${s.title}: the part's size", 1000, r.body!!.bytes().size)
            }
        }
    }

    /** Covers as cover.jpg (First Light), folder.jpg (Two Discs) and only inside the files (Mixed Bag). */
    @Test fun albumCoversShowHoweverTheyAreKept() = runBlocking {
        val albums = source().albums("alphabeticalByName", 50, 0)
        val missing = mapOf("First Light" to "cover.jpg", "Two Discs" to "folder.jpg", "Mixed Bag" to "the files").mapNotNull { (name, how) ->
            val album = albums.first { it.name == name }
            get(source().coverUrl(album.coverArt ?: album.id, 300)).use { r ->
                val type = r.header("Content-Type").orEmpty()
                if (r.code == 200 && type.startsWith("image/")) null else "$name's cover (in $how): ${r.code} $type"
            }
        }
        assertEquals("$server: covers", emptyList<String>(), missing)
    }

    /**
     * What the phone's cover cache relies on. A cover the server has can be told from its stand-in
     * for one it hasn't: Navidrome sends its placeholder as a picture marked "don't keep" with no version, which the
     * app shows but never keeps (StandIns); Emby and Jellyfin say 404. And a changed cover can be noticed: Navidrome
     * answers "still this one" (304) to the version it gave, Emby and Jellyfin give each picture a tag.
     */
    @Test fun aCoverTheServerHasIsToldFromItsStandIn() = runBlocking {
        val albums = source().albums("alphabeticalByName", 50, 0)
        val real = albums.first { it.name == "First Light" }
        val bare = albums.first { it.name == "Loose Ends" }
        val address = source().coverUrl(real.coverArt ?: real.id, 300)
        assertEquals("$server: the cover's id and size are read from its address",
            app.siansa.covers.CoverAddress(real.coverArt ?: real.id, 300), app.siansa.covers.CoverAddress.of(address))
        get(address).use { r ->
            assertEquals(200, r.code)
            assertTrue("$server: a real cover isn't taken for a stand-in", !app.siansa.covers.StandIns.isStandIn(r))
        }
        if (server == "navidrome") {
            // The versionless id the app makes for a song without a picture id.
            get(source().coverUrl("al-${bare.id}", 300)).use { r ->
                assertEquals(200, r.code)
                assertTrue("navidrome: its placeholder is a stand-in (${r.header("Cache-Control")}, ETag ${r.header("ETag")})",
                    app.siansa.covers.StandIns.isStandIn(r))
                val bytes = r.body!!.bytes()
                assertTrue("navidrome: its placeholder is one the app knows (${bytes.size} bytes, ${app.siansa.covers.StandIns.sha256(bytes)})",
                    app.siansa.covers.StandIns.known(bytes.size.toLong()) { app.siansa.covers.StandIns.sha256(bytes) })
            }
            val versionless = source().coverUrl("al-${real.id}", 300)
            val etag = get(versionless).use { r ->
                assertTrue("navidrome: a real cover without a version isn't a stand-in", !app.siansa.covers.StandIns.isStandIn(r))
                r.header("ETag") ?: error("navidrome gave the cover no ETag")
            }
            http.newCall(Request.Builder().url(versionless).header("If-None-Match", etag).build()).execute().use { r ->
                assertEquals("navidrome: asked with the version it gave, it says the cover is the same", 304, r.code)
            }
        } else {
            // (Unless the server found the album a picture of its own somewhere.)
            if (bare.coverArt == null) get(source().coverUrl(bare.id, 300)).use { r ->
                assertTrue("$server: a missing picture is an error (${r.code}), never a picture to keep", r.code >= 400)
            }
        }
    }

    /** The player's and lock screen's picture of a song, for each way its album keeps its cover. */
    @Test fun songCoversShowHoweverTheAlbumKeepsIt() = runBlocking {
        val missing = listOf("Morning Tone", "Upstairs", "Shared Room").mapNotNull { title ->
            val s = song(title)
            val id = s.coverArt ?: return@mapNotNull "$title: no picture id"
            get(source().coverUrl(id, 300)).use { r ->
                val type = r.header("Content-Type").orEmpty()
                if (r.code == 200 && type.startsWith("image/")) null else "$title (${s.album}): ${r.code} $type"
            }
        }
        assertEquals("$server: song covers", emptyList<String>(), missing)
    }

    @Test fun syncedLyricsAreRead() = runBlocking {
        val lyrics = source().lyrics(song("Second Glow"))
        assertNotNull("$server: lyrics for Second Glow (from its .lrc)", lyrics)
        assertTrue("$server: synced", lyrics!!.synced)
        assertEquals("$server: lines", listOf("The first line", "The second line", "The last line"), lyrics.lines.map { it.text })
        assertEquals("$server: timing", listOf(1000L, 10_000L, 20_000L), lyrics.lines.map { it.startMs })
    }

    @Test fun favouritesAreSavedAndRemoved() = runBlocking {
        val s = song("Late Bloom")
        source().star(s.id)
        assertTrue("$server: favourite song", source().starredSongs().any { it.id == s.id })
        source().unstar(s.id)
        assertFalse("$server: favourite song removed", source().starredSongs().any { it.id == s.id })
        val album = s.albumId!!
        source().starAlbum(album)
        assertTrue("$server: favourite album", source().starredAlbums().any { it.id == album })
        source().unstarAlbum(album)
        assertFalse("$server: favourite album removed", source().starredAlbums().any { it.id == album })
        val artist = source().artists().first { it.name == "Cleo Sample" }.id
        source().starArtist(artist)
        assertTrue("$server: favourite artist", source().starredArtists().any { it.id == artist })
        source().unstarArtist(artist)
        assertFalse("$server: favourite artist removed", source().starredArtists().any { it.id == artist })
    }

    @Test fun playlistsAreMadeAndChanged() = runBlocking {
        val a = song("Morning Tone")
        val b = song("Upstairs")
        val c = song("Open Door")
        val made = source().createPlaylist("CI list", listOf(a.id, b.id))
        val id = made?.id ?: source().playlists().first { it.name == "CI list" }.id
        assertEquals("$server: new playlist", listOf(a.id, b.id), source().playlist(id).songs.map { it.id })
        source().addToPlaylist(id, listOf(c.id))
        assertEquals("$server: song added", listOf(a.id, b.id, c.id), source().playlist(id).songs.map { it.id })
        source().removeFromPlaylist(id, listOf(0))
        assertEquals("$server: first song removed", listOf(b.id, c.id), source().playlist(id).songs.map { it.id })
        source().renamePlaylist(id, "CI renamed")
        // Jellyfin can apply a rename a moment after answering (a refresh after the removal can still show the old name).
        var name = source().playlist(id).playlist.name
        repeat(20) { if (name != "CI renamed") { Thread.sleep(500); name = source().playlist(id).playlist.name } }
        assertEquals("$server: renamed", "CI renamed", name)
    }

    /** Issue #1235: a song added again is in the playlist twice, and the app counts it so from the server's answer. */
    @Test fun aSongAddedAgainIsCounted() = runBlocking {
        val a = song("Morning Tone")
        val made = source().createPlaylist("CI twice", listOf(a.id))
        val id = made?.id ?: source().playlists().first { it.name == "CI twice" }.id
        val adding = listOf(a)
        val before = source().playlist(id).songs.map { it.id }
        assertEquals("$server: in it once, but it holds $before", 1, app.siansa.data.PlaylistDuplicates.count(before, adding))
        source().addToPlaylist(id, listOf(a.id))
        var after = source().playlist(id).songs.map { it.id }
        // Emby can answer before its list has the song: asked again for a moment, as with a new name above.
        if (server != "jellyfin") repeat(20) { if (after.size < 2) { Thread.sleep(500); after = source().playlist(id).songs.map { it.id } } }
        println("$server: after adding the song again, the playlist holds $after")
        // Navidrome and Emby keep it twice; an older Jellyfin (10.10) keeps each song once, and the app says so after
        // Add again. Either way the badge counts what the server lists.
        if (server != "jellyfin") assertEquals("$server: added again, but it holds $after", listOf(a.id, a.id), after)
        else assertTrue("$server: holds $after", after == listOf(a.id) || after == listOf(a.id, a.id))
        assertEquals("$server: counted as listed", after.count { it == a.id }, app.siansa.data.PlaylistDuplicates.count(after, adding))
        val said = app.siansa.data.PlaylistDuplicates.notAddedAgain(before, after, adding, server, "CI twice")
        assertEquals("$server: said only when not added again", after.size == 1, said != null)
    }

    @Test fun playsAreReported() = runBlocking {
        val s = song("Landing")
        source().scrobble(s.id, submission = false)
        source().playbackProgress(s.id, 10_000, paused = false)
        source().playbackStopped(s.id, 30_000)
        source().scrobble(s.id, submission = true, timeMs = System.currentTimeMillis())
        assertEquals("$server: the song by its id", s.title, source().song(s.id).title)
    }

    /** The artist page's radio (#1756): a song played on the server comes back among its artist's songs with a count. */
    @Test fun anArtistsPlayedSongsCarryTheirCounts() = runBlocking {
        val s = song("Landing")
        source().scrobble(s.id, submission = true, timeMs = System.currentTimeMillis())
        val artistId = s.artistId ?: source().artists().first { it.name == s.artist }.id
        val plays = source().artistSongPlays(artistId)
        val landing = plays.firstOrNull { it.song.title == "Landing" }
        assertTrue("$server: Landing among ${s.artist}'s played songs ${plays.map { it.song.title to it.playCount }}", landing != null && landing.playCount >= 1)
    }

    /** What the library keeps of each song besides its tags: its file type, when it was added, how often and when last it was played. */
    @Test fun everySongSaysWhenItWasAddedAndPlayed() = runBlocking {
        val began = System.currentTimeMillis()
        source().scrobble(song("Landing").id, submission = true, timeMs = began)
        val songs = allSongs()
        songs.forEach { s ->
            assertNotNull("$server ${s.title}: file type", s.suffix)
            assertTrue("$server ${s.title}: date added", (app.siansa.data.SongFactsCache[s.id]?.addedAt ?: 0) > 0)
        }
        val landing = app.siansa.data.SongFactsCache[songs.first { it.title == "Landing" }.id]!!
        assertTrue("$server: Landing's plays, $landing", landing.plays >= 1)
        assertTrue("$server: Landing was played just now, $landing", abs(landing.playedAt - began) < 10 * 60_000)
    }

    /** Star ratings (issue #1043): kept by Navidrome, read back with the song's details, and taken off with 0. */
    @Test fun starRatingsAreKeptWhereTheServerHasThem() = runBlocking {
        val source = source()
        assertEquals("$server keeps ratings", server == "navidrome", source.keepsRatings)
        assumeTrue("$server has no five-star rating", source.keepsRatings)
        val s = song("Morning Tone")
        source.setRating(s.id, 4)
        assertEquals("$server: rated", 4, source.songDetails(s.id).userRating)
        source.setRating(s.id, 1)
        assertEquals("$server: rated again", 1, source.songDetails(s.id).userRating)
        source.setRating(s.id, 0)
        assertEquals("$server: the rating taken off", null, source.songDetails(s.id).userRating)
    }

    /** An album's star rating (issue #1334): kept by Navidrome with OpenSubsonic's setRating, read back with the album. */
    @Test fun albumRatingsAreKeptWhereTheServerHasThem() = runBlocking {
        val source = source()
        assumeTrue("$server has no five-star rating", source.keepsRatings)
        val album = source.albums("alphabeticalByName", 50, 0).first { it.name == "Two Discs" }
        source.setRating(album.id, 3)
        assertEquals("$server: the album rated", 3, source.album(album.id).album.userRating)
        source.setRating(album.id, 0)
        assertEquals("$server: the album's rating taken off", null, source.album(album.id).album.userRating)
    }

    /**
     * Jellyfin's Quick Connect: a code approved by the user (here through Jellyfin's own API, as their other device
     * would), then the phone's own token plays the library with no password.
     */
    @Test fun jellyfinSignsInWithQuickConnect() = runBlocking {
        assumeTrue("Quick Connect is Jellyfin's", server == "jellyfin")
        source()
        val url = addresses.getValue(server).trimEnd('/')
        val device = "MediaBrowser Client=\"Siansa tests\", Device=\"CI\", DeviceId=\"real-servers-qc\", Version=\"1\""
        val noUser = AppSettings(navidromeUrl = url, sourceKind = SourceKind.JELLYFIN)
        val phone = EmbyApi(http, { noUser }, deviceId = { "real-servers-qc" }, jellyfin = true)
        assertTrue("Jellyfin has Quick Connect on", phone.quickConnectOn())
        val code = phone.quickConnectStart()
        assertFalse(phone.quickConnectApproved(code.secret))
        // The user approves the code from a device where they're signed in.
        val json = "application/json".toMediaType()
        val signIn = http.newCall(Request.Builder().url("$url/Users/AuthenticateByName").header("Authorization", device)
            .post("""{"Username":"max","Pw":"sesame"}""".toRequestBody(json)).build()).execute().use { Json.parseToJsonElement(it.body!!.string()).jsonObject }
        val theirs = signIn["AccessToken"]!!.jsonPrimitive.content
        http.newCall(Request.Builder().url("$url/QuickConnect/Authorize?code=${code.code}").header("Authorization", "$device, Token=\"$theirs\"")
            .post("".toRequestBody(json)).build()).execute().use { assertTrue("the code was approved: HTTP ${it.code}", it.isSuccessful) }
        assertTrue(phone.quickConnectApproved(code.secret))
        val login = phone.quickConnectFinish(code.secret)
        assertEquals("max", login.user)
        val signedIn = AppSettings(navidromeUrl = url, navidromeUser = login.user, jellyfinToken = login.token, sourceKind = SourceKind.JELLYFIN)
        val songs = EmbyApi(http, { signedIn }, deviceId = { "real-servers-qc" }, jellyfin = true).songsPage(0, 500)
        assertEquals(library.size, songs.size)
    }

    @Test fun randomSongsAndDetails() = runBlocking {
        assertTrue("$server: random songs", source().randomSongs(5).isNotEmpty())
        source().songDetails(song("Loose Ends").id)
        Unit
    }
}
