package app.siansa.ui

import app.siansa.data.CardNames
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
import app.siansa.data.PictureStyle
import app.siansa.mix.CardRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which of a cog's lines are a choice and which the row's card type settles, saying how. The cases are what was measured:
 * every look drawn with every choice, and the pictures compared.
 */
class RowLinesTest {
    private val mixes = HomeSection.MADE_FOR_YOU
    private val albums = HomeSection.RECENT
    private val coloured = HomeSection.RADIOS

    private fun lines(section: HomeSection, look: HomeLook, variant: LookVariant? = null, picture: PictureStyle = PictureStyle.AUTO, names: CardNames = CardNames.AUTO, beats: Boolean = false) =
        rowLines(RowOf(section, beats = beats), CardRow(look, variant, picture = picture, names = names))

    private fun pictures(section: HomeSection, look: HomeLook = HomeLook.TILES, picture: PictureStyle = PictureStyle.AUTO, beats: Boolean = false) =
        pictureChoices(RowOf(section, beats = beats), CardRow(look, picture = picture))

    @Test fun anAlbumsListHasItsShowLinesAndItsColourToChoose() {
        assertEquals(RowLines(layout = "Up to four to a card", pictures = "Its cover", names = "Beside the picture"), lines(albums, HomeLook.LIST))
    }

    @Test fun aTitleEverywhereButOnASlimCard() {
        // The one slim card is the row itself; Shortcuts has one for each of its own.
        assertEquals("The card says it", lines(mixes, HomeLook.GRID, LookVariant.WIDE).title)
        assertNull(lines(HomeSection.QUICK, HomeLook.GRID, LookVariant.WIDE).title)
        // A hero has the row's name on it, which can be hidden too.
        for (look in HomeLook.OFFERED) for (v in LookVariant.of(look).ifEmpty { listOf(null) } - LookVariant.WIDE) assertNull("$look $v", lines(mixes, look, v).title)
    }

    @Test fun descriptionsOnlyWhereACardShowsItsLine() {
        for (v in LookVariant.of(HomeLook.BANNER)) assertNull(lines(mixes, HomeLook.BANNER, v).descriptions)
        // Small shortcut tiles have room for a name alone; a slim card has a line.
        assertNotNull(lines(mixes, HomeLook.GRID, LookVariant.TWO).descriptions)
        assertNotNull(lines(HomeSection.QUICK, HomeLook.GRID).descriptions)
        assertNull(lines(mixes, HomeLook.GRID, LookVariant.WIDE).descriptions)
        assertNotNull(lines(mixes, HomeLook.COVER_GRID, LookVariant.EVEN).descriptions)
        assertNull(lines(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED).descriptions)
        // A cover with its name written on it by Siansa Beats has no room for a line.
        assertNotNull(lines(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED, PictureStyle.BEATS, beats = true).descriptions)
        for (look in listOf(HomeLook.TILES, HomeLook.LIST, HomeLook.CAROUSEL, HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE)) assertNull("$look", lines(mixes, look).descriptions)
    }

    @Test fun blackAndWhiteWhereverThereIsAPicture() {
        for (look in HomeLook.OFFERED) {
            for (section in listOf(mixes, albums, HomeSection.ARTIST_RADIOS, HomeSection.QUICK, HomeSection.TIME_MACHINE)) assertNull("$look $section", lines(section, look).blackWhite)
            assertEquals("$look", "No pictures", lines(coloured, look).blackWhite)
            assertEquals("$look", "No pictures", lines(HomeSection.ON_THIS_DAY, look, picture = PictureStyle.PLAIN).blackWhite)
        }
    }

    @Test fun aLayoutWhereThereAreSeveral() {
        val fixed = HomeLook.OFFERED.associateWith { lines(mixes, it).layout }.filterValues { it != null }
        assertEquals(mapOf(HomeLook.CAROUSEL to "The middle one large", HomeLook.STORIES to "Side by side", HomeLook.SPOTLIGHT to "One at a time", HomeLook.LIST to "Up to four to a card",
            HomeLook.BROWSE to "One large, the rest smaller", HomeLook.STRIP to "All one size", HomeLook.CENTRE to "One large, the ones beside it peeking in",
            HomeLook.LEAD to "One large, the next one peeking in", HomeLook.PLAIN to "Side by side"), fixed)
        // Said only of a type with one way to be laid out, and Tiles has its sizes.
        for (look in HomeLook.OFFERED - HomeLook.TILES) assertEquals("$look", LookVariant.of(look).isEmpty(), look in fixed)
    }

