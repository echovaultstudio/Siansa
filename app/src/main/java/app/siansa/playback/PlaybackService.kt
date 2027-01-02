package app.siansa.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.OptIn
import app.siansa.playback.dlna.Dlna
import app.siansa.playback.dlna.DlnaPlayer
import app.siansa.playback.dlna.LanWatch
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import app.siansa.car.CarCoverProvider
import app.siansa.car.CarSessionCallback
import app.siansa.car.CarTree
import app.siansa.car.GraphCarLibrary
import app.siansa.AppGraph
import app.siansa.BuildConfig
import app.siansa.playback.engine.AudioEngine
import app.siansa.AppEntry
import app.siansa.SiansaApp
import app.siansa.data.OutsideMedia
import app.siansa.data.PlayEvent
import app.siansa.data.Song
import app.siansa.log.AppLog
import app.siansa.log.Level
import app.siansa.log.Trace
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Collections

internal const val FALLBACK_KBPS = 320

/** The stuck-song rescue leaves the last seconds of a song alone: the player is finishing it (issue #860). */
private const val END_GRACE_MS = 3_000L
/** A song that moved on at this many looks in a row, a second apart, really plays. */
private const val HEARD_LOOKS = 3
/** The queue is saved this long after it last changed, so a burst of changes (a DJ mix reshaped) is saved once. */
private const val SAVE_QUEUE_WAIT_MS = 2_000L
/** While the music plays, where it is gets saved this often (only the place, unless the songs changed). */
private const val SAVE_QUEUE_EVERY_MS = 10_000L
/** How long music stays on a TV that Cast lost touch with, waiting for it to come back (issue #114). */
private const val CAST_RESUME_WAIT_MS = 30_000L
/** How long after the TV screen closed by itself joining it again still carries the music on (issue #972). */
internal const val REJOIN_PLAY_MS = 30_000L

/** How long songs may take to get ready for the TV (their file types asked from the server) before they go anyway. */
private const val CAST_PREP_MS = 3_000L

/** A queue message this big is near Cast's 64 KB limit. */
private const val CAST_MESSAGE_WARN_BYTES = 56 * 1024

/** How often a server with a playback timeline (Emby) hears where the playing song is (issue #113). */
private const val TIMELINE_MS = 30_000L


