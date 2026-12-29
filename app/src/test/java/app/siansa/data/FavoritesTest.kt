package app.siansa.data

import android.app.Application
import app.siansa.AppGraph
import app.siansa.net.MusicSource
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

/** Liking several songs at once (issue #2083): what the server is told, in which order, and what's undone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FavoritesTest {
    private val subsonic = SubsonicApi(OkHttpClient(), settings = { AppSettings() })

    /** Notes what it's told; [gate] holds the first change back until it's opened, [fails] refuses songs. */
    private inner class Server(val gate: CompletableDeferred<Unit>? = null, val fails: Set<String> = emptySet()) : MusicSource by subsonic {
        val told = ArrayList<String>()
        var onRefused: () -> Unit = {}
        val liked = HashSet<String>()

        private suspend fun take(what: String, id: String) {
            told += "$what $id"
            gate?.await()
            if (id in fails) {
                onRefused()
                throw IOException("no answer")
            }
        }

        override suspend fun star(id: String) { take("star", id); liked += id }
        override suspend fun unstar(id: String) { take("unstar", id); liked -= id }
        override suspend fun song(id: String) = Song(id, "Song $id", starred = id in liked)
    }

    private val graph = AppGraph(RuntimeEnvironment.getApplication())

    @After fun close() = graph.history.close()

    private fun favorites(server: Server) =
        Favorites(subsonic, server, graph.lastFm, graph.settings, graph.library, CoroutineScope(Dispatchers.Unconfined))

    private fun songs(vararg ids: String) = ids.map { Song(it, "Song $it") }

    /** Done when the lists are told to read again. */
    private fun Favorites.waitFor(times: Int) {
        val end = System.currentTimeMillis() + 10_000
        while (saved.value < times && System.currentTimeMillis() < end) Thread.sleep(10)
        assertEquals(times, saved.value)
    }

    @Test fun theFirstOfTheListIsLikedLastSoItsNewest() {
        val server = Server()
        val favorites = favorites(server)
        favorites.set(songs("a", "b", "c") + Song("d", "Song d", starred = true), true)
        favorites.waitFor(1)
        assertEquals("The one liked already isn't sent", listOf("star c", "star b", "star a"), server.told)
        assertEquals(listOf("a", "b", "c"), favorites.mergeLiked(emptyList()).map { it.id })
    }

    @Test fun aSongUnlikedMeanwhileStaysUnliked() {
        val gate = CompletableDeferred<Unit>()
        val server = Server(gate)
        val favorites = favorites(server)
        val (a, b) = songs("a", "b")
        favorites.set(listOf(a, b), true)
        // b is on its way to the server, a is still waiting.
        favorites.toggle(a)
        favorites.toggle(b)
        gate.complete(Unit)
        favorites.waitFor(3)
        assertEquals("Nothing is liked on the server", emptySet<String>(), server.liked)
        assertFalse(favorites.isLiked(a) || favorites.isLiked(b))
        assertFalse("a was never sent as liked", "star a" in server.told)
    }

    @Test fun whatTheServerRefusesIsUndoneAndCounted() {
        val server = Server(fails = setOf("b"))
        val favorites = favorites(server)
        var failed = 0
        favorites.set(songs("a", "b", "c"), true) { failed = it }
        favorites.waitFor(1)
        assertEquals(1, failed)
        assertEquals(listOf("a", "c"), favorites.mergeLiked(emptyList()).map { it.id })
        assertFalse(favorites.isLiked(songs("b").first()))
    }

    /** Liked, unliked and liked again while the server is busy with the first, which it refuses: the last one counts. */
    @Test fun aFailureDoesNotUndoALaterChange() {
        val gate = CompletableDeferred<Unit>()
        val refused = hashSetOf("a")
        val server = Server(gate, refused)
        val favorites = favorites(server)
        val a = songs("a").first()
        favorites.toggle(a)
        favorites.toggle(a)
        server.onRefused = { refused.clear() }
        favorites.toggle(a)
        gate.complete(Unit)
        favorites.waitFor(3)
        assertTrue(favorites.isLiked(a))
        assertEquals("On the server too", setOf("a"), server.liked)
        assertEquals("The one in between isn't sent", listOf("star a", "star a"), server.told)
    }

    @Test fun whenNothingGotThroughTheHeartIsAsItWas() {
        val gate = CompletableDeferred<Unit>()
        val favorites = favorites(Server(gate, fails = setOf("a")))
        val a = songs("a").first()
        favorites.toggle(a)
        favorites.toggle(a)
        gate.complete(Unit)
        favorites.waitFor(2)
        assertFalse("The server never took the like", favorites.isLiked(a))
    }

    @Test fun aServerThatIsGoneIsNotAskedForEverySong() {
        val ids = (1..20).map { "s$it" }.toTypedArray()
        val server = Server(fails = ids.toSet())
        val favorites = favorites(server)
        var failed = 0
        favorites.set(songs(*ids), true) { failed = it }
        favorites.waitFor(1)
        assertEquals(3, server.told.size)
        assertEquals("All of them are undone", 20, failed)
        assertTrue(favorites.mergeLiked(emptyList()).isEmpty())
    }
}
