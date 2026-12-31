package app.siansa.scrobble

import android.content.Context
import app.siansa.data.JsonFile
import app.siansa.data.SettingsRepository
import app.siansa.data.Song
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.net.BeatsListens
import app.siansa.net.LastFmApi
import app.siansa.net.beatsScrobbleReady
import app.siansa.net.beatsSkipsReady
import app.siansa.net.ListenBrainzApi
import app.siansa.net.MusicSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/** A finished listen that still has to reach one or more services (kept across restarts). */
@Serializable
data class PendingListen(
    val song: Song, val startedAtSec: Long, val targets: Set<String>, val albumArtist: String? = null,
    /** For a skip ([Scrobbler.BEATS_SKIP]): how many seconds of the song were heard. */
    val heardSec: Long = 0,
)

/**
 * Sends "now playing" and finished listens to the music server, Siansa Beats, Last.fm and ListenBrainz/Koito.
 * A listen counts after half the song or four minutes, for songs longer than 30 seconds (Last.fm's rule).
 * Listens that fail (offline, server down) are kept and retried with the next one.
 */
class Scrobbler(
    context: Context,
    private val settings: SettingsRepository,
    private val source: MusicSource,
    private val lastFm: LastFmApi,
    private val listenBrainz: ListenBrainzApi,
    private val scope: CoroutineScope,
    /** Posts [body] to Siansa Beats' [path] ("Scrobble to Siansa Beats"); null where there's no Siansa Beats to ask. */
    private val beats: (suspend (path: String, body: String) -> Unit)? = null,
    /** Whose library a song is from: the user in use, or another user whose music shows with theirs (issue #356). */
    private val sourceOf: suspend (songId: String) -> Int = { Users.active },
    /** The artist of the song's album, from the library (for Last.fm, which finds the album and its cover by it). */
    private val albumArtistOf: suspend (Song) -> String? = { null },
    /**
     * The listener Siansa Beats keeps a listen under, for a song of [user]'s library ([sourceOf]): a shown user's song is
     * their listen, not the user in use's (issue #1624; Kids' plays make Kids' mixes).
     */
    private val listenerOf: (user: Int) -> String = { BeatsListens.listener(settings.current) },
    /** A play of a song that began at a time (ms) went to the music server, which counts it. */
    private val counted: suspend (song: Song, startedAtMs: Long) -> Unit = { _, _ -> },
) {
    private val pending = JsonFile(File(context.filesDir, Users.scoped("pending_scrobbles.json")), ListSerializer(PendingListen.serializer())) { emptyList() }
    private val flushLock = Mutex()

    /** Whose listen [song] is in Siansa Beats: its library's user ([listenerOf]). */
    private suspend fun beatsListener(song: Song): String = listenerOf(runCatching { sourceOf(song.id) }.getOrDefault(Users.active))

    fun nowPlaying(song: Song) {
        if (!scrobblesSong(song.id)) return
        val s = settings.current
        scope.launch {
            if (!scrobbles(song, s.scrobbleOffUsers)) return@launch
            if (s.scrobbleNavidrome) runCatching { source.scrobble(song.id, submission = false) }
            val albumArtist = if (s.beatsScrobbleReady || s.lastFmReady) albumArtist(song) else null
            if (s.beatsScrobbleReady) runCatching { beats?.invoke(BeatsListens.NOW, BeatsListens.now(beatsListener(song), song, albumArtist)) }
                .onFailure { AppLog.w("Scrobble", "Siansa Beats now playing failed: ${it.message}") }
            if (s.lastFmReady) runCatching { lastFm.nowPlaying(lastFmKeys(), song, albumArtist) }
                .onFailure { AppLog.w("Scrobble", "Last.fm now playing failed: ${it.message}") }
            if (s.listenBrainzReady) runCatching { listenBrainz.nowPlaying(s.listenBrainzUrl, s.listenBrainzToken, song) }
                .onFailure { AppLog.w("Scrobble", "ListenBrainz now playing failed: ${it.message}") }
        }
    }

    /**
     * Where the playing song is (play, pause, and every so often), for servers that follow playback as it
     * happens (Emby, issue #113). Goes with "Scrobble to the server": it's off, nothing is sent.
     */
    fun progress(song: Song, positionMs: Long, paused: Boolean) = timeline(song) { source.playbackProgress(song.id, positionMs, paused) }

    /** The song stopped being the current one, [positionMs] in; for servers with a playback timeline. */
    fun stopped(song: Song, positionMs: Long) = timeline(song) { source.playbackStopped(song.id, positionMs) }

    private fun timeline(song: Song, send: suspend () -> Unit) {
        if (!scrobblesSong(song.id)) return
        val s = settings.current
        if (!s.scrobbleNavidrome) return
        scope.launch {
            if (!scrobbles(song, s.scrobbleOffUsers)) return@launch
            runCatching { send() }.onFailure { AppLog.d("Scrobble", "Playback timeline for ${song.id} not sent: ${it.message}") }
        }
    }

    /** Called when a song stops being the current one, with how long it was actually heard. */
    fun finished(song: Song, startedAtMs: Long, listenedMs: Long) {
        if (!scrobblesSong(song.id)) return
        val durationMs = song.durationSec * 1000L
        val percent = settings.current.scrobblePercent
        // One rule for every place a listen goes (the server, Siansa Beats, Last.fm, ListenBrainz): Settings ›
        // Scrobbling › When a song counts.
        if (!listenCounts(durationMs, listenedMs, percent)) {
            AppLog.i("Scrobble", "Not counted: \"${song.title}\" (heard ${listenedMs / 1000}s of ${song.durationSec}s, needs $percent% or 4 min)")
            return
        }
        val s = settings.current
        val targets = scrobbleTargets(s)
        if (targets.isEmpty()) return
        scope.launch {
            if (!scrobbles(song, s.scrobbleOffUsers)) {
                AppLog.i("Scrobble", "Not sent: \"${song.title}\" is from user ${sourceOf(song.id) + 1}, whose songs aren't scrobbled")
                return@launch
            }
            val albumArtist = albumArtist(song)
            pending.update { it + PendingListen(song, startedAtMs / 1000, targets, albumArtist) }
            flush()
        }
    }

    /**
     * The listener went on to another song by hand, [listenedMs] into [song], before it counted as a listen: a skip,
     * which Siansa Beats' mixes go by (0.64). Sent with the listens, and kept like them while it
     * can't be reached. A song that ended by itself, or one given up within a second, is no skip.
     */
    fun skipped(song: Song, startedAtMs: Long, listenedMs: Long) {
        if (!scrobblesSong(song.id)) return
        val s = settings.current
        if (!s.beatsSkipsReady || !skipCounts(song.durationSec * 1000L, listenedMs, s.scrobblePercent)) return
        scope.launch {
            if (!scrobbles(song, s.scrobbleOffUsers)) return@launch
            AppLog.i("Scrobble", "Skipped: \"${song.title}\" (heard ${listenedMs / 1000}s of ${song.durationSec}s)")
            pending.update { it + PendingListen(song, startedAtMs / 1000, setOf(BEATS_SKIP), heardSec = listenedMs / 1000) }
            flush()
        }
    }

    /** The album's artist when the library knows it; a lookup that fails is no reason to lose the listen. */
    private suspend fun albumArtist(song: Song): String? =
        runCatching { albumArtistOf(song)?.trim()?.takeIf { it.isNotBlank() } }
            .onFailure { AppLog.d("Scrobble", "No album artist for \"${song.title}\": ${it.message}") }.getOrNull()

    /** Sends every waiting listen, oldest first; whatever still fails stays for next time. */
    /** Listens still waiting to be sent to Last.fm or ListenBrainz (shown under Settings › Services). */
    suspend fun pendingCount(): Int = pending.read().size

    suspend fun flush() = flushLock.withLock {
        val queue = pending.read()
        if (queue.isEmpty()) return@withLock
        val left = ArrayList<PendingListen>()
        for (item in queue) {
            val failed = item.targets.filterNot { target -> send(target, item) }.toSet()
            if (failed.isNotEmpty()) left += item.copy(targets = failed)
        }
        // Keep at most a few thousand, so a long offline stretch can't grow the file without limit.
        pending.update { current -> (left + current.drop(queue.size)).takeLast(5000) }
        // Where they went, so the log answers "is it still sending there?".
        val places = queue.flatMap { it.targets }.distinct().sorted().joinToString()
        AppLog.i("Scrobble", "Sent ${queue.size - left.size} listen(s) to $places, ${left.size} waiting")
    }

    private suspend fun send(target: String, item: PendingListen): Boolean {
        val s = settings.current
        return runCatching {
            when (target) {
                NAVIDROME -> {
                    source.scrobble(item.song.id, submission = true, timeMs = item.startedAtSec * 1000)
                    runCatching { counted(item.song, item.startedAtSec * 1000) }.onFailure { AppLog.d("Scrobble", "The phone's own count wasn't kept: ${it.message}") }
                }
                // Still set up when it's sent (perhaps days later): a listen kept for a Siansa Beats that's gone is dropped.
                BEATS -> if (s.beatsScrobbleReady) {
                    beats?.invoke(BeatsListens.PATH, BeatsListens.listen(beatsListener(item.song), item.song, item.startedAtSec, item.albumArtist))
                } else Unit
                BEATS_SKIP -> if (s.beatsSkipsReady) {
                    beats?.invoke(BeatsListens.SKIPS, BeatsListens.skip(beatsListener(item.song), item.song, item.startedAtSec, item.heardSec))
                } else Unit
                LASTFM -> if (s.lastFmReady) lastFm.scrobble(lastFmKeys(), item.song, item.startedAtSec, item.albumArtist) else Unit
                LISTENBRAINZ -> if (s.listenBrainzReady) listenBrainz.listen(s.listenBrainzUrl, s.listenBrainzToken, item.song, item.startedAtSec) else Unit
                else -> Unit
            }
        }.onFailure {
            val name = when (target) {
                NAVIDROME -> "Your server (${source.kind.name.lowercase()})"
                BEATS, BEATS_SKIP -> "Siansa Beats"
                else -> target
            }
            AppLog.w("Scrobble", "$name failed for \"${item.song.title}\": ${it.message}")
        }.isSuccess
    }

    /** Whether [song] may be scrobbled: not from a user whose songs are set not to be (issue #356). */
    private suspend fun scrobbles(song: Song, off: Set<Int>): Boolean =
        off.isEmpty() || scrobblesFrom(runCatching { sourceOf(song.id) }.getOrDefault(Users.active), off)

    private fun lastFmKeys(): LastFmApi.Keys {
        val s = settings.current
        return LastFmApi.Keys(s.lastFmApiKey, s.lastFmSecret, s.lastFmSession)
    }

    companion object {
        /**
         * Who Siansa Beats keeps a listen of [user]'s song under (issue #1624): the user in use ([active], [mine]) or a
         * user shown with them, by their own login ([theirs]).
         */
        fun beatsListenerFor(user: Int, active: Int, mine: app.siansa.data.AppSettings, theirs: (Int) -> app.siansa.data.AppSettings): String =
            BeatsListens.listener(if (user == active) mine else theirs(user))

        const val NAVIDROME = "navidrome"
        const val BEATS = "beats"
        const val BEATS_SKIP = "beats skip"
        const val LASTFM = "lastfm"
        const val LISTENBRAINZ = "listenbrainz"
    }
}

