package app.siansa.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import app.siansa.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Notice colours (issue #1731; the owner, 14 Dec 2026: "icon colours for notices etc I want full control over"): four
 * kinds, a colour each, set under Settings › Theme.
 */
class NoticeColoursTest {
    private val pages = listOf(Color(0xFF121212), Color.Black, Color(0xFF1F1F1F), Color(0xFFFCFCFC), Color(0xFFF1F1F1))

    @Test fun eachKindStartsOnItsOwnColour() {
        val own = themeChoiceOf(AppSettings()).notices
        assertEquals(NoticeColours(), own)
        assertEquals(NoticeColour.BLUE, own.of(NoticeTone.TIP))
        assertEquals(NoticeColour.GREEN, own.of(NoticeTone.DONE))
        // Orange, not amber: a warning isn't taken for the accent.
        assertEquals(NoticeColour.ORANGE, own.of(NoticeTone.WARNING))
        assertEquals(NoticeColour.RED, own.of(NoticeTone.PROBLEM))
        assertEquals(4, NoticeTone.entries.map { own.of(it) }.toSet().size)
        assertEquals(4, NoticeTone.entries.map { it.icon }.toSet().size)
    }

    @Test fun aChosenColourIsSavedAndReadBack() {
        val set = NoticeColours().with(NoticeTone.WARNING, NoticeColour.PINK).with(NoticeTone.TIP, NoticeColour.QUIET)
        assertEquals("QUIET,GREEN,PINK,RED", set.format())
        assertEquals(set, NoticeColours.parse(set.format()))
        assertEquals(set, themeChoiceOf(AppSettings(noticeColours = set.format())).notices)
        for (tone in NoticeTone.entries) for (colour in NoticeColour.entries) {
            assertEquals(colour, NoticeColours.parse(NoticeColours().with(tone, colour).format()).of(tone))
        }
    }

    @Test fun whatCantBeReadKeepsItsOwnColour() {
        assertEquals(NoticeColours(), NoticeColours.parse(null))
        assertEquals(NoticeColours(), NoticeColours.parse(""))
        assertEquals(NoticeColours(tip = NoticeColour.TEAL), NoticeColours.parse("TEAL"))
        assertEquals(NoticeColours(done = NoticeColour.TEAL), NoticeColours.parse("GONE, TEAL ,,"))
    }

    /** As words, on every page and box, light and dark. */
    @Test fun everyColourCanBeReadOnEveryPage() {
        for (colour in NoticeColour.entries) for (page in pages) {
            val ratio = contrastOf(colour.on(page), page)
            assertTrue("${colour.label} on $page: $ratio", ratio >= ACCENT_WORDS_CONTRAST)
        }
        assertNotEquals(NoticeColour.RED.on(Color(0xFF121212)), NoticeColour.RED.on(Color(0xFFFCFCFC)))
    }

    /** Material's error red, which failed lines and wrong text boxes are drawn in, is the Problem colour. */
    @Test fun whatWentWrongIsTheProblemColour() {
        for (scheme in listOf(darkColorScheme(), lightColorScheme())) for (colour in NoticeColour.entries) {
            val made = scheme.withProblem(colour)
            assertEquals(colour.on(scheme.surface), made.error)
            assertTrue(contrastOf(made.onError, made.error) >= 4.2f)
            assertEquals(scheme.primary, made.primary)
        }
    }
}
