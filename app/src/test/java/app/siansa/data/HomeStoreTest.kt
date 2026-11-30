package app.siansa.data

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import app.siansa.ui.Load
import app.siansa.ui.keptLoadState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Home's rows are kept on the phone (the owner, 30 Nov): Home opens with what each row showed last, and what's fetched
 * takes its place without the row ever being empty.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HomeStoreTest {
    @get:Rule val folder = TemporaryFolder()
    @get:Rule val compose = createComposeRule()

    private val albums = ListSerializer(Album.serializer())
    private fun album(n: Int) = Album(id = "al-$n", name = "Album $n", artist = "Artist")

    @Test fun aRowIsKeptAcrossClosingTheApp() = runBlocking {
        var clock = 1_000L
        val dir = File(folder.root, "home")
        val store = HomeStore(dir) { clock }
        assertNull(store.read("recent", albums))
        store.keep("recent", "v7", listOf(album(1), album(2)), albums)
        // In memory at once, for Home's first frame.
        assertEquals(listOf("al-1", "al-2"), store.held<List<Album>>("recent")!!.value.map { it.id })

        // The app closed and opened again: read from the phone, with what it was fetched for.
        val later = HomeStore(dir) { clock }
        assertNull(later.held<List<Album>>("recent"))
        val read = later.read("recent", albums)!!
        assertEquals(listOf("al-1", "al-2"), read.value.map { it.id })
        assertEquals("v7", read.key)
        assertEquals(1_000L, read.at)
        // Another row is another file.
        assertNull(later.read("newest", albums))

        // Fetched for the same key a moment ago: not again. Another key, or too long ago: again.
        assertTrue(later.fresh(read, "v7", forMs = 60_000))
        assertFalse(later.fresh(read, "v8", forMs = 60_000))
        clock += 60_000
        assertFalse(later.fresh(read, "v7", forMs = 60_000))
        assertFalse("always fetched again when no time is given", later.fresh(read, "v7", forMs = 0))
        assertFalse(later.fresh(null, "v7", forMs = 60_000))

        later.clear()
        assertNull(HomeStore(dir).read("recent", albums))
    }

    @Test fun aFileThatCantBeReadIsNoRow() = runBlocking {
        val dir = File(folder.root, "home").apply { mkdirs() }
        File(dir, "recent.json").writeText("{ not json")
        assertNull(HomeStore(dir).read("recent", albums))
    }

    /** The row shows what it showed last while the new list is fetched, then the new list; never nothing. */
    @Test fun aRowShowsWhatItHadUntilTheNewListIsThere() {
        val store = HomeStore(File(folder.root, "home"))
        runBlocking { store.keep("recent", "v1", listOf(album(1)), albums) }
        val fetch = CompletableDeferred<List<Album>>()
        val seen = mutableListOf<Load<List<Album>>>()
        compose.setContent {
            val row by keptLoadState(store, "recent", "v2", albums) { fetch.await() }
            seen += row
        }
        compose.waitForIdle()
        assertEquals("the row started empty", listOf("al-1"), (seen.first() as Load.Ok).value.map { it.id })
        assertTrue("the row was empty while it was fetched", seen.none { it is Load.Loading })
        fetch.complete(listOf(album(2), album(3)))
        compose.waitUntil(5_000) { (seen.last() as? Load.Ok)?.value?.size == 2 }
        assertEquals("v2", store.held<List<Album>>("recent")!!.key)
    }

    /** A fetch that fails leaves the row as it was; a list fetched a moment ago isn't fetched again. */
    @Test fun aFailedFetchKeepsTheRowAndAFreshOneIsntFetched() {
        val store = HomeStore(File(folder.root, "home"))
        runBlocking { store.keep("random", "v1", listOf(album(1)), albums) }
        var fetched = 0
        val seen = mutableListOf<Load<List<Album>>>()
        compose.setContent {
            val fresh by keptLoadState(store, "random", "v1", albums, freshMs = 60_000) { fetched++; listOf(album(9)) }
            val failing by keptLoadState(store, "random", "v2", albums) { error("the server is away") }
            seen += fresh
            seen += failing
        }
        compose.waitForIdle()
        assertEquals("picked anew though it was fresh", 0, fetched)
        assertTrue(seen.all { it is Load.Ok && it.value.single().id == "al-1" })
    }
}