/** Where a finished listen goes, by what's switched on and set up: any of [Scrobbler]'s targets. */
fun scrobbleTargets(s: app.siansa.data.AppSettings): Set<String> = buildSet {
    if (s.scrobbleNavidrome) add(Scrobbler.NAVIDROME)
    if (s.beatsScrobbleReady) add(Scrobbler.BEATS)
    if (s.lastFmReady) add(Scrobbler.LASTFM)
    if (s.listenBrainzReady) add(Scrobbler.LISTENBRAINZ)
}

/**
 * These settings with the listen server (ListenBrainz or Koito) set to [url] and [token], as "Test and save" keeps
 * them. An empty token takes the server away and switches sending off. A new one switches sending on the first time
 * only: changing the address or token later leaves "Send listens" as it was set (saving switched it
 * back on, and an emptied token couldn't be saved at all).
 */
fun app.siansa.data.AppSettings.withListenServer(url: String, token: String): app.siansa.data.AppSettings =
    if (token.isBlank()) copy(listenBrainzEnabled = false, listenBrainzUrl = "", listenBrainzToken = "")
    else copy(
        listenBrainzEnabled = listenBrainzEnabled || listenBrainzToken.isBlank(),
        listenBrainzUrl = url.trim(),
        listenBrainzToken = token.trim(),
    )

