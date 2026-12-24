package app.siansa.tvapp

import app.siansa.data.AppSettings
import app.siansa.data.CoverGridSize
import app.siansa.data.HomeLook
import app.siansa.data.HomeRow
import app.siansa.data.HomeSection
import app.siansa.data.PictureColours
import app.siansa.mix.CardContents
import app.siansa.mix.CardLook
import app.siansa.mix.CardRow
import app.siansa.mix.PinnedCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Your cards on the TV's Home (issue #895): each a row of its own, where Arrange Home put it. */
class TvCardsTest {
    private val mine = PinnedCard("c1", "Late night jazz")
    private val books = PinnedCard("c2", "My books", contents = CardContents.BOOKS)

    @Test fun cardsAreRowsWhereArrangeHomePutThem() {
        // As they came: where Your cards is in Home's order.
        val rows = tvRows(AppSettings(), listOf(mine))
        val at = rows.indexOf(HomeRow.card("c1"))
        assertTrue(at >= 0)
        // Saved with a card first: it's first (after notices, which the TV shows as its pills).
        val saved = AppSettings(homeRows = "notices,card:c1,quick,today")
        assertEquals(HomeRow.card("c1"), tvRows(saved, listOf(mine)).first())
    }

    @Test fun aCardOfBooksIsntOnTheTv() {
        assertFalse(tvRows(AppSettings(), listOf(mine, books)).any { it.card == "c2" })
    }

    @Test fun movingACardSkipsWhatTheTvDoesntList() {
        val all = HomeRow.of(AppSettings().homeOrder, "notices,card:c1,quick,today", listOf("c1"))
        val listed = tvRows(AppSettings(homeRows = "notices,card:c1,quick,today"), listOf(mine)).toSet()
        val moved = movedAmong(all, HomeRow.card("c1"), up = false) { it in listed }
        assertEquals(listOf(HomeRow.of(HomeSection.QUICK), HomeRow.card("c1")), moved.filter { it in listed }.take(2))
        // Notices stay first: the TV doesn't list it, so nothing swaps with it.
        assertEquals(HomeRow.of(HomeSection.NOTICES), moved.first())
    }

    @Test fun aCardSaysHowItShows() {
        assertEquals("Your card · Shown · Tiles", cardSummary(mine))
        assertEquals("Your card · Hidden", cardSummary(mine.copy(shown = false)))
        assertEquals("Your card · Shown · Grid 4×2 · no title",
            cardSummary(mine.copy(row = CardRow(HomeLook.COVER_GRID, title = false, columns = 4, rows = 2))))
        assertEquals("Your card · Shown · Tiles · its own colour: Mood", cardSummary(mine.copy(row = CardRow(HomeLook.TILES).withColour(PictureColours.MOOD))))
        // A card's carousel or banner isn't drawn on the TV: Tiles.
        assertEquals("Your card · Shown · Tiles", cardSummary(mine.copy(look = CardLook.BANNER)))
    }

    @Test fun aCardsGridKeepsToThePhonesBounds() {
        assertEquals(CoverGridSize(6, 1), cardGrid(CardRow(columns = 9, rows = 0)))
    }

    @Test fun aCardShowsAlbumsByThePhonesRule() {
        assertTrue(mine.copy(contents = CardContents.ALBUMS).showsAlbums)
        assertTrue(mine.copy(look = CardLook.ALBUMS).showsAlbums)
        assertFalse(mine.showsAlbums)
    }
}
