package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.siansa.data.PictureColours
import app.siansa.data.CoverGridSize
import app.siansa.data.HomeLook
import app.siansa.data.Song
import app.siansa.mix.CardRow
import app.siansa.mix.PinnedCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What stands on Home's cards and does something: ▶ and ⏸ on wide shortcuts, a book's line under a hero, a card's grid size. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class HomeCardPartsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aWideShortcutPausesWhatItPlays() {
        val did = mutableListOf<String>()
        val items = listOf("Mix", "Album").map { HomeItem(it, it, open = {}, play = { did += "play $it" }) }
        compose.setContent { SiansaTheme { Column { SlimShortcuts(items, listOf(null, null), RowPlayback(setOf("Mix"), true) { did += "toggle" }) } } }
        compose.onNodeWithContentDescription("Pause Mix", useUnmergedTree = true).performClick()
        compose.onNodeWithContentDescription("Play Album", useUnmergedTree = true).performClick()
        assertEquals(listOf("toggle", "play Album"), did)
    }

    @Test fun theListStartedLastKnowsItsSongs() {
        val songs = listOf(Song("s1", "One"))
        StartedList.started("album/1", songs)
        assertEquals(songs, StartedList.songsOf("album/1"))
        assertTrue("a card that starts no list", StartedList.songsOf("").isEmpty())
        StartedList.started("playlist/2", songs)
        assertTrue("only one can be the queue", StartedList.songsOf("album/1").isEmpty())
    }

    /** An album's ▶ is ⏸ once it plays what the card started, on a hero, its lines and a list, and only on that one. */
    @Test fun anAlbumStartedFromHomePauses() {
        val songs = listOf(Song("s1", "One"), Song("s2", "Two"))
        val albums = listOf("1", "2").map { HomeItem(it, "Album $it", open = {}, play = {}, page = "album/$it") }
        StartedList.started("album/2", songs)
        assertEquals(setOf("2"), loadedIn(rowLists(albums), songs, emptySet()))
        assertEquals("another queue", emptySet<String>(), loadedIn(rowLists(albums), songs + Song("s3", "Three"), emptySet()))
        assertEquals("keep playing's songs don't count", setOf("2"), loadedIn(rowLists(albums), songs + Song("s3", "Three"), setOf(2)))
    }

    @Test fun anArtistsPhotoIsRoundOnAHero() {
        val shapes = mutableListOf<androidx.compose.ui.graphics.Shape>()
        val draw: CoverDraw = { _, _, _, shape, _ -> shapes += shape }
        compose.setContent {
            SiansaTheme { CompositionLocalProvider(LocalCoverDraw provides draw) { Column { HomeHero("Artist radios", HomeItem("a", "A radio", coverArt = "photo", open = {}, round = true), onPlay = null) } } }
        }
        compose.waitForIdle()
        assertTrue("$shapes", androidx.compose.foundation.shape.CircleShape in shapes)
        compose.onAllNodesWithTag("homeHeroPicture").assertCountEquals(0)
    }

    @Test fun aBookUnderAHeroSaysHowFarYouAre() {
        val books = listOf(
            HomeItem("b0", "First", "Continue", open = {}),
            HomeItem("b1", "Second", "Continue", open = {}, meta = "An author · 3 h left", progress = 0.4f),
            HomeItem("b2", "Third", "Up next", open = {}, meta = "Another · 9 h"),
        )
        compose.setContent { SiansaTheme { Column { HomeHero("Your books", books[0], onPlay = null, under = books.drop(1)) } } }
        compose.onNodeWithText(keepParts("Continue · An author · 3 h left"), useUnmergedTree = true).assertExists()
        compose.onNodeWithText(keepParts("Up next · Another · 9 h"), useUnmergedTree = true).assertExists()
        compose.onAllNodesWithTag("progressLine", useUnmergedTree = true).assertCountEquals(1)
    }

    /** A card kept with five columns is drawn with three on a phone, and its page says so. */
    @Test fun aCardsGridSizeIsTheOneOnHome() {
        var kept by mutableStateOf(PinnedCard("c1", "Mine", row = CardRow(HomeLook.COVER_GRID, columns = 5, rows = 3)))
        compose.setContent { SiansaTheme { Column(Modifier.verticalScroll(rememberScrollState())) { CardLookLines(kept, PictureColours.COVERS, emptyList()) { kept = it } } } }
        compose.onNodeWithTag("rowAmount").performScrollTo().performClick()
        compose.onNodeWithText(CoverGridSize(3, 5).label).assertExists()
        compose.onNodeWithText("15 covers.").assertExists()
        compose.onNodeWithTag("coverGridRows-more").performScrollTo().performClick()
        compose.onNodeWithText("18 covers.").assertExists()
        assertEquals(CoverGridSize(3, 6), kept.homeRow.coverGrid)
        assertEquals("as Home draws it", kept.homeRow.coverGrid, kept.homeRow.coverGrid.onPhone)
    }
}
