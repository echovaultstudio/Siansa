@file:OptIn(UnstableApi::class)

package app.siansa.playback

import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheWriter
import app.siansa.BuildConfig
import app.siansa.data.OutsideMedia
import app.siansa.data.Song
import app.siansa.log.AppLog
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.drop
import java.io.InterruptedIOException

/*
 * What the service streams and loads ahead: each song's quality, loading it again after a change, and the
 * songs cached before their turn.
 * Parts of [PlaybackService], kept in a file of their own (issue #1999): they read and change the service's own state.
 */

/** Whether the song playing or the next one goes to the receiver as a bitstream (issue #860, TV app only). */
internal fun PlaybackService.passthroughNearby(): Boolean {
    val mode = graph.settings.current.audioPassthrough
    if (!BuildConfig.TV_APP || mode == PassthroughMode.OFF) return false
    val next = exo.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET }?.let { exo.getMediaItemAt(it).mediaId }
    return listOfNotNull(exo.currentMediaItem?.mediaId, next).any { id -> Passthrough.involves(mode, id, SongRegistry.get(id)?.suffix) }
}

internal fun PlaybackService.keepsOriginal(songId: String): Boolean = Streaming.keepsOriginal(graph.source.kind, SongRegistry.get(songId)?.suffix)

internal fun PlaybackService.kbpsFor(songId: String): Int = if (OutsideMedia.isOutside(songId)) 0 else chosenKbps.getOrPut(songId) {
    // A file type the phone can't open is converted from the start (issue #354).
    SongRegistry.get(songId)?.suffix?.takeIf { Formats.mustConvert(it) }?.let { suffix ->
        val kbps = Streaming.bitrate(this, graph.settings.current).takeIf { it > 0 } ?: FALLBACK_KBPS
        AppLog.i("Stream", "Song $songId: Opus $kbps kbit/s, as the phone can't open .$suffix files")
        return@getOrPut kbps
    }
    // A Dolby or DTS file always streams untouched while passthrough is on (issue #860): Opus can't go to the receiver.
    SongRegistry.get(songId)?.suffix?.takeIf { Passthrough.keepsOriginal(graph.settings.current.audioPassthrough, it) }?.let { suffix ->
        AppLog.i("Stream", "Song $songId: original .$suffix, for audio passthrough")
        return@getOrPut 0
    }
    // A file that is Opus already plays as it is (issue #1204): it's small, and the servers don't convert it again.
    if (keepsOriginal(songId)) {
        if (Streaming.bitrate(this, graph.settings.current) > 0) AppLog.i("Stream", "Song $songId: original, it's an Opus file already")
        return@getOrPut 0
    }
    // Otherwise only what's chosen in Settings → Playback: Siansa never switches quality on its own.
    Streaming.bitrate(this, graph.settings.current).also {
        AppLog.i("Stream", "Song $songId: " + if (it > 0) "Opus $it kbit/s" else "original")
    }
}

/** Tells the app's screens what the current song streams as (Opus kbit/s, or 0 for the original file). */
internal fun PlaybackService.publishQuality() {
    val s = session ?: return
    val id = s.player.currentMediaItem?.mediaId
    val kbps = id?.let { chosenKbps[it] } ?: 0
    s.setSessionExtras(Bundle().apply {
        putString(StreamQuality.EXTRA_SONG_ID, id)
        putInt(StreamQuality.EXTRA_KBPS, kbps)
        // What a radio station is playing now, from its stream (issue #353).
        streamTitle?.takeIf { it.first == id }?.let { putString(StreamQuality.EXTRA_STREAM_TITLE, it.second) }
    })
}

/**
 * Wi-Fi or mobile quality changed in Settings. The next songs pick theirs afresh; the current one is
 * loaded again at the new quality, carrying on from where it was, when it streams at another one.
 */
