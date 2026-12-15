package app.siansa.playback

import android.content.Context
import app.siansa.data.AppJson
import app.siansa.data.OutsideMedia
import app.siansa.data.QuietWrites
import app.siansa.data.Song
import app.siansa.data.Users
import kotlinx.serialization.Serializable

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

    /** The queue last saved, or null. */
    fun load(): SavedQueue? = prefs().getString(KEY, null)?.let { text ->
        runCatching { AppJson.decodeFromString(SavedQueue.serializer(), text) }.getOrNull()
    }?.takeIf { it.songs.isNotEmpty() && it.index in it.songs.indices }

    /** Saves [queue] off the main thread. */
    fun save(queue: SavedQueue) {
        val text = AppJson.encodeToString(SavedQueue.serializer(), queue)
        QuietWrites.save(prefs()) { putString(KEY, text) }
    }

    private companion object {
        const val KEY = "queue"
    }
}
