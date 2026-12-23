package app.siansa.tvapp

import app.siansa.data.AppSettings
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.mix.TimeCardList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Your listening and On this day on the TV's Home (issue #895). */
class TvListeningRowsTest {
    private fun list(kind: String) = TimeCardList(kind, "title", "NOV", "November 2025", listOf("s1", "s2"), year = 2025, month = 11)

    @Test fun eachListIsACardOfItsOwn() {
        assertNotEquals(TvItem.OfTimeList(list("day"), "A year ago today", "").key, TvItem.OfTimeList(list("last_month"), "Last month", "").key)
    }

    @Test fun theRowsHaveThePhonesNames() {
        assertEquals("Your listening", arranged(TvRow("x", emptyList()), HomeSection.TIME_MACHINE, AppSettings()).title)
        assertEquals("On this day", arranged(TvRow("x", emptyList()), HomeSection.ON_THIS_DAY, AppSettings()).title)
        assertTrue(TV_SECTIONS.containsAll(listOf(HomeSection.TIME_MACHINE, HomeSection.ON_THIS_DAY)))
    }

    @Test fun theirLookIsChosenAsAnyRows() {
        assertEquals("Shown · Tiles", rowSummary(HomeSection.ON_THIS_DAY, AppSettings()))
        assertEquals("Shown · Tiles · no title", rowSummary(HomeSection.TIME_MACHINE, AppSettings(homeUntitled = setOf(HomeSection.TIME_MACHINE))))
        val list = AppSettings(homeLooks = mapOf(HomeSection.ON_THIS_DAY to HomeLook.LIST, HomeSection.TIME_MACHINE to HomeLook.STORIES))
        assertEquals("Shown · List", rowSummary(HomeSection.ON_THIS_DAY, list))
        assertEquals(HomeLook.LIST, arranged(TvRow("x", emptyList()), HomeSection.ON_THIS_DAY, list).look)
        // A look that's the phone's alone is Tiles here.
        for (look in HomeLook.OFFERED - TV_LOOKS) assertEquals("$look", HomeLook.TILES, tvLook(HomeSection.TIME_MACHINE, look))
        assertEquals("Shown · Tiles", rowSummary(HomeSection.TIME_MACHINE, list))
    }

    @Test fun onThisDaysCardsSayWhatThePhonesSay() {
        // The words come from the phone's OnThisDay: a year ago today is "A year ago today".
        val day = list(app.siansa.mix.TimeListKind.DAY.id)
        assertEquals("A year ago today", app.siansa.ui.OnThisDay.words(day).title)
    }
}
