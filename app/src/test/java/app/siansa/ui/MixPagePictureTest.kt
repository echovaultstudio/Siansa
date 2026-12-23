package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.siansa.data.CardNames
import app.siansa.data.Mix
import app.siansa.data.PictureStyle
import app.siansa.data.Song
import app.siansa.net.BeatsCovers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The picture on a mix's own page is the one its card had: opened from a row, with the name on it or not as there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class MixPagePictureTest {
    @get:Rule val compose = createComposeRule()

    private val name = "Kickdrum Freeway Relay"
    private val songs = (1..4).map { Song("s$it", "Song $it", albumId = "a$it", coverArt = "c$it") }

    /** Opens the mix from a tile of a row with [names] and [pictures], then shows its page's picture: how often the name is there. */
    private fun namesOnThePage(own: String?, names: CardNames = CardNames.AUTO, pictures: PictureStyle = PictureStyle.AUTO): Int {
        var opened by mutableStateOf(false)
        val mix = Mix("beats-$own-$names-$pictures", "beats-daily-1", "2026-12-23", name, "", "", songs, 0L, aiNamed = false)
        val card = CrateRecord(mix.id, name, "Relentless bass", songs.map { it.coverArt }, songs, onOpen = { opened = true }, own = own)
        compose.setContent {
            SiansaTheme {
                CompositionLocalProvider(LocalCoverDraw provides { _, _, _, _, _ -> }, LocalPictureStyle provides pictures, LocalCardNames provides names) {
                    if (opened) MixPagePicture(mix, Modifier.size(PICTURE)) else MixTiles(listOf(card))
                }
            }
        }
        compose.onNodeWithTag("mixMosaicTile").performClick()
        compose.waitForIdle()
        return compose.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().size
    }

    private fun cover(path: String, named: Boolean? = true) = BeatsCovers.idOf("api/mixes/cover/$path?user=max&v=1", named)

    @Test fun artistsInDiscsWithTheNameUnderThem() {
        assertEquals(1, namesOnThePage(cover("flow-1")))
        val written = compose.onNodeWithText(name, useUnmergedTree = true).getBoundsInRoot()
        val picture = compose.onNodeWithTag("cardPicture-discs", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("$written on $picture", written.top > picture.top + PICTURE / 2 && written.bottom <= picture.bottom)
    }

    @Test fun onePictureWithTheNameOnIt() = assertEquals(1, namesOnThePage(cover("daily-1")))

    /** Its card has them in small letters: on the page they're the title under the cover. */
    @Test fun noneWithoutSiansaBeatsLargeLetters() = assertEquals(0, namesOnThePage(cover("flow-1", named = false)))

    @Test fun noneWhereTheRowHasTheNamesUnder() = assertEquals(0, namesOnThePage(cover("flow-1"), CardNames.UNDER))

    @Test fun noneOnAnyOtherPicture() = assertEquals(0, namesOnThePage(cover("flow-1"), CardNames.ON, PictureStyle.COVER))

    @Test fun noneWithoutACoverOfItsOwn() = assertEquals(0, namesOnThePage(own = null))

    private companion object { val PICTURE = 255.dp }
}
