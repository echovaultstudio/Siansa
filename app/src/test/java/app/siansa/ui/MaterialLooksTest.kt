package app.siansa.ui

import androidx.compose.ui.unit.dp
import app.siansa.data.CardNames
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.PictureStyle
import app.siansa.mix.CardRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Browse, Strip, Centre, Lead and Plain: offered for every row, swiped through, and with the row's Pictures, Names, Descriptions and Colour as every type has them. */
class MaterialLooksTest {
    private val CAROUSELS = listOf(HomeLook.BROWSE, HomeLook.STRIP, HomeLook.CENTRE, HomeLook.LEAD)

    @Test fun theyAreOfferedAfterSiansasOwn() {
        assertEquals(listOf(HomeLook.BROWSE, HomeLook.STRIP, HomeLook.CENTRE, HomeLook.LEAD, HomeLook.PLAIN), HomeLook.OFFERED.takeLast(5))
        assertEquals(setOf(HomeLook.BROWSE, HomeLook.STRIP, HomeLook.CENTRE, HomeLook.LEAD, HomeLook.PLAIN), HomeLook.MATERIAL)
        // Three across in a cog: three carousels have a whole line of their own, and Lead and Plain the next.
        assertEquals(listOf(HomeLook.BROWSE, HomeLook.STRIP, HomeLook.CENTRE), HomeLook.OFFERED.chunked(3).first { HomeLook.BROWSE in it })
        for (look in HomeLook.MATERIAL) {
            assertTrue("$look", look.kept)
            assertEquals("$look", look, HomeLook.parse("recent:${look.id}")[HomeSection.RECENT])
            assertTrue("$look has plain words", look.label.isNotBlank() && look.hint.isNotBlank() && "Material" !in look.label + look.hint)
        }
    }

    @Test fun theyAreSwipedThroughAndOneThingAloneIsAHero() {
        for (look in HomeLook.MATERIAL) {
            assertTrue("$look", swiped(look))
            assertTrue("$look", standsAlone(look, 1))
            assertFalse("$look", standsAlone(look, 2))
        }
    }

    @Test fun namesAreOnACarouselsPicturesAndUnderAPlainCardsUntilTheRowSaysOtherwise() {
        for (look in CAROUSELS) assertTrue("$look", namesOn(look, CardNames.AUTO))
        assertFalse(namesOn(HomeLook.PLAIN, CardNames.AUTO))
        for (look in HomeLook.MATERIAL) {
            assertTrue("$look", namesOn(look, CardNames.ON))
            assertFalse("$look", namesOn(look, CardNames.UNDER))
            // Where they go is a choice in every one of them.
            for (names in CardNames.entries) assertNull("$look $names", rowLines(RowOf(HomeSection.RECENT), CardRow(look, names = names)).names)
        }
    }

    @Test fun aRowOfMixesHasItsPicturesToChoose() {
        val mixes = RowOf(HomeSection.MADE_FOR_YOU)
        for (look in HomeLook.MATERIAL) {
            assertEquals("$look", listOf(PictureStyle.AUTO, PictureStyle.MOSAIC, PictureStyle.COVER), pictureChoices(mixes, CardRow(look)))
            assertNull("$look", rowLines(mixes, CardRow(look)).pictures)
            // An album has the one cover it has, as in every type.
            assertEquals("$look", emptyList<PictureStyle>(), pictureChoices(RowOf(HomeSection.RECENT), CardRow(look)))
            assertEquals("$look", "Its cover", rowLines(RowOf(HomeSection.RECENT), CardRow(look)).pictures)
        }
    }

    @Test fun aColourWhereOneShows() {
        val albums = RowOf(HomeSection.RECENT)
        // A Plain card is in its colour wherever its name is.
        for (names in CardNames.entries) assertNull("$names", rowLines(albums, CardRow(HomeLook.PLAIN, names = names)).colour)
        for (look in CAROUSELS) {
            // A name on a picture stands on the colour, as it comes and when chosen.
            assertNull("$look", rowLines(albums, CardRow(look)).colour)
            assertNull("$look", rowLines(albums, CardRow(look, names = CardNames.ON)).colour)
            // Under it the picture is as it is,
            assertEquals("$look", "Pictures as they are", rowLines(albums, CardRow(look, names = CardNames.UNDER)).colour)
            // unless the thing has no cover (a radio, On this day's colour alone), or Siansa Beats drew its artists on the colour.
            assertNull("$look", rowLines(RowOf(HomeSection.RADIOS), CardRow(look, names = CardNames.UNDER)).colour)
            assertNull("$look", rowLines(RowOf(HomeSection.ON_THIS_DAY), CardRow(look, picture = PictureStyle.PLAIN, names = CardNames.UNDER)).colour)
            assertNull("$look", rowLines(RowOf(HomeSection.MADE_FOR_YOU, beats = true), CardRow(look, picture = PictureStyle.BEATS, names = CardNames.UNDER)).colour)
        }
    }

