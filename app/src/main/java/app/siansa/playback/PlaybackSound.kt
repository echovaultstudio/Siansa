@file:OptIn(UnstableApi::class)

package app.siansa.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.siansa.log.AppLog
import app.siansa.mix.ContinuousMode

/*
 * How the service looks after the sound of what plays: Untouched playback and DJ mixes, the volume and the
 * sleep timer's fade.
 * Parts of [PlaybackService], kept in a file of their own (issue #1999): they read and change the service's own state.
 */

/**
 * Untouched playback was switched: the player lets go of its sink and takes it up again, which is when the sink
 * changes its way out ([app.siansa.playback.engine.SwitchSink]). The song carries on from where it was after a
 * short pause; a fade under way is given up first, as nothing can be blended on the phone's own output.
 */
internal fun PlaybackService.onSoundPathChanged() {
    val switch = soundSwitch ?: return
    val want = graph.settings.current.untouchedNow
    if (switch.isDirect == want) return
    crossfader?.cancel("Untouched playback was switched " + if (want) "on" else "off")
    if (exo.playbackState == Player.STATE_IDLE) {
        // Nothing prepared, so the player holds no sink: it changes here, and the next song starts on it.
        switch.reset()
        return
    }
    AppLog.i("Player", "Untouched playback ${if (want) "on" else "off"}: the song starts again where it is, at ${exo.currentPosition} ms")
    exo.stop()
    exo.prepare()
}

/**
 * At a change of song: Untouched playback, set aside for a DJ mix, is taken up again once what plays isn't a DJ
 * mix any more ([untouchedResumes]). The new song then starts on the phone's own output after a short pause.
 */
internal fun PlaybackService.resumeUntouchedAfterDj(player: Player) {
    if (!graph.settings.current.untouchedPaused) return
    val dj = djPlayback(player)
    if (dj) djSeenWhilePaused = true
    if (untouchedResumes(dj, djSeenWhilePaused, android.os.SystemClock.elapsedRealtime() - untouchedPausedAt)) graph.settings.pauseUntouched(false)
}

/** A DJ mix plays on a TV or speaker, where its songs don't blend: a short note says so ([DjElsewhere]). */
internal fun PlaybackService.sayDjElsewhere() {
    val player = session?.player ?: return
    if (player === phone) return
    val device = playsOn() ?: Cast.deviceName()
    djElsewhere.note(device, djPlayback(player))?.let { graph.player.notice(it) }
}

/** The music came back to the phone, paused: a DJ mix started elsewhere needs Untouched playback set aside to blend here. */
internal fun PlaybackService.askForBlends() {
    if (!djElsewhere.asksOnReturn(djPlayback(phone), graph.settings.current.untouchedNow, phone.mediaItemCount)) return
    app.siansa.ui.DjNeedsBlends.then(untouched = true) { if (!graph.player.state.value.isPlaying) graph.player.togglePlay() }
}

/**
 * Whether the change coming up is DJ playback: DJ radio, songs Keep playing added in DJ mode,
 * or a DJ mix of an album or playlist, into or out of. Only then are changes beat-matched; an album or playlist
 * playing on its own never is. Keep playing in DJ mode used to count for every song, its album's too.
 */
internal fun PlaybackService.djPlayback(exo: androidx.media3.common.Player): Boolean {
    if (graph.songRadio.seed.value != null && graph.songRadio.mode == ContinuousMode.DJ) return true
    val next = exo.nextMediaItemIndex.takeIf { it != androidx.media3.common.C.INDEX_UNSET }?.let { exo.getMediaItemAt(it).mediaId }
    return listOf(exo.currentMediaItem?.mediaId, next).any { id ->
        // An album's or playlist's DJ mix blends as one (issue #965).
        graph.continuousPlay.addedForDj(id) || app.siansa.mix.AlbumDjMix.isOn(id)
    }
}

internal fun PlaybackService.applyVolume(player: Player) {
    val fade = if (player === phone || player === exo) crossfader?.level ?: 1f else 1f
    player.volume = baseVolume * sleepLevel * fade
}

/** Time left in the current song, or -1 when its length isn't known yet. */
internal fun PlaybackService.songLeftMs(player: Player): Long {
    // The server's length when the file's header is wrong (beta report 7552a06d), so fades and the timer still fit.
    val duration = songDurationMs(player.duration, player.currentMediaItem?.toSong()?.durationSec ?: 0)
    if (duration <= 0) return -1
    return (duration - player.currentPosition).coerceAtLeast(0)
}

/** Puts the volume back and lets the queue play on, after the timer has paused or been turned off. */
internal fun PlaybackService.endSleepFade(player: ExoPlayer) {
    if (player.pauseAtEndOfMediaItems) player.pauseAtEndOfMediaItems = false
    if (sleepLevel != 1f) {
        sleepLevel = 1f
        applyVolume(player)
    }
}
