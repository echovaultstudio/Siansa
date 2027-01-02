package app.siansa.playback

import android.os.Handler
import android.os.SystemClock
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import app.siansa.data.OutsideMedia
import app.siansa.log.AppLog
import kotlin.math.abs

/** What stopped a song, by what can be done about it. */
internal enum class Stop {
    /** Nothing answered: the connection or the server may come back, so the song waits for it. */
    CONNECTION,

    /** The song itself: it isn't there, or its file can't be read. Trying again rarely helps. */
    SONG,

    /** Anything else (a server error, the sound output): worth a few tries. */
    OTHER,
}

/** Whether [http] is a proxy's word that the server behind it doesn't answer. */
private fun behindProxy(http: Int?) = http in 502..504

/** The [Stop] for a playback error's [code], and the server's answer ([http]) when it gave one. */
internal fun stopOf(code: Int?, http: Int?): Stop = when {
    code == null -> Stop.OTHER
    // The proxy in front of the server answers, the server behind it doesn't: it's restarting or down.
    keepsTryingAfter(code) || behindProxy(http) -> Stop.CONNECTION
    http == 404 || http == 410 || code == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND || code in 3000..4999 -> Stop.SONG
    else -> Stop.OTHER
}

/**
 * Gets a song going that should be playing and isn't: one just chosen, or one that stopped halfway because the
 * connection went away. It looks every 2.5 s and does what fits what it finds:
 * - held back by audio focus: asks for the audio again;
 * - waiting for data and nothing new arrives: says so once it's clear nothing can (no network, or the server is
 *   gone), and restarts the download of a song just chosen from the same spot, once;
 * - stopped because nothing answers: tries again for up to [WAIT_MS], often at first and then now and then, and at
 *   once when the connection is back ([connectionBack]), and says so;
 * - stopped because of the song (or nothing comes though the server is there): after a few tries says so and goes on
 *   to the next one. After [FAILED_IN_A_ROW] songs
 *   that didn't play it stops: then it isn't the song. A song that made no sound though nothing failed
 *   (PlaybackService's progressWatch) is passed over the same way.
 *
 * All on the main thread, as the player is.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class SongRescue(
    private val handler: Handler,
    private val player: () -> Player,
    /** Only what plays on the phone itself: a TV or speaker has its own way of coming back. */
    private val onPhone: () -> Boolean,
    /** Whether the phone has no network, or the music server didn't answer the last check. */
    private val offline: () -> Boolean,
    /** Asks whether the music server is there, for [offline] to know. */
    private val checkServer: () -> Unit,
    /** Whether another app makes sound: the music doesn't come back over it. */
    private val otherSound: () -> Boolean,
    private val say: (String) -> Unit,
    /** What a song given up was played as, for the log and the reports. */
    private val playedAs: (String) -> Map<String, Any?> = { emptyMap() },
) {
    /** When the song was chosen or stopped, until its sound starts; 0 when nothing is awaited, or only more data. */
    var askedAt = 0L
        private set

    /** The next change of song is this class's own doing, not the listener's. */
    private var skipping = false
    private var watching = false
    /** Since when the watch goes on. */
    private var since = 0L
    /** The song ran out of data halfway (or was moved to a spot that isn't loaded), and the player still tries itself. */
    private var forData = false
    private var looks = 0
    /** How often the stopped song was prepared again. */
    private var prepared = 0
    private var restarted = false
    private var lastBytes = -1L
    private var saidWaiting = false
    private var waitingForConnection = false
    /** The last answer to this song came from a proxy whose server is gone. */
    private var onlyProxy = false
    private var failedInARow = 0
    private var stoppedSong: String? = null
    private var stoppedAt = 0L

    private val look = Runnable { look() }

    /** Play is being asked for by Siansa itself, to get the audio back: the listener didn't start afresh. */
    var askingAgain = false
        private set

    /** Does [ask] as Siansa's own doing: what failed so far goes on counting. */
    fun askAgain(ask: () -> Unit) {
        askingAgain = true
        try { ask() } finally { askingAgain = false }
    }

    /** Play was pressed, or a song chosen: from here on it should be audible soon. */
    fun playAsked() {
        if (!askingAgain) failedInARow = 0
        stoppedSong = null
        watch(afresh = true)
    }

    /** Another song is up; [awaited] when it isn't playing yet but should be. */
    fun songChanged(awaited: Boolean) {
        restarted = false
        stoppedSong = null
        if (awaited) watch(afresh = true) else stop()
    }

    /** Whether the change of song happening now is a failed song being passed over. Asked once per change. */
    fun tookOver(): Boolean = skipping.also { skipping = false }

    /**
     * The song really plays: it got some seconds further. That the player says it's playing isn't enough, as it says
     * so of a song stuck without a sound too, and then a whole queue of those would be passed over without an end.
     */
    fun heard() {
        failedInARow = 0
    }

    /** Sound: how long it took since the song was asked for, or null when nothing was awaited. */
    fun soundStarted(): Long? {
        val asked = askedAt
        stop()
        return if (asked == 0L) null else SystemClock.elapsedRealtime() - asked
    }

    /**
     * The song waits for data. Without a connection the player tries by itself for some seconds before it stops with
     * an error, and starts that over at every move of the seek bar: the watch begins here, so the listener hears why
     * it's quiet however often they try another spot.
     */
    fun waiting() {
        if (watching || !onPhone() || !player().playWhenReady) return
        watch(afresh = !stoppedHere(), forData = true)
    }

    /** Playback stopped with an error nothing else could put right. */
    fun failed() {
        if (!onPhone() || !player().playWhenReady || (watching && !forData)) return
        val song = player().currentMediaItem?.mediaId ?: return
        // A song that stops again where it stopped before goes on counting, or a broken spot would be tried for ever.
        val sameSpot = stoppedHere()
        stoppedSong = song
        stoppedAt = player().currentPosition
        // What was said while it waited for data isn't said again.
        val said = watching && saidWaiting
        watch(afresh = !sameSpot)
        saidWaiting = saidWaiting || said
    }

    private fun stoppedHere(): Boolean =
        stoppedSong != null && player().currentMediaItem?.mediaId == stoppedSong && abs(player().currentPosition - stoppedAt) < SAME_SPOT_MS

    /** The phone has a connection again: a song waiting for it is tried at once. */
    fun connectionBack() {
        if (!watching || !waitingForConnection || !stillAwaited() || player().playbackState != Player.STATE_IDLE) return
        if (yieldsToOtherSound()) return
        AppLog.i("Player", "The connection is back; carrying on with ${player().currentMediaItem?.mediaId}")
        // Often again from here: the first try can come a moment too early.
        looks = SAY_AFTER
        handler.removeCallbacks(look)
        handler.postDelayed(look, LOOK_MS)
        prepared++
        player().prepare()
    }

    fun stop() {
        handler.removeCallbacks(look)
        watching = false
        waitingForConnection = false
        askedAt = 0L
    }

    private fun watch(afresh: Boolean, forData: Boolean = false) {
        if (!onPhone()) return
        since = SystemClock.elapsedRealtime()
        this.forData = forData
        // More data isn't a start: it has no time to first sound, and doesn't take the audio back from another app.
        askedAt = if (forData) 0L else since
        if (afresh) {
            looks = 0
            prepared = 0
            saidWaiting = false
            onlyProxy = false
        }
        waitingForConnection = false
        lastBytes = StreamStats.totalBytes()
        watching = true
        handler.removeCallbacks(look)
        handler.postDelayed(look, LOOK_MS)
    }

    private fun stillAwaited(): Boolean = player().let { it.playWhenReady && !it.isPlaying && it.mediaItemCount > 0 && it.playbackState != Player.STATE_ENDED }

    private fun look() {
        val player = player()
        val id = player.currentMediaItem?.mediaId
        // A song that has its data again but is held back, by a spoken direction say, isn't a start that needs the audio.
        if (id == null || !stillAwaited() || (forData && player.playbackState == Player.STATE_READY)) {
            watching = false
            return
        }
        val waited = SystemClock.elapsedRealtime() - since
        val loaded = "${player.bufferedPosition / 1000.0}s loaded"
        // Not a decoder that got stuck with the song's next seconds at hand.
        val noData = player.playbackState == Player.STATE_BUFFERING && StreamStats.totalBytes() == lastBytes &&
            player.totalBufferedDuration < NO_DATA_MS
        if (noData && !OutsideMedia.isOutside(id)) if (offline()) sayWaiting() else checkServer()
        when {
            player.playbackState == Player.STATE_READY && player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE -> {
                AppLog.w("Player", "Song $id ready but held back (reason ${player.playbackSuppressionReason}) after ${waited}ms; asking for the audio again")
                askAgain {
                    player.pause()
                    player.play()
                }
                // Asking again started a new watch.
                return
            }
            player.playbackState == Player.STATE_IDLE -> if (!tryAgain(player, id, waited)) return
            // Only when nothing at all has arrived since the last look (a big FLAC can be arriving
            // for a while before the player counts any of it as buffered), and once per song.
            player.playbackState == Player.STATE_BUFFERING && lastBytes >= 0 && StreamStats.totalBytes() == lastBytes && !restarted && !forData -> {
                restarted = true
                AppLog.w("Player", "Song $id waiting ${waited}ms and no data arrived in the last 2.5 s ($loaded); restarting its download")
                player.seekTo(player.currentMediaItemIndex, player.currentPosition)
            }
            else -> AppLog.i("Player", "Song $id not playing yet after ${waited}ms (state ${player.playbackState}, $loaded)")
        }
        lastBytes = StreamStats.totalBytes()
        looks++
        when {
            // An error from here on starts a new watch ([failed]). Offline it goes on: the seek bar puts that error off.
            !waitingForConnection && looks >= TRIES && !(noData && offline()) -> watching = false
            waitingForConnection && looks >= NETWORK_RESCUES -> handler.postDelayed(look, SLOW_LOOK_MS)
            else -> handler.postDelayed(look, LOOK_MS)
        }
    }

    /** The player stopped with an error: prepares the song again, or gives it up (false: nothing left to look at). */
    private fun tryAgain(player: Player, id: String, waited: Long): Boolean {
        val error = player.playerError
        val http = httpStatus(error)
        val stop = stopOf(error?.errorCode, http)
        // Kept while later tries get no answer at all: that doesn't say the server behind the proxy is back.
        if (http != null) onlyProxy = behindProxy(http)
        // A station or episode whose own address is dead, with the connection fine, isn't waited for.
        waitingForConnection = stop == Stop.CONNECTION && (!OutsideMedia.isOutside(id) || offline())
        val name = error?.errorCodeName ?: "no error"
        if (waitingForConnection) {
            if (looks == 0) checkServer()
            if (looks >= SAY_AFTER && yieldsToOtherSound()) return false
            if (waited >= WAIT_MS) {
                AppLog.w("Player", "Song $id: nothing answered for ${waited / 1000}s ($name); stopping")
                giveUp(player)
                return false
            }
            // The server is there and still nothing of this song comes: it isn't the connection. Not when only the proxy in
            // front of it answers, which the check takes for the server.
            if (looks >= NETWORK_RESCUES && !offline() && !onlyProxy) {
                passOver(why(error))
                return false
            }
            if (looks >= SAY_AFTER || offline()) sayWaiting()
        } else if (looks >= if (stop == Stop.SONG) SONG_TRIES else TRIES - 1) {
            passOver(why(error))
            return false
        }
        AppLog.w("Player", "Song $id stopped ($name) after ${waited}ms; preparing it again")
        prepared++
        player.prepare()
        return true
    }

    private fun why(error: PlaybackException?) =
        GivenUp.after(error, listOfNotNull("restart_download".takeIf { restarted }) + List(prepared) { "prepare_again" })

    private fun sayWaiting() {
        if (saidWaiting) return
        saidWaiting = true
        say(if (offline()) "Can't reach your music server. The music goes on when it's back." else "This song isn't loading. Still trying.")
    }

    private fun yieldsToOtherSound(): Boolean {
        if (!otherSound()) return false
        AppLog.i("Player", "Another app is playing by now; the music stays stopped")
        giveUp(player())
        return true
    }

    /** The song can't be played: on to the next one, or stop when there is none or the last few all failed. */
    fun passOver(why: GivenUp) {
        val player = player()
        val id = player.currentMediaItem?.mediaId ?: return
        failedInARow++
        val title = player.currentMediaItem?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() }
        val failed = if (title != null) "Couldn't play $title" else "Couldn't play this"
        val goOn = failedInARow < FAILED_IN_A_ROW && player.hasNextMediaItem()
        val fields = mapOf("song_id" to id, "action" to if (goOn) "next_song" else "stop", "reason" to why.reason) + why.fields + playedAs(id)
        val tried = why.fields["tried"]?.let { "; tried: $it" }.orEmpty()
        AppLog.w("Player", "Giving up on $id: ${why.words}$tried. $failedInARow in a row; ${if (goOn) "on to the next" else "stopping"}",
            event = why.event, fields = fields.filterValues { it != null })
        if (!goOn) {
            say(if (failedInARow >= FAILED_IN_A_ROW) "Couldn't play the last $failedInARow songs, so the music stopped." else "$failed.")
            giveUp(player)
            return
        }
        say("$failed. Playing the next one.")
        stop()
        skipping = true
        player.seekToNextMediaItem()
        player.prepare()
    }

    /** Really stopped, not still meant to play: nothing starts by itself any more, and Play tries again. */
    private fun giveUp(player: Player) {
        stop()
        player.pause()
    }

    companion object {
        const val LOOK_MS = 2_500L
        /** Between tries once nothing has answered for about two minutes ([NETWORK_RESCUES]). */
        const val SLOW_LOOK_MS = 20_000L
        /** How long a song waits for the connection: as long as Android keeps a stopped player going. */
        const val WAIT_MS = 10 * 60_000L
        const val TRIES = 5
        const val SONG_TRIES = 1
        /**
         * Looks before it's said that nothing comes while the server seems to be there: a short gap needs no message.
         * Without a network, or once a check found the server gone, the first look says so.
         */
        const val SAY_AFTER = 3
        const val FAILED_IN_A_ROW = 3
        /** Less than this loaded ahead is a song waiting for its data. */
        const val NO_DATA_MS = 1_000L
        const val SAME_SPOT_MS = 10_000L
    }
}
