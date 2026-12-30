package app.siansa.offline

import android.content.Context
import android.os.SystemClock
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.WorkerParameters
import app.siansa.SiansaApp
import app.siansa.data.Album
import app.siansa.data.AppSettings
import app.siansa.data.Artist
import app.siansa.data.JsonFile
import app.siansa.data.Playlist
import app.siansa.data.cover
import app.siansa.data.LibraryRepository
import app.siansa.data.LocalPlaylist
import app.siansa.data.LocalPlaylists
import app.siansa.data.toPlaylist
import app.siansa.data.Song
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.net.MusicSource
import app.siansa.playback.Streaming
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/** A song saved on the phone: its details (so it can be listed and played offline) and its size. */
@Serializable
data class DownloadedSong(val song: Song, val bytes: Long = 0, val at: Long = 0, val kbps: Int = 0)

/** What can be picked for downloading in the Downloads menu. */
@Serializable
enum class OfflineKind { ALBUM, PLAYLIST, ARTIST, LIKED, SONG }

/**
 * Something you chose to keep on the phone: an album, playlist, artist, your liked songs or one song.
 * [songIds] are its songs as they were last checked; playlists, artists and liked songs are checked again
 * so songs added later are downloaded too.
 */
@Serializable
data class OfflineItem(
    val kind: OfflineKind,
    val id: String,
    val name: String,
    val subtitle: String = "",
    val cover: String? = null,
    val songIds: List<String> = emptyList(),
    val addedAt: Long = 0,
) {
    val key: String get() = key(kind, id)

    companion object {
        fun key(kind: OfflineKind, id: String) = "$kind:$id"
        const val LIKED_ID = "liked"
    }
}

fun Album.offlineItem() = OfflineItem(OfflineKind.ALBUM, id, name, artist, coverArt)
fun Playlist.offlineItem() = OfflineItem(OfflineKind.PLAYLIST, id, name, owner.orEmpty(), coverArt)
fun Artist.offlineItem() = OfflineItem(OfflineKind.ARTIST, id, name, "", coverArt)
fun Song.offlineItem() = OfflineItem(OfflineKind.SONG, id, title, artist, cover)
fun LocalPlaylist.offlineItem() = toPlaylist().offlineItem().copy(subtitle = "On this phone")
fun likedOfflineItem() = OfflineItem(OfflineKind.LIKED, OfflineItem.LIKED_ID, "Liked songs")

/** What you chose, what's downloaded, and what's still waiting to be (oldest first). */
@Serializable
data class DownloadList(
    val items: List<OfflineItem> = emptyList(),
    val done: List<DownloadedSong> = emptyList(),
    val waiting: List<Song> = emptyList(),
    /**
     * Songs you removed one by one from Downloaded songs: a playlist, artist or Liked songs checked
     * again doesn't download them back. Choosing the item (or the song) again brings them back.
     */
    val skipped: Set<String> = emptySet(),
    /** How often the server failed to send a waiting song, by its id ([DownloadRetry]). */
    val tries: Map<String, Int> = emptyMap(),
    /** Rounds of tries in a row in which nothing was downloaded: the more, the longer the pause before the next. */
    val failedRounds: Int = 0,
    /** Songs that came from another login shown next to the one in use, with that login's id ([OthersDownloads]). */
    val others: Map<String, Int> = emptyMap(),
)

/** How much of an album or playlist is on the phone, for its download button. */
enum class OfflineState { NONE, WAITING, PARTLY, ALL }

/**
 * What's on the phone, for "Only downloaded music" (issues #56 and #141): the albums and artists that
 * have at least one downloaded song, the playlists chosen for downloading that have some of their songs
 * here, and every downloaded song.
 */
data class OfflineShelf(
    val songs: Set<String> = emptySet(),
    val albums: Set<String> = emptySet(),
    val artists: Set<String> = emptySet(),
    val playlists: Set<String> = emptySet(),
    val liked: Boolean = false,
) {
    val isEmpty: Boolean get() = songs.isEmpty()
}

/** The download list's decisions, kept apart from files and the network so they can be tested. */
object OfflinePlan {
    /**
     * [list] with [item] chosen (or its songs updated), and its songs that aren't on the phone yet waiting.
     * [explicit] is true when you chose it (it brings back songs you removed by hand); false when a
     * playlist, artist or Liked songs is only checked again, which leaves those songs out.
     */
    fun choose(list: DownloadList, item: OfflineItem, songs: List<Song>, explicit: Boolean = true): DownloadList {
        val skipped = if (explicit) list.skipped - songs.mapTo(HashSet()) { it.id } else list.skipped
        val kept = songs.filter { it.id !in skipped }
        val updated = item.copy(songIds = kept.map { it.id }.distinct())
        val items = if (list.items.any { it.key == item.key }) list.items.map { if (it.key == item.key) updated.copy(addedAt = it.addedAt) else it }
        else list.items + updated
        // Songs given up earlier are tried again when you choose them again.
        val asked = if (explicit) list.copy(tries = list.tries - songs.mapTo(HashSet()) { it.id }, failedRounds = 0) else list
        // Songs that dropped out of a playlist (or were unliked) go, unless something else still wants them.
        return prune(enqueue(asked.copy(items = items, skipped = skipped), kept))
    }