internal fun PlaybackService.onQualitySettingsChanged() {
    val player = session?.player ?: return
    val item = player.currentMediaItem
    val kbps = Streaming.bitrate(this, graph.settings.current)
    val playing = item?.let { chosenKbps[it.mediaId] }
    if (item == null || playing == null || playing == kbps || player.playbackState == Player.STATE_IDLE) {
        // Nothing is streaming at another quality: just forget the choices made for the next songs.
        AppLog.i("Stream", "Quality setting changed to ${if (kbps > 0) "Opus $kbps kbit/s" else "original"}; applies from the next song that loads")
        precacheWriter?.cancel()
        precacheJob?.cancel()
        precachedFor = null
        // A stopped song starts afresh too when it's played again, so only a loaded, playing one keeps its choice.
        if (player.playbackState == Player.STATE_IDLE) chosenKbps.clear() else chosenKbps.keys.retainAll(setOfNotNull(item?.mediaId))
        return
    }
    reloadAt(kbps)
}

/**
 * Loads the current song again at [kbps] (0 = the original file) from where it was, keeping it
 * playing or paused; the next songs are chosen afresh from the settings.
 */
internal fun PlaybackService.reloadAt(kbps: Int) {
    val player = session?.player ?: return
    if (player !== phone) {
        AppLog.i("Stream", "Quality change ignored while casting; the TV gets its own stream")
        return
    }
    val item = player.currentMediaItem ?: return
    precacheWriter?.cancel()
    precacheJob?.cancel()
    precachedFor = null
    chosenKbps.clear()
    chosenKbps[item.mediaId] = kbps
    val index = player.currentMediaItemIndex
    val position = player.currentPosition
    AppLog.i("Stream", "Song ${item.mediaId}: loading again as ${if (kbps > 0) "Opus $kbps kbit/s" else "the original"} at $position ms, after a quality change in Settings")
    // The plain stream address, pointed at the chosen quality when it opens. The reload marker makes
    // the address differ from before, otherwise the player would carry on with the old stream.
    val uri = Uri.parse(Streaming.withReload(graph.source.streamUrl(item.mediaId), ++reloads))
    player.replaceMediaItem(index, item.buildUpon().setUri(uri).build())
    player.seekTo(index, position)
    publishQuality()
}

/** Whether all of [item] is in the song cache already (it was loaded ahead), so the next one may load now. */
internal fun PlaybackService.fullyCached(item: MediaItem): Boolean {
    val uri = item.localConfiguration?.uri ?: return false
    return songFullyCached(graph.songCache, songCacheKey(uri))
}

/**
 * Downloads the next song in the queue into the song cache while this one plays, so the change
 * is instant and survives a dropped connection. Only originals are cached. With the song cache on, what
 * streamed past it of this song, as the player opened it early ([streamedPast]), comes last, so the song is kept whole.
 */
internal fun PlaybackService.precacheNext(player: Player) {
    precacheWriter?.cancel()
    precacheJob?.cancel()
    precachedFor = player.currentMediaItem?.mediaId
    // How many songs to load ahead, as set for Wi-Fi or mobile data (issue #254); 0 loads none.
    val ahead = Preload.count(graph.settings.current, Streaming.isUnmetered(this))
    if (ahead <= 0) return
    precachedIds = upcomingIds(player, ahead)
    val factory = cacheFactory ?: return
    fun uriOf(item: MediaItem) = Uri.parse(Streaming.withoutReload(item.localConfiguration!!.uri.toString()))
    // Only originals are cached; downloaded songs are on the phone already.
    fun loads(item: MediaItem) =
        item.localConfiguration?.uri != null && !OutsideMedia.isOutside(item.mediaId) && kbpsFor(item.mediaId) <= 0 && graph.downloads.fileFor(item.mediaId) == null &&
            !fullyCached(item)
    val upcoming = upcomingIndices(player, ahead).map { player.getMediaItemAt(it) }
    val next = upcoming.drop(1).filter(::loads).map { it.mediaId to DataSpec(uriOf(it)) }
    val past = upcoming.take(1).filter { songCacheOn(graph.settings.current) && loads(it) }.flatMap { now ->
        val uri = uriOf(now)
        streamedPast.of(songCacheKey(uri)).map { "${now.mediaId}, from byte ${it.first}" to DataSpec(uri, it.first, it.last - it.first + 1) }
    }
    val parts = next + past
    if (parts.isEmpty()) return
    // First called once the current song has loaded, and by [upcomingChanged] only after that, so the two don't share the
    // connection (unless the listener then goes back to a part that isn't on the phone). One at a time.
    AppLog.i("Cache", "Pre-caching, $ahead song(s) ahead: ${parts.joinToString("; ") { it.first }}")
    precacheJob = scope.launch {
        for ((what, part) in parts) {
            ensureActive()
            val writer = CacheWriter(factory.createDataSourceForDownloading(), part, null, null)
            precacheWriter = writer
            try {
                writer.cache()
                AppLog.i("Cache", "Pre-cached song $what")
            } catch (e: InterruptedIOException) {
                return@launch // Cancelled because the queue moved on.
            } catch (e: Exception) {
                AppLog.w("Cache", "Pre-caching $what failed: ${e.message}")
            }
        }
    }
}