    @Test fun howManyWhereItCanBeCounted() {
        assertEquals("One", lines(mixes, HomeLook.BANNER, LookVariant.HERO).amount)
        assertEquals("Four", lines(mixes, HomeLook.BANNER, LookVariant.HERO_THREE).amount)
        assertEquals("Six", lines(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED).amount)
        assertNull(lines(mixes, HomeLook.COVER_GRID, LookVariant.EVEN).amount)
        assertNull(lines(mixes, HomeLook.GRID, LookVariant.TWO).amount)
        assertEquals("One card", lines(mixes, HomeLook.GRID, LookVariant.WIDE).amount)
        // Shortcuts' slim cards are counted as its tiles are.
        assertNull(lines(HomeSection.QUICK, HomeLook.GRID, LookVariant.WIDE).amount)
        for (look in listOf(HomeLook.TILES, HomeLook.CAROUSEL, HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE, HomeLook.LIST)) {
            assertNull("$look", lines(mixes, look).amount)
            // It never has more than four, picked under Which cards.
            assertEquals("$look", "All of them", lines(HomeSection.ON_THIS_DAY, look).amount)
        }
    }

    @Test fun picturesOnlyTheStylesThatChangeTheRow() {
        val covers = listOf(PictureStyle.AUTO, PictureStyle.MOSAIC, PictureStyle.COVER)
        // Mixes: every style, in every type, but the ones that are other rows' (BeatsCoversTest, and On this day's own).
        for (look in HomeLook.OFFERED) assertEquals("$look", covers, pictures(mixes, look))
        for (look in HomeLook.OFFERED) assertEquals("$look", covers + PictureStyle.ARTISTS + PictureStyle.PLAIN, pictures(HomeSection.ON_THIS_DAY, look))
        // An album has one cover and a radio none: nothing to choose, and the line says what they have.
        for (look in HomeLook.OFFERED) for ((section, says) in mapOf(albums to "Its cover", coloured to "Its colour", HomeSection.BOOKS to "Its cover", HomeSection.ARTIST_RADIOS to "Its photo")) {
            assertEquals("$section $look", emptyList<PictureStyle>(), pictures(section, look))
            assertEquals("$section $look", says, lines(section, look).pictures)
        }
        for (look in HomeLook.OFFERED) assertNull("$look", lines(mixes, look).pictures)
        // A retired style chosen before isn't offered again: the row shows Auto.
        assertFalse(PictureStyle.PILE in pictures(mixes, picture = PictureStyle.PILE))
    }

    @Test fun namesWhereTheyCanMove() {
        for (section in listOf(albums, mixes, coloured)) {
            for (look in listOf(HomeLook.TILES, HomeLook.CAROUSEL, HomeLook.COVER_GRID) + HomeLook.MATERIAL) assertNull("$section $look", lines(section, look).names)
        }
        // One featured always has them on the pictures, and a card painted for each thing has them on it.
        assertEquals("On the card", lines(mixes, HomeLook.COVER_GRID, LookVariant.FEATURED).names)
        for (look in listOf(HomeLook.BANNER, HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE)) assertEquals("$look", "On the card", lines(mixes, look).names)
        for (look in listOf(HomeLook.LIST, HomeLook.GRID)) assertEquals("$look", "Beside the picture", lines(mixes, look).names)
    }

