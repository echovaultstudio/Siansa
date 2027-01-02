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
import androidx.media3.common.util.StuckPlayerException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import app.siansa.log.AppLog
import app.siansa.log.Failure
import app.siansa.log.Failures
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
        var heldBack = false
        /** How often play was asked for. */
        var plays = 0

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
            .setPlaybackSuppressionReason(if (heldBack) Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS else Player.PLAYBACK_SUPPRESSION_REASON_NONE)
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

        fun refresh() = invalidateState()

        override fun handlePrepare(): ListenableFuture<*> { prepared++; load(); return Futures.immediateVoidFuture() }
        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> { wants = playWhenReady; if (playWhenReady) plays++; return Futures.immediateVoidFuture() }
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
        rescue = SongRescue(Handler(Looper.getMainLooper()), { player }, { true }, { offline }, { checks++ }, { otherSound }, { said += it }, { mapOf("codec" to "flac") })
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (rescue.tookOver()) ownSkips++
                rescue.songChanged(awaited = player.playWhenReady && !player.isPlaying)
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (playWhenReady) rescue.playAsked() }
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) rescue.soundStarted() }
            override fun onPlaybackStateChanged(playbackState: Int) { if (playbackState == Player.STATE_BUFFERING) rescue.waiting() }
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

    /** The song runs dry at [at], and the player tries by itself for now. */
    private fun runsDry(at: Long) {
        player.phase = Player.STATE_BUFFERING
        player.position = at
        player.refresh()
        pass(0)
    }

    @Test fun runningDryWithoutAConnectionIsSaidAtTheFirstLook() {
        queue("a"); play()
        offline = true
        runsDry(60_000)
        pass(1)
        // The seek bar moves: the wait goes on.
        runsDry(150_000)
        pass(2)
        assertEquals(listOf("Can't reach your music server. The music goes on when it's back."), said)
        player.breaks(gap)
        pass(60)
        assertEquals("Not again once the player gives up", 1, said.size)
        player.wrong.clear()
        offline = false
        pass(3)
        assertEquals("a", playing)
    }

    @Test fun runningDryForAMomentIsNoStartAndNeedsNoMessage() {
        queue("a"); play()
        assertEquals(0L, rescue.askedAt)
        runsDry(60_000)
        assertEquals("No time to first sound is counted", 0L, rescue.askedAt)
        pass(3)
        assertEquals("Asked whether the server is there", 1, checks)
        player.phase = Player.STATE_READY
        player.refresh()
        pass(60)
        assertEquals("a", playing)
        assertEquals(emptyList<String>(), said)
        assertEquals("Nothing goes on looking", 1, checks)
    }

    @Test fun aSpokenDirectionAfterAShortGapKeepsTheAudio() {
        queue("a"); play()
        runsDry(60_000)
        player.phase = Player.STATE_READY
        player.heldBack = true
        player.refresh()
        val asked = player.plays
        pass(30)
        assertEquals("The audio isn't asked for again", asked, player.plays)
    }

    @Test fun aServerThatWentAwayIsSaidOnceACheckFoundOut() {
        queue("a"); play()
        runsDry(60_000)
        pass(3)
        assertEquals(emptyList<String>(), said)
        offline = true
        // However long the seek bar keeps the player from giving up.
        repeat(20) { runsDry(it * 5_000L); pass(1) }
        assertEquals(1, said.size)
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
        // Also past the two minutes after which a song is given up while the server itself is there.
        pass(300)
        assertEquals("a", player.currentMediaItem?.mediaId)
        player.wrong.clear()
        pass(21)
        assertEquals("a", playing)
    }

    @Test fun aServerGoneBehindItsProxyIsWaitedForWhenLaterTriesGetNoAnswer() {
        queue("a", "b")
        player.wrong["a"] = answered(503)
        play()
        pass(20)
        player.wrong["a"] = gap
        pass(280)
        assertEquals("a", player.currentMediaItem?.mediaId)
        player.wrong.clear()
        pass(21)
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
        rescue.heard()
        player.seekToNextMediaItem()
        player.prepare()
        pass(30)
        assertEquals("e", playing)
    }

    /** What the log's [event] said of a song given up. */
    private fun told(event: String = "playback.recovery_failed", act: () -> Unit): Pair<Map<String, Any?>, Failure> {
        val heard = mutableListOf<Pair<Map<String, Any?>, Failure>>()
        AppLog.onFailure = { name, fields, error -> if (name == event) heard += fields to Failures.of(name, fields, error)!! }
        try { act() } finally { AppLog.onFailure = null }
        return heard.single()
    }

    @Test fun songsWithoutASoundArePassedOverButNotForEver() {
        queue("a", "b", "c", "d"); play()
        val silent = GivenUp.silent("at 0s", listOf("transcode_opus", "restart_decoder", "restart_decoder"), "ready")
        val (fields, report) = told { rescue.passOver(silent) }
        pass(0)
        // The player says it plays, as it does for a song that's stuck.
        assertEquals("b", playing)
        assertEquals(listOf("Couldn't play Song a. Playing the next one."), said)
        assertEquals("a", fields["song_id"])
        assertEquals(mapOf("reason" to "stuck", "stall" to "loaded_but_silent"), report.fields)
        assertEquals(mapOf("action" to "next_song", "tried" to "transcode_opus + restart_decoder", "attempts" to "3", "state" to "ready", "codec" to "flac"), report.more)
        rescue.passOver(silent)
        pass(0)
        rescue.passOver(silent)
        pass(0)
        assertEquals("c", player.currentMediaItem?.mediaId)
        assertFalse("The third in a row: it isn't the song", player.playWhenReady)
        assertEquals("Couldn't play the last 3 songs, so the music stopped.", said.last())
    }

    @Test fun askingForTheAudioAgainDoesNotStartTheCountAgain() {
        queue("a", "b", "c", "d"); play()
        val silent = GivenUp.silent("at 0s", emptyList(), "ready")
        rescue.passOver(silent)
        pass(0)
        rescue.passOver(silent)
        pass(0)
        player.heldBack = true
        player.refresh()
        rescue.songChanged(awaited = true)
        val asked = player.plays
        pass(3)
        assertEquals("Siansa asked for the audio again", asked + 1, player.plays)
        player.heldBack = false
        player.refresh()
        rescue.passOver(silent)
        pass(0)
        assertFalse("Still the third in a row", player.playWhenReady)
    }

    @Test fun whatASongFailedOfIsReported() {
        queue("a", "b")
        player.wrong["a"] = answered(404)
        val (_, missing) = told { play(); pass(10) }
        assertEquals(mapOf("status" to "404", "reason" to "ERROR_CODE_IO_BAD_HTTP_STATUS"), missing.fields)
        assertEquals("prepare_again", missing.more["tried"])

        queue("a", "b")
        player.wrong["a"] = PlaybackException("test", StuckPlayerException(StuckPlayerException.STUCK_PLAYING_NO_PROGRESS, 10_000), PlaybackException.ERROR_CODE_TIMEOUT)
        val (_, stuck) = told { play(); pass(30) }
        assertEquals(mapOf("reason" to "ERROR_CODE_TIMEOUT", "stall" to "playing_no_progress"), stuck.fields)
        assertEquals("4", stuck.more["attempts"])
    }

    @Test fun onlyWhatWasReallyTriedIsReported() {
        queue("a", "b")
        player.wants = true
        player.phase = Player.STATE_BUFFERING
        player.refresh()
        rescue.songChanged(awaited = true)
        pass(3)
        val prepared = player.prepared
        val (_, report) = told { player.breaks(answered(404)); pass(3) }
        assertEquals("Passed over without preparing it again", prepared + 1, player.prepared)
        assertFalse("prepare_again" in report.more["tried"]!!)
    }

    @Test fun whyASongStoppedInWords() {
        fun stuck(type: Int) = whyStopped(PlaybackException("test", StuckPlayerException(type, 10_000), PlaybackException.ERROR_CODE_TIMEOUT))
        assertEquals("it was ready to play but the sound didn't move for 10 s (ERROR_CODE_TIMEOUT)", stuck(StuckPlayerException.STUCK_PLAYING_NO_PROGRESS))
        assertEquals("Each kind says something else", 5, (0..4).map(::stuck).toSet().size)
        assertEquals("the server answered HTTP 404 (ERROR_CODE_IO_BAD_HTTP_STATUS)", whyStopped(answered(404)))
        assertEquals("the phone couldn't decode it (ERROR_CODE_DECODING_FAILED: test)", whyStopped(error(PlaybackException.ERROR_CODE_DECODING_FAILED)))
        val kinds = listOf(2000, 3001, 4003, 5001, 6000, 1000).map { whyStopped(error(it)).substringBefore(" (") }
        assertEquals("Each kind of error too", kinds.size, kinds.toSet().size)
        assertEquals("the player stopped without saying why", whyStopped(null))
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
