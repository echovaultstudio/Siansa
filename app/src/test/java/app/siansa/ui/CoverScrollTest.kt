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

    /** The bar ends at 200, the buttons are 60 tall. */
    @Test fun thePagesButtonsFadeOnlyAtTheTitleBar() {
        // Down the page, and until they're their own height from the bar: all of them.
        assertEquals(1f, CoverScroll.buttons(900f, 60f, 200f, 900f), 0f)
        assertEquals(1f, CoverScroll.buttons(260f, 60f, 200f, 900f), 0f)
        assertEquals(0.5f, CoverScroll.buttons(215f, 60f, 200f, 900f), 1e-6f)
        // Half under the bar, and past it: none.
        assertEquals(0f, CoverScroll.buttons(170f, 60f, 200f, 900f), 0f)
        assertEquals(0f, CoverScroll.buttons(-500f, 60f, 200f, 900f), 0f)
        // Not measured yet.
        assertEquals(1f, CoverScroll.buttons(Float.MAX_VALUE, 0f, 200f, 900f), 0f)
    }

    /** On a very low window the buttons rest near the bar: all of them show there, and they fade over what's left. */
    @Test fun buttonsThatRestNearTheBarStartWhole() {
        assertEquals(1f, CoverScroll.buttons(230f, 60f, 200f, 230f), 0f)
        assertEquals(0.5f, CoverScroll.buttons(200f, 60f, 200f, 230f), 1e-6f)
        assertEquals(0f, CoverScroll.buttons(170f, 60f, 200f, 230f), 0f)
        // Under it from the start: nothing to fade over.
        assertEquals(1f, CoverScroll.buttons(150f, 60f, 200f, 150f), 0f)
    }
}