/**
 * This song or the ones after it changed. When others come next than were being loaded ahead (one added, moved or
 * removed), those are loaded now.
 */
internal fun PlaybackService.upcomingChanged(player: Player) {
    val id = player.currentMediaItem?.mediaId
    thisSong = id
    val ahead = Preload.count(graph.settings.current, Streaming.isUnmetered(this))
    if (session?.player === phone && ahead > 0 && id != null && precachedFor == id && upcomingIds(player, ahead) != precachedIds) precacheNext(player)
}

/**
 * Whether the song under the cache [key] is left to [precacheNext] by the player: any but this one, as the player may
 * open a song just added before the service hears of it. What it reads from [position] is noted in [streamedPast].
 */
internal fun PlaybackService.loadsAhead(key: String, position: Long): Boolean =
    (thisSong?.let { !key.startsWith("song:$it:") } == true && Preload.count(graph.settings.current, Streaming.isUnmetered(this)) > 0)
        .also { if (it) streamedPast.note(key, position) }

/**
 * With the song cache off, songs are held only while they play or wait to (loaded ahead): everything else is
 * removed from its store, so nothing is kept once played.
 */
internal fun PlaybackService.dropPlayedSongs(player: Player) {
    val s = graph.settings.current
    if (songCacheOn(s)) return
    val keep = upcomingIndices(player, Preload.count(s, Streaming.isUnmetered(this))).map { player.getMediaItemAt(it).mediaId }.toSet()
    scope.launch {
        runCatching {
            val cache = graph.songCache
            val drop = songCacheKeysToDrop(cache.keys.toList(), keep)
            drop.forEach { key -> runCatching { cache.removeResource(key) } }
            if (drop.isNotEmpty()) AppLog.d("Cache", "Song cache off: removed ${drop.size} played song(s), kept ${keep.size}")
        }.onFailure { AppLog.w("Cache", "Removing played songs failed: ${it.message}") }
    }
}

/** The current song and the next [ahead] in the order they will play. */
internal fun PlaybackService.upcomingIds(player: Player, ahead: Int): List<String> =
    upcomingIndices(player, ahead).map { player.getMediaItemAt(it).mediaId }

/** The queue positions of the current song and the next [ahead], in the order they will play. */
internal fun PlaybackService.upcomingIndices(player: Player, ahead: Int): List<Int> {
    val count = player.mediaItemCount
    if (count == 0) return emptyList()
    val timeline = player.currentTimeline
    var index = player.currentMediaItemIndex.coerceIn(0, count - 1)
    if (timeline.isEmpty) return listOf(index)
    val indices = ArrayList<Int>(ahead + 1)
    while (index != C.INDEX_UNSET && index < count && indices.size <= ahead) {
        indices += index
        index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
    }
    return indices
}