/**
 * Background playback with a media notification, lock-screen controls, ReplayGain, transcoding and scrobbling.
 * While casting, the media session drives a [TvPlayer] instead of the phone's own player.
 * A library service, so Android Auto can browse the music and play from it (issue #62, see [CarTree]).
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    internal var session: MediaLibrarySession? = null
    internal lateinit var exo: ExoPlayer
    /** Whether the last output opened was a bitstream to the receiver (issue #860), so a stall is never "fixed" by converting. */
    @Volatile private var bitstreamOut = false
    /** [exo] as the rest of the app sees it: converted songs seek on Navidrome (issue #162). */
    internal lateinit var phone: ServerSeekPlayer
    /** The Chromecast or Google TV, playing the phone's queue (issue #114). */
    internal var castPlayer: TvPlayer? = null
    /** The phone lost touch with the TV for a moment (Cast suspended the session); it may come back (issue #114). */
    internal var castSuspended = false
    /** Whether the music was playing on a TV the phone is joining again (issue #972), and when it asked. */
    internal var rejoinPlay = false
    internal var rejoinAskedAt = 0L
    internal var dlnaPlayer: DlnaPlayer? = null
    /** Follows the Wi-Fi while music plays on a DLNA device, to bring it back the moment the phone leaves (issue #624). */
    internal var lanWatch: LanWatch? = null
    // Where the music was on the TV as casting began to end, in case the TV forgets its queue while stopping.
    internal var castSaved: CastSpot<MediaItem>? = null
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** What the play history is told, one thing after another: how long a song was heard before that the next one started. */
    private val inOrder = Dispatchers.IO.limitedParallelism(1)
    internal lateinit var graph: AppGraph
    internal var events: Events? = null
    internal var crossfader: Fader? = null
    /** The new audio engine (issue #826), in Siansa Dev: one output every music player is mixed into. */
    private var engine: AudioEngine? = null
    /** The main player's sink with its two ways out: through the mixer, or straight to the phone's output (Untouched playback). */
    internal var soundSwitch: app.siansa.playback.engine.SwitchSink? = null

    // Untouched playback set aside for a DJ mix (issue #1345): when, and whether the mix has been seen playing since.
    internal var untouchedPausedAt = 0L
    internal var djSeenWhilePaused = false

    internal val djElsewhere = DjElsewhere()

    internal var cacheFactory: CacheDataSource.Factory? = null
    internal var precacheJob: Job? = null
    internal var precacheWriter: CacheWriter? = null
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // The quality chosen when a song's stream first opens, so a network change can't switch format mid-song.
    internal val chosenKbps: MutableMap<String, Int> = Collections.synchronizedMap(object : LinkedHashMap<String, Int>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?) = size > 200
    })

    override fun onCreate() {
        super.onCreate()
        graph = (application as SiansaApp).graph

        val mixer = if (BuildConfig.MIXER_ENGINE) AudioEngine(this) else null
        engine = mixer
        val mainMix = mixer?.deck("main")
        val tailMix = mixer?.deck("tail")
        val built = PlayerFactory.build(this, graph, ::kbpsFor, engine = mixer, mixDeck = mainMix, passthrough = BuildConfig.TV_APP,
            untouched = { graph.settings.current.untouchedNow }, loadsAhead = ::loadsAhead)
        exo = built.player
        soundSwitch = built.switch
        if (built.switch?.isDirect == true) AppLog.i("Player", "Untouched playback is on: each song goes out at its own rate, nothing is blended")
        val player = ServerSeekPlayer(
            exo,
            converted = { id -> !OutsideMedia.isOutside(id) && graph.downloads.fileFor(id) == null && !keepsOriginal(id) && (chosenKbps[id] ?: Streaming.bitrate(this, graph.settings.current)) > 0 },
            durationMsOf = { id -> SongRegistry.get(id)?.durationSec?.takeIf { it > 0 }?.let { it * 1000L } },
        )
        phone = player
        cacheFactory = built.cacheFactory
        events = Events(player).also { player.addListener(it) }
        // The queue and where it is, saved for "play" from headphones or a car after Android closed Siansa (issue #1752).
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, changes: Player.Events) {
                if (changes.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_POSITION_DISCONTINUITY)) {
                    handler.removeCallbacks(saveQueueSoon)
                    handler.postDelayed(saveQueueSoon, SAVE_QUEUE_WAIT_MS)
                }
                if (changes.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) upcomingChanged(p)
                // Where the song is, every few seconds while it plays: Android may close Siansa without warning.
                if (changes.contains(Player.EVENT_IS_PLAYING_CHANGED)) {
                    handler.removeCallbacks(queueTick)
                    if (p.isPlaying) handler.postDelayed(queueTick, SAVE_QUEUE_EVERY_MS)
                }
            }
        })
        // Crossfades work on the ExoPlayer itself: only songs it can jump in (originals, downloads, the cache) fade.
        crossfader = if (mixer != null && mainMix != null && tailMix != null) MixedCrossfader(
            main = exo,
            handler = handler,
            engine = mixer,
            mainMix = mainMix,
            newTail = { PlayerFactory.build(this, graph, ::kbpsFor, handleAudioFocus = false, engine = mixer, mixDeck = tailMix) },
            settings = { graph.settings.current },
            profiles = graph.profiles,
            levelOf = { song -> Levelling.songVolume(song, graph.settings.current, graph.profiles.cached(song.id), events?.around(song, exo) ?: Levelling.Around()) },
            sleepLevel = { sleepLevel },
            // A Dolby or DTS song going to the receiver as a bitstream can't be mixed (issue #860): no blend into or out of it.
            allowed = { session?.player === phone && !exo.pauseAtEndOfMediaItems && graph.sleepTimer.state.value?.finishing != true && !passthroughNearby() &&
                // Nor can a song that goes straight to the phone's output (Untouched playback).
                soundSwitch?.isDirect != true },
            onLevel = { if (session?.player === phone) applyVolume(phone) },
            // Past the mix by design too: untouched, the mix is silent while the song plays, and that's no fault.
            bitstream = { soundSwitch?.isDirect == true || Passthrough.pastTheMix(bitstreamOut, exo.audioFormat?.sampleMimeType) },
            inDjRadio = { djPlayback(exo) },
            advice = graph.blendAdvice,
            meets = graph.meetPoints,
        ).also { it.start() } else Crossfader(
            main = exo,
            handler = handler,
            newTail = { PlayerFactory.build(this, graph, ::kbpsFor, handleAudioFocus = false) },
            settings = { graph.settings.current },
            profiles = graph.profiles,
            mainDeck = built.deck,
            levelOf = { song -> Levelling.songVolume(song, graph.settings.current, graph.profiles.cached(song.id), events?.around(song, exo) ?: Levelling.Around()) },
            sleepLevel = { sleepLevel },
            // A Dolby or DTS song going to the receiver as a bitstream can't be mixed (issue #860): no blend into or out of it.
            allowed = { session?.player === phone && !exo.pauseAtEndOfMediaItems && graph.sleepTimer.state.value?.finishing != true && !passthroughNearby() &&
                // Nor can a song that goes straight to the phone's output (Untouched playback).
                soundSwitch?.isDirect != true },
            onLevel = { if (session?.player === phone) applyVolume(phone) },
            inDjRadio = { djPlayback(exo) },
            advice = graph.blendAdvice,
            meets = graph.meetPoints,
        ).also { it.start() }
        exo.addAnalyticsListener(PlaybackDiagnostics(exo, this))
        exo.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
                AppLog.i("Audio", "Decoder $decoderName")
            }
            // A song sent to the receiver unchanged (issue #860): noted, so it never blends with its neighbours.
            override fun onAudioTrackInitialized(eventTime: AnalyticsListener.EventTime, audioTrackConfig: AudioSink.AudioTrackConfig) {
                bitstreamOut = !androidx.media3.common.util.Util.isEncodingLinearPcm(audioTrackConfig.encoding)
                if (!bitstreamOut) return
                val id = exo.currentMediaItem?.mediaId ?: return
                Passthrough.played.add(id)
                AppLog.i("Audio", "Song $id: ${Passthrough.name(exo.audioFormat?.sampleMimeType)} sent to the receiver unchanged (passthrough)")
            }
        })

        val openApp = PendingIntent.getActivity(
            this,
            0,
            AppEntry.intent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // The app's queue changes, and Android Auto's browsing, search and playback (issue #62).
        val car = CarTree(app.siansa.car.CarLibraryOrStandIn(GraphCarLibrary(graph))) { cover -> CarCoverProvider.uriFor(this, cover) }
        session = MediaLibrarySession.Builder(this, player, CarSessionCallback(graph, car))
            .setSessionActivity(openApp)
            .setBitmapLoader(CoverBitmapLoader(this, graph.scope) { graph.source.coverUrl(it, app.siansa.ui.SMALL_COVER) })
            .setMediaButtonPreferences(shownButtons)
            .build()
        // Like, Shuffle and Repeat in the car follow the song and what's set (issue #1042); a like made in the app too.
        showButtons()
        mainScope.launch { graph.favorites.changes.collect { showButtons() } }
        mainScope.launch { combine(graph.songRadio.seed, app.siansa.mix.AlbumDjMix.playing) { _, _ -> }.collect { sayDjElsewhere() } }
        // A late notification's foreground start, refused in the background, no longer crashes the app (0.52.0-dev).
        setMediaNotificationProvider(
            SafeNotificationProvider(androidx.media3.session.DefaultMediaNotificationProvider.Builder(applicationContext).build()) {
                AppLog.w("Player", "Android would not put playback in the foreground from the background; it plays on, and the notification catches up on the next change")
            },
        )
        // Android may refuse to start the service in the foreground; the player waits instead of the app crashing (issue #602).
        setListener(object : Listener {
            override fun onForegroundServiceStartNotAllowedException() {
                // Sound already playing plays on (the music stopped once a resume from the background
                // skipped the foreground): pausing it would stop it for sure, playing on only may.
                if (session?.player?.isPlaying == true) {
                    AppLog.w("Player", "Android would not put playback back in the foreground; it plays on, but Android may cut its network while the screen is off (turning off battery optimisation for Siansa helps)",
                        event = "playback.foreground_refused", fields = mapOf("action" to "play_on"))
                    return
                }
                AppLog.w("Player", "Android would not start playback in the foreground; paused instead")
                session?.player?.pause()
            }
        })

        // The sleep timer: check it while it runs, and put everything back when it's turned off.
        mainScope.launch {
            graph.sleepTimer.state.collect { timer ->
                handler.removeCallbacks(sleepTick)
                if (timer == null) endSleepFade(exo) else handler.post(sleepTick)
            }
        }

        // Casting: playback moves to the TV when a Cast session starts and back when it ends.
        Cast.whenReady(this) { cast ->
            if (session == null) return@whenReady
            CastSettings.load(this)
            // The TV plays the phone's queue a few songs at a time; the phone keeps the queue (issue #114).
            val tv = TvPlayer(CastItems(graph.source), { Cast.currentSession() }, castPrep)
            castPlayer = tv
            cast.sessionManager.addSessionManagerListener(object : SessionManagerListener<CastSession> {
                override fun onSessionEnding(castSession: CastSession) {
                    if (session?.player === tv) castSaved = spotOf(tv)
                }
                override fun onSessionStarting(castSession: CastSession) { castSaved = null }
                override fun onSessionStarted(castSession: CastSession, sessionId: String) {
                    tv.attach(castSession)
                    castAvailable(tv)
                }
                override fun onSessionStartFailed(castSession: CastSession, error: Int) {}
                override fun onSessionEnded(castSession: CastSession, error: Int) {
                    // The TV screen closing by itself is joined again, and the music carries on there (issue #972).
                    val wasPlaying = session?.player === tv && tv.playWhenReady
                    if (Cast.rejoinIfWorth(this@PlaybackService, castSession.castDevice?.deviceId, error)) {
                        rejoinPlay = wasPlaying
                        rejoinAskedAt = android.os.SystemClock.elapsedRealtime()
                    }
                    tv.detach()
                    castEnded()
                }
                override fun onSessionResuming(castSession: CastSession, sessionId: String) {}
                override fun onSessionResumed(castSession: CastSession, wasSuspended: Boolean) {
                    castSuspended = false
                    handler.removeCallbacks(castGaveUp)
                    tv.attach(castSession)
                    castAvailable(tv)
                }
                override fun onSessionResumeFailed(castSession: CastSession, error: Int) {
                    tv.detach()
                    castEnded()
                }
                override fun onSessionSuspended(castSession: CastSession, reason: Int) {
                    castSuspended = true
                    if (session?.player === tv) castSaved = spotOf(tv)
                    handler.post(castGone)
                }
            }, CastSession::class.java)
            Cast.currentSession()?.takeIf { it.isConnected }?.let { cs ->
                tv.attach(cs)
                castAvailable(tv)
            }
        }

        // DLNA (TVs and speakers without Chromecast): follows the device picked in the app.
        scope.launch(Dispatchers.Main) {
            Dlna.selected.collect { device -> onDlnaDevice(device) }
        }
        // A TV or speaker given up on: a note on screen, so the change isn't a mystery (issue #624).
        scope.launch {
            Dlna.lostDevices.collect { name -> graph.player.notice("Lost the connection to $name. The music is paused on the phone.") }
        }

        // The music server can be reached again: a song that stopped for want of it goes on.
        scope.launch(Dispatchers.Main) {
            graph.connection.state.map { it.offline }.distinctUntilChanged().collect { offline -> if (!offline) events?.connectionBack() }
        }

        // A new quality in Settings → Playback applies straight away: the current song is loaded again at it.
        scope.launch {
            graph.settings.state
                .map { it.transcodeWifiKbps to it.transcodeMobileKbps }
                .distinctUntilChanged()
                .drop(1)
                .collect { withContext(Dispatchers.Main) { onQualitySettingsChanged() } }
        }

        // The listener's fades (Settings › Playback › Fades, issue #1368): the engine has them for the next start or stop.
        scope.launch {
            graph.settings.state.map { it.fadeInMs to it.fadeOutMs }.distinctUntilChanged().collect { (fadeIn, fadeOut) ->
                mixer?.fadeInMs = fadeIn
                mixer?.fadeOutMs = fadeOut
                AppLog.i("Engine", "Fades: in ${if (fadeIn == 0) "off" else "$fadeIn ms"}, out ${if (fadeOut == 0) "off" else "$fadeOut ms"}")
            }
        }

        scope.launch {
            graph.settings.state
                .map { it.untouchedNow }
                .distinctUntilChanged()
                .drop(1)
                .collect { withContext(Dispatchers.Main) { onSoundPathChanged() } }
        }
        // Set aside for a DJ mix (issue #1345): from now it's watched for the mix's end.
        scope.launch {
            graph.settings.state.map { it.untouchedPaused }.distinctUntilChanged().collect { paused ->
                withContext(Dispatchers.Main) { untouchedPausedAt = if (paused) android.os.SystemClock.elapsedRealtime() else 0L; djSeenWhilePaused = false }
            }
        }

        // Levelling changed in Settings (ReplayGain, or where loudness comes from): applies to this song too.
        scope.launch {
            graph.settings.state
                .map { Triple(it.replayGain, it.loudnessSource, it.loudnessTarget) }
                .distinctUntilChanged()
                .drop(1)
                .collect { withContext(Dispatchers.Main) { events?.relevel() } }
        }

        // Send any listens that were waiting from an earlier session.
        scope.launch { runCatching { graph.scrobbler.flush() } }
    }

    internal val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /** The title a radio station's stream last sent (ICY), with the station's id (issue #353). */
    internal var streamTitle: Pair<String, String>? = null

    internal var reloads = 0

    internal var precachedFor: String? = null

    /** This song and the ones [precacheNext] last loaded ahead after it, in order. */
    internal var precachedIds: List<String> = emptyList()

    /** The id of the song that's on, read as the player opens a song, on a thread of its own ([loadsAhead]). */
    @Volatile internal var thisSong: String? = null

    /** What the player didn't put in the song cache, leaving it to loading ahead ([loadsAhead]). */
    internal val streamedPast = StreamedPast()

    // ---- Sleep timer: finish the song, fade out over its last seconds, then pause ----

    /** The ReplayGain volume of the current song, and how far the sleep timer has faded it (1 = not at all). */
    internal var baseVolume = 1f
    private var baseSource = Levelling.Source.NONE
    /** Smart levelling takes a queue of up to this many songs, all from one album, as that album. */
    private val ONE_ALBUM_MOST = 300
    internal var sleepLevel = 1f

    /** Every second while the timer runs, ten times a second while the last song fades out. */
    private val sleepTick = object : Runnable {
        override fun run() {
            val player = session?.player ?: return
            // On a TV or speaker the phone can't fade its volume or stop it at the song's end: it pauses it instead.
            val onPhone = player === phone
            val timer = graph.sleepTimer
            val now = timer.now()
            if (timer.state.value?.isTimeUp(now) == true) {
                if (!player.playWhenReady) {
                    AppLog.i("Sleep", "Time is up while nothing is playing; timer off")
                    timer.done()
                    return
                }
                timer.timeUp(songLeftMs(player))
            }
            val state = timer.state.value ?: return
            if (state.finishing) {
                // The player itself pauses at the song's end, so the next song never starts.
                if (onPhone && state.cutAt == null && !exo.pauseAtEndOfMediaItems) exo.pauseAtEndOfMediaItems = true
                val left = state.cutAt?.let { it - now } ?: songLeftMs(player)
                if (onPhone) {
                    val level = sleepFade(left)
                    if (level != sleepLevel) {
                        sleepLevel = level
                        applyVolume(player)
                    }
                }
                if (sleepPauseNow(onPhone, state, left)) {
                    if (!onPhone) AppLog.i("Sleep", "Pausing the TV or speaker")
                    player.pause()
                    timer.done()
                    return
                }
            }
            handler.postDelayed(this, if (state.finishing) 100 else 1_000)
        }
    }

    /**
     * Cast let go of the TV. A session that's only suspended (the phone's network dropped for a moment, as when a VPN
     * reconnects) usually comes back within seconds with the music still playing there, so the music stays with the
     * TV for [CAST_RESUME_WAIT_MS] instead of moving to the phone and straight back, which loaded the queue on the TV
     * again (0.52.0-dev). An ended session brings it back to the phone.
     */
    private val castGone = Runnable {
        val tv = castPlayer ?: return@Runnable
        if (session?.player !== tv) return@Runnable
        if (castSuspended) {
            AppLog.i("Cast", "Lost touch with the TV for a moment; the music stays there while Cast reconnects")
            handler.removeCallbacks(castGaveUp)
            handler.postDelayed(castGaveUp, CAST_RESUME_WAIT_MS)
        } else {
            moveTo(phone)
        }
    }

    /** The TV didn't come back after a moment away: the music comes back to the phone. */
    internal val castGaveUp = Runnable {
        castSuspended = false
        val tv = castPlayer ?: return@Runnable
        if (session?.player !== tv || tv.connected) return@Runnable
        AppLog.w("Cast", "The TV didn't come back within ${CAST_RESUME_WAIT_MS / 1000}s")
        moveTo(phone)
    }

    /**
     * Gets songs ready for the TV (issue #114): in lossless quality, the file types the library doesn't keep are asked
     * from the server first, so each song goes as it is or as FLAC rather than as MP3. At most [CAST_PREP_MS].
     */
    private val castPrep = object : TvPlayer.Prep {
        override fun needs(items: List<MediaItem>): Boolean {
            val songs = items.map { it.toSong() }
            val quality = CastSettings.quality.value
            val unknown = quality == CastQuality.Lossless && CastFormats.worthAsking(songs).isNotEmpty()
            if (!unknown) describe(items, songs, quality)
            return unknown
        }

        override fun run(items: List<MediaItem>, done: () -> Unit) {
            val songs = items.map { it.toSong() }
            mainScope.launch {
                val learned = withTimeoutOrNull(CAST_PREP_MS) { withContext(Dispatchers.IO) { CastFormats.learn(graph.source, songs) } }
                if (learned == null) AppLog.w("Cast", "The server didn't say the songs' file types within ${CAST_PREP_MS / 1000}s; those go as MP3")
                describe(items, songs, CastSettings.quality.value)
                done()
            }
        }

        private fun describe(items: List<MediaItem>, songs: List<Song>, quality: CastQuality) {
            if (songs.isEmpty()) return
            val summary = CastFormats.summary(songs.map { CastFormats.suffixOf(it) }, quality, graph.source.streamUrl(songs.first().id))
            // About what the message to the TV weighs: Cast takes at most 64 KB (a 497-song queue never arrived, 0.52.0-dev).
            val converter = CastItems(graph.source)
            val bytes = runCatching { items.sumOf { converter.toMediaQueueItem(it).toJson().toString().length } }.getOrDefault(-1)
            AppLog.i("Cast", "To the TV: ${songs.size} songs (${bytes / 1024} KB), ${summary.describe(quality)}")
            if (bytes > CAST_MESSAGE_WARN_BYTES) AppLog.w("Cast", "That's near Cast's 64 KB limit for one message: the TV may not take it")
        }
    }

    /** The book session (issue #521), made when the first book controller connects. */
    private var books: BookSession? = null

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        if (controllerInfo.connectionHints.getBoolean(BookSession.HINT_BOOKS, false)) {
            val b = books ?: BookSession(this, graph, pauseMusic = { session?.player?.pause() }).also {
                books = it
                addSession(it.session)
                // A book starting pauses the music (in BookSession); music starting pauses the book.
                session?.player?.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) it.player.pause() }
                })
            }
            return b.session
        }
        return session
    }

    /**
     * The notification always asks for the foreground when Media3 says it should, also while the song is still loading:
     * "play" from a headset with Siansa closed starts the service on the promise that it goes there within seconds, and
     * Android kills the app when it doesn't. Waiting for the sound broke that promise when the server didn't answer.
     * Android's refusal from the background (issue #602) is caught in [showNotification] and [SafeNotificationProvider].
     */
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        // One notification for two sessions: it's always the one's that is playing (or played last), whichever
        // session has news, so the lock screen never shows a paused podcast over a playing song.
        val shown = notificationSession()
        if (shown != null && shown !== session) {
            AppLog.d("Player", "Notification stays with ${if (shown === books?.session) "the book" else "the music"}: news from the other player")
            return showNotification(shown, startInForegroundRequired)
        }
        showNotification(session, startInForegroundRequired)
    }

    /** The session the notification is for now ([notificationFor]); null when there's only the one asking. */
    private fun notificationSession(): MediaSession? {
        val book = books ?: return null
        val music = session ?: return null
        val now = Players(music.player.mediaItemCount > 0, music.player.isPlaying, book.player.mediaItemCount > 0, book.player.isPlaying)
        return when (notificationFor(graph.activePlayer.state.value, now)) {
            MiniFor.MUSIC -> music
            MiniFor.BOOK -> book.session
            MiniFor.NONE -> null
        }
    }

    private fun showNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        try {
            super.onUpdateNotification(session, startInForegroundRequired)
        } catch (e: IllegalStateException) {
            // Asking from the background (a resume from the notification or headphones after a long pause, a song
            // still loading) is usually allowed; when Android refuses, the music plays on rather than the app crashing.
            if (!refusedForeground(e)) throw e
            AppLog.w("Player", "Android would not put playback back in the foreground; it plays on, but Android may cut its network while the screen is off (turning off battery optimisation for Siansa helps)",
                event = "playback.foreground_refused", fields = mapOf("action" to "play_on"))
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        val book = books?.player
        val busy = (player != null && player.playWhenReady && player.mediaItemCount > 0) ||
            (book != null && book.playWhenReady && book.mediaItemCount > 0)
        if (!busy) stopSelf()
    }

    /** Saves the queue as it is now ([LastQueue]); an empty queue leaves the last one saved. */
    private fun saveQueue() {
        val player = session?.player ?: return
        // Only the songs that are kept are read in full: a long queue would hold up the app every few seconds (issue #1804).
        val kept = savedPlacesOf(player.mediaItemCount, player.currentMediaItemIndex) { player.getMediaItemAt(it).mediaId } ?: return
        val songs = kept.places.map { player.getMediaItemAt(it).toSong() }
        graph.lastQueue.save(SavedQueue(songs, kept.index, player.currentPosition.coerceAtLeast(0)))
    }

    private val saveQueueSoon = Runnable { runCatching { saveQueue() }.onFailure { AppLog.d("Player", "Couldn't save the queue: ${it.message}") } }

    private val queueTick = object : Runnable {
        override fun run() {
            saveQueueSoon.run()
            if (session?.player?.isPlaying == true) handler.postDelayed(this, SAVE_QUEUE_EVERY_MS)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(saveQueueSoon)
        handler.removeCallbacks(queueTick)
        runCatching { saveQueue() }
        handler.removeCallbacks(sleepTick)
        mainScope.cancel()
        // Closing the player session ends the wind down too, so the sleep sheet opens with it off (issue #330).
        graph.sleepTimer.setWindDown(false)
        graph.sleepTimer.cancel()
        events?.stopWatches()
        precacheWriter?.cancel()
        events?.finishCurrent()
        handler.removeCallbacks(castGone)
        handler.removeCallbacks(castGaveUp)
        castPlayer?.release()
        lanWatch?.stop()
        lanWatch = null
        dlnaPlayer?.release()
        dlnaPlayer = null
        crossfader?.release()
        crossfader = null
        exo.release()
        engine?.release()
        engine = null
        books?.release()
        books = null
        session?.release()
        session = null
        scope.cancel()
        super.onDestroy()
    }

    /**
     * Tracks how long each song is actually heard, for scrobbling, and applies ReplayGain. Follows playback
     * to a Cast device and back; the phone-only parts (ReplayGain, pre-caching, watchdogs) rest meanwhile.
     */
    private var shownButtons = app.siansa.car.CarButtons.buttons(liked = null, shuffle = false, repeat = Player.REPEAT_MODE_OFF)

    /** Like, Shuffle and Repeat as they're set now, for the car and the notification ([app.siansa.car.CarButtons]). */
    internal fun showButtons() {
        val session = session ?: return
        val player = session.player
        val song = player.currentMediaItem?.toSong()?.takeUnless { OutsideMedia.isOutside(it.id) }
        val buttons = app.siansa.car.CarButtons.buttons(song?.let { graph.favorites.isLiked(it) }, player.shuffleModeEnabled, player.repeatMode)
        if (buttons == shownButtons) return
        shownButtons = buttons
        session.setMediaButtonPreferences(buttons)
    }

    internal inner class Events(private var player: Player) : Player.Listener {
        private var current: Song? = null
        // The song playing when playback moved between phone and TV: still the same listen.
        private var carriedOver: String? = null
        private val onPhone get() = player === phone

        fun attach(target: Player) {
            val now = SystemClock.elapsedRealtime()
            playingSince?.let { listenedMs += now - it }
            playingSince = null
            stopWatches()
            carriedOver = current?.id
            player = target
            target.addListener(this)
        }
        private var startedAtMs = 0L
        private var listenedMs = 0L
        private var playingSince: Long? = null

        /** [movedOn]: the listener went on to another song by hand (next, previous, one picked from the queue). */
        fun finishCurrent(movedOn: Boolean = false) {
            val song = current ?: return
            playingSince?.let { listenedMs += SystemClock.elapsedRealtime() - it }
            playingSince = null
            graph.scrobbler.finished(song, startedAtMs, listenedMs)
            // Left for another song before it counted: a skip, for Siansa Beats' mixes.
            if (movedOn) graph.scrobbler.skipped(song, startedAtMs, listenedMs)
            // The player has moved on by now: how long it was heard stands in for where it stopped.
            graph.scrobbler.stopped(song, listenedMs)
            handler.removeCallbacks(timelineTick)
            val started = startedAtMs
            val heard = listenedMs
            // Radio and podcasts (issue #353) stay out of your listening history.
            if (!OutsideMedia.isOutside(song.id)) scope.launch(inOrder) { runCatching { graph.history.finish(song.id, started, heard, song.durationSec) } }
            current = null
        }

        /** Every change of repeat is in the log, whoever made it: it once came on by itself. */
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = showButtons()

        override fun onRepeatModeChanged(repeatMode: Int) {
            showButtons()
            AppLog.i("Player", "Repeat is now " + when (repeatMode) {
                Player.REPEAT_MODE_ALL -> "all"
                Player.REPEAT_MODE_ONE -> "this song"
                else -> "off"
            })
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            showButtons()
            // The same song swapped for another quality or format: keep counting it as one listen.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mediaItem?.mediaId != null && mediaItem.mediaId == current?.id) return
            val moved = carriedOver
            carriedOver = null
            if (moved != null && mediaItem?.mediaId == moved) return
            precacheWriter?.cancel()
            precacheJob?.cancel()
            precachedFor = null
            dropPlayedSongs(player)
            resumeUntouchedAfterDj(player)
            sayDjElsewhere()
            // A seek to another song is the listener's own doing; a song that ran out, or a queue swapped for another, isn't,
            // and neither is a song passed over because it couldn't be played.
            finishCurrent(movedOn = !rescue.tookOver() && reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && mediaItem != null && mediaItem.mediaId != current?.id)
            val song = mediaItem?.toSong() ?: return
            // Smart levelling looks at the song before: an album playing in order keeps its run's level.
            val before = current
            val beforeVolume = baseVolume
            val beforeSource = baseSource
            current = song
            startedAtMs = System.currentTimeMillis()
            listenedMs = 0
            playingSince = if (player.isPlaying) SystemClock.elapsedRealtime() else null
            // A new playback operation: its buffering, requests and errors carry this trace id (issue #237).
            Trace.start("song")
            AppLog.i("Player", "Now playing ${song.id} \"${song.title}\"", event = "playback.track_started", fields = mapOf(
                "song_id" to song.id, "duration_s" to song.durationSec,
                "source" to if (graph.downloads.isDownloaded(song.id)) "offline" else "stream",
            ))
            focusRescued = false
            resetProgressWatch()
            // Already in the song cache (loaded ahead while the last one played): load the next one now, minutes
            // before it's needed, instead of in the last minute of this one, so a dropped connection has a whole
            // song to come back in (the DJ radio stopped when the next song had only 45 s to load).
            if (onPhone && player.currentMediaItem?.let(::fullyCached) == true) precacheNext(player)
            // A song that ran straight on from the last (gapless) is playing already: nothing to wait for (issue #813:
            // the timer then ran until the next start, and a seek minutes later logged "started 242386 ms after").
            rescue.songChanged(awaited = !player.isPlaying && player.playWhenReady)
            val level = Levelling.decide(song, graph.settings.current, graph.profiles.cached(song.id), around(song, player, before, beforeVolume, beforeSource))
            baseVolume = level.volume
            baseSource = level.source
            Levelling.latest = song.id to level
            AppLog.i("Loudness", "Song ${song.id} levelled by ${level.source.name.lowercase()}: ${"%+.1f".format(level.gainDb)} dB (${level.why})")
            if (onPhone) applyVolume(player)
            streamTitle = null
            if (OutsideMedia.isOutside(song.id)) {
                // A radio station or podcast episode (issue #353): no loudness profile, scrobble or history.
                AppLog.i("Player", if (OutsideMedia.isLive(song.id)) "Live radio: no seeking, crossfades or scrobbling" else "Podcast episode: no crossfades or scrobbling")
                publishQuality()
                return
            }
            fetchProfiles(song)
            graph.scrobbler.nowPlaying(song)
            val now = System.currentTimeMillis()
            scope.launch(inOrder) { runCatching { graph.history.add(PlayEvent(song.id, song.title, song.artist, song.genre, now), song.durationSec) } }
        }

        /** A radio stream's own title for what it's playing (ICY "StreamTitle"), shown under the station (issue #353). */
        override fun onMetadata(metadata: androidx.media3.common.Metadata) {
            val id = player.currentMediaItem?.mediaId ?: return
            if (!OutsideMedia.isLive(id)) return
            val title = (0 until metadata.length()).map { metadata.get(it) }
                .filterIsInstance<androidx.media3.extractor.metadata.icy.IcyInfo>()
                .firstNotNullOfOrNull { it.title?.trim()?.takeIf { t -> t.isNotEmpty() } } ?: return
            if (streamTitle == id to title) return
            streamTitle = id to title
            AppLog.d("Player", "Station now playing \"$title\"")
            publishQuality()
        }

        /** Levels the current song again, after a setting changed or its measured loudness arrived. */
        fun relevel(profile: TrackProfile? = null) {
            val song = current ?: return
            val settings = graph.settings.current
            // Smart, an album run carried on at the level it started at: a measurement arriving now changes nothing.
            if (settings.replayGain == app.siansa.data.ReplayGainMode.SMART && profile != null && Levelling.latest?.let { it.first == song.id && it.second.why.contains("kept") } == true) return
            val level = Levelling.decide(song, settings, profile ?: graph.profiles.cached(song.id), around(song, player, runPrevious, runPreviousVolume, runPreviousSource))
            Levelling.latest = song.id to level
            baseSource = level.source
            val volume = level.volume
            if (volume == baseVolume) return
            AppLog.i("Loudness", "Song ${song.id} now levelled by ${level.source.name.lowercase()}: ${"%+.1f".format(level.gainDb)} dB (${level.why})")
            baseVolume = volume
            if (onPhone) applyVolume(player)
        }

        // The song before the one playing and its level, for Smart levelling when the level is worked out again.
        private var runPrevious: Song? = null
        private var runPreviousVolume: Float? = null
        private var runPreviousSource = Levelling.Source.NONE

        /**
         * What's around [song] in [player]'s queue, for Smart levelling: [before] the song played
         * before it at [beforeVolume], the next song in the queue, and whether the queue is one album (and that album's
         * loudness from its measured songs).
         */
        fun around(song: Song, player: Player, before: Song? = current?.takeIf { it.id != song.id }, beforeVolume: Float? = baseVolume, beforeSource: Levelling.Source = baseSource): Levelling.Around {
            if (graph.settings.current.replayGain != app.siansa.data.ReplayGainMode.SMART) return Levelling.Around()
            if (before?.id != song.id) { runPrevious = before; runPreviousVolume = beforeVolume; runPreviousSource = beforeSource }
            val count = player.mediaItemCount
            val songs = (0 until minOf(count, ONE_ALBUM_MOST)).map { player.getMediaItemAt(it).toSong() }
            val index = songs.indexOfFirst { it.id == song.id }
            val next = if (index >= 0) songs.getOrNull(index + 1) else null
            val album = song.albumId
            val oneAlbum = album != null && count in 2..ONE_ALBUM_MOST && songs.all { it.albumId == album }
            val lufs = if (oneAlbum) Levelling.togetherLufs(songs.mapNotNull { s -> graph.profiles.cached(s.id)?.refLufs }) else null
            return Levelling.Around(before, beforeVolume, beforeSource, next, oneAlbum, lufs)
        }

        /**
         * Fetches the measured loudness and fade shapes of this song and the next few, so they're here before
         * each song starts. The first song of a session may get its measurement a moment after it starts.
         */
        private fun fetchProfiles(song: Song) {
            if (!graph.profiles.active) return
            val ids = upcomingIds(player, Preload.profilesAhead(graph.settings.current, Streaming.isUnmetered(this@PlaybackService)))
            scope.launch {
                val found: Map<String, TrackProfile> = graph.profiles.fetch(ids)
                withContext(Dispatchers.Main) { crossfader?.profilesArrived(found.keys) }
                val profile = found[song.id] ?: return@launch
                withContext(Dispatchers.Main) { if (current?.id == song.id) relevel(profile) }
            }
        }

        /**
         * The songs after this one changed (a radio started, a DJ mix was reshaped or topped up, issue #796): their
         * fade shapes are fetched now. They used to come only when a song started, so a song queued while another
         * played had none when its blend was planned, and got a fixed one that took no notice of its beat.
         */
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
            current?.let(::fetchProfiles)
        }

        // The current song is fully downloaded: now the next one can be fetched without slowing it down.
        override fun onIsLoadingChanged(isLoading: Boolean) {
            if (isLoading || !onPhone) return
            val id = player.currentMediaItem?.mediaId ?: return
            val duration = player.duration
            if (precachedFor != id && duration > 0 && player.bufferedPosition >= duration - 1000) precacheNext(player)
        }

        /** Tells a server with a playback timeline (Emby) where the song is, every [TIMELINE_MS] while it plays. */
        private val timelineTick = object : Runnable {
            override fun run() {
                current?.let { graph.scrobbler.progress(it, player.currentPosition, paused = false) }
                if (player.isPlaying) handler.postDelayed(this, TIMELINE_MS)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            onIsPlayingChanged2(isPlaying)
            current?.let { graph.scrobbler.progress(it, player.currentPosition, paused = !isPlaying) }
            handler.removeCallbacks(timelineTick)
            if (isPlaying) handler.postDelayed(timelineTick, TIMELINE_MS)
            val now = SystemClock.elapsedRealtime()
            if (isPlaying) {
                if (playingSince == null) playingSince = now
            } else {
                playingSince?.let { listenedMs += now - it }
                playingSince = null
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            AppLog.e("Player", "Playback error on ${current?.id ?: "?"}: ${whyStopped(error)}", error, event = "playback.error", fields = mapOf(
                "song_id" to current?.id, "code" to error.errorCodeName, "category" to errorCategory(error.errorCode),
                "stall" to Stall.of(error)?.first?.name?.lowercase(), "status" to httpStatus(error),
            ).filterValues { it != null } + playedAs(current?.id))
            // Passthrough (issue #860) failed: the TV said the receiver takes the format, but the output couldn't be
            // opened for it or broke while playing. Give it up for this run, so these songs are decoded on the TV,
            // and play the song again from where it was instead of stopping.
            if (BuildConfig.TV_APP && (error as? ExoPlaybackException)?.rendererName == "PassthroughRenderer" && Passthrough.failed == null) {
                val why = "${error.errorCodeName}: ${error.cause?.message ?: error.message}"
                Passthrough.failed = why
                val position = player.currentPosition
                AppLog.w("Passthrough", "Sending ${current?.id ?: "?"} to the receiver failed ($why); decoding Dolby and DTS on the TV from now on",
                    error, event = "passthrough.failed", fields = mapOf("song_id" to current?.id, "code" to error.errorCodeName))
                player.seekTo(player.currentMediaItemIndex, position)
                player.prepare()
                player.play()
                return
            }
            // A file the phone can't open or decode at all (a WMA, say) plays converted to Opus by Navidrome
            // instead of stopping (issue #354). Tracks the phone can open but not decode are handled in
            // onTracksChanged; this covers the ones that never get that far.
            // Anything else is tried again, waited for or passed over (SongRescue).
            val item = player.currentMediaItem
            if (!onPhone || item == null || !convertsAfter(item.mediaId, error.errorCode)) return rescue.failed()
            AppLog.w("Audio", "The phone can't play ${item.mediaId} (${error.errorCodeName}); playing it as Opus $FALLBACK_KBPS kbit/s from the server",
                event = "playback.recovery", fields = mapOf("song_id" to item.mediaId, "action" to "transcode_opus", "reason" to error.errorCodeName))
            chosenKbps[item.mediaId] = FALLBACK_KBPS
            val uri = item.localConfiguration?.uri ?: return
            player.replaceMediaItem(player.currentMediaItemIndex, item.buildUpon().setUri(Streaming.rewrite(uri, FALLBACK_KBPS)).build())
            player.prepare()
        }

        /**
         * Whether [id], failing with error [code], may still play as Opus. Only the music server can convert, and only
         * once: a station or episode (issue #353) can't be played another way.
         */
        private fun convertsAfter(id: String, code: Int): Boolean =
            Formats.convertible(code) && !OutsideMedia.isOutside(id) && chosenKbps[id] != FALLBACK_KBPS && !graph.connection.current.offline

        /**
         * Logs each song's format, and rescues songs whose audio the phone can't decode: instead of
         * silently skipping through them, the song is played again as Opus converted by Navidrome. What can't be
         * decoded even then is passed over ([passOverUndecodable]).
         */
        override fun onTracksChanged(tracks: Tracks) {
            publishQuality()
            // Each load starts with no tracks: what was found of an earlier one says nothing about this one.
            undecodable = null
            if (!onPhone) return
            val item = player.currentMediaItem ?: return
            val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
            if (audio.isEmpty()) return
            val format = audio.first().getTrackFormat(0)
            val desc = listOfNotNull(
                format.containerMimeType,
                format.sampleMimeType,
                format.codecs,
                format.sampleRate.takeIf { it > 0 }?.let { "$it Hz" },
                format.channelCount.takeIf { it > 0 }?.let { "$it ch" },
                format.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbit/s" },
            ).joinToString(" · ")
            val playable = audio.any { g -> (0 until g.length).any { g.isTrackSupported(it) } }
            if (playable) {
                AppLog.i("Audio", "Format of ${item.mediaId}: $desc", event = "playback.format", fields = mapOf(
                    "song_id" to item.mediaId, "container" to format.containerMimeType, "codec" to (format.codecs ?: format.sampleMimeType),
                    "sample_rate" to format.sampleRate, "channels" to format.channelCount, "bitrate" to format.bitrate,
                ))
                return
            }
            if (chosenKbps[item.mediaId] == FALLBACK_KBPS || OutsideMedia.isOutside(item.mediaId)) {
                undecodable = item.mediaId to desc
                passOverUndecodable()
                return
            }
            AppLog.w("Audio", "This phone can't decode ${item.mediaId} ($desc); playing it as Opus $FALLBACK_KBPS kbit/s from the server",
                event = "playback.recovery", fields = mapOf("song_id" to item.mediaId, "action" to "transcode_opus", "reason" to "unsupported_format", "format" to desc))
            chosenKbps[item.mediaId] = FALLBACK_KBPS
            val uri = item.localConfiguration?.uri ?: return
            player.replaceMediaItem(player.currentMediaItemIndex, item.buildUpon().setUri(Streaming.rewrite(uri, FALLBACK_KBPS)).build())
        }

        /** The song no way of playing it helps with, and its format, as its load now showed. */
        private var undecodable: Pair<String, String>? = null

        /** The player would run through such a song without a sound: said, and on to the next. Once it should play, not before. */
        private fun passOverUndecodable() {
            val (id, format) = undecodable ?: return
            if (!onPhone || !player.playWhenReady || player.currentMediaItem?.mediaId != id) return
            rescue.passOver(GivenUp("unsupported_format", "this phone can't decode it ($format)", mapOf("format" to format), event = "playback.unsupported_format"))
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_BUFFERING) rescue.waiting()
            if (playbackState == Player.STATE_ENDED) {
                finishCurrent()
                // A wind down without a timer ends with its last calm song (issue #330).
                graph.sleepTimer.queueEnded()
                // The queue ran out while the sleep timer was finishing its song.
                if (graph.sleepTimer.state.value?.finishing == true) graph.sleepTimer.done()
            }
        }

        // ---- Start watchdog: a song that should play must actually play (SongRescue) ----

        private val rescue = SongRescue(
            handler, player = { player }, onPhone = { onPhone }, offline = { graph.connection.current.offline },
            checkServer = { graph.connection.check("a song stopped") },
            otherSound = { getSystemService(android.media.AudioManager::class.java)?.isMusicActive == true },
            say = { graph.player.notice(it) },
            playedAs = ::playedAs,
        )

        /** What [id] is played as and its kind of sound, for a log entry about it. */
        private fun playedAs(id: String?): Map<String, Any?> {
            if (id == null) return emptyMap()
            val codec = exo.audioFormat?.sampleMimeType.takeIf { onPhone }
            return mapOf(
                "played_as" to when {
                    OutsideMedia.isOutside(id) -> "station_or_episode"
                    graph.downloads.isDownloaded(id) -> "download"
                    (chosenKbps[id] ?: 0) > 0 -> "opus"
                    else -> "original"
                },
                // Without dots: a name with dots is taken for a server's address and left out of the reports.
                "codec" to codec?.substringAfter('/')?.removePrefix("vnd.")?.replace('.', '-'),
            ).filterValues { it != null }
        }

        /** The phone can reach the music server again. */
        fun connectionBack() = rescue.connectionBack()

        private var focusRescued = false

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            handler.removeCallbacks(progressWatch)
            watchedPosition = -1L
            // Play pressed again: a song given up gets its rescues again too.
            if (playWhenReady && !rescue.askingAgain) forgetRescues()
            if (playWhenReady && onPhone) handler.postDelayed(progressWatch, 1_000)
            // Paused at the end of the last song (or by hand while it fades out): the sleep timer is done.
            if (!playWhenReady && graph.sleepTimer.state.value?.finishing == true &&
                (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM || reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            ) {
                graph.sleepTimer.done()
            }
            if (playWhenReady) rescue.playAsked() else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                // Lost the audio moments after a song was chosen: almost always the app we took over
                // from answering late. Take it back once instead of sitting paused.
                val sinceStart = SystemClock.elapsedRealtime() - rescue.askedAt
                if (sinceStart < 3_000 && !focusRescued) {
                    focusRescued = true
                    AppLog.w("Player", "Audio focus lost ${sinceStart}ms after the song was chosen; asking for it again",
                        event = "audio.focus_lost", fields = mapOf("since_start_ms" to sinceStart, "recovery" to "request_again"))
                    handler.postDelayed({ rescue.askAgain { player.play() } }, 300)
                }
            }
            if (playWhenReady) passOverUndecodable()
        }

        // ---- Progress watchdog: a song whose data is already here must keep moving ----

        private var watchedPosition = -1L
        private var stuckSince = 0L
        private var stuckRescues = 0
        /** What was tried to get the song [triedOn] going, in order. */
        private val tried = mutableListOf<String>()
        private var triedOn: String? = null
        /** How many looks in a row found the song further on. */
        private var moving = 0

        private fun forgetRescues() {
            stuckRescues = 0
            tried.clear()
        }

        /** The song got further since the last look, or it didn't. */
        private fun moved(further: Boolean) {
            moving = if (further && player.isPlaying) moving + 1 else 0
            if (moving < HEARD_LOOKS) return
            rescue.heard()
            // Stuck again later on, it gets all its rescues again.
            forgetRescues()
        }

        fun stopWatches() {
            rescue.stop()
            handler.removeCallbacks(progressWatch)
        }

        private fun resetProgressWatch() {
            watchedPosition = -1L
            moving = 0
            // Loading the same song again (as Opus, or from where it stuck) comes here too: what was tried on it still
            // counts, or it would be tried for ever.
            val id = player.currentMediaItem?.mediaId
            if (id != triedOn) forgetRescues()
            triedOn = id
            handler.removeCallbacks(progressWatch)
            if (player.playWhenReady && onPhone) handler.postDelayed(progressWatch, 1_000)
        }

        /**
         * Checks every second while play is on that the position moves. If it hasn't moved for 5 s
         * although the next seconds of the song are already loaded, the audio decoder has stopped
         * producing sound (seen with FLAC: it only returns empty buffers and the player flips between
         * playing and waiting forever). Nothing downloads more slowly here, so the slow-connection
         * rescues never act. Instead the rest of the song is played as Opus from Navidrome, like a
         * song the phone can't decode at all (restarting the FLAC decoder at the same spot didn't
         * help when tested). If it's already Opus, or sticks again, the decoder is restarted once by
         * seeking to where the song is, and then it's given up: said, logged why, and on to the next song.
         */
        private val progressWatch = object : Runnable {
            override fun run() {
                if (!player.playWhenReady || !onPhone) return
                handler.postDelayed(this, 1_000)
                val state = player.playbackState
                val now = SystemClock.elapsedRealtime()
                val position = player.currentPosition
                val buffered = player.bufferedPosition
                val duration = player.duration
                val dataHere = buffered - position >= 3_000 || (duration > 0 && buffered >= duration - 500 && position < duration - 2_000)
                val shouldMove = (state == Player.STATE_READY || state == Player.STATE_BUFFERING) &&
                    player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE && dataHere
                moved(further = watchedPosition >= 0 && position > watchedPosition + 300)
                if (!shouldMove || watchedPosition < 0 || position > watchedPosition + 300 || position < watchedPosition) {
                    watchedPosition = position
                    stuckSince = now
                    return
                }
                if (now - stuckSince < 5_000) return
                watchedPosition = -1L
                val item = player.currentMediaItem ?: return
                val id = item.mediaId
                val where = "at ${position / 1000}s, ${(buffered - position) / 1000.0}s loaded ahead, state $state"
                // A song going to the receiver unchanged (issue #860) isn't decoded here, so there's no decoder to be
                // stuck, and converting it would lose its Dolby sound and the gapless join to the next song. Nor is the
                // last few seconds of any song: the player is finishing it and moving on.
                val librarySec = SongRegistry.get(id)?.durationSec ?: 0
                val nearEnd = librarySec > 0 && position >= librarySec * 1000L - END_GRACE_MS
                if (nearEnd) {
                    AppLog.i("Player", "Song $id hasn't moved for 5 s ($where); left alone at its end")
                    return
                }
                if (bitstreamOut || id in Passthrough.played) {
                    if (stuckRescues < 2) {
                        AppLog.w("Player", "Song $id stuck for 5 s with its data loaded ($where), sent to the receiver unchanged; opening its output again",
                            event = "playback.recovery", fields = mapOf("song_id" to id, "action" to "restart_output", "reason" to "stuck", "attempt" to stuckRescues))
                        tried += "restart_output"
                        restartHere(position)
                        stuckRescues++
                    } else {
                        giveUpSilent(where, state)
                    }
                    return
                }
                val alreadyOpus = (chosenKbps[id] ?: 0) > 0
                when {
                    !alreadyOpus -> {
                        AppLog.w("Player", "Song $id stuck for 5 s with its data loaded ($where); playing the rest as Opus $FALLBACK_KBPS kbit/s from the server",
                            event = "playback.recovery", fields = mapOf("song_id" to id, "action" to "transcode_opus", "reason" to "stuck", "position_ms" to position))
                        // A download plays from its file again, and a station has no other way: only loaded afresh.
                        tried += if (OutsideMedia.isOutside(id) || graph.downloads.isDownloaded(id)) "load_again" else "transcode_opus"
                        chosenKbps[id] = FALLBACK_KBPS
                        val uri = item.localConfiguration?.uri ?: return
                        val index = player.currentMediaItemIndex
                        player.replaceMediaItem(index, item.buildUpon().setUri(Streaming.rewrite(uri, FALLBACK_KBPS)).build())
                        player.seekTo(index, position)
                    }
                    stuckRescues < 2 -> {
                        AppLog.w("Player", "Song $id stuck for 5 s with its data loaded ($where); restarting the decoder",
                            event = "playback.recovery", fields = mapOf("song_id" to id, "action" to "restart_decoder", "reason" to "stuck", "attempt" to stuckRescues))
                        tried += "restart_decoder"
                        restartHere(position)
                    }
                    else -> {
                        giveUpSilent(where, state)
                        return
                    }
                }
                stuckRescues++
            }
        }

        /** A plain seek does nothing in a converted stream that starts at this very second. */
        private fun restartHere(position: Long) {
            (player as? ServerSeekPlayer)?.restartHere() ?: player.seekTo(player.currentMediaItemIndex, position)
        }

        /** Nothing got the song to sound: the next one's turn, whose watch starts with it. */
        private fun giveUpSilent(where: String, state: Int) {
            handler.removeCallbacks(progressWatch)
            rescue.passOver(GivenUp.silent(where, tried, if (state == Player.STATE_READY) "ready" else "buffering"))
        }

        private fun onIsPlayingChanged2(isPlaying: Boolean) {
            if (!isPlaying) return
            val waited = rescue.soundStarted() ?: return
            // Time to first audio (issue #237): always recorded as an event, a warning when slow.
            AppLog.event(if (waited > 1500) Level.WARN else Level.INFO, "Player", "playback.first_audio",
                "Started playing ${waited}ms after it was chosen", mapOf("latency_ms" to waited, "song_id" to current?.id))
        }
    }
}

/** The kind of a playback error, for the diagnostic log (issue #237). */
internal fun errorCategory(code: Int): String = when (code) {
    in 2000..2999 -> "network"
    in 3000..3999 -> "format"
    in 4000..4999 -> "decoder"
    in 5000..5999 -> "audio_output"
    in 6000..6999 -> "drm"
    in 1000..1999 -> "player"
    else -> "other"
}

/**
 * Whether Untouched playback, set aside for a DJ mix, is taken up again at a change of song (issue #1345): what plays
 * isn't a DJ mix ([dj] false), and either the mix was seen playing since ([djSeen]) or it never got going within
 * [UNTOUCHED_DJ_WAIT_MS] of being asked for ([sinceMs]). So the songs that change while the mix is still being made
 * don't end the pause, and a mix that failed to start doesn't keep it for good.
 */
internal fun untouchedResumes(dj: Boolean, djSeen: Boolean, sinceMs: Long): Boolean = !dj && (djSeen || sinceMs >= UNTOUCHED_DJ_WAIT_MS)

internal const val UNTOUCHED_DJ_WAIT_MS = 60_000L
