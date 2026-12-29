package app.siansa.playback

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaButtonReceiver
import app.siansa.SiansaApp
import app.siansa.log.AppLog

/**
 * "Play" from headphones or a car while Siansa is closed (issue #1752): Media3 starts the playback service, on the
 * promise to Android that it goes to the foreground within seconds. With no saved queue to play (only radio or podcasts
 * were ever played) nothing would start, the promise would be broken and Android would kill the app, so the press is
 * let go.
 */
@OptIn(UnstableApi::class)
class HeadsetReceiver : MediaButtonReceiver() {
    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean {
        val queue = (context.applicationContext as SiansaApp).graph.lastQueue
        if (runCatching { queue.load() }.getOrNull() != null) return true
        AppLog.i("Player", "Play pressed outside the app, but there's no saved queue to start")
        return false
    }
}
