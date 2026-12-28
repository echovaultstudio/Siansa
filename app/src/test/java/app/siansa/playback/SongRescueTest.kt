package app.siansa.playback

import android.app.Application
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** What happens to the music when a song stops: it waits for the connection, or goes on to the next song, and says why. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SongRescueTest {
    private val gap = error(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)

    private fun error(code: Int, http: Int? = null) = PlaybackException(
        "test", http?.let { HttpDataSource.InvalidResponseCodeException(it, null, null, emptyMap(), DataSpec(Uri.EMPTY), ByteArray(0)) }, code,
    )

    private fun answered(http: Int) = error(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, http)

    /** A player whose songs play once prepared, unless something is [wrong] with them. */
    private inner class FakePlayer(val songs: List<String>) : SimpleBasePlayer(Looper.getMainLooper()) {
        val wrong = mutableMapOf<String, PlaybackException>()
        var index = 0
        var wants = false
        var phase = Player.STATE_IDLE
        var failure: PlaybackException? = null
        var position = 0L
        var prepared = 0

        override fun getState(): State = State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setPlaylist(songs.map { id ->
                val item = MediaItem.Builder().setMediaId(id).setMediaMetadata(MediaMetadata.Builder().setTitle("Song $id").build()).build()
                MediaItemData.Builder(id).setMediaItem(item).setMediaMetadata(item.mediaMetadata).setDurationUs(200_000_000).build()
            })
            .setCurrentMediaItemIndex(index)
            .setContentPositionMs(position)
            .setPlayWhenReady(wants, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(phase)
            .setPlayerError(failure)
            .build()

        private fun load() {
            failure = wrong[songs[index]]
            phase = if (failure == null) Player.STATE_READY else Player.STATE_IDLE
        }

        /** The song playing stops with [e], and goes on failing with it. */
        fun breaks(e: PlaybackException, at: Long = position) {
            wrong[songs[index]] = e
            position = at
            load()
            invalidateState()
        }

        override fun handlePrepare(): ListenableFuture<*> { prepared++; load(); return Futures.immediateVoidFuture() }
        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> { wants = playWhenReady; return Futures.immediateVoidFuture() }
        override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
            index = mediaItemIndex
            position = if (positionMs > 0) positionMs else 0L
            return Futures.immediateVoidFuture()
        }
    }

    private val said = mutableListOf<String>()
    private var offline = false
    private var otherSound = false
    private var checks = 0
    private var ownSkips = 0
    private lateinit var player: FakePlayer
    private lateinit var rescue: SongRescue

    /** [songs] queued and wired up as PlaybackService does it. */
    private fun queue(vararg songs: String) {
        player = FakePlayer(songs.toList())
        rescue = SongRescue(Handler(Looper.getMainLooper()), { player }, { true }, { offline }, { checks++ }, { otherSound }, { said += it })
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (rescue.tookOver()) ownSkips++
                rescue.songChanged(awaited = player.playWhenReady && !player.isPlaying)
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (playWhenReady) rescue.playAsked() }
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) rescue.soundStarted() }
            override fun onPlayerError(error: PlaybackException) = rescue.failed()
        })
    }

    private fun play() { player.prepare(); player.play(); pass(0) }
    private fun pass(seconds: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
    private val playing get() = player.currentMediaItem?.mediaId.takeIf { player.isPlaying }

    @Test fun aGapInTheMiddleOfASongIsWaitedOutAndSaid() {
        queue("a", "b"); play()
        assertEquals("a", playing)
        offline = true
        player.breaks(gap, at = 60_000)
        pass(30)
        assertEquals(null, playing)
        assertEquals("Asked once whether the server is there", 1, checks)
        assertEquals(listOf("Can't reach your music server. The music goes on when it's back."), said)

        pass(4 * 60)
        player.wrong.clear()
        offline = false
        rescue.connectionBack()
        pass(0)
        assertEquals("The same song, at once", "a", playing)
        assertEquals("From where it stopped", 60_000L, player.currentPosition)
        assertEquals("Said once", 1, said.size)
    }

    @Test fun aShortGapNeedsNoMessageAndNoSignalFromTheConnection() {
        queue("a"); play()
        player.breaks(gap, at = 60_000)
        pass(3)
        player.wrong.clear()
        pass(3)
        assertEquals("a", playing)
        assertEquals(emptyList<String>(), said)
    }

    @Test fun itStopsForGoodAfterTenMinutesAndPlayTriesAgain() {
        queue("a", "b"); play()
        offline = true
        player.breaks(gap)
        pass(11 * 60)
        assertFalse("Not still meant to play", player.playWhenReady)
        val tries = player.prepared
        player.wrong.clear()
        offline = false
        rescue.connectionBack()
        pass(20 * 60)
        assertEquals("Nothing starts by itself hours later", null, playing)
        assertEquals(tries, player.prepared)
        play()
        assertEquals("a", playing)
    }

    @Test fun pausedWhileItWaitsItStaysPaused() {
        queue("a"); play()
        offline = true
        player.breaks(gap)
        pass(20)
        player.pause()
        player.wrong.clear()
        offline = false
        rescue.connectionBack()
        pass(60)
        assertEquals(null, playing)
    }

    @Test fun itDoesNotComeBackOverAnotherAppsSound() {
        queue("a"); play()
        offline = true
        player.breaks(gap)
        pass(60)
        otherSound = true
        player.wrong.clear()
        rescue.connectionBack()
        pass(60)
        assertEquals(null, playing)
        assertFalse(player.playWhenReady)
    }

    @Test fun aSongTheServerDoesNotHaveIsPassedOver() {
        queue("a", "b", "c")
        player.wrong["a"] = answered(404)
        play()
        pass(10)
        assertEquals("b", playing)
        assertEquals(listOf("Couldn't play Song a. Playing the next one."), said)
        assertEquals("Not counted as the listener's own skip", 1, ownSkips)
    }

    @Test fun aServerErrorGetsAFewTriesFirst() {
        queue("a", "b")
        player.wrong["a"] = answered(500)
        play()
        pass(8)
        assertEquals(emptyList<String>(), said)
        player.wrong.clear()
        pass(3)
        assertEquals("a", playing)
    }

    @Test fun aServerRestartingBehindItsProxyIsWaitedFor() {
        queue("a", "b")
        player.wrong["a"] = answered(502)
        play()
        pass(60)
        assertEquals("a", player.currentMediaItem?.mediaId)
        player.wrong.clear()
        pass(3)
        assertEquals("a", playing)
    }

    @Test fun afterThreeSongsInARowItStops() {
        queue("a", "b", "c", "d", "e")
        listOf("a", "b", "c", "d", "e").forEach { player.wrong[it] = answered(404) }
        play()
        pass(60)
        assertEquals("c", player.currentMediaItem?.mediaId)
        assertFalse(player.playWhenReady)
        assertEquals("Couldn't play the last 3 songs, so the music stopped.", said.last())
        assertEquals(3, said.size)
    }

    @Test fun aSongThatPlaysStartsTheCountAgain() {
        queue("a", "b", "c", "d", "e")
        listOf("a", "b", "d").forEach { player.wrong[it] = answered(404) }
        play()
        pass(30)
        assertEquals("c", playing)
        player.seekToNextMediaItem()
        player.prepare()
        pass(30)
        assertEquals("e", playing)
    }

    @Test fun theLastSongFailingSaysSoAndStops() {
        queue("a")
        player.wrong["a"] = answered(404)
        play()
        pass(30)
        assertEquals(listOf("Couldn't play Song a."), said)
        assertFalse(player.playWhenReady)
    }

    @Test fun aSpotThatAlwaysBreaksIsNotTriedForEver() {
        queue("a", "b"); play()
        val broken = error(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED)
        // It starts for a moment each time and stops at the same spot.
        repeat(6) {
            if (player.currentMediaItem?.mediaId != "a") return@repeat
            player.breaks(broken, at = 90_000)
            if (it > 0) return@repeat pass(3)
            player.wrong.clear()
            pass(3)
        }
        assertEquals("b", playing)
    }

    @Test fun nothingComingThoughTheServerIsThereIsPassedOver() {
        queue("a", "b"); play()
        player.breaks(gap)
        pass(30)
        assertEquals(listOf("This song isn't loading. Still trying."), said)
        pass(150)
        assertEquals("b", playing)
    }

    @Test fun aDeadStationIsNotWaitedFor() {
        queue("live:http://radio.example/a")
        player.wrong["live:http://radio.example/a"] = gap
        play()
        pass(30)
        assertFalse(player.playWhenReady)
        assertEquals(1, said.size)
        assertTrue(said.single().startsWith("Couldn't play"))
    }

    @Test fun whatStoppedASong() {
        assertEquals(Stop.CONNECTION, stopOf(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT, null))
        listOf(502, 503, 504).forEach { assertEquals("$it", Stop.CONNECTION, stopOf(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, it)) }
        listOf(404, 410).forEach { assertEquals("$it", Stop.SONG, stopOf(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, it)) }
        listOf(401, 429, 500).forEach { assertEquals("$it", Stop.OTHER, stopOf(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, it)) }
        assertEquals(Stop.SONG, stopOf(PlaybackException.ERROR_CODE_DECODING_FAILED, null))
        assertEquals(Stop.OTHER, stopOf(PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED, null))
        assertEquals(Stop.OTHER, stopOf(null, null))
    }
}
