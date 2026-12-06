package app.siansa.ui

import app.siansa.data.NavBarStyle
import app.siansa.data.Song
import app.siansa.playback.PlayerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The floating bar (the owner, 4 Dec): its fold on scrolling, Up next and the cover's glide. */
class FloatingBarTest {
    @Test fun theBarFoldsAfterAScrollDownAndComesBackAfterOneUp() {
        // Down is negative: the page moves up as the reader goes down.
        var state = false to 0f
        state = foldAfter(state.first, state.second, -30f, foldPx = 48f, unfoldPx = 24f)
        assertFalse("not yet", state.first)
        state = foldAfter(state.first, state.second, -30f, 48f, 24f)
        assertTrue("past 48 px down", state.first)
        state = foldAfter(state.first, state.second, 10f, 48f, 24f)
        assertTrue("a little up is jitter", state.first)
        state = foldAfter(state.first, state.second, 20f, 48f, 24f)
        assertFalse("past 24 px up", state.first)
    }

    @Test fun aChangeOfWayStartsANewRun() {
        val (folded, run) = foldAfter(false, -40f, 5f, 48f, 24f)
        assertFalse(folded)
        assertEquals(5f, run, 0f)
        assertEquals(false to 5f, foldAfter(false, 5f, 0f, 48f, 24f))
    }

    @Test fun upNextIsTheSongsAfterThisOneInTheirOrder() {
        val songs = (0 until 9).map { Song(id = "s$it", title = "Song $it", artist = "A") }
        val next = upNext(PlayerState(queue = songs, index = 2), 5)
        assertEquals(listOf(3, 4, 5, 6, 7), next.map { it.first })
        assertEquals("s3", next.first().second.id)
        assertEquals(emptyList<Int>(), upNext(PlayerState(queue = songs, index = 8), 5).map { it.first })
    }

    @Test fun theBarStyleIsKeptByItsId() {
        assertEquals(NavBarStyle.FLOATING, NavBarStyle.of("floating"))
        assertEquals(NavBarStyle.CLASSIC, NavBarStyle.of(null))
        assertEquals(NavBarStyle.CLASSIC, NavBarStyle.of("something old"))
    }

    @Test fun theGlassGoesFromFullySolidToAThinTint() {
        // Solid is truly solid (the owner, 5 Dec: it wasn't).
        assertEquals(1f, glassSurfaceAlpha(0f), 0f)
        assertEquals(GLASS_CLEAREST, glassSurfaceAlpha(1f), 1e-6f)
        assertTrue(glassSurfaceAlpha(0.3f) < 1f && glassSurfaceAlpha(0.3f) > GLASS_CLEAREST)
        assertEquals("out of range is kept in it", GLASS_CLEAREST, glassSurfaceAlpha(2f), 1e-6f)
    }

    @Test fun theBarIsBlackInTheDarkThemeAndTheSurfaceInTheLight() {
        assertEquals(FLOATING_BAR_BLACK, floatingBarColor(androidx.compose.material3.darkColorScheme()))
        val light = androidx.compose.material3.lightColorScheme()
        assertEquals(light.surfaceContainerHigh, floatingBarColor(light))
    }

    @Test fun opacityIsTheGlassTheOtherWayRound() {
        assertEquals(100, opacityOf(0))
        assertEquals(70, opacityOf(30))
        assertEquals(0, opacityOf(100))
        assertEquals("out of range is kept in it", 100, opacityOf(-5))
        for (g in 0..100 step 10) assertEquals(g, opacityOf(opacityOf(g)))
    }

    @Test fun theMiniPlayerGoesFromSlimToTheClassicOnesSize() {
        val slim = miniSize(0f)
        assertEquals(MINI_SLIM_HEIGHT, slim.height)
        assertEquals(MINI_SLIM_COVER, slim.cover)
        assertEquals(MINI_SLIM_BUTTON, slim.button)
        assertFalse(slim.big)
        val full = miniSize(1f)
        assertEquals(MINI_FULL_HEIGHT, full.height)
        assertEquals(MINI_COVER, full.cover)
        assertEquals(MINI_BUTTON, full.button)
        assertTrue(full.big)
        val half = miniSize(0.5f)
        assertTrue(half.height > MINI_SLIM_HEIGHT && half.height < MINI_FULL_HEIGHT)
        assertEquals("out of range is kept in it", full.height, miniSize(3f).height)
    }

    @Test fun theMiniPlayersGlassGoesFromSolidToAThinTint() {
        assertEquals(1f, miniGlassAlpha(0f), 0f)
        assertEquals(GLASS_CLEAREST, miniGlassAlpha(1f), 1e-6f)
        assertTrue(miniGlassAlpha(0.5f) in GLASS_CLEAREST..1f)
    }

    @Test fun aDarkCoverStillGivesTheMiniPlayerAColour() {
        fun light(c: androidx.compose.ui.graphics.Color) = (maxOf(c.red, c.green, c.blue) + minOf(c.red, c.green, c.blue)) / 2f
        val black = miniBackground(androidx.compose.ui.graphics.Color.Black)
        assertEquals(MINI_LEAST_LIGHT, light(black), 0.01f)
        val darkTeal = miniBackground(androidx.compose.ui.graphics.Color(0xFF0E2A2A))
        assertEquals(MINI_LEAST_LIGHT, light(darkTeal), 0.01f)
        assertTrue("keeps its hue", darkTeal.green > darkTeal.red && darkTeal.blue > darkTeal.red)
        // A bright cover is darkened as before.
        val orange = androidx.compose.ui.graphics.Color(0xFFD4813A)
        assertEquals(androidx.compose.ui.graphics.lerp(orange, androidx.compose.ui.graphics.Color.Black, 0.45f), miniBackground(orange))
    }
}
