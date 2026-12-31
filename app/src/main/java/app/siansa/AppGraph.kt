package app.siansa

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import app.siansa.covers.CoverCache
import app.siansa.covers.CoverEtags
import app.siansa.covers.CoverRefresh
import app.siansa.covers.CoverStore
import app.siansa.covers.CoverVersions
import app.siansa.covers.StandIns
import app.siansa.data.ArtistPhotos
import app.siansa.data.BeatsUse
import app.siansa.data.Book
import app.siansa.data.BookRepository
import app.siansa.data.BookSpeeds
import app.siansa.data.CarouselStore
import app.siansa.data.DatabaseCare
import app.siansa.data.EqualiserRepository
import app.siansa.data.Favorites
import app.siansa.data.FavouriteAlbums
import app.siansa.data.FavouriteArtists
import app.siansa.data.FavouriteRadios
import app.siansa.data.Guests
import app.siansa.data.PlayHistory
import app.siansa.data.PlaysInStep
import app.siansa.data.KeptAnswers
import app.siansa.data.LibraryRepository
import app.siansa.data.LibrarySync
import app.siansa.data.ListSortStore
import app.siansa.data.LocalPlaylists
import app.siansa.data.MixStore
import app.siansa.data.NoticeStore
import app.siansa.data.PlaylistCache
import app.siansa.data.PlaylistEditor
import app.siansa.data.QuietWrites
import app.siansa.data.Ratings
import app.siansa.data.PinnedShortcuts
import app.siansa.data.RecentPlays
import app.siansa.data.RemovedPlaylists
import app.siansa.data.SavedVibes
import app.siansa.data.SearchHistory
import app.siansa.data.SelectorStore
import app.siansa.data.SettingsRepository
import app.siansa.data.ShownPages
import app.siansa.data.Song
import app.siansa.data.SongFactsCache
import app.siansa.data.StationRepository
import app.siansa.data.StorageBudget
import app.siansa.data.SyncPhase
import app.siansa.data.TopSongs
import app.siansa.data.Users
import app.siansa.data.audioMuseUserFor
import app.siansa.data.mixScopeKey
import app.siansa.data.HomeStore
import app.siansa.log.AppLog
import app.siansa.log.Crashes
import app.siansa.log.MyReports
import app.siansa.log.NetLog
import app.siansa.log.RequestTally
import app.siansa.net.SoundBy
import app.siansa.net.BeatsListens
import app.siansa.net.BeatsDiscover
import app.siansa.playback.PreviewPlayer
import app.siansa.mix.BeatsToday
import app.siansa.mix.BeatsGenres
import app.siansa.mix.ContinuousPlay
import app.siansa.mix.Dice
import app.siansa.mix.DjReady
import app.siansa.mix.FlowMix
import app.siansa.mix.GenreRadio
import app.siansa.mix.Insights
import app.siansa.mix.TimeCards
import app.siansa.mix.MadeForYouCards
import app.siansa.mix.MixGenerator
import app.siansa.mix.MixResume
import app.siansa.playback.LastQueue
import app.siansa.mix.PinnedCards
import app.siansa.mix.PlayCountLog
import app.siansa.mix.Radios
import app.siansa.mix.Similar
import app.siansa.mix.SongPath
import app.siansa.mix.SongRadio
import app.siansa.mix.Sonic
import app.siansa.mix.SonicFingerprint
import app.siansa.mix.Taste
import app.siansa.mix.WindDown
import app.siansa.net.BeatsMixSettings
import app.siansa.net.ActiveSource
import app.siansa.net.AudioMuseApi
import app.siansa.net.AudiobookshelfApi
import app.siansa.net.BeatsApi
import app.siansa.net.BeatsHeaders
import app.siansa.net.BeatsHistory
import app.siansa.net.BeatsMixes
import app.siansa.net.BeatsOnThisDay
import app.siansa.net.BeatsPortal
import app.siansa.net.BeatsSound
import app.siansa.net.BeatsCoverSource
import app.siansa.ui.MixPictures
import app.siansa.net.BeatsCovers
import app.siansa.net.BookCoverSource
import app.siansa.net.ChatApi
import app.siansa.net.Connection
import app.siansa.net.EmbyApi
import app.siansa.net.EmbyLogins
import app.siansa.net.HistoryApi
import app.siansa.net.LastFmApi
import app.siansa.net.ListenBrainzApi
import app.siansa.net.MusicSource
import app.siansa.net.NavidromeNativeApi
import app.siansa.net.OutsideSource
import app.siansa.net.SourceKind
import app.siansa.net.SubsonicApi
import app.siansa.net.WebStationPictures
import app.siansa.offline.BookDownloads
import app.siansa.offline.Transfers
import app.siansa.offline.DownloadExtras
import app.siansa.offline.Downloads
import app.siansa.offline.OfflineItem
import app.siansa.offline.OfflineKind
import app.siansa.offline.offlineItem
import app.siansa.playback.BlendAdvice
import app.siansa.playback.GridReports
import app.siansa.playback.MeetPoints
import app.siansa.playback.PlayingFrom
import app.siansa.playback.ActivePlayer
import app.siansa.playback.BookPlaces
import app.siansa.playback.BookLogins
import app.siansa.playback.BookPlayer
import app.siansa.playback.MiniFor
import app.siansa.playback.PlayerConnection
import app.siansa.playback.ProfileStore
import app.siansa.playback.SleepTimer
import app.siansa.playback.StreamStats
import app.siansa.scrobble.Scrobbler
import app.siansa.situation.SituationReader
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol

/** From the first news of songs until it's kept, so what a page read is written together. */
private const val NEWS_PAUSE_MS = 10_000L

/** Listens kept by Siansa Beats since the last time are read once the app's start has settled, then every half hour. */
private const val PLAYS_PAUSE_MS = 30_000L
private const val PLAYS_EVERY_MS = 30 * 60_000L

/** From the app's start until what downloads lack is asked for. */
private const val EXTRAS_PAUSE_MS = 45_000L

