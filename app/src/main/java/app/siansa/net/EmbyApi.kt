package app.siansa.net

import app.siansa.data.isoMillis
import app.siansa.mix.SongPlays
import app.siansa.data.Album
import app.siansa.data.AlbumDetail
import app.siansa.data.AlbumExtra
import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.Artist
import app.siansa.data.ArtistDetail
import app.siansa.data.ArtistInfo
import app.siansa.data.ArtistRef
import app.siansa.data.isVariousArtists
import app.siansa.data.LyricLine
import app.siansa.data.Lyrics
import app.siansa.data.LyricsFormats
import app.siansa.data.MusicFolder
import app.siansa.data.Playlist
import app.siansa.data.PlaylistDetail
import app.siansa.data.SearchResults
import app.siansa.data.SimilarArtist
import app.siansa.data.Song
import app.siansa.data.SongFacts
import app.siansa.data.SongFactsCache
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.Instant

/**
 * An Emby server (issue #113): its music through Emby's own REST API, behind the same [MusicSource] as Navidrome.
 *
 * - Logs in once with the user name and password (`Users/AuthenticateByName`) and keeps the access token for the
 *   app run; a request the server refuses (HTTP 401) logs in again once.
 * - Song and cover addresses carry the token as `api_key`, since players, Cast and the image cache can't send headers.
 * - Songs play as the untouched original file (`static=true`), like Navidrome's raw stream.
 * - Playback is reported to Emby as it happens (start, progress, pause, stop), so it shows under Emby's
 *   now playing, and songs heard to the end are marked played.
 * - Lyrics come from the song's lyrics streams (Emby 4.8+). Emby has no sound-alike search and no song paths: those come back empty, so the
 *   app hides them like it does for a Navidrome server without them. Similar songs and artist radio use Emby's
 *   Instant Mix.
 *
 * - With Jellyfin, a login can also come from Quick Connect: the phone shows a code, which is approved in Jellyfin on
 *   a device already signed in. Jellyfin then gives this phone a token of its own for that user, kept in its own
 *   setting ([AppSettings.jellyfinToken]); no password is kept, and the token is used until Jellyfin takes it back.
 *
 * With [jellyfin], the same for Jellyfin 10.9 and later (issue #703), which forked from Emby and kept most of its API.
 * The differences: it logs in with `Authorization: MediaBrowser …` and takes `ApiKey` in addresses (Jellyfin 12.0
 * dropped Emby's headers and `api_key`); its per-user calls are `/Items?userId=…`, `/UserViews`, `/UserFavoriteItems`
 * and `/UserPlayedItems`; lyrics come from `/Audio/{id}/Lyrics`; a playlist is renamed through `/Playlists/{id}`.
 */