    /** [list] with each of [songs] chosen by itself at [at], as [choose] does for one, all in one go. */
    fun chooseEach(list: DownloadList, songs: List<Song>, at: Long): DownloadList {
        val picked = songs.distinctBy { it.id }.associateBy { it.offlineItem().key }
        fun item(song: Song, since: Long) = song.offlineItem().copy(songIds = listOf(song.id), addedAt = since)
        val known = list.items.mapTo(HashSet()) { it.key }
        val items = list.items.map { had -> picked[had.key]?.let { item(it, had.addedAt) } ?: had } +
            picked.filterKeys { it !in known }.values.map { item(it, at) }
        val ids = songs.mapTo(HashSet()) { it.id }
        return enqueue(list.copy(items = items, skipped = list.skipped - ids, tries = list.tries - ids, failedRounds = 0), songs)
    }

    /**
     * [list] without the songs [ids], removed by hand from Downloaded songs: they're taken out of every
     * album, playlist and artist that had them (one left with no songs goes too) and aren't downloaded again
     * when a playlist is checked for new songs.
     */
    /**
     * "Stop all downloads" (issue #235): every song still waiting is dropped and won't come back by itself,
     * as if removed by hand; songs already downloaded stay. Albums and playlists left with no songs go.
     */
    fun stopAll(list: DownloadList): DownloadList = removeSongs(list, list.waiting.mapTo(HashSet()) { it.id })

    fun removeSongs(list: DownloadList, ids: Set<String>): DownloadList {
        if (ids.isEmpty()) return list
        val items = list.items
            .map { it.copy(songIds = it.songIds.filterNot { id -> id in ids }) }
            .filter { it.songIds.isNotEmpty() }
        return remove(list.copy(items = items, skipped = list.skipped + ids), ids)
    }

    /**
     * [list] with the phone-only playlists ([phone], each with its songs) you chose to download kept up to
     * date (issue #147): songs added to one download, songs taken out go unless something else wants them,
     * and a playlist deleted (or sent to Navidrome) goes with its songs. A phone playlist you haven't chosen
     * to download isn't downloaded by itself (issue #235): making one just makes the playlist. Songs removed
     * by hand from Downloaded songs stay out, unless they're added to the playlist again: [previous] is each
     * playlist's songs at the last sync (null when the app has just started, so nothing counts as added).
     */
    fun syncPhonePlaylists(
        list: DownloadList,
        phone: List<Pair<OfflineItem, List<Song>>>,
        previous: Map<String, Set<String>>?,
    ): DownloadList {
        val keys = phone.mapTo(HashSet()) { it.first.key }
        var result = list.items
            .filter { it.kind == OfflineKind.PLAYLIST && LocalPlaylists.isLocal(it.id) && it.key !in keys }
            .fold(list) { l, gone -> drop(l, gone.key) }
        for ((item, songs) in phone) {
            // Only playlists already chosen for download (issue #235).
            val old = result.items.firstOrNull { it.key == item.key } ?: continue
            if (songs.isEmpty()) {
                result = drop(result, item.key)
                continue
            }
            val ids = songs.mapTo(HashSet()) { it.id }
            val added = if (previous == null) emptySet() else ids - previous[item.key].orEmpty()
            val skipped = result.skipped - added
            val wanted = songs.filter { it.id !in skipped }.map { it.id }.distinct()
            if (old.songIds == wanted && old.name == item.name && old.cover == item.cover) continue
            result = choose(result.copy(skipped = skipped), item.copy(addedAt = old.addedAt), songs, explicit = false)
        }
        return result
    }

    /** [list] without the item [key], and without songs no other item still wants. */
    fun drop(list: DownloadList, key: String): DownloadList = prune(list.copy(items = list.items.filterNot { it.key == key }))

    /** Ids of songs downloaded or waiting that no chosen item wants any more. */
    fun unwanted(list: DownloadList): Set<String> {
        val wanted = list.items.flatMapTo(HashSet()) { it.songIds }
        return (list.done.map { it.song.id } + list.waiting.map { it.id }).filterTo(HashSet()) { it !in wanted }
    }

    private fun prune(list: DownloadList): DownloadList {
        val gone = unwanted(list)
        return if (gone.isEmpty()) list else remove(list, gone)
    }

    /** [list] with [songs] added to the waiting list, skipping ones already downloaded or waiting. */
    fun enqueue(list: DownloadList, songs: List<Song>): DownloadList {
        val known = list.done.mapTo(HashSet()) { it.song.id } + list.waiting.map { it.id }
        val added = songs.filter { it.id !in known }.distinctBy { it.id }
        return if (added.isEmpty()) list else list.copy(waiting = list.waiting + added)
    }

    /** [list] without the songs [ids] (an item that fails for good keeps its other songs). */
    fun remove(list: DownloadList, ids: Set<String>): DownloadList =
        list.copy(done = list.done.filterNot { it.song.id in ids }, waiting = list.waiting.filterNot { it.id in ids },
            tries = list.tries - ids, others = list.others - ids)

    /** [song] moved from waiting to done. */
    fun finished(list: DownloadList, song: Song, bytes: Long, at: Long, kbps: Int = 0): DownloadList = list.copy(
        done = list.done.filterNot { it.song.id == song.id } + DownloadedSong(song, bytes, at, kbps),
        waiting = list.waiting.filterNot { it.id == song.id },
        tries = list.tries - song.id,
        failedRounds = 0,
    )