    @Test fun colourOnlyWhereACardShowsOne() {
        // Covers as they are, with the names under them, show none.
        for (look in listOf(HomeLook.TILES, HomeLook.COVER_GRID)) assertEquals("$look", "Covers as they are", lines(albums, look).colour)
        for (cover in listOf(PictureStyle.MOSAIC, PictureStyle.COVER)) for (look in listOf(HomeLook.TILES, HomeLook.COVER_GRID, HomeLook.CAROUSEL)) assertNotNull("$look $cover", lines(mixes, look, picture = cover, names = CardNames.UNDER).colour)
        // Auto sets one cover on the card's colour where a mix's covers don't sit well together, and in a carousel any.
        for (look in listOf(HomeLook.TILES, HomeLook.COVER_GRID, HomeLook.CAROUSEL)) assertNull("$look", lines(mixes, look, names = CardNames.UNDER).colour)
        assertNull(lines(albums, HomeLook.CAROUSEL, names = CardNames.UNDER).colour)
        // A name on a cover stands on the card's colour.
        for (look in listOf(HomeLook.TILES, HomeLook.CAROUSEL, HomeLook.COVER_GRID)) assertNull("$look", lines(albums, look, names = CardNames.ON).colour)
        // So does a cover Siansa Beats drew, no picture at all, and an artist's round photo.
        for (look in HomeLook.OFFERED) assertNull("$look", lines(mixes, look, picture = PictureStyle.BEATS, beats = true, names = CardNames.UNDER).colour)
        assertNull(lines(HomeSection.ON_THIS_DAY, HomeLook.TILES, picture = PictureStyle.PLAIN, names = CardNames.UNDER).colour)
        assertNull(lines(HomeSection.ARTIST_RADIOS, HomeLook.CAROUSEL, picture = PictureStyle.COVER, names = CardNames.UNDER).colour)
        // Under its name in a tile a photo is as it is.
        assertNotNull(lines(HomeSection.ON_THIS_DAY, HomeLook.TILES, picture = PictureStyle.ARTISTS, names = CardNames.UNDER).colour)
        // A radio is all colour, in every type.
        for (look in HomeLook.OFFERED) assertNull("$look", lines(coloured, look).colour)
        // The others are cards of their own.
        for (section in listOf(albums, mixes, HomeSection.QUICK)) {
            for (look in HomeLook.OFFERED - HomeLook.TILES - HomeLook.CAROUSEL - HomeLook.COVER_GRID) assertNull("$section $look", lines(section, look).colour)
            assertNull("$section", lines(section, HomeLook.COVER_GRID, LookVariant.FEATURED).colour)
        }
    }

    /** Shortcuts holds things with no cover, which are all colour: its Colour is a choice whatever its pictures. */
    @Test fun shortcutsAlwaysHaveAColour() {
        for (look in HomeLook.OFFERED) for (picture in listOf(PictureStyle.AUTO, PictureStyle.MOSAIC, PictureStyle.COVER)) for (names in CardNames.entries) {
            assertNull("$look $picture $names", lines(HomeSection.QUICK, look, picture = picture, names = names).colour)
        }
    }

    /** A round photo has its name under it in tiles and an even grid, so there its row has no Names to choose, nor a colour for them to stand on. */
    @Test fun aRowOfPhotosHasItsNamesUnderThem() {
        val radios = HomeSection.ARTIST_RADIOS
        for ((look, variant) in listOf(HomeLook.TILES to null, HomeLook.COVER_GRID to LookVariant.EVEN)) {
            assertEquals("$look", "Under the photo", lines(radios, look, variant).names)
            assertEquals("$look", "Under the photo", lines(HomeSection.ON_THIS_DAY, look, variant, picture = PictureStyle.ARTISTS).names)
            assertNull("$look", lines(HomeSection.ON_THIS_DAY, look, variant).names)
            // Names on the picture, chosen while it was another card type, paints nothing here.
            assertNotNull("$look", lines(radios, look, variant, names = CardNames.ON).colour)
        }
        // In a carousel its name can be on the photo.
        for (look in listOf(HomeLook.CAROUSEL) + HomeLook.MATERIAL) assertNull("$look", lines(radios, look).names)
    }

    /** A radio and a genre are a name alone, so there are no descriptions to hide; a row's one slim card names its first three. */
    @Test fun aRadioHasNoDescriptions() {
        for (section in listOf(coloured, HomeSection.GENRES)) for (look in HomeLook.OFFERED) for (v in LookVariant.of(look).ifEmpty { listOf(null) }) {
            assertEquals("$section $look $v", v != LookVariant.WIDE, lines(section, look, v).descriptions != null)
        }
    }

