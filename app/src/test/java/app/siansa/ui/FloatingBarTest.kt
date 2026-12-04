package app.siansa.ui

import androidx.compose.ui.geometry.Rect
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

    @Test fun thePanelGrowsOutOfTheMiniPlayerIntoTheScreen() {
        val screen = Rect(0f, 0f, 1080f, 2400f)
        val card = Rect(24f, 2000f, 1056f, 2150f)
        assertEquals(card, panelRect(card, screen, 0f))
        assertEquals(screen, panelRect(card, screen, 1f))
        val half = panelRect(card, screen, 0.5f)
        assertTrue("it rises from the mini player, not from the screen's bottom", half.bottom < screen.bottom && half.top < card.top)
        assertEquals(40f, panelCorner(40f, 0f), 0f)
        assertEquals(0f, panelCorner(40f, 1f), 0f)
    }

    @Test fun theCoverGoesFromTheMiniPlayersToNowPlayingsOwnPlace() {
        val mini = Rect(40f, 2040f, 150f, 2150f)
        val big = Rect(60f, 300f, 1020f, 1260f)
        assertEquals(mini, flightRect(mini, big, 0f, shift = 0f))
        assertEquals(big, flightRect(mini, big, 1f, shift = 0f))
        // Sliding in from the bottom (no mini player to grow from), it lands where now playing's cover is right now.
        assertEquals(big.translate(0f, 120f), flightRect(mini, big, 1f, shift = 120f))
        // Quick at first: past halfway in size at half the way.
        val half = flightRect(mini, big, 0.5f, shift = 0f)
        assertTrue(half.width > (mini.width + big.width) / 2 && half.width < big.width)
    }

    @Test fun theCoverAndThePanelOpenAsOneMotion() {
        // The panel no longer trails the cover (the owner, 4 Dec): at every step the cover is inside the panel.
        val screen = Rect(0f, 0f, 1080f, 2340f)
        val card = Rect(24f, 2000f, 1056f, 2132f)
        val mini = Rect(40f, 2012f, 148f, 2120f)
        val big = Rect(60f, 300f, 1020f, 1260f)
        for (step in 0..20) {
            val p = step / 20f
            val panel = panelRect(card, screen, p)
            val cover = flightRect(mini, big, p, shift = 0f)
            assertTrue("at $p the cover $cover is inside the panel $panel",
                cover.left >= panel.left && cover.top >= panel.top && cover.right <= panel.right && cover.bottom <= panel.bottom)
        }
        assertEquals(coverEase(0.3f), panelEase(0.3f), 0f)
    }

    @Test fun thePanelFadesInAsItOpensAndOutAsItCloses() {
        assertEquals(0f, panelAlpha(0f), 0f)
        assertEquals(1f, panelAlpha(PANEL_FADE), 1e-6f)
        assertEquals(1f, panelAlpha(1f), 0f)
        assertTrue(panelAlpha(PANEL_FADE / 2) in 0.4f..0.6f)
    }

    @Test fun itFliesOnlyBetweenTheEndsWithBothPlacesKnown() {
        val mini = Rect(0f, 0f, 10f, 10f)
        val big = Rect(0f, 0f, 100f, 100f)
        assertTrue(coverFlies(0.5f, mini, big, drawn = true))
        assertFalse("down: the mini player's own cover", coverFlies(0f, mini, big, true))
        assertFalse("up: now playing's own cover", coverFlies(1f, mini, big, true))
        assertFalse("no mini player", coverFlies(0.5f, null, big, true))
        assertFalse("now playing not drawn", coverFlies(0.5f, mini, big, false))
        assertFalse("nothing measured yet", coverFlies(0.5f, mini, Rect.Zero, true))
    }

    @Test fun atTheMiniPlayerTheFlyingCoverHandsOverToItsStill() {
        assertEquals(0f, flightAlpha(0f), 0f)
        assertEquals(1f, flightAlpha(FLIGHT_FADE), 1e-6f)
        assertEquals(1f, flightAlpha(0.6f), 0f)
        assertEquals(1f, miniCoverAlpha(0.6f, flies = false), 0f)
        assertEquals(0f, miniCoverAlpha(0.6f, flies = true), 0f)
        assertEquals(1f - flightAlpha(0.03f), miniCoverAlpha(0.03f, flies = true), 1e-6f)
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

    @Test fun theGlassGoesFromSolidToAThinTint() {
        assertEquals(FLOATING_SURFACE_ALPHA, glassSurfaceAlpha(0f), 0f)
        assertEquals(GLASS_CLEAREST, glassSurfaceAlpha(1f), 1e-6f)
        assertTrue(glassSurfaceAlpha(0.3f) < FLOATING_SURFACE_ALPHA && glassSurfaceAlpha(0.3f) > GLASS_CLEAREST)
        assertEquals("out of range is kept in it", GLASS_CLEAREST, glassSurfaceAlpha(2f), 1e-6f)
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
