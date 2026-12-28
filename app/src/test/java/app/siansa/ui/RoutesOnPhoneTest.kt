package app.siansa.ui

import android.app.Application
import app.siansa.AppGraph
import app.siansa.data.LATEST_MIX
import app.siansa.data.Mix
import app.siansa.data.Song
import app.siansa.offline.OfflineShelf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Home's shortcuts and your favourite radios, while only downloaded music shows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RoutesOnPhoneTest {
    private val graph = AppGraph(RuntimeEnvironment.getApplication())

    @After fun close() = graph.history.close()

    private val routes = listOf("album/here", "album/not", "artist/ar", "artist/x", "playlist/p", "playlist/q", "mix/m1", "mix/m2", "${LATEST_MIX}k1", "${LATEST_MIX}k2",
        "book/b", "radio/mood/calm", "blend/p", "liked")

    @Test fun onlyWhatHasSomethingDownloaded() = runBlocking {
        fun mix(id: String, kind: String, song: String) = Mix(id, kind, java.time.LocalDate.now().toString(), id, "", "", listOf(Song(id = song, title = song)), System.currentTimeMillis(), false)
        graph.mixes.save(mix("m1", "k1", "s1"))
        graph.mixes.save(mix("m2", "k2", "s2"))
        assertEquals("All of them while everything shows", routes.toSet(), graph.routesOnPhone(routes))
        graph.library.downloadedOnly = { OfflineShelf(songs = setOf("s1"), albums = setOf("here"), artists = setOf("ar"), playlists = setOf("p")) }
        assertEquals(setOf("album/here", "artist/ar", "playlist/p", "mix/m1", "${LATEST_MIX}k1"), graph.routesOnPhone(routes))
    }
}
