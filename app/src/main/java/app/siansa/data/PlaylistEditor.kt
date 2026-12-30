package app.siansa.data

import app.siansa.log.AppLog
import app.siansa.net.NavidromeNativeApi
import app.siansa.net.MusicSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Making and changing your playlists. Most live on Navidrome: every change goes straight to the server,
 * and nothing is changed on the phone when that fails, so the two never disagree. Removing one only takes
 * it out of Siansa ([removed]); Siansa never deletes a playlist on Navidrome. Phone-only playlists
 * ([LocalPlaylists]) change on the phone and work offline.
 */
class PlaylistEditor(
    private val source: MusicSource,
    private val native: NavidromeNativeApi,
    private val library: LibraryRepository,
    private val local: LocalPlaylists,
    val removed: RemovedPlaylists,
    private val isOffline: () -> Boolean,
    /** Called when a phone playlist moved to Navidrome as the new playlist, to keep its downloads. */
    private val moved: suspend (localId: String, made: Playlist) -> Unit = { _, _ -> },
    /** A Navidrome playlist changed from Siansa: the phone's copy of its songs is read again (issue #251). */
    private val changed: suspend (playlistId: String) -> Unit = {},
    /** A Navidrome playlist was taken out of Siansa: its kept songs are let go. */
    private val forgotten: suspend (playlistId: String) -> Unit = {},
) {
    /** The new playlist, or null when Navidrome didn't send it back (it was still made). */
    suspend fun create(name: String, songs: List<Song> = emptyList(), onPhone: Boolean = false): Result<Playlist?> =
        if (onPhone) {
            onThePhone("Creating a phone playlist") {
                local.create(name.trim(), songs).also { AppLog.i("Playlist", "Made phone playlist ${it.id} with ${songs.size} songs") }.toPlaylist()
            }
        } else {
            onTheServer("Creating a playlist") {
                val made = source.createPlaylist(name.trim(), songs.map { it.id })
                AppLog.i("Playlist", "Made playlist ${made?.id} with ${songs.size} songs")
                made
            }
        }

    suspend fun add(playlistId: String, songs: List<Song>): Result<Unit> =
        edit(playlistId, "Adding to a playlist", { local.add(playlistId, songs) }) {
            source.addToPlaylist(playlistId, songs.map { it.id })
        }.also { if (it.isSuccess) AppLog.i("Playlist", "Added ${songs.size} songs to playlist $playlistId") }

    suspend fun rename(playlistId: String, name: String): Result<Unit> =
        edit(playlistId, "Renaming a playlist", { local.rename(playlistId, name.trim()) }) {
            source.renamePlaylist(playlistId, name.trim())
        }.also { if (it.isSuccess) AppLog.i("Playlist", "Renamed playlist $playlistId") }

    /**
     * Removes [song], shown at [shownAt] (from 0, in the playlist's order). Servers remove by place, and the page may
     * show an older list than the server has, so the playlist is read first and the song looked up in it ([placeOf]).
     * Fails with [NotInPlaylist], removing nothing, when the song isn't there any more.
     */
    suspend fun remove(playlistId: String, song: Song, shownAt: Int): Result<Unit> = remove(playlistId, listOf(song to shownAt)).map { }

    /**
     * Removes [songs], each with where it's shown, at once; how many went. Those that aren't in the playlist any more are
     * left out. [page]: the whole playlist as the page shows it, to tell a song's copies apart ([placesOf]).
     */
    suspend fun remove(playlistId: String, songs: List<Pair<Song, Int>>, page: List<Song> = emptyList()): Result<Int> {
        var gone = 0
        val shown = songs.map { (song, at) -> song.id to at }
        return edit(playlistId, "Removing from a playlist", {
            val places = placesOf(local.get(playlistId)?.songs.orEmpty(), shown, page).ifEmpty { throw NotInPlaylist() }
            local.remove(playlistId, places)
            gone = places.size
        }) {
            val places = placesOf(source.playlist(playlistId).songs, shown, page).ifEmpty { throw NotInPlaylist() }
            if (places != shown.map { it.second }.sorted()) AppLog.i("Playlist", "Songs are at $places in playlist $playlistId, shown at ${shown.map { it.second }}")
            source.removeFromPlaylist(playlistId, places)
            gone = places.size
        }.map { gone }.also { if (it.isSuccess) AppLog.i("Playlist", "Removed $gone of ${songs.size} songs from playlist $playlistId: ${shown.joinToString { s -> s.first }}") }
    }

    /**
     * Takes a playlist out of Siansa. A Navidrome playlist stays on the server, and [restore] brings it
     * back; a phone playlist is gone for good.
     */
    suspend fun removeFromApp(playlistId: String) {
        if (LocalPlaylists.isLocal(playlistId)) {
            local.delete(playlistId)
            AppLog.i("Playlist", "Deleted phone playlist $playlistId")
        } else {
            removed.remove(playlistId)
            runCatching { forgotten(playlistId) }
            AppLog.i("Playlist", "Removed playlist $playlistId from Siansa (kept on Navidrome)")
        }
        library.bump()
    }

    /** Brings a removed Navidrome playlist back into Siansa. */
    fun restore(playlistId: String) {
        removed.restore(playlistId)
        AppLog.i("Playlist", "Imported playlist $playlistId again")
        library.bump()
    }

    suspend fun setPicture(playlistId: String, bytes: ByteArray, mime: String): Result<Unit> =
        edit(playlistId, "Setting a playlist picture", { local.setPicture(playlistId, bytes, NavidromeNativeApi.extensionOf(mime)) }) {
            native.uploadPlaylistImage(playlistId, bytes, mime)
        }.also { if (it.isSuccess) AppLog.i("Playlist", "New picture for playlist $playlistId (${bytes.size / 1024} KB)") }

    suspend fun removePicture(playlistId: String): Result<Unit> =
        edit(playlistId, "Removing a playlist picture", { local.removePicture(playlistId) }) {
            native.removePlaylistImage(playlistId)
        }.also { if (it.isSuccess) AppLog.i("Playlist", "Removed the picture of playlist $playlistId") }

    /**
     * Moves a phone-only playlist to Navidrome: made there with the same songs (and picture, when the
     * server takes pictures), then taken off the phone. The new playlist, when Navidrome sends it back.
     */
    suspend fun moveToServer(playlistId: String): Result<Playlist?> {
        val playlist = local.get(playlistId) ?: return Result.failure(IllegalStateException("That playlist isn't on this phone any more"))
        return onTheServer("Moving a playlist to your server") {
            val made = source.createPlaylist(playlist.name, playlist.songs.map { it.id })
            val picture = playlist.picture?.let { java.io.File(it) }?.takeIf { it.exists() }
            if (made != null && picture != null) {
                // The playlist is safe on the server by now; a server without pictures only loses the picture.
                runCatching { native.uploadPlaylistImage(made.id, withContext(Dispatchers.IO) { picture.readBytes() }, mimeOf(picture.name)) }
                    .onFailure { AppLog.w("Playlist", "Picture not moved: ${it.message}") }
            }
            if (made != null) runCatching { moved(playlistId, made) }.onFailure { AppLog.w("Playlist", "Downloads not moved: ${it.message}") }
            local.delete(playlistId)
            AppLog.i("Playlist", "Moved phone playlist $playlistId to Navidrome as ${made?.id}")
            made
        }
    }

    private suspend fun edit(playlistId: String, what: String, onPhone: suspend () -> Unit, onServer: suspend () -> Unit): Result<Unit> =
        if (LocalPlaylists.isLocal(playlistId)) {
            onThePhone(what) { onPhone() }
        } else {
            // Sent to Navidrome first; only then is the phone's copy read again, so the two never disagree.
            onTheServer(what) { onServer() }.also { result ->
                if (result.isSuccess) {
                    runCatching { changed(playlistId) }.onFailure { AppLog.w("Playlist", "Kept songs of $playlistId not refreshed: ${it.message}") }
                }
            }
        }

    private suspend fun <T> onThePhone(what: String, block: suspend () -> T): Result<T> {
        val result = attempt(what, block)
        library.bump()
        return result
    }

    private suspend fun <T> onTheServer(what: String, block: suspend () -> T): Result<T> {
        if (isOffline()) return Result.failure(IllegalStateException(OFFLINE))
        val result = attempt(what, block)
        if (result.isFailure) return result
        // The phone's copy of the list, for Your Library and offline; a failure here only waits for the next sync.
        runCatching { library.updatePlaylists(source.playlists()) }
            .onFailure { AppLog.w("Playlist", "Playlist list not refreshed: ${it.message}") }
        library.bump()
        return result
    }

    private suspend fun <T> attempt(what: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w("Playlist", "$what failed: ${e.message}")
        Result.failure(e)
    }

    /** The song to remove isn't in the playlist any more: what the page shows is out of date. */
    class NotInPlaylist : IllegalStateException("That song isn't in this playlist any more")

    companion object {
        /** Where [songId] is in [songs]; the one nearest to [shownAt] when it's there more than once, null when it isn't. */
        fun placeOf(songs: List<Song>, songId: String, shownAt: Int): Int? =
            songs.indices.filter { songs[it].id == songId }.minByOrNull { abs(it - shownAt) }

        /**
         * [placeOf] for several songs (id and where it's shown), in the playlist's order: each copy is taken once. When
         * [songs] has as many copies of a song as the [page] it's shown on, its second there is the second here, and so
         * on, however far the songs around them moved.
         */
        fun placesOf(songs: List<Song>, shown: List<Pair<String, Int>>, page: List<Song> = emptyList()): List<Int> {
            val free = songs.indices.groupByTo(HashMap()) { songs[it].id }
            val here = free.mapValues { it.value.toList() }
            val there = page.indices.groupBy { page[it].id }
            return shown.sortedBy { it.second }.mapNotNull { (id, at) ->
                val copies = free[id] ?: return@mapNotNull null
                val nth = there[id]?.takeIf { it.size == here.getValue(id).size }?.indexOf(at) ?: -1
                if (nth >= 0) return@mapNotNull here.getValue(id)[nth].takeIf { copies.remove(it) }
                copies.minByOrNull { abs(it - at) }?.also { copies.remove(it) }
            }.sorted()
        }

        const val OFFLINE = "You're offline. This playlist is on your server, so try again when you're connected."

        /** Longest name the app sends; Navidrome takes more, but it wouldn't fit anywhere. */
        const val MAX_NAME = 100

        /**
         * Whether songs of [songOwners] (each song's user) can go into a playlist of [playlistOwner] (null: a playlist
         * on this phone, which takes anyone's). A server playlist only takes its own user's songs: another user's
         * may be in a library that login can't reach.
         */
        fun takes(playlistOwner: Int?, songOwners: Set<Int>): Boolean = playlistOwner == null || songOwners.all { it == playlistOwner }

        /** Whether you can change this playlist: Navidrome says so, or (older servers) it's yours. */
        fun canEdit(playlist: Playlist, user: String): Boolean =
            playlist.readonly?.not() ?: (playlist.owner.isNullOrBlank() || playlist.owner.equals(user, ignoreCase = true))

        /** The name to save, or null when it can't be used. */
        fun cleanName(input: String): String? = input.trim().take(MAX_NAME).takeIf { it.isNotEmpty() }

        fun mimeOf(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            else -> "image/jpeg"
        }
    }
}
