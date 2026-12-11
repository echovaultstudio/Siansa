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

    @Test fun cardsGrowAndShrinkWithTheCovers() {
        // "Everything is globally sized" (the owner, 11 Dec): the cards beside a name too, as they were at Medium.
        assertEquals(112.dp, CoverSize.MEDIUM.cardHeight)
        assertEquals(280.dp, CoverSize.MEDIUM.landscapeWidth)
        assertEquals(CoverSize.LARGEST.tileWidth / CoverSize.MEDIUM.tileWidth, CoverSize.LARGEST.cardHeight / CoverSize.MEDIUM.cardHeight, 0.001f)
        CoverSize.entries.zipWithNext().forEach { (a, b) -> assertTrue(b.cardHeight > a.cardHeight && b.landscapeWidth > a.landscapeWidth) }
    }

    @Test fun aCoverGridHasNoMoreColumnsThanFitAcross() {
        assertEquals(4, coverGridColumns(4, across = 6))
        assertEquals(4, coverGridColumns(6, across = 4))
        assertEquals(1, coverGridColumns(0, across = 6))
    }

    @Test fun aRowOfAFewKeepsTheCoverSize() {
        // No wide cards or covers sharing the width any more (issue #996's): every row of covers is one of fixed covers.
        val home = listOf(java.io.File("src/main/java/app/siansa/tvapp/TvHome.kt"), java.io.File("tv/src/main/java/app/siansa/tvapp/TvHome.kt"))
            .first { it.isFile }.readText()
        val row = home.substringAfter("private fun CoversRow(").substringBefore("\n}\n")
        assertTrue(row.contains("TvItemTile(item)"))
        assertTrue(!row.contains("weight(") && !row.contains("wide = true"))
    }

    @Test fun theChoiceSaysWhichIsInUse() {
        assertEquals("Large · 5 across · in use", coverSizeChoice(CoverSize.LARGE, CoverSize.LARGE))
        assertEquals("Smallest · 8 across", coverSizeChoice(CoverSize.SMALLEST, CoverSize.LARGE))
    }
}
