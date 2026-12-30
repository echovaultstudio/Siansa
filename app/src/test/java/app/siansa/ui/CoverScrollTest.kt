package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How a page's cover shrinks and fades as the page scrolls. */
class CoverScrollTest {
    @Test fun itStartsWholeAndEndsHalfItsSizeAndGone() {
        assertEquals(1f, CoverScroll.scale(0f), 0f)
        assertEquals(1f, CoverScroll.alpha(0f), 0f)
        assertEquals(0.5f, CoverScroll.scale(1f), 1e-6f)
        assertEquals(0f, CoverScroll.alpha(1f), 1e-6f)
    }

    @Test fun itOnlyEverGetsSmallerAndFainter() {
        for (i in 1..100) {
            assertTrue(CoverScroll.scale(i / 100f) < CoverScroll.scale((i - 1) / 100f))
            assertTrue(CoverScroll.alpha(i / 100f) <= CoverScroll.alpha((i - 1) / 100f))
        }
    }

    @Test fun itIsStillWholeWhileItStartsToShrink() = assertEquals(1f, CoverScroll.alpha(0.3f), 0f)

    /** The title starts the bar once the cover has scrolled its whole height, as the gap is the bar's lead. */
    @Test fun itIsGoneBeforeTheTitleReachesTheBar() {
        val cover = 600f
        val bar = 240f
        val gap = CoverScroll.GAP.value * 3
        val lead = GlassBar.LEAD.value * 3
        for (scrolled in 0..900) {
            // At rest the cover starts right under the bar, and the title a gap below the cover.
            val step = GlassBar.step(bar + cover + gap - scrolled, 90f, bar, lead)
            if (step > 0f) assertEquals("At $scrolled", 0f, CoverScroll.alpha(CoverScroll.progress(scrolled.toFloat(), cover)), 0f)
        }
    }

    @Test fun itsProgressIsTheScrollOverItsHeight() {
        assertEquals(0f, CoverScroll.progress(0f, 600f), 0f)
        assertEquals(0.5f, CoverScroll.progress(300f, 600f), 1e-6f)
        // Past the first item the pages say a very long way.
        assertEquals(1f, CoverScroll.progress(100_000f, 600f), 0f)
        // Pulled past the top, or not measured yet.
        assertEquals(0f, CoverScroll.progress(-20f, 600f), 0f)
        assertEquals(0f, CoverScroll.progress(100f, 0f), 0f)
    }

    @Test fun thePagesButtonsFadeOnTheirWayUp() {
        assertEquals(1f, CoverScroll.buttons(0f, 60f), 0f)
        assertEquals(0.5f, CoverScroll.buttons(45f, 60f), 1e-6f)
        assertEquals(0f, CoverScroll.buttons(90f, 60f), 0f)
        // Past the first item the pages say a very long way.
        assertEquals(0f, CoverScroll.buttons(100_000f, 60f), 0f)
        // Pulled past the top, or not measured yet.
        assertEquals(1f, CoverScroll.buttons(-40f, 60f), 0f)
        assertEquals(1f, CoverScroll.buttons(10f, 0f), 0f)
    }
}