    /** Wide's two layouts are with and without Play, which a radio, a genre and an artist's radio have none of: a tap plays them. */
    @Test fun wideHasNoPlayToLeaveOutWhereATapPlays() {
        for (section in listOf(coloured, HomeSection.GENRES, HomeSection.ARTIST_RADIOS)) assertEquals("$section", "A tap plays it", lines(section, HomeLook.WIDE).layout)
        for (section in listOf(mixes, albums, HomeSection.ON_THIS_DAY, HomeSection.QUICK)) assertNull("$section", lines(section, HomeLook.WIDE).layout)
    }

    /** Colour alone always has a colour: None isn't offered for it, and a row saved with both, or following a Home without colour, is drawn in its cover's. */
    @Test fun colourAloneIsNeverWithoutAColour() {
        val day = RowOf(HomeSection.ON_THIS_DAY)
        val alone = CardRow(HomeLook.STORIES, picture = PictureStyle.PLAIN)
        assertFalse(RowColour.NONE in rowColours(day, alone))
        assertTrue(RowColour.NONE in rowColours(day, CardRow(HomeLook.STORIES, picture = PictureStyle.COVER)))
        val both = alone.withColour(PictureColours.NONE)
        assertEquals(PictureColours.COVERS, both.colourDrawn(PictureColours.GLOW))
        assertEquals(PictureColours.COVERS, rowColourShown(day, both))
        // As Home, where Home has none.
        assertEquals(PictureColours.COVERS, alone.colourDrawn(PictureColours.NONE))
        assertEquals(null, rowColourShown(day, alone))
        assertEquals(PictureColours.GLOW, alone.colourDrawn(PictureColours.GLOW))
        assertEquals(PictureColours.GLOW, alone.withColour(PictureColours.GLOW).colourDrawn(PictureColours.NONE))
        // With pictures, None stays None.
        assertEquals(PictureColours.NONE, CardRow(HomeLook.STORIES).withColour(PictureColours.NONE).colourDrawn(PictureColours.COVERS))
        assertEquals(PictureColours.NONE, CardRow(HomeLook.STORIES).colourDrawn(PictureColours.NONE))
    }

    /** Glow, and Aura with it, is left out of a row's Colour where a cover fills its card with the name on it, and kept while it's the one chosen. */
    @Test fun glowOnlyWhereThereIsRoomForIt() {
        fun offered(section: HomeSection, row: CardRow): Boolean = rowColours(RowOf(section), row).let { colours ->
            if (row.ownColour == null) assertEquals("Aura as Glow", RowColour.GLOW in colours, RowColour.AURA in colours)
            RowColour.GLOW in colours
        }
        for (look in listOf(HomeLook.BROWSE, HomeLook.STRIP, HomeLook.CENTRE, HomeLook.LEAD)) {
            assertFalse("$look", offered(albums, CardRow(look)))
            assertFalse("$look", offered(mixes, CardRow(look, picture = PictureStyle.MOSAIC)))
            // Auto sets a mix's one cover on its own light, and a radio is all colour.
            assertTrue("$look", offered(mixes, CardRow(look)))
            assertTrue("$look", offered(coloured, CardRow(look)))
            assertTrue("$look", offered(HomeSection.QUICK, CardRow(look, picture = PictureStyle.COVER)))
            assertTrue("$look: the one chosen stays", offered(albums, CardRow(look).withColour(PictureColours.GLOW)))
        }
        assertFalse(offered(albums, CardRow(HomeLook.COVER_GRID, LookVariant.FEATURED)))
        assertFalse(offered(albums, CardRow(HomeLook.TILES, names = CardNames.ON)))
        assertTrue(offered(albums, CardRow(HomeLook.CAROUSEL, names = CardNames.ON)))
        assertFalse(offered(mixes, CardRow(HomeLook.CAROUSEL, picture = PictureStyle.COVER, names = CardNames.ON)))
        // A card painted in its colour has room for it, whatever its picture.
        for (look in listOf(HomeLook.BANNER, HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE, HomeLook.LIST, HomeLook.GRID, HomeLook.PLAIN)) assertTrue("$look", offered(albums, CardRow(look)))
        assertEquals(RowColour.entries, rowColours(RowOf(albums), CardRow(HomeLook.STORIES)))
    }

