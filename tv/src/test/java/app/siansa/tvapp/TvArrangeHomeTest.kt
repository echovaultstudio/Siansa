package app.siansa.tvapp

import app.siansa.data.AppSettings
import app.siansa.data.CoverGridSize
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Arrange Home on the TV (issue #895): the phone's settings for Home's rows, followed and set on the TV. */
class TvArrangeHomeTest {
    private val row = TvRow("anything", listOf(TvItem.OfMood(app.siansa.mix.moodRadios.first())))

    @Test fun aRowTakesThePhonesNameAndItsArrangeHomeSettings() {
        val s = AppSettings(
            homeLooks = mapOf(HomeSection.GENRES to HomeLook.COVER_GRID),
            homeCoverGrids = mapOf(HomeSection.GENRES to CoverGridSize(5, 2)),
            homeUntitled = setOf(HomeSection.GENRES),
            homeNoLines = setOf(HomeSection.GENRES),
        )
        val genres = arranged(row, HomeSection.GENRES, s)
        assertEquals("Your genres", genres.title)
        assertEquals(HomeLook.COVER_GRID, genres.look)
        assertEquals(CoverGridSize(5, 2), genres.coverGrid)
        assertFalse(genres.titled)
        assertFalse(genres.lines)
        assertEquals("genres", genres.key)
        // As it came: the phone's names (Shortcuts, Today's mix, Made for you), covers in a row, Today's mix as cards.
        assertEquals("Shortcuts", arranged(row, HomeSection.QUICK, AppSettings()).title)
        assertEquals(HomeLook.TILES, arranged(row, HomeSection.QUICK, AppSettings()).look)
        assertEquals("Today's mix", arranged(row, HomeSection.TODAY, AppSettings()).title)
        assertEquals(HomeLook.COVER_ROWS, arranged(row, HomeSection.TODAY, AppSettings()).look)
        assertEquals("Made for you", arranged(row, HomeSection.MADE_FOR_YOU, AppSettings()).title)
    }

    @Test fun aLookTheTvDoesntDrawShowsAsItCame() {
        assertEquals(HomeLook.TILES, tvLook(HomeSection.ADDED, HomeLook.CAROUSEL))
        assertEquals(HomeLook.COVER_ROWS, tvLook(HomeSection.TODAY, HomeLook.BIG))
        assertEquals(HomeLook.GRID, tvLook(HomeSection.ADDED, HomeLook.GRID))
        // Look cycles through the TV's four and round again.
        assertEquals(HomeLook.COVER_ROWS, nextLook(HomeLook.TILES))
        assertEquals(HomeLook.TILES, nextLook(TV_LOOKS.last()))
    }

    @Test fun movingARowSkipsTheRowsTheTvDoesntHave() {
        val order = HomeSection.default
        // Today's mix moves up past the phone's rows the TV hasn't (Notices is before it, Shortcuts is the TV's).
        val up = movedAmong(order, HomeSection.TODAY, up = true, among = TV_SECTIONS)
        assertTrue(tvOrder(AppSettings(homeOrder = up)).indexOf(HomeSection.TODAY) < tvOrder(AppSettings(homeOrder = up)).indexOf(HomeSection.QUICK))
        // The first of the TV's rows can't go higher; the last can't go lower.
        val first = tvOrder(AppSettings()).first()
        assertEquals(order, movedAmong(order, first, up = true, among = TV_SECTIONS))
        val last = tvOrder(AppSettings()).last()
        assertEquals(order, movedAmong(order, last, up = false, among = TV_SECTIONS))
        // Nothing but the two rows changes places.
        val down = movedAmong(order, HomeSection.QUICK, up = false, among = TV_SECTIONS)
        assertEquals(order.size, down.size)
        assertEquals(order.filter { it != HomeSection.QUICK && it != HomeSection.TODAY }, down.filter { it != HomeSection.QUICK && it != HomeSection.TODAY })
    }

    @Test fun eachRowSaysHowItShows() {
        assertEquals("Shown · Tiles", rowSummary(HomeSection.ADDED, AppSettings()))
        assertEquals("Hidden", rowSummary(HomeSection.ADDED, AppSettings(homeHidden = setOf(HomeSection.ADDED))))
        assertEquals("Shown · Cover grid 3×2 · no title",
            rowSummary(HomeSection.ADDED, AppSettings(homeLooks = mapOf(HomeSection.ADDED to HomeLook.COVER_GRID), homeUntitled = setOf(HomeSection.ADDED))))
        assertEquals("Shown · Shortcut grid of 6", rowSummary(HomeSection.ADDED, AppSettings(homeLooks = mapOf(HomeSection.ADDED to HomeLook.GRID))))
    }

    @Test fun theTvListsTheRowsItDraws() {
        // Recently played is left off on purpose (the owner, 14 Nov); Notices are the pills at the top.
        assertFalse(HomeSection.RECENT in TV_SECTIONS)
        assertFalse(HomeSection.NOTICES in TV_SECTIONS)
        assertTrue(TV_SECTIONS.containsAll(listOf(HomeSection.QUICK, HomeSection.TODAY, HomeSection.GENRES, HomeSection.RANDOM)))
    }
}
