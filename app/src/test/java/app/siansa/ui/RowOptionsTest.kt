package app.siansa.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.siansa.data.CardNames
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.siansa.data.LookVariant
import app.siansa.data.PictureStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A row's cog offers only what does something for it. The cases are what was measured that day: every look drawn with every choice, and the pictures compared.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class RowOptionsTest {
    @get:Rule val compose = createComposeRule()

    private val mixes = HomeSection.MADE_FOR_YOU
    private val albums = HomeSection.RECENT
    private val coloured = HomeSection.RADIOS

    @Test fun anAlbumsListHasLittleToChoose() {
        assertEquals(RowOptions(title = true, descriptions = true, pictures = emptyList(), names = false, colour = true), rowOptions(albums, HomeLook.LIST, null))
    }

    @Test fun aTitleOnlyWhereThereIsAHeading() {
        // A hero and a wide card say what they are on the card.
        for (v in LookVariant.of(HomeLook.BANNER)) assertFalse(rowOptions(mixes, HomeLook.BANNER, v).title)
        assertFalse(rowOptions(mixes, HomeLook.GRID, LookVariant.WIDE).title)
        for (look in HomeLook.OFFERED - HomeLook.BANNER) assertTrue("$look", rowOptions(mixes, look, null).title)
    }

    @Test fun descriptionsOnlyWhereACardShowsItsLine() {
        for (v in LookVariant.of(HomeLook.BANNER)) assertTrue(rowOptions(mixes, HomeLook.BANNER, v).descriptions)
        // Small shortcut tiles have room for a name alone; a wide card has a line.
        assertFalse(rowOptions(mixes, HomeLook.GRID, LookVariant.TWO).descriptions)
        assertFalse(rowOptions(HomeSection.QUICK, HomeLook.GRID, null).descriptions)
        assertTrue(rowOptions(mixes, HomeLook.GRID, LookVariant.WIDE).descriptions)
        assertFalse(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.EVEN).descriptions)
        assertTrue(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED).descriptions)
        // A cover with its name written on it by Siansa Beats has no room for a line.
        assertFalse(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED, PictureStyle.BEATS, beats = true).descriptions)
        for (look in listOf(HomeLook.TILES, HomeLook.LIST, HomeLook.CAROUSEL)) assertTrue("$look", rowOptions(mixes, look, null).descriptions)
    }

    @Test fun picturesOnlyTheStylesThatChangeTheRow() {
        // Mixes: every style, in every type, but Siansa Beats' own cover, which only a row Siansa Beats fills has (BeatsCoversTest).
        for (look in HomeLook.OFFERED) assertEquals("$look", PictureStyle.entries.filter { it.kept } - PictureStyle.BEATS, rowOptions(mixes, look, null).pictures)
        // An album has one cover and a radio none: nothing to choose.
        for (look in HomeLook.OFFERED) for (section in listOf(albums, coloured, HomeSection.BOOKS)) assertEquals("$section $look", emptyList<PictureStyle>(), rowOptions(section, look, null).pictures)
        // A retired style chosen before isn't offered again: the row shows Auto.
        assertFalse(PictureStyle.PILE in rowOptions(mixes, HomeLook.TILES, null, PictureStyle.PILE).pictures)
    }

    @Test fun namesWhereTheyCanMove() {
        assertTrue(rowOptions(albums, HomeLook.TILES, null).names)
        assertTrue(rowOptions(mixes, HomeLook.CAROUSEL, null).names)
        assertTrue(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.EVEN).names)
        // One featured always has them on the pictures.
        assertFalse(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED).names)
        // Every row of tiles follows it, the rows that come as tiles too; a hero and a list have the name beside the picture.
        assertTrue(rowOptions(mixes, HomeLook.TILES, null).names)
        assertTrue(rowOptions(coloured, HomeLook.TILES, null).names)
        assertFalse(rowOptions(HomeSection.BOOKS, HomeLook.BANNER, null).names)
        assertFalse(rowOptions(mixes, HomeLook.LIST, null).names)
    }

    @Test fun colourOnlyWhereACardShowsOne() {
        // Covers as they are, with the names under them, show none.
        assertFalse(rowOptions(albums, HomeLook.TILES, null).colour)
        assertFalse(rowOptions(mixes, HomeLook.TILES, null, PictureStyle.AUTO).colour)
        for (cover in listOf(PictureStyle.MOSAIC, PictureStyle.COVER)) assertFalse(rowOptions(mixes, HomeLook.CAROUSEL, null, cover, placed = CardNames.UNDER).colour)
        // A name on a cover stands on the card's colour.
        for (look in listOf(HomeLook.TILES, HomeLook.CAROUSEL, HomeLook.COVER_GRID)) assertTrue("$look", rowOptions(albums, look, null, placed = CardNames.ON).colour)
        // So does a cover Siansa Beats drew, and an artist's round photo.
        for (look in HomeLook.OFFERED) assertTrue("$look", rowOptions(mixes, look, null, PictureStyle.BEATS, beats = true, placed = CardNames.UNDER).colour)
        assertTrue(rowOptions(HomeSection.ARTIST_RADIOS, HomeLook.CAROUSEL, null, PictureStyle.COVER, placed = CardNames.UNDER).colour)
        // A radio is all colour, in every type.
        for (look in HomeLook.OFFERED) assertTrue("$look", rowOptions(coloured, look, null).colour)
        // Heroes, shortcuts, lists and a featured grid are cards of their own.
        for (section in listOf(albums, mixes, HomeSection.QUICK)) {
            for (look in listOf(HomeLook.BANNER, HomeLook.GRID, HomeLook.LIST)) assertTrue("$section $look", rowOptions(section, look, null).colour)
            assertTrue("$section", rowOptions(section, HomeLook.COVER_GRID, LookVariant.FEATURED).colour)
        }
    }

    /** Mood for a card with no songs (a radio): the mood nearest its own colour. */
    @Test fun aRadiosMoodIsTheOneNearestItsColour() {
        fun mood(id: String) = app.siansa.mix.moodRadios.first { it.id == id }.let { r ->
            moodName(nearestMoodPaint(androidx.compose.ui.graphics.Color(r.colors.first) to androidx.compose.ui.graphics.Color(r.colors.second)))
        }
        assertEquals("Relaxed", mood("chill"))
        assertEquals("Intense", mood("workout"))
        assertEquals("Party", mood("party"))
        assertEquals("Sad", mood("melancholy"))
    }

    @Test fun theCogShowsOnlyThoseLines() {
        compose.setContent {
            SiansaTheme { HomeLookDialog(HomeSection.RECENT, HomeLook.LIST, titleShown = true, onTitleShown = {}, onPick = {}, onDismiss = {}, sheet = false) }
        }
        compose.onNodeWithTag("rowOnHome").assertIsDisplayed()
        compose.onNodeWithTag("rowLook").assertIsDisplayed()
        // A list's panes are in its pictures' colour.
        compose.onNodeWithTag("rowColour").assertExists()
        for (gone in listOf("rowStyle", "rowSize", "rowPicture", "rowNames")) compose.onNodeWithTag(gone).assertDoesNotExist()
    }

    @Test fun theCogOfMixesAsTilesHasThemAllButColour() {
        compose.setContent {
            SiansaTheme { HomeLookDialog(HomeSection.MADE_FOR_YOU, HomeLook.TILES, titleShown = true, onTitleShown = {}, onPick = {}, onDismiss = {}, sheet = false) }
        }
        for (there in listOf("homeTitleShown", "homeCardLines", "rowPicture", "rowNames", "rowSize")) compose.onNodeWithTag(there).assertExists()
        compose.onNodeWithTag("rowColour").assertDoesNotExist()
    }

    /** Shortcuts as small tiles have how many; as one wide card there's nothing to count. */
    @Test fun aWideCardHasNoTilesToCount() {
        var variant by mutableStateOf<LookVariant?>(null)
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.key(variant) {
                    HomeLookDialog(HomeSection.RECENT, HomeLook.GRID, titleShown = true, onTitleShown = {}, onPick = {}, onDismiss = {}, variant = variant, sheet = false)
                }
            }
        }
        compose.onNodeWithTag("rowTiles").assertExists()
        variant = LookVariant.WIDE
        compose.onNodeWithTag("rowTiles").assertDoesNotExist()
        compose.onNodeWithTag("rowStyle").assertExists()
    }
}
