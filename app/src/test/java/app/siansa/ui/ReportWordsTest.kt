package app.siansa.ui

import app.siansa.log.Report
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Report a problem says where a report goes now, not the beta testers' repository it went to before (issue #1668). */
class ReportWordsTest {
    @Test fun aSentReportIsFollowedInTheSiansaRepository() {
        assertEquals("It's issue #42 in the Siansa repository on GitHub, where you can follow it.", reportFollowUp(42))
        assertEquals("It will be looked at soon.", reportFollowUp(null))
    }

    @Test fun noReportWordsSayBeta() {
        val words = listOf(reportFollowUp(42), reportFollowUp(null)) + listOf(413, 429, 500, 503, 400).map { Report.failure(it) }
        words.forEach { assertFalse("\"$it\" says beta", Regex("""\bbeta\b""", RegexOption.IGNORE_CASE).containsMatchIn(it)) }
    }
}
