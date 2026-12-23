package app.siansa

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.ArtistRef
import app.siansa.data.Playlist
import app.siansa.data.Song
import app.siansa.ui.LocalGraph
import app.siansa.ui.LocalNav
import app.siansa.ui.LocalPlayerSheet
import app.siansa.ui.LocalSnack
import app.siansa.ui.PlayerSheet
import app.siansa.ui.SiansaTheme
import app.siansa.ui.coverMemoryKey
import app.siansa.ui.siansaRoutes
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.memory.MemoryCache
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A page opens with its own name, never with a word in its place, and stays where it is while the rest comes; opened
 * again, all it showed is there with it. Looked at frame by frame, with a small library on the phone and no server.
 */
@RunWith(AndroidJUnit4::class)
class PagesOpenWholeTest {
    @get:Rule val compose = createComposeRule()

    private val graph = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
    private lateinit var nav: NavHostController

    private val harbour = Artist("harbour", "Glass Harbour", albumCount = 1, coverArt = "ar-harbour_1")
    private val various = Artist("various", "Various Artists", albumCount = 1)
    private val tide = Album("tide", "Low Tide", artist = harbour.name, artistId = harbour.id, year = 2019, songCount = 2)
    private val covers = Album("covers", "Covers on Air", artist = various.name, artistId = various.id, year = 2021, songCount = 1, isCompilation = true)
    private val songs = listOf(
        Song("lights", "Harbour Lights", harbour.name, harbour.id, tide.name, tide.id, durationSec = 218, track = 1),
        Song("ferry", "Night Ferry", harbour.name, harbour.id, tide.name, tide.id, durationSec = 241, track = 2),
        Song(
            "duet", "Borrowed Song", "Glass Harbour • Mara Finch", harbour.id, covers.name, covers.id, durationSec = 200, track = 1,
            artists = listOf(ArtistRef(harbour.id, harbour.name), ArtistRef("mara", "Mara Finch")),
        ),
    )

    private val before = graph.settings.current

    @Before fun aLibraryOnThePhone() = runBlocking {
        // A server that never answers: what the pages show is what the phone has.
        graph.settings.save(before.copy(navidromeUrl = "http://127.0.0.1:9", navidromeUser = "nobody", navidromePassword = ""))
        graph.library.replaceArtists(listOf(harbour, various))
        graph.library.putAlbumsAndSongs(listOf(tide, covers), songs, emptyList(), emptyList())
        graph.library.updatePlaylists(listOf(Playlist("evening", "Evening Walk", songCount = 2, durationSec = 459)))
        graph.library.showFolders(emptySet())
        graph.library.load()
    }

    @After fun itGoesAgain() = runBlocking {
        graph.library.putAlbumsAndSongs(emptyList(), emptyList(), emptyList(), listOf(tide.id, covers.id))
        graph.library.replaceArtists(emptyList())
        graph.library.updatePlaylists(emptyList())
        graph.library.load()
        graph.settings.save(before)
    }

    private fun app() = compose.setContent {
        nav = rememberNavController()
        val scope = rememberCoroutineScope()
        CompositionLocalProvider(
            LocalGraph provides graph, LocalNav provides nav, LocalPlayerSheet provides remember { PlayerSheet(scope) },
            LocalSnack provides remember { SnackbarHostState() },
        ) {
            SiansaTheme {
                NavHost(nav, startDestination = "start") {
                    composable("start") { Box(Modifier.fillMaxSize()) }
                    siansaRoutes(nav)
                }
            }
        }
    }

    /** What stands under [tag] now, and how far down the screen it is; null while there's no such thing. */
    private fun title(tag: String): Pair<String, Float>? = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().lastOrNull()?.let { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text } to node.boundsInRoot.top
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Opens [route] and has [look] see every frame, until [there] and some frames more. */
    private fun open(route: String, there: () -> Boolean, look: (Int) -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { nav.navigate(route) }
        val end = SystemClock.uptimeMillis() + 15_000
        var frame = 0
        var after = 0
        while (after < 30) {
            compose.mainClock.advanceTimeByFrame()
            look(frame++)
            if (there()) after++ else SystemClock.sleep(4)
            assertTrue("$route never came", SystemClock.uptimeMillis() < end)
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { nav.popBackStack() }
        compose.waitForIdle()
    }

    /** [route]'s title (at [tag]) is [name] or nothing in every frame, and stays in one place. */
    private fun opensWithItsName(route: String, tag: String, name: String, last: String) {
        val titles = LinkedHashSet<String>()
        val places = LinkedHashSet<Float>()
        open(route, there = { shows(last) }) {
            title(tag)?.let { (text, top) ->
                titles += text
                if (text == name) places += top
            }
        }
        assertEquals("$route: only its name, or nothing yet", setOf(name), titles - "")
        assertTrue("$route: its name moved from ${places.first()} to ${places.last()}", places.max() - places.min() < 2f)
        back()
        // Opened again: in its first frame, with what it showed.
        var seen = false
        open(route, there = { shows(last) }) {
            val now = title(tag)
            if (!seen && now != null) {
                seen = true
                assertEquals("$route, opened again", name, now.first)
                assertTrue("$route, opened again: its songs are there with its name", shows(last))
            }
        }
        back()
    }

    @Test fun anArtist() {
        app()
        opensWithItsName("artist/harbour", "heroName", "Glass Harbour", last = "Harbour Lights")
    }

    /** The photo was seen in a list, small: it's there in every frame that has the name, never the name on a plain colour first. */
    @Test fun anArtistsPhotoComesWithTheirName() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val small = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(120, 40, 60)) }
        val memory = SingletonImageLoader.get(context).memoryCache!!
        memory[MemoryCache.Key(coverMemoryKey(harbour.coverArt!!, 150))] = MemoryCache.Value(small.asImage())
        app()
        repeat(2) { visit ->
            var without = 0
            open("artist/harbour", there = { shows("Harbour Lights") }) {
                if (title("heroName")?.first == harbour.name && compose.onAllNodesWithTag("artistPhoto").fetchSemanticsNodes().isEmpty()) without++
            }
            assertEquals("Visit ${visit + 1}: frames with the name and no photo", 0, without)
            back()
        }
    }

    @Test fun anAlbum() {
        app()
        opensWithItsName("album/tide", "collectionTitle", "Low Tide", last = "Night Ferry")
    }

    /** Only on others' songs: the songs they're on from the start, and never Popular in their place. */
    @Test fun anArtistWithNoReleasesOfTheirOwn() {
        app()
        val sections = LinkedHashSet<String>()
        open("artist/mara", there = { shows("Their songs") && shows("Appears on") }) { for (each in listOf("Popular", "Artist")) if (shows(each)) sections += each }
        assertEquals("Known from the song they're on", "Mara Finch", title("heroName")?.first)
        assertTrue(shows("Borrowed Song"))
        assertEquals("Nothing that went away again", emptySet<String>(), sections)
        back()
    }

    /** The list of playlists knows its name; its songs are on a server that isn't there. */
    @Test fun aPlaylistWhoseSongsCannotBeRead() {
        app()
        val titles = LinkedHashSet<String>()
        open("playlist/evening", there = { title("collectionTitle")?.first == "Evening Walk" }) { title("collectionTitle")?.let { titles += it.first } }
        assertEquals(setOf("Evening Walk"), titles - "")
        back()
    }
}
