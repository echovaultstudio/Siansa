package app.siansa.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.siansa.data.CardLook
import app.siansa.data.CardNames
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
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

    @Test fun aPlayButtonHasItsLookAlone() {
        val o = rowOptions(mixes, HomeLook.BUTTON, null)
        assertEquals(RowOptions(title = false, descriptions = false, pictures = emptyList(), names = false, cardColours = false, colourSets = false), o)
        assertFalse(o.colour)
    }

    @Test fun aTitleOnlyWhereThereIsAHeading() {
        // A banner and a play button say the row's name on the card.
        for (v in LookVariant.of(HomeLook.BANNER)) assertFalse(rowOptions(mixes, HomeLook.BANNER, v).title)
        assertFalse(rowOptions(HomeSection.TODAY, HomeLook.BIG, null).title)
        assertTrue(rowOptions(HomeSection.BOOKS, HomeLook.BIG, null).title)
        for (look in listOf(HomeLook.TILES, HomeLook.LIST, HomeLook.COVER_ROWS, HomeLook.GRID, HomeLook.CAROUSEL, HomeLook.COVER_GRID)) {
            assertTrue("$look", rowOptions(mixes, look, null).title)
        }
    }

    @Test fun descriptionsOnlyWhereACardShowsItsLine() {
        assertFalse(rowOptions(mixes, HomeLook.BANNER, LookVariant.CARD).descriptions)
        assertTrue(rowOptions(mixes, HomeLook.BANNER, LookVariant.HERO_THREE).descriptions)
        // Shortcut tiles show a line only as big tiles; Shortcuts' own look is that grid.
        assertFalse(rowOptions(mixes, HomeLook.GRID, LookVariant.TWO).descriptions)
        assertFalse(rowOptions(mixes, HomeLook.GRID, LookVariant.CHIPS).descriptions)
        assertTrue(rowOptions(mixes, HomeLook.GRID, LookVariant.BIG).descriptions)
        assertFalse(rowOptions(HomeSection.QUICK, HomeLook.GRID, null).descriptions)
        assertFalse(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.EVEN).descriptions)
        assertTrue(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED).descriptions)
        // A cover with its name written on it by Siansa Beats has no room for a line.
        assertFalse(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED, PictureStyle.BEATS, beats = true).descriptions)
        assertTrue(rowOptions(albums, HomeLook.TILES, null).descriptions)
        assertTrue(rowOptions(mixes, HomeLook.LIST, null).descriptions)
        // Home's own book card and the phone's For now card have none to hide.
        assertFalse(rowOptions(HomeSection.BOOKS, HomeLook.BIG, null).descriptions)
        assertFalse(rowOptions(HomeSection.CAROUSEL, HomeLook.BIG, null).descriptions)
        assertTrue(rowOptions(HomeSection.CAROUSEL, HomeLook.CAROUSEL, null, beats = true).descriptions)
    }

    @Test fun picturesOnlyTheStylesThatChangeTheRow() {
        // Mixes: every style, in the looks that draw their pictures.
        // Every look but Siansa Beats' own cover, which only a row Siansa Beats fills has (BeatsCoversTest).
        assertEquals(PictureStyle.entries.filter { it.kept } - PictureStyle.BEATS, rowOptions(mixes, HomeLook.TILES, null).pictures)
        // Today's mix's big card paints its picture; a book's and For now's are as they are.
        assertEquals(PictureStyle.entries.filter { it.kept } - PictureStyle.BEATS, rowOptions(HomeSection.TODAY, HomeLook.BIG, null).pictures)
        assertEquals(emptyList<PictureStyle>(), rowOptions(HomeSection.BOOKS, HomeLook.BIG, null).pictures)
        assertEquals(emptyList<PictureStyle>(), rowOptions(HomeSection.CAROUSEL, HomeLook.BIG, null).pictures)
        // In the carousel Auto is already the cover on its own light.
        assertFalse(PictureStyle.GLOW in rowOptions(mixes, HomeLook.CAROUSEL, null).pictures)
        // An album has one cover: nothing to choose as tiles, and only the painted styles elsewhere.
        assertEquals(emptyList<PictureStyle>(), rowOptions(albums, HomeLook.TILES, null).pictures)
        assertEquals(emptyList<PictureStyle>(), rowOptions(albums, HomeLook.LIST, null).pictures)
        // A retired style chosen before isn't offered again: the row shows Auto.
        assertFalse(PictureStyle.PILE in rowOptions(mixes, HomeLook.TILES, null, PictureStyle.PILE).pictures)
        // Radios and genres have no covers; Cover rows always show the cover.
        for (look in HomeLook.entries) assertEquals("$look", emptyList<PictureStyle>(), rowOptions(coloured, look, null).pictures)
        assertEquals(emptyList<PictureStyle>(), rowOptions(mixes, HomeLook.COVER_ROWS, null).pictures)
    }

    @Test fun namesWhereTheyCanMove() {
        assertTrue(rowOptions(albums, HomeLook.TILES, null).names)
        assertTrue(rowOptions(mixes, HomeLook.CAROUSEL, null).names)
        assertTrue(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.EVEN).names)
        // One featured always has them on the pictures.
        assertFalse(rowOptions(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED).names)
        // Every row of tiles follows it, the rows that come as tiles too; a big card has its name on it.
        assertTrue(rowOptions(mixes, HomeLook.TILES, null).names)
        assertTrue(rowOptions(coloured, HomeLook.TILES, null).names)
        assertFalse(rowOptions(HomeSection.BOOKS, HomeLook.BIG, null).names)
        assertFalse(rowOptions(mixes, HomeLook.LIST, null).names)
    }

    @Test fun colourOnlyWhereSomethingTakesIt() {
        // Albums as tiles, a list or a carousel take no card colour.
        assertFalse(rowOptions(albums, HomeLook.TILES, null).colour)
        assertFalse(rowOptions(albums, HomeLook.LIST, null).cardColours)
        assertFalse(rowOptions(mixes, HomeLook.CAROUSEL, null).cardColours)
        assertTrue(rowOptions(mixes, HomeLook.CAROUSEL, null).colourSets)
        // A carousel of covers as they are has only the fade under its names to colour.
        for (cover in listOf(PictureStyle.MOSAIC, PictureStyle.COVER)) {
            assertFalse(rowOptions(mixes, HomeLook.CAROUSEL, null, cover, placed = CardNames.UNDER).colour)
            assertTrue(rowOptions(mixes, HomeLook.CAROUSEL, null, cover, placed = CardNames.ON).colour)
        }
        assertTrue(rowOptions(mixes, HomeLook.CAROUSEL, null, PictureStyle.BEATS, beats = true, placed = CardNames.UNDER).colour)
        // An artist's round photo stands on the colour, whatever the pictures.
        assertTrue(rowOptions(HomeSection.ARTIST_RADIOS, HomeLook.CAROUSEL, null, PictureStyle.COVER, placed = CardNames.UNDER).colour)
        // Coloured tiles take the card colours; as a list or a cover grid, the sets.
        assertTrue(rowOptions(coloured, HomeLook.TILES, null).cardColours)
        assertFalse(rowOptions(coloured, HomeLook.TILES, null).colourSets)
        assertTrue(rowOptions(coloured, HomeLook.LIST, null).colourSets)
        assertFalse(rowOptions(coloured, HomeLook.LIST, null).cardColours)
        // A hero and the shortcut tiles take both.
        for (o in listOf(rowOptions(albums, HomeLook.BANNER, LookVariant.HERO), rowOptions(albums, HomeLook.GRID, null), rowOptions(HomeSection.QUICK, HomeLook.GRID, null))) {
            assertTrue(o.cardColours && o.colourSets)
        }
        // A painted picture takes a set's colours; a mosaic doesn't.
        assertFalse(rowOptions(mixes, HomeLook.TILES, null, PictureStyle.AUTO).colour)
        assertTrue(rowOptions(mixes, HomeLook.TILES, null, PictureStyle.AURA).colourSets)
        assertFalse(rowOptions(mixes, HomeLook.COVER_ROWS, null, PictureStyle.AURA).colour)
    }

    @Test fun oneColourListWhateverTheCardType() {
        val three = listOf(RowColour.COVER, RowColour.GLOW, RowColour.MOOD)
        for (section in listOf(mixes, coloured, HomeSection.QUICK, HomeSection.TODAY)) for (look in HomeLook.offered(section)) {
            val options = rowOptions(section, look, null, PictureStyle.AURA)
            // A card type that shows no colour has the one chosen alone.
            assertEquals("$section as $look", if (options.colour) three else listOf(RowColour.MOOD), rowColours(options, RowColour.MOOD))
        }
        // Shortcut tiles are plain until a colour is chosen, so they can go back to it.
        assertEquals(RowColour.entries.toList(), rowColours(rowOptions(mixes, HomeLook.GRID, null), RowColour.COVER, plain = true))
    }

    @Test fun noCardColourPaintsAPicture() {
        // Every colour that's kept is the picture's own, and a retired one is read as one of them.
        for (look in CardLook.entries) assertEquals("$look", null, lookPaint(look))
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
            SiansaTheme { HomeLookDialog(HomeSection.RECENT, HomeLook.BUTTON, titleShown = true, onTitleShown = {}, onPick = {}, onDismiss = {}, sheet = false) }
        }
        compose.onNodeWithTag("rowOnHome").assertIsDisplayed()
        compose.onNodeWithTag("rowLook").assertIsDisplayed()
        for (gone in listOf("homeTitleShown", "homeCardLines", "rowPicture", "rowNames", "rowColour")) compose.onNodeWithTag(gone).assertDoesNotExist()
    }

    @Test fun theCogOfMixesAsTilesHasThemAllButColour() {
        compose.setContent {
            SiansaTheme { HomeLookDialog(HomeSection.MADE_FOR_YOU, HomeLook.TILES, titleShown = true, onTitleShown = {}, onPick = {}, onDismiss = {}, sheet = false) }
        }
        for (there in listOf("homeTitleShown", "homeCardLines", "rowPicture", "rowNames", "rowSize")) compose.onNodeWithTag(there).assertExists()
        compose.onNodeWithTag("rowColour").assertDoesNotExist()
    }
}