class EmbyApi(
    private val http: OkHttpClient,
    private val settings: () -> AppSettings,
    /** This phone's id for Emby's device list; stays the same between runs. */
    private val deviceId: () -> String = { "siansa" },
    /** The login kept from the last run, so songs and covers play before the first request of this one. */
    private val recall: () -> Login? = { null },
    /** Keeps a new login for the next run. */
    private val remember: (Login) -> Unit = {},
    /** Talks to Jellyfin instead of Emby (issue #703). */
    private val jellyfin: Boolean = false,
    /** Another shown user's login ([app.siansa.data.Guests]), not the user in use's: what it says of a song is theirs. */
    private val another: Boolean = false,
) : MusicSource {
    override val kind: SourceKind = if (jellyfin) SourceKind.JELLYFIN else SourceKind.EMBY

    /** The server's name in messages and the log. */
    private val server = if (jellyfin) "Jellyfin" else "Emby"
    private val aServer = if (jellyfin) "a Jellyfin" else "an Emby"

    /** The login for the current address + user: the user's id and access token. */
    data class Login(val key: String, val userId: String, val token: String)

    @Volatile private var login: Login? = null

    /** The login for the current settings, from this run or the last one. */
    private fun current(): Login? {
        val key = loginKey(settings())
        login?.takeIf { it.key == key }?.let { return it }
        return recall()?.takeIf { it.key == key }?.also { login = it }
    }

    private fun base(s: AppSettings = settings()) = s.navidromeUrl.trimEnd('/')
    // A new password needs no new login: a token Emby stops taking (HTTP 401) is replaced then.
    private fun loginKey(s: AppSettings) = base(s) + "|" + s.navidromeUser

    private fun authHeader(token: String?): String = buildString {
        append(if (jellyfin) "MediaBrowser" else "Emby")
        append(" Client=\"Siansa\", Device=\"Android\", DeviceId=\"").append(deviceId()).append("\", Version=\"1\"")
        if (token != null) append(", Token=\"").append(token).append('"')
    }

    /** Logs in when there's no login yet for the current settings (or [again] after a refusal). */
    private suspend fun session(again: Boolean = false): Login {
        val s = settings()
        if (base(s).isBlank()) throw ApiException("$server isn't set up yet")
        val key = loginKey(s)
        if (!again) current()?.let { return it }
        if (jellyfin && s.jellyfinToken.isNotBlank()) return quickConnectSession(s, key)
        val body = buildJsonObject { put("Username", s.navidromeUser); put("Pw", s.navidromePassword) }.toString()
        val root = exchange("POST", "/Users/AuthenticateByName", body, token = null)
            ?: throw ApiException("$server didn't answer the login")
        val token = root.str("AccessToken") ?: throw ApiException("$server refused the login")
        val userId = root.obj("User")?.str("Id") ?: throw ApiException("$server refused the login")
        AppLog.i("Server", "Logged in to $server as ${s.navidromeUser}")
        return Login(key, userId, token).also { login = it; remember(it) }
    }

    /** A Quick Connect login: the token Jellyfin gave this phone, and whose it is (`/Users/Me`). */
    private suspend fun quickConnectSession(s: AppSettings, key: String): Login {
        val token = s.jellyfinToken.trim()
        val me = try {
            exchange("GET", "/Users/Me", null, token)
        } catch (e: Refused) {
            AppLog.w("Server", "Jellyfin no longer takes this phone's Quick Connect sign-in")
            throw ApiException(QUICK_CONNECT_AGAIN)
        } ?: throw ApiException("Jellyfin didn't say whose this sign-in is")
        val userId = me.str("Id") ?: throw ApiException("Jellyfin didn't say whose this sign-in is")
        AppLog.i("Server", "Signed in to Jellyfin with Quick Connect as ${me.str("Name") ?: s.navidromeUser}")
        return Login(key, userId, token).also { login = it; remember(it) }
    }

    /** A Quick Connect code to show, and the secret to ask about it with. */
    data class QuickConnectCode(val code: String, val secret: String)

    /** Who approved a Quick Connect code, and the token Jellyfin gave this phone for them. */
    data class QuickConnectLogin(val user: String, val token: String)

    /** Whether this Jellyfin has Quick Connect switched on (its admin's Dashboard › General). */
    suspend fun quickConnectOn(): Boolean {
        if (!jellyfin) return false
        return send("GET", "/QuickConnect/Enabled", null, token = null).trim().equals("true", ignoreCase = true)
    }

    /** Asks Jellyfin for a code to show; it's approved on another device signed in to the same server. */
    suspend fun quickConnectStart(): QuickConnectCode {
        // Jellyfin answers 401 when Quick Connect is switched off; anything else keeps its own message.
        val root = try {
            exchange("POST", "/QuickConnect/Initiate", null, token = null)
        } catch (e: ApiException) {
            if (e.message == "$server refused the user name or password") throw ApiException(QUICK_CONNECT_OFF)
            throw e
        } ?: throw ApiException("Jellyfin didn't give a Quick Connect code")
        val code = root.str("Code") ?: throw ApiException("Jellyfin didn't give a Quick Connect code")
        val secret = root.str("Secret") ?: throw ApiException("Jellyfin didn't give a Quick Connect code")
        AppLog.i("Server", "Jellyfin Quick Connect: a code is shown, waiting for it to be approved")
        return QuickConnectCode(code, secret)
    }

    /** Whether the code for [secret] has been approved yet. */
    suspend fun quickConnectApproved(secret: String): Boolean =
        exchange("GET", "/QuickConnect/Connect?" + q("secret" to secret), null, token = null)?.bool("Authenticated") == true

    /** The login an approved code gives: the user's name and this phone's own token for them. */
    suspend fun quickConnectFinish(secret: String): QuickConnectLogin {
        val body = buildJsonObject { put("Secret", secret) }.toString()
        val root = exchange("POST", "/Users/AuthenticateWithQuickConnect", body, token = null)
            ?: throw ApiException("Jellyfin didn't answer the sign-in")
        val token = root.str("AccessToken") ?: throw ApiException("Jellyfin refused the sign-in")
        val user = root.obj("User")?.str("Name") ?: throw ApiException("Jellyfin refused the sign-in")
        AppLog.i("Server", "Signed in to Jellyfin with Quick Connect as $user")
        return QuickConnectLogin(user, token)
    }

    private class Refused : Exception()

    /** One HTTP exchange, as JSON; null for an empty answer. Throws [Refused] for HTTP 401 with a token. */
    private suspend fun exchange(method: String, path: String, body: String?, token: String?): JsonObject? {
        val text = send(method, path, body, token)
        if (text.isBlank()) return null
        val element = try {
            AppJson.parseToJsonElement(text)
        } catch (e: Exception) {
            throw ApiException("That address doesn't look like $aServer server")
        }
        return when (element) {
            is JsonObject -> element
            is JsonArray -> JsonObject(mapOf("Items" to element))
            else -> null
        }
    }

    /** One HTTP exchange, as text. Throws [Refused] for HTTP 401 with a token. */
    private suspend fun send(method: String, path: String, body: String?, token: String?): String =
        withContext(Dispatchers.IO) {
            // Jellyfin takes the login in the standard header (its 12.0 dropped Emby's); Emby in its own two. Behind a
            // proxy login that header is the proxy's, so Jellyfin then gets Emby's header and the token as ApiKey,
            // which Jellyfin 10.9 to 10.11 still read.
            val behindProxy = jellyfin && settings().proxyUser.isNotBlank()
            val url = if (behindProxy && token != null) base() + path + (if ('?' in path) "&" else "?") + "ApiKey=" + enc(token) else base() + path
            val builder = Request.Builder().url(url)
            when {
                behindProxy -> builder.header("X-Emby-Authorization", authHeader(token))
                jellyfin -> builder.header("Authorization", authHeader(token))
                else -> {
                    builder.header("X-Emby-Authorization", authHeader(token))
                    if (token != null) builder.header("X-Emby-Token", token)
                }
            }
            val json = "application/json".toMediaType()
            when (method) {
                "POST" -> builder.post((body ?: "").toRequestBody(json))
                "DELETE" -> builder.delete()
                else -> builder.get()
            }
            http.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (response.code == 401) {
                    if (token != null) throw Refused()
                    throw ApiException("$server refused the user name or password")
                }
                if (response.code == 407) throw ApiException("The server asked for a login (HTTP 407). Fill in the proxy login in Settings.")
                if (!response.isSuccessful) {
                    // The server says why in a short text (e.g. a missing field): kept in the log to trace it.
                    val why = AppLog.redact(text.trim().take(200)).takeIf { it.isNotEmpty() }?.let { ": $it" }.orEmpty()
                    AppLog.w("Server", "$server $method ${path.substringBefore('?')} answered HTTP ${response.code}$why")
                    throw ApiException("$server answered HTTP ${response.code}", response.code.takeIf { it == 404 })
                }
                text
            }
        }

    /** Runs [block] as the logged-in user, with [path]'s `{user}` filled in; logs in again once when refused. */
    private suspend fun <T> asUser(path: String, block: suspend (path: String, token: String) -> T): T {
        fun at(s: Login) = path.replace("{user}", s.userId).replace(USER_ENCODED, s.userId)
        var s = session()
        return try {
            block(at(s), s.token)
        } catch (e: Refused) {
            AppLog.w("Server", "$server refused the saved login; logging in again")
            s = session(again = true)
            try {
                block(at(s), s.token)
            } catch (e: Refused) {
                throw ApiException("$server refused the login")
            }
        }
    }

    /** A call as the logged-in user; [path] may use `{user}` for the user's id. */
    private suspend fun call(path: String, method: String = "GET", body: String? = null): JsonObject =
        asUser(path) { at, token -> exchange(method, at, body, token) } ?: JsonObject(emptyMap())

    /** A file's text as the logged-in user (lyrics). */
    private suspend fun text(path: String): String = asUser(path) { at, token -> send("GET", at, null, token) }

    private fun q(vararg params: Pair<String, Any?>): String =
        params.filter { it.second != null }.joinToString("&") { (k, v) -> k + "=" + enc(v.toString()) }

    /**
     * The extra fields asked for on lists. Emby 4.8 and later leave how often and when last a song was played out of a
     * list unless these two are named; Jellyfin has them in every list, and no such fields.
     */
    private val fields = if (jellyfin) FIELDS else "$FIELDS,UserDataPlayCount,UserDataLastPlayedDate"

    /** Music items of the user, with the fields Siansa reads. */
    private suspend fun items(vararg params: Pair<String, Any?>): List<JsonObject> =
        call(itemsPath() + q(*params, "Recursive" to "true", "Fields" to fields)).arr("Items")

    // ---- Where the per-user calls are: Emby's under /Users/{user}, Jellyfin 10.9's with ?userId= ----

    /** A list of the user's items, ready for its parameters. */
    private fun itemsPath() = if (jellyfin) "/Items?userId={user}&" else "/Users/{user}/Items?"

    /** One item as the user sees it, with [query] (already encoded) when given. */
    private fun itemPath(id: String, query: String? = null) =
        if (jellyfin) "/Items/" + enc(id) + "?userId={user}" + (query?.let { "&$it" } ?: "")
        else "/Users/{user}/Items/" + enc(id) + (query?.let { "?$it" } ?: "")

    private fun viewsPath() = if (jellyfin) "/UserViews?userId={user}" else "/Users/{user}/Views"

    private fun favouritePath(id: String) = if (jellyfin) "/UserFavoriteItems/" + enc(id) + "?userId={user}" else "/Users/{user}/FavoriteItems/" + enc(id)

    /** Marks [id] played, at [at] (epoch ms) when given. */
    private fun playedPath(id: String, at: Long?): String = when {
        jellyfin -> "/UserPlayedItems/" + enc(id) + "?userId={user}" + (at?.let { "&" + q("datePlayed" to Instant.ofEpochMilli(it).toString()) } ?: "")
        // Emby reads DatePlayed as yyyyMMddHHmmss (UTC); an ISO date made it answer HTTP 500 (beta #15).
        else -> "/Users/{user}/PlayedItems/" + enc(id) + (at?.let { "?" + q("DatePlayed" to embyDate(it)) } ?: "")
    }

    // ---- Addresses ----

    private fun mediaToken(): String = current()?.token.orEmpty()

    override fun streamUrl(id: String): String =
        base() + "/Audio/" + enc(id) + "/stream?" + q("Static" to "true", tokenParam to mediaToken())

    /** A cover: Siansa keeps covers as item ids; Navidrome-style "al-" ids from older data are read too. */
    override fun coverUrl(id: String, size: Int?): String {
        val item = id.removePrefix("al-").removePrefix("ar-").removePrefix("pl-")
        return base() + "/Items/" + enc(item) + "/Images/Primary?" +
            q("maxWidth" to size, "maxHeight" to size, "quality" to "90", tokenParam to mediaToken())
    }

    /** The token in song and cover addresses, which players and the image cache fetch without headers. */
    private val tokenParam = if (jellyfin) "ApiKey" else "api_key"

    // ---- Server ----

    override suspend fun ping(): String {
        val info = exchange("GET", "/System/Info/Public", null, token = null)
            ?: throw ApiException("That address doesn't look like $aServer server")
        session(again = true)
        val name = info.str("ProductName")?.takeIf { it.isNotBlank() } ?: "$server Server"
        return "$name ${info.str("Version").orEmpty()}".trim()
    }

    override suspend fun musicFolders(): List<MusicFolder> =
        call(viewsPath()).arr("Items")
            .filter { it.str("CollectionType") == "music" }
            .mapNotNull { v -> MusicFolder(v.str("Id") ?: return@mapNotNull null, v.str("Name") ?: "Music") }

    override suspend fun hasSonicMatch(): Boolean = false

    /** Emby doesn't say when it last scanned, so every sync looks for changes. */
    override suspend fun lastScan(): String? = null

    // ---- Music ----

    override suspend fun albums(type: String, size: Int, offset: Int): List<Album> = albums(type, size, offset, null)

    override suspend fun albums(type: String, size: Int, offset: Int, folderId: String?): List<Album> {
        val (sortBy, order) = albumSort(type)
        return items(
            "IncludeItemTypes" to "MusicAlbum", "SortBy" to sortBy, "SortOrder" to order,
            "StartIndex" to offset, "Limit" to size, "ParentId" to folderId,
            "Filters" to if (type == "recent") "IsPlayed" else if (type == "starred") "IsFavorite" else null,
        ).map(::parseAlbum).let { withSongCovers(it) }
    }

    override suspend fun album(id: String): AlbumDetail {
        val album = call(itemPath(id))
        if (album.str("Id") == null) throw ApiException("Album not found")
        // Emby can't sort by disc and track number (not among its sort fields), so they're put in order here.
        val raw = items("ParentId" to id, "IncludeItemTypes" to "Audio", "SortBy" to "SortName")
        val songs = raw.map(::parseSong).sortedWith(compareBy({ it.disc ?: 1 }, { it.track ?: Int.MAX_VALUE }))
        var shown = albumWithSongCover(parseAlbum(album), songs)
        // Neither the album nor its songs have a picture: the folder's cover.jpg or folder.jpg, when it has one.
        if (shown.coverArt == null) folderWithPicture(raw, id)?.let { shown = shown.copy(coverArt = it) }
        return AlbumDetail(shown, songs, info = Tags.embyAlbum(album))
    }

    override suspend fun artists(folderId: String?): List<Artist> =
        call("/Artists/AlbumArtists?" + q("UserId" to "{user}", "ParentId" to folderId, "Recursive" to "true", "Fields" to fields))
            .arr("Items").map(::parseArtist)

    override suspend fun artist(id: String): ArtistDetail {
        val artist = call(itemPath(id))
        if (artist.str("Id") == null) throw ApiException("Artist not found")
        // Emby filters albums by any artist on them (ArtistIds); the artist's own albums are those with them as
        // album artist, with the rest (appearances) only when there are none of those.
        val albums = items("IncludeItemTypes" to "MusicAlbum", "ArtistIds" to id, "SortBy" to "ProductionYear,SortName")
        val own = albums.filter { a -> a.arr("AlbumArtists").any { it.str("Id") == id } }
        return ArtistDetail(parseArtist(artist), withSongCovers(own.ifEmpty { albums }.map(::parseAlbum)))
    }

    override suspend fun artistInfo(id: String, includeNotPresent: Boolean): ArtistInfo {
        val artist = call(itemPath(id))
        val similar = runCatching {
            call("/Items/" + enc(id) + "/Similar?" + q("UserId" to "{user}", "Limit" to "20")).arr("Items")
        }.getOrDefault(emptyList()).mapNotNull { a ->
            val name = a.str("Name") ?: return@mapNotNull null
            SimilarArtist(a.str("Id"), name, a.str("Id")?.takeIf { hasImage(a) }, null)
        }
        return ArtistInfo(
            biography = artist.str("Overview")?.let { SubsonicApi.cleanBiography(it) }?.takeIf { it.isNotBlank() },
            imageUrl = null,
            lastFmUrl = null,
            similar = similar,
        )
    }

    override suspend fun topSongs(artistName: String, count: Int): List<Song> {
        val artist = call("/Artists/" + enc(artistName) + "?" + q("UserId" to "{user}"))
        val id = artist.str("Id") ?: return emptyList()
        return items(
            "IncludeItemTypes" to "Audio", "ArtistIds" to id, "SortBy" to "PlayCount,CommunityRating,SortName",
            "SortOrder" to "Descending", "Limit" to count,
        ).map(::parseSong)
    }

    override suspend fun song(id: String): Song {
        val o = call(itemPath(id))
        if (o.str("Id") == null) throw ApiException("Song not found")
        return parseSong(o)
    }

    override suspend fun songDetails(id: String): SongDetails {
        val o = call(itemPath(id, q("Fields" to "$fields,MediaSources,Path,People,Studios")))
        val source = o.arr("MediaSources").firstOrNull()
        val audio = source?.arr("MediaStreams")?.firstOrNull { it.str("Type") == "Audio" }
        return SongDetails(
            codec = codecName(source?.str("Container") ?: o.str("Container"), null),
            bitRateKbps = (audio?.int("BitRate") ?: source?.int("Bitrate"))?.let { it / 1000 }?.takeIf { it > 0 },
            sampleRateHz = audio?.int("SampleRate")?.takeIf { it > 0 },
            bitDepth = audio?.int("BitDepth")?.takeIf { it > 0 },
            channels = audio?.int("Channels")?.takeIf { it > 0 },
            sizeBytes = source?.long("Size")?.takeIf { it > 0 },
            path = (source?.str("Path") ?: o.str("Path"))?.takeIf { it.isNotBlank() },
            playCount = o.obj("UserData")?.long("PlayCount"),
            tags = Tags.embySong(o),
        )
    }

    override suspend fun randomSongs(size: Int, genre: String?, fromYear: Int?, toYear: Int?): List<Song> {
        // Emby takes several years comma-separated; several genres would be "|"-separated, one is all Siansa sends.
        val years = if (fromYear != null || toYear != null) {
            val from = fromYear ?: 1900
            val to = toYear ?: java.time.Year.now().value
            (minOf(from, to)..maxOf(from, to)).joinToString(",")
        } else null
        return items("IncludeItemTypes" to "Audio", "SortBy" to "Random", "Limit" to size, "Genres" to genre, "Years" to years)
            .map(::parseSong)
    }

    /** Songs this user played lately, most recent first, with Emby's play count and last-played date (issue #495). */
    override suspend fun recentSongPlays(albumCount: Int): List<SongPlays> =
        items(
            "IncludeItemTypes" to "Audio", "SortBy" to "DatePlayed", "SortOrder" to "Descending", "Filters" to "IsPlayed",
            "Limit" to albumCount * 10,
        ).map(::songPlays)

    /**
     * The artist's songs this user played, the most played first, with Emby's play count (artist radio from their
     * page). A song marked played without a counted play (Emby keeps a PlayCount of 0 then) counts as one play.
     */
    override suspend fun artistSongPlays(artistId: String): List<SongPlays> =
        items(
            "IncludeItemTypes" to "Audio", "ArtistIds" to artistId, "Filters" to "IsPlayed", "SortBy" to "PlayCount",
            "SortOrder" to "Descending", "Limit" to 200,
        ).map(::songPlays).map { if (it.playCount < 1) it.copy(playCount = 1) else it }

    /** A song with Emby's play count and last-played date for this user. */
    private fun songPlays(o: JsonObject): SongPlays {
        val data = o.obj("UserData")
        return SongPlays(parseSong(o), data?.long("PlayCount") ?: 0L, isoMillis(data?.str("LastPlayedDate")))
    }

    override suspend fun randomSongPlays(size: Int): List<Pair<Song, Long>> =
        items("IncludeItemTypes" to "Audio", "SortBy" to "Random", "Limit" to size)
            .map { parseSong(it) to (it.obj("UserData")?.long("PlayCount") ?: 0L) }

    override suspend fun songsPage(offset: Int, size: Int, folderId: String?): List<Song> =
        items(
            "IncludeItemTypes" to "Audio", "SortBy" to "SortName", "StartIndex" to offset, "Limit" to size,
            "ParentId" to folderId,
        ).map(::parseSong)

    override suspend fun search(query: String): SearchResults {
        val found = items("SearchTerm" to query, "IncludeItemTypes" to "Audio,MusicAlbum,MusicArtist", "Limit" to "60")
        return SearchResults(
            artists = found.filter { it.str("Type") == "MusicArtist" }.map(::parseArtist),
            albums = withSongCovers(found.filter { it.str("Type") == "MusicAlbum" }.map(::parseAlbum)),
            songs = found.filter { it.str("Type") == "Audio" }.map(::parseSong),
        )
    }

    /**
     * Lyrics (Emby 4.8 and later): Emby lists a song's lyrics (an .lrc or .txt next to the file, or embedded) as
     * subtitle streams of the song, read through its subtitle address. Several (languages): the most detailed.
     */
    override suspend fun lyrics(song: Song): Lyrics? {
        if (jellyfin) return jellyfinLyrics(song)
        val item = call(itemPath(song.id, q("Fields" to "MediaSources,MediaStreams")))
        val source = item.arr("MediaSources").firstOrNull()
        val sourceId = source?.str("Id") ?: song.id
        val streams = (source?.arr("MediaStreams").orEmpty().ifEmpty { item.arr("MediaStreams") })
            .filter { it.str("Type") == "Subtitle" || it.str("Type") == "Lyrics" }
        if (streams.isEmpty()) return null
        val options = streams.mapNotNull { stream ->
            val index = stream.int("Index") ?: return@mapNotNull null
            val formats = lyricsFormats(stream.str("Codec"))
            val raw = formats.firstNotNullOfOrNull { format ->
                runCatching { text("/Items/" + enc(song.id) + "/" + enc(sourceId) + "/Subtitles/$index/Stream.$format") }
                    .onFailure { AppLog.w("Lyrics", "Emby lyrics ${song.id} #$index as .$format not read: ${it.message}") }
                    .getOrNull()?.takeIf { it.removePrefix("\uFEFF").isNotBlank() }
                    ?.also { if (format != formats.first()) AppLog.d("Lyrics", "Emby lyrics ${song.id} #$index: .${formats.first()} came back empty, read as .$format") }
            }
            readLyrics(raw)?.let { stream.str("Language") to it }
        }
        return LyricsFormats.best(options)
    }

    /**
     * Jellyfin's lyrics (10.9 and later): one call, the lines with their start in ticks when they're timed. A song
     * without lyrics is answered with HTTP 404.
     */
    private suspend fun jellyfinLyrics(song: Song): Lyrics? {
        val answer = try {
            call("/Audio/" + enc(song.id) + "/Lyrics")
        } catch (e: ApiException) {
            if (e.message?.contains("404") != true) AppLog.w("Lyrics", "Jellyfin lyrics ${song.id} not read: ${e.message}")
            return null
        }
        return readJellyfinLyrics(answer)
    }

    // ---- Similar ----

    override suspend fun similarSongs(songId: String, count: Int): List<Song> =
        call("/Songs/" + enc(songId) + "/InstantMix?" + q("UserId" to "{user}", "Limit" to count, "Fields" to fields))
            .arr("Items").map(::parseSong).filter { it.id != songId }

    override suspend fun artistRadio(artistId: String, count: Int): List<Song> =
        call("/Items/" + enc(artistId) + "/InstantMix?" + q("UserId" to "{user}", "Limit" to count, "Fields" to fields))
            .arr("Items").map(::parseSong)

    override suspend fun sonicSimilar(songId: String, count: Int): List<Pair<Song, Double>> = emptyList()
    override suspend fun sonicPath(startId: String, endId: String, count: Int): List<Song> = emptyList()

    // ---- Playlists ----

    override suspend fun playlists(): List<Playlist> =
        items("IncludeItemTypes" to "Playlist", "SortBy" to "SortName")
            .filter { it.str("MediaType").let { type -> type == null || type == "Audio" } }
            .map(::parsePlaylist)

    private suspend fun entries(playlistId: String): List<JsonObject> =
        call("/Playlists/" + enc(playlistId) + "/Items?" + q("UserId" to "{user}", "Fields" to fields)).arr("Items")

    override suspend fun playlist(id: String): PlaylistDetail {
        val playlist = call(itemPath(id))
        if (playlist.str("Id") == null) throw ApiException("Playlist not found")
        val songs = entries(id).map(::parseSong)
        return PlaylistDetail(parsePlaylist(playlist).copy(songCount = songs.size, durationSec = songs.sumOf { it.durationSec }), songs)
    }

    override suspend fun createPlaylist(name: String, songIds: List<String>): Playlist? {
        val made = if (jellyfin) {
            // Jellyfin takes the new playlist in the body (its query form is going away).
            val body = buildJsonObject {
                put("Name", name)
                put("Ids", JsonArray(songIds.map { JsonPrimitive(it) }))
                put("UserId", session().userId)
                put("MediaType", "Audio")
            }
            call("/Playlists", method = "POST", body = body.toString())
        } else call(
            "/Playlists?" + q("Name" to name, "Ids" to songIds.joinToString(",").ifEmpty { null }, "MediaType" to "Audio"),
            method = "POST",
        )
        val id = made.str("Id") ?: return null
        return Playlist(id = id, name = name, songCount = songIds.size)
    }

    /**
     * Renames a playlist, and checks it stuck: right after songs were added or removed, the server's own refresh of the
     * playlist can put the old name back a moment later (Emby 4.10 and Jellyfin 12, found by the real-server tests).
     * Then it's renamed again, up to [RENAME_TRIES] times.
     */
    override suspend fun renamePlaylist(playlistId: String, name: String) {
        repeat(RENAME_TRIES) { attempt ->
            sendRename(playlistId, name)
            kotlinx.coroutines.delay(RENAME_CHECK_MS)
            val now = runCatching { call(itemPath(playlistId)).str("Name") }.getOrNull()
            if (now == null || now == name) return
            AppLog.w("Playlists", "${if (jellyfin) "Jellyfin" else "Emby"} put playlist $playlistId's old name back; renaming again (${attempt + 1})")
        }
    }

    private suspend fun sendRename(playlistId: String, name: String) {
        // Jellyfin lets a playlist's owner rename it here; editing the item itself is for admins.
        if (jellyfin) {
            call("/Playlists/" + enc(playlistId), method = "POST", body = buildJsonObject { put("Name", name) }.toString())
            return
        }
        // Emby updates an item from the whole item, so it's read first and sent back with the new name.
        val item = call(itemPath(playlistId))
        val changed = JsonObject(item + ("Name" to JsonPrimitive(name)))
        call("/Items/" + enc(playlistId), method = "POST", body = changed.toString())
    }

    override suspend fun removeFromPlaylist(playlistId: String, indexes: List<Int>) {
        val entries = entries(playlistId)
        val ids = indexes.mapNotNull { entries.getOrNull(it)?.str("PlaylistItemId") }
        // In groups, as adding: the address stays short enough for proxies.
        ids.chunked(ADD_CHUNK).forEach { group ->
            call("/Playlists/" + enc(playlistId) + "/Items?" + q("EntryIds" to group.joinToString(",")), method = "DELETE")
        }
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        if (songIds.isEmpty()) return
        // In groups, so the address stays short enough for proxies.
        songIds.chunked(ADD_CHUNK).forEach { group ->
            call("/Playlists/" + enc(playlistId) + "/Items?" + q("Ids" to group.joinToString(","), "UserId" to "{user}"), method = "POST")
        }
    }

    // ---- Favourites ----

    private suspend fun favourite(id: String, on: Boolean) {
        call(favouritePath(id), method = if (on) "POST" else "DELETE")
    }

    override suspend fun star(id: String) = favourite(id, true)
    override suspend fun unstar(id: String) = favourite(id, false)
    override suspend fun starAlbum(albumId: String) = favourite(albumId, true)
    override suspend fun unstarAlbum(albumId: String) = favourite(albumId, false)
    override suspend fun starArtist(artistId: String) = favourite(artistId, true)
    override suspend fun unstarArtist(artistId: String) = favourite(artistId, false)

    override suspend fun starredAlbums(): List<Album> =
        withSongCovers(items("IncludeItemTypes" to "MusicAlbum", "Filters" to "IsFavorite", "SortBy" to "SortName").map(::parseAlbum))

    override suspend fun starredSongs(): List<Song> =
        items("IncludeItemTypes" to "Audio", "Filters" to "IsFavorite", "SortBy" to "SortName").map(::parseSong)

    override suspend fun starredArtists(): List<Artist> =
        items("IncludeItemTypes" to "MusicArtist", "Filters" to "IsFavorite", "SortBy" to "SortName").map(::parseArtist)

    // ---- Listening ----

    override suspend fun scrobble(id: String, submission: Boolean, timeMs: Long?) {
        if (submission) {
            val at = timeMs ?: System.currentTimeMillis()
            try {
                call(playedPath(id, at), method = "POST")
            } catch (e: ApiException) {
                // A server that won't take the date still counts the play, as of now.
                AppLog.w("Server", "$server refused the play's date; marking it played without it")
                call(playedPath(id, null), method = "POST")
            }
        } else {
            call("/Sessions/Playing", method = "POST", body = timeline(id, 0, paused = false, event = null))
        }
    }

    /** Emby's now-playing timeline: where the song is, and whether it's paused. */
    override suspend fun playbackProgress(id: String, positionMs: Long, paused: Boolean) {
        call("/Sessions/Playing/Progress", method = "POST", body = timeline(id, positionMs, paused, if (paused) "Pause" else "TimeUpdate"))
    }

    override suspend fun playbackStopped(id: String, positionMs: Long) {
        call("/Sessions/Playing/Stopped", method = "POST", body = timeline(id, positionMs, paused = false, event = null))
    }

    internal fun timeline(id: String, positionMs: Long, paused: Boolean, event: String?): String = buildJsonObject {
        put("ItemId", id)
        // Emby files each play under its media source and a play session; without them it may answer HTTP 400.
        // Jellyfin's media source is the song itself.
        put("MediaSourceId", if (jellyfin) id else "mediasource_$id")
        put("PlaySessionId", playSession(id))
        put("PositionTicks", positionMs.coerceAtLeast(0) * TICKS_PER_MS)
        put("IsPaused", paused)
        put("CanSeek", true)
        put("PlayMethod", "DirectStream")
        if (event != null) put("EventName", event)
    }.toString()

    private var sessionSong: String? = null
    private var sessionId: String = ""

    /** One play session id per song, the same for its start, progress and stop. */
    @Synchronized private fun playSession(id: String): String {
        if (id != sessionSong) {
            sessionSong = id
            sessionId = java.util.UUID.randomUUID().toString().replace("-", "")
        }
        return sessionId
    }

    // ---- Reading Emby's items ----

    private fun hasImage(o: JsonObject): Boolean {
        val tag = o.obj("ImageTags")?.str("Primary") ?: return o.obj("ImageTags")?.containsKey("Primary") == true
        // The picture's tag changes when the picture does: an album, artist or playlist seen with a new one has its
        // kept covers fetched fresh (CoverVersions.seen). Songs follow their album's, below.
        if (o.str("Type") != "Audio") app.siansa.covers.CoverVersions.seen(o.str("Id"), tag)
        return true
    }

    /**
     * The id whose picture is the song's cover: its own; else its album's, when the album has one
     * (AlbumPrimaryImageTag); else its folder's, as Emby keeps an album folder's cover.jpg or folder.jpg on the folder
     * (found by the real-server tests); else the album's anyway.
     */
    private fun songCover(o: JsonObject): String? = when {
        hasImage(o) -> o.str("Id")
        o.str("AlbumPrimaryImageTag") != null -> o.str("AlbumId")
            .also { app.siansa.covers.CoverVersions.seen(it, o.str("AlbumPrimaryImageTag")) }
        else -> o.str("ParentId")?.takeIf { it != o.str("AlbumId") } ?: o.str("AlbumId")
    }

    internal fun parseSong(o: JsonObject): Song {
        val user = o.obj("UserData")
        val id = o.str("Id").orEmpty()
        // Kept with the library. Emby and Jellyfin have no stars, and don't say when a song was liked.
        val facts = SongFacts(
            addedAt = isoMillis(o.str("DateCreated")) ?: 0,
            playedAt = isoMillis(user?.str("LastPlayedDate")) ?: 0,
            plays = user?.long("PlayCount") ?: 0,
        )
        if (another) SongFactsCache.heardFromAnother(id, facts) else SongFactsCache.heard(id, facts)
        val artistItems = o.arr("ArtistItems").mapNotNull { a -> ArtistRef(a.str("Id") ?: return@mapNotNull null, a.str("Name").orEmpty()) }
        val albumArtist = o.arr("AlbumArtists").firstOrNull()
        return Song(
            id = id,
            title = o.str("Name") ?: "Unknown title",
            artist = names(o["Artists"]).joinToString(", ").ifEmpty { o.str("AlbumArtist").orEmpty() },
            artistId = artistItems.firstOrNull()?.id ?: albumArtist?.str("Id"),
            album = o.str("Album").orEmpty(),
            albumId = o.str("AlbumId"),
            coverArt = songCover(o),
            durationSec = ticksToSec(o.long("RunTimeTicks")),
            track = o.int("IndexNumber"),
            disc = o.int("ParentIndexNumber"),
            year = o.int("ProductionYear"),
            genre = names(o["Genres"]).firstOrNull(),
            starred = user?.bool("IsFavorite") == true,
            artists = artistItems,
            suffix = o.str("Container")?.lowercase()?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * An album with no image of its own shows its first song's (beta report 0f576bc5, issue #792): Emby serves a
     * song's cover from the file's own art, so the player showed art while the album page asked for the album
     * item's image and got 404. Only on the album page, where the songs are known; lists stay as Emby says.
     */
    internal fun albumWithSongCover(album: Album, songs: List<Song>): Album =
        if (album.coverArt != null) album
        else album.copy(coverArt = songs.firstNotNullOfOrNull { s -> s.coverArt?.takeIf { it != album.id } })

    /**
     * Album id → the song cover found for it ("" when its songs have none either), so each album is asked about
     * once while the app runs (issue #811).
     */
    private val songCovers = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Album lists (issue #811, beta report 80dcb26b): the same as [albumWithSongCover] for the albums of a list, which
     * showed nothing where the album page and the player showed the song's art. Each album without a picture of
     * its own is asked once for its first songs (a few at a time), and shows the first that has one; what was found
     * is kept for the run, and the library keeps it between runs.
     */
    internal suspend fun withSongCovers(albums: List<Album>): List<Album> {
        val missing = albums.filter { it.coverArt == null && !songCovers.containsKey(it.id) }.map { it.id }.distinct()
        if (missing.isNotEmpty()) {
            coroutineScope {
                missing.chunked(LOOKUPS_AT_ONCE).forEach { chunk ->
                    chunk.map { id -> async { songCovers[id] = runCatching { firstSongCover(id) }.getOrNull().orEmpty() } }.awaitAll()
                }
            }
            val found = missing.count { songCovers[it]?.isNotEmpty() == true }
            AppLog.d("Covers", "${if (jellyfin) "Jellyfin" else "Emby"}: $found of ${missing.size} album(s) without a picture of their own show a song's")
        }
        return albums.map { a -> if (a.coverArt != null) a else songCovers[a.id]?.takeIf { it.isNotEmpty() }?.let { a.copy(coverArt = it) } ?: a }
    }

    /**
     * The first of an album's songs with a picture of its own, by id; else the picture of the folder its songs are in;
     * null when there's neither. Emby makes albums from tags, so a cover.jpg or folder.jpg in the album's folder is
     * the folder item's picture, never the album's (found by the real-server tests): albums with their cover only
     * there showed none.
     */
    private suspend fun firstSongCover(albumId: String): String? {
        val songs = items("ParentId" to albumId, "IncludeItemTypes" to "Audio", "SortBy" to "SortName", "Limit" to SONGS_LOOKED_AT)
        songs.firstNotNullOfOrNull { o -> o.str("Id")?.takeIf { hasImage(o) && it != albumId } }?.let { return it }
        val folder = folderWithPicture(songs, albumId) ?: return null
        AppLog.d("Covers", "${if (jellyfin) "Jellyfin" else "Emby"}: album $albumId shows its folder's picture ($folder)")
        return folder
    }

    /** The folder (by id) that holds [songs], when it has a picture: their shared ParentId other than the album's. */
    private suspend fun folderWithPicture(songs: List<JsonObject>, albumId: String): String? {
        val folder = folderOf(songs, albumId) ?: return null
        return folder.takeIf { runCatching { hasImage(call(itemPath(folder))) }.getOrDefault(false) }
    }

    internal fun parseAlbum(o: JsonObject): Album {
        val albumArtist = o.arr("AlbumArtists").firstOrNull()
        val user = o.obj("UserData")
        val artists = o.arr("AlbumArtists").mapNotNull { a -> a.str("Id")?.let { ArtistRef(it, a.str("Name").orEmpty()) } }
        return Album(
            id = o.str("Id").orEmpty(),
            name = o.str("Name") ?: "Unknown album",
            artist = o.str("AlbumArtist") ?: albumArtist?.str("Name").orEmpty(),
            artistId = albumArtist?.str("Id"),
            coverArt = o.str("Id")?.takeIf { hasImage(o) },
            songCount = o.int("ChildCount") ?: o.int("SongCount") ?: 0,
            durationSec = ticksToSec(o.long("RunTimeTicks")),
            year = o.int("ProductionYear"),
            genre = names(o["Genres"]).firstOrNull(),
            created = o.str("DateCreated"),
            playCount = user?.long("PlayCount") ?: 0,
            played = user?.str("LastPlayedDate"),
            // Emby has no compilation flag: an album by "Various Artists" is one (issue #504).
            isCompilation = isVariousArtists(o.str("AlbumArtist") ?: albumArtist?.str("Name").orEmpty()),
            // Emby's Studios are the labels (#558).
            labels = o.arr("Studios").mapNotNull { it.str("Name")?.trim()?.takeIf(String::isNotEmpty) }.distinct(),
            artists = artists,
            extra = AlbumExtra(info = Tags.embyAlbum(o), artists = artists),
        )
    }

    internal fun parseArtist(o: JsonObject) = Artist(
        id = o.str("Id").orEmpty(),
        name = o.str("Name") ?: "Unknown artist",
        albumCount = o.int("AlbumCount") ?: o.int("ChildCount") ?: 0,
        coverArt = o.str("Id")?.takeIf { hasImage(o) },
        mbid = o.obj("ProviderIds")?.str("MusicBrainzArtist")?.trim()?.takeIf { it.length == 36 },
    )

    internal fun parsePlaylist(o: JsonObject) = Playlist(
        id = o.str("Id").orEmpty(),
        name = o.str("Name") ?: "Playlist",
        songCount = o.int("ChildCount") ?: o.int("SongCount") ?: 0,
        durationSec = ticksToSec(o.long("RunTimeTicks")),
        coverArt = o.str("Id")?.takeIf { hasImage(o) },
        comment = o.str("Overview"),
        changed = o.str("DateLastMediaAdded") ?: o.str("DateCreated"),
    )

    internal companion object {
        /** Said when Jellyfin no longer takes the phone's Quick Connect token (signed out there, or the device removed). */
        const val QUICK_CONNECT_AGAIN = "Jellyfin no longer takes this sign-in: sign in again with Quick Connect"
        /** Said when Jellyfin won't give a Quick Connect code. */
        const val QUICK_CONNECT_OFF = "Quick Connect is off on this Jellyfin: an admin turns it on under Dashboard › General"
        /** The extra fields Siansa reads on lists (Emby leaves most out unless asked). */
        const val FIELDS = "Genres,DateCreated,ProductionYear,ChildCount,ProviderIds,Overview,Container,AlbumArtist,ParentId,Studios"
        /** How many albums without a picture are asked about their songs at once, and how many songs each (issue #811). */
        const val LOOKUPS_AT_ONCE = 6
        /** How many times a playlist is renamed when the server puts its old name back, and how long before each check. */
        const val RENAME_TRIES = 3
        const val RENAME_CHECK_MS = 700L
        const val SONGS_LOOKED_AT = 3

        /** `{user}` once it has been through [enc] as a parameter value. */
        const val USER_ENCODED = "%7Buser%7D"

        /** Songs added to a playlist per request. */
        const val ADD_CHUNK = 100

        fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

        /** The format to ask Emby for: the lyrics' own when Siansa reads it, else plain text. */
        fun lyricsFormat(codec: String?): String = when (val c = codec?.lowercase()?.trim()) {
            "lrc", "srt", "vtt", "ttml" -> c
            "subrip" -> "srt"
            "webvtt" -> "vtt"
            else -> "txt"
        }

        /**
         * Lyrics from Jellyfin's answer (issue #703): `Lyrics` lines with `Text` and, when timed, `Start` in ticks.
         * Null when there are none.
         */
        fun readJellyfinLyrics(o: JsonObject): Lyrics? {
            val lines = o.arr("Lyrics").map { line -> line.long("Start")?.let { it / TICKS_PER_MS } to line.str("Text").orEmpty().trimEnd() }
            if (lines.none { it.second.isNotBlank() }) return null
            val timed = lines.any { it.first != null }
            return Lyrics(timed, lines.map { (at, text) -> LyricLine(if (timed) at ?: 0L else null, text) })
        }

        /** Lyrics from Emby's text: timed when it is LRC or subtitles, else plain lines; null when empty. */
        /**
         * The formats to ask Emby for a lyrics stream in, best first: its own, then SRT. Emby 4.8 answers `.lrc` and
         * `.vtt` with nothing at all for a song's .lrc file, and its SRT has the same lines and times (found by the
         * real-server tests).
         */
        fun lyricsFormats(codec: String?): List<String> = listOf(lyricsFormat(codec), "srt").distinct()

        /** The folder [songs] share (their ParentId), when it isn't the album itself; null when they're spread out. */
        fun folderOf(songs: List<JsonObject>, albumId: String): String? =
            songs.mapNotNull { it["ParentId"]?.let { p -> (p as? JsonPrimitive)?.content } }.distinct().singleOrNull()?.takeIf { it != albumId }

        fun readLyrics(raw: String?): Lyrics? {
            val text = raw?.removePrefix("\uFEFF")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return LyricsFormats.parse(text) ?: Lyrics(false, text.lines().map { LyricLine(null, it.trimEnd()) })
        }

        /** Emby's time ticks (100 nanoseconds) in a millisecond. */
        const val TICKS_PER_MS = 10_000L

        /** Emby counts time in ticks of 100 nanoseconds. */
        fun ticksToSec(ticks: Long?): Int = ((ticks ?: 0L) / 10_000_000L).toInt()

        private fun names(e: JsonElement?): List<String> =
            (e as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content?.takeIf(String::isNotBlank) }.orEmpty()

        /** Navidrome's album list kinds as Emby's sort: newest, recent, frequent, random, by name, by year. */
        fun albumSort(type: String): Pair<String, String> = when (type) {
            "newest" -> "DateCreated,SortName" to "Descending"
            "recent" -> "DatePlayed,SortName" to "Descending"
            "frequent" -> "PlayCount,SortName" to "Descending"
            "random" -> "Random" to "Ascending"
            "byYear" -> "ProductionYear,SortName" to "Ascending"
            "highest" -> "CommunityRating,SortName" to "Descending"
            else -> "SortName" to "Ascending"
        }
    }
}

/** A time as Emby's DatePlayed wants it: yyyyMMddHHmmss in UTC. */
internal fun embyDate(ms: Long): String =
    java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(java.time.ZoneOffset.UTC).format(Instant.ofEpochMilli(ms))
