package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import app.siansa.data.Song
import app.siansa.mix.CardArtist
import app.siansa.mix.ListenRange
import app.siansa.mix.RangeData
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Your listening's own card: what it asks for, and what it shows as the library comes in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class ListeningCardTest {
    @get:Rule val compose = createComposeRule()

    private val asked = mutableSetOf<String?>()
    private var library by mutableStateOf(emptyList<Song>())

    private fun card(data: RangeData) = compose.setContent {
        SiansaTheme {
            CompositionLocalProvider(LocalCoverDraw provides { id, _, _, _, _ -> asked += id }) {
                val songs = library
                val actions = androidx.compose.runtime.remember(songs) {
                    ListeningActions({ ids -> songs.filter { it.id in ids } }, { _, _, _ -> }, {}, {}, {})
                }
                ListeningCard(TimeCard("2026-12-23", emptyList(), ranges = listOf(data)), ListenRange.WEEK, actions)
            }
        }
    }

    private fun rows() = compose.onAllNodesWithTag("listeningSong", useUnmergedTree = true).fetchSemanticsNodes().size

    /** Asked for a picture by a name, the server answered with an error, again each time the card showed. */
    @Test fun noPictureIsAskedForByAName() {
        card(RangeData("week", artists = listOf(CardArtist("Northlane", 21), CardArtist("Karnivool", 10, "k1"), CardArtist("Low", 4, "l1", coverArt = "ar-l1_9"))))
        compose.waitForIdle()
        assertEquals(setOf(null, "ar-k1", "ar-l1_9"), asked)
    }

    /** A card from a backup is there before the library's first sync: its songs come onto it once they're on the phone. */
    @Test fun itsSongsShowOnceTheLibraryHasThem() {
        card(RangeData("week", TimeCardList("songs-week", "Last 7 days", "", "", listOf("a", "b", "c"), listOf(9, 6, 2), year = 2026)))
        compose.waitForIdle()
        assertEquals(0, rows())
        library = listOf("a", "b", "c").map { Song(id = it, title = "Song $it", artist = "Low") }
        compose.waitForIdle()
        assertEquals("The first is the big one, the next two are rows", 2, rows())
    }
}
