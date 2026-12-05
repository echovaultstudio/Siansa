package app.siansa.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The floating player's morph (the owner, 5 Dec): the mini player grows into the player and back. */
class PlayerMorphTest {
    private val screen = Rect(0f, 0f, 1080f, 2400f)
    private val mini = Rect(24f, 2140f, 1056f, 2236f)

    @Test fun theShapeGrowsOutOfTheMiniPlayerAndFillsTheScreen() {
        assertEquals(mini, morphRect(mini, screen, 0f))
        assertEquals(screen, morphRect(mini, screen, 1f))
        assertEquals(48f, morphCorner(48f, 0f), 0f)
        assertEquals(0f, morphCorner(48f, 1f), 0f)
    }

    @Test fun itsBottomStaysOnTheMiniPlayersBottomUntilTheEnd() {
        for (p in listOf(0.1f, 0.4f, 0.7f, MORPH_BOTTOM_FROM)) {
            val r = morphRect(mini, screen, p)
            assertEquals("at $p", mini.bottom, r.bottom, 0.001f)
            assertTrue("at $p it rises", r.top < mini.top)
        }
        // Whatever the mini player's size: a taller one keeps its own bottom.
        val tall = Rect(24f, 2100f, 1056f, 2260f)
        assertEquals(2260f, morphRect(tall, screen, 0.5f).bottom, 0.001f)
        assertTrue(morphRect(mini, screen, 0.9f).bottom > mini.bottom)
    }

    @Test fun itStartsAsSeeThroughAsTheGlassAndTurnsSolidSmoothly() {
        assertEquals(0.4f, morphSurfaceAlpha(0f, 0.4f), 0.0001f)
        assertEquals(1f, morphSurfaceAlpha(MORPH_SOLID_AT, 0.4f), 0.0001f)
        assertEquals(1f, morphSurfaceAlpha(1f, 0.4f), 0f)
        // Smooth: small steps, never jumping.
        var last = morphSurfaceAlpha(0f, 0.4f)
        for (i in 1..100) {
            val now = morphSurfaceAlpha(i / 100f, 0.4f)
            assertTrue(now >= last && now - last < 0.03f)
            last = now
        }
        // A solid mini player starts solid.
        assertEquals(1f, morphSurfaceAlpha(0f, 1f), 0f)
    }

    @Test fun theVeilInTheMiniPlayersColourClearsFromAThirdToMostOfTheWay() {
        assertEquals(1f, morphVeilAlpha(0f), 0f)
        assertEquals(1f, morphVeilAlpha(MORPH_VEIL_FROM), 0.0001f)
        assertEquals(0f, morphVeilAlpha(MORPH_VEIL_TO), 0.0001f)
    }

    @Test fun thePageDimsAndTheTabsSinkAway() {
        assertEquals(0f, morphDimAlpha(0f), 0f)
        assertEquals(MORPH_DIM, morphDimAlpha(1f), 0.0001f)
        assertEquals(1f, tabsAwayAlpha(0f), 0f)
        assertEquals(0f, tabsAwayAlpha(0.5f), 0.0001f)
        assertEquals(0f, tabsSink(0f), 0f)
        assertTrue(tabsSink(1f) > 0f)
    }

    @Test fun smoothStepEasesBetweenItsEnds() {
        assertEquals(0f, smoothStep(0.2f, 0.4f, 0.1f), 0f)
        assertEquals(0.5f, smoothStep(0.2f, 0.4f, 0.3f), 0.0001f)
        assertEquals(1f, smoothStep(0.2f, 0.4f, 0.5f), 0f)
    }
}
