package app.siansa.mix

import android.app.Application
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.Artist
import app.siansa.data.LibraryRepository
import app.siansa.data.PlayEvent
import app.siansa.data.SettingsRepository
import app.siansa.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * Your listening on a new phone, or after a backup is restored: the plays are there at once, and the library isn't until
 * its first sync is through. A card made in between had no songs, no genres and only artists' names, and stayed for two hours.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CardAfterFirstSyncTest {
    private val context = RuntimeEnvironment.getApplication()
    private val graph = AppGraph(context)
    private val now = System.currentTimeMillis()

    @Before fun aHistoryAndNoLibraryYet() = runBlocking {
        signIn()
        graph.history.addAll((1..SONGS).map { play(it, minutesAgo = 10L + it) })
    }

    private fun play(song: Int, minutesAgo: Long) =
        PlayEvent(id = "s$song", title = "Song $song", artist = "Northlane", at = now - minutesAgo * 60_000, listenedMs = 200_000)

    @After fun close() = graph.history.close()

    /** Signed in, as far as the settings go: a unit test has no key store to keep a password in. */
    private fun signIn() {
        val field = SettingsRepository::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val settings = field.get(graph.settings) as MutableStateFlow<AppSettings>
        settings.value = settings.value.copy(navidromeUrl = "http://127.0.0.1:1", navidromeUser = "max", navidromePassword = "x")
    }

    private fun syncTheLibrary() = runBlocking {
        val songs = (1..SONGS).map {
            Song(id = "s$it", title = "Song $it", artist = "Northlane", artistId = "a", album = "Alien", albumId = "al", genre = "Metalcore", durationSec = 200)
        }
        graph.library.replaceArtists(listOf(Artist("a", "Northlane")))
        graph.library.putAlbumsAndSongs(listOf(Album("al", "Alien", artist = "Northlane", artistId = "a")), songs, emptyList(), emptyList())
        graph.library.showFolders(emptySet())
        graph.library.putMeta(LibraryRepository.META_SYNCED_AT, "$now")
        graph.library.refreshStatus()
    }

    private fun refreshed(pulled: Boolean = false) = runBlocking { graph.timeCards.refresh(force = pulled) }

    @Test fun theCardWaitsForTheLibrary() {
        assertNull("No card before there are songs to put on it", refreshed())
        assertNull("Not when Home is pulled down either", refreshed(pulled = true))
        syncTheLibrary()
        val week = refreshed()!!.range(ListenRange.WEEK)!!
        assertEquals("Made as soon as the library is there", (1..SONGS).map { "s$it" }.toSet(), week.songs!!.songIds.toSet())
        assertEquals(listOf("Northlane" to "a"), week.artists.map { it.name to it.id })
        assertEquals(listOf("Metalcore"), week.genres.map { it.name })
    }

    /** The card is in the backup too, with what was on it: it's shown until the library is there, then made again. */
    @Test fun theBackupsCardStaysUntilThen() {
        val week = RangeData("week", TimeCardList("songs-week", "Last 7 days", "", "", listOf("s3", "s1"), listOf(9, 4), year = 2026))
        val backup = TimeCard(LocalDate.now().minusDays(1).toString(), emptyList(), TIME_CARD_MAKE, listOf(week), from = "phone", shown = "own")
        File(context.filesDir, "time_card.json").writeText(AppJson.encodeToString(TimeCardKept.serializer(), TimeCardKept(backup)))
        assertEquals(backup, refreshed())
        assertEquals(backup, refreshed(pulled = true))
        syncTheLibrary()
        val made = refreshed()!!
        assertEquals(LocalDate.now().toString(), made.day)
        assertEquals(SONGS, made.range(ListenRange.WEEK)!!.songs!!.songIds.size)
    }

    /** Between two hours apart, only pulling Home down makes it again: what was just played is on it then. */
    @Test fun pullingHomeDownMakesItAgain() {
        syncTheLibrary()
        val made = refreshed()!!
        runBlocking { graph.history.addAll((1L..3L).map { play(5, minutesAgo = it) }) }
        assertEquals("Opening Home again soon after keeps it", made.ranges, refreshed()!!.ranges)
        val songs = refreshed(pulled = true)!!.range(ListenRange.WEEK)!!.songs!!
        assertEquals("s5" to 4, songs.songIds.first() to songs.plays.first())
    }

    private companion object {
        const val SONGS = 8
    }
}
