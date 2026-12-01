package app.siansa.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Your cards, each a row of Home of its own (the owner, 1 Dec: "there's no Your Sound card though, which I named it";
 * "I created a card few times but it doesn't actually show").
 */
class HomeRowsTest {
    private val order = listOf(HomeSection.NOTICES, HomeSection.QUICK, HomeSection.CARDS, HomeSection.RECENT)
    private fun keys(rows: List<HomeRow>) = rows.map { it.key }

    @Test fun beforeArrangingTheCardsAreWhereYourCardsWas() {
        assertEquals(listOf("notices", "quick", "card:a", "card:b", "recent"), keys(HomeRow.of(order, "", listOf("a", "b"))))
    }

    @Test fun asArrangedWithANewCardFirstAndAGoneOneLeftOut() {
        val rows = HomeRow.of(order, "notices,card:b,recent,quick,card:gone", listOf("a", "b"))
        assertEquals(listOf("notices", "card:a", "card:b", "recent", "quick"), keys(rows))
    }

    @Test fun aSectionNewInALaterVersionGoesAfterTheOneBeforeIt() {
        val later = listOf(HomeSection.NOTICES, HomeSection.QUICK, HomeSection.ON_THIS_DAY, HomeSection.CARDS, HomeSection.RECENT)
        assertEquals(listOf("notices", "quick", "on_this_day", "recent", "card:a"), keys(HomeRow.of(later, "notices,quick,recent,card:a", listOf("a"))))
        // Your cards itself is never a row, even saved as one.
        assertEquals(listOf("notices", "quick", "recent"), keys(HomeRow.of(order, "notices,quick,cards,recent", emptyList())))
    }

    @Test fun aCardJustMadeIsFirstAfterTheNotices() {
        val rows = HomeRow.of(order, "", listOf("a"))
        assertEquals(listOf("notices", "card:n", "quick", "card:a", "recent"), keys(HomeRow.withFirst(rows, listOf(HomeRow.card("n")))))
        assertEquals(listOf("card:n", "quick"), keys(HomeRow.withFirst(listOf(HomeRow.of(HomeSection.QUICK), HomeRow.card("n")), listOf(HomeRow.card("n")))))
    }

    @Test fun theSectionsOrderKeepsYourCardsWhereTheFirstCardIs() {
        val rows = HomeRow.of(order, "notices,quick,recent,card:a,card:b", listOf("a", "b"))
        assertEquals(listOf(HomeSection.NOTICES, HomeSection.QUICK, HomeSection.RECENT, HomeSection.CARDS), HomeRow.sections(rows, order))
        // With no cards, where it was.
        assertEquals(order, HomeRow.sections(HomeRow.of(order, "", emptyList()), order))
        assertEquals("notices,quick,recent,card:a,card:b", HomeRow.format(rows))
    }
}
