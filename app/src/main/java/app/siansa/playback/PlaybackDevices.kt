@file:OptIn(UnstableApi::class)

package app.siansa.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import app.siansa.playback.dlna.Dlna
import app.siansa.playback.dlna.DlnaDevice
import app.siansa.playback.dlna.DlnaPlayer
import app.siansa.playback.dlna.LanWatch
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import app.siansa.log.AppLog
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.map

/*
 * Where the service plays: moving the queue between the phone, a Cast device and a DLNA TV or speaker, and back.
 * Parts of [PlaybackService], kept in a file of their own (issue #1999): they read and change the service's own state.
 */

/** Moves the music to the DLNA [device] picked in the app, or back to the phone when it's null. */
internal fun PlaybackService.onDlnaDevice(device: DlnaDevice?) {
    val session = session ?: return
    val old = dlnaPlayer
    if (device != null) {
        if (old?.deviceId == device.id && session.player === old) return
        // Casting to a Chromecast stops first; its music comes here instead.
        if (session.player === castPlayer) Cast.disconnect()
        val player = DlnaPlayer(device, graph.source)
        dlnaPlayer = player
        moveTo(player)
        lanWatch?.stop()
        lanWatch = LanWatch(this) { Dlna.lost(device, "the phone left the Wi-Fi") }.also { it.start() }
    } else {
        lanWatch?.stop()
        lanWatch = null
        dlnaPlayer = null
        if (old != null && session.player === old) moveTo(phone)
    }
    if (old != null && old !== dlnaPlayer) old.release()
}

/** The Cast session ended (also after being suspended, when Media3 says nothing more): back to the phone. */
internal fun PlaybackService.castEnded() {
    castSuspended = false
    handler.removeCallbacks(castGaveUp)
    if (castPlayer != null && session?.player === castPlayer) moveTo(phone)
}

/** A Cast session is on (started, resumed, or already there): the music goes to the TV unless it's there. */
internal fun PlaybackService.castAvailable(tv: TvPlayer) {
    handler.removeCallbacks(castGaveUp)
    if (session?.player === tv) return // back in touch after a moment away: the music never left the TV
    // Only one place plays at a time: a TV picked through DLNA lets go.
    Dlna.select(null)
    castStarted(tv)
}

/** A Cast session started: the TV plays the queue. */
internal fun PlaybackService.castStarted(tv: Player) {
    if (session?.player === tv) return
    if (phone.mediaItemCount == 0) AppLog.i("Cast", "Nothing playing yet: the TV shows Siansa's screen, and music goes there when it starts")
    val resume = rejoinPlay && android.os.SystemClock.elapsedRealtime() - rejoinAskedAt < REJOIN_PLAY_MS
    rejoinPlay = false
    moveTo(tv)
    // Joined again after the TV screen closed by itself: the music carries on where it was.
    if (resume) {
        AppLog.i("Cast", "Back on the TV after its screen closed: playing on")
        tv.play()
    }
}

/**
 * Moves the queue, song and position between the phone and a Cast device. Music moving to a TV
 * keeps playing; music coming back to the phone waits paused, rather than suddenly playing out loud.
 */
