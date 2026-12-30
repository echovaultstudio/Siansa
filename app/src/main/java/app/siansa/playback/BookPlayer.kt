package app.siansa.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import app.siansa.AppGraph
import app.siansa.data.Book
import app.siansa.data.BookLogin
import app.siansa.data.BookProgress
import app.siansa.data.Chapter
import app.siansa.log.AppLog
import app.siansa.net.ApiException
import app.siansa.net.AudiobookshelfApi
import app.siansa.net.PlaySession
import app.siansa.net.PlayTrack
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/** What the book player is doing (issue #521), for the book page, the mini player and the player page. */
enum class BookTap { TOGGLE, START }

data class BookPlayerState(
    val book: Book? = null,
    /** Where in the whole book, in seconds. */
    val positionSec: Double = 0.0,
    val playing: Boolean = false,
    val speed: Float = 1f,
    /** Still loading or seeking. */
    val buffering: Boolean = false,
) {
    val chapter: Chapter? get() = book?.chapterAt(positionSec)
}

/**
 * Plays audiobooks and podcasts (issue #521), apart from the music player: no queue, shuffle, repeat, crossfade
 * or scrobbling. The audio runs in [PlaybackService] as a second session ([BookSession]), so Android's
 * notification and headphone buttons work; this is the app's side, a MediaController on that session.
 *
 * Progress is Audiobookshelf's record: read when a book opens, synced while it plays (every 15 s, on pause and at
 * the end), so Audiobookshelf's own apps show the same place. Carrying on takes the newest place ([BookPlaces]), so
 * one from another device is never written over with an older one from here.
 */