    @Test fun aLineWhereTheresRoomForOne() {
        val albums = RowOf(HomeSection.RECENT)
        for (names in CardNames.entries) assertNull("$names", rowLines(albums, CardRow(HomeLook.PLAIN, names = names)).descriptions)
        for (look in CAROUSELS) {
            assertEquals("$look", "No room on these pictures", rowLines(albums, CardRow(look)).descriptions)
            assertNull("$look", rowLines(albums, CardRow(look, names = CardNames.UNDER)).descriptions)
        }
        // Siansa Beats writes a mix's name on its cover, and nothing else: a Plain card that is that cover has no line,
        // and its cog says so. With the name under the cover the card has its line again.
        val beats = RowOf(HomeSection.MADE_FOR_YOU, beats = true)
        assertEquals("No room on these covers", rowLines(beats, CardRow(HomeLook.PLAIN, picture = PictureStyle.BEATS)).descriptions)
        assertNull(rowLines(beats, CardRow(HomeLook.PLAIN, picture = PictureStyle.BEATS, names = CardNames.UNDER)).descriptions)
    }

    /** Each carousel is found by a tag of its own, and only a carousel has one. */
    @Test fun aCarouselHasATagOfItsOwn() {
        assertEquals(listOf("browseCarousel", "stripCarousel", "centreCarousel", "leadCarousel"), CAROUSELS.map { carouselTag(it) })
        for (look in HomeLook.entries - CAROUSELS.toSet()) assertTrue("$look", runCatching { carouselTag(look) }.isFailure)
    }

    /** A Strip with nothing to swipe stands still: its pictures side by side, none squeezed as if more followed. */
    @Test fun aStripWhosePicturesAllFitIsNoCarousel() {
        // Two fit a phone with the page's edges; three don't.
        assertTrue(stripFits(2, 360.dp))
        assertFalse(stripFits(3, 411.dp))
        // Five fit a wide screen, to the last dp.
        assertTrue(stripFits(5, 804.dp))
        assertFalse(stripFits(5, 803.dp))
        assertTrue(stripFits(1, 320.dp))
    }

    /** Lead's large picture has all the room but the small one's; a wide row has more large ones, none a long band. */
    @Test fun aLeadsLargePictureTakesTheRoomTheSmallOneLeaves() {
        val small = 56.dp + Space.Small
        assertEquals(379.dp - small, leadWidth(5, 379.dp))
        // Up to twice its height, 416 dp; past that, two large ones share the room.
        assertEquals(416.dp, leadWidth(5, 416.dp + small))
        assertEquals((500.dp - small - Space.Small) / 2, leadWidth(5, 500.dp))
        // Two pictures on a wide row are both large, with none small after them.
        assertEquals((868.dp - Space.Small) / 2, leadWidth(2, 868.dp))
    }

    @Test fun onThisDayHasNoHowManyToSet() {
        for (look in HomeLook.MATERIAL) {
            assertEquals("$look", "All of them", rowLines(RowOf(HomeSection.ON_THIS_DAY), CardRow(look)).amount)
            assertNull("$look", rowLines(RowOf(HomeSection.RECENT), CardRow(look)).amount)
        }
    }

    /** With Play on tap, a tap plays and held it opens; an artist's radio held opens its artist: both reach these cards. */
    @Test fun aHoldIsKeptForTheseCardsToo() {
        var opened = 0; var played = 0
        val album = HomeItem("a", "A", open = { opened++ }, play = { played++ }).tapped(plays = true)
        album.open(); album.hold?.invoke()
        assertEquals(1 to 1, played to opened)
        val source = java.io.File(listOf("src/main/java/app/siansa/ui/MaterialLooks.kt", "app/src/main/java/app/siansa/ui/MaterialLooks.kt").first { java.io.File(it).exists() }).readText()
        // A carousel's picture or its picture with its words, a Plain card and one that's its picture: four, and nothing else is tapped.
        assertEquals("every card here takes a tap and a hold", 4, Regex("""\.tapAndHold\(item\)""").findAll(source).count())
        assertFalse("no card takes a tap alone", "onClick = item.open, modifier" in source || ".clickable(" in source)
    }
}