    fun state(songIds: List<String>, done: Set<String>, waiting: Set<String>): OfflineState {
        if (songIds.isEmpty()) return OfflineState.NONE
        val have = songIds.count { it in done }
        return when {
            have == songIds.size -> OfflineState.ALL
            songIds.any { it in waiting } -> OfflineState.WAITING
            have > 0 -> OfflineState.PARTLY
            else -> OfflineState.NONE
        }
    }

    /** What [list] has on the phone, by album, artist and playlist. */
    fun shelf(list: DownloadList): OfflineShelf {
        val songs = list.done.mapTo(HashSet()) { it.song.id }
        val withSongs = list.items.filter { item -> item.songIds.any { it in songs } }
        return OfflineShelf(
            songs = songs,
            albums = list.done.mapNotNullTo(HashSet()) { it.song.albumId },
            artists = list.done.flatMapTo(HashSet()) { d -> listOfNotNull(d.song.artistId) + d.song.artists.map { it.id } },
            playlists = withSongs.filter { it.kind == OfflineKind.PLAYLIST }.mapTo(HashSet()) { it.id },
            liked = withSongs.any { it.kind == OfflineKind.LIKED },
        )
    }

    /**
     * Whether a finished download got all of the file. Opus conversions only have an estimated length,
     * so they can end a little short or long of it.
     */
    fun complete(written: Long, total: Long, converted: Boolean): Boolean = converted || total <= 0 || written == total

    /** True when downloads have used up the limit ([limitMb] 0 = no limit). */
    fun full(usedBytes: Long, limitMb: Int): Boolean = limitMb > 0 && usedBytes >= limitMb * 1024L * 1024L

    /** The file name for a song id (Navidrome ids are letters and digits, but nothing else gets through). */
    fun fileName(id: String): String = id.replace(Regex("[^A-Za-z0-9_-]"), "_")
}

/**
 * Songs saved on the phone to play without a connection (issue #55). Unlike the song cache, nothing
 * here is removed until you remove it. Each song is the original file from Navidrome, kept in the app's
 * own storage (one folder per user); the player plays the file instead of streaming whenever it's there.
 *
 * Downloads run in the app's scope, a few songs at once ([run]). When they have to wait (for Wi-Fi, or a connection
 * that dropped), WorkManager starts them again once the network is back; after a failure not at once, but
 * after a pause that grows ([DownloadRetry]).
 */
