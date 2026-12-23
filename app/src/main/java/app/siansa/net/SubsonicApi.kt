package app.siansa.net

import app.siansa.mix.SongPlays
import app.siansa.data.SongFacts
import app.siansa.data.SongFactsCache
import app.siansa.data.StarRatings
import app.siansa.data.Album
import app.siansa.data.AlbumDetail
import app.siansa.data.AlbumExtra
import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.Artist
import app.siansa.data.ArtistDetail
import app.siansa.data.ArtistInfo
import app.siansa.data.ArtistRef
import app.siansa.data.LyricLine
import app.siansa.data.Lyrics
import app.siansa.log.AppLog
import app.siansa.data.LyricsFormats
import app.siansa.data.MusicFolder
import app.siansa.data.Playlist
import app.siansa.data.PlaylistDetail
import app.siansa.data.SearchResults
import app.siansa.data.SimilarArtist
import app.siansa.data.Song
import app.siansa.data.isVariousArtists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import app.siansa.data.isoMillis
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Navidrome through the Subsonic / OpenSubsonic API (issue #206):
 * - Asks the server once which OpenSubsonic extensions it has ([extensions]) and only uses those.
 * - Token login with a new salt for every API call. Song and cover addresses keep one salt per app run, since
 *   players, the cast receiver and the image cache hold on to them (their cache keys leave the login out).
 * - When Navidrome refuses token login for the user (error 41 or 42, e.g. LDAP or reverse-proxy users), the
 *   password is sent hex-encoded instead (`p=enc:…`), as the spec says to retry with another method.
 * - With an API key (issue #493) and a server that lists `apiKeyAuthentication`, every request sends `apiKey`
 *   and no `u`/`t`/`s`, as the extension asks. Without a password there's no other way, so the key is sent then too;
 *   a server that doesn't take keys gets a plain message instead of a request ([NO_API_KEYS]).
 * - Long requests (playlists with many songs) go as a form POST when the server has `formPost`.
 * - Navidrome's error codes become plain messages ([SubsonicErrors]).
 */
class SubsonicApi(
    private val http: OkHttpClient,
    /** Another shown user's login ([app.siansa.data.Guests]), not the user in use's: what it says of a song is theirs. */
    private val another: Boolean = false,
    private val settings: () -> AppSettings,
) : MusicSource {
    override val kind: SourceKind = SourceKind.OPENSUBSONIC

    // Song and cover addresses: one salt per app run (see above).
    private val mediaSalt: String = newSalt()
    private var mediaToken: Pair<String, String>? = null

    /**
     * The libraries chosen in Settings → Library sync, empty for all. Only the app's own login sets it; lists
     * asked for straight from Navidrome are then kept to those libraries, like the synced library (issue #206).
     */
    @Volatile var chosenFolders: () -> Set<String> = { emptySet() }

    /**
     * The login for a request about an item (by its id) when the item is another shown user's (issue #141):
     * their songs stream, download, show covers and scrobble with their own login, from their server.
     */
    @Volatile var loginFor: (String?) -> AppSettings? = { null }

    /** Servers (address + user) that refused token login, so the password is sent instead. */
    private val passwordLogin = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun loginKey(s: AppSettings) = s.navidromeUrl.trimEnd('/') + "|" + s.navidromeUser

    private fun newSalt(): String = ByteArray(8).also { SecureRandom().nextBytes(it) }.toHex()

    /** md5(password + salt); the media salt's token is kept, since covers ask for it all the time. */
    private fun token(password: String, salt: String): String {
        if (salt != mediaSalt) return md5(password + salt)
        mediaToken?.let { if (it.first == password) return it.second }
        return md5(password + salt).also { mediaToken = password to it }
    }

    private fun serverKey(s: AppSettings) = s.navidromeUrl.trimEnd('/')

    /** Whether this login's server takes API keys: null until its extensions are known. */
    private fun keySupport(s: AppSettings): Boolean? = known[serverKey(s)]?.let { takesKeys(it) }

    private fun method(s: AppSettings): AuthMethod = authMethod(s, keySupport(s), loginKey(s) in passwordLogin)

    /** The login parameters ([authQuery]): the API key, u plus t and s, or p=enc: when this server refused tokens. */
    private fun auth(s: AppSettings, salt: String): String {
        val m = method(s)
        return authQuery(s, m, salt, if (m == AuthMethod.TOKEN) token(s.navidromePassword, salt) else "")
    }

    private fun query(params: Map<String, String?>, repeated: List<Pair<String, String>>): String = buildString {
        for ((key, value) in params) {
            if (value != null) append('&').append(enc(key)).append('=').append(enc(value))
        }
        for ((key, value) in repeated) append('&').append(enc(key)).append('=').append(enc(value))
    }

    private fun loginOf(params: Map<String, String?>) = loginFor(params["id"] ?: params["playlistId"] ?: params["albumId"]) ?: settings()

    /** A song or cover address (one salt per app run, see above). */
    fun url(endpoint: String, params: Map<String, String?> = emptyMap(), repeated: List<Pair<String, String>> = emptyList()): String {
        val s = loginOf(params)
        return s.navidromeUrl.trimEnd('/') + "/rest/" + endpoint + "?" + auth(s, mediaSalt) + query(params, repeated)
    }

    /** The untouched original file (format=raw), whatever Navidrome's own transcoding defaults say. */
    override fun streamUrl(id: String): String = url("stream", mapOf("id" to id, "format" to "raw"))

    override fun coverUrl(id: String, size: Int?): String =
        url("getCoverArt", mapOf("id" to id, "size" to size?.toString()))

    // ---- OpenSubsonic extensions ----

    /** Each server's extensions (name → versions), asked once per app run. */
    private val known = java.util.concurrent.ConcurrentHashMap<String, Map<String, List<Int>>>()

    /**
     * The OpenSubsonic extensions this server has, by name with their versions; empty for a plain Subsonic
     * server or when it couldn't be asked (then nothing optional is used).
     */
    suspend fun extensions(): Map<String, List<Int>> = extensionsOf(settings())

    private suspend fun extensionsOf(s: AppSettings): Map<String, List<Int>> {
        val key = serverKey(s)
        known[key]?.let { return it }
        val found = try {
            parseExtensions(call(EXTENSIONS, login = s))
        } catch (e: ApiException) {
            // A server that takes keys but not this one (44): the key is wrong, not the server.
            if (e.code == 44) throw e
            // Navidrome answered, but without the list: a plain Subsonic server.
            AppLog.w("Server", "No OpenSubsonic extensions: ${e.message}")
            emptyMap()
        } catch (e: java.io.IOException) {
            // Not reachable now: ask again next time.
            return emptyMap()
        }
        known[key] = found
        AppLog.i("Server", "OpenSubsonic extensions: " + found.entries.joinToString(", ") { "${it.key} ${it.value.joinToString("/")}" }.ifEmpty { "none" })
        return found
    }

    suspend fun supports(name: String, version: Int = 1): Boolean = extensions()[name]?.contains(version) == true

    override suspend fun hasSonicMatch(): Boolean = supports("sonicSimilarity")

    /** Whether the server takes API keys (issue #493): it lists `apiKeyAuthentication`. */
    suspend fun takesApiKey(): Boolean = takesKeys(extensions())

    /** Whose API key this is (the extension's `tokenInfo`), or null when the server doesn't say. */
    suspend fun keyUser(): String? = call("tokenInfo").obj("tokenInfo")?.str("username")?.takeIf { it.isNotBlank() }

    // ---- Calls ----

    private suspend fun call(
        endpoint: String,
        params: Map<String, String?> = emptyMap(),
        repeated: List<Pair<String, String>> = emptyList(),
        // The login to use; by default the one for the item asked about ([loginOf]).
        login: AppSettings? = null,
    ): JsonObject {
        val s = login ?: loginOf(params)
        if (s.navidromeUrl.isBlank()) throw ApiException("Your server isn't set up yet")
        if (endpoint != EXTENSIONS && s.hasApiKey) {
            // An API key is only sent once the server is known to take it (issue #493).
            val takes = keySupport(s) ?: takesKeys(extensionsOf(s))
            if (!takes && s.navidromePassword.isEmpty()) {
                AppLog.w("Server", "The server doesn't list apiKeyAuthentication, and there's no password")
                throw ApiException(NO_API_KEYS, 42)
            }
        }
        // A long list of songs as a form POST, so the address doesn't get too long for proxies.
        val post = repeated.size > POST_OVER && endpoint != EXTENSIONS && supports("formPost")
        return try {
            send(endpoint, s, params, repeated, post)
        } catch (e: ApiException) {
            if (e.code != 41 && e.code != 42 || method(s) != AuthMethod.TOKEN) throw e
            // Token login refused for this user: the spec's next method is the (hex-encoded) password.
            AppLog.w("Server", "Navidrome refused token login (error ${e.code}); sending the password instead")
            passwordLogin += loginKey(s)
            send(endpoint, s, params, repeated, post)
        }
    }

    private suspend fun send(
        endpoint: String,
        s: AppSettings,
        params: Map<String, String?>,
        repeated: List<Pair<String, String>>,
        post: Boolean,
    ): JsonObject = withContext(Dispatchers.IO) {
        val base = s.navidromeUrl.trimEnd('/') + "/rest/" + endpoint
        // A new salt for every call, as the spec asks.
        val fields = auth(s, newSalt()) + query(params, repeated)
        val request = if (post) {
            Request.Builder().url(base)
                .post(fields.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .build()
        } else {
            Request.Builder().url("$base?$fields").build()
        }
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.code == 401 || response.code == 407) {
                throw ApiException("The server asked for a login (HTTP ${response.code}). Fill in the proxy login in Settings.")
            }
            if (!response.isSuccessful) throw ApiException("Your server answered HTTP ${response.code}")
            val root = try {
                AppJson.parseToJsonElement(body).jsonObject["subsonic-response"]?.jsonObject
            } catch (e: Exception) {
                null
            } ?: throw ApiException("That address doesn't look like an OpenSubsonic server")
            if (root.str("status") != "ok") {
                val error = root.obj("error")
                val code = error?.int("code")
                val message = error?.str("message")
                AppLog.w("Server", "$endpoint failed: error ${code ?: "?"} ${message.orEmpty()}".trim())
                throw ApiException(SubsonicErrors.message(code, message), code)
            }
            root
        }
    }

    /** When Navidrome last scanned the music folders (Navidrome's lastScan), to skip syncs with no changes. */
    override suspend fun lastScan(): String? {
        val status = call("getScanStatus").obj("scanStatus") ?: return null
        if (status.bool("scanning") == true) return "scanning"
        return status.str("lastScan")
    }

    override suspend fun ping(): String {
        val root = call("ping")
        val type = root.str("type") ?: "Subsonic server"
        val version = root.str("serverVersion") ?: root.str("version") ?: ""
        return "$type $version".trim()
    }

    /** Navidrome's libraries. */
    override suspend fun musicFolders(): List<MusicFolder> =
        call("getMusicFolders").obj("musicFolders")?.arr("musicFolder").orEmpty().mapNotNull { f ->
            val id = f.str("id") ?: return@mapNotNull null
            MusicFolder(id, f.str("name") ?: "Library $id")
        }

    /** type: alphabeticalByName, newest, frequent, recent, random, starred… */
    override suspend fun albums(type: String, size: Int, offset: Int, folderId: String?): List<Album> =
        call(
            "getAlbumList2",
            mapOf("type" to type, "size" to "$size", "offset" to "$offset", "musicFolderId" to folderId),
        ).obj("albumList2")?.arr("album").orEmpty().map(::parseAlbum)

    /** Albums of the libraries chosen in Settings (all when none are): one call per chosen library, merged. */
    override suspend fun albums(type: String, size: Int, offset: Int): List<Album> {
        val folders = chosenFolders()
        if (folders.size <= 1) return albums(type, size, offset, folders.firstOrNull())
        val all = folders.flatMap { albums(type, size + offset, 0, it) }.distinctBy { it.id }
        return mergeAlbumLists(type, all).drop(offset).take(size)
    }

    override suspend fun album(id: String): AlbumDetail {
        val album = call("getAlbum", mapOf("id" to id)).obj("album") ?: throw ApiException("Album not found")
        return AlbumDetail(parseAlbum(album), album.arr("song").map(::parseSong), parseDiscTitles(album), Tags.subsonicAlbum(album))
    }

    /** OpenSubsonic "discTitles": [{"disc": 1, "title": "…"}], which Navidrome fills from the disctitle tag. */
    private fun parseDiscTitles(album: JsonObject): Map<Int, String> =
        album.arr("discTitles").mapNotNull { d ->
            val disc = d.int("disc") ?: return@mapNotNull null
            val title = d.str("title")?.trim()
            if (title.isNullOrEmpty()) null else disc to title
        }.toMap()

    override suspend fun artists(folderId: String?): List<Artist> =
        call("getArtists", mapOf("musicFolderId" to folderId)).obj("artists")?.arr("index").orEmpty()
            .flatMap { index -> index.arr("artist").map(::parseArtist) }

    override suspend fun artist(id: String): ArtistDetail {
        val artist = call("getArtist", mapOf("id" to id)).obj("artist") ?: throw ApiException("Artist not found")
        return ArtistDetail(parseArtist(artist), artist.arr("album").map(::parseAlbum))
    }

    /**
     * Biography, image and similar artists that Navidrome already has (from its agents or AudioMuse).
     * With [includeNotPresent], similar artists that aren't in the library are listed too (by name only).
     */
    override suspend fun artistInfo(id: String, includeNotPresent: Boolean): ArtistInfo {
        val info = call("getArtistInfo2", mapOf("id" to id, "count" to "20", "includeNotPresent" to "$includeNotPresent"))
            .obj("artistInfo2")
        return ArtistInfo(
            biography = info?.str("biography")?.let(::cleanBiography)?.takeIf { it.isNotBlank() },
            imageUrl = info?.str("largeImageUrl") ?: info?.str("mediumImageUrl"),
            lastFmUrl = info?.str("lastFmUrl"),
            similar = info?.arr("similarArtist").orEmpty().map { a ->
                SimilarArtist(
                    id = a.str("id")?.takeIf { it.isNotBlank() },
                    name = a.str("name") ?: "",
                    coverArt = a.str("coverArt"),
                    imageUrl = a.str("artistImageUrl"),
                )
            }.filter { it.name.isNotBlank() },
        )
    }

    override suspend fun topSongs(artistName: String, count: Int): List<Song> =
        call("getTopSongs", mapOf("artist" to artistName, "count" to "$count"))
            .obj("topSongs")?.arr("song").orEmpty().map(::parseSong)

    override suspend fun playlists(): List<Playlist> =
        call("getPlaylists").obj("playlists")?.arr("playlist").orEmpty().map(::parsePlaylist)

    /** The server's internet radio stations (issue #353): Navidrome keeps a list, set up in its web page. */
    suspend fun internetRadioStations(): List<app.siansa.data.Station> = parseRadioStations(call("getInternetRadioStations"))

    override suspend fun playlist(id: String): PlaylistDetail {
        val p = call("getPlaylist", mapOf("id" to id)).obj("playlist") ?: throw ApiException("Playlist not found")
        return PlaylistDetail(parsePlaylist(p), p.arr("entry").map(::parseSong))
    }

    /** Songs that sound like this one. With the AudioMuse plugin, Navidrome answers from sonic analysis. */
    override suspend fun similarSongs(songId: String, count: Int): List<Song> =
        call("getSimilarSongs", mapOf("id" to songId, "count" to "$count"))
            .obj("similarSongs")?.arr("song").orEmpty().map(::parseSong)

    /**
     * Songs that sound like this one through Navidrome's own sonic similarity (OpenSubsonic `sonicSimilarity`,
     * the AudioMuse-AI Navidrome plugin), with their similarity (1 = the same song). Issue #208.
     */
    override suspend fun sonicSimilar(songId: String, count: Int): List<Pair<Song, Double>> =
        parseSonicMatches(call("getSonicSimilarTracks", mapOf("id" to songId, "count" to "$count")))

    /** A song path through Navidrome's sonic similarity (`findSonicPath`), both ends included. */
    override suspend fun sonicPath(startId: String, endId: String, count: Int): List<Song> =
        parseSonicMatches(call("findSonicPath", mapOf("startSongId" to startId, "endSongId" to endId, "count" to "$count")))
            .map { it.first }

    private fun parseSonicMatches(root: JsonObject): List<Pair<Song, Double>> =
        root.arr("sonicMatch").mapNotNull { m ->
            val entry = m.obj("entry") ?: return@mapNotNull null
            parseSong(entry) to (m.dbl("similarity") ?: 0.0)
        }.filter { it.first.id.isNotEmpty() }

    /** Songs by this artist and similar artists. */
    override suspend fun artistRadio(artistId: String, count: Int): List<Song> =
        call("getSimilarSongs2", mapOf("id" to artistId, "count" to "$count"))
            .obj("similarSongs2")?.arr("song").orEmpty().map(::parseSong)

    override suspend fun song(id: String): Song {
        val song = call("getSong", mapOf("id" to id)).obj("song") ?: throw ApiException("Song not found")
        return parseSong(song)
    }

    /** The song's codec, bit rate, file path and play count, as Navidrome reports them. */
    override suspend fun songDetails(id: String): SongDetails {
        val song = call("getSong", mapOf("id" to id)).obj("song") ?: throw ApiException("Song not found")
        return parseSongDetails(song)
    }

    /** One page of every song (empty search), used by library sync. */
    override suspend fun songsPage(offset: Int, size: Int, folderId: String?): List<Song> =
        call(
            "search3",
            mapOf(
                "query" to "",
                "artistCount" to "0",
                "albumCount" to "0",
                "songCount" to "$size",
                "songOffset" to "$offset",
                "musicFolderId" to folderId,
            ),
        ).obj("searchResult3")?.arr("song").orEmpty().map(::parseSong)

    /**
     * The songs of the albums played most recently, with Navidrome's play count and last-played date for each (On
     * repeat, issue #495). A few albums at a time, so a slow server isn't flooded.
     */
    override suspend fun recentSongPlays(albumCount: Int): List<SongPlays> = songPlaysOf(albums("recent", albumCount, 0))

    /** The songs of [albums] with Navidrome's play count and last-played date for each, a few albums at a time. */
    private suspend fun songPlaysOf(albums: List<Album>): List<SongPlays> {
        val out = ArrayList<SongPlays>()
        for (chunk in albums.chunked(6)) {
            out += kotlinx.coroutines.coroutineScope {
                chunk.map { album ->
                    async {
                        runCatching {
                            call("getAlbum", mapOf("id" to album.id)).obj("album")?.arr("song").orEmpty().map { o ->
                                SongPlays(parseSong(o), o.long("playCount") ?: 0L, isoMillis(o.str("played")))
                            }
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }
        }
        return out.distinctBy { it.song.id }
    }

    /**
     * The songs of the artist's albums with Navidrome's play count for each (artist radio from their page): how often
     * this user played it, 0 for never.
     */
    override suspend fun artistSongPlays(artistId: String): List<SongPlays> = songPlaysOf(artist(artistId).albums)

    /**
     * Random songs with Navidrome's play count for each (for Roll the dice, issue #347): how often this user
     * played it, 0 for never.
     */
    override suspend fun randomSongPlays(size: Int): List<Pair<Song, Long>> {
        val folders = folderPasses()
        val each = (size + folders.size - 1) / folders.size
        return folders.flatMap { folder ->
            call("getRandomSongs", mapOf("size" to "$each", "musicFolderId" to folder))
                .obj("randomSongs")?.arr("song").orEmpty()
                .map { parseSong(it) to (it.long("playCount") ?: 0L) }
        }.distinctBy { it.first.id }
    }

    /** Random songs, optionally of a genre or between two years (Navidrome's getRandomSongs), from the chosen libraries. */
    override suspend fun randomSongs(size: Int, genre: String?, fromYear: Int?, toYear: Int?): List<Song> {
        val folders = folderPasses()
        val each = (size + folders.size - 1) / folders.size
        return folders.flatMap { folder ->
            call(
                "getRandomSongs",
                mapOf(
                    "size" to "$each",
                    "genre" to genre,
                    "fromYear" to fromYear?.toString(),
                    "toYear" to toYear?.toString(),
                    "musicFolderId" to folder,
                ),
            ).obj("randomSongs")?.arr("song").orEmpty().map(::parseSong)
        }.distinctBy { it.id }.shuffled().take(size)
    }

    override suspend fun search(query: String): SearchResults {
        val parts = folderPasses().map { folder ->
            call(
                "search3",
                mapOf("query" to query, "artistCount" to "20", "albumCount" to "30", "songCount" to "60", "musicFolderId" to folder),
            ).obj("searchResult3")
        }
        return SearchResults(
            artists = parts.flatMap { it?.arr("artist").orEmpty() }.map(::parseArtist).distinctBy { it.id },
            albums = parts.flatMap { it?.arr("album").orEmpty() }.map(::parseAlbum).distinctBy { it.id },
            songs = parts.flatMap { it?.arr("song").orEmpty() }.map(::parseSong).distinctBy { it.id },
        )
    }

    /** One pass per chosen library, or a single pass over all of them (null). */
    private fun folderPasses(): List<String?> = chosenFolders().toList().ifEmpty { listOf(null) }

    /** Synced lyrics from the OpenSubsonic extension when available, plain lyrics otherwise. */
    override suspend fun lyrics(song: Song): Lyrics? {
        // Navidrome reads lyrics from the file's tags and from .lrc / .txt files next to it, sometimes several
        // (languages, or both synced and plain). Each is read in whatever format it's in (LRC, enhanced LRC
        // with word times, TTML, SRT…), and the most detailed one is used.
        // Only what the server says it has (issue #206): enhanced=true (word and syllable timings) with songLyrics
        // version 2, the structured lyrics with version 1, otherwise only Subsonic's plain getLyrics.
        val versions = extensions()["songLyrics"].orEmpty()
        val structured = when {
            2 in versions -> runCatching { call("getLyricsBySongId", mapOf("id" to song.id, "enhanced" to "true")) }.getOrNull()
            versions.isNotEmpty() -> runCatching { call("getLyricsBySongId", mapOf("id" to song.id)) }.getOrNull()
            else -> null
        }
        val sets = structured?.obj("lyricsList")?.arr("structuredLyrics").orEmpty()
        val options = sets.mapNotNull { set ->
            structuredLyrics(set)?.let { (lang, lyrics) -> lang to LyricsFormats.normalize(lyrics) }
        }
        LyricsFormats.best(options, java.util.Locale.getDefault().language)?.let { picked ->
            AppLog.d("Lyrics", "Song ${song.id}: ${options.size} lyrics, using " + when {
                picked.wordTimed -> "word-timed"
                picked.synced -> "synced"
                else -> "plain"
            })
            return picked
        }
        val plain = runCatching {
            call("getLyrics", mapOf("artist" to song.artist, "title" to song.title))
        }.getOrNull()?.obj("lyrics")?.str("value")
        if (plain.isNullOrBlank()) return null
        return LyricsFormats.normalize(Lyrics(false, plain.lines().map { LyricLine(null, it) }))
    }

    /** submission=false marks "now playing"; true records a finished play, at [timeMs] when given. */
    override suspend fun scrobble(id: String, submission: Boolean, timeMs: Long?) {
        call("scrobble", mapOf("id" to id, "submission" to submission.toString(), "time" to timeMs?.toString()))
    }

    /** Saves [songIds], in order, as a new playlist on Navidrome; the new playlist, when the server sends it back. */
    override suspend fun createPlaylist(name: String, songIds: List<String>): Playlist? =
        call("createPlaylist", mapOf("name" to name), songIds.map { "songId" to it }).obj("playlist")?.let(::parsePlaylist)

    override suspend fun renamePlaylist(playlistId: String, name: String) {
        call("updatePlaylist", mapOf("playlistId" to playlistId, "name" to name))
    }

    /** Removes the songs at these positions (from 0, in the playlist's own order). */
    override suspend fun removeFromPlaylist(playlistId: String, indexes: List<Int>) {
        call("updatePlaylist", mapOf("playlistId" to playlistId), indexes.map { "songIndexToRemove" to "$it" })
    }

    /** Adds songs to the end of one of your playlists. */
    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        call("updatePlaylist", mapOf("playlistId" to playlistId), songIds.map { "songIdToAdd" to it })
    }

    override suspend fun star(id: String) {
        call("star", mapOf("id" to id))
    }

    override suspend fun unstar(id: String) {
        call("unstar", mapOf("id" to id))
    }

    override val keepsRatings: Boolean get() = true

    override suspend fun setRating(id: String, stars: Int) {
        call("setRating", mapOf("id" to id, "rating" to stars.coerceIn(0, 5).toString()))
    }

    /** Marks an album as a favourite (Navidrome's star on the album, issue #275). */
    override suspend fun starAlbum(albumId: String) {
        call("star", mapOf("albumId" to albumId))
    }

    override suspend fun unstarAlbum(albumId: String) {
        call("unstar", mapOf("albumId" to albumId))
    }

    /** Marks an artist as a favourite (Navidrome's star on the artist, issue #397). */
    override suspend fun starArtist(artistId: String) {
        call("star", mapOf("artistId" to artistId))
    }

    override suspend fun unstarArtist(artistId: String) {
        call("unstar", mapOf("artistId" to artistId))
    }

    /** Favourite (starred) artists (issue #397). */
    override suspend fun starredArtists(): List<Artist> =
        folderPasses().flatMap { folder ->
            call("getStarred2", mapOf("musicFolderId" to folder)).obj("starred2")?.arr("artist").orEmpty().map(::parseArtist)
        }.distinctBy { it.id }

    /** Favourite (starred) albums. */
    override suspend fun starredAlbums(): List<Album> =
        folderPasses().flatMap { folder ->
            call("getStarred2", mapOf("musicFolderId" to folder)).obj("starred2")?.arr("album").orEmpty().map(::parseAlbum)
        }.distinctBy { it.id }

    /** Liked (starred) songs. */
    override suspend fun starredSongs(): List<Song> =
        folderPasses().flatMap { folder ->
            call("getStarred2", mapOf("musicFolderId" to folder)).obj("starred2")?.arr("song").orEmpty().map(::parseSong)
        }.distinctBy { it.id }

    private fun factsOf(o: JsonObject) = SongFacts(
        likedAt = isoMillis(o.str("starred")) ?: 0,
        addedAt = isoMillis(o.str("created")) ?: 0,
        playedAt = isoMillis(o.str("played")) ?: 0,
        plays = o.long("playCount") ?: 0,
        stars = o.int("userRating")?.takeIf { it in 1..StarRatings.MOST } ?: 0,
    )

    private fun parseSong(o: JsonObject): Song {
        val gain = o.obj("replayGain")
        // Kept with the library, for sorting lists by date liked, added or played (issue #257), its plays and its stars.
        o.str("id")?.let { if (another) SongFactsCache.heardFromAnother(it, factsOf(o)) else SongFactsCache.heard(it, factsOf(o)) }
        return Song(
            id = o.str("id").orEmpty(),
            title = o.str("title") ?: "Unknown title",
            artist = o.str("artist") ?: o.str("displayArtist") ?: "",
            artistId = o.str("artistId"),
            album = o.str("album").orEmpty(),
            albumId = o.str("albumId"),
            coverArt = o.str("coverArt"),
            durationSec = o.int("duration") ?: 0,
            track = o.int("track"),
            disc = o.int("discNumber"),
            year = o.int("year"),
            genre = o.str("genre"),
            trackGain = gain?.flt("trackGain"),
            albumGain = gain?.flt("albumGain"),
            trackPeak = gain?.flt("trackPeak"),
            albumPeak = gain?.flt("albumPeak"),
            starred = o.str("starred") != null,
            artists = o.arr("artists").mapNotNull { a ->
                val artistId = a.str("id") ?: return@mapNotNull null
                ArtistRef(artistId, a.str("name").orEmpty())
            },
            suffix = o.str("suffix")?.lowercase()?.takeIf { it.isNotBlank() },
        )
    }

    private fun albumArtists(o: JsonObject): List<ArtistRef> =
        o.arr("artists").mapNotNull { a -> a.str("id")?.let { ArtistRef(it, a.str("name").orEmpty()) } }

    internal fun parseAlbum(o: JsonObject) = Album(
        artists = albumArtists(o),
        id = o.str("id").orEmpty(),
        name = o.str("name") ?: o.str("title") ?: "Unknown album",
        artist = o.str("artist") ?: o.str("displayArtist") ?: "",
        artistId = o.str("artistId"),
        coverArt = o.str("coverArt"),
        songCount = o.int("songCount") ?: 0,
        durationSec = o.int("duration") ?: 0,
        year = o.int("year"),
        genre = o.str("genre"),
        created = o.str("created"),
        playCount = o.long("playCount") ?: 0,
        releaseTypes = (o["releaseTypes"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList(),
        // Servers without the flag (older Navidrome, other Subsonic servers): "Various Artists" (issue #504).
        isCompilation = o.bool("isCompilation") == true || isVariousArtists(o.str("artist") ?: o.str("displayArtist").orEmpty()),
        played = o.str("played"),
        labels = o.arr("recordLabels").mapNotNull { it.str("name")?.trim()?.takeIf(String::isNotEmpty) }.distinct(),
        extra = AlbumExtra(parseDiscTitles(o), Tags.subsonicAlbum(o), albumArtists(o)),
        userRating = o.int("userRating")?.takeIf { it in 1..5 },
    )

    private fun parsePlaylist(o: JsonObject) = Playlist(
        id = o.str("id").orEmpty(),
        name = o.str("name") ?: "Playlist",
        songCount = o.int("songCount") ?: 0,
        durationSec = o.int("duration") ?: 0,
        coverArt = o.str("coverArt"),
        owner = o.str("owner"),
        comment = o.str("comment"),
        changed = o.str("changed"),
        readonly = o.bool("readonly"),
    )

    private fun parseArtist(o: JsonObject) = Artist(
        id = o.str("id").orEmpty(),
        name = o.str("name") ?: "Unknown artist",
        albumCount = o.int("albumCount") ?: 0,
        coverArt = o.str("coverArt"),
        imageUrl = o.str("artistImageUrl"),
        // OpenSubsonic's "musicBrainzId"; Navidrome sends "" for artists without one (issue #359).
        mbid = o.str("musicBrainzId")?.trim()?.takeIf { it.isNotEmpty() },
    )

    internal companion object {
        /** More repeated parameters than this (songs in a playlist call) go as a form POST when possible. */
        const val POST_OVER = 20

        const val EXTENSIONS = "getOpenSubsonicExtensions"
        const val API_KEY_EXTENSION = "apiKeyAuthentication"

        /** Said when there's only an API key and the server doesn't take keys (issue #493). */
        const val NO_API_KEYS = "Your server doesn't take API keys. Clear the API key and use your username and password."

        /** Whether these extensions include API keys (version 1, the only one so far). */
        fun takesKeys(extensions: Map<String, List<Int>>): Boolean = extensions[API_KEY_EXTENSION]?.contains(1) == true

        /**
         * How a request logs in (issue #493): the API key when the server takes it, or when there's no password to
         * send instead ([keySupported] null: not known yet); otherwise the token, or the password when this server
         * refused tokens ([passwordOnly]).
         */
        fun authMethod(s: AppSettings, keySupported: Boolean?, passwordOnly: Boolean): AuthMethod = when {
            s.hasApiKey && (keySupported == true || s.navidromePassword.isEmpty()) -> AuthMethod.API_KEY
            passwordOnly -> AuthMethod.PASSWORD
            else -> AuthMethod.TOKEN
        }

        /**
         * The login parameters for [method]: `apiKey` alone (the extension forbids `u` with it), `u` with `t` and
         * `s` ([token] is md5(password + salt)), or `u` with the hex-encoded password. Then version, client and format.
         */
        fun authQuery(s: AppSettings, method: AuthMethod, salt: String, token: String): String = buildString {
            when (method) {
                AuthMethod.API_KEY -> append("apiKey=").append(enc(s.navidromeApiKey.trim()))
                AuthMethod.PASSWORD -> append("u=").append(enc(s.navidromeUser))
                    .append("&p=enc:").append(s.navidromePassword.toByteArray(Charsets.UTF_8).toHex())
                AuthMethod.TOKEN -> append("u=").append(enc(s.navidromeUser))
                    .append("&t=").append(token).append("&s=").append(salt)
            }
            append("&v=1.16.1&c=siansa&f=json")
        }

        /** `openSubsonicExtensions: [{name, versions: [1, 2]}]` as name → versions. */
        fun parseExtensions(root: JsonObject): Map<String, List<Int>> =
            root.arr("openSubsonicExtensions").mapNotNull { e ->
                val name = e.str("name") ?: return@mapNotNull null
                val versions = (e["versions"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() }.orEmpty()
                name to versions
            }.toMap()

        /** Albums from several libraries in the order [type] asks for (the server sorted each library's own). */
        fun mergeAlbumLists(type: String, albums: List<Album>): List<Album> = when (type) {
            "newest" -> albums.sortedByDescending { it.created.orEmpty() }
            "recent" -> albums.sortedByDescending { it.played.orEmpty() }
            "frequent" -> albums.sortedByDescending { it.playCount }
            "random" -> albums.shuffled()
            "alphabeticalByName" -> albums.sortedBy { it.name.lowercase() }
            "alphabeticalByArtist" -> albums.sortedBy { it.artist.lowercase() }
            else -> albums
        }

        /**
         * `internetRadioStations: {internetRadioStation: [{id, name, streamUrl, homePageUrl}]}` as stations (issue #353).
         * Ones without a name or an http(s) stream are left out.
         */
        fun parseRadioStations(root: JsonObject): List<app.siansa.data.Station> =
            root.obj("internetRadioStations")?.arr("internetRadioStation").orEmpty().mapNotNull { o ->
                val stream = o.str("streamUrl")?.trim()?.takeIf { StreamLinks.isWeb(it) } ?: return@mapNotNull null
                val name = o.str("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                app.siansa.data.Station(
                    id = "server-" + (o.str("id") ?: stream),
                    name = name,
                    streamUrl = stream,
                    link = stream,
                    homePage = o.str("homePageUrl")?.trim()?.takeIf { StreamLinks.isWeb(it) },
                    fromServer = true,
                )
            }

        fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
        fun md5(value: String): String =
            MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8)).toHex()
        fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

        /** Last.fm biographies come as HTML ending in a "Read more" link. */
        fun cleanBiography(html: String): String = html
            .replace(Regex("<a [^>]*>.*?</a>\\.?", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<br\\s*/?>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">")
            .trim()
    }
}

/** How a request to an OpenSubsonic server logs in (issue #493). */
enum class AuthMethod { API_KEY, TOKEN, PASSWORD }
