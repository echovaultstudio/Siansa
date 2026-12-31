package app.siansa.data

import app.siansa.log.AppLog
import app.siansa.net.beatsScrobbleReady
import app.siansa.net.LastFmApi
import app.siansa.net.MusicSource
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Liked songs. Hearts are stored in Navidrome (star) and, when Last.fm is connected, sent there as
 * loves. The screen updates at once; a failed change is undone.
 */
/**
 * Liked songs as a list shows them: the songs liked in the app first ([likedHere], newest first) when the
 * server doesn't list them yet, then the server's, without any unliked in the app since.
 */
internal fun mergeLikedSongs(fromServer: List<Song>, likedHere: List<Song>, overrides: Map<String, Boolean>): List<Song> {
    val listed = fromServer.mapTo(HashSet()) { it.id }
    val added = likedHere.filter { it.id !in listed && overrides[it.id] == true }
    return (added + fromServer).filter { overrides[it.id] ?: true }.distinctBy { it.id }
}

class Favorites(
    private val subsonic: SubsonicApi,
    /** The source in use (issue #113); it sends another shown user's song to their server (issue #427). */
    private val source: MusicSource,
    private val lastFm: LastFmApi,
    private val settings: SettingsRepository,
    private val library: LibraryRepository,
    private val scope: CoroutineScope,
    /** Posts to Siansa Beats (hearts go on to Last.fm through it, when it sends listens on). */
    private val beats: (suspend (path: String, body: String) -> Unit)? = null,
) {
    // Changes made in the app since the last sync, on top of what the synced songs say.
    private val overrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val changes: StateFlow<Map<String, Boolean>> = overrides.asStateFlow()

    // Bumped once Navidrome has answered a change (issue #250): lists that ask Navidrome reload then, not
    // the moment the heart is tapped, when Navidrome doesn't have the like yet.
    private val _saved = MutableStateFlow(0)
    val saved: StateFlow<Int> = _saved.asStateFlow()

    // Songs liked in the app since it started, newest first, so a list can show them before Navidrome lists them.
    private val likedHere = MutableStateFlow<List<Song>>(emptyList())

    // One change goes to the server at a time, so a later one never overtakes an earlier one of the same song.
    private val sending = Mutex()

    // Each song's last change, by its number: an earlier one still waiting isn't sent, and isn't undone when it fails.
    private val changeCount = AtomicLong()
    private val lastChange = ConcurrentHashMap<String, Long>()

    // Whether the server has each changed song liked, by what it last took: what a failed change goes back to.
    private val onServer = ConcurrentHashMap<String, Boolean>()

    fun isLiked(song: Song): Boolean {
        return overrides.value[song.id] ?: song.starred
    }

    /**
     * [fromServer] (Navidrome's liked songs, newest first) with the songs liked in the app that it doesn't
     * list yet put first, and the ones unliked in the app left out.
     */
    fun mergeLiked(fromServer: List<Song>): List<Song> = mergeLikedSongs(fromServer, likedHere.value, overrides.value)

    fun toggle(song: Song) = set(listOf(song), !isLiked(song))

    /**
     * Likes or unlikes [songs], leaving those that are so already. They're sent one after the other, the last first, as
     * the server lists the newest like first, and lists that ask it reload once at the end. A song changed again
     * meanwhile is left to that later change. After [GIVE_UP_AFTER] failures in a row the rest isn't tried: each would
     * wait for a server that's gone. [onFailed] gets how many the server didn't take, when there are any.
     */
    fun set(songs: List<Song>, liked: Boolean, onFailed: (Int) -> Unit = {}) {
        val change = songs.filter { isLiked(it) != liked }.distinctBy { it.id }
        if (change.isEmpty()) return
        val ids = change.mapTo(HashSet()) { it.id }
        val number = changeCount.incrementAndGet()
        ids.forEach { lastChange[it] = number }
        change.forEach { onServer.putIfAbsent(it.id, !liked) }
        overrides.update { it + change.associate { s -> s.id to liked } }
        likedHere.update { list -> (if (liked) change else emptyList()) + list.filter { it.id !in ids } }
        scope.launch {
            val sent = ArrayList<Song>()
            var failed = 0
            var inARow = 0
            for (song in change.asReversed()) {
                val taken = sending.withLock {
                    when {
                        lastChange[song.id] != number -> null
                        inARow >= GIVE_UP_AFTER -> false
                        else -> send(song, liked).also { if (it) onServer[song.id] = liked }
                    }.also { if (it == false && lastChange[song.id] == number) undo(song) }
                } ?: continue
                if (taken) {
                    sent += song
                    inARow = 0
                } else {
                    failed++
                    inARow++
                }
            }
            _saved.update { it + 1 }
            if (failed > 0) onFailed(failed)
            sent.forEach { if (onServer[it.id] == liked) tellOthers(it, liked) }
        }
    }

    /** The server didn't take it: as the server has it, which an earlier change may not have reached either. */
    private fun undo(song: Song) {
        val liked = onServer[song.id] == true
        overrides.update { it + (song.id to liked) }
        if (!liked) likedHere.update { list -> list.filter { it.id != song.id } }
    }

    /** Sends one like to the server; false when that fails. */
    private suspend fun send(song: Song, liked: Boolean): Boolean {
        // Another shown user's song is liked with their login, in their account (issue #141).
        val login = subsonic.loginFor(song.id)
        val who = login?.let { "user ${it.navidromeUser} (their song)" } ?: "user ${settings.current.navidromeUser}"
        val api: MusicSource = source
        val ok = runCatching { if (liked) api.star(song.id) else api.unstar(song.id) }
            .onFailure { AppLog.w("Favorites", "Navidrome ${if (liked) "star" else "unstar"} for $who failed: ${it.message}") }
            .isSuccess
        if (!ok) return false
        AppLog.i("Favorites", "${if (liked) "Liked" else "Unliked"} ${song.id} \"${song.title}\" for $who")
        // Read it back: Navidrome answered OK, but say so in the log if the song still isn't (un)liked there.
        runCatching { api.song(song.id).starred }
            .onSuccess { now ->
                if (now != liked) AppLog.w("Favorites", "Navidrome answered OK but ${song.id} is ${if (now) "still" else "not"} liked there for $who")
                else AppLog.d("Favorites", "Checked: ${song.id} is ${if (now) "liked" else "not liked"} in Navidrome for $who")
            }
        runCatching { library.setStarred(song.id, liked) }
        return true
    }

    /** Sends a like the server took on to Siansa Beats and Last.fm. */
    private suspend fun tellOthers(song: Song, liked: Boolean) {
        val s = settings.current
        // Siansa Beats takes the heart too when listens go to it: it loves the song on Last.fm for a listener who
        // has it send their listens on (Siansa Beats 0.29.2), and keeps nothing else.
        if (s.beatsScrobbleReady) {
            runCatching { beats?.invoke(app.siansa.net.BeatsListens.LOVES, app.siansa.net.BeatsListens.love(app.siansa.net.BeatsListens.listener(s), song, liked)) }
                .onSuccess { AppLog.i("Favorites", "Siansa Beats: ${if (liked) "loved" else "unloved"} \"${song.artist}\" – \"${song.title}\"") }
                .onFailure { AppLog.w("Favorites", "Siansa Beats love failed: ${it.message}") }
        }
        if (s.lastFmReady) {
            runCatching { lastFm.love(LastFmApi.Keys(s.lastFmApiKey, s.lastFmSecret, s.lastFmSession), song, liked) }
                .onSuccess { AppLog.i("Favorites", "Last.fm: ${if (liked) "loved" else "unloved"} \"${song.artist}\" – \"${song.title}\"") }
                .onFailure { AppLog.w("Favorites", "Last.fm love failed: ${it.message}") }
        } else {
            AppLog.i(
                "Favorites",
                "Not sent to Last.fm: " + when {
                    !s.lastFmEnabled -> "Last.fm scrobbling is switched off"
                    s.lastFmSession.isBlank() -> "not signed in to Last.fm (Settings › Scrobbling › Last.fm)"
                    else -> "API key or shared secret missing"
                },
            )
        }
    }

    private companion object {
        const val GIVE_UP_AFTER = 3
    }
}
