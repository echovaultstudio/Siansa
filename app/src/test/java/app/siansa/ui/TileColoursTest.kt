package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

/** The colours a generated tile gets from its name (ui/Tiles.kt). */
class TileColoursTest {
    /** "polygenelubricants" hashes to Int.MIN_VALUE, whose abs() is still negative: it gets colours like any name. */
    @Test fun aNameThatHashesToTheLowestNumberStillGetsColours() {
        assertEquals(Int.MIN_VALUE, "polygenelubricants".hashCode())
        assertEquals(tileColors("polygenelubricants"), tileColors("polygenelubricants"))
    }

    /** Every other name keeps the colours it always had, names with a negative hash included. */
    @Test fun otherNamesKeepTheirColours() {
        val names = listOf("m1", "s2", "Morning", "Chill radio", "Drum and bass", "", "a", "Ω", "Late night jazz")
        assertEquals(true, names.any { it.hashCode() < 0 })
        val all = (0 until 400).map { "name $it" } + names
        val byIndex = all.groupBy { abs(it.hashCode()) % 10 }
        // Names that shared a palette entry before still share one, and those that didn't still don't.
        byIndex.values.forEach { group -> assertEquals(1, group.map { tileColors(it) }.distinct().size) }
        assertEquals(byIndex.size, all.map { tileColors(it) }.distinct().size)
    }
}
