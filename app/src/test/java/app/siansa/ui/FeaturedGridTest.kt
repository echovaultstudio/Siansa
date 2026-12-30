package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** A cover grid with one featured: every gap the same. */
class FeaturedGridTest {
    @Test fun theFeaturedSquareIsAsTallAsTheTwoBesideItAndTheirGap() {
        for ((width, gap) in listOf(1096 to 12, 1080 to 11, 700 to 8, 1001 to 13)) {
            val (cell, big) = featuredSquares(width, gap)
            assertEquals("two beside it and their gap", 2 * cell + gap, big)
            assertEquals("beside it, the row is as wide as three cells and two gaps", 3 * cell + 2 * gap, big + gap + cell)
            assert(3 * cell + 2 * gap <= width)
        }
    }

    /** On a tablet the featured one stands in a row of more columns, every gap still the same. */
    @Test fun moreColumnsKeepTheGapsTheSame() {
        for (columns in 4..8) {
            val (cell, big) = featuredSquares(1240, 8, columns)
            assertEquals(2 * cell + 8, big)
            val across = big + (columns - 2) * (cell + 8)
            assert(across <= 1240 && 1240 - across < columns) { "$columns columns fill the row: $across" }
        }
    }

    @Test fun aPhoneHasTwoBesideItAndTheRestUnder() {
        for (items in 1..20) assertEquals(3 to 1, featuredFit(411, items))
    }

    /** On a tablet the small ones are all beside it: as many cards as a phone shows, in squares that fit the row. */
    @Test fun aTabletShowsAsManyAsAPhone() {
        for (width in listOf(600, 673, 800, 1280)) for (items in 1..20) {
            val (columns, beside) = featuredFit(width, items)
            val shown = 1 + minOf(items - 1, beside * 2)
            val case = "$width wide, $items cards: $columns columns, $beside beside, $shown shown"
            assert(shown >= minOf(items, 6)) { case }
            assert(beside + 2 <= columns && columns <= maxOf(columnsFor(width), 5)) { case }
        }
        assertEquals("an unfolded phone shows six too", 5 to 3, featuredFit(673, 6))
        assertEquals("many cards fill the row", 8 to 6, featuredFit(1280, 15))
        assertEquals("few cards are bigger", 6 to 3, featuredFit(1280, 6))
    }
}
