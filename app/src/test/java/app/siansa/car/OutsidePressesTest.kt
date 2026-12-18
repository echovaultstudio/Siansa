package app.siansa.car

import android.view.KeyEvent
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Play, pause and stop from headphones or a car are written to the log; Siansa's own aren't (issue #1752). */
class OutsidePressesTest {
    private val own = "app.siansa"

    @Test fun playAndPauseFromAnotherAppAreLogged() {
        assertEquals("com.android.bluetooth pressed play: Siansa plays", OutsidePresses.describe("com.android.bluetooth", own, Player.COMMAND_PLAY_PAUSE, playing = false))
        assertEquals("com.android.bluetooth pressed pause: Siansa pauses", OutsidePresses.describe("com.android.bluetooth", own, Player.COMMAND_PLAY_PAUSE, playing = true))
        assertEquals("com.android.systemui pressed stop: Siansa stops", OutsidePresses.describe("com.android.systemui", own, Player.COMMAND_STOP, playing = true))
    }

    @Test fun siansasOwnPressesAreNotLogged() {
        assertNull(OutsidePresses.describe(own, own, Player.COMMAND_PLAY_PAUSE, playing = true))
    }

    @Test fun otherCommandsAreNotLogged() {
        assertNull(OutsidePresses.describe("com.google.android.projection.gearhead", own, Player.COMMAND_SEEK_TO_NEXT, playing = true))
        assertNull(OutsidePresses.describe("com.google.android.projection.gearhead", own, Player.COMMAND_SET_VOLUME, playing = true))
    }

    @Test fun mediaKeysHaveNames() {
        assertEquals("play/pause", OutsidePresses.keyName(KeyEvent.KEYCODE_HEADSETHOOK))
        assertEquals("play", OutsidePresses.keyName(KeyEvent.KEYCODE_MEDIA_PLAY))
        assertEquals("next", OutsidePresses.keyName(KeyEvent.KEYCODE_MEDIA_NEXT))
        assertNull(OutsidePresses.keyName(KeyEvent.KEYCODE_VOLUME_DOWN))
    }
}
