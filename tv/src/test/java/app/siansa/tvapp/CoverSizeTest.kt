package app.siansa.tvapp

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One size for the covers in rows and grids on the TV (issue #1687). */
class CoverSizeTest {
    @Test fun mediumIsTheSixAcrossTheTvAlwaysHad() {
        assertEquals(6, CoverSize.MEDIUM.across)
        assertEquals(GRID_COLUMNS, CoverSize.MEDIUM.across)
        assertEquals(136.dp, CoverSize.MEDIUM.tileWidth)
    }

    @Test fun fiveSizesFromSmallestToLargest() {
        assertEquals(listOf("Smallest", "Small", "Medium", "Large", "Largest"), CoverSize.entries.map { it.label })
        assertEquals(listOf(8, 7, 6, 5, 4), CoverSize.entries.map { it.across })
        // Each step bigger than the one before.
        CoverSize.entries.zipWithNext().forEach { (a, b) -> assertTrue("$b isn't bigger than $a", b.tileWidth > a.tileWidth) }
        assertEquals(98.dp, CoverSize.SMALLEST.tileWidth)
        assertEquals(212.dp, CoverSize.LARGEST.tileWidth)
    }

    @Test fun theCoversAcrossFillTheScreenBetweenItsEdges() {
        for (size in CoverSize.entries) {
            val used = size.tileWidth * size.across + app.siansa.ui.Space.Page * (size.across - 1) + TV_EDGE * 2
            assertEquals(size.name, TV_WIDTH.value, used.value, 0.01f)
        }
    }

    @Test fun mediumUntilAnotherIsPicked() {
        assertEquals(CoverSize.MEDIUM, CoverSize.of(null))
        assertEquals(CoverSize.MEDIUM, CoverSize.of("HUGE"))
        assertEquals(CoverSize.LARGE, CoverSize.of("LARGE"))
    }

    @Test fun aRowScrollsOnceItHasAsManyAsFitAcross() {
        assertEquals(RowLook.WIDE_CARDS, rowLook(3, across = 8))
        assertEquals(RowLook.FILLED, rowLook(7, across = 8))
        assertEquals(RowLook.SCROLLING, rowLook(8, across = 8))
        // Four across: four or more scroll, three or fewer are wide cards; none share the width.
        assertEquals(RowLook.WIDE_CARDS, rowLook(3, across = 4))
        assertEquals(RowLook.SCROLLING, rowLook(4, across = 4))
    }

    @Test fun theChoiceSaysWhichIsInUse() {
        assertEquals("Large · 5 across · in use", coverSizeChoice(CoverSize.LARGE, CoverSize.LARGE))
        assertEquals("Smallest · 8 across", coverSizeChoice(CoverSize.SMALLEST, CoverSize.LARGE))
    }
}
