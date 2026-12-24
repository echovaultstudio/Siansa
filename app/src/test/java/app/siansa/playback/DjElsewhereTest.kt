package app.siansa.playback

import app.siansa.ui.DjNeedsBlends
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A DJ mix on a TV or speaker plays without blends, and the app says so. */
class DjElsewhereTest {
    @Test fun aDjMixOnASpeakerIsSaidOnceForEach() {
        val elsewhere = DjElsewhere()
        val note = elsewhere.note("JBL BAR 800MK2", dj = true)!!
        assertTrue(note, note.startsWith("On JBL BAR 800MK2 "))
        assertNull("the next songs of the mix", elsewhere.note("JBL BAR 800MK2", dj = true))
        assertTrue(elsewhere.note("Living room TV", dj = true)!!.startsWith("On Living room TV "))
        assertNull("back on the first", elsewhere.note("JBL BAR 800MK2", dj = true))
    }

    @Test fun nothingIsSaidOtherwise() {
        val elsewhere = DjElsewhere()
        assertNull("an album", elsewhere.note("JBL BAR 800MK2", dj = false))
        assertNull("on this phone it blends", elsewhere.note(null, dj = true))
        assertTrue("and a DJ mix after them is", elsewhere.note("JBL BAR 800MK2", dj = true) != null)
    }

    /** Untouched playback isn't asked about on a speaker, so it is when the mix comes to the phone. */
    @Test fun aMixThatComesBackToThePhoneIsAskedAbout() {
        val elsewhere = DjElsewhere()
        assertTrue(elsewhere.asksOnReturn(dj = true, untouched = true, songs = 30))
        assertFalse("it blends already", elsewhere.asksOnReturn(dj = true, untouched = false, songs = 30))
        assertFalse("an album", elsewhere.asksOnReturn(dj = false, untouched = true, songs = 12))
        assertFalse("nothing came back", elsewhere.asksOnReturn(dj = true, untouched = true, songs = 0))
    }

    /** Under DJ in Start a mix: nothing is paused for a mix that isn't blended. */
    @Test fun theChooserSaysWhatDjDoesWhereItPlays() {
        assertNull(DjNeedsBlends.note(untouched = false, device = null))
        assertEquals(DjNeedsBlends.NOTE, DjNeedsBlends.note(untouched = true, device = null))
        assertEquals("No blends on JBL BAR 800MK2", DjNeedsBlends.note(untouched = false, device = "JBL BAR 800MK2"))
        assertEquals("No blends on JBL BAR 800MK2", DjNeedsBlends.note(untouched = true, device = "JBL BAR 800MK2"))
    }
}
