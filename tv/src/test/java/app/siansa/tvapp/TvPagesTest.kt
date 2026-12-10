package app.siansa.tvapp

import app.siansa.ui.ListeningReport
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The phone's pages on the TV (issue #895): Your listening's reports are cards of their own. */
class TvPagesTest {
    @Test fun eachReportIsACardOfItsOwn() {
        assertNotEquals(TvItem.OfReport(ListeningReport("month", "Your December", "This month", "Dec")).key,
            TvItem.OfReport(ListeningReport("year", "Your 2026", "This year", "2026")).key)
    }
}
