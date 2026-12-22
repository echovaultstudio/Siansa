package app.siansa.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** The sound map's circles: how large each is, and a place for each that's near where it belongs and never over another. */
class PortalMapTest {
    @Test fun aCirclesAreaGoesByItsShare() {
        val wide = 380.dp
        assertEquals(132.dp, circleSize(0.6, 0.6, wide))
        // A quarter of the plays, a quarter of the area: half as wide.
        assertEquals(66.dp, circleSize(0.15, 0.6, wide))
        // A small side is still large enough to tap, and the largest leaves room beside it on a narrow phone.
        assertEquals(56.dp, circleSize(0.01, 0.6, wide))
        assertEquals(100f, circleSize(0.6, 0.6, 250.dp).value, 0.01f)
        assertEquals(132.dp, circleSize(0.0, 0.0, wide))
    }

    private fun check(what: String, wanted: List<Pair<Float, Float>>, sizes: List<Pair<Float, Float>>, width: Float, gap: Float = 8f): MapPlaces {
        val map = mapPlaces(wanted, sizes, width, least = 240f, gap = gap)
        map.corners.forEachIndexed { i, (x, y) ->
            assertTrue("$what: $i is inside", x >= 0f && y >= 0f && x + sizes[i].first <= width + 0.5f && y + sizes[i].second <= map.height + 0.5f)
            for (j in 0 until i) {
                val (ox, oy) = map.corners[j]
                val apart = x >= ox + sizes[j].first - 1f || ox >= x + sizes[i].first - 1f || y >= oy + sizes[j].second - 1f || oy >= y + sizes[i].second - 1f
                assertTrue("$what: $i is over $j: ${map.corners}", apart)
            }
        }
        return map
    }

    @Test fun noneIsOverAnotherWhereverTheyBelong() {
        val sizes = listOf(132f to 168f, 96f to 118f, 96f to 134f, 96f to 92f, 96f to 92f)
        repeat(300) { n ->
            val at = Random(n)
            val sides = 1 + n % 5
            check("map $n", List(sides) { at.nextFloat() to at.nextFloat() }, sizes.take(sides), width = 300f + n % 100)
        }
        // All of them in one spot, and large words, wider together than the page.
        check("one spot", List(5) { 0.5f to 0.5f }, sizes, 326f)
        check("large words", List(5) { 0.5f to 0.5f }, List(5) { 200f to 240f }, 300f)
    }

    @Test fun eachStaysWhereItBelongsWhenThereIsRoom() {
        val map = check("two", listOf(0.9f to 0.9f, 0.1f to 0.1f), listOf(100f to 100f, 80f to 90f), 360f)
        // Up the page is up the map, and the two reach from edge to edge.
        assertEquals(listOf(260f to 0f, 0f to 150f), map.corners)
        assertEquals(240f, map.height, 0f)
        // One alone is in the middle, with no empty map around it.
        val one = check("one", listOf(0.9f to 0.9f), listOf(100f to 120f), 360f)
        assertEquals(130f, one.corners.single().first, 0f)
        assertEquals(120f, one.height, 0f)
        // Two that sound alike are nearer than one that doesn't.
        val (a, b, c) = check("three", listOf(0.1f to 0.9f, 0.3f to 0.8f, 1f to 0f), List(3) { 60f to 60f }, 360f).corners
        assertTrue(abs(a.first - b.first) + abs(a.second - b.second) < abs(a.first - c.first) + abs(a.second - c.second))
    }
}