/** Everything the app shares, created once in [SiansaApp]. */
@OptIn(UnstableApi::class)
class AppGraph(val app: Application) {
    init { MixPictures.attach(app) }  // how each mix's card was shown, for its page
    /**
     * Background work. An error in one job is logged (with where it happened) instead of closing the
     * app, and the other jobs carry on.
     */
    val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { context, error ->
            AppLog.e("Background", "Background job failed (${context[kotlinx.coroutines.CoroutineName]?.name ?: "unnamed"})", error)
        },
    )
    val settings = SettingsRepository(app)
    val equaliser = EqualiserRepository(app).also { eq ->
        // There used to be a second pre-amp with ReplayGain; its level moves to the equaliser's, once.
        val old = settings.current.preampDb
        val moved = movedPreamp(old, eq.state.value.preampDb)
        if (moved != null) {
            eq.set(eq.state.value.copy(preampDb = moved))
            settings.save(settings.current.copy(preampDb = 0f))
            AppLog.i("Settings", "Moved the ReplayGain pre-amp (${old} dB) to the equaliser's pre-amp")
        }
    }

    /**
     * One HTTP client for API calls, streaming and covers. When Navidrome sits behind a proxy that asks
     * for a login, that login is added to every request to the Navidrome address.
     */
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request()
            val own = settings.current
            val navidrome = own.navidromeUrl.toHttpUrlOrNull()
            val ownServer = navidrome != null && request.url.host == navidrome.host && request.url.port == navidrome.port
            // Another shown user's server can sit behind a proxy of its own.
            val s = if (ownServer) own else guests.proxyFor(request.url.host, request.url.port) ?: own
            val proxied = s.proxyUser.isNotBlank() && (ownServer || s !== own) &&
                request.header("Authorization") == null
            if (proxied) {
                chain.proceed(
                    request.newBuilder()
                        .header("Authorization", Credentials.basic(s.proxyUser, s.proxyPassword, Charsets.UTF_8))
                        .build()
                )
            } else {
                chain.proceed(request)
            }
        }
        // To Siansa Beats: the app's name, version and phone, and an id for the request, which the line below has
        // too, so Siansa Beats' request log (0.95) and this one can be matched.
        .addInterceptor { chain ->
            val request = chain.request()
            if (!BeatsHeaders.isBeats(settings.current.beatsUrl, request.url)) return@addInterceptor chain.proceed(request)
            chain.proceed(
                request.newBuilder()
                    .header("User-Agent", BeatsHeaders.userAgent(BuildConfig.VERSION_NAME, android.os.Build.MODEL, BuildConfig.TV_APP))
                    .header(BeatsHeaders.ID, BeatsHeaders.newId())
                    .build()
            )
        }
        // Request log (only while logging is on): one line per request, covers counted (RequestTally). The
        // full detail of what went over the network (IP address, parameters, headers, size) is NetLog's, when asked for.
        .addInterceptor { chain ->
            val request = chain.request()
            if (!AppLog.enabled) return@addInterceptor chain.proceed(request)
            val started = System.nanoTime()
            val where = request.url.host + request.url.encodedPath
            val id = request.header(BeatsHeaders.ID)?.let { " · id $it" }.orEmpty()
            try {
                val response = chain.proceed(request)
                val ms = (System.nanoTime() - started) / 1_000_000
                // Answered by Siansa itself (an animated cover kept on the phone) rather than the server.
                val local = if (response.networkResponse == null && response.cacheResponse == null) " (from the phone)" else ""
                // Covers are counted, not listed: a page of them, or the cover download, was all the log held.
                if (response.isSuccessful && !AppLog.fullRequests && RequestTally.isPicture(request.url.encodedPath)) RequestTally.add(ms, local.isNotEmpty())
                else if (response.isSuccessful) AppLog.i("Http", "${request.method} $where → ${response.code} in ${ms}ms$local$id")
                else AppLog.w("Http", "${request.method} ${AppLog.redact(request.url.toString())} → ${response.code} in ${ms}ms$local$id")
                response
            } catch (e: Exception) {
                val asked = "${request.method} ${AppLog.redact(request.url.toString())}"
                // Called off by Siansa itself, most often a cover that scrolled away before it was there: nothing went wrong.
                if (chain.call().isCanceled()) AppLog.d("Http", "$asked called off, not needed any more$id")
                else AppLog.w("Http", "$asked failed: ${e.javaClass.simpleName}: ${e.message}$id")
                throw e
            }
        }
        .addNetworkInterceptor(NetLog.interceptor)
        .build()

    /**
     * Covers and artist photos: their own download queue and connections. OkHttp lets each queue run
     * at most a few downloads per server at once, so when covers and songs shared one, a few big covers
     * kept the song waiting in line and starved it of bandwidth.
     */
    val imageHttp: OkHttpClient = http.newBuilder()
        .dispatcher(Dispatcher().apply { maxRequests = 24; maxRequestsPerHost = 6 })
        .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
        // A mix's cover from Siansa Beats is asked for with the app's key, as every call to it is (BeatsApi): a
        // picture's address can't carry one. Only that address at Siansa Beats' own gets it.
        .addInterceptor { chain ->
            val request = chain.request()
            val s = settings.current
            if (s.beatsKey.isNotBlank() && BeatsCovers.isCover(s.beatsUrl, request.url.toString())) {
                chain.proceed(request.newBuilder().header("Authorization", "Bearer ${s.beatsKey}").build())
            } else chain.proceed(request)
        }
        // Animated covers Navidrome can't shrink: downloaded once, then answered from the phone.
        .addInterceptor(CoverStore.interceptor)
        // The server's stand-in for a cover it doesn't have right now: its fingerprint is kept, so one kept on the
        // phone before can be told from a real cover and removed (StandIns, CoverRefresh).
        .addInterceptor { chain ->
            val response = chain.proceed(chain.request())
            if (StandIns.isStandIn(response)) {
                runCatching { response.peekBody(StandIns.PEEK_BYTES).bytes() }.getOrNull()
                    ?.takeIf { it.size < StandIns.PEEK_BYTES }
                    ?.let(StandIns::learn)
            }
            response
        }
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            // Big images are worth knowing about when playback struggles.
            val length = response.header("Content-Length")?.toLongOrNull() ?: -1
            if (length > 1_000_000) {
                val url = chain.request().url
                val what = url.queryParameter("id")?.let { "cover $it (size ${url.queryParameter("size") ?: "original"})" } ?: url.encodedPath.take(24)
                AppLog.i("Http", "Image $what is ${"%.1f".format(length / 1_048_576.0)} MB")
            }
            response
        }
        .build()

    /**
     * Song streams (and pre-caching): a queue and connections of their own, over HTTP/1.1 so every stream
     * gets its own TCP connection instead of sharing one with covers and API calls.
     */
    val streamHttp: OkHttpClient = http.newBuilder()
        .dispatcher(Dispatcher().apply { maxRequests = 8; maxRequestsPerHost = 4 })
        .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
        .protocols(listOf(Protocol.HTTP_1_1))
        .addNetworkInterceptor(StreamStats.interceptor)
        .build()

    val subsonic = SubsonicApi(http) { settings.current }.apply {
        loginFor = { id -> guests.loginFor(id) }
        // Lists asked for straight from Navidrome keep to the libraries chosen for the sync (issue #206).
        chosenFolders = { settings.current.syncFolders }
    }

    /** An Emby server (issue #113), when that's the source picked in setup. */
    val emby = EmbyApi(
        http,
        settings = { settings.current },
        deviceId = { EmbyLogins.deviceId(app) },
        recall = { EmbyLogins.recall(app) },
        remember = { EmbyLogins.remember(app, it) },
    )

    /** A Jellyfin server (issue #703): the Emby client in its Jellyfin mode. */
    val jellyfin = EmbyApi(
        http,
        settings = { settings.current },
        deviceId = { EmbyLogins.deviceId(app) },
        recall = { EmbyLogins.recall(app) },
        remember = { EmbyLogins.remember(app, it) },
        jellyfin = true,
    )

    /**
     * Where the music comes from (issue #113): what screens, mixes and services use, rather than one server's API.
     * Follows the source in the settings, so picking Emby or Navidrome in setup takes effect at once.
     */
    val source: MusicSource = ActiveSource(
        pick = ::ownSource,
        // Another shown user's songs, albums and covers go to their own server, of whatever kind (issue #427);
        // a book's cover ("bk-…") to Audiobookshelf (issue #521), through the same cover cache as everything.
        // A radio station's or podcast episode's id and a web cover (issue #353) to their own addresses.
        route = { id ->
            when {
                id != null && id.startsWith(Book.COVER_PREFIX) -> bookCovers
                BeatsCovers.handles(id) -> beatsCovers  // a mix's own cover, drawn by Siansa Beats
                OutsideSource.handles(id) -> outside
                else -> guests.sourceFor(id)
            }
        },
    )
    /** Stations and podcast episodes (issue #353): only ever asked about their own ids. */
    private val outside: MusicSource by lazy { OutsideSource(subsonic) }
    /** A Siansa Beats mix's own cover: only [MusicSource.coverUrl] is ever asked of it. */
    private val beatsCovers: MusicSource by lazy { BeatsCoverSource({ settings.current.beatsUrl }, subsonic) }
    /** Only [MusicSource.coverUrl] is ever asked of it: book cover ids are routed here and nowhere else. */
    private val bookCovers: MusicSource by lazy { BookCoverSource(audiobookshelf, subsonic) }
    // Users shown together share a music server, but AudioMuse reads each login as a server of its own: a shown
    // user's songs go to AudioMuse with that user's "Server name in AudioMuse" (issue #708).
    val audioMuse = AudioMuseApi(
        http,
        serverFor = { ids ->
            val user = audioMuseUserFor(ids, { guests.ownerOf(it) }, Users.active, guests.shown.value, library.ownHidden.value)
            if (user == Users.active) settings.current.audioMuseServer else guests.settingsOf(user).current.audioMuseServer
        },
        // What songs sound like is asked of Siansa Beats first, once it has it (BeatsSound).
        beats = { pathAndQuery, body -> if (body == null) beats.get(pathAndQuery) else beats.post(pathAndQuery, body) },
    ) { settings.current }
    /** Audiobooks and podcasts (issue #521): one login for the whole app, like AudioMuse. */
    val audiobookshelf = AudiobookshelfApi(http) { settings.current }
    /** Where the listener is in each book, as far as this phone knows; each login's own. */
    val bookPlaces: BookPlaces = app.getSharedPreferences("book_places", android.content.Context.MODE_PRIVATE).let { kept ->
        val logins = BookLogins(kept)
        BookPlaces(kept, logins) { logins.of(settings.current) }
    }
    val books = BookRepository(audiobookshelf, bookPlaces, onPhone = { bookDownloads.books.value.mapNotNull { it.book } }) { settings.current }
    val bookSpeeds = BookSpeeds(app)
    /** How fast downloads come, songs and books alike. */
    val transfers = Transfers()
    /** Whole-book downloads (issue #521). */
    val bookDownloads: BookDownloads by lazy { BookDownloads(app, streamHttp, audiobookshelf, transfers) }
    /** Plays books and podcasts, apart from the music player (issue #521). */
    val bookPlayer: BookPlayer by lazy { BookPlayer(this) }
    /** Which mini player shows: the player started last (beta #45). */
    val activePlayer: ActivePlayer by lazy { ActivePlayer(scope, player.state, bookPlayer.state) }
    /** Siansa Beats, asked directly when it's set up (Siansa Dev). */
    // Users shown together are logins of their own to Siansa Beats, as to AudioMuse-AI above: a shown user's songs
    // are asked about under that user's login.
    val beats = BeatsApi(
        http,
        whoseSongs = { ids ->
            val user = audioMuseUserFor(ids, { guests.ownerOf(it) }, Users.active, guests.shown.value, library.ownHidden.value)
            if (user == Users.active) settings.current else guests.settingsOf(user).current
        },
    ) { settings.current }

    init {
        // The grid check's ends heard off their grid, to Siansa Beats to fix (0.80).
        GridReports.start(scope) { body -> beats.post(GridReports.PATH, body) }
    }

    /**
     * A GET of the Siansa Beats (dev) plugin's [pluginPath], answered by Siansa Beats itself when it's set up (its v1
     * API has the same paths and answers), by the plugin on AudioMuse otherwise.
     */
    suspend fun siansaBeats(pluginPath: String): JsonElement =
        if (settings.current.beatsReady) beats.get(BeatsApi.fromPlugin(pluginPath)) else audioMuse.plugin(pluginPath)

    /** A POST to the plugin's [pluginPath], or to Siansa Beats itself (as [siansaBeats]). */
    suspend fun siansaBeatsPost(pluginPath: String, body: String): JsonElement =
        if (settings.current.beatsReady) beats.post(BeatsApi.fromPlugin(pluginPath), body) else audioMuse.pluginPost(pluginPath, body)

    /** The AI's pick for close DJ blends (issue #1522): asked of Siansa Beats' AI when the setting is on. */
    val blendAdvice = BlendAdvice(
        scope,
        on = { settings.current.aiBlendPicks && settings.current.beatsReady && BeatsSound.blendPicks.value },
        ask = { options, facts -> beats.blendPick(options, facts) },
    )

    /** Where DJ blends are laid, by Siansa Beats' fingerprints: asked ahead of each blend. */
    val meetPoints = MeetPoints(
        scope,
        on = { settings.current.beatsReady && settings.current.beatsFor(BeatsUse.DJ) && BeatsSound.meets.value },
        ask = { from, to -> beats.meet(from, to) },
    )

    /** Song loudness and fade shapes for levelling and crossfades (issue #60). */
    val profiles = ProfileStore(
        { path -> siansaBeats(path) }, { settings.current }, beats = { beats.capabilities() },
        kept = { ids -> downloadExtras.measures(ids) },
        keep = { found, at -> downloadExtras.keepMeasures(found, at) },
    )
    /** The genres Siansa Beats hears and their songs, when it's there; the songs' tags otherwise. */
    val beatsGenres = BeatsGenres(
        // With Siansa Beats: unless its genres are switched off under its card (then the songs' tags).
        { path -> siansaBeats(path) }, { settings.current.let { if (it.beatsReady) it.beatsFor(BeatsUse.GENRES) else it.audioMuseReady } },
        // Its genre list (the file's name is from when they were voted with the tags), saved so Search and Home show it at once (and while Siansa Beats is away).
        load = { java.io.File(app.filesDir, "voted-genres.json").takeIf { it.exists() }?.readText() },
        save = { java.io.File(app.filesDir, "voted-genres.json").writeText(it) },
        // Each genre's description, kept so its page shows it at once, also while Siansa Beats is away.
        loadAbouts = { java.io.File(app.filesDir, "genre-abouts.json").takeIf { it.exists() }?.readText() },
        saveAbouts = { java.io.File(app.filesDir, "genre-abouts.json").writeText(it) },
    )
    /** The AI service that writes mix titles and sound searches (issue #665). */
    val ai = ChatApi(http) { settings.current }

    val selectors = SelectorStore(app)
    /** The home carousels set in Vibes (issue #253). */
    val carousels = CarouselStore(app)
    val searchHistory = SearchHistory(app)
    /** Other users' music shown alongside the user in use's (issue #141). */
    val guests: Guests by lazy { Guests(app, http, library, scope) }
    // A mix stays as it was made when the source filter changes (issue #486).
    val mixes = MixStore(app)
    /** Each song's play count per day as seen on the server, for On repeat's last 30 days (issue #495). */
    val playCounts = PlayCountLog(app)

    /**
     * Who answered [path] (a question about how songs sound, as AudioMuse-AI's API names it) the last time, or who
     * would be asked now: Siansa Beats, AudioMuse-AI, or nobody ([SoundBy]).
     */
    fun soundBy(path: String): SoundBy = audioMuse.answeredBy(path)

    /**
     * A sentence about whoever answers [path], from [words] given its name ("Siansa Beats found no path between
     * these"); with nobody to ask, why instead ([SoundBy.nobody]).
     */
    fun bySound(path: String, words: (String) -> String): String = SoundBy.said(settings.current, soundBy(path), path, words)

    /** Why nothing about sound can be asked right now: each service as it is, never "set up" what's already there. */
    fun noSound(path: String? = null): String = SoundBy.nobody(settings.current, path)

    /** "… found nothing [what]" by whoever was asked [path], or why nobody could be. */
    fun foundNothing(path: String, what: String): String = bySound(path) { "$it found nothing $what" }

    /** The source filter's key for mixes ([mixScopeKey]). */
    fun mixScope(): String = mixScopeKey(library.ownHidden.value, guests.others(), settings.current.syncFolders)
    /** Vibes made on Dscvr (issue #339). */
    val savedVibes = SavedVibes(app)
    /** What you played and when, all of it, in a database of its own. */
    val history = PlayHistory(app)
    /** What was last played as a whole, for Home's shortcuts (issue #271). */
    val recentPlays = RecentPlays(app)
    /** Shortcuts pinned to Home. */
    val pinnedShortcuts = PinnedShortcuts(app)
    /** What the queue was played from, for now playing's top. */
    val playingFrom = PlayingFrom { player.queueGeneration }
    /** How Liked songs and playlists are sorted (issue #257). */
    val listSort = ListSortStore(app)
    val library = LibraryRepository(app)
    /** What the database takes on the phone, and packing it (Settings › Storage › Database). */
    val databaseCare = DatabaseCare(library, history)
    /** What pages showed last, for their first frame when they're opened again. */
    val shownPages = ShownPages({ library.version.value })
    /** What servers answered about artists, albums and playlists, kept with the library. */
    val kept = KeptAnswers(library)
    val topSongs = TopSongs(app, source, library, kept, scope)

    init {
        CoverStore.init(app)
        if (BuildConfig.TV_APP) CoverStore.maxOriginalBytes = StorageBudget.ofTv(app).animatedMb * 1024L * 1024L
        val songAlbums = java.util.concurrent.ConcurrentHashMap<String, String>()
        CoverStore.albumCoverOfSong = { songCover ->
            songAlbums[songCover] ?: runBlocking { library.albumCoverOfSongCover(songCover) }?.also { songAlbums[songCover] = it }
        }
    }
    val sync = LibrarySync(source, library, settings, scope)

    init {
        // Disc covers follow their album's cover version (issue #639): read again after the library loads and after
        // each sync, so a cover replaced on the server shows everywhere, the mini player included.
        scope.launch {
            library.version.collectLatest {
                runCatching { CoverVersions.update(library.albumCovers()) }
                    .onFailure { AppLog.w("Cover", "Couldn't read the albums' cover versions: ${it.message}") }
            }
        }
        // What the server says of songs as they're read (liked, played, their stars) is kept with the library a moment
        // later; a sync, which reads them all, keeps it itself.
        SongFactsCache.onNews = {
            scope.launch {
                do delay(NEWS_PAUSE_MS) while (sync.progress.value.running)
                library.keepFacts()
            }
        }
    }

    val lastFm = LastFmApi(http)
    val listenBrainz = ListenBrainzApi(http)
    val scrobbler = Scrobbler(app, settings, source, lastFm, listenBrainz, scope,
        beats = { path, body -> beats.post(path, body) }, sourceOf = { id -> library.userOf(id) },
        albumArtistOf = { song -> song.albumId?.let { library.album(it) }?.artist },
        // A shown user's song is their listen in Siansa Beats (issue #1624).
        listenerOf = { user -> Scrobbler.beatsListenerFor(user, Users.active, settings.current) { guests.settingsOf(it).current } },
        // The server counts it; the phone's own copy of its plays follows without asking for the song again.
        counted = { song, at -> library.played(song.id, at) })
    val favorites = Favorites(subsonic, source, lastFm, settings, library, scope, beats = { path, body -> beats.post(path, body) })
    /** Favourite albums, starred in Navidrome (issue #275). */
    val favouriteAlbums = FavouriteAlbums(app, source, scope)
    /** Favourite artists, starred in Navidrome (issue #397). */
    val favouriteArtists = FavouriteArtists(app, source, scope)
    val ratings = Ratings(app, source, library, scope).also { ratings ->
        // Every song's stars, from the library: at the start, and after each sync.
        scope.launch { library.version.collectLatest { if (library.isSynced) ratings.learnFromLibrary() } }
    }
    /** Radios hearted on their page: in Your Library › Favourites, and as custom cards. */
    val favouriteRadios = FavouriteRadios(app, scope)

    /**
     * Songs kept on the phone as they play (and the next one in the queue), so replays start at once
     * and survive a bad connection. The oldest are removed when the chosen size is reached.
     */
    val songCache: SimpleCache by lazy {
        // Off (0) still needs room for the songs loaded ahead, which are removed once played.
        // The TV app has no page for the size and keeps far less: what its storage budget gives it (StorageBudget).
        val megabytes = if (BuildConfig.TV_APP) StorageBudget.ofTv(app).songsMb
            else settings.current.songCacheMb.let { if (it <= 0) 1024 else it.coerceAtLeast(100) }
        SimpleCache(
            File(app.cacheDir, "song_cache"),
            LeastRecentlyUsedCacheEvictor(megabytes * 1024L * 1024L),
            StandaloneDatabaseProvider(app),
        )
    }

    /** Albums, playlists and songs kept on the phone for listening without a connection. */
    val downloads = Downloads(app, source, library, streamHttp, { settings.current }, scope, transfers = transfers).also { d ->
        // "Only downloaded music": every list in the app shows only what's on the phone.
        library.downloadedOnly = { if (settings.current.downloadedOnly) d.shelf.value else null }
        scope.launch(CoroutineName("downloaded-only")) {
            // The books on the phone too, which Your Library then lists.
            combine(settings.state.map { it.downloadedOnly }.distinctUntilChanged(), d.shelf, bookDownloads.books) { on, shelf, books -> if (on) shelf to books.map { it.id to it.book?.title } else null }
                .distinctUntilChanged()
                .drop(1)
                .collect { library.bump() }
        }
        // Other users' music is checked for changes after each library sync.
        scope.launch(CoroutineName("guest-sync")) {
            sync.progress.map { it.phase to it.afresh }.distinctUntilChanged().collect { (phase, afresh) -> if (phase == SyncPhase.DONE) guests.syncAll(force = afresh) }
        }
        guests.beforeHiding = d::noteOthers
        guests.afterRemoving = { clearRemovedDownloads(d) }
        guests.start()
    }

    /** The server of the login in use, also for what [source] sends to another shown login's. */
    private fun ownSource(): MusicSource = when (settings.current.sourceKind) {
        SourceKind.EMBY -> emby
        SourceKind.JELLYFIN -> jellyfin
        else -> subsonic
    }

    /** Deletes the downloads that came with a removed login, but for what a login shown now has too. */
    private suspend fun clearRemovedDownloads(downloads: Downloads) =
        downloads.clearRemoved(Users.ids(app), mapOf<Int?, MusicSource>(null to ownSource()) + guests.others().associateWith { guests.apiOf(it) })

    /** What's kept beside downloaded songs, for without a connection: their lyrics, loudness, beats and keys. */
    val downloadExtras: DownloadExtras = DownloadExtras(
        library, kept, source,
        downloaded = { downloads.songs },
        lyricsOn = { settings.current.downloadLyrics },
        mayFetch = { !connection.current.offline && downloads.mayFetch() },
        measure = { ids -> profiles.fetchToKeep(ids) },
        scope,
    ).also { extras ->
        downloads.extras = extras
        // Songs downloaded before this, or while a service was away: once the start has settled.
        scope.launch(CoroutineName("download-extras")) {
            delay(EXTRAS_PAUSE_MS)
            extras.catchUp("at the start")
        }
        scope.launch(CoroutineName("download-lyrics")) {
            settings.state.map { it.downloadLyrics }.distinctUntilChanged().drop(1).collect { extras.catchUp(if (it) "lyrics turned on" else "lyrics turned off") }
        }
    }

    val historyApi = HistoryApi(http)
    /** The listening history kept by Siansa Beats, read back for the Time machine, the reports, Rediscover and taste. */
    // Your history is under your own server in Siansa Beats, whoever's music is shown (issue #1788: with your own
    // music hidden it was asked on the shown user's).
    val beatsHistory = BeatsHistory({ path -> beats.getAs(settings.current, path) }, { settings.current })
    /** On this day's lists from that history, made by Siansa Beats (1.5) with a cover for each. */
    val beatsOnThisDay = BeatsOnThisDay({ path -> beats.getAs(settings.current, path) }, { settings.current })
    /** The phone's play history in step with Siansa Beats' (1.4.6): what you played elsewhere, from there. */
    val playsInStep = PlaysInStep(beatsHistory, history) { ids -> library.genresOf(ids) }.also { plays ->
        scope.launch(CoroutineName("plays-in-step")) {
            delay(PLAYS_PAUSE_MS)
            while (true) {
                if (!connection.current.offline) runCatching { plays.sync() }.onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    AppLog.d("History", "Siansa Beats' listens weren't read: ${it.message}")
                }
                delay(PLAYS_EVERY_MS)
            }
        }
    }
    /** Home's mixes made by Siansa Beats from your listening (0.53), when they're switched on under its card. */
    // The last mixes kept on the phone, so Home shows them at once after a restart.
    private val beatsMixesFile get() = java.io.File(app.filesDir, Users.scoped("beats_mixes.json"))
    val beatsMixes = BeatsMixes(
        { path -> beats.get(path) }, { settings.current },
        loadKept = { beatsMixesFile.takeIf { it.exists() }?.readText() },
        saveKept = { text -> beatsMixesFile.writeText(text) },
        weather = { situation.weatherForMixes(settings.current.situation)?.forBeats },
        moment = { situation.momentForMixes(settings.current.situation) },
    )
    /** Portal › Your Sound, as Siansa Beats makes it from a stretch of your listening (1.3); each stretch kept on the phone. */
    private val portalPrefs by lazy { app.getSharedPreferences("portal", android.content.Context.MODE_PRIVATE) }
    val beatsPortal = BeatsPortal(
        { path -> beats.get(path) }, { settings.current },
        loadKept = { stretch -> java.io.File(app.filesDir, Users.scoped("beats_portal_${stretch.key}.json")).takeIf { it.exists() }?.readText() },
        saveKept = { stretch, text -> java.io.File(app.filesDir, Users.scoped("beats_portal_${stretch.key}.json")).writeText(text) },
        loadPicked = { portalPrefs.getString("stretch", null) },
        savePicked = { key -> portalPrefs.edit().putString("stretch", key).apply() },
    )
    private val othersPortals = java.util.concurrent.ConcurrentHashMap<Int, BeatsPortal>()

    /**
     * Portal › Your Sound of [user], a user shown with the one in use (Kids' beside Max's): asked under their own
     * login and kept on the phone apart, as their mixes are ([beatsMixesOf]). It shows the stretch the Portal has picked.
     */
    fun beatsPortalOf(user: Int): BeatsPortal = if (user == Users.active) beatsPortal else othersPortals.getOrPut(user) {
        BeatsPortal(
            { path -> beats.getAs(guests.settingsOf(user).current, path) }, { guests.settingsOf(user).current },
            loadKept = { stretch -> java.io.File(app.filesDir, "beats_portal_${stretch.key}__shown$user.json").takeIf { it.exists() }?.readText() },
            saveKept = { stretch, text -> java.io.File(app.filesDir, "beats_portal_${stretch.key}__shown$user.json").writeText(text) },
            whoseIs = { BeatsMixes.whoseName(guests.settingsOf(user).current.navidromeUser) },
            isOn = { beatsPortal.on },
        )
    }
    private val othersMixes = java.util.concurrent.ConcurrentHashMap<Int, BeatsMixes>()

    /**
     * Siansa Beats' mixes of [user], a user shown with the one in use (issue #1624; Kids' mixes beside
     * Max's): asked under their own login, kept on the phone apart, and asked while the user in use's are.
     */
    fun beatsMixesOf(user: Int): BeatsMixes = if (user == Users.active) beatsMixes else othersMixes.getOrPut(user) {
        val file = java.io.File(app.filesDir, "beats_mixes__shown$user.json")
        BeatsMixes(
            { path -> beats.getAs(guests.settingsOf(user).current, path) }, { guests.settingsOf(user).current },
            loadKept = { file.takeIf { it.exists() }?.readText() },
            saveKept = { text -> file.writeText(text) },
            weather = { situation.weatherForMixes(settings.current.situation)?.forBeats },
            moment = { situation.momentForMixes(settings.current.situation) },
            isOn = { beatsMixes.on },
        )
    }

    val beatsMixSettings = BeatsMixSettings({ path -> beats.get(path) }, { path, body -> beats.post(path, body) })
    val taste = Taste(this)
    val generator = MixGenerator(this)
    /** Today's mix as Siansa Beats makes it (1.8, issue #2025), while it makes Home's mixes. */
    val beatsToday = BeatsToday(
        { path, body -> beats.post(path, body) }, { settings.current }, { mixes.all() }, { mixes.save(it) }, { ids -> generator.songsOf(ids) },
        moment = {
            val allowed = settings.current.situation
            listOfNotNull(situation.weatherForMixes(allowed)?.forBeats?.let { "weather" to it }) + situation.momentForMixes(allowed)
        },
        scope = { mixScope() },
    )
    /** The mix Flow is playing, and what's set on the Flow page. */
    val flow: FlowMix by lazy { FlowMix(this) }
    val insights = Insights(this)
    /** Home's Time Machine card, kept on the phone and made again once a day (issue #1341). */
    val timeCards = TimeCards(this)
    /** What Home's rows showed last, so Home opens complete (HomeStore). */
    val homeStore = HomeStore(java.io.File(app.filesDir, Users.scoped("home")))
    val radios = Radios(this)
    /** Discover, worked out by Siansa Beats each night and kept on the phone to show at once (issue #1610). */
    private val discoverFile get() = java.io.File(app.filesDir, Users.scoped("beats_discover.json"))
    val discover = BeatsDiscover(
        { path -> beats.get(path) }, { path, body -> beats.post(path, body) }, { BeatsListens.listener(settings.current) },
        loadKept = { discoverFile.takeIf { it.exists() }?.readText() },
        saveKept = { text -> discoverFile.writeText(text) },
    )
    // A preview takes the mini player's place, so whatever it would show is paused, the book too (Gitar, #1634).
    // Only a loaded book is paused: pausing connects the book's service, which nobody without one needs (Gitar).
    val previews: PreviewPlayer by lazy { PreviewPlayer { player.pause(); if (bookPlayer.state.value.book != null) bookPlayer.pause() } }
    val notices = NoticeStore(app)
    /** The reports sent from this phone, and what became of them. */
    val myReports = MyReports(app, http)
    /** Crashes, sent only while Send crashes is on (Settings › Help). */
    val crashes = Crashes(app, http, myReports, scope) { settings.current.sourceKind.label }
    /** Whether the server and AudioMuse can be reached, for offline messages and playing only downloads. */
    val connection = Connection(app, http, { settings.current }, scope)
    val player = PlayerConnection(app, source).apply {
        downloads.playing = { state.value.isPlaying }
        isOffline = { connection.current.offline }
        onlyDownloads = { settings.current.downloadedOnly }
        isDownloaded = { downloads.isDownloaded(it) }
        onPlayStarted = { activePlayer.choose(MiniFor.MUSIC); bookPlayer.pause() }
    }
    /** Whether a DJ mix can run: AudioMuse and Siansa Beats answering ([DjReady]). */
    val djReady = DjReady()

    /** Why a DJ mix can't run now (a few words for its button), or null when it can. */
    fun djProblem(): String? = DjReady.problem(settings.current, connection.current, djReady.beats.value)

    init {
        scope.launch(CoroutineName("book-places")) {
            books.showKeptProgress()
            if (books.ready) {
                books.refreshProgress()
                bookDownloads.fillIn()
            }
        }
        scope.launch(CoroutineName("book-places-back")) {
            // Books listened to without a connection: where the listener got to is sent once there's one again.
            connection.state.map { it.offline }.distinctUntilChanged().drop(1).filter { offline -> !offline }.collect {
                if (!books.ready) return@collect
                bookPlayer.backOnline()
                books.refreshProgress(force = true)
                bookDownloads.fillIn()
            }
        }
        // Back home, or the server is up again: downloads that failed needn't wait out their pause.
        scope.launch(CoroutineName("downloads-server-back")) {
            connection.state.map { it.offline }.distinctUntilChanged().drop(1).filter { offline -> !offline }.collect {
                downloads.serverBack()
                clearRemovedDownloads(downloads)
            }
        }
    }

    init {
        // DJ mixes need Siansa Beats' beat grids (directly, or through its plugin on AudioMuse): checked at the start,
        // again every half hour (every two minutes while it doesn't answer), and from scratch when either is set up anew.
        scope.launch(CoroutineName("dj-ready")) {
            settings.state.map { Triple(it.audioMuseUrl, it.beatsUrl, it.beatsKey) }.distinctUntilChanged().drop(1).collect { djReady.forget() }
        }
        scope.launch(CoroutineName("dj-ready-check")) {
            while (true) {
                val s = settings.current
                // Siansa Beats directly when it's set up; else the plugin, once AudioMuse answers.
                if ((s.beatsReady || s.audioMuseReady && connection.current.audioMuse == true) && djReady.due()) {
                    val result = runCatching { profiles.check() }.getOrNull()
                    if (result != null) djReady.checked(result.ok, result.message)
                }
                delay(DJ_CHECK_LOOK_MS)
            }
        }
    }

    init {
        // The playing artist's popular songs, fetched ahead so their page shows them at once (issue #398). After
        // a short wait, so skipping through songs doesn't ask for every artist on the way.
        scope.launch(CoroutineName("top-songs-ahead")) {
            player.state.map { it.current?.artistId }.distinctUntilChanged().collectLatest { artistId ->
                if (artistId == null) return@collectLatest
                delay(TOP_SONGS_AHEAD_WAIT_MS)
                if (!connection.current.offline) topSongs.fetchAhead(artistId)
            }
        }
    }

    /** Your Stations (issue #353): the server's radio stations and the stations and podcasts added on this phone. */
    val stations = StationRepository(
        app.filesDir,
        http,
        { settings.current },
        WebStationPictures(http, "Siansa/" + (runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "dev")),
        scope,
        online = { !connection.current.offline },
    ) { subsonic.internetRadioStations() }

    /** Playlists kept only on this phone. */
    val localPlaylists = LocalPlaylists(app).also { local ->
        // Phone-only playlists are kept downloaded, so they play without a connection.
        scope.launch(CoroutineName("phone-playlist-downloads")) {
            local.all()
            // Also when the download list changes, so "Remove all downloads" doesn't leave them behind.
            combine(local.state.filterNotNull(), downloads.ids.map { it.items }.distinctUntilChanged()) { playlists, _ -> playlists }
                .collect { downloads.syncPhonePlaylists(it) }
        }
    }
    /** Every Navidrome playlist's songs kept on the phone (issue #251). */
    val playlistCache = PlaylistCache(app, source, library, kept).also { cache ->
        downloads.playlistSongs = { id -> cache.get(id).songs }
    }

    /** An album's songs, to play it: the library's, or the server's for one the library doesn't have. */
    suspend fun albumSongs(id: String): List<Song> =
        library.album(id)?.let { library.songsOf(it) }.orEmpty().ifEmpty { source.album(id).songs }

    /** A playlist's songs, to play it: one kept on this phone, or the server's, asked again only when it changed. */
    suspend fun playlistSongs(id: String): List<Song> =
        if (LocalPlaylists.isLocal(id)) localPlaylists.get(id)?.songs.orEmpty() else playlistCache.get(id).songs
    val playlists = PlaylistEditor(
        source,
        NavidromeNativeApi(http) { settings.current },
        library,
        localPlaylists,
        RemovedPlaylists(app),
        isOffline = { connection.current.offline },
        moved = { localId, made -> downloads.moveItem(OfflineItem.key(OfflineKind.PLAYLIST, localId), made.offlineItem()) },
        changed = { id -> playlistCache.refresh(id) },
        forgotten = { id -> playlistCache.forget(id) },
    )
    /** "Sounds like" from Navidrome's sonic similarity or AudioMuse (issue #208). */
    val sonic = Sonic(this)
    /** The moment a vibe's mix is made in: weather, movement, light, charging (issue #247). */
    val situation = SituationReader(app, http)
    /** Similar songs, albums and artists (issue #223). */
    val similar = Similar(this)
    /** Fresh photos for Home's artist radios (beta report 95a30366). */
    val artistPhotos = ArtistPhotos(source, library, kept).also { photos -> scope.launch { photos.load() } }

    // ---- What Siansa Beats answers about how songs sound (BeatsSound) ----

    init {
        val prefs = app.getSharedPreferences("beats_sound", android.content.Context.MODE_PRIVATE)
        // Its own path for each answer (Siansa Beats 0.44), kept as "name=path".
        val own = prefs.getStringSet("paths", emptySet()).orEmpty().mapNotNull { it.split("=", limit = 2).takeIf { p -> p.size == 2 }?.let { p -> p[0] to p[1] } }.toMap()
        BeatsSound.restore(prefs.getStringSet("answers", emptySet()).orEmpty(), own)
        BeatsSound.restoreTraits(prefs.getBoolean("traits", false))
        BeatsSound.onTraits = { has -> QuietWrites.save(prefs) { putBoolean("traits", has) } }
        BeatsSound.restoreMixes(prefs.getBoolean("mixes", false))
        BeatsSound.onMixes = { has -> QuietWrites.save(prefs) { putBoolean("mixes", has) } }
        BeatsSound.restoreToday(prefs.getBoolean("today", false))
        BeatsSound.onToday = { has -> QuietWrites.save(prefs) { putBoolean("today", has) } }
        BeatsSound.restorePortal(prefs.getBoolean("portal", false))
        BeatsSound.onPortal = { has -> QuietWrites.save(prefs) { putBoolean("portal", has) } }
        BeatsSound.restoreOnThisDay(prefs.getBoolean("on_this_day", false))
        BeatsSound.onOnThisDay = { has -> QuietWrites.save(prefs) { putBoolean("on_this_day", has) } }
        BeatsSound.restorePlans(prefs.getBoolean("plans", false))
        BeatsSound.onPlans = { has ->
            AppLog.i("Beats", if (has) "Siansa Beats plans the playlists with its AI: the phone's AI is off" else "Siansa Beats doesn't plan the playlists: the phone's AI is used, if set up")
            QuietWrites.save(prefs) { putBoolean("plans", has) }
        }
        BeatsSound.onChanged = { paths, where ->
            AppLog.i("Beats", if (paths.isEmpty()) "Siansa Beats doesn't answer what songs sound like (yet)"
            else "Siansa Beats answers what songs sound like: ${paths.joinToString { it.removePrefix("/api/") }}" +
                if (where.isEmpty()) " (at the paths from before 0.44)" else " (at its own paths)")
            QuietWrites.save(prefs) { putStringSet("answers", paths).putStringSet("paths", where.map { (name, path) -> "$name=$path" }.toSet()) }
        }
        // Asked at the start and whenever Siansa Beats' address or key changes, so what the app offers is current.
        scope.launch(CoroutineName("beats-sound")) {
            settings.state.map { it.beatsUrl to it.beatsKey }.distinctUntilChanged().collectLatest { (url, _) ->
                if (url.isBlank()) { BeatsSound.heard(emptySet()); BeatsSound.traits(false); BeatsSound.mixes(false); BeatsSound.today(false); BeatsSound.portal(false); BeatsSound.onThisDay(false) }
                else runCatching { beats.capabilities() }.onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    AppLog.d("Beats", "Siansa Beats' capabilities weren't read: ${it.message}")
                }
            }
        }
    }

    // ---- Covers kept on the phone: the server's stand-ins never, changed ones fetched fresh ----

    private val coverPrefs = app.getSharedPreferences("cover_refresh", android.content.Context.MODE_PRIVATE)

    @Volatile
    private var refreshCoversAfterSync = false

    /**
     * Sync all also checks the covers kept on the phone (CoverRefresh): after the library's sync when one was started
     * ([afterSync]), so it reads the library as it is now; else straight away.
     */
    fun refreshCovers(afterSync: Boolean) {
        if (afterSync) refreshCoversAfterSync = true
        else scope.launch(CoroutineName("cover-refresh")) { runCoverRefresh(askServer = true) }
    }

    private suspend fun runCoverRefresh(askServer: Boolean) = runCatching {
        CoverRefresh.run(app, this, askServer)
    }.onFailure {
        if (it is kotlinx.coroutines.CancellationException) throw it
        AppLog.w("Covers", "Cover refresh failed: ${it.javaClass.simpleName}: ${it.message}")
    }.getOrNull()

    init {
        StandIns.restore(coverPrefs.getStringSet("stand_ins", emptySet()).orEmpty())
        StandIns.onLearned = { prints ->
            AppLog.i("Covers", "The server sent a stand-in picture not seen before (${prints.size} known now)")
            QuietWrites.save(coverPrefs) { putStringSet("stand_ins", prints.mapTo(HashSet()) { it.toString() }) }
        }
        // The server's version of each kept cover whose id has none, for Sync all to ask about.
        val etags = app.getSharedPreferences("cover_etags", android.content.Context.MODE_PRIVATE)
        scope.launch(Dispatchers.IO) {
            CoverEtags.restore(etags.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap())
        }
        CoverEtags.onChanged = { key, etag ->
            QuietWrites.save(etags) { if (etag == null) remove(key) else putString(key, etag) }
        }
        // Emby's and Jellyfin's picture tags: an item seen with a new one has its kept covers fetched fresh.
        val tags = File(app.filesDir, "cover-tags.txt")
        CoverVersions.kept = { runCatching { tags.takeIf { it.exists() }?.readText() }.getOrNull() }
        CoverVersions.onChanged = { id ->
            AppLog.i("Covers", "Cover $id changed on the server: fetched fresh at its next showing")
            runCatching { CoverCache.forget(coil3.SingletonImageLoader.get(app), id) }
        }
        scope.launch(CoroutineName("cover-tags")) {
            library.version.collectLatest {
                kotlinx.coroutines.delay(2_000)
                CoverVersions.dump()?.let { text -> kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { tags.writeText(text) } } }
            }
        }
        scope.launch(CoroutineName("cover-refresh")) {
            sync.progress.map { it.phase }.distinctUntilChanged().collect { phase ->
                if (!refreshCoversAfterSync || (phase != SyncPhase.DONE && phase != SyncPhase.FAILED)) return@collect
                refreshCoversAfterSync = false
                if (phase == SyncPhase.DONE) launch { runCoverRefresh(askServer = true) }
            }
        }
        // Once after updating: the stand-ins earlier versions kept are removed, without asking the server anything.
        if (!coverPrefs.getBoolean("stand_ins_removed", false)) {
            scope.launch(CoroutineName("cover-clean-up")) {
                kotlinx.coroutines.delay(20_000)
                if (runCoverRefresh(askServer = false) != null) {
                    QuietWrites.save(coverPrefs) { putBoolean("stand_ins_removed", true) }
                }
            }
        }
    }
    /** Roll the dice on Home (issue #347). */
    val dice = Dice(this)
    /** The sonic fingerprint, on its page and the Portal (issue #216). */
    val fingerprint = SonicFingerprint(this)
    val songRadio = SongRadio(this)
    /** Today's mixes carry on where you left them (issue #269). */
    val mixResume = MixResume(this, app)
    /** The last queue, for "play" from headphones or a car after Android closed Siansa (issue #1752). */
    val lastQueue = LastQueue(app)
    /** Your own cards on Made for you (issue #274). */
    val cards = MadeForYouCards(this, app)
    /** Custom cards pinned to Home (issue #622). */
    val pinnedCards = PinnedCards(this, app)
    val songPath = SongPath(this)
    val sleepTimer = SleepTimer()
    val windDown = WindDown(this)
    /** Keep playing: songs added when the queue is about to end (issue #337). */
    /** A genre's radio: 30 random songs of it, more as the queue ends. Before Keep playing, which asks it. */
    val genreRadio = GenreRadio(this)
    val continuousPlay = ContinuousPlay(this)
}

/**
 * The equaliser pre-amp to use after the ReplayGain pre-amp went away: the old level when one was set and
 * the equaliser's is still at 0 (within the equaliser's range), else null (nothing to move).
 */
fun movedPreamp(oldReplayGainPreamp: Float, equaliserPreamp: Float): Float? {
    if (oldReplayGainPreamp == 0f || equaliserPreamp != 0f) return null
    return oldReplayGainPreamp.coerceIn(-app.siansa.playback.EqSettings.MAX_PREAMP_DB, app.siansa.playback.EqSettings.MAX_PREAMP_DB)
}

/** How long a song plays before its artist's popular songs are fetched ahead (issue #398). */
private const val TOP_SONGS_AHEAD_WAIT_MS = 5_000L
/** How often the DJ check looks whether the plugin is due to be asked again (it asks only every 2 or 30 minutes). */
private const val DJ_CHECK_LOOK_MS = 15_000L
