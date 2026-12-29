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

    /** Siansa Beats' newest mix has none of the library's songs: the last one kept is what the shortcut opens, so it counts. */
    @Test fun aSiansaBeatsMixWithoutSongsHereIsTheLastOneKept() = runBlocking {
        val file = java.io.File(RuntimeEnvironment.getApplication().filesDir, app.siansa.data.Users.scoped("beats_mixes.json"))
        file.writeText("""{"part":"early","shelves":[{"key":"more","title":"More of you","mixes":[{"id":"repeat","name":"On repeat","songs":[{"id":"gone"}]}]}]}""")
        val graph = AppGraph(RuntimeEnvironment.getApplication())
        try {
            assertEquals(listOf("gone"), graph.beatsMixes.state.value!!.shelves.single().mixes.single().songIds)
            graph.mixes.save(Mix("kept", "beats-repeat", java.time.LocalDate.now().toString(), "On repeat", "", "", listOf(Song("s1", "s1")), System.currentTimeMillis(), false))
            graph.library.downloadedOnly = { OfflineShelf(songs = setOf("s1")) }
            assertEquals(setOf("${LATEST_MIX}beats-repeat"), graph.routesOnPhone(listOf("${LATEST_MIX}beats-repeat")))
        } finally {
            graph.history.close()
            file.delete()
        }
    }

    @Test fun favouritesAreKnownWithoutTheServer() = runBlocking {
        val pages = listOf("favourite-albums", "favourite-artists")
        fun favourites(name: String, id: String) = RuntimeEnvironment.getApplication().getSharedPreferences(app.siansa.data.Users.scoped(name), 0).edit().putStringSet("ids", setOf(id)).commit()
        favourites("favourite_albums", "here")
        favourites("favourite_artists", "x")
        val graph = AppGraph(RuntimeEnvironment.getApplication())
        try {
            graph.library.downloadedOnly = { OfflineShelf(songs = setOf("s1"), albums = setOf("here"), artists = setOf("ar")) }
            assertEquals(setOf("favourite-albums"), graph.routesOnPhone(pages))
        } finally {
            graph.history.close()
        }
    }

    /** With no server set up its search fails: the car's then comes from the phone, and has nothing here. */
    @Test fun theCarSearchesThePhone() = runBlocking {
        graph.settings.setDownloadedOnly(true)
        val found = app.siansa.car.GraphCarLibrary(graph).search("anything")
        assertEquals(emptyList<Song>(), found.songs)
    }
}
