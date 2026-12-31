package app.siansa.playback.dlna

import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import app.siansa.data.cover
import app.siansa.log.AppLog
import app.siansa.net.MusicSource
import app.siansa.playback.CastFormats
import app.siansa.playback.Streaming
import app.siansa.playback.TvSeek
import app.siansa.playback.toSong
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * Plays the queue on a UPnP/DLNA TV or speaker. The media session drives it like the phone's own player
 * (notification, lock screen, the app), while the device fetches each song from Navidrome itself as
 * MP3 320, which every DLNA device plays, or as the original file (FLAC…) when that's turned on for the device and it
 * lists the format. It's asked every second where it is (four times a second near a
 * song's end).
 *
 * The next song is handed over ahead (SetNextAVTransportURI) so a device that supports it moves on by itself,
 * without a gap (beta testers #23). Devices that refuse it get the next song when the current one stops.
 *
 * A jump in a song the server converts starts it again from there; in an original file the device goes there itself.
 * Either way the phone waits at the new place until the device plays from it ([DlnaStart]).
 */
@OptIn(UnstableApi::class)
class DlnaPlayer(
    private val device: DlnaDevice,
    private val api: MusicSource,
    /** The time, and how a command goes to the device: a test puts a speaker of its own here. */
    private val clock: () -> Long = System::currentTimeMillis,
    private val soap: suspend (url: String, service: String, action: String, args: Array<out Pair<String, String>>) -> String =
        { url, service, action, args -> Dlna.soap(url, service, action, *args) },
) : SimpleBasePlayer(Looper.getMainLooper()) {
    /** The TV or speaker's name, for the log and the screen. */
    val name: String get() = device.name
    val deviceId: String get() = device.id

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val main = Handler(Looper.getMainLooper())
    /** Commands go to the device one at a time, in order. */
    private val commands = Mutex()

    private var items: List<MediaItem> = emptyList()
    private var index = 0
    private var playWhenReady = false
    private var state = Player.STATE_IDLE
    private var repeat = Player.REPEAT_MODE_OFF
    private var positionMs = 0L
    private var durationMs = C.TIME_UNSET
    private var playingSince = 0L
    private var volume = 50
    /** The device has reported PLAYING for the current song, so a later STOPPED means it ended. */
    private var sawPlaying = false
    private var loadedIndex = -1
    /** Counts the loads, so one that's been overtaken by a newer one is let go. */
    private var loads = 0
    /** Where the device was last asked to play the song from; null until it has the song, or when it moved on by itself. */
    private var start: DlnaStart? = null
    /** Whether the device has told a place in a song other than its beginning: some always say 0:00:00. */
    private var tellsPlace = false
    /** On its way to a place in the song: the device isn't there yet, or stopped just after. */
    private val onTheWay: Boolean get() = start?.waiting == true
    /** Where in the song the stream the device has starts: the device counts from there. 0 for a whole song. */
    private var startsAtMs = 0L
    private var failures = 0
    /** When the device last answered, to tell a slow answer from one that's gone. */
    private var lastAnswerMs = clock()
    private var poll: Job? = null
    /** The address of the song the device was given last, to notice when it moves on by itself. */
    private var currentUrl: String? = null
    /** The address it had before that, and when it got the new one: a slow device tells of the old one for a moment. */
    private var urlBefore: String? = null
    private var loadedAt = 0L
    /** The song handed to the device ahead (queue place, song id, address); null when none. */
    private var sentNext: Triple<Int, String, String>? = null
    /** Whether the device takes the next song ahead: null until it's tried. */
    private var takesNext: Boolean? = null
    private var nextSending = false

    private val available = Player.Commands.Builder()
        .addAll(
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE, Player.COMMAND_STOP, Player.COMMAND_RELEASE,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SET_REPEAT_MODE, Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA,
            Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS, Player.COMMAND_GET_DEVICE_VOLUME,
        )
        .apply {
            if (device.renderingUrl != null) {
                addAll(Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS, Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS)
            }
        }
        .build()

    private val deviceInfo = DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE).setMinVolume(0).setMaxVolume(100).build()

    init {
        device.renderingUrl?.let { url ->
            scope.launch {
                runCatching { soap(url, Upnp.RENDERING_CONTROL, "GetVolume", arrayOf("InstanceID" to "0", "Channel" to "Master")) }
                    .getOrNull()?.let { Upnp.value(it, "CurrentVolume")?.toIntOrNull() }
                    ?.let { volume = it.coerceIn(0, 100); invalidateState() }
            }
        }
    }

    override fun getState(): SimpleBasePlayer.State {
        val playlist = items.mapIndexed { i, item ->
            SimpleBasePlayer.MediaItemData.Builder("$i-${item.mediaId}")
                .setMediaItem(item)
                .setDurationUs(if (i == index && durationMs != C.TIME_UNSET) durationMs * 1000 else songDurationUs(item))
                .setIsSeekable(true)
                .build()
        }
        val shownState = when {
            playlist.isEmpty() && state != Player.STATE_ENDED -> Player.STATE_IDLE
            // On its way to another place in the song: loading, at that place.
            state == Player.STATE_READY && playWhenReady && onTheWay -> Player.STATE_BUFFERING
            else -> state
        }
        val position = if (state == Player.STATE_READY && playWhenReady && playingSince > 0) {
            SimpleBasePlayer.PositionSupplier.getExtrapolating(currentPositionNow(), 1f)
        } else {
            SimpleBasePlayer.PositionSupplier.getConstant(positionMs)
        }
        return SimpleBasePlayer.State.Builder()
            .setAvailableCommands(available)
            .setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(shownState)
            .setRepeatMode(repeat)
            .setPlaylist(playlist)
            .apply { if (playlist.isNotEmpty()) setCurrentMediaItemIndex(index.coerceIn(0, playlist.size - 1)) }
            .setContentPositionMs(position)
            .setDeviceInfo(deviceInfo)
            .setDeviceVolume(volume)
            .build()
    }

    // ---- What the session asks for ----

    override fun handleSetMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long): ListenableFuture<*> {
        items = mediaItems.toList()
        index = if (startIndex == C.INDEX_UNSET) 0 else startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        positionMs = if (startPositionMs == C.TIME_UNSET) 0L else startPositionMs
        loadedIndex = -1
        if (state != Player.STATE_IDLE) load(play = playWhenReady)
        return Futures.immediateVoidFuture()
    }

    override fun handlePrepare(): ListenableFuture<*> {
        // A song that's loading stays so until the device has it: its word about the one before isn't about this one.
        if (items.isNotEmpty() && loadedIndex != index) load(play = playWhenReady)
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        val was = this.playWhenReady
        this.playWhenReady = playWhenReady
        if (was == playWhenReady || state == Player.STATE_IDLE) return Futures.immediateVoidFuture()
        if (state == Player.STATE_ENDED && playWhenReady) {
            index = 0
            positionMs = 0
            load(play = true)
        } else if (loadedIndex != index) {
            load(play = playWhenReady)
        } else if (playWhenReady) {
            val now = clock()
            val place = start
            if (place != null && place.waiting) {
                // Picked while paused: the device goes there now.
                place.asked(now, beforeSong = place.by == DlnaStart.By.DEVICE)
            } else {
                start = DlnaStart(positionMs, now, DlnaStart.By.NOBODY)
                playingSince = now
            }
            send("Play") { transport("Play", "InstanceID" to "0", "Speed" to "1") }
        } else {
            positionMs = currentPositionNow()
            playingSince = 0
            send("Pause") { transport("Pause", "InstanceID" to "0") }
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        // Next on the last song asks for no song at all: it's left alone, as on the phone.
        if (items.isEmpty() || mediaItemIndex == C.INDEX_UNSET) return Futures.immediateVoidFuture()
        val target = mediaItemIndex.coerceIn(0, items.size - 1)
        this.positionMs = if (positionMs == C.TIME_UNSET) 0L else positionMs.coerceAtLeast(0)
        // In the song the device has, unless it's still loading or has ended.
        val inSong = target == index && state == Player.STATE_READY
        when {
            // One the server converts as it plays is started from there by the server: asked to jump in it, a device takes
            // no notice (Navidrome has no way to send it from there while it converts), or goes back to its start (#901).
            inSong && loadedIndex == index && !serverStarts(currentUrl) -> jumpOnDevice()
            // Paused: it's loaded from there when it plays on, so the device stays quiet until then. (In a file of its own the
            // device goes there while paused, and stays paused.)
            inSong && !playWhenReady -> { loadedIndex = -1; start = null }
            else -> { index = target; load(play = playWhenReady) }
        }
        return Futures.immediateVoidFuture()
    }

    /** The device goes to [positionMs] in the song it has by itself. */
    private fun jumpOnDevice() {
        val place = DlnaStart(positionMs, clock(), DlnaStart.By.DEVICE)
        start = place
        playingSince = 0
        AppLog.i("DLNA", "Jump to ${place.toMs / 1000}s on \"${device.name}\"")
        ask(place)
    }

    private fun ask(place: DlnaStart) = send("Seek") {
        // Only the newest place: a device starts over with each one it gets.
        if (start !== place) return@send
        try {
            seekDevice(place.toMs)
            place.asked(clock())
        } catch (e: IOException) {
            // Refused: back to where the device is. While paused it's asked again when it plays on.
            if (start === place && playWhenReady) start = null
            throw e
        }
    }

    private suspend fun seekDevice(toMs: Long) =
        transport("Seek", "InstanceID" to "0", "Unit" to "REL_TIME", "Target" to Upnp.time(toMs))

    override fun handleStop(): ListenableFuture<*> {
        positionMs = currentPositionNow()
        playWhenReady = false
        playingSince = 0
        state = Player.STATE_IDLE
        loadedIndex = -1
        loads++
        start = null
        sentNext = null
        poll?.cancel()
        send("Stop") { transport("Stop", "InstanceID" to "0") }
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> {
        poll?.cancel()
        loads++
        val transportUrl = device.transportUrl
        // Stopping the TV is sent even though this player is going away.
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { soap(transportUrl, Upnp.AV_TRANSPORT, "Stop", arrayOf("InstanceID" to "0")) }
        }
        scope.cancel()
        return Futures.immediateVoidFuture()
    }

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
        repeat = repeatMode
        return Futures.immediateVoidFuture()
    }

    override fun handleAddMediaItems(index: Int, mediaItems: MutableList<MediaItem>): ListenableFuture<*> {
        val at = index.coerceIn(0, items.size)
        items = items.toMutableList().apply { addAll(at, mediaItems) }
        if (items.size == mediaItems.size) {
            // Added to an empty queue: starts from the first.
            this.index = 0
            loadedIndex = -1
        } else if (at <= this.index) {
            this.index += mediaItems.size
            if (loadedIndex >= 0) loadedIndex += mediaItems.size
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int): ListenableFuture<*> {
        val removed = toIndex - fromIndex
        val wasCurrent = index in fromIndex until toIndex
        items = items.toMutableList().apply { subList(fromIndex, toIndex).clear() }
        when {
            items.isEmpty() -> {
                index = 0
                state = Player.STATE_ENDED
                playingSince = 0
                loadedIndex = -1
                loads++
                start = null
                send("Stop") { transport("Stop", "InstanceID" to "0") }
            }
            wasCurrent -> {
                index = fromIndex.coerceAtMost(items.size - 1)
                positionMs = 0
                load(play = playWhenReady)
            }
            index >= toIndex -> {
                val loaded = loadedIndex == index
                index -= removed
                loadedIndex = if (loaded) index else -1
            }
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleMoveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int): ListenableFuture<*> {
        val current = items.getOrNull(index)
        val list = items.toMutableList()
        val moving = list.subList(fromIndex, toIndex).toList()
        list.subList(fromIndex, toIndex).clear()
        list.addAll(newIndex.coerceIn(0, list.size), moving)
        items = list
        // The same song keeps playing; only its place in the queue changed.
        val at = list.indexOfFirst { it === current }
        if (at >= 0) {
            if (loadedIndex == index) loadedIndex = at
            index = at
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleReplaceMediaItems(fromIndex: Int, toIndex: Int, mediaItems: MutableList<MediaItem>): ListenableFuture<*> {
        val list = items.toMutableList()
        list.subList(fromIndex, toIndex).clear()
        list.addAll(fromIndex, mediaItems)
        items = list
        index = index.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        return Futures.immediateVoidFuture()
    }

    override fun handleSetDeviceVolume(deviceVolume: Int, flags: Int): ListenableFuture<*> {
        setVolume(deviceVolume)
        return Futures.immediateVoidFuture()
    }

    override fun handleIncreaseDeviceVolume(flags: Int): ListenableFuture<*> {
        setVolume(volume + VOLUME_STEP)
        return Futures.immediateVoidFuture()
    }

    override fun handleDecreaseDeviceVolume(flags: Int): ListenableFuture<*> {
        setVolume(volume - VOLUME_STEP)
        return Futures.immediateVoidFuture()
    }

    // ---- Talking to the device ----

    /**
     * Sends the current song to the device and, when [play], starts it at [positionMs]. [stopFirst] is false
     * when the device has just stopped by itself at a song's end, which saves a round trip. [again] is the second try,
     * when the device didn't take the song or didn't play it from there.
     */
    private fun load(play: Boolean, stopFirst: Boolean = true, again: Boolean = false) {
        val item = items.getOrNull(index) ?: return
        val turn = ++loads
        val startAt = DlnaStart.startAt(positionMs, item.toSong().durationSec * 1000L)
        positionMs = startAt
        loadedIndex = index
        sawPlaying = false
        durationMs = C.TIME_UNSET
        playingSince = 0
        start = null
        state = Player.STATE_BUFFERING
        AppLog.i("DLNA", "Song ${item.mediaId} on \"${device.name}\"" + if (startAt > 0) " from ${startAt / 1000}s" else "")
        // A new song replaces what the device had queued after the old one.
        sentNext = null
        send("Load") {
            // Another song or place was picked before this one's turn came, or while the device or the server answered: the
            // newest does the rest, so the device doesn't start this one first.
            if (turn != loads) return@send
            val stream = streamFor(item, startAt)
            if (turn != loads) return@send
            val before = currentUrl
            currentUrl = stream.url
            startsAtMs = stream.startsAtMs
            val by = when {
                startAt == 0L -> DlnaStart.By.NOBODY
                stream.startsAtMs > 0 -> DlnaStart.By.SERVER
                else -> DlnaStart.By.DEVICE
            }
            try {
                // Some devices refuse a new song while one plays.
                if (stopFirst) runCatching { transport("Stop", "InstanceID" to "0") }
                if (turn != loads) return@send
                transport("SetAVTransportURI", "InstanceID" to "0", "CurrentURI" to stream.url, "CurrentURIMetaData" to stream.metadata)
                // Many devices don't take a place before the song plays: it's asked for again then.
                if (by == DlnaStart.By.DEVICE) runCatching { seekDevice(startAt) }
                if (turn != loads) return@send
                if (play) transport("Play", "InstanceID" to "0", "Speed" to "1")
            } catch (e: IOException) {
                val why = "it refused the song (${e.message})"
                // Refused from part-way in, or as Opus: the whole song, or MP3, from now on, and this song again.
                if (DlnaQueue.refusedSong(e.message) && if (by == DlnaStart.By.SERVER) partWayFailedNow(why) else isOpus(stream.url) && opusFailedNow(why)) {
                    loadAgain(turn, afterMs = 0, again = false)
                    return@send
                }
                // Another reason (no answer on busy Wi-Fi, say): once more, or the music would stay silent.
                if (!again) loadAgain(turn, RETRY_MS, again = true)
                throw e
            }
            if (turn == loads) {
                val now = clock()
                start = DlnaStart(startAt, now, by, again).apply { asked(now, beforeSong = by == DlnaStart.By.DEVICE) }
                state = Player.STATE_READY
                playingSince = if (play && by == DlnaStart.By.NOBODY) now else 0
                urlBefore = before
                loadedAt = now
                Dlna.connected()
            }
        }
        startPolling()
    }

    /** Sends the song once more, unless something else was loaded after [turn]. */
    private fun loadAgain(turn: Int, afterMs: Long, again: Boolean) {
        main.postDelayed({
            if (turn == loads) {
                load(play = playWhenReady, again = again)
                invalidateState()
            }
        }, afterMs)
    }

    /** What the device gets for a song: its address and DIDL description, and where in the song it starts. */
    private class Stream(val url: String, val metadata: String, val startsAtMs: Long)

    /** Whether a jump in the song at [url] is the server's: it converts the song, and the device plays one from part-way in. */
    private fun serverStarts(url: String?): Boolean = TvSeek.isConversion(url) && Dlna.partWay[device.id] != false

    /**
     * The address the device gets for [item] and its DIDL description: the original file when that's turned on
     * for this device (the cog in the device list) and it lists the file's format (beta testers #23), else Opus 320 in
     * Ogg when it lists Opus and hasn't failed to play it, else MP3 320 (issue #114). A converted song is started
     * [fromMs] in by the server; an original file is always whole.
     */
    private suspend fun streamFor(item: MediaItem, fromMs: Long = 0): Stream {
        val song = item.toSong()
        val raw = api.streamUrl(item.mediaId)
        // From part-way in the file's type has to be known: asked for an MP3 as MP3, a server sends it from its beginning.
        if (fromMs > 0 && CastFormats.suffixOf(song) == null) CastFormats.learn(api, listOf(song))
        val suffix = CastFormats.suffixOf(song)
        var url = Streaming.forCast(Uri.parse(raw), suffix).toString()
        var mime = Streaming.CAST_MIME
        val opus = Streaming.forCastOpus(Uri.parse(raw), suffix).toString()
        if (DlnaFormats.takesOpus(device.formats) && device.id !in Dlna.opusFailed && opus != raw) {
            url = opus
            mime = Streaming.CAST_OPUS_MIME
            if (loggedOriginal.add("opus")) AppLog.i("DLNA", "\"${device.name}\" lists Opus: songs that are converted go as Opus 320")
        }
        if (device.id in Dlna.original.value) {
            val type = Dlna.originalType(item.mediaId, raw, suffix) { api.songDetails(item.mediaId).codec }
            if (type != null && DlnaFormats.accepts(device.formats, type)) {
                url = raw
                mime = type
                if (loggedOriginal.add(type)) AppLog.i("DLNA", "\"${device.name}\" gets original files ($type)")
            } else if (loggedOriginal.add("no:$type")) {
                AppLog.i("DLNA", "\"${device.name}\" doesn't list ${type ?: "the file's format"}: MP3 320 instead")
            }
        }
        val startsAt = if (fromMs > 0 && suffix != null && serverStarts(url)) fromMs / 1000 * 1000 else 0L
        if (startsAt > 0) url = Streaming.startingAt(Uri.parse(url), startsAt).toString()
        val cover = song.cover?.let { api.coverUrl(it, COVER_PX) }
        // The length given is what's left of the song.
        val length = if (song.durationSec > 0) (song.durationSec - (startsAt / 1000).toInt()).coerceAtLeast(1) else 0
        return Stream(url, Upnp.didl(item.mediaId, song.title, song.artist, song.album, url, mime, length, cover), startsAt)
    }

    private fun isOpus(url: String?): Boolean = url != null && Streaming.formatOf(Uri.parse(url)) == "opus"

    /** The device can't play Opus: MP3 320 for it from now on (this app run). True the first time. */
    private fun opusFailedNow(why: String): Boolean {
        if (!Dlna.opusFailed.add(device.id)) return false
        AppLog.w("DLNA", "\"${device.name}\" didn't play Opus ($why): MP3 320 from now on")
        return true
    }

    /**
     * The device doesn't play a song started part-way in by the server: it gets whole songs from now on (this app run) and
     * jumps in them itself. False when it has played one before: this once was something else.
     */
    private fun partWayFailedNow(why: String): Boolean {
        if (Dlna.partWay.putIfAbsent(device.id, false) != null) return false
        AppLog.w("DLNA", "\"${device.name}\" didn't play a song started part-way in ($why): it jumps by itself from now on")
        return true
    }

    /** Formats already logged, so each shows once. */
    private val loggedOriginal = HashSet<String>()

    private fun setVolume(to: Int) {
        val url = device.renderingUrl ?: return
        volume = to.coerceIn(0, 100)
        val v = volume
        send("Volume") { soap(url, Upnp.RENDERING_CONTROL, "SetVolume", arrayOf("InstanceID" to "0", "Channel" to "Master", "DesiredVolume" to "$v")) }
    }

    private suspend fun transport(action: String, vararg args: Pair<String, String>): String =
        soap(device.transportUrl, Upnp.AV_TRANSPORT, action, args)

    /**
     * Runs a command on the device in order with the others, then refreshes what the session shows. What the session asks
     * for shows by itself: refreshing it here, before that's done, told a tap on Next as a new list, so it didn't count
     * as a skip.
     */
    private fun send(what: String, block: suspend () -> Unit) {
        scope.launch {
            try {
                commands.withLock { block() }
                answered()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLog.w("DLNA", "$what on \"${device.name}\" failed: ${e.message}")
                failed(e.message ?: e.javaClass.simpleName)
            }
            invalidateState()
        }
    }

    /** Asks the device every second what it's doing; moves to the next song when one ends. */
    private fun startPolling() {
        if (poll?.isActive == true) return
        poll = scope.launch {
            while (isActive) {
                delay(DlnaQueue.pollDelayMs(state == Player.STATE_READY && playWhenReady && playingSince > 0, currentPositionNow(), songMs(), onTheWay && playWhenReady))
                if (state == Player.STATE_IDLE) continue
                val result = runCatching {
                    commands.withLock {
                        val info = transport("GetTransportInfo", "InstanceID" to "0")
                        val position = transport("GetPositionInfo", "InstanceID" to "0")
                        Upnp.value(info, "CurrentTransportState") to position
                    }
                }
                val answer = result.getOrNull()
                if (answer == null) {
                    val e = result.exceptionOrNull()
                    failed(e?.message ?: e?.javaClass?.simpleName ?: "no answer")
                } else {
                    answered()
                    val (transportState, position) = answer
                    onStatus(
                        transportState,
                        Upnp.parseTime(Upnp.value(position, "RelTime")),
                        Upnp.parseTime(Upnp.value(position, "TrackDuration")),
                        Upnp.value(position, "TrackURI"),
                    )
                }
            }
        }
    }

    private fun onStatus(transportState: String?, relMs: Long?, trackMs: Long?, trackUri: String?) {
        if (relMs != null && relMs > 0) tellsPlace = true
        if (loadedIndex != index || state == Player.STATE_BUFFERING) return
        if (movedOnByItself(trackUri, relMs, trackMs)) return
        val now = clock()
        // Just after a load some devices still tell of what they had before it.
        if (now - loadedAt < OLD_NEWS_MS && !DlnaQueue.sameStream(trackUri, currentUrl) && DlnaQueue.sameStream(trackUri, urlBefore)) return
        // Of a song started part-way in the device knows what's left: its length comes from the library.
        if (startsAtMs == 0L) trackMs?.takeIf { it > 0 }?.let { durationMs = it }
        if (!isThere(transportState, relMs, now)) {
            invalidateState()
            return
        }
        val at = placeOf(relMs, now) ?: currentPositionNow()
        when (transportState) {
            "PLAYING" -> {
                sawPlaying = true
                positionMs = at
                playingSince = now
                state = Player.STATE_READY
                queueNext()
            }
            "PAUSED_PLAYBACK" -> {
                positionMs = at
                playingSince = 0
            }
            "STOPPED", "NO_MEDIA_PRESENT" -> if (!sawPlaying && playWhenReady && isOpus(currentUrl) &&
                now - loadedAt > OPUS_START_MS && opusFailedNow("it stopped without playing the song")
            ) {
                // Never got going as Opus (a device whose Ogg is Vorbis only): MP3 from now on, and this song again.
                load(play = true)
            } else if (sawPlaying && playWhenReady) {
                // The song ended on the device and it didn't move on by itself: on to the next one.
                sawPlaying = false
                AppLog.i("DLNA", "\"${device.name}\" stopped at ${currentPositionNow() / 1000}s of ${songMs() / 1000}s: the song is over")
                if (sentNext != null) AppLog.i("DLNA", "\"${device.name}\" stopped instead of playing the next song it was given")
                next()
                return
            }
        }
        invalidateState()
    }

    /**
     * Where in the song the device says it is; null when it doesn't tell. Some always say 0:00:00, or do in a song sent
     * without its length, as one started part-way in is: the phone counts on by itself then.
     */
    private fun placeOf(relMs: Long?, now: Long): Long? =
        relMs?.takeIf { it > 0 || (tellsPlace && (start?.playedMs(now) ?: 0) < STILL_AT_ZERO_MS) }?.let { startsAtMs + it }

    /**
     * Whether to go by what the device says ([DlnaStart]): false while it's on its way to the place it was asked to play
     * from, or was sent the song or the place once more.
     */
    private fun isThere(transportState: String?, relMs: Long?, now: Long): Boolean {
        val place = start ?: return true
        val wasThere = place.there
        val at = "${place.toMs / 1000}s"
        when (place.step(transportState, relMs, songMs(), playWhenReady, now, tellsPlace)) {
            DlnaStart.Step.FOLLOW -> {
                if (!wasThere && place.there && place.by != DlnaStart.By.NOBODY) AppLog.i("DLNA", "\"${device.name}\" plays from $at, ${place.tookMs(now)} ms after it was asked")
                if (place.by == DlnaStart.By.SERVER && place.settled(now)) Dlna.partWay[device.id] = true
                return true
            }
            DlnaStart.Step.WAIT -> {
                positionMs = currentPositionNow()
                playingSince = 0
            }
            DlnaStart.Step.ASK_AGAIN -> {
                AppLog.i("DLNA", "\"${device.name}\" started the song from its beginning: asked for $at again")
                ask(place)
            }
            DlnaStart.Step.LOAD_AGAIN -> {
                AppLog.w("DLNA", "\"${device.name}\" doesn't play from $at ($transportState, ${place.tookMs(now)} ms after it was asked): the song is sent again")
                if (place.by == DlnaStart.By.SERVER) partWayFailedNow("$transportState")
                positionMs = if (wasThere && place.toMs > 0) currentPositionNow() else place.toMs
                load(play = true, again = true)
            }
            DlnaStart.Step.GIVE_UP -> {
                AppLog.w("DLNA", "\"${device.name}\" didn't go to $at: it's at ${relMs?.let { (startsAtMs + it) / 1000 }}s ($transportState)")
                start = null
                return true
            }
        }
        return false
    }

    private fun next() {
        val nextIndex = DlnaQueue.nextIndex(index, items.size, repeat)
        if (nextIndex < 0) {
            state = Player.STATE_ENDED
            playingSince = 0
            positionMs = 0
            invalidateState()
            return
        }
        index = nextIndex
        positionMs = 0
        load(play = true, stopFirst = false)
        invalidateState()
    }

    /**
     * The device started the song it was given ahead: the app follows without sending anything. Returns
     * true when that happened.
     */
    private fun movedOnByItself(trackUri: String?, relMs: Long?, trackMs: Long?): Boolean {
        val (nextIndex, nextId, nextUrl) = sentNext ?: return false
        if (!DlnaQueue.sameStream(trackUri, nextUrl) || DlnaQueue.sameStream(trackUri, currentUrl)) return false
        // The queue may have changed since: follow the song, wherever it is now.
        val at = if (items.getOrNull(nextIndex)?.mediaId == nextId) nextIndex else items.indexOfFirst { it.mediaId == nextId }
        sentNext = null
        currentUrl = nextUrl
        if (at < 0) {
            // Removed from the queue meanwhile: play what's now next instead.
            AppLog.i("DLNA", "\"${device.name}\" moved on to a song no longer in the queue")
            next()
            return true
        }
        AppLog.i("DLNA", "Song $nextId on \"${device.name}\", without a gap")
        start = null
        startsAtMs = 0
        index = at
        loadedIndex = at
        positionMs = relMs ?: 0L
        durationMs = trackMs?.takeIf { it > 0 } ?: C.TIME_UNSET
        sawPlaying = true
        playingSince = clock()
        state = Player.STATE_READY
        invalidateState()
        return true
    }

    /**
     * Hands the device the song after this one, so it can start it without a gap; again when the queue or
     * repeat changed which song that is, and an empty one when the queue ends here.
     */
    private fun queueNext() {
        if (takesNext == false || nextSending || !playWhenReady) return
        // Repeating one song: the same address twice can't be told apart, so it's sent again at the end instead.
        val nextIndex = if (repeat == Player.REPEAT_MODE_ONE) -1 else DlnaQueue.nextIndex(index, items.size, repeat)
        val item = items.getOrNull(nextIndex)
        val sent = sentNext
        if (item == null) {
            if (sent == null) return
            sentNext = null
            nextSending = true
            scope.launch {
                runCatching { commands.withLock { transport("SetNextAVTransportURI", "InstanceID" to "0", "NextURI" to "", "NextURIMetaData" to "") } }
                nextSending = false
            }
            return
        }
        if (sent != null && sent.first == nextIndex && sent.second == item.mediaId) return
        val forIndex = index
        nextSending = true
        scope.launch {
            var url = ""
            val result = runCatching {
                val stream = streamFor(item)
                url = stream.url
                // Repeat all on a one-song queue: the same address again, which the device can't be told apart by.
                if (!DlnaQueue.sameStream(stream.url, currentUrl)) {
                    commands.withLock { transport("SetNextAVTransportURI", "InstanceID" to "0", "NextURI" to stream.url, "NextURIMetaData" to stream.metadata) }
                }
            }
            nextSending = false
            if (result.isSuccess && DlnaQueue.sameStream(url, currentUrl)) return@launch
            val error = result.exceptionOrNull()
            when {
                error is kotlinx.coroutines.CancellationException -> throw error
                error == null -> {
                    if (takesNext != true) AppLog.i("DLNA", "\"${device.name}\" takes the next song ahead: songs follow without a gap")
                    takesNext = true
                    // Only kept when the device is still on the same song.
                    if (forIndex == index) sentNext = Triple(nextIndex, item.mediaId, url)
                    AppLog.d("DLNA", "Next song ${item.mediaId} handed to \"${device.name}\"")
                }
                DlnaQueue.nextRefused(error?.message) -> {
                    takesNext = false
                    AppLog.i("DLNA", "\"${device.name}\" can't take the next song ahead (${error?.message}): songs change with a short gap")
                }
                else -> AppLog.w("DLNA", "Next song to \"${device.name}\" failed: ${error?.message}")
            }
        }
    }

    private fun answered() {
        failures = 0
        lastAnswerMs = clock()
    }

    private fun failed(why: String) {
        failures++
        // A few missed answers happen on busy Wi-Fi; no answer for a while means the device is gone (issue #624).
        if (DlnaQueue.gone(failures, clock() - lastAnswerMs)) {
            poll?.cancel()
            main.post { Dlna.lost(device, why) }
        }
    }

    private fun currentPositionNow(): Long =
        if (playingSince > 0) positionMs + (clock() - playingSince) else positionMs

    /** The length of the song playing: as the device says, else from the library; 0 when neither does. */
    private fun songMs(): Long = if (durationMs > 0) durationMs else (items.getOrNull(index)?.toSong()?.durationSec ?: 0) * 1000L

    private fun songDurationUs(item: MediaItem): Long {
        val seconds = item.toSong().durationSec
        return if (seconds > 0) seconds * 1_000_000L else C.TIME_UNSET
    }

    private companion object {
        const val COVER_PX = 800
        const val VOLUME_STEP = 5
        /** A device that hasn't started an Opus song this long after getting it can't play Opus. */
        const val OPUS_START_MS = 8_000L
        /** How long after a load a device may still tell of what it had before. */
        const val OLD_NEWS_MS = 5_000L
        /** A song the device didn't answer for is sent once more after this long. */
        const val RETRY_MS = 1_000L
        /** A device that has played this long and still says 0:00:00 doesn't tell where it is. */
        const val STILL_AT_ZERO_MS = 3_000L
    }
}
