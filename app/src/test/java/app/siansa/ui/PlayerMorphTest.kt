package app.siansa.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The floating player's morph (the owner, 5 Dec: idea B): the mini player grows into now playing and back. */
class PlayerMorphTest {
    @Test fun theShapeTakesOverFromTheMiniPlayerInItsFirstSteps() {
        assertEquals(0f, morphSurfaceAlpha(0f), 0f)
        assertEquals(1f, morphSurfaceAlpha(MORPH_SURFACE_IN), 0.0001f)
        assertEquals(1f, morphSurfaceAlpha(1f), 0f)
    }

    @Test fun theVeilInTheMiniPlayersColourClearsFromAThirdToMostOfTheWay() {
        assertEquals(1f, morphVeilAlpha(0f), 0f)
        assertEquals(1f, morphVeilAlpha(MORPH_VEIL_FROM), 0.0001f)
        assertEquals(0.5f, morphVeilAlpha((MORPH_VEIL_FROM + MORPH_VEIL_TO) / 2f), 0.0001f)
        assertEquals(0f, morphVeilAlpha(MORPH_VEIL_TO), 0.0001f)
        assertEquals(0f, morphVeilAlpha(1f), 0f)
    }

    @Test fun thePageDimsAndTheTabsSinkAway() {
        assertEquals(0f, morphDimAlpha(0f), 0f)
        assertEquals(MORPH_DIM, morphDimAlpha(1f), 0.0001f)
        assertEquals(1f, tabsAwayAlpha(0f), 0f)
        assertEquals(0f, tabsAwayAlpha(0.5f), 0.0001f)
        assertEquals(0f, tabsSink(0f), 0f)
        assertTrue(tabsSink(1f) > 0f)
    }

    @Test fun theShadowIsDeepestHalfWayAndGoneAtBothEnds() {
        assertEquals(0f, morphShadow(0f), 0.0001f)
        assertEquals(1f, morphShadow(0.5f), 0.0001f)
        assertEquals(0f, morphShadow(1f), 0.0001f)
    }

    @Test fun theCoversPlaceGrowsWithTheShape() {
        val big = Rect(40f, 190f, 1040f, 1190f)
        // Filling a 1080-wide screen, the cover is where now playing has it.
        assertEquals(big, bigInCard(big, Rect(0f, 0f, 1080f, 2340f), 1080f))
        // At half the width, from the shape's top left: half the size, half the way in.
        val half = bigInCard(big, Rect(100f, 1000f, 640f, 1500f), 1080f)
        assertEquals(Rect(120f, 1095f, 620f, 1595f), half)
    }

    @Test fun smoothStepEasesBetweenItsEnds() {
        assertEquals(0f, smoothStep(0.2f, 0.4f, 0.1f), 0f)
        assertEquals(0.5f, smoothStep(0.2f, 0.4f, 0.3f), 0.0001f)
        assertEquals(1f, smoothStep(0.2f, 0.4f, 0.5f), 0f)
    }
}
