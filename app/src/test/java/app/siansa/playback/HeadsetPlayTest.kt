package app.siansa.playback

import android.app.ActivityManager
import android.app.Application
import android.app.Service
import android.content.ContextWrapper
import android.content.Intent
import android.os.Looper
import android.os.Process
import android.view.KeyEvent
import androidx.media3.common.Player
import app.siansa.AppGraph
import app.siansa.SiansaApp
import app.siansa.data.Song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.net.InetAddress
import java.net.ServerSocket

/**
 * "Play" on a headset with Siansa closed. Android starts the playback service on the promise that it goes to the
 * foreground within seconds, and kills the app when it doesn't, so it has to go there while the song is still loading:
 * with the server out of reach it never gets to play.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HeadsetPlayTest {
    private val context = RuntimeEnvironment.getApplication()
    private val graph = AppGraph(context)

    /** Siansa as the service finds it, without what its own start sets going (work, the library, crash reports). */
    private val app = SiansaApp().also {
        ReflectionHelpers.setField(ContextWrapper::class.java, it, "mBase", context)
        ReflectionHelpers.setField(it, "graph", graph)
    }
    private val controller = Robolectric.buildService(PlaybackService::class.java, press()).also {
        ReflectionHelpers.setField(Service::class.java, it.get(), "mApplication", app)
    }

    private fun press() = Intent(Intent.ACTION_MEDIA_BUTTON)
        .setClass(RuntimeEnvironment.getApplication(), PlaybackService::class.java)
        .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))

    private var started = false

    @After fun close() {
        if (started) controller.destroy()
        graph.history.close()
    }

    /** No page of Siansa is open: only its playback service runs. */
    private fun inTheBackground() {
        val process = ActivityManager.RunningAppProcessInfo("app.siansa", Process.myPid(), arrayOf("app.siansa"))
        process.importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
        shadowOf(context.getSystemService(ActivityManager::class.java)).setProcesses(listOf(process))
    }

    /** Lets the app run until [done]; whether it was within [seconds]. */
    private fun waitFor(seconds: Int = 20, done: () -> Boolean): Boolean {
        val until = System.nanoTime() + seconds * 1_000_000_000L
        while (System.nanoTime() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return true
            Thread.sleep(20)
        }
        return false
    }

    private fun saveQueue() {
        graph.lastQueue.save(SavedQueue(listOf(Song(id = "s1", title = "One")), 0, 0))
        assertTrue("The queue is saved", waitFor { graph.lastQueue.load() != null })
    }

    @Test fun `play goes to the foreground while the song is still loading`() {
        inTheBackground()
        // A server that takes the call and never answers.
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            graph.settings.save(graph.settings.current.copy(navidromeUrl = "http://127.0.0.1:${server.localPort}", navidromeUser = "u"))
            saveQueue()

            val service = controller.create().also { started = true }.startCommand(0, 1).get()

            assertTrue("The song is loading", waitFor { service.session?.player?.let { it.playWhenReady && it.playbackState == Player.STATE_BUFFERING } == true })
            assertTrue("In the foreground while it loads", waitFor(5) { shadowOf(service).lastForegroundNotification != null })
            assertFalse("Not playing yet", service.session!!.player.isPlaying)
        }
    }

    /** The press as Android hands it to the receiver; the service it starts, if any. */
    private fun pressed(): Intent? {
        val phone = object : ContextWrapper(context) { override fun getApplicationContext() = app }
        HeadsetReceiver().onReceive(phone, press().setComponent(null))
        return shadowOf(context).nextStartedService
    }

    @Test fun `play starts the service when there is a queue to carry on with`() {
        saveQueue()
        assertEquals(PlaybackService::class.java.name, pressed()?.component?.className)
    }

    @Test fun `play with nothing to carry on with starts nothing`() {
        assertNull("The service would never get to the foreground", pressed())
    }
}
