package app.siansa.playback

import app.siansa.data.cover
import android.net.Uri
import app.siansa.BuildConfig
import app.siansa.car.CarCoverProvider
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.ReplayGainMode
import app.siansa.data.Song
import app.siansa.net.MusicSource
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.pow

/** Songs currently queued, by id, so the player and the screens share the full song details. */
object SongRegistry {
    private val songs = ConcurrentHashMap<String, Song>()
    fun register(list: List<Song>) {
        // The library keeps no file types: a song registered from it keeps the type known from the server (issue #114).
        list.forEach { s -> songs[s.id] = if (s.suffix == null) songs[s.id]?.suffix?.let { s.copy(suffix = it) } ?: s else s }
        CastFormats.record(list)
    }
    fun get(id: String): Song? = songs[id]
}

private const val SONG_EXTRA = "siansa.song"
private const val QUEUED_EXTRA = "siansa.queued"
private const val AUTO_EXTRA = "siansa.auto"

/**
 * [queued] marks a song added with "Add to queue", so the next one added goes after it (see [queueInsertIndex]).
 * [auto] marks a song AudioMuse added by itself (keep playing, a song radio), shown in the queue (issue #337).
 */
fun Song.toMediaItem(api: MusicSource, queued: Boolean = false, auto: Boolean = false): MediaItem {
    // Only the player reads this address: Media3 leaves it out of what other apps get of the queue. It carries the
    // server's login, so it's put nowhere else on the item (not as the request's address, which the media session
    // shows to every app that asks).
    val uri = Uri.parse(api.streamUrl(id))
    // The whole song travels with the item, so its details survive the trip through the media session.
    val extras = Bundle().apply {
        putString(SONG_EXTRA, AppJson.encodeToString(Song.serializer(), this@toMediaItem))
        if (queued) putBoolean(QUEUED_EXTRA, true)
        if (auto) putBoolean(AUTO_EXTRA, true)
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setGenre(genre)
        .setArtworkUri(cover?.let(::coverForOthers))
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setExtras(extras)
        .build()
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(uri)
        .setMediaMetadata(metadata)
        .build()
}

/**
 * The address of cover [coverId] on a queued song or book, which the media session shows to other apps (the lock
 * screen, a car, a watch, anything that asks): Siansa's own ([CarCoverProvider]), never the server's, which carries
 * the login. The player's own notification loads it through [CoverBitmapLoader].
 */
fun coverForOthers(coverId: String): Uri = CarCoverProvider.uriFor(BuildConfig.APPLICATION_ID, coverId)

/**
 * The address [item] plays from. Only Siansa itself ([own]) may give one. An item from any other app is played by its
 * id alone, from the user's server ([streamUrl]), so no other app can make the player open an address of its choosing.
 */
fun playAddress(item: MediaItem, own: Boolean, streamUrl: (String) -> String): Uri =
    item.localConfiguration?.uri?.takeIf { own } ?: Uri.parse(streamUrl(item.mediaId))

fun MediaItem.toSong(): Song {
    SongRegistry.get(mediaId)?.let { return it }
    val json = mediaMetadata.extras?.getString(SONG_EXTRA)
    json?.let { text -> runCatching { AppJson.decodeFromString(Song.serializer(), text) }.getOrNull() }?.let {
        SongRegistry.register(listOf(it))
        return it
    }
    return Song(
        id = mediaId,
        title = mediaMetadata.title?.toString() ?: "",
        artist = mediaMetadata.artist?.toString() ?: "",
        album = mediaMetadata.albumTitle?.toString() ?: "",
    )
}

/**
 * ReplayGain as a player volume. Volume can only lower the level, so positive gains are capped at
 * full volume; the peak value keeps louder-than-0 dB results from clipping.
 */
fun replayGainVolume(song: Song?, settings: AppSettings): Float {
    if (song == null || settings.replayGain == ReplayGainMode.OFF) return 1f
    val album = settings.replayGain == ReplayGainMode.ALBUM
    val gain = if (album) song.albumGain ?: song.trackGain else song.trackGain ?: song.albumGain
    val peak = if (album) song.albumPeak ?: song.trackPeak else song.trackPeak ?: song.albumPeak
    // ReplayGain tags bring a song to their reference, −18 LUFS; the loudness target moves that (issue #667): at
    // −14 every tagged song gets 4 dB more. Still never louder than the file, nor past its peak.
    val shift = if (gain != null) replayGainShiftDb(settings.loudnessTarget) else 0f
    var volume = 10f.pow(((gain ?: 0f) + shift) / 20f)
    if (peak != null && peak > 0f) volume = min(volume, 1f / peak)
    return volume.coerceIn(0f, 1f)
}

/** The loudness ReplayGain tags level songs to: ReplayGain 2.0's reference (−18 LUFS). */
const val REPLAYGAIN_REFERENCE_LUFS = -18

/** How much a ReplayGain gain moves for the loudness [targetLufs] (issue #667): 0 at −18, +4 dB at −14. */
fun replayGainShiftDb(targetLufs: Int): Float = (targetLufs - REPLAYGAIN_REFERENCE_LUFS).toFloat()

/** Whether this queue item was added by keep playing or a song radio rather than chosen (issue #337). */
fun MediaItem.isAuto(): Boolean = mediaMetadata.extras?.getBoolean(AUTO_EXTRA, false) == true

/** Whether this queue item was added with "Add to queue". */
fun MediaItem.isQueued(): Boolean = mediaMetadata.extras?.getBoolean(QUEUED_EXTRA, false) == true

/**
 * Where "Add to queue" puts a song: right after the song playing and after the songs you
 * queued before it (in the order you added them), ahead of the rest of the album or playlist.
 * [isQueued] tells for a queue position whether that song was added with "Add to queue".
 */
fun queueInsertIndex(currentIndex: Int, count: Int, isQueued: (Int) -> Boolean): Int {
    if (count <= 0) return 0
    var at = (currentIndex + 1).coerceIn(0, count)
    while (at < count && isQueued(at)) at++
    return at
}

/**
 * What "Remove songs up to here" on a queue row at [index] takes out: every song before it, so that song
 * becomes the first in the queue. Empty when there's nothing before it or the index isn't in the queue.
 */
fun queueRemoveUpTo(index: Int, count: Int): IntRange =
    if (index <= 0 || index >= count) IntRange.EMPTY else 0 until index

/**
 * Where a queued song at [index] goes to play next, with the song at [current] playing: straight after it. Null when
 * there's nothing to move: it's the song playing, it's already next, or the index isn't in the queue of [count].
 * A song from before the one playing lands at [current], as the songs after it move up one when it's taken out.
 */
fun queuePlayNextIndex(index: Int, current: Int, count: Int): Int? = when {
    index !in 0 until count || current !in 0 until count -> null
    index == current || index == current + 1 -> null
    index < current -> current
    else -> current + 1
}

/** The songs at [indices] of a queue of [count] as ranges to take out, the last first, so the places before stay right. */
fun queueRemoveRanges(indices: List<Int>, count: Int): List<IntRange> {
    val ranges = ArrayList<IntRange>()
    for (i in indices.filter { it in 0 until count }.distinct().sortedDescending()) {
        val last = ranges.lastOrNull()
        if (last != null && last.first == i + 1) ranges[ranges.lastIndex] = i..last.last else ranges += i..i
    }
    return ranges
}

/** [count] songs of the queue from place [from] on, moved together so that the first of them is at [to]. */
data class QueueMove(val from: Int, val count: Int, val to: Int)

/**
 * The moves, one after the other, that put the songs at [indices] straight after the one at [current], in their order.
 * The song playing stays where it is, songs in their place already aren't moved, and neighbours move together: the
 * player tells everyone of each move.
 */
fun queuePlayNextMoves(indices: List<Int>, current: Int, count: Int): List<QueueMove> {
    if (current !in 0 until count) return emptyList()
    val ticked = indices.filter { it in 0 until count && it != current }.distinct().sorted()
    val before = ticked.filter { it < current }
    val moves = ArrayList<QueueMove>()
    // From before the one playing, the last run first: the places of the runs before it stay right, and each run comes
    // straight after the one playing, before the run moved there last.
    var playing = current
    for (run in queueRemoveRanges(before, count)) {
        val n = run.count()
        playing -= n
        moves += QueueMove(run.first, n, playing + 1)
    }
    // From after it, the first run first: each comes behind all that are there already, whose places don't change.
    var to = current + 1
    for (run in queueRemoveRanges(ticked - before.toSet(), count).asReversed()) {
        val n = run.count()
        if (run.first != to) moves += QueueMove(run.first, n, to)
        to += n
    }
    return moves
}
