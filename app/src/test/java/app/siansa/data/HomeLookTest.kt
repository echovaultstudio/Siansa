package app.siansa.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home's rows in other looks (issue #655): what's saved, what can change, what the slim card says. */
class HomeLookTest {
    @Test fun looksSaveAndLoadAsTheyWere() {
        val looks = mapOf(HomeSection.RECENT to HomeLook.LIST, HomeSection.ADDED to HomeLook.BANNER, HomeSection.TODAY to HomeLook.GRID)
        val saved = HomeLook.format(looks)
        assertEquals("today:grid,recent:list,added:banner", saved)
        assertEquals(looks, HomeLook.parse(saved))
    }

    @Test fun unknownSectionsLooksAndAsItIsAreDropped() {
        assertEquals(mapOf(HomeSection.GENRES to HomeLook.TILES), HomeLook.parse("genres:tiles,nonsense:list,radios:sparkly,added:as_is,broken"))
        assertTrue(HomeLook.parse(null).isEmpty())
        assertTrue(HomeLook.parse("").isEmpty())
    }

    @Test fun everyRowsLookCanBeChanged() {
        // Your cards each keep theirs with the card, and the notices are always a row of chips (issue #784).
        assertEquals(listOf(HomeSection.NOTICES, HomeSection.CARDS), HomeSection.entries.filter { !it.lookable })
        assertTrue(HomeLook.parse("cards:banner").isEmpty())
        assertTrue(HomeLook.parse("notices:list").isEmpty())
    }

    /** Fourteen types, three to a line in the cog, each for a job of its own: Siansa's nine, then Material's five. */
    @Test fun aRowCanBeOneOfFourteenTypes() {
        assertEquals(
            listOf("Hero", "Carousel", "Tiles", "Stories", "Spotlight", "Wide", "Grid", "List", "Shortcuts", "Browse", "Strip", "Centre", "Lead", "Plain"),
            HomeLook.OFFERED.map { it.label },
        )
        assertEquals(HomeLook.OFFERED.toSet(), HomeLook.entries.filter { it.kept }.toSet())
        // Any row can be any of them, and one of your cards too, whatever it holds.
        for (look in HomeLook.OFFERED) {
            for (section in HomeSection.entries.filter { it.lookable }) assertEquals("$section $look", look, HomeLook.of(section, look))
            for (contents in app.siansa.mix.CardContents.entries) {
                val card = app.siansa.mix.PinnedCard("c1", "Mine", contents = contents, row = app.siansa.mix.CardRow(look))
                assertEquals("$contents $look", look, card.homeRow.look)
            }
        }
    }

    @Test fun moreOfYouIsARowOfItsOwnAfterMadeForYou() {
        // Made for you and More of you apart. A saved order from before gets it after Made for you.
        val order = HomeSection.parse("quick,made,radios")
        assertEquals(order.indexOf(HomeSection.MADE_FOR_YOU) + 1, order.indexOf(HomeSection.MORE_OF_YOU))
        assertTrue(HomeSection.MORE_OF_YOU.lookable)
        // Rearranged while it isn't listed (Siansa Beats' mixes off): it keeps its place.
        val before = listOf(HomeSection.QUICK, HomeSection.RADIOS, HomeSection.MORE_OF_YOU, HomeSection.MADE_FOR_YOU)
        assertEquals(listOf(HomeSection.RADIOS, HomeSection.MORE_OF_YOU, HomeSection.QUICK, HomeSection.MADE_FOR_YOU),
            app.siansa.ui.keepUnlisted(listOf(HomeSection.RADIOS, HomeSection.QUICK, HomeSection.MADE_FOR_YOU), before))
    }

    @Test fun siansaBeatsRowsTakeEveryType() {
        // #1261 (every row gets every option): it was the carousel and Tiles only.
        for (look in HomeLook.OFFERED) assertEquals("$look", look, HomeLook.of(HomeSection.MADE_FOR_YOU, look, beats = true))
        assertEquals(setOf(HomeSection.CAROUSEL, HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU), app.siansa.ui.beatsRows(true).keys)
    }

