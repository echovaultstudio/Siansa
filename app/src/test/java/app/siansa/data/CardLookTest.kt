package app.siansa.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** How Home's cards' colours are kept (25 Nov: Your listening's six colours). */
class CardLookTest {
    @Test fun sectionsOwnLooksAreKeptAndReadBack() {
        val looks = mapOf(HomeSection.TODAY to CardLook.PLUM, HomeSection.RADIOS to CardLook.COVER)
        assertEquals("today:plum,radios:cover", CardLook.format(looks))
        assertEquals(looks, CardLook.parse("today:plum,radios:cover"))
    }

    @Test fun unknownAndAsHomeAreDropped() {
        assertEquals(mapOf(HomeSection.BOOKS to CardLook.EMBER), CardLook.parse("books:ember,nope:teal,today:as_home,radios:loud,broken"))
        assertEquals(emptyMap<HomeSection, CardLook>(), CardLook.parse(null))
        assertEquals(emptyMap<HomeSection, CardLook>(), CardLook.parse(""))
    }

    /** The glass look keeps the colours that come from a card's own picture (docs/glass/states.md). */
    @Test fun onlyTheColoursFromThePictureAreKept() {
        assertEquals(listOf(CardLook.COVER), CardLook.forHome)
        assertEquals(CardLook.COVER, CardLook.DEFAULT)
        assertEquals(listOf(CardLook.AS_HOME, CardLook.COVER), CardLook.entries.filter { it.kept })
        // A fixed fill chosen before is read as Home's own, and paints as From its cover.
        for (look in CardLook.entries.filter { !it.kept }) {
            assertEquals("$look", CardLook.AS_HOME, look.now)
            assertEquals("$look", CardLook.COVER, look.resolved)
        }
        assertEquals(CardLook.COVER, CardLook.AS_HOME.resolved)
        assertEquals("As Home", CardLook.AS_HOME.label)
        assertNull(CardLook.of("edge"))
    }

    @Test fun retiredPicturesAndColourSetsAreReadAsTheFirstKept() {
        assertEquals(listOf(PictureStyle.AUTO, PictureStyle.MOSAIC, PictureStyle.COVER, PictureStyle.BEATS), PictureStyle.entries.filter { it.kept })
        for (style in PictureStyle.entries) assertEquals("$style", if (style.kept) style else PictureStyle.AUTO, style.now)
        assertEquals(listOf(PictureColours.COVERS, PictureColours.GLOW, PictureColours.MOOD), PictureColours.entries.filter { it.kept })
        for (set in PictureColours.entries) assertEquals("$set", if (set.kept) set else PictureColours.COVERS, set.now)
    }

    @Test fun lookChosenBeforeAreReadAsTheNearestColour() {
        assertEquals(CardLook.VIVID, CardLook.of("vivid"))
        assertEquals(mapOf(HomeSection.TODAY to CardLook.VIVID), CardLook.parse("today:vivid"))
        assertEquals(CardLook.INK, CardLook.of("soft"))
        assertEquals(CardLook.INK, CardLook.of("plain"))
        assertEquals(CardLook.COVER, CardLook.of("artwork"))
        assertEquals(mapOf(HomeSection.TODAY to CardLook.INK, HomeSection.BOOKS to CardLook.COVER), CardLook.parse("today:soft,books:artwork"))
    }
}
