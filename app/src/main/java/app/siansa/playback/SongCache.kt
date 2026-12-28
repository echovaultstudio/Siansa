package app.siansa.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import app.siansa.data.AppSettings
import app.siansa.data.OutsideMedia
import app.siansa.log.AppLog

/**
 * The song a stream address is for: `?id=` on Navidrome and other Subsonic servers (`/rest/stream?id=…`), the path on
 * Emby and Jellyfin (`/Audio/<id>/stream?…`, issue #903). Null for anything else (a radio station, a podcast).
 */
fun streamSongId(url: String): String? {
    val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
    uri.rawQuery?.split('&')?.firstOrNull { it.startsWith("id=") }?.let { part ->
        return java.net.URLDecoder.decode(part.substringAfter('='), "UTF-8").takeIf { it.isNotEmpty() }
    }
    val parts = uri.path?.split('/')?.filter { it.isNotEmpty() } ?: return null
    val at = parts.indexOfLast { it.equals("Audio", ignoreCase = true) }
    val stream = parts.getOrNull(at + 2)?.startsWith("stream", ignoreCase = true) == true
    return if (at >= 0 && stream) parts[at + 1] else null
}

/** [streamSongId] of [uri]. */
fun streamSongId(uri: Uri): String? = streamSongId(uri.toString())

/**
 * Cache keys leave out the per-session login token in stream URLs, so a song cached yesterday is
 * found again today. Originals and each Opus bitrate are kept apart.
 */
fun songCacheKey(uri: Uri): String = songCacheKey(uri.toString())

/** [songCacheKey] of a stream address. */
fun songCacheKey(url: String): String {
    val id = streamSongId(url) ?: return url
    val query = runCatching { java.net.URI(url).rawQuery }.getOrNull().orEmpty().split('&')
    fun param(name: String) = query.firstOrNull { it.startsWith("$name=", ignoreCase = true) }?.substringAfter('=')?.takeIf { it.isNotEmpty() }
    // Navidrome's format and maxBitRate, or Emby's and Jellyfin's AudioCodec and AudioBitRate when they convert (#1204).
    val emby = param("format") == null && param("AudioCodec") != null && !param("Static").equals("true", ignoreCase = true)
    val format = if (emby) param("AudioCodec")!!.lowercase() else param("format") ?: "raw"
    val rate = if (emby) param("AudioBitRate")?.toIntOrNull()?.div(1000)?.toString().orEmpty() else param("maxBitRate") ?: ""
    return "song:$id:$format:$rate"
}

/** Whether all of the stream cached under [key] ([songCacheKey]) is in the song cache, so it plays without the network. */
@androidx.annotation.OptIn(UnstableApi::class)
fun songFullyCached(cache: androidx.media3.datasource.cache.Cache, key: String): Boolean = runCatching {
    val length = androidx.media3.datasource.cache.ContentMetadata.getContentLength(cache.getContentMetadata(key))
    length > 0 && cache.isCached(key, 0, length)
}.getOrDefault(false)

/** Whether songs are kept on the phone as they play: Settings › Streaming & storage › Song cache, where 0 means Off. */
fun songCacheOn(settings: AppSettings): Boolean = settings.songCacheMb > 0

/**
 * Whether a stream in [format] goes through the song cache's store: only originals (no format, or raw), and only
 * while the store is in use ([storeInUse], see [Preload.usesCacheStore]). Otherwise it streams straight from the server.
 */
fun goesThroughCache(format: String?, storeInUse: Boolean): Boolean = storeInUse && (format == null || format == "raw")

/**
 * With the song cache off, the songs to remove from its store: everything but the songs in [keepIds] (the one
 * playing and those loaded ahead). Keys are [songCacheKey]s, `song:<id>:<format>:<rate>`; any other key goes too.
 */
fun songCacheKeysToDrop(keys: Collection<String>, keepIds: Set<String>): List<String> =
    keys.filter { key -> key.split(':').let { it.size < 2 || it[0] != "song" || it[1] !in keepIds } }

/**
 * A song's whole length in bytes, from the `Content-Range` of an answer with part of it (`bytes 0-99/17201686`); null
 * when it isn't there or the server doesn't know the length (`bytes 0-99/\*`).
 */
fun totalLength(headers: Map<String, List<String>>): Long? =
    headers.entries.firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
        ?.value?.firstOrNull()?.substringAfterLast('/', "")?.trim()?.toLongOrNull()?.takeIf { it > 0 }

/**
 * The song cache as the player has it: a song that's to be loaded ahead ([loadsAhead], by cache key and first byte) isn't written by
 * the player. Only one can write a song at a time. The player opens the next song as soon as this one is in, but takes
 * it no faster than it plays; when it got there first, loading ahead waited for it, and neither that song nor the ones
 * after it were on the phone when the connection dropped. The player streams its start past the cache meanwhile, looks
 * again every 100 KB, and goes on from the cache once the song is there.
 */