/** The choices for how much of a song must be heard before it counts (issue #270). */
val SCROBBLE_PERCENTS = listOf(25, 40, 50, 60, 75, 90)

/**
 * How long a song of [durationMs] must be heard to be scrobbled: [percent] of it (10–100), or four minutes,
 * whichever comes first, as Last.fm asks.
 */
fun scrobbleNeededMs(durationMs: Long, percent: Int): Long =
    minOf(durationMs * percent.coerceIn(10, 100) / 100, 240_000L)

/**
 * Whether a song of [durationMs] heard for [listenedMs] counts as a listen, by "When a song counts" ([percent]): the
 * share of it, or four minutes, and at least 10 seconds; a song of 30 seconds or less never does.
 */
fun listenCounts(durationMs: Long, listenedMs: Long, percent: Int): Boolean =
    durationMs !in 1..30_000 && listenedMs >= scrobbleNeededMs(durationMs, percent) && listenedMs >= 10_000

/** A song given up this early is a slip of the finger or a flick through the queue, not a skip. */
const val SKIP_HEARD_MS = 1_000L

/**
 * Whether going on from a song of [durationMs] after [listenedMs] is a skip: heard for a second or more, and not long
 * enough to count as a listen ([listenCounts], by "When a song counts").
 */
fun skipCounts(durationMs: Long, listenedMs: Long, percent: Int): Boolean =
    listenedMs >= SKIP_HEARD_MS && !listenCounts(durationMs, listenedMs, percent)

/** Whether songs from [user]'s library are scrobbled, given the users set not to be (issue #356). */
fun scrobblesFrom(user: Int, off: Set<Int>): Boolean = user !in off

/** Whether a song is ever scrobbled: radio stations and podcast episodes (issue #353) never are. */
fun scrobblesSong(id: String): Boolean = !app.siansa.data.OutsideMedia.isOutside(id)
