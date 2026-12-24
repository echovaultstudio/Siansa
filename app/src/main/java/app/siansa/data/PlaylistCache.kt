package app.siansa.data

import android.content.Context
import app.siansa.data.db.PlaylistSongEntity
import app.siansa.log.AppLog
import app.siansa.net.MusicSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File

/** When a song was liked, added and last played, as ISO dates: how a kept song the library doesn't have has them. */
@Serializable
data class SongDates(val starred: String? = null, val created: String? = null, val played: String? = null) {
    fun facts() = SongFacts(likedAt = isoMillis(starred) ?: 0, addedAt = isoMillis(created) ?: 0, playedAt = isoMillis(played) ?: 0)

    companion object {
        private fun iso(at: Long): String? = at.takeIf { it > 0 }?.let { java.time.Instant.ofEpochMilli(it).toString() }

        fun of(facts: SongFacts) = SongDates(iso(facts.likedAt), iso(facts.addedAt), iso(facts.playedAt))
    }
}

/**
 * A playlist's songs as the file `playlist-songs.json` had them until version 10 of the library's database: every playlist
 * in one file with each of its songs in full, written again whenever one changed.
 */
@Serializable
data class CachedPlaylist(
    val id: String,
    val name: String,
    val changed: String? = null,
    val owner: String? = null,
    val coverArt: String? = null,
    val comment: String? = null,
    val readonly: Boolean? = null,
    val songs: List<Song> = emptyList(),
    /** The songs' dates, so a playlist from the phone still sorts by date added or last played (issue #257). */
    val dates: Map<String, SongDates> = emptyMap(),
) {
    fun toDetail(): PlaylistDetail {
        dates.forEach { (id, d) -> if (SongFactsCache[id] == null) SongFactsCache.kept(id, d.facts()) }
        return PlaylistDetail(Playlist(id, name, songs.size, songs.sumOf { it.durationSec }, coverArt, owner, comment, changed, readonly), songs)
    }
}

/** A song of a playlist that the library doesn't have, with its dates (issue #257). */
@Serializable
private class OutsideSong(val song: Song, val dates: SongDates? = null)

/**
 * Still right: Navidrome's list of playlists (synced with the library) says the playlist hasn't changed since
 * its songs were kept, and has as many songs. Without a date to compare, it's asked for again.
 */
fun isFresh(kept: PlaylistDetail, listed: Playlist?): Boolean =
    listed != null && kept.playlist.changed != null && kept.playlist.changed == listed.changed && kept.songs.size == listed.songCount

/**
 * Every Navidrome playlist's songs kept on the phone (issue #251), so opening or playing one needs no request
 * while Navidrome's playlist list says it hasn't changed. Changes made in Siansa still go to Navidrome first
 * ([PlaylistEditor]); then the kept copy is read again. Phone playlists ([LocalPlaylists]) don't need this.
 *
 * They're kept with the library: the playlist itself ([AnswerKind.PLAYLIST]) and which song is where, the songs being the
 * library's own.
 */
class PlaylistCache(context: Context, private val source: MusicSource, private val library: LibraryRepository, private val answers: KeptAnswers) {
    private val oldFile = File(context.filesDir, Users.scoped(OLD_FILE))
    private val moving = Mutex()

    /** The kept copy, whatever its age (to show at once, or when Navidrome can't be reached). */
    suspend fun kept(id: String): PlaylistDetail? {
        moveOldFile()
        val playlist = answers.read(AnswerKind.PLAYLIST, id, Playlist.serializer())?.value ?: return null
        val rows = library.playlistSongs(id)
        val here = library.anySongs(rows.map { it.songId })
        // A song the library no longer has is gone from the server as well: the count then says to ask again.
        return PlaylistDetail(playlist, rows.mapNotNull { row -> here[row.songId] ?: row.outside?.let(::outside) })
    }

    private fun outside(json: String): Song? = runCatching { CacheJson.decodeFromString(OutsideSong.serializer(), json) }.getOrNull()?.let {
        if (SongFactsCache[it.song.id] == null) it.dates?.let { d -> SongFactsCache.kept(it.song.id, d.facts()) }
        it.song
    }

    private suspend fun keep(detail: PlaylistDetail) {
        val here = library.anySongs(detail.songs.map { it.id })
        library.putPlaylist(
            KeptAnswers.entity(AnswerKind.PLAYLIST, detail.playlist.id, detail.playlist, Playlist.serializer(), System.currentTimeMillis()),
            detail.songs.mapIndexed { place, song ->
                val outside = if (song.id in here) null else CacheJson.encodeToString(OutsideSong.serializer(), OutsideSong(song, SongFactsCache[song.id]?.let(SongDates::of)))
                PlaylistSongEntity(detail.playlist.id, place, song.id, outside)
            },
        )
    }

    /**
     * The playlist's songs: the kept copy when Navidrome's playlist list says it's unchanged, otherwise asked
     * for and kept. When Navidrome can't be reached, the kept copy, however old.
     */
    suspend fun get(id: String, force: Boolean = false): PlaylistDetail {
        val kept = kept(id)
        val listed = runCatching { library.playlists().firstOrNull { it.id == id } }.getOrNull()
        if (!force && kept != null && isFresh(kept, listed)) {
            AppLog.d("Playlist", "Playlist $id from the phone: ${kept.songs.size} songs, unchanged since ${kept.playlist.changed}")
            return kept
        }
        return try {
            refresh(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (kept == null) throw e
            AppLog.w("Playlist", "Playlist $id: Navidrome not reached (${e.message}); using the ${kept.songs.size} songs kept on the phone")
            kept
        }
    }

    /** Asks Navidrome for the playlist and keeps it; after a change made in Siansa, or when it changed on Navidrome. */
    suspend fun refresh(id: String): PlaylistDetail {
        val fresh = source.playlist(id)
        keep(fresh)
        AppLog.i("Playlist", "Playlist $id read from Navidrome and kept on the phone: ${fresh.songs.size} songs")
        return fresh
    }

    /** Forgets a playlist taken out of Siansa. */
    suspend fun forget(id: String) {
        moveOldFile()
        library.deletePlaylist(id)
    }

    /** The playlists the old file has go into the library once, so none has to be asked for again. */
    private suspend fun moveOldFile() {
        if (!oldFile.exists()) return
        moving.withLock {
            if (!oldFile.exists()) return
            val old = runCatching { AppJson.decodeFromString(MapSerializer(String.serializer(), CachedPlaylist.serializer()), oldFile.readText()) }
                .onFailure { AppLog.w("Playlist", "The playlists kept before couldn't be read: ${it.message}") }.getOrDefault(emptyMap())
            old.values.forEach { if (library.answer(AnswerKind.PLAYLIST.key, it.id) == null) keep(it.toDetail()) }
            oldFile.delete()
            AppLog.i("Playlist", "${old.size} kept playlists moved into the library")
        }
    }

    companion object {
        const val OLD_FILE = "playlist-songs.json"
    }
}
