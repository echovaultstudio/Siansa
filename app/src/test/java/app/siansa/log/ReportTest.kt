package app.siansa.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Issue #414: the problem report sent from the app. */
class ReportTest {
    @Test fun cleanTrimsSqueezesAndCaps() {
        assertEquals("a\n\nb", Report.clean("  a  \n\n\n\n b".replace(" b", "b")))
        assertEquals(Report.MAX_TEXT, Report.clean("x".repeat(5000)).length)
    }

    @Test fun problemAsksForBothAnswers() {
        assertNotNull(Report.problem("short", "it plays"))
        assertNotNull(Report.problem("The song stops after a minute", " "))
        assertNull(Report.problem("The song stops after a minute", "It keeps playing"))
    }

    /** #567: the log is mandatory, and the tester confirms they repeated the problem with it on. */
    @Test fun aReportNeedsTheLogAndTheProblemRepeated() {
        val words = arrayOf("The song stops after a minute", "It keeps playing")
        assertTrue(Report.problem(words[0], words[1], logging = false, logBytes = 0, repeated = true)!!.startsWith("Turn on debug logs"))
        assertTrue(Report.problem(words[0], words[1], logging = true, logBytes = 0, repeated = true)!!.startsWith("The log is empty"))
        assertTrue(Report.problem(words[0], words[1], logging = true, logBytes = 4096, repeated = false)!!.contains("turn on the switch"))
        assertNull(Report.problem(words[0], words[1], logging = true, logBytes = 4096, repeated = true))
        // The log comes first: with it off, that's what's asked for, even before the words.
        assertTrue(Report.problem("", "", logging = false, logBytes = 0, repeated = false)!!.startsWith("Turn on debug logs"))
    }

    @Test fun anIdeaOrFeedbackNeedsOnlyItsWords() {
        fun problem(kind: ReportKind, first: String, second: String = "") =
            Report.problem(first, second, logging = false, logBytes = 0, repeated = false, kind = kind)
        assertNull(problem(ReportKind.IDEA, "A slower sleep timer", "I fall asleep to it"))
        assertTrue(problem(ReportKind.IDEA, "A slower sleep timer")!!.contains("why"))
        assertTrue(problem(ReportKind.IDEA, "no", "I fall asleep to it")!!.contains("what you'd like"))
        assertNull(problem(ReportKind.FEEDBACK, "The album pages look great"))
        assertNotNull(problem(ReportKind.FEEDBACK, "  ok  "))
    }

    /** The server's own words for them (siansa-dev's deploy/signup/server.py, REPORT_KINDS). Only a bug has the log. */
    @Test fun theHeaderSaysWhatItIs() {
        fun json(kind: ReportKind) = String(Base64.getUrlDecoder().decode(Report.header("First", "Second", emptyMap(), "EMBY", kind)))
        assertEquals(listOf("bug", "idea", "feedback"), ReportKind.entries.map { it.wire })
        ReportKind.entries.forEach { assertTrue(json(it).contains("\"kind\":\"${it.wire}\"")) }
        assertEquals(listOf(ReportKind.BUG), ReportKind.entries.filter { it.needsLog })
        // Feedback asks one question: what was typed under another kind's second one isn't sent.
        assertTrue(json(ReportKind.IDEA).contains("Second"))
        assertTrue(!json(ReportKind.FEEDBACK).contains("Second"))
    }

    @Test fun headerCarriesWordsAndDetails() {
        val h = Report.header(
            " It stops ", "It plays",
            mapOf("app_version" to "0.28.1", "android" to "15", "device" to "Google Pixel 8", "session_id" to "s1"), "EMBY", name = " Anna  B ",
        )
        assertTrue(!h.contains("=") && !h.contains("+") && !h.contains("/"))
        val json = String(Base64.getUrlDecoder().decode(h))
        assertTrue(json.contains("\"happened\":\"It stops\""))
        assertTrue(json.contains("\"device\":\"Google Pixel 8\""))
        assertTrue(json.contains("\"source\":\"EMBY\""))
        assertTrue(json.contains("\"name\":\"Anna B\""))
    }

    /** The address isn't needed; a mistyped one is said before sending. The server posts only what comes with "public". */
    @Test fun anEmailAddressIsOptionalAndGoesAlong() {
        fun problem(email: String) = Report.problem("The song stops after a minute", "It keeps playing", email = email)
        val longest = "a@" + "${"b".repeat(60)}.".repeat(4) + "example"
        assertTrue(longest.length <= Report.MAX_EMAIL)
        listOf("", "  ", "anna@example.com", " a.b+c@mail.example.org ", "anna@müller.de", " $longest ").forEach { assertNull(it, problem(it)) }
        listOf("anna", "anna@", "anna@example", "an na@example.com", "anna@example..com", "anna..b@example.com", ".anna@example.com", "${"a".repeat(65)}@example.com", "anna@exam,ple.com", longest + "x".repeat(20)).forEach { assertTrue(it, problem(it)!!.contains("email address")) }
        val json = String(Base64.getUrlDecoder().decode(Report.header("First", "Second", emptyMap(), "EMBY", email = " anna@example.com ")))
        assertTrue(json.contains("\"email\":\"anna@example.com\""))
        assertTrue(json.contains("\"public\":true"))
        assertTrue(json.contains("\"account\":false"))  // only when asked for
    }

    @Test fun onlySiansasOwnForumIsOpened() {
        fun topic(url: String) = Report.parse("""{"id":"ab12","topic":"$url"}""")!!.topic
        assertEquals("https://forum.siansa.app/t/a/7", topic("https://forum.siansa.app/t/a/7"))
        assertNull(topic("https://forum.siansa.app.evil.example/t/a/7"))
        assertNull(Report.parse("""{"id":"ab12","topic":null}""")!!.topic)
    }

    @Test fun parseReadsIdAndIssue() {
        val r = Report.parse("""{"id":"ab12","issue":7,"url":"https://github.com/echovaultstudio/Siansa/issues/7"}""")!!
        assertEquals("ab12", r.id)
        assertEquals(7, r.issue)
        assertNull(Report.parse("""{"id":"ab12","url":"https://evil.example/x"}""")!!.url)
        assertNull(Report.parse("nope"))
        assertNull(Report.parse("""{"issue":3}"""))
    }

    @Test fun failureExplainsInPlainWords() {
        assertTrue(Report.failure(413).contains("too big"))
        assertTrue(Report.failure(429).contains("Too many"))
        assertTrue(Report.failure(404).contains("404"))
    }
}
