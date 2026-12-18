package app.siansa.playback

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The last queue is kept on the phone and read back as saved; later saves move only the place (issue #1752). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LastQueueStoreTest {
    private val songs = (1..3).map { Song(id = "s$it", title = "Song $it", album = "Album") }

    /** Saves go out on Siansa's own thread; waits until [check] holds or gives up. */
    private fun waitFor(check: () -> Boolean) {
        val until = System.currentTimeMillis() + 5_000
        while (!check() && System.currentTimeMillis() < until) Thread.sleep(20)
    }

    @Test fun nothingSavedIsNull() {
        assertNull(LastQueue(ApplicationProvider.getApplicationContext()).load())
    }

    @Test fun aSavedQueueReadsBackAndThePlaceMoves() {
        val store = LastQueue(ApplicationProvider.getApplicationContext())
        store.save(SavedQueue(songs, 1, 30_000))
        waitFor { store.load() != null }
        assertEquals(SavedQueue(songs, 1, 30_000), store.load())

        store.save(SavedQueue(songs, 2, 4_000))
        waitFor { store.load()?.index == 2 }
        assertEquals(SavedQueue(songs, 2, 4_000), store.load())

        val other = songs.reversed()
        store.save(SavedQueue(other, 0, 0))
        waitFor { store.load()?.songs == other }
        assertEquals(SavedQueue(other, 0, 0), store.load())
    }
}
