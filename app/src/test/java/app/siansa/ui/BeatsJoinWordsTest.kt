package app.siansa.ui

import app.siansa.pairing.BeatsJoin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the phone's Add this phone to Siansa Beats says under its button (issue #1701). */
class BeatsJoinWordsTest {
    @Test fun eachState() {
        assertNull(beatsJoinWords(BeatsJoin.State.Idle))
        assertEquals("Waiting for Add this phone in Siansa Beats, which shows 482 913…", beatsJoinWords(BeatsJoin.State.Waiting("482 913")))
        assertEquals("✓ Added as Siansa (Pixel 8): the phone has a key of its own", beatsJoinWords(BeatsJoin.State.Added("Siansa (Pixel 8)", "k")))
        assertEquals("✗ No answer", beatsJoinWords(BeatsJoin.State.Problem("No answer")))
    }

    @Test fun whatAddingCameToIsTakenOnce() {
        // Gitar's review of #1702: an added key applied on every visit replaced one typed later.
        BeatsJoin.cameTo(BeatsJoin.State.Added("Siansa (Pixel 8)", "k"))
        assertEquals(BeatsJoin.State.Added("Siansa (Pixel 8)", "k"), BeatsJoin.take())
        assertNull(BeatsJoin.take())
        assertEquals(BeatsJoin.State.Idle, BeatsJoin.state.value)
        // Still waiting: nothing to take yet.
        BeatsJoin.cameTo(BeatsJoin.State.Waiting("482 913"))
        assertNull(BeatsJoin.take())
        assertEquals(BeatsJoin.State.Waiting("482 913"), BeatsJoin.state.value)
        BeatsJoin.cameTo(BeatsJoin.State.Idle)
    }
}
