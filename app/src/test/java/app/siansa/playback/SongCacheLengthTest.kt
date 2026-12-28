package app.siansa.playback

import android.app.Application
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import app.siansa.servers.EveryServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.concurrent.thread

/** A song in the song cache always has its length with it, so it can be seeked in when it's played again (issue #1884). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SongCacheLengthTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var cache: SimpleCache
    private lateinit var cached: CacheDataSource.Factory

    /** A server with one song, [SIZE] bytes long, that answers a request for part of it as HTTP servers do. */
    private class Server : BaseDataSource(true) {
        private var left = 0L
        private var uri: Uri? = null
        private var headers = emptyMap<String, List<String>>()

        override fun open(dataSpec: DataSpec): Long {
            uri = dataSpec.uri
            val whole = dataSpec.length == C.LENGTH_UNSET.toLong()
            left = if (whole) SIZE - dataSpec.position else dataSpec.length
            val last = dataSpec.position + left - 1
            headers = if (whole && dataSpec.position == 0L) emptyMap() else mapOf("content-range" to listOf("bytes ${dataSpec.position}-$last/$SIZE"))
            return left
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (left == 0L) return C.RESULT_END_OF_INPUT
            val count = minOf(length.toLong(), left).toInt()
            left -= count
            return count
        }

        override fun getUri(): Uri? = uri
        override fun getResponseHeaders() = headers
        override fun close() = Unit
    }

    @Before fun setUp() {
        cache = SimpleCache(folder.newFolder(), NoOpCacheEvictor(), StandaloneDatabaseProvider(RuntimeEnvironment.getApplication()))
        cached = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory { Server() }
            .setCacheKeyFactory { songCacheKey(it.uri) }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    @After fun tearDown() = cache.release()

    private fun source(): DataSource = CachingSwitchDataSource.Factory(cached, { Server() }).createDataSource()

    private fun DataSource.read(bytes: Long) {
        val buffer = ByteArray(8192)
        var done = 0L
        while (done < bytes) {
            val count = read(buffer, 0, buffer.size)
            if (count == C.RESULT_END_OF_INPUT) return
            done += count
        }
    }

    /** The song starts, and starts again before its first load has let go; [bytes] of it are then read. */
    private fun startTwice(open: () -> DataSource, song: DataSpec, bytes: Long) {
        val first = open()
        first.open(song)
        val second = open()
        second.open(song)
        first.close()
        second.read(bytes)
        second.close()
    }

    private fun keptLength(song: DataSpec) = ContentMetadata.getContentLength(cache.getContentMetadata(songCacheKey(song.uri)))

    private fun onEveryServer(check: (String, DataSpec) -> Unit) = EveryServer.all.forEach { server ->
        check(server.name, DataSpec(Uri.parse(server.source().streamUrl(server.songId))))
    }

    @Test fun aSongStartedTwiceAtOnceKeepsItsLength() = onEveryServer { server, song ->
        startTwice(::source, song, SIZE)
        assertEquals(server, SIZE, keptLength(song))
        // Its first part was never cached: played again, that comes from the server and the length is still known.
        assertFalse(server, songFullyCached(cache, songCacheKey(song.uri)))
        source().run { assertEquals(server, SIZE, open(song)); read(SIZE); close() }
        assertTrue(server, songFullyCached(cache, songCacheKey(song.uri)))
    }

    @Test fun aSongLeftPartWayKeepsItsLengthToo() = onEveryServer { server, song ->
        startTwice(::source, song, SIZE / 2)
        assertEquals(server, SIZE, keptLength(song))
    }

    @Test fun aSongCachedEarlierWithoutItsLengthGetsItWhenPlayedAgain() = onEveryServer { server, song ->
        startTwice(cached::createDataSource, song, SIZE)  // as the cache alone leaves it
        assertEquals(server, C.LENGTH_UNSET.toLong(), keptLength(song))
        source().run { assertEquals(server, SIZE, open(song)); read(8192); close() }
        assertEquals(server, SIZE, keptLength(song))
    }

    @Test fun aSongOpenedPartWayInKeepsItsWholeLength() = onEveryServer { server, song ->
        val from = SIZE / 3
        source().run { assertEquals(server, SIZE - from, open(song.buildUpon().setPosition(from).build())); read(8192); close() }
        assertEquals(server, SIZE, keptLength(song))
    }

    @Test fun aSongNothingWasReadOfLeavesNothingBehind() = onEveryServer { server, song ->
        source().run { open(song); close() }
        assertTrue(server, cache.getCachedSpans(songCacheKey(song.uri)).isEmpty())
    }

    @Test fun aSongThePlayerHasOpenIsStillLoadedAhead() = onEveryServer { server, song ->
        val key = songCacheKey(song.uri)
        val players = CacheDataSource.Factory()
            .setCache(PlayersSongCache(cache) { at, _ -> at == key })
            .setUpstreamDataSourceFactory { Server() }
            .setCacheKeyFactory { songCacheKey(it.uri) }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val player = CachingSwitchDataSource.Factory(players, { Server() }).createDataSource()
        assertEquals(server, SIZE, player.open(song))
        player.read(8192)
        // The player got there first and waits: the song is loaded all the same, without waiting for the player.
        val ahead = thread { CacheWriter(cached.createDataSourceForDownloading(), song, null, null).cache() }
        ahead.join(10_000)
        assertTrue(server, songFullyCached(cache, key))
        player.read(SIZE)
        player.close()
        assertTrue(server, songFullyCached(cache, key))
    }

    @Test fun theWholeLengthIsReadFromAnAnswerWithPartOfASong() {
        fun of(value: String) = totalLength(mapOf("Content-Range" to listOf(value)))
        assertEquals(17_201_686L, of("bytes 0-103141/17201686"))
        assertEquals(17_201_686L, totalLength(mapOf("content-range" to listOf("bytes 0-103141/17201686"))))
        assertNull(of("bytes 0-103141/*"))
        assertNull(of("bytes 0-103141"))
        assertNull(of("bytes 0-0/0"))
        assertNull(totalLength(emptyMap()))
    }

    private companion object {
        const val SIZE = 600_000L
    }
}
