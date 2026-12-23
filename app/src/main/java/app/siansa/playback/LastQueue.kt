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

/** Which songs of a queue are saved: their [places] in it, in order, and [index], the one playing's place among them. */
internal data class SavedPlaces(val places: List<Int>, val index: Int)

/**
 * Which of a queue of [count] songs to save, told by their ids alone ([idAt]), so only the ones that are kept need to be
 * read in full (issue #1804): the queue's own songs only (a radio station or another app's media has no address on the
 * server), at most [max] of them around the one playing. It looks no further from the one playing than it needs to.
 * Null when there's nothing to resume (no songs, or the one playing isn't one of Siansa's own).
 */
internal fun savedPlacesOf(count: Int, index: Int, max: Int = SAVED_QUEUE_MAX, idAt: (Int) -> String): SavedPlaces? {
    if (index !in 0 until count || OutsideMedia.isOutside(idAt(index))) return null
    val own = { at: Int -> !OutsideMedia.isOutside(idAt(at)) }
    // Counted by place, not by song: the same song can be in the queue twice.
    val after = (index until count).asSequence().filter(own).take(max).toList()
    // Half before the one playing, more when fewer than half come after it.
    val before = (index - 1 downTo 0).asSequence().filter(own).take(maxOf(max / 2, max - after.size)).toList().asReversed()
    return SavedPlaces(before + after.take(max - before.size), before.size)
}

/**
 * Keeps the last queue, so "play" from headphones, a car or Android's resume card starts it again even after
 * Android has closed Siansa in the background ([app.siansa.car.CarSessionCallback.onPlaybackResumption]).
 * Kept for each Siansa user.
 */
class LastQueue(private val context: Context) {
    private fun prefs() = context.getSharedPreferences(Users.scoped("last_queue"), Context.MODE_PRIVATE)

    /**
     * The songs last written, so saving only where the music is (every few seconds while it plays) stays cheap. Read and
     * set only by the writes themselves, one after another on [QuietWrites]' thread.
     */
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

    /** Saves [queue], all of it off the main thread; its songs only when they changed since the last save. */
    fun save(queue: SavedQueue) {
        // Whose queue it is, settled now: the user could change before it's written.
        val file = Users.scoped("last_queue")
        // A failed write forgets what was written, so the next save writes the songs again and they never pair with
        // another queue's place.
        QuietWrites.save(prefs(), onFailed = { written = null }) {
            if (written?.let { (f, songs) -> f != file || songs != queue.songs } != false) {
                putString(SONGS, AppJson.encodeToString(ListSerializer(Song.serializer()), queue.songs))
                written = file to queue.songs
            }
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