    @Test fun anyRowCanBeACarousel() {
        // Every look for every row, the carousel too.
        val looks = mapOf(HomeSection.RECENT to HomeLook.CAROUSEL, HomeSection.CAROUSEL to HomeLook.CAROUSEL)
        assertEquals("carousel:carousel,recent:carousel", HomeLook.format(looks))
        assertEquals(looks, HomeLook.parse(HomeLook.format(looks)))
        val item = app.siansa.ui.HomeItem("al-1", "Hell Is Just a Halfway House", subtitle = "", coverArt = "al-1", meta = "11 songs · 2024", open = {})
        val sleeve = app.siansa.ui.crateRecordOf(item)
        assertEquals(listOf("al-1"), sleeve.covers)
        assertEquals("11 songs · 2024", sleeve.caption)  // no small line: the third
        assertEquals("Radio", app.siansa.ui.crateRecordOf(item.copy(subtitle = "Radio")).caption)
        // A mix's sleeve has all its covers, for its row's Pictures to show four of them.
        assertEquals(listOf("al-1", "al-2", "al-3", "al-4"), app.siansa.ui.crateRecordOf(item.copy(mosaic = listOf("al-1", "al-2", "al-3", "al-4"))).covers)
    }

    /** A list on Home (issue #789): a Home item becomes a line, colours standing in where there's no cover. */
    @Test fun aHomeItemBecomesALineOfAList() {
        val album = app.siansa.ui.HomeItem("a", "Romance", "Fontaines D.C.", "cover-1", open = {}, play = {}, meta = "11 songs · 2024")
        val row = app.siansa.ui.coverRowOf(album)
        assertEquals("Fontaines D.C.", row.small)
        assertEquals("Romance", row.title)
        assertEquals("11 songs · 2024", row.meta)
        assertEquals("cover-1", row.cover)
        assertEquals(null, row.colors)
        val radio = app.siansa.ui.HomeItem("r", "Melancholy radio", colors = androidx.compose.ui.graphics.Color(0xFF4B2BD6) to androidx.compose.ui.graphics.Color(0xFF8FD3C8), open = {})
        val block = app.siansa.ui.coverRowOf(radio)
        assertEquals(null, block.cover)
        assertEquals(0xFF4B2BD6L to 0xFF8FD3C8L, block.colors)
        val artist = app.siansa.ui.HomeItem("x", "Someone radio", round = true, coverArt = "c", open = {}, progress = 0.4f)
        assertEquals(true, app.siansa.ui.coverRowOf(artist).round)
        assertEquals(0.4f, app.siansa.ui.coverRowOf(artist).progress)
    }

    @Test fun everyRowComesAsACardTypeAndThereIsNoAsItIs() {
        assertTrue(HomeLook.entries.none { it.label == "As it is" || it.id == "as_is" })
        // A look saved as "as it is" by an older version is dropped: the row shows the type it comes in.
        assertTrue(HomeLook.parse("added:as_is").isEmpty())
        assertEquals(HomeLook.GRID, HomeLook.default(HomeSection.QUICK))
        // The rows with one thing to play now come as a hero, whoever makes their mixes.
        for (s in listOf(HomeSection.TODAY, HomeSection.CAROUSEL, HomeSection.BOOKS, HomeSection.PODCASTS)) for (beats in listOf(false, true)) assertEquals("$s", HomeLook.BANNER, HomeLook.default(s, beats))
        for (s in listOf(HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU, HomeSection.REDISCOVER, HomeSection.RADIOS, HomeSection.PLAYLISTS, HomeSection.RECENT,
            HomeSection.ARTIST_RADIOS, HomeSection.ADDED, HomeSection.GENRES, HomeSection.RANDOM)) assertEquals("$s", HomeLook.TILES, HomeLook.default(s))
        // On this day comes as Stories, and a row with a card made for it as that card, a layout of its Hero.
        assertEquals(HomeLook.STORIES, HomeLook.default(HomeSection.ON_THIS_DAY))
        for (s in HomeSection.entries.filter { it.ownCard }) assertEquals("$s", HomeLook.BANNER to LookVariant.OWN, AppSettings().homeRow(s).let { it.look to it.layout(s) })
        // Siansa Beats' other rows come as a carousel.
        for (s in listOf(HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU)) assertEquals("$s", HomeLook.CAROUSEL, HomeLook.default(s, beats = true))
    }

    @Test fun aRowShowsTheTypeChosenElseTheOneItComesIn() {
        for (s in HomeSection.entries.filter { it.lookable }) for (beats in listOf(false, true)) {
            assertTrue("$s $beats", HomeLook.default(s, beats) in HomeLook.OFFERED)
            assertEquals(HomeLook.default(s, beats), HomeLook.of(s, null, beats))
        }
        assertEquals(HomeLook.LIST, HomeLook.of(HomeSection.RECENT, HomeLook.LIST))
        // A type there is no more is the one that does its job.
        assertEquals(HomeLook.BANNER, HomeLook.of(HomeSection.BOOKS, HomeLook.BIG))
        // Chosen and saved, the row's own type too.
        assertEquals("recent:tiles", HomeLook.format(mapOf(HomeSection.RECENT to HomeLook.TILES)))
    }
}