internal fun PlaybackService.moveTo(target: Player) {
    val session = session ?: return
    val from = session.player
    if (from === target) return
    val toCast = target !== phone
    val spot = when {
        from === castPlayer -> spotFromTv(from)
        // Hold to stop on a DLNA TV or speaker (issue #491): its queue was cleared, nothing comes back.
        from === dlnaPlayer && !toCast && StopCasting.requested -> { StopCasting.requested = false; CastSpot(emptyList(), 0, 0L) }
        else -> spotOf(from)
    }
    if (toCast) StopCasting.requested = false
    castSaved = null
    // A song with no id can't play anywhere: it would only be "Now playing" nothing (issue #114).
    val named = CastHandBack.withoutNameless(spot) { it.mediaId }
    if (named.items.size != spot.items.size) AppLog.w("Cast", "Left out ${spot.items.size - named.items.size} songs nobody could name")
    val (items, index, position) = named
    val play = toCast && from.playWhenReady
    AppLog.i(
        "Cast",
        (if (toCast) "Playing on ${(target as? DlnaPlayer)?.name ?: Cast.deviceName() ?: "a Cast device"}" else "Cast ended; music back on the phone, paused") +
            " (${items.size} songs, song ${index + 1} at ${position / 1000}s" +
            (if (target === castPlayer) ", ${CastSettings.quality.value.label}" else "") + ")",
    )
    precacheWriter?.cancel()
    precacheJob?.cancel()
    crossfader?.cancel("the music moved to another device")
    events?.let { from.removeListener(it) }
    from.stop()
    if (from === phone) exo.clearMediaItems()
    target.repeatMode = from.repeatMode
    if (items.isNotEmpty()) {
        try {
            target.setMediaItems(items, index, position)
            target.playWhenReady = play
            target.prepare()
        } catch (e: RuntimeException) {
            // Better an empty queue than the app closing.
            AppLog.e("Cast", "Couldn't move the queue (${items.size} songs, song ${index + 1})", e)
            target.clearMediaItems()
        }
    }
    events?.attach(target)
    session.player = target
    showButtons()
    if (toCast) sayDjElsewhere() else askForBlends()
}

internal fun PlaybackService.spotOf(player: Player): CastSpot<MediaItem> {
    val (items, index) = queueInPlayOrder(player)
    return CastSpot(items, index, player.currentPosition.coerceAtLeast(0L))
}

/**
 * The TV's queue, made playable on the phone. Songs the TV hands back can lack their stream address,
 * or (when the TV has already let go) be blank; those are rebuilt or taken from [castSaved].
 */
internal fun PlaybackService.spotFromTv(tv: Player): CastSpot<MediaItem> {
    val live = spotOf(tv)
    val stopped = StopCasting.requested
    StopCasting.requested = false
    // The TV plays the phone's own queue (TvPlayer), so it comes back as it is.
    val picked = CastHandBack.afterEnd(live, castSaved, stopped) { it.mediaId }
    if (stopped) AppLog.i("Cast", "Stopped with hold to stop: nothing comes back to the phone")
    when {
        stopped || picked === live -> {}
        picked === castSaved -> AppLog.w("Cast", "The TV forgot the queue while stopping; using the one saved as casting ended")
        else -> AppLog.w("Cast", "The TV forgot the queue while stopping; using the one the phone last saw on the TV (${picked.items.size} songs, song ${picked.index + 1} at ${picked.positionMs / 1000}s)")
    }
    val spot = CastHandBack.withoutNameless(picked) { it.mediaId }
    if (spot.items.size != picked.items.size) {
        AppLog.w("Cast", "Left out ${picked.items.size - spot.items.size} of the TV's ${picked.items.size} songs: neither the TV nor the phone's copy could name them")
    }
    return spot.copy(items = spot.items.map { playableOnPhone(it) })
}

internal fun PlaybackService.playableOnPhone(item: MediaItem): MediaItem {
    if (item.localConfiguration != null) return item
    return SongRegistry.get(item.mediaId)?.toMediaItem(graph.source)
        ?: item.buildUpon().setUri(graph.source.streamUrl(item.mediaId)).build()
}

/**
 * The queue in the order it will play. Cast devices can't shuffle, so a shuffled queue moves over
 * already in its shuffled order.
 */
internal fun PlaybackService.queueInPlayOrder(player: Player): Pair<List<MediaItem>, Int> {
    val count = player.mediaItemCount
    if (count == 0) return emptyList<MediaItem>() to 0
    val current = player.currentMediaItemIndex.coerceIn(0, count - 1)
    if (!player.shuffleModeEnabled) return List(count) { player.getMediaItemAt(it) } to current
    val timeline = player.currentTimeline
    val order = ArrayList<Int>(count)
    var i = timeline.getFirstWindowIndex(true)
    while (i != C.INDEX_UNSET && order.size < count) {
        order += i
        i = timeline.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
    }
    if (order.size != count) return List(count) { player.getMediaItemAt(it) } to current
    return order.map { player.getMediaItemAt(it) } to order.indexOf(current).coerceAtLeast(0)
}