class BookPlayer(
    private val graph: AppGraph,
    private val context: Context = graph.app,
    private val token: () -> SessionToken = { SessionToken(context, ComponentName(context, PlaybackService::class.java)) },
) {
    private val _state = MutableStateFlow(BookPlayerState())
    val state: StateFlow<BookPlayerState> = _state.asStateFlow()
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val pending = ArrayList<(MediaController) -> Unit>()
    private val handler = Handler(Looper.getMainLooper())
    private var sessionId: String? = null
    private var lastSynced = 0L
    private var listenedSinceSync = 0.0

    private val places get() = graph.bookPlaces
    /** What [places] calls what's loaded: the book, or the podcast and its episode. */
    private var placeKey = ""
    /** The episode in [placeKey]: what's loaded, also while [episode] is already the next one. */
    private val loadedEpisode: String? get() = BookPlaces.episodeOf(placeKey)
    /** Which [play] is the latest: one that was overtaken, or stopped, while it asked the server loads nothing. */
    @Volatile private var starts = 0
    /** From [play] until its files are loaded. Where the listener is isn't known yet, so nothing is sent. */
    private var opening = false
    /** When it was paused, and when it went on after a pause long enough to have listened elsewhere ([AWAY_MS]). */
    private var pausedAt: Long? = null
    @Volatile private var resumedAt: Long? = null
    /** When this phone got to the place that was still waiting to be sent then (epoch ms), or null when none was. */
    @Volatile private var waitedSince: Long? = null
    /** How often the place was moved to another device's: what was read before the last one isn't sent. */
    @Volatile private var moves = 0
    private val sending get() = places.sending
    /** Who listens to what's loaded: its place is theirs, also when another login is set up while it plays. */
    private var playsFor: BookLogin? = null
    private val login: BookLogin get() = playsFor?.let(graph.books::stillThe) ?: graph.books.login()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    /** Pauses when the chapter ends (issue #521): the book's sleep timer. Off again once it has. */
    var sleepAtChapterEnd: Boolean = false
        private set
    private var sleepChapter: Int? = null

    fun toggleSleepAtChapterEnd() {
        sleepAtChapterEnd = !sleepAtChapterEnd
        sleepChapter = if (sleepAtChapterEnd) _state.value.chapter?.index else null
        AppLog.i("BookPlayer", "Sleep at the end of the chapter: ${if (sleepAtChapterEnd) "on" else "off"}")
        _state.value = _state.value.copy()
    }

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            val s = _state.value
            if (s.playing) {
                listenedSinceSync += TICK_MS / 1000.0 * s.speed
                if (SystemClock.elapsedRealtime() - lastSynced >= SYNC_MS) sync(reason = "playing")
                val at = sleepChapter
                if (sleepAtChapterEnd && at != null && (s.chapter?.index ?: at) != at) {
                    AppLog.i("BookPlayer", "Chapter ${at + 1} ended: pausing for the night")
                    sleepAtChapterEnd = false
                    sleepChapter = null
                    pause()
                }
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    private fun connect() {
        if (future != null) return
        val f = MediaController.Builder(context, token())
            .setConnectionHints(Bundle().apply { putBoolean(BookSession.HINT_BOOKS, true) })
            .buildAsync()
        future = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull()
            if (c == null) { future = null; return@addListener }
            controller = c
            c.addListener(listener)
            handler.removeCallbacks(tick)
            handler.post(tick)
            refresh()
            val queued = pending.toList(); pending.clear(); queued.forEach { it(c) }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null && c.isConnected) { block(c); return }
        if (c != null) { c.removeListener(listener); controller = null; future = null }
        pending += block
        connect()
    }

    /** When the last [play] was asked for, until sound starts: logged, to see how long a book takes to start (beta #44). */
    private var startAskedAt: Long? = null

    /** The state from the controller: the position across the book's files, playing, speed. */
    private fun refresh() {
        val c = controller ?: return
        val book = _state.value.book ?: return
        if (opening) return // the controller still has what played before
        startAskedAt?.let { asked ->
            if (c.isPlaying) {
                AppLog.i("BookPlayer", "Started playing ${System.currentTimeMillis() - asked} ms after it was chosen")
                startAskedAt = null
            }
        }
        val sec = positionOf(c, book)
        val wasPlaying = _state.value.playing
        val playing = c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING)
        _state.value = _state.value.copy(
            positionSec = sec,
            playing = playing,
            buffering = c.playbackState == Player.STATE_BUFFERING,
            speed = c.playbackParameters.speed,
        )
        if (wasPlaying && !playing) {
            pausedAt = SystemClock.elapsedRealtime()
            // However it was paused: from here, the notification or the headphones.
            if (c.playbackState != Player.STATE_ENDED) sync("paused")
        }
        if (!wasPlaying && playing) resumed()
        if (c.playbackState == Player.STATE_ENDED && !_state.value.book?.let { it.id == endedId }.let { it == true }) {
            endedId = book.id
            AppLog.i("BookPlayer", "\"${book.title}\" finished")
            note(login, progressAt(book, book.durationSec.toDouble(), finished = true, loadedEpisode))
            sync(reason = "finished")
        }
    }
    private var endedId: String? = null

    /**
     * Playing again, from the app, the notification or the headphones. After a while away the book may have been
     * listened to on another device, so the server is asked before anything is sent to it ([sync]).
     */
    private fun resumed() {
        val since = pausedAt ?: return
        pausedAt = null
        val now = SystemClock.elapsedRealtime()
        if (now - since < AWAY_MS) return
        waitedSince = places.waitingFor(placeKey, login.whose)?.updatedAt
        resumedAt = now
        sync("resumed")
    }

    /** Where in the whole book the controller is: the file's start offset plus the position in it. */
    private fun positionOf(c: MediaController, book: Book): Double {
        val item = c.currentMediaItem ?: return _state.value.positionSec
        val offset = item.mediaMetadata.extras?.getDouble(BookSession.EXTRA_OFFSET_SEC) ?: 0.0
        return offset + c.currentPosition / 1000.0
    }

    /** The episode playing, when it's a podcast (issue #521); null for a book. */
    private var episode: app.siansa.net.Episode? = null

    /** The podcast episode playing, by id, or null for a book (issue #782: two episodes can share a title). */
    val episodeId: String? get() = episode?.id

    /**
     * A podcast's ▶ on Home or its page (beta #45): a podcast itself has no audio, its episodes do, so this plays
     * the episode in progress, else the newest one.
     */
    private fun playPodcast(podcast: Book) {
        val inProgress = graph.books.progress.value[podcast.id]?.takeIf { !it.finished }?.episodeId
        graph.scope.launch {
            val episodes = runCatching { graph.audiobookshelf.episodes(podcast.id) }
                .onFailure { AppLog.w("BookPlayer", "Couldn't read the episodes of \"${podcast.title}\": ${it.message}") }
                .getOrDefault(emptyList())
            val ep = app.siansa.net.AudiobookshelfApi.episodeToPlay(episodes, inProgress)
            handler.post {
                if (ep == null) graph.player.notice("This podcast has no episodes to play")
                else {
                    AppLog.i("BookPlayer", "Podcast \"${podcast.title}\": playing ${if (ep.id == inProgress) "the episode in progress" else "the newest episode"} \"${ep.title}\"")
                    playEpisode(podcast, ep)
                }
            }
        }
    }

    /** Plays one episode of a podcast: its own session on the server, its own progress. */
    fun playEpisode(podcast: Book, ep: app.siansa.net.Episode) {
        episode = ep
        val asBook = podcast.copy(title = ep.title, subtitle = podcast.title, durationSec = ep.durationSec, chapters = emptyList())
        play(asBook, null, ep.id)
    }

    /**
     * A ▶ on a card or a page (#553): the book that's loaded plays or pauses; another book carries on where the
     * listener was. Tapping a card twice no longer starts the book twice over.
     */
    fun playOrToggle(book: Book) {
        if (bookTap(_state.value.book?.id, book.id) == BookTap.TOGGLE) togglePlay() else play(book, null)
    }

    /**
     * Starts [book] at [fromSec], a place the listener chose (a chapter, a bookmark, the start), or with null where
     * they were: the newest place, from the session the server opens. Until that answers, the last one read shows.
     */
    fun play(book: Book, fromSec: Double?, episodeId: String? = null) {
        if (book.podcast && episodeId == null) return playPodcast(book)
        AppLog.i("BookPlayer", "Play \"${book.title}\" from ${fromSec?.let { "${it.toInt()} s" } ?: "where the listener was"}")
        startAskedAt = System.currentTimeMillis()
        // The session of whatever was playing is closed with where it got to, so the server isn't left with
        // one open session per tap (#553: a card tapped three times opened three).
        sync("replaced", close = true)
        if (episodeId == null) episode = null
        endedId = null
        val start = ++starts
        opening = true
        pausedAt = null
        resumedAt = null
        placeKey = BookPlaces.keyOf(book.id, episodeId)
        val key = placeKey
        places.loaded = key
        val login = graph.books.login()
        playsFor = login
        val shown = fromSec
            ?: graph.books.progress.value[book.id]?.takeIf { !it.finished && it.episodeId == episodeId }?.currentSec
            ?: 0.0
        graph.activePlayer.choose(MiniFor.BOOK)
        _state.value = BookPlayerState(book = book, positionSec = shown, playing = true, speed = graph.bookSpeeds.speedOf(book.id))
        // A shortcut at the top of Home, like an album played (#548).
        val shortcut = app.siansa.data.bookShortcut(book, episode = episodeId != null)
        graph.scope.launch { graph.recentPlays.note(shortcut.route, shortcut.title, shortcut.cover) }
        // Music and a book never play at once (issue #521).
        graph.player.pause()
        graph.scope.launch {
            try {
                val downloaded = if (episodeId == null) graph.bookDownloads.files(book.id) else null
                val session = if (downloaded == null) open(key, book.id, episodeId, login) else openSoon(key, book, login)
                if (start != starts) {
                    // Overtaken or stopped meanwhile: nothing will play in this one.
                    session?.let { login.api.closeSession(it.id) }
                    return@launch
                }
                val tracks = session?.tracks ?: downloaded.orEmpty().map { PlayTrack(it.index, it.startSec, it.durationSec, "", null) }
                val waiting = places.waitingFor(key, login.whose)?.updatedAt
                val from = if (session != null) places.start(key, session.startSec, fromSec, login.whose) else places.startHere(key, fromSec, login.whose, login.typed)
                val offline = graph.bookDownloads.isDownloaded(book.id)
                val items = tracks.map { t ->
                    // From the phone when the whole book is downloaded, else streamed (issue #521).
                    val uri = graph.bookDownloads.fileFor(book.id, t.index)?.let { android.net.Uri.fromFile(it).toString() }
                        ?: login.api.trackUrl(t.contentUrl)
                    MediaItem.Builder()
                        .setMediaId("${BookSession.ID_PREFIX}${book.id}:${t.index}")
                        .setUri(uri)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(book.title)
                                .setArtist(book.author.ifBlank { book.narrator })
                                .setArtworkUri(coverForOthers(book.cover))
                                .setExtras(Bundle().apply {
                                    putDouble(BookSession.EXTRA_OFFSET_SEC, t.startOffsetSec)
                                    putDouble(BookSession.EXTRA_DURATION_SEC, t.durationSec)
                                    putString(BookSession.EXTRA_BOOK_ID, book.id)
                                })
                                .build(),
                        )
                        .build()
                }
                val (index, inFile) = BookSession.locate(tracks.map { it.startOffsetSec to it.durationSec }, from)
                handler.post {
                    if (start != starts) return@post discard(session, login)
                    sessionId = session?.id
                    // Not asked yet where the listener was: another device's newer place is still taken once it can be.
                    if (fromSec == null && (session == null || places.unasked(key, login.whose))) {
                        waitedSince = waiting
                        resumedAt = SystemClock.elapsedRealtime()
                    }
                    withController { c ->
                        if (start != starts) return@withController discard(session, login)
                        c.setMediaItems(items, index, (inFile * 1000).toLong())
                        c.setPlaybackSpeed(_state.value.speed)
                        c.prepare()
                        c.play()
                        opening = false
                        lastSynced = SystemClock.elapsedRealtime()
                        listenedSinceSync = 0.0
                        _state.value = _state.value.copy(positionSec = from)
                        note(login, progressAt(book, from, episodeId = episodeId))
                    }
                }
                AppLog.i("BookPlayer", "${session?.let { "Session ${it.id}" } ?: "Without the server"}: ${items.size} files${if (offline) " from the phone" else ""}, starting in file ${index + 1} at ${inFile.toInt()} s")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("BookPlayer", "Couldn't start \"${book.title}\": ${e.message}")
                if (start != starts) return@launch
                opening = false
                // Nothing is loaded, so nothing stays on the screen: a book that never started otherwise kept a
                // mini player that came back over the music's whenever a song paused (beta #45).
                sessionId = null
                places.loaded = null
                graph.activePlayer.failed(MiniFor.BOOK)
                _state.value = BookPlayerState()
                graph.player.notice(problem(e, "Couldn't play the book"))
            }
        }
    }

    /** Closes the [session] of a start that was overtaken once it was open: nothing plays in it. */
    private fun discard(session: PlaySession?, login: BookLogin) {
        if (session == null) return
        if (sessionId == session.id) sessionId = null
        closeUnsent(session.id, login)
    }

    /** Closes session [id] on the server without a place: the one there is to stay. */
    private fun closeUnsent(id: String?, login: BookLogin) {
        if (id != null) graph.scope.launch { runCatching { login.api.closeSession(id) } }
    }

    private suspend fun open(key: String, bookId: String, episodeId: String?, login: BookLogin, wanted: () -> Boolean = { true }): PlaySession {
        graph.books.identify(login)
        // Its last place may still be on its way to the server, which would answer with the one before it.
        if (places.unsent(key, login.whose)) sending.withLock { graph.books.send(key, login, wanted) }
        return login.api.startSession(bookId, episodeId)
    }

    /**
     * [open] for a downloaded book, which doesn't need the server: null when that can't be reached, or takes longer
     * than [OPEN_MS], as away from home. One that's opened too late is closed again.
     */
    private suspend fun openSoon(key: String, book: Book, login: BookLogin): PlaySession? {
        val late = AtomicBoolean()
        val asked = graph.scope.async { runCatching { open(key, book.id, null, login) { !late.get() } } }
        val answer = withTimeoutOrNull(OPEN_MS) { asked.await() }
        if (answer == null) {
            late.set(true)
            graph.scope.launch { asked.await().onSuccess { runCatching { login.api.closeSession(it.id) } } }
        }
        return answer?.getOrNull().also {
            if (it == null) AppLog.i("BookPlayer", "\"${book.title}\" starts from the phone: ${answer?.exceptionOrNull()?.message ?: "no answer in $OPEN_MS ms"}")
        }
    }

    /** What went wrong, in words: a server out of reach is named, not its address. */
    private fun problem(e: Exception, otherwise: String): String =
        if (e is IOException) UNREACHABLE else e.message ?: otherwise

    fun togglePlay() = withController { c ->
        if (c.isPlaying) c.pause() else { graph.activePlayer.choose(MiniFor.BOOK); graph.player.pause(); c.play() }
    }
    fun pause() = withController { c -> if (c.isPlaying) c.pause() }

    /** Jumps to [sec] in the whole book, across its files. The listener chose it, so it stays, whatever the server has. */
    fun seekTo(sec: Double) {
        pausedAt = null
        resumedAt = null
        moveTo(sec)
        _state.value.let { s -> s.book?.let { places.chosen(placeKey, s.positionSec, it.durationSec.toDouble(), login.whose) } }
    }

    private fun moveTo(sec: Double) {
        val book = _state.value.book ?: return
        withController { c ->
            val tracks = (0 until c.mediaItemCount).map { i ->
                val e = c.getMediaItemAt(i).mediaMetadata.extras
                (e?.getDouble(BookSession.EXTRA_OFFSET_SEC) ?: 0.0) to (e?.getDouble(BookSession.EXTRA_DURATION_SEC) ?: 0.0)
            }
            val target = sec.coerceIn(0.0, book.durationSec.toDouble())
            val (index, inFile) = BookSession.locate(tracks, target)
            c.seekTo(index, (inFile * 1000).toLong())
            _state.value = _state.value.copy(positionSec = target)
        }
    }

    // A skip isn't a place of its own: the newest place still counts after one.
    fun skipBack() = moveTo(_state.value.positionSec - graph.settings.current.bookSkipBackSec)
    fun skipForward() = moveTo(_state.value.positionSec + graph.settings.current.bookSkipForwardSec)

    /** The previous chapter's start (or this one's, when more than a few seconds in), the next one's. */
    fun previousChapter() {
        val s = _state.value; val book = s.book ?: return
        val now = s.chapter ?: return seekTo(0.0)
        val target = if (s.positionSec - now.startSec > CHAPTER_RESTART_SEC) now else book.chapters.getOrNull(now.index - 1) ?: now
        seekTo(target.startSec)
    }
    fun nextChapter() {
        val s = _state.value; val book = s.book ?: return
        val next = s.chapter?.let { book.chapters.getOrNull(it.index + 1) } ?: return
        seekTo(next.startSec)
    }

    /** The speed for this book, remembered for it. */
    fun setSpeed(speed: Float) {
        val book = _state.value.book ?: return
        val s = speed.coerceIn(0.5f, 3f)
        graph.bookSpeeds.remember(book.id, s)
        withController { c -> c.setPlaybackSpeed(s) }
        _state.value = _state.value.copy(speed = s)
        AppLog.i("BookPlayer", "Speed ${"%.2f".format(s)}× for \"${book.title}\"")
    }

    /** Stops, syncing where it got to, and closes the server's session. */
    fun stop() {
        sync("stopped", close = true)
        starts++ // one that's still opening loads nothing
        opening = false
        pausedAt = null
        resumedAt = null
        withController { c -> c.stop(); c.clearMediaItems() }
        sleepAtChapterEnd = false
        sleepChapter = null
        places.loaded = null
        _state.value = BookPlayerState(speed = _state.value.speed)
    }

    /** The progress of [book] at [sec]; [episodeId] when it's a podcast's episode, so its Play finds that one again. */
    private fun progressAt(book: Book, sec: Double, finished: Boolean = false, episodeId: String? = null) = BookProgress(
        bookId = book.id,
        currentSec = sec,
        durationSec = book.durationSec.toDouble(),
        fraction = if (book.durationSec > 0) (sec / book.durationSec).coerceIn(0.0, 1.0) else 0.0,
        finished = finished,
        updatedAt = System.currentTimeMillis(),
        episodeId = episodeId,
    )

    /**
     * Tells Audiobookshelf where the listener is: the open session, else the progress record. After a pause, or when
     * it's stopped or replaced while paused, it first looks whether another device has moved on. If so this place
     * isn't sent, and a book that plays or just did goes there instead ([follow]). When that can't be read nothing is
     * sent, and the next sync looks again.
     */
    private fun sync(reason: String, close: Boolean = false) {
        val s = _state.value; val book = s.book ?: return
        if (opening) return
        // At its end it stays finished, also when that is only sent later or it's stopped there.
        val finished = controller?.playbackState == Player.STATE_ENDED
        val sec = s.positionSec
        val listened = listenedSinceSync
        listenedSinceSync = 0.0
        lastSynced = SystemClock.elapsedRealtime()
        val id = sessionId
        if (close) sessionId = null
        val key = placeKey
        val away = resumedAt
        // Left paused all the while, this phone can't have the newest place unless the server still has it too.
        val leftPaused = pausedAt?.let { SystemClock.elapsedRealtime() - it >= AWAY_MS } == true
        val listener = login
        val waited = places.unsent(key, listener.whose)
        val since = waitedSince
        val asOf = moves
        places.reached(key, sec, book.durationSec.toDouble(), finished, listener.whose)
        note(listener, progressAt(book, sec, finished, loadedEpisode))
        graph.scope.launch {
            sending.withLock {
                try {
                    val login = graph.books.renewed(listener)
                    graph.books.identify(login)
                    if (asOf != moves) {
                        if (close) closeUnsent(id, login)
                        return@withLock
                    }
                    if (away != null || leftPaused || places.unasked(key, login.whose)) {
                        val there = login.api.progress(key)
                        // Listened on here for a while before the server could be reached: then the later one is the newest.
                        val justBack = away != null && !leftPaused && SystemClock.elapsedRealtime() - away < FOLLOW_MS
                        val newer = there != null && places.movedElsewhere(key, there, login.whose) &&
                            (!waited || (justBack && since == null) || places.newerThere(key, there, since.takeIf { justBack }, login.whose))
                        if (there != null && newer) {
                            AppLog.i("BookPlayer", "\"${book.title}\" went on elsewhere, at ${there.currentSec.toInt()} s: ${sec.toInt()} s isn't sent ($reason)")
                            // One left paused goes there when it plays again ([resumed]). At its end it stays: moving would start it.
                            if (close) {
                                places.take(key, there, login.whose)
                                closeUnsent(id, login)
                            } else if (!finished && (s.playing || away != null) && !leftPaused) follow(book, there, key, away, login)
                            return@withLock
                        }
                    }
                    places.trying(key, sec, login.whose)
                    send(login.api, id, key, sec, listened, book.durationSec.toDouble(), close)
                    if (finished) login.api.setProgress(key, sec, book.durationSec.toDouble(), true)
                    places.saved(key, sec, finished, login.whose)
                    if (resumedAt == away) resumedAt = null
                    AppLog.d("BookPlayer", "Synced \"${book.title}\" at ${sec.toInt()} s ($reason)")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.w("BookPlayer", "Couldn't sync \"${book.title}\" ($reason): ${e.message}")
                }
            }
        }
    }

    /**
     * One place to the server, through the session when there is one. Audiobookshelf forgets a session after a day and
     * a half without word, and when it restarts: the place then goes straight to the listener's progress.
     */
    private suspend fun send(api: AudiobookshelfApi, id: String?, item: String, sec: Double, listened: Double, durationSec: Double, close: Boolean) {
        if (id != null) {
            try {
                return api.syncSession(id, sec, listened, durationSec, close)
            } catch (e: ApiException) {
                if (e.code != 404) throw e
                AppLog.i("BookPlayer", "Session $id is gone from the server: writing the progress itself")
                withContext(Dispatchers.Main) { if (sessionId == id) sessionId = null }
            }
        }
        api.setProgress(item, sec, durationSec)
    }

    /** Audiobookshelf may be reachable again: what's loaded and paused has its place sent; one that plays sends it by itself. */
    fun backOnline() = handler.post {
        if (_state.value.book != null && !_state.value.playing && places.unsent(placeKey, login.whose)) sync("back online")
    }

    /** Goes to the place another device left on the server, unless the listener has chosen another since. */
    private suspend fun follow(book: Book, there: BookProgress, key: String, away: Long?, login: BookLogin) = withContext(Dispatchers.Main) {
        if (placeKey != key || opening || resumedAt != away) return@withContext
        AppLog.i("BookPlayer", "\"${book.title}\" went on elsewhere: from ${_state.value.positionSec.toInt()} to ${there.currentSec.toInt()} s")
        moves++
        resumedAt = null
        places.take(key, there, login.whose)
        moveTo(there.currentSec)
        note(login, progressAt(book, there.currentSec, episodeId = loadedEpisode))
    }

    /** A bookmark at the current time, named for the chapter and time, kept on the server (issue #521). */
    fun bookmark(onDone: (String) -> Unit) {
        val s = _state.value; val book = s.book ?: return
        val title = (s.chapter?.let { "Chapter ${it.index + 1} · " } ?: "") + app.siansa.ui.formatDuration(s.positionSec.toLong())
        val listener = login
        graph.scope.launch {
            try {
                graph.books.renewed(listener).api.addBookmark(book.id, s.positionSec, title)
                AppLog.i("BookPlayer", "Bookmark \"$title\" in \"${book.title}\"")
                handler.post { onDone("Bookmarked $title") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("BookPlayer", "Couldn't bookmark: ${e.message}")
                handler.post { onDone(problem(e, "Couldn't add the bookmark")) }
            }
        }
    }

    /** Whether the screens show [listener]'s places: not when another login was set up while their book is loaded. */
    private fun onScreen(listener: BookLogin) = listener.whose == graph.books.login().whose

    /** [progress] for the screens, when they show [listener]'s. */
    private fun note(listener: BookLogin, progress: BookProgress) {
        if (onScreen(listener)) graph.books.noteProgress(progress)
    }

    /** How far who listens is in the book that's loaded. */
    fun loadedProgress(): BookProgress? {
        val listener = login
        return if (onScreen(listener)) graph.books.progress.value[_state.value.book?.id] else places.progress(placeKey, listener.whose)
    }

    /** [markFinished] for the book that's loaded: for who listens to it, also when another login is set up by now. */
    fun markLoadedFinished(finished: Boolean) {
        mark(_state.value.book ?: return, finished, login, loadedProgress())
    }

    /** Marks a book finished, or not: on the server and in the screens. */
    fun markFinished(book: Book, finished: Boolean) = mark(book, finished, graph.books.login(), graph.books.progress.value[book.id])

    /** Marks [book] for [listener], who is at [now] in it. */
    private fun mark(book: Book, finished: Boolean, listener: BookLogin, now: BookProgress?) {
        val sec = if (finished) book.durationSec.toDouble() else now?.currentSec?.takeIf { !now.finished } ?: 0.0
        note(listener, progressAt(book, sec, finished))
        places.marked(book.id, sec, book.durationSec.toDouble(), finished, listener.whose)
        graph.scope.launch {
            try {
                val login = graph.books.renewed(listener)
                graph.books.identify(login)
                login.api.setProgress(book.id, sec, book.durationSec.toDouble(), finished)
                places.saved(book.id, sec, finished, login.whose)
                AppLog.i("BookPlayer", "\"${book.title}\" marked ${if (finished) "finished" else "unfinished"}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("BookPlayer", "Couldn't mark \"${book.title}\": ${e.message}")
            }
        }
    }

    /**
     * Marks one episode of [podcast] finished, or not (issue #626): a podcast as a whole can't be finished, its
     * episodes are. On the server and in the screens.
     */
    fun markEpisodeFinished(podcast: Book, episodeId: String, durationSec: Double, finished: Boolean) {
        val sec = if (finished) durationSec else 0.0
        graph.books.noteProgress(
            BookProgress(
                bookId = podcast.id,
                currentSec = sec,
                durationSec = durationSec,
                fraction = if (finished) 1.0 else 0.0,
                finished = finished,
                updatedAt = System.currentTimeMillis(),
                episodeId = episodeId,
            ),
        )
        val key = BookPlaces.keyOf(podcast.id, episodeId)
        val login = graph.books.login()
        places.marked(key, sec, durationSec, finished, login.whose)
        graph.scope.launch {
            try {
                graph.books.identify(login)
                login.api.setProgress(key, sec, durationSec, finished)
                places.saved(key, sec, finished, login.whose)
                AppLog.i("BookPlayer", "Episode $episodeId of \"${podcast.title}\" marked ${if (finished) "finished" else "unfinished"}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("BookPlayer", "Couldn't mark episode $episodeId: ${e.message}")
            }
        }
    }

    companion object {
        /** What a page or a message says when the server can't be reached: its name, not its address. */
        const val UNREACHABLE = "Can't reach Audiobookshelf"

        /** What a ▶ for [tapped] does while [loaded] is the book in the player. */
        fun bookTap(loaded: String?, tapped: String): BookTap = if (loaded == tapped) BookTap.TOGGLE else BookTap.START

        /** Paused this long, a book may have been listened to on another device meanwhile. */
        const val AWAY_MS = 60_000L
        /** How soon after it goes on again another device's place is still taken; later, this phone has listened on. */
        const val FOLLOW_MS = 30_000L
        /** How long a downloaded book waits for Audiobookshelf before it starts without it. */
        const val OPEN_MS = 4_000L
        const val TICK_MS = 1000L
        /** How often Audiobookshelf hears where the listener is while a book plays. */
        const val SYNC_MS = 15_000L
        /** Previous chapter goes to this one's start when more than this far into it, like a CD player. */
        const val CHAPTER_RESTART_SEC = 3.0
    }
}