    /** Your listening's pages, where you're heading and the sound map: the card says most of it by itself; as any other type they're like the rest. */
    @Test fun theCardARowComesWithHasItsOwnWords() {
        for (section in HomeSection.entries.filter { it.ownCard }) {
            val own = lines(section, HomeLook.BANNER)
            assertNull("$section", own.title)
            assertNull("$section: its layout is one of its Hero's", own.layout)
            assertTrue("$section", listOf(own.descriptions, own.amount, own.names).none { it == null })
            for (look in cardTypes(RowOf(section)) - HomeLook.BANNER) assertEquals("$section $look", lines(if (section == HomeSection.TIME_MACHINE) albums else mixes, look).copy(pictures = null, amount = null), lines(section, look).copy(pictures = null, amount = null))
        }
        assertNull(lines(HomeSection.TIME_MACHINE, HomeLook.BANNER).colour)
        // The map's colours are its sides'.
        assertEquals("Each side its own", lines(HomeSection.PORTAL_MAP, HomeLook.BANNER).colour)
        assertEquals("Each side its own", lines(HomeSection.SHOWN_MAP, HomeLook.BANNER).colour)
        assertNull(lines(HomeSection.PORTAL_HEADING, HomeLook.BANNER).colour)
    }

    /** The Portal's parts have five things at most, so there's nothing to hold them to; one mix has no next three, and no type made for several. */
    @Test fun aRowOfAFewThingsHasFewerChoices() {
        val portal = HomeSection.entries.filter { it.portal }
        for (section in portal) for (look in cardTypes(RowOf(section)).filter(::swiped)) assertEquals("$section $look", "All of them", lines(section, look).amount)
        assertEquals(setOf(HomeSection.TODAY, HomeSection.PORTAL_HEADING, HomeSection.SHOWN_HEADING), HomeSection.entries.filter { cardTypes(RowOf(it)) != HomeLook.OFFERED }.toSet())
        assertEquals(listOf(LookVariant.OWN, LookVariant.HERO), layoutChoices(RowOf(HomeSection.PORTAL_HEADING), HomeLook.BANNER))
        assertEquals("On its own", lines(HomeSection.TODAY, HomeLook.BANNER).layout)
        // The two of then and now are one row of tiles, whatever number of rows.
        assertEquals("All of them", lines(HomeSection.PORTAL_THEN, HomeLook.GRID).amount)
        assertNull(lines(HomeSection.PORTAL_CHARTS, HomeLook.GRID).amount)
    }

    /** Your listening's own card always has a colour, so None isn't a choice there; as another card type it is. */
    @Test fun yourListeningsOwnCardIsOfferedNoNone() {
        val of = RowOf(HomeSection.TIME_MACHINE)
        val bare = CardRow(HomeLook.BANNER, LookVariant.OWN).withColour(PictureColours.NONE)
        assertFalse(RowColour.NONE in rowColours(of, bare))
        assertEquals(PictureColours.COVERS, rowColourShown(of, bare))
        assertTrue(RowColour.NONE in rowColours(of, bare.copy(look = HomeLook.TILES, variant = null)))
        assertTrue(RowColour.NONE in rowColours(RowOf(HomeSection.PORTAL_HEADING), bare))
    }

    /** What the log says of a change: only what changed, in the cog's own words. */
    @Test fun aChangeIsSaidInAFewWords() {
        val was = CardRow(HomeLook.TILES)
        assertEquals("", rowChanges(albums, was, was))
        assertEquals("card type Stories, title hidden", rowChanges(albums, was, was.copy(look = HomeLook.STORIES, title = false)))
        assertEquals("layout With its pages", rowChanges(HomeSection.TIME_MACHINE, was.copy(variant = LookVariant.HERO), was.copy(variant = LookVariant.OWN)))
        assertEquals("a grid of 2×4, descriptions hidden, colour None", rowChanges(albums, was, was.copy(columns = 2, rows = 4, lines = false).withColour(PictureColours.NONE)))
        assertEquals("black and white on", rowChanges(albums, was, was.copy(blackWhite = true)))
        assertEquals("colour as Home", rowChanges(albums, was.withColour(PictureColours.GLOW), was))
    }
}
