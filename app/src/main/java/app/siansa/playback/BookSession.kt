package app.siansa.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import app.siansa.AppGraph
import app.siansa.AppEntry
import app.siansa.log.AppLog
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * The service's player and session for audiobooks (issue #521): a plain ExoPlayer with the book's files one after
 * another, apart from the music player and its crossfades, server seeks and casting. A controller that connects
 * with [HINT_BOOKS] gets this session; the music session stays the service's main one.
 *
 * Starting a book pauses the music and the other way round, so the two never play at once.
 */
@OptIn(UnstableApi::class)
class BookSession(private val service: PlaybackService, private val graph: AppGraph, private val pauseMusic: () -> Unit) {
    val player: ExoPlayer = ExoPlayer.Builder(service)
        .setMediaSourceFactory(DefaultMediaSourceFactory(OpenErrorsLater.Factory(DefaultDataSource.Factory(service, OkHttpDataSource.Factory(graph.streamHttp)))))
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
        .setHandleAudioBecomingNoisy(true)
        // Starts once a second is buffered instead of 2.5 (beta #44: books took a few seconds to start on mobile data).
        // Speech needs little to play smoothly, and the buffer keeps filling to a minute ahead while it plays.
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(BUFFER_MIN_MS, BUFFER_MAX_MS, START_AFTER_MS, RESTART_AFTER_MS)
                .build(),
        )
        .build()

    /** A library session only because the service is one (issue #62); it offers nothing to browse. */
    val session: MediaLibrarySession

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) pauseMusic()
            }
        })
        val openApp = PendingIntent.getActivity(service, 1, AppEntry.intent(service), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaLibrarySession.Builder(service, player, object : MediaLibrarySession.Callback {
            // Items arrive from the app's controller with the address the app set: kept as sent. Only Siansa starts a
            // book, so no other app can make this player open an address of its choosing.
            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
            ): ListenableFuture<MutableList<MediaItem>> {
                if (controller.uid == android.os.Process.myUid()) return Futures.immediateFuture(mediaItems)
                AppLog.w("BookPlayer", "${controller.packageName} tried to queue ${mediaItems.size} items: left out")
                return Futures.immediateFailedFuture(UnsupportedOperationException("Only Siansa starts a book"))
            }
        })
            .setId(SESSION_ID)
            .setSessionActivity(openApp)
            // The book's cover is named by Siansa's own address, as a song's is ([coverForOthers]).
            .setBitmapLoader(CoverBitmapLoader(service, graph.scope) { graph.source.coverUrl(it, app.siansa.ui.SMALL_COVER) })
            .build()
        AppLog.d("BookPlayer", "Book session ready")
    }

    fun release() {
        session.release()
        player.release()
    }

    companion object {
        /** Buffering for books (beta #44): play once [START_AFTER_MS] is in; keep [BUFFER_MIN_MS] to [BUFFER_MAX_MS] ahead. */
        const val START_AFTER_MS = 1_000
        const val RESTART_AFTER_MS = 2_000
        const val BUFFER_MIN_MS = 30_000
        const val BUFFER_MAX_MS = 60_000
        const val SESSION_ID = "siansa-books"
        /** A controller's connection hint asking for the book session. */
        const val HINT_BOOKS = "siansa.books"
        const val ID_PREFIX = "book:"
        const val EXTRA_OFFSET_SEC = "offsetSec"
        const val EXTRA_DURATION_SEC = "durationSec"
        const val EXTRA_BOOK_ID = "bookId"

        /**
         * Which file [sec] of the whole book falls in and where in it: [tracks] as (start offset, duration) in
         * seconds. Past the end: the last file's end.
         */
        fun locate(tracks: List<Pair<Double, Double>>, sec: Double): Pair<Int, Double> {
            if (tracks.isEmpty()) return 0 to 0.0
            val i = tracks.indexOfLast { it.first <= sec }.coerceAtLeast(0)
            val (start, duration) = tracks[i]
            return i to (sec - start).coerceIn(0.0, duration)
        }
    }
}
