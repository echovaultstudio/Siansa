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

    @Test fun itsProgressIsTheScrollOverItsHeight() {
        assertEquals(0f, CoverScroll.progress(0f, 600f), 0f)
        assertEquals(0.5f, CoverScroll.progress(300f, 600f), 1e-6f)
        // Past the first item the pages say a very long way.
        assertEquals(1f, CoverScroll.progress(100_000f, 600f), 0f)
        // Pulled past the top, or not measured yet.
        assertEquals(0f, CoverScroll.progress(-20f, 600f), 0f)
        assertEquals(0f, CoverScroll.progress(100f, 0f), 0f)
    }
}
