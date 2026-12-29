package app.siansa.playback

import android.app.Application
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import app.siansa.data.Song
import app.siansa.net.SourceKind
import app.siansa.playback.TestSpeaker.Jumps
import app.siansa.playback.TestSpeaker.PartWay
import app.siansa.playback.dlna.Dlna
import app.siansa.playback.dlna.DlnaDevice
import app.siansa.playback.dlna.DlnaPlayer
import app.siansa.servers.EveryServer
import app.siansa.servers.TestServer
import kotlinx.coroutines.delay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Music on a DLNA TV or speaker: jumping in a song, on songs from every server. On a JBL Bar 800 a jump took a few
 * seconds and looked as if nothing happened, and when the speaker stopped on the way the app went on to the next song.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DlnaPlayerTest {
    private val now = { SystemClock.uptimeMillis() }
    private val players = ArrayList<DlnaPlayer>()

    @Before @After fun forget() {
        players.forEach { it.release() }
        players.clear()
        Dlna.partWay.clear()
        Dlna.opusFailed.clear()
    }

    /** Lets [ms] pass, for the phone and the speaker. */
    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** Ids in the server's own style, but not the one the other tests play: songs are kept by their id for the whole run. */
    private fun songs(server: TestServer, type: String) =
        listOf("aa", "ab", "ac").map { server.songId.dropLast(2) + if (server.kind == SourceKind.EMBY) "9" + (it[1] - 'a') else it }.map { id ->
            Song(id = id, title = "Song $id", artist = "Artist", album = "Album", durationSec = (LENGTH / 1000).toInt(), suffix = type)
                .also { SongRegistry.register(listOf(it)) }
        }

    private fun items(server: TestServer, type: String): List<MediaItem> = server.source().let { api -> songs(server, type).map { it.toMediaItem(api) } }

    private fun player(server: TestServer, speaker: TestSpeaker, formats: Set<String>? = setOf("audio/mpeg")): DlnaPlayer =
        DlnaPlayer(DlnaDevice("uuid:1", "Speaker", null, "http://speaker/transport", null, null, formats), server.source(), now) { _, _, action, args ->
            // An answer takes a moment, over Wi-Fi.
            delay(20)
            speaker.answer(action, args.toMap())
        }.also { players += it }

    /** Three songs of [type] from [server] on [speaker], the first one playing for [playedMs]. */
    private fun playing(server: TestServer, speaker: TestSpeaker, type: String = "flac", playedMs: Long = 15_000, formats: Set<String>? = setOf("audio/mpeg")): DlnaPlayer =
        player(server, speaker, formats).apply {
            setMediaItems(items(server, type), 0, 0)
            prepare()
            play()
            pass(playedMs)
            assertEquals("${server.name}: playing", Player.STATE_READY, playbackState)
            speaker.asked.clear()
        }

    private fun assertAt(what: String, wanted: Long, player: Player, within: Long = 1_200) {
        assertTrue("$what: at ${player.currentPosition} ms, not about $wanted", player.currentPosition in (wanted - within)..(wanted + within))
    }

    private fun onEveryServer(test: (TestServer, TestSpeaker) -> Unit) = EveryServer.all.forEach { server ->
        forget()
        test(server, TestSpeaker(now, LENGTH))
    }

    /** As on the phone: with no song after it, Next does nothing. */
    @Test fun nextOnTheLastSongLeavesItPlaying() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        player.seekToNext()
        player.seekToNext()
        pass(4_000)
        assertEquals("${server.name}: the last song", 2, player.currentMediaItemIndex)
        val at = player.currentPosition
        speaker.asked.clear()
        player.seekToNext()
        pass(1_000)
        assertEquals(server.name, 2, player.currentMediaItemIndex)
        assertTrue("${server.name}: played on from $at, now ${player.currentPosition}", player.currentPosition >= at)
        assertTrue("${server.name}: ${speaker.asked}", speaker.asked.isEmpty())
    }

    // ---- Songs the server converts as they play ----

    @Test fun aConvertedSongStartsFromThePlaceJumpedTo() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        player.seekTo(79_020)
        assertEquals(server.name, 79_020, player.currentPosition)
        assertEquals("${server.name}: on its way", Player.STATE_BUFFERING, player.playbackState)
        pass(700)
        assertEquals("${server.name}: started there by the server, not sought in", listOf("load 79", "play"), speaker.asked)
        assertEquals("${server.name}: still MP3 320", "mp3 320", Streaming.describe(Uri.parse(speaker.urls.last())))
        assertEquals("${server.name}: the bar waits there", 79_020, player.currentPosition)
        assertEquals("${server.name}: on its way", Player.STATE_BUFFERING, player.playbackState)
        pass(5_000)
        assertEquals(server.name, Player.STATE_READY, player.playbackState)
        assertTrue(server.name, player.isPlaying)
        assertAt(server.name, speaker.songPlace, player)
        assertTrue("${server.name}: about 84 s, was ${speaker.songPlace}", speaker.songPlace in 82_000..85_000)
        assertEquals("${server.name}: still as long as the whole song", LENGTH, player.duration)
        assertEquals(server.name, 0, player.currentMediaItemIndex)
    }

    @Test fun jumpsInARowEndAtTheLast() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        player.seekTo(79_020)
        pass(2_400)
        player.seekTo(95_592)
        pass(1_700)
        player.seekTo(153_351)
        pass(1_200)
        assertEquals("${server.name}: the same song", 0, player.currentMediaItemIndex)
        pass(4_000)
        assertAt(server.name, speaker.songPlace, player)
        assertTrue("${server.name}: ${speaker.songPlace}", speaker.songPlace in 153_000..160_000)
        assertEquals(server.name, listOf("load 79", "play", "load 95", "play", "load 153", "play"), speaker.asked)
    }

    /** Picked faster than the device answers: it isn't sent, or started, the ones in between. */
    @Test fun onlyTheNewestOfSeveralJumpsIsSent() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        player.seekTo(79_000)
        player.seekTo(95_000)
        player.seekTo(153_000)
        pass(4_000)
        assertEquals(server.name, listOf("load 153", "play"), speaker.asked)
        assertAt(server.name, speaker.songPlace, player)
        speaker.asked.clear()
        player.seekToNextMediaItem()
        pass(30)
        player.seekToNextMediaItem()
        pass(4_000)
        assertEquals("${server.name}: the song skipped over isn't started", listOf("load 0", "load 0", "play"), speaker.asked)
        assertEquals(server.name, 2, player.currentMediaItemIndex)
        assertAt(server.name, speaker.songPlace, player)
        // In a file the first is on its way already: the last one follows it, not the one in between.
        forget()
        val other = TestSpeaker(now, LENGTH)
        val files = playing(server, other, "mp3")
        files.seekTo(79_000)
        files.seekTo(95_000)
        files.seekTo(153_000)
        pass(6_000)
        assertEquals(server.name, listOf("jump 79", "jump 153"), other.asked)
        assertAt(server.name, other.songPlace, files)
    }

    @Test fun aJumpBackToTheStartPlaysTheWholeSong() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        player.seekTo(79_000)
        pass(5_000)
        player.seekTo(0)
        pass(5_000)
        assertEquals(server.name, listOf("load 79", "play", "load 0", "play"), speaker.asked)
        assertAt(server.name, 4_000, player)
    }

    @Test fun theNextSongFollowsAfterAJump() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        player.seekTo(LENGTH - 20_000)
        pass(18_000)
        assertEquals("${server.name}: not over yet", 0, player.currentMediaItemIndex)
        pass(6_000)
        assertEquals("${server.name}: on to the next", 1, player.currentMediaItemIndex)
        assertEquals(server.name, "load 0", speaker.asked.last { it.startsWith("load") })
        assertAt(server.name, speaker.songPlace, player)
    }

    @Test fun aJumpToTheVeryEndLeavesSomethingToPlay() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        player.seekTo(LENGTH)
        pass(8_000)
        assertEquals(server.name, listOf("load ${LENGTH / 1000 - 3}", "play", "load 0", "play"), speaker.asked)
        assertEquals("${server.name}: on to the next", 1, player.currentMediaItemIndex)
    }

    /** A jump used to be one short command; loading the song again must not leave it silent when an answer is lost. */
    @Test fun aLostAnswerIsAskedForAgain() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        speaker.lostLoads = 1
        player.seekTo(79_000)
        pass(6_000)
        assertTrue(server.name, player.isPlaying)
        assertAt(server.name, speaker.songPlace, player)
        assertTrue("${server.name}: ${speaker.songPlace}", speaker.songPlace in 79_000..85_000)
    }

    @Test fun aDeviceThatRefusesASongFromPartWayInJumpsByItself() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        speaker.partWay = PartWay.REFUSES
        player.seekTo(79_000)
        pass(8_000)
        assertEquals(server.name, 0, player.currentMediaItemIndex)
        assertEquals("${server.name}: the whole song, and it goes there itself", listOf("load 79", "load 0", "jump 79", "play"), speaker.asked)
        assertAt(server.name, speaker.songPlace, player)
        speaker.asked.clear()
        // From now on it's asked straight away.
        player.seekTo(120_000)
        pass(6_000)
        assertEquals(server.name, listOf("jump 120"), speaker.asked)
        assertAt(server.name, speaker.songPlace, player)
        assertTrue("${server.name}: ${speaker.songPlace}", speaker.songPlace in 120_000..125_000)
    }

    @Test fun aDeviceThatDoesntPlayASongFromPartWayInJumpsByItself() {
        listOf(PartWay.NEVER_STARTS, PartWay.STAYS_LOADING, PartWay.STOPS_SOON).forEach { how ->
            onEveryServer { server, speaker ->
                val player = playing(server, speaker)
                speaker.partWay = how
                player.seekTo(79_000)
                pass(4_000)
                assertEquals("${server.name}, $how: the same song", 0, player.currentMediaItemIndex)
                assertAt("${server.name}, $how: the bar waits there", 79_000, player, within = 2_500)
                pass(12_000)
                val jump = speaker.asked[3]
                assertTrue("${server.name}, $how: on from there, $jump", jump in setOf("jump 79", "jump 80", "jump 81"))
                assertEquals("${server.name}, $how", listOf("load 79", "play", "load 0", jump, "play"), speaker.asked)
                assertTrue("${server.name}, $how", player.isPlaying)
                assertAt("${server.name}, $how", speaker.songPlace, player)
                assertEquals("${server.name}, $how", 0, player.currentMediaItemIndex)
            }
        }
    }

    /** A song started part-way in comes without its length, and a device may not count in it: the bar goes on by itself. */
    @Test fun theBarMovesOnWhenTheDeviceDoesntCount() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        speaker.partWay = PartWay.DOESNT_COUNT
        player.seekTo(79_000)
        pass(30_000)
        assertEquals("${server.name}: left alone", listOf("load 79", "play"), speaker.asked)
        assertTrue(server.name, player.isPlaying)
        assertAt(server.name, speaker.songPlace, player, within = 4_500)
        val before = player.currentPosition
        pass(10_000)
        assertAt(server.name, before + 10_000, player)
    }

    /** One bad moment isn't the device's way: it has played a song from part-way in before. */
    @Test fun aDeviceThatDidItBeforeIsAskedAgain() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        player.seekTo(79_000)
        pass(15_000)
        speaker.partWay = PartWay.NEVER_STARTS
        player.seekTo(100_000)
        pass(4_000)
        speaker.partWay = PartWay.PLAYS
        pass(6_000)
        assertEquals(server.name, listOf("load 79", "play", "load 100", "play", "load 100", "play"), speaker.asked)
        assertAt(server.name, speaker.songPlace, player)
    }

    @Test fun aSpeakerThatListsOpusGetsOpusFromThere() = onEveryServer { server, speaker ->
        val player = playing(server, speaker, formats = setOf("audio/mpeg", "audio/opus"))
        player.seekTo(79_000)
        pass(3_000)
        assertEquals(server.name, "opus 320", Streaming.describe(Uri.parse(speaker.urls.last())))
        assertEquals(server.name, 79_000, Streaming.offsetMs(Uri.parse(speaker.urls.last())))
        assertAt(server.name, speaker.songPlace, player)
    }

    /** The way back to MP3 only knew Navidrome's address for Opus, so on Emby and Jellyfin such a speaker stayed silent. */
    @Test fun aSpeakerThatNeverStartsOpusGetsMp3() = onEveryServer { server, speaker ->
        speaker.startsOpus = false
        val player = player(server, speaker, setOf("audio/mpeg", "audio/opus"))
        player.setMediaItems(items(server, "flac"), 0, 0)
        player.prepare()
        player.play()
        pass(12_000)
        assertEquals(server.name, listOf("opus 320", "mp3 320"), speaker.urls.map { Streaming.describe(Uri.parse(it)) })
        assertTrue(server.name, player.isPlaying)
        assertAt(server.name, speaker.songPlace, player)
    }

    // ---- Files the device jumps in by itself ----

    @Test fun aFileThatGoesAsItIsIsJumpedInByTheDevice() = onEveryServer { server, speaker ->
        val player = playing(server, speaker, "mp3")
        player.seekTo(79_020)
        // The speaker still plays, and tells, its old place for 3 seconds: the bar stays where it was let go.
        repeat(3) {
            pass(1_000)
            assertTrue("${server.name}: the speaker is still at its old place", speaker.songPlace < 25_000)
            assertEquals("${server.name}: the bar waits there", 79_020, player.currentPosition)
            assertEquals("${server.name}: on its way", Player.STATE_BUFFERING, player.playbackState)
        }
        pass(2_000)
        assertEquals("${server.name}: asked once", listOf("jump 79"), speaker.asked)
        assertTrue(server.name, player.isPlaying)
        assertAt(server.name, speaker.songPlace, player)
        assertTrue("${server.name}: ${speaker.songPlace}", speaker.songPlace in 79_000..82_000)
    }

    @Test fun aStopOnTheWayIsNotTheSongsEnd() = onEveryServer { server, speaker ->
        val player = playing(server, speaker, "mp3")
        speaker.jumps = Jumps.AFTER_A_STOP
        player.seekTo(79_000)
        pass(3_000)
        assertEquals("${server.name}: the same song", 0, player.currentMediaItemIndex)
        assertEquals(server.name, 79_000, player.currentPosition)
        pass(4_000)
        assertEquals("${server.name}: nothing sent again", listOf("jump 79"), speaker.asked)
        assertEquals(server.name, 0, player.currentMediaItemIndex)
        assertTrue(server.name, player.isPlaying)
        assertAt(server.name, speaker.songPlace, player)
    }

    @Test fun aDeviceThatStopsForGoodGetsTheSongAgain() = onEveryServer { server, speaker ->
        val player = playing(server, speaker, "mp3")
        speaker.jumps = Jumps.STOPS
        player.seekTo(79_000)
        pass(3_000)
        speaker.jumps = Jumps.AFTER_A_WHILE
        pass(6_000)
        assertEquals(server.name, listOf("jump 79", "load 0", "jump 79", "play"), speaker.asked)
        assertEquals("${server.name}: the same song", 0, player.currentMediaItemIndex)
        assertTrue(server.name, player.isPlaying)
        assertAt(server.name, speaker.songPlace, player)
        assertTrue("${server.name}: ${speaker.songPlace}", speaker.songPlace in 79_000..85_000)
    }

    @Test fun aRefusedJumpGoesBackToWhereTheDeviceIs() = onEveryServer { server, speaker ->
        val player = playing(server, speaker, "mp3")
        speaker.jumps = Jumps.REFUSES
        player.seekTo(79_000)
        pass(1_500)
        assertEquals(server.name, 0, player.currentMediaItemIndex)
        assertTrue(server.name, player.isPlaying)
        assertAt(server.name, speaker.songPlace, player)
    }

    @Test fun aDeviceThatDoesntGoThereIsFollowedAfterAWhile() = onEveryServer { server, speaker ->
        val player = playing(server, speaker, "mp3")
        speaker.jumps = Jumps.IGNORES
        player.seekTo(79_000)
        pass(5_000)
        assertEquals(server.name, 79_000, player.currentPosition)
        pass(6_500)
        assertTrue(server.name, player.isPlaying)
        assertAt(server.name, speaker.songPlace, player)
    }

    // ---- Paused, and music that comes from the phone ----

    @Test fun aPlacePickedWhilePausedPlaysFromThere() = onEveryServer { server, _ ->
        listOf("flac", "mp3").forEach { type ->
            listOf(Jumps.AFTER_A_WHILE, Jumps.ONLY_PLAYING).forEach { jumps ->
                forget()
                val speaker = TestSpeaker(now, LENGTH)
                val what = "${server.name}, $type, $jumps"
                val player = playing(server, speaker, type)
                speaker.jumps = jumps
                player.pause()
                pass(2_000)
                player.seekTo(79_000)
                pass(4_000)
                assertEquals(what, 79_000, player.currentPosition)
                assertFalse(what, player.isPlaying)
                assertNotEquals("$what: still quiet", "PLAYING", speaker.state)
                // One the server starts there is only sent when it plays on; in a file the device goes there already.
                assertEquals(what, if (type == "flac") listOf("pause") else listOf("pause", "jump 79"), speaker.asked)
                player.play()
                pass(8_000)
                assertTrue(what, player.isPlaying)
                assertAt(what, speaker.songPlace, player)
                assertTrue("$what: ${speaker.songPlace}", speaker.songPlace in 79_000..88_000)
            }
        }
    }

    @Test fun musicFromThePhoneCarriesOnWhereItWas() = onEveryServer { server, _ ->
        listOf("flac", "mp3").forEach { type ->
            listOf(Jumps.AFTER_A_WHILE, Jumps.ONLY_PLAYING, Jumps.IGNORES).forEach { jumps ->
                forget()
                val speaker = TestSpeaker(now, LENGTH).also { it.jumps = jumps }
                val what = "${server.name}, $type, $jumps"
                val player = player(server, speaker)
                player.setMediaItems(items(server, type), 1, 60_000)
                player.playWhenReady = true
                player.prepare()
                pass(12_500)
                assertEquals(what, 1, player.currentMediaItemIndex)
                assertTrue(what, player.isPlaying)
                assertAt(what, speaker.songPlace, player)
                if (type == "flac" || jumps != Jumps.IGNORES) assertTrue("$what: ${speaker.songPlace}", speaker.songPlace in 60_000..73_000)
            }
        }
    }

    /** The place picked while paused stays, whatever happens to the queue round the song. */
    @Test fun aPlacePickedWhilePausedOutlivesAQueueChange() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        player.seekToNextMediaItem()
        pass(5_000)
        player.pause()
        player.seekTo(79_000)
        player.removeMediaItem(0)
        player.addMediaItem(0, items(server, "flac")[0])
        player.moveMediaItem(1, 2)
        pass(3_000)
        assertEquals(server.name, 79_000, player.currentPosition)
        player.play()
        pass(4_000)
        assertEquals("${server.name}: ${speaker.asked}", "load 79", speaker.asked.last { it.startsWith("load") })
        assertAt(server.name, speaker.songPlace, player)
    }

    /** Some devices always say 0:00:00: nothing to wait for, so a jump doesn't look stuck. */
    @Test fun aDeviceThatNeverTellsItsPlaceIsTakenAtItsWord() = onEveryServer { server, speaker ->
        speaker.tellsPlace = false
        val player = playing(server, speaker, "mp3")
        assertAt("${server.name}: the phone counts by itself", speaker.songPlace, player, within = 2_000)
        player.seekTo(79_000)
        pass(1_500)
        assertTrue(server.name, player.isPlaying)
        assertEquals(server.name, listOf("jump 79"), speaker.asked)
        pass(10_000)
        assertAt(server.name, speaker.songPlace, player, within = 4_000)
    }

    @Test fun aStopWhenPlayingOnAfterAPauseIsNotTheSongsEnd() = onEveryServer { server, speaker ->
        val player = playing(server, speaker, playedMs = 60_000)
        player.pause()
        pass(5_000)
        speaker.hiccupMs = 2_500
        player.play()
        pass(3_500)
        assertEquals("${server.name}: the same song", 0, player.currentMediaItemIndex)
        pass(3_000)
        assertEquals(server.name, 0, player.currentMediaItemIndex)
        assertAt(server.name, speaker.songPlace, player)
    }

    // ---- From one song to the next ----

    @Test fun aSongThatEndsGoesOnToTheNext() = onEveryServer { server, speaker ->
        val player = playing(server, speaker, playedMs = LENGTH - 2_000)
        assertEquals(server.name, 0, player.currentMediaItemIndex)
        pass(5_000)
        assertEquals(server.name, 1, player.currentMediaItemIndex)
        assertEquals(server.name, listOf("load 0", "play"), speaker.asked)
        pass(LENGTH * 2 + 10_000)
        assertEquals("${server.name}: the last one ends the queue", Player.STATE_ENDED, player.playbackState)
    }

    /** A speaker that stops for a moment as a song starts skipped it: two songs on for one tap on Next. */
    @Test fun aStopJustAfterASongStartedIsNotItsEnd() = onEveryServer { server, _ ->
        // At any moment between two looks at the speaker.
        (0L until 1_000L step 125).forEach { later ->
            forget()
            val speaker = TestSpeaker(now, LENGTH)
            val player = playing(server, speaker, playedMs = 15_000 + later)
            speaker.hiccupMs = 1_500
            player.seekToNextMediaItem()
            pass(4_000)
            assertEquals("${server.name}, $later: one song on", 1, player.currentMediaItemIndex)
            pass(3_000)
            assertEquals("${server.name}, $later", 1, player.currentMediaItemIndex)
            assertAt("${server.name}, $later", speaker.songPlace, player)
        }
    }

    /** A slow device goes on telling of the song before, a moment after it got the next. */
    @Test fun wordOfTheSongBeforeIsNotAboutThisOne() = onEveryServer { server, speaker ->
        val player = playing(server, speaker, playedMs = 60_000)
        speaker.oldNewsMs = 2_000
        speaker.startMs = 3_000
        player.seekToNextMediaItem()
        repeat(8) {
            pass(500)
            assertEquals(server.name, 1, player.currentMediaItemIndex)
            assertTrue("${server.name}: not the old song's place, ${player.currentPosition}", player.currentPosition < 10_000)
        }
        pass(5_000)
        assertAt(server.name, speaker.songPlace, player)
    }

    @Test fun aNewListWhilePlayingStartsAtItsFirstSong() = onEveryServer { server, _ ->
        // At any moment, also while the speaker is being asked where it is.
        (0L until 1_100L step 15).forEach { later ->
            forget()
            val speaker = TestSpeaker(now, LENGTH)
            val player = playing(server, speaker, playedMs = 20_000 + later)
            val other = items(server, "flac").reversed()
            player.setMediaItems(other, 0, 0)
            player.prepare()
            player.play()
            assertTrue("${server.name}, $later: ${player.currentPosition}", player.currentPosition < 1_000)
            pass(100)
            assertTrue("${server.name}, $later: not the old song's place, ${player.currentPosition}", player.currentPosition < 1_000)
            pass(6_000)
            assertEquals("${server.name}, $later", other[0].mediaId, player.currentMediaItem?.mediaId)
            assertAt("${server.name}, $later", speaker.songPlace, player)
        }
    }

    /** Play after a queue of one song ended did nothing: the jump back to its start went to a speaker that had stopped. */
    @Test fun aSongThatEndedPlaysAgain() = onEveryServer { server, speaker ->
        listOf("flac", "mp3").forEach { type ->
            val player = player(server, speaker)
            player.setMediaItems(items(server, type).take(1), 0, 0)
            player.prepare()
            player.play()
            pass(LENGTH + 5_000)
            assertEquals("${server.name}, $type", Player.STATE_ENDED, player.playbackState)
            player.seekTo(0, 0)
            player.play()
            pass(5_000)
            assertTrue("${server.name}, $type", player.isPlaying)
            assertAt("${server.name}, $type", speaker.songPlace, player)
        }
    }

    /** Which skips are the listener's: Siansa Beats' mixes go by them, and the log names them. */
    @Test fun onlyTheListenersOwnNextIsASkip() = onEveryServer { server, speaker ->
        val player = playing(server, speaker)
        val reasons = ArrayList<Int>()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { reasons += reason }
        })
        player.seekToNextMediaItem()
        pass(LENGTH + 5_000)
        assertEquals(server.name, 2, player.currentMediaItemIndex)
        assertEquals("${server.name}: one word for each song", 2, reasons.size)
        assertEquals("${server.name}: Next", Player.MEDIA_ITEM_TRANSITION_REASON_SEEK, reasons[0])
        assertNotEquals("${server.name}: the song's end", Player.MEDIA_ITEM_TRANSITION_REASON_SEEK, reasons[1])
    }

    private companion object {
        const val LENGTH = 253_000L
    }
}
