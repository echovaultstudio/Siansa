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

    @Test fun theCoverRidesInTheSheetAndLandsOnTheMiniPlayerWhenTheSheetsEdgeDoes() {
        val height = 2400f
        val mini = Rect(40f, 2040f, 150f, 2150f)
        val big = Rect(60f, 300f, 1020f, 1260f)
        val meet = coverMeets(mini, height)
        assertEquals(0.15f, meet, 1e-6f) // the sheet's top edge is at the mini player's cover
        assertEquals(mini, flightRect(mini, big, 0f, height))
        assertEquals(mini, flightRect(mini, big, meet, height))
        assertEquals(big, flightRect(mini, big, 1f, height))
        // On its way it keeps its place under the sheet's moving edge: one piece with the sheet, never ahead of it.
        val p = 0.6f
        val at = flightRect(mini, big, p, height)
        val sheetTop = (1f - p) * height
        assertTrue("inside the sheet", at.top >= sheetTop)
        assertTrue("smaller than now playing's, bigger than the mini player's", at.width < big.width && at.width > mini.width)
        // Just above the meeting point it's just above the mini player: no jump.
        val near = flightRect(mini, big, meet + 0.001f, height)
        assertEquals(mini.top, near.top, 6f)
        assertEquals(mini.width, near.width, 2f)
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

    @Test fun atTheMiniPlayerTheFlyingCoverHandsOverToItsStillInPlace() {
        val height = 2400f
        val mini = Rect(40f, 2040f, 150f, 2150f)
        val meet = coverMeets(mini, height)
        assertEquals(0f, flightAlpha(0f, mini, height), 0f)
        assertEquals(1f, flightAlpha(meet, mini, height), 1e-6f)
        assertEquals(1f, flightAlpha(0.6f, mini, height), 0f)
        assertEquals(1f, miniCoverAlpha(0.6f, flies = false, mini = mini, heightPx = height), 0f)
        assertEquals(0f, miniCoverAlpha(0.6f, flies = true, mini = mini, heightPx = height), 0f)
        assertEquals(0.5f, miniCoverAlpha(meet / 2, flies = true, mini = mini, heightPx = height), 1e-6f)
        assertEquals(0f, flightShare(mini, meet, height), 0f)
        assertEquals(1f, flightShare(mini, 1f, height), 0f)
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
}
