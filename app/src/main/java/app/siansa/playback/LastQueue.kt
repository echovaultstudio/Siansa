package app.siansa.playback

import android.content.Context
import app.siansa.data.AppJson
import app.siansa.data.OutsideMedia
import app.siansa.data.QuietWrites
import app.siansa.data.Song
import app.siansa.data.Users
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

/** The queue as it was last played: its songs, the one playing, and how far into it (issue #1752). */
@Serializable
data class SavedQueue(val songs: List<Song>, val index: Int, val positionMs: Long)

/** At most this many songs are kept, around the one playing, so a huge queue doesn't make every save slow. */
internal const val SAVED_QUEUE_MAX = 500

/**
 * What to save of a queue: its own songs only (a radio station or another app's media has no address on the
 * server), at most [max] of them around the one playing. Null when there's nothing to resume (no songs, or the one
 * playing isn't one of Siansa's own).
 */
internal fun savedQueueOf(songs: List<Song>, index: Int, positionMs: Long, max: Int = SAVED_QUEUE_MAX): SavedQueue? {
    val current = songs.getOrNull(index) ?: return null
    if (OutsideMedia.isOutside(current.id)) return null
    val own = songs.filterNot { OutsideMedia.isOutside(it.id) }
    // Counted by place, not by song: the same song can be in the queue twice.
    val at = songs.subList(0, index).count { !OutsideMedia.isOutside(it.id) }
    val from = (at - max / 2).coerceIn(0, (own.size - max).coerceAtLeast(0))
    val kept = own.subList(from, minOf(own.size, from + max))
    return SavedQueue(kept, at - from, positionMs.coerceAtLeast(0))
}

/**
 * Keeps the last queue, so "play" from headphones, a car or Android's resume card starts it again even after
 * Android has closed Siansa in the background ([app.siansa.car.CarSessionCallback.onPlaybackResumption]).
 * Kept for each Siansa user.
 */
class LastQueue(private val context: Context) {
    private fun prefs() = context.getSharedPreferences(Users.scoped("last_queue"), Context.MODE_PRIVATE)

    /** The songs last written, so saving only where the music is (every few seconds while it plays) stays cheap. */
    @Volatile private var written: Pair<String, List<Song>>? = null

    /** The queue last saved, or null. */
    fun load(): SavedQueue? {
        val prefs = prefs()
        val songs = prefs.getString(SONGS, null)?.let { text ->
            runCatching { AppJson.decodeFromString(ListSerializer(Song.serializer()), text) }.getOrNull()
        } ?: return null
        val queue = SavedQueue(songs, prefs.getInt(INDEX, -1), prefs.getLong(POSITION, 0))
        return queue.takeIf { it.songs.isNotEmpty() && it.index in it.songs.indices }
    }

    /** Saves [queue] off the main thread; its songs only when they changed since the last save. */
    fun save(queue: SavedQueue) {
        val file = Users.scoped("last_queue")
        val changed = written?.let { (f, songs) -> f != file || songs != queue.songs } ?: true
        val text = if (changed) AppJson.encodeToString(ListSerializer(Song.serializer()), queue.songs) else null
        val mine = file to queue.songs
        if (changed) written = mine
        // A failed write forgets what was written, so the next save writes the songs again and they never pair with
        // another queue's place.
        QuietWrites.save(prefs(), onFailed = { if (written === mine) written = null }) {
            if (text != null) putString(SONGS, text)
            putInt(INDEX, queue.index)
            putLong(POSITION, queue.positionMs)
        }
    }

    private companion object {
        const val SONGS = "songs"
        const val INDEX = "index"
        const val POSITION = "position"
    }
}
