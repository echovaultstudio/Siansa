package app.siansa.playback

import android.media.AudioAttributes
import android.media.MediaPlayer
import app.siansa.log.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Thirty seconds of a song you don't have, from Discover (issue #1603; the owner, 8 Dec: "a 30-second play button on
 * each suggested artist, so you can hear them without leaving the app"). Apart from the player: a preview is never in
 * the queue, the history or a scrobble. Your music is paused for it ([pauseMusic]) and isn't started again after.
 */
class PreviewPlayer(private val pauseMusic: () -> Unit) {
    /**
     * What's being previewed: [id] says whose button shows Stop, [label] and [picture] are shown in the mini player
     * while it plays; [startedAt] (the phone's clock, ms) and [lengthMs] once it plays, for its progress line.
     */
    data class Playing(
        val id: String,
        val label: String,
        val loading: Boolean,
        val picture: String? = null,
        val startedAt: Long = 0L,
        val lengthMs: Int = 0,
    )

    private val _playing = MutableStateFlow<Playing?>(null)
    val playing: StateFlow<Playing?> = _playing.asStateFlow()
    private var player: MediaPlayer? = null

    /** Plays [url] as [id]; only sound from an https address. Whatever was previewed before stops. */
    fun play(id: String, label: String, url: String, picture: String? = null) {
        stop()
        if (!url.startsWith("https://")) return
        pauseMusic()
        _playing.value = Playing(id, label, loading = true, picture = picture)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(url)
                setOnPreparedListener {
                    if (_playing.value?.id == id) {
                        it.start()
                        _playing.value = Playing(id, label, loading = false, picture = picture, startedAt = android.os.SystemClock.elapsedRealtime(), lengthMs = it.duration.coerceAtLeast(0))
                    }
                }
                setOnCompletionListener { if (_playing.value?.id == id) stop() }
                setOnErrorListener { _, what, extra ->
                    AppLog.w("Preview", "Couldn't play the preview of $label ($what, $extra)")
                    if (_playing.value?.id == id) stop()
                    true
                }
                prepareAsync()
            }
        }.onFailure {
            AppLog.w("Preview", "Couldn't play the preview of $label: ${it.message}")
            _playing.value = null
        }.getOrNull()
        AppLog.i("Preview", "Previewing $label")
    }

    /** Shows [id] as loading while its preview is looked up. */
    fun loading(id: String, label: String, picture: String? = null) {
        stop()
        _playing.value = Playing(id, label, loading = true, picture = picture)
    }

    fun stop() {
        player?.let { p -> runCatching { p.setOnCompletionListener(null); p.stop() }; runCatching { p.release() } }
        player = null
        _playing.value = null
    }
}
