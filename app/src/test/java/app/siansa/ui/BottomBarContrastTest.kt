package app.siansa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tabs stand out on the bottom bar in light and dark (issue #699). */
class BottomBarContrastTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance() + 0.05, b.luminance() + 0.05).sortedDescending()
        return hi / lo
    }

    /** What's behind the labels: the bar's last stop over the page, which is solid, so the page makes no difference. */
    private fun behindLabels(surface: Color, page: Color) = bottomBarStops(surface).last().second.compositeOver(page)

    @Test fun lightModeTabsAreReadable() {
        val surface = Color(0xFFFBF8FF)
        // Material's light onSurfaceVariant, the unselected tabs' colour.
        val label = Color(0xFF49454F)
        assertTrue(contrast(label, behindLabels(surface, page = Color.White)) >= 4.5)
        // Whatever scrolls behind the bar.
        assertTrue(contrast(label, behindLabels(surface, page = Color(0xFF101010))) >= 3.0)
    }

    @Test fun darkModeTabsAreReadable() {
        val surface = Color(0xFF110D1C)
        val label = Color(0xFFB9B0CC)
        assertTrue(contrast(label, behindLabels(surface, page = Color.White)) >= 3.0)
        assertTrue(contrast(label, behindLabels(surface, page = surface)) >= 4.5)
    }

    @Test fun theBarIsClearAtTheTop() {
        assertTrue(bottomBarStops(Color.White).first().second.alpha == 0f)
    }

    /**
     * A tab's icon begins 12 dp down Material's navigation bar: the fade has ended by there, whatever is under the tabs
     * (the phone's own buttons make the bar taller), and from its end the bar is solid. No words of the page read
     * through the icons and their names.
     */
    @Test fun nothingShowsThroughBehindTheIconsAndNames() {
        assertTrue("${BAR_FADE.value} dp", BAR_FADE.value <= 12f)
        for (surface in listOf(Color(0xFFFBF8FF), Color(0xFF110D1C), Color.Black)) {
            val stops = bottomBarStops(surface).toList()
            assertEquals(0f, stops.first().first)
            assertEquals(1f to surface, stops.last())
            // Every stop is the theme's own colour, more or less clear: the bar is right in light, dark and on black.
            assertTrue(stops.all { it.second.copy(alpha = 1f) == surface })
            // The stops go down the fade, each no clearer than the one above it.
            assertTrue(stops.zipWithNext().all { (a, b) -> a.first < b.first && a.second.alpha <= b.second.alpha })
        }
    }
}
