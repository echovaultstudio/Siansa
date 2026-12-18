package app.siansa.car

import android.view.KeyEvent
import androidx.media3.common.Player

/**
 * Play, pause and stop from outside Siansa (headphones, a car, a watch, the lock screen) as log lines, so a report
 * shows which device asked for what and what Siansa did (issue #1752).
 */
object OutsidePresses {
    /**
     * What a player command from [asker] means, or null for one that isn't logged: Siansa's own (the app and its
     * notification) and anything other than play, pause and stop. [playing] is whether Siansa was set to play.
     */
    fun describe(asker: String, own: String, command: Int, playing: Boolean): String? {
        if (asker == own) return null
        return when (command) {
            Player.COMMAND_PLAY_PAUSE -> if (playing) "$asker pressed pause: Siansa pauses" else "$asker pressed play: Siansa plays"
            Player.COMMAND_STOP -> "$asker pressed stop: Siansa stops"
            else -> null
        }
    }

    /** A media button's key as a word, for the log; null for keys that aren't media keys. */
    fun keyName(keyCode: Int): String? = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_PLAY -> "play"
        KeyEvent.KEYCODE_MEDIA_PAUSE -> "pause"
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> "play/pause"
        KeyEvent.KEYCODE_MEDIA_STOP -> "stop"
        KeyEvent.KEYCODE_MEDIA_NEXT -> "next"
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "previous"
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "fast forward"
        KeyEvent.KEYCODE_MEDIA_REWIND -> "rewind"
        else -> null
    }
}
