package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** Your listening's reports, one list for the phone's Library and the TV's (issue #895). */
class ListeningReportsTest {
    @Test fun theFourReportsForADay() {
        val reports = listeningReports(LocalDate.of(2026, 12, 10), Locale.ENGLISH)
        assertEquals(listOf("month", "last-month", "year", "year-ago"), reports.map { it.id })
        assertEquals(listOf("Your December", "Your November", "Your 2026", "This time last year"), reports.map { it.title })
        assertEquals(listOf("Dec", "Nov", "2026", "Dec 2025"), reports.map { it.badge })
        assertEquals("This month", reports.first().period)
    }

    @Test fun januarysLastMonthIsLastYearsDecember() {
        assertEquals("Your December", listeningReports(LocalDate.of(2027, 1, 3), Locale.ENGLISH)[1].title)
    }
}