class Downloads(
    private val context: Context,
    private val subsonic: MusicSource,
    private val library: LibraryRepository,
    private val http: OkHttpClient,
    private val settings: () -> AppSettings,
    private val scope: CoroutineScope,
    private val alarm: DownloadAlarm = WorkAlarm(context),
    private val transfers: Transfers = Transfers(),
) {
    /** Song ids downloaded and waiting, and the keys of the chosen items, for the screens. */
    data class Ids(val done: Set<String> = emptySet(), val waiting: Set<String> = emptySet(), val items: Set<String> = emptySet())

    data class Progress(
        val running: Boolean = false,
        /** The songs on their way, in the order they were asked for. */
        val coming: List<ComingSong> = emptyList(),
        val note: String? = null,
    ) {
        /** How much of the songs on their way is here, 0 to 1. */
        val part: Float get() = coming.filter { it.total > 0 }.let { known -> if (known.isEmpty()) 0f else known.sumOf { it.bytes }.toFloat() / known.sumOf { it.total } }
    }

    /** A song on its way: what's here of it, and how big it is (0 while that isn't known, as with Opus conversions). */
    data class ComingSong(val song: Song, val bytes: Long = 0, val total: Long = 0)

    private val dir = File(context.filesDir, Users.scoped("offline")).apply { mkdirs() }
    private val json = JsonFile(File(context.filesDir, Users.scoped("downloads.json")), DownloadList.serializer()) { DownloadList() }

    private val _list = MutableStateFlow(DownloadList())
    val list: StateFlow<DownloadList> = _list.asStateFlow()
    private val _ids = MutableStateFlow(Ids())
    val ids: StateFlow<Ids> = _ids.asStateFlow()
    private val _shelf = MutableStateFlow(OfflineShelf())
    /** What's on the phone by album, artist and playlist, for "Only downloaded music". */
    val shelf: StateFlow<OfflineShelf> = _shelf.asStateFlow()
    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    @Volatile private var job: Job? = null
    /** Each song on its way, by its id, so one can be called off alone. */
    private val coming = ConcurrentHashMap<String, Job>()

    /** When the last round failed (since the phone started), while the next one is waited for; else null. */
    @Volatile private var failedAt: Long? = null

    // Each phone-only playlist's songs at the last sync, to tell songs added to it.
    private var lastPhone: Map<String, Set<String>>? = null

    /** The song's file when it's downloaded. Called by the player for every song it opens, so it only looks at the disk. */
    fun fileFor(id: String): File? = File(dir, OfflinePlan.fileName(id)).takeIf { it.isFile }

    /** The downloaded songs of the item [key], in its order, for showing it without a connection. */
    fun songsOf(key: String): List<Song>? {
        val list = _list.value
        val item = list.items.firstOrNull { it.key == key } ?: return null
        val done = list.done.associateBy { it.song.id }
        return item.songIds.mapNotNull { done[it]?.song }
    }

    fun isDownloaded(id: String): Boolean = id in _ids.value.done

    /** The downloaded songs by their id; null until the list of them has been read, just after the start. */
    @Volatile var songs: Map<String, Song>? = null
        private set

    fun usedBytes(): Long = _list.value.done.sumOf { it.bytes }

    /** Keeps [item] on the phone, with [songs] as its songs; already-downloaded songs aren't fetched again. */
    fun choose(item: OfflineItem, songs: List<Song>) {
        if (songs.isEmpty()) return
        scope.launch {
            change { OfflinePlan.choose(it, item.copy(addedAt = System.currentTimeMillis()), songs) }
            AppLog.i("Downloads", "Chose ${item.kind.name.lowercase()} ${item.id} (${songs.size} songs), ${_list.value.waiting.size} waiting")
            start("chosen")
        }
    }

    /** Keeps each of [songs] on the phone by itself; the list is written once, however many they are. */
    fun chooseEach(songs: List<Song>) {
        if (songs.isEmpty()) return
        scope.launch {
            change { OfflinePlan.chooseEach(it, songs, System.currentTimeMillis()) }
            AppLog.i("Downloads", "Chose ${songs.size} songs one by one, ${_list.value.waiting.size} waiting")
            start("chosen")
        }
    }

    /** Looks up the songs of [item] and keeps it on the phone. */
    fun choose(item: OfflineItem) {
        scope.launch { chooseNow(item) }
    }

    private suspend fun chooseNow(item: OfflineItem) {
        val songs = runCatching { songsOf(item) }
            .onFailure { AppLog.w("Downloads", "Couldn't get the songs of ${item.key}: ${it.message}") }
            .getOrNull()
        if (songs.isNullOrEmpty()) {
            _progress.value = Progress(note = "Couldn't get the songs of ${item.name}")
            return
        }
        change { OfflinePlan.choose(it, item.copy(addedAt = System.currentTimeMillis()), songs) }
        AppLog.i("Downloads", "Chose ${item.kind.name.lowercase()} ${item.id} (${songs.size} songs), ${_list.value.waiting.size} waiting")
        start("chosen")
    }

    /** Stops keeping the item [key]; its songs are deleted unless another item still wants them. */
    fun drop(key: String) {
        scope.launch {
            change { OfflinePlan.drop(it, key) }
            AppLog.i("Downloads", "Removed $key from downloads")
        }
    }

    /** Removes the songs [ids] (chosen in Downloaded songs) from the phone, wherever they came from. */
    fun removeSongs(ids: Set<String>) {
        if (ids.isEmpty()) return
        scope.launch {
            change { OfflinePlan.removeSongs(it, ids) }
            AppLog.i("Downloads", "Removed ${ids.size} downloaded songs by hand")
        }
    }

    /** Keeps the phone-only playlists you chose to download up to date; called whenever they change. */
    suspend fun syncPhonePlaylists(playlists: List<LocalPlaylist>) {
        val phone = playlists.map { it.offlineItem() to it.songs }
        val previous = lastPhone
        lastPhone = phone.associate { (item, songs) -> item.key to songs.mapTo(HashSet()) { it.id } }
        // Nothing to do (the usual case): leave the file alone.
        if (OfflinePlan.syncPhonePlaylists(_list.value, phone, previous) == _list.value) return
        val before = _list.value.waiting.size
        change { OfflinePlan.syncPhonePlaylists(it, phone, previous) }
        val waiting = _list.value.waiting.size
        if (waiting != before) AppLog.i("Downloads", "Phone playlists synced (${playlists.size}), $waiting waiting")
        if (waiting > 0) start("phone playlists")
    }

    /**
     * Keeps the downloads of the item [fromKey] under [to] instead, so a phone playlist sent to Navidrome
     * stays on the phone without downloading its songs again.
     */
    suspend fun moveItem(fromKey: String, to: OfflineItem) {
        change { list -> list.copy(items = list.items.map { if (it.key == fromKey) to.copy(songIds = it.songIds, addedAt = it.addedAt) else it }) }
        AppLog.i("Downloads", "Kept the downloads of $fromKey as ${to.key}")
    }

    /** Downloads [items] (e.g. every playlist), one after the other. */
    fun chooseAll(items: List<OfflineItem>) {
        AppLog.i("Downloads", "Chose ${items.size} items at once")
        scope.launch { items.forEach { chooseNow(it) } }
    }

    /** Stops keeping [keys] (e.g. every playlist) at once. */
    fun dropAll(keys: List<String>) {
        val set = keys.toSet()
        scope.launch {
            change { list -> set.fold(list) { l, key -> OfflinePlan.drop(l, key) } }
            AppLog.i("Downloads", "Removed ${set.size} items from downloads")
        }
    }

    fun removeAll() {
        scope.launch {
            alarm.cancel()
            job?.cancel()
            change { DownloadList() }
            dir.listFiles()?.forEach { it.delete() }
            _progress.value = Progress()
            AppLog.i("Downloads", "Removed all downloads")
        }
    }

    /**
     * Checks playlists, artists and liked songs for songs added or removed since they were chosen, and
     * downloads the new ones. Albums don't change, so they're left as they are.
     */
    fun refresh() {
        scope.launch {
            // Phone-only playlists aren't on Navidrome; syncPhonePlaylists keeps them up to date.
            val checked = _list.value.items.filter { it.kind == OfflineKind.PLAYLIST || it.kind == OfflineKind.ARTIST || it.kind == OfflineKind.LIKED }
            for (item in checked.filterNot { it.kind == OfflineKind.PLAYLIST && LocalPlaylists.isLocal(it.id) }) {
                val songs = runCatching { songsOf(item) }.getOrNull() ?: continue
                // Songs removed by hand stay out; they don't count as a change either.
                val skipped = _list.value.skipped
                if (songs.filter { it.id !in skipped }.map { it.id }.toSet() == item.songIds.toSet()) continue
                AppLog.i("Downloads", "${item.key} changed: ${item.songIds.size} → ${songs.size} songs")
                change { OfflinePlan.choose(it, item, songs, explicit = false) }
            }
            if (_list.value.waiting.isNotEmpty()) start("refreshed")
        }
    }

    /** Whether music plays now, which needs the line too; set by AppGraph. */
    @Volatile var playing: () -> Boolean = { false }

    /** What's kept beside the songs: lyrics and measures; set by AppGraph. */
    @Volatile var extras: DownloadExtras? = null

    /** A playlist's songs, from the copy kept on the phone while it's unchanged (issue #251); set by AppGraph. */
    @Volatile var playlistSongs: (suspend (String) -> List<Song>)? = null

    /** All of [item]'s songs, also while only downloaded music shows: the ones still waiting are never taken off for it. */
    private suspend fun songsOf(item: OfflineItem): List<Song> = library.whole { allSongsOf(item) }

    private suspend fun allSongsOf(item: OfflineItem): List<Song> = when (item.kind) {
        OfflineKind.ALBUM -> library.album(item.id)?.let { library.songsOf(it) }.orEmpty().ifEmpty { subsonic.album(item.id).songs }
        OfflineKind.PLAYLIST -> library.keepSyncedSongs(playlistSongs?.invoke(item.id) ?: subsonic.playlist(item.id).songs, "downloads")
        OfflineKind.ARTIST -> library.artist(item.id)?.let { library.allSongsOf(it) }.orEmpty()
        OfflineKind.LIKED -> runCatching { subsonic.starredSongs() }
            .map { list ->
                val local = library.songs(list.map { it.id }).associateBy { it.id }
                library.keepSyncedSongs(list.map { local[it.id] ?: it }, "Downloads")
            }
            .getOrElse { library.starredSongs() }
        OfflineKind.SONG -> listOfNotNull(library.song(item.id))
    }

    /** Notes which downloads are another login's, by the ids of what's theirs ([owners]): before their music is hidden. */
    suspend fun noteOthers(owners: Map<String, Int>) {
        loaded.join()
        if (OthersDownloads.noted(_list.value, owners) != _list.value) note { OthersDownloads.noted(it, owners) }
    }

    /**
     * Deletes the downloads that came with a login that was removed, except the songs one of [sources] has too: the
     * logins whose music shows now, by id, the one in use's under null. While one of them can't be asked nothing is
     * deleted; it's tried again at the next start, or when the server is back.
     */
    suspend fun clearRemoved(logins: Collection<Int>, sources: Map<Int?, MusicSource>) {
        loaded.join()
        val left = OthersDownloads.left(_list.value, logins)
        if (left.isEmpty()) return
        val kept = HashMap<String, Int?>()
        for ((login, source) in sources) {
            val has = OthersDownloads.has(source, left.filter { it.id !in kept })
            if (has == null) {
                AppLog.i("Downloads", "${left.size} songs of a removed login stay until the server can say whose else they are")
                return
            }
            has.forEach { kept[it] = login }
        }
        val gone = left.mapTo(HashSet()) { it.id } - kept.keys
        change { OthersDownloads.without(it, gone, kept) }
        AppLog.i("Downloads", "A removed login's downloads: ${gone.size} songs gone, ${kept.size} kept as a login here has them too")
    }

    /** Applies [edit] to the list, and deletes the files of songs it no longer has. */
    private suspend fun change(edit: (DownloadList) -> DownloadList) {
        val before = _ids.value
        publish(json.update(edit))
        val after = _ids.value
        val gone = (before.done + before.waiting) - (after.done + after.waiting)
        if (gone.isEmpty()) return
        // Those on their way are called off first; the others carry on.
        gone.mapNotNull { coming[it] }.forEach { it.cancelAndJoin() }
        gone.forEach { id -> File(dir, OfflinePlan.fileName(id)).delete() }
        extras?.forget(gone)
        AppLog.i("Downloads", "Deleted ${gone.size} songs no longer chosen")
    }

    /** Stops every download still waiting (the ✕ beside the progress, issue #235); what's downloaded stays. */
    fun stopAll() {
        scope.launch {
            val waiting = _list.value.waiting.size
            alarm.cancel()
            job?.cancelAndJoin()
            change { OfflinePlan.stopAll(it) }
            _progress.value = Progress(note = "Stopped")
            AppLog.i("Downloads", "Stopped all downloads: $waiting songs won't download")
        }
    }

    /** Pauses the downloads (the Pause button); they carry on with [retry] or when more is chosen. */
    fun pause() {
        alarm.cancel()
        failedAt = null
        job?.cancel()
        _progress.value = Progress(note = "Paused")
        AppLog.i("Downloads", "Downloads paused, ${_list.value.waiting.size} waiting")
    }

    /** Starts the downloads if they aren't running, and waits for them. */
    suspend fun runShared(why: String) {
        val current = synchronized(this) {
            val before = job
            before?.takeIf { it.isActive } ?: scope.launch {
                // One just paused may still be letting go of its songs.
                before?.join()
                AppLog.i("Downloads", "Downloads starting ($why), ${_list.value.waiting.size} waiting")
                try {
                    run()
                } finally {
                    _progress.update { it.copy(running = false, coming = emptyList()) }
                }
            }.also { job = it }
        }
        current.join()
    }

    /** Lets the waiting songs download again, also those given up: Resume, or a setting changed (Wi-Fi only, the limit). */
    fun retry() {
        scope.launch {
            note(DownloadRetry::afresh)
            runShared("resumed or settings changed")
        }
    }

    /**
     * The server answers again after it couldn't be reached: downloads that failed needn't wait out their pause. Not
     * right after a failure, so a server that comes and goes isn't asked over and over.
     */
    fun serverBack() {
        val at = failedAt ?: return
        if (SystemClock.elapsedRealtime() - at < SERVER_BACK_REST_MS) return
        start("server is back")
    }

    private fun start(why: String) {
        scope.launch { runShared(why) }
    }

    /** What the songs on their way say to [run]. */
    private sealed interface Word {
        /** The server sends a song: it's there, so others may be asked for beside it. */
        data object Answered : Word
        /** [song] is done with: here ([bytes]), gone from the server ([bytes] null), failed ([error]), or taken off the list on its way ([dropped]). */
        class Over(val song: Song, val kbps: Int, val bytes: Long? = null, val error: IOException? = null, val dropped: Boolean = false) : Word
    }

    /**
     * Downloads what's waiting, [AT_ONCE] songs side by side: one song at a time leaves a fast line idle between songs
     * and over a long way (a VPN, a server elsewhere). The first goes alone until the server sends something, so a
     * server that's away is asked once a round, and while music plays they come one at a time, so it keeps its share.
     */
    private suspend fun run() = coroutineScope {
        failedAt = null
        val words = Channel<Word>(Channel.UNLIMITED)
        val going = HashSet<String>()
        val failed = HashSet<String>()
        var inARow = 0
        var answered = false
        var came = false
        /** Why this round ends: no more songs are asked for, and those on their way are waited for. */
        var trouble: DownloadTrouble? = null
        while (true) {
            ensureActive()
            while (trouble == null && going.size < (if (answered && !playing()) AT_ONCE else 1)) {
                val song = DownloadRetry.next(_list.value, failed + going) ?: break
                val s = settings()
                if (going.isEmpty()) {
                    if (mustWait(s)) return@coroutineScope
                } else if (!mayBegin(s)) break
                going += song.id
                _progress.update { Progress(running = true, coming = it.coming + ComingSong(song)) }
                // Taken off the list before it began, it still says that it's over: [run] waits for its word.
                coming[song.id] = launch(start = CoroutineStart.ATOMIC) { words.trySend(fetch(song, s.downloadKbps) { words.trySend(Word.Answered) }) }
            }
            if (going.isEmpty()) break
            val word = when (val w = words.receive()) {
                is Word.Answered -> { answered = true; continue }
                is Word.Over -> w
            }
            val song = word.song
            going -= song.id
            coming.remove(song.id)
            _progress.update { p -> p.copy(coming = p.coming.filterNot { it.song.id == song.id }) }
            when {
                word.dropped -> Unit
                word.error != null -> {
                    val whose = failed(song, word.error)
                    failed += song.id
                    inARow++
                    if (whose == DownloadTrouble.SERVER || whose == DownloadTrouble.PHONE || inARow >= DownloadRetry.FAILED_IN_A_ROW) trouble = trouble ?: whose
                }
                word.bytes == null -> {
                    inARow = 0
                    // Navidrome doesn't have it (any more): no point trying again.
                    change { OfflinePlan.remove(it, setOf(song.id)) }
                }
                else -> {
                    inARow = 0
                    // Taken off the list just as it was done, it stays off, and its file goes too.
                    note { l -> if (l.waiting.none { it.id == song.id }) l else OfflinePlan.finished(l, song, word.bytes, System.currentTimeMillis(), word.kbps) }
                    if (song.id !in _ids.value.done) File(dir, OfflinePlan.fileName(song.id)).delete()
                    came = true
                }
            }
        }
        trouble?.let { tryLater(DownloadRetry.note(it)) } ?: ended(came)
    }

    /** Fetches [song]; [answered] is called once the server sends it. Cancelled alone, when it was taken off the list, it's dropped. */
    private suspend fun fetch(song: Song, kbps: Int, answered: () -> Unit): Word = try {
        coroutineScope {
            val call = ask(song, kbps)
            // Called off, it stops at once, also while the server has gone quiet.
            val watcher = launch(start = CoroutineStart.ATOMIC) { try { awaitCancellation() } finally { call.cancel() } }
            try {
                Word.Over(song, kbps, bytes = download(song, kbps, call, answered))
            } finally {
                watcher.cancel()
            }
        }
    } catch (e: IOException) {
        // Paused or stopped meanwhile: not a failure, and nothing to try again by itself.
        if (coroutineContext.isActive) Word.Over(song, kbps, error = e) else Word.Over(song, kbps, dropped = true)
    } catch (e: CancellationException) {
        Word.Over(song, kbps, dropped = true)
    }

    /**
     * Whether another song may begin beside those on their way. Under a storage limit what they bring counts as here
     * already, so none begins until their size is known.
     */
    private fun mayBegin(s: AppSettings): Boolean {
        if (!s.navidromeReady || !mayFetch()) return false
        if (s.downloadLimitMb <= 0) return true
        val sizes = _progress.value.coming.map { maxOf(it.total, it.bytes) }
        return sizes.all { it > 0 } && !OfflinePlan.full(usedBytes() + sizes.sum(), s.downloadLimitMb)
    }

    /** Whether nothing may be downloaded now; the page then says why. */
    private fun mustWait(s: AppSettings): Boolean {
        if (!s.navidromeReady) {
            stopped("Your server isn't set up")
            return true
        }
        // A VPN counts as mobile data (issue #299): with Wi-Fi only on, nothing downloads through one.
        if (!mayFetch()) {
            val vpn = Streaming.vpnOn(context)
            // Android may call a VPN unmetered and start the work again at once: look again in a while then.
            alarm.set(NetworkType.UNMETERED, if (vpn) 15 else 0)
            stopped(if (vpn) "Waiting for Wi-Fi without a VPN" else "Waiting for Wi-Fi")
            return true
        }
        if (OfflinePlan.full(usedBytes(), s.downloadLimitMb)) {
            AppLog.i("Downloads", "Storage limit of ${s.downloadLimitMb} MB reached, ${_list.value.waiting.size} still waiting", event = "download.storage_full",
                fields = mapOf("limit_mb" to s.downloadLimitMb, "waiting" to _list.value.waiting.size))
            stopped("Storage limit reached")
            return true
        }
        return false
    }

    /** Notes that [song] didn't come because of [e], and says whose trouble it was. */
    private suspend fun failed(song: Song, e: IOException): DownloadTrouble {
        val trouble = DownloadRetry.troubleOf(e)
        // The reason itself, so a lost connection isn't reported as a fault (Failures).
        val type = if (e is DownloadFailure) e.cause?.javaClass?.simpleName ?: "IOException" else e.javaClass.simpleName
        AppLog.w("Downloads", "Download of ${song.id} stopped (${trouble.name.lowercase()}): $type: ${e.message}", event = "download.failed",
            fields = mapOf("song_id" to song.id, "error_type" to type))
        note { DownloadRetry.failed(it, song, trouble) }
        return trouble
    }

    /** Ends this round of tries after a failure; the next one comes after a pause. */
    private suspend fun tryLater(note: String) {
        note { it.copy(failedRounds = it.failedRounds + 1) }
        failedAt = SystemClock.elapsedRealtime()
        val minutes = DownloadRetry.pauseMinutes(_list.value.failedRounds)
        AppLog.i("Downloads", "${_list.value.waiting.size} songs still waiting, trying again in $minutes min")
        alarm.set(if (settings().downloadWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED, minutes)
        stopped(note)
    }

    /** Applies [edit] to the list, only for as long as the app runs when a full phone can't save it. */
    private suspend fun note(edit: (DownloadList) -> DownloadList) {
        publish(json.hold({ AppLog.w("Downloads", "Couldn't save the list of downloads: ${it.message}") }, edit))
    }

    /**
     * Every song that could be tried was: all are here, or some failed and are tried again later or given up.
     * [came] is whether any was downloaded in this round.
     */
    private suspend fun ended(came: Boolean) {
        val left = _list.value.waiting.size
        if (left == 0) {
            val done = _list.value.done
            AppLog.i("Downloads", "Downloads done: ${done.size} songs, ${done.sumOf { it.bytes } / 1_048_576} MB", event = "download.batch_done",
                fields = mapOf("songs" to done.size, "bytes" to done.sumOf { it.bytes }))
            _progress.value = Progress(note = null)
        } else if (DownloadRetry.next(_list.value) != null) {
            tryLater(DownloadRetry.note(DownloadTrouble.SONG))
        } else {
            AppLog.i("Downloads", "$left songs given up after ${DownloadRetry.MAX_TRIES} tries each")
            stopped(DownloadRetry.GIVEN_UP)
        }
        if (came || left == 0) extras?.catchUp("downloaded")
    }

    /** Whether downloads may use the network that's there now ([AppSettings.downloadWifiOnly]). */
    fun mayFetch(): Boolean = !settings().downloadWifiOnly || (Streaming.isUnmetered(context) && !Streaming.vpnOn(context))

    private fun ask(song: Song, kbps: Int): Call {
        // The original file, or an Opus conversion by the server when that's the chosen download quality (a file
        // that is Opus already is kept as it is, issue #1204).
        val url = if (kbps > 0 && !Streaming.keepsOriginal(subsonic.kind, song.suffix)) Streaming.rewrite(android.net.Uri.parse(subsonic.streamUrl(song.id)), kbps).toString() else subsonic.streamUrl(song.id)
        return http.newCall(Request.Builder().url(url).build())
    }

    /** Saves one song: the original file, or Opus when kbps > 0. Returns its size, or null when the server doesn't have it (any more). */
    private suspend fun download(song: Song, kbps: Int, call: Call, answered: () -> Unit): Long? {
        val target = File(dir, OfflinePlan.fileName(song.id))
        val part = File(dir, OfflinePlan.fileName(song.id) + PART)
        val began = SystemClock.elapsedRealtime()
        val key = Transfers.song(song.id)
        transfers.begin(key)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    AppLog.w("Downloads", "Song ${song.id}: HTTP ${response.code}", event = "download.failed", fields = mapOf("song_id" to song.id, "status" to response.code))
                    if (DownloadRetry.gone(response.code)) return null
                    throw DownloadFailure(DownloadRetry.troubleOf(response.code), "HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("No data")
                val type = body.contentType()?.toString().orEmpty()
                // Navidrome answers some errors with a JSON or XML message instead of the file, and a sign-in page (a
                // hotel's Wi-Fi, a proxy) is a web page: never saved as the song.
                if (DownloadRetry.notAudio(type)) {
                    AppLog.w("Downloads", "Song ${song.id}: got $type instead of audio")
                    val said = receiving { response.peekBody(4096).string() }
                    if (DownloadRetry.gone(type, said)) return null
                    throw DownloadFailure(DownloadRetry.troubleOf(type, said), "$type instead of audio")
                }
                val total = body.contentLength()
                // Known not to fit: nothing is fetched only to be thrown away, try after try.
                if (dir.usableSpace in 1 until total) throw DownloadFailure(DownloadTrouble.PHONE, "$total bytes don't fit on the phone")
                show(song.id, 0L, total.coerceAtLeast(0))
                answered()
                var written = 0L
                var lastShown = -SHOW_EVERY_MS
                saving { part.outputStream() }.use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = receiving { input.read(buffer) }
                            if (n < 0) break
                            saving { out.write(buffer, 0, n) }
                            written += n
                            transfers.got(key, n)
                            val at = SystemClock.elapsedRealtime()
                            if (at - lastShown >= SHOW_EVERY_MS) {
                                lastShown = at
                                show(song.id, written, total.coerceAtLeast(0))
                            }
                        }
                    }
                }
                if (!OfflinePlan.complete(written, total, converted = kbps > 0)) throw DownloadFailure(DownloadTrouble.SONG, "Got $written of $total bytes")
                coroutineContext.ensureActive()
                if (!part.renameTo(target)) throw DownloadFailure(DownloadTrouble.PHONE, "Couldn't save the file")
                AppLog.d("Downloads", "Song ${song.id}: ${Transfers.described(written, SystemClock.elapsedRealtime() - began)}" + if (kbps > 0) " (Opus $kbps)" else "")
                return written
            }
        } finally {
            transfers.ended(key)
            part.delete()
        }
    }

    private fun show(id: String, bytes: Long, total: Long) = _progress.update { p ->
        p.copy(coming = p.coming.map { if (it.song.id == id) it.copy(bytes = bytes, total = total) else it })
    }

    private fun stopped(note: String) {
        _progress.value = Progress(note = note)
    }

    /** Runs [write], a step of saving a song: its failure is the phone's, not the server's. */
    private inline fun <T> saving(write: () -> T): T = blaming(DownloadTrouble.PHONE, write)

    /** Runs [read], a step of a song on its way: the server did answer, so its failure is this song's. */
    private inline fun <T> receiving(read: () -> T): T = blaming(DownloadTrouble.SONG, read)

    private inline fun <T> blaming(trouble: DownloadTrouble, step: () -> T): T = try {
        step()
    } catch (e: IOException) {
        throw DownloadFailure(trouble, e.message ?: e.javaClass.simpleName, e)
    }

    private fun publish(list: DownloadList) {
        _list.value = list
        songs = list.done.associate { it.song.id to it.song }
        _ids.value = Ids(list.done.mapTo(HashSet()) { it.song.id }, list.waiting.mapTo(HashSet()) { it.id }, list.items.mapTo(HashSet()) { it.key })
        _shelf.value = OfflinePlan.shelf(list)
    }

    /**
     * The list as it was kept is read. Last of what's set here: it runs beside the constructor, and songs left from last
     * time may already be coming before the constructor is done, which needs everything above it.
     */
    private val loaded = scope.launch {
        publish(json.read())
        // Songs whose file is gone (a restored backup, or storage cleared) are downloaded again.
        val missing = _list.value.done.filter { fileFor(it.song.id) == null }
        if (missing.isNotEmpty()) {
            AppLog.i("Downloads", "${missing.size} downloaded songs aren't on the phone any more; downloading them again")
            val ids = missing.mapTo(HashSet()) { it.song.id }
            publish(json.update { l -> l.copy(done = l.done.filterNot { it.song.id in ids }, waiting = l.waiting + missing.map { it.song }) })
        }
        if (_list.value.waiting.isNotEmpty()) start("left from last time")
        if (settings().navidromeReady && _list.value.items.isNotEmpty()) refresh()
    }

    private companion object {
        const val PART = ".part"
        /** Songs downloaded side by side. */
        const val AT_ONCE = 3
        const val SHOW_EVERY_MS = 250L
        const val SERVER_BACK_REST_MS = 60_000L
    }
}

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext as SiansaApp).graph.downloads.runShared("time to try again")
        return Result.success()
    }
}
