package app.siansa.ui

import app.siansa.log.Report
import app.siansa.log.ReportKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Report or suggest says where a report goes now, not the beta testers' repository it went to before (issue #1668). */
class ReportWordsTest {
    @Test fun aSentReportIsFollowedInTheSiansaRepository() {
        assertEquals("It's issue #42 in the Siansa repository on GitHub, where you can follow it.", reportFollowUp(42))
        assertTrue(reportFollowUp(null).contains("Your reports"))
        // The TV has no button to open it: the address is short enough to type on another device.
        assertTrue(reportFollowUp(42, "https://forum.siansa.app/t/the-song-stops/17").contains(": forum.siansa.app/t/17. "))
        assertTrue(reportFollowUp(42, "https://forum.siansa.app/latest").contains(": forum.siansa.app. "))
    }

    /** With an email address answers come by themselves; without one, the forum is where to hear of them. */
    @Test fun aSentReportSaysHowToHearOfAnswers() {
        val topic = "https://forum.siansa.app/t/the-song-stops/17"
        val given = reportFollowUp(null, topic, Answers.EMAIL)
        assertTrue(given.contains("get an email") && given.contains("sign up there"))
        assertTrue(reportFollowUp(null, topic, Answers.ACCOUNT_ASKED).contains("emailed you a link"))
        assertTrue(reportFollowUp(null, topic, Answers.CONNECTED).contains("under your name"))
        val none = reportFollowUp(null, topic)
        assertFalse(none.contains("email"))
        assertTrue(none.contains("Sign up there"))
    }

    /** An account is asked for only with an address, and never again once that address's own is connected. */
    @Test fun aConnectedAccountIsntAskedForAgain() {
        fun answers(email: String, account: Boolean = true, connected: String = "") =
            ReportForm(ReportKind.IDEA, "", "", logging = false, repeated = false, email = email, account = account, connected = connected).answers
        assertEquals(Answers.NONE, answers(" ", connected = "anna@example.com"))
        assertEquals(Answers.EMAIL, answers("anna@example.com", account = false))
        assertEquals(Answers.ACCOUNT_ASKED, answers("anna@example.com"))
        assertEquals(Answers.CONNECTED, answers(" Anna@Example.com ", connected = "anna@example.com"))
        assertEquals(Answers.ACCOUNT_ASKED, answers("ben@example.com", connected = "anna@example.com"))
    }

    /** Every kind says its words are public; only a bug's page speaks of a private log, the others say none is sent. */
    @Test fun eachKindSaysWhatBecomesOfIt() {
        ReportKind.entries.forEach { assertTrue(reportPrivacy(it).contains("on the Siansa forum")) }
        ReportKind.entries.forEach { assertTrue(reportPrivacy(it).contains("anyone can read it") && reportPrivacy(it).contains("The name and email you type here are never posted")) }
        assertEquals(listOf(ReportKind.BUG), ReportKind.entries.filter { "GitHub" in reportPrivacy(it) })
        assertTrue(reportPrivacy(ReportKind.BUG).contains("The log stays private"))
        ReportKind.entries.forEach {
            assertEquals(it == ReportKind.BUG, "GitHub also shows the app and Android version" in reportPrivacy(it))
            assertEquals(it != ReportKind.BUG, "Only the Siansa team sees the app and Android version" in reportPrivacy(it))
        }
        listOf(ReportKind.IDEA, ReportKind.FEEDBACK).forEach { assertTrue(reportPrivacy(it).endsWith("No log is sent.")) }
    }

    /** The three names fit on one bar, so they are all in view (PickOne opens a list for longer ones). */
    @Test fun theKindsFitOnABar() = assertTrue(fitsOnABar(ReportKind.entries.map { it.label }))

    @Test fun noReportWordsSayBeta() {
        val words = listOf(reportFollowUp(42), reportFollowUp(null), reportFollowUp(42, "x")) + listOf(413, 429, 500, 503, 400).map { Report.failure(it) }
        words.forEach { assertFalse("\"$it\" says beta", Regex("""\bbeta\b""", RegexOption.IGNORE_CASE).containsMatchIn(it)) }
    }
}