@OptIn(UnstableApi::class)
class PlayersSongCache(private val cache: Cache, private val loadsAhead: (String, Long) -> Boolean) : Cache by cache {
    override fun startReadWriteNonBlocking(key: String, position: Long, length: Long): CacheSpan? =
        if (!cache.isCached(key, position, 1) && loadsAhead(key, position)) null else cache.startReadWriteNonBlocking(key, position, length)
}

/**
 * The parts of songs the player streamed past the song cache ([PlayersSongCache]), by cache key. Only these are fetched
 * once more to have the song whole, never what the listener skipped.
 */
class StreamedPast {
    private val parts = HashMap<String, List<LongRange>>()

    /** The player read on from [position] without the cache, until it looks again. */
    @Synchronized fun note(key: String, position: Long) {
        val known = parts[key].orEmpty()
        val last = known.lastOrNull()
        val end = position + UNTIL_NEXT_LOOK - 1
        parts[key] = if (last != null && position in last) known.dropLast(1) + listOf(last.first..maxOf(last.last, end)) else known + listOf(position..end)
    }

    @Synchronized fun of(key: String): List<LongRange> = parts[key].orEmpty()

    private companion object {
        /** Media3 looks again after 100 KB, at the end of the read it's in (64 KB at most). */
        const val UNTIL_NEXT_LOOK = (100 + 64) * 1024L
    }
}

/**
 * Original files go through the song cache, unless it's switched off ([useCache], checked as each song opens, so
 * switching it off applies from the next song). Opus conversions stream directly: their length is only
 * an estimate, which doesn't mix well with caching byte ranges.
 *
 * It also sees to it that a cached song's length is kept with it (issue #1884). When a song starts again while its first
 * load is still open, the second load can't use the cache for its first 100 KB, and Media3 then keeps the rest of the
 * song without its length. Played again, a FLAC of unknown length can't be seeked in, so the seek bar did nothing.
 */
@OptIn(UnstableApi::class)
class CachingSwitchDataSource(
    private val cached: CacheDataSource,
    private val direct: DataSource,
    private val useCache: () -> Boolean = { true },
) : DataSource {
    private var active: DataSource? = null

    /** The song open from the cache and its whole length, once known: kept when it closes ([keepLength]). */
    private var openKey: String? = null
    private var openLength: Long? = null

    override fun addTransferListener(transferListener: TransferListener) {
        cached.addTransferListener(transferListener)
        direct.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        // A radio station or podcast episode (issue #353) never goes through the song cache: a live stream has no
        // end. Its mark is taken off here, the last step before the request.
        val url = dataSpec.uri.toString()
        if (OutsideMedia.isMarked(url)) {
            active = direct
            return direct.open(dataSpec.withUri(Uri.parse(OutsideMedia.unmarked(url))))
        }
        val source = if (goesThroughCache(Streaming.formatOf(dataSpec.uri), useCache())) cached else direct
        active = source
        val length = source.open(dataSpec)
        if (source !== cached || dataSpec.length != C.LENGTH_UNSET.toLong()) return length
        // A song cached earlier without its length: the server's answer for the missing part says it.
        val total = if (length != C.LENGTH_UNSET.toLong()) dataSpec.position + length else totalLength(cached.responseHeaders)
        openKey = cached.cacheKeyFactory.buildCacheKey(dataSpec)
        openLength = total
        return if (total == null) length else total - dataSpec.position
    }

    /**
     * Writes the length of the song that was open to the cache when it isn't there. Only as it closes: a song's place in
     * the cache, its length included, is dropped when an earlier load lets go of it before anything was kept.
     */
    private fun keepLength() {
        val key = openKey ?: return
        val length = openLength
        openKey = null
        openLength = null
        if (length == null) return
        runCatching {
            val cache = cached.cache
            if (ContentMetadata.getContentLength(cache.getContentMetadata(key)) != C.LENGTH_UNSET.toLong() || cache.getCachedSpans(key).isEmpty()) return
            cache.applyContentMetadataMutations(key, ContentMetadataMutations().also { ContentMetadataMutations.setContentLength(it, length) })
            AppLog.d("Cache", "$key was cached without its length: $length bytes kept with it")
        }.onFailure { AppLog.w("Cache", "Couldn't keep the length of $key", it) }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        active?.read(buffer, offset, length) ?: throw IllegalStateException("Not opened")

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
            keepLength()
        }
    }

    @OptIn(UnstableApi::class)
    class Factory(
        private val cached: CacheDataSource.Factory,
        private val direct: DataSource.Factory,
        private val useCache: () -> Boolean = { true },
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            CachingSwitchDataSource(cached.createDataSource(), direct.createDataSource(), useCache)
    }
}
