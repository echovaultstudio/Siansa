package app.siansa.ui

import app.siansa.pairing.BeatsJoin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the phone's Add this phone to Siansa Beats says under its button (issues #1701, #1703). */
class BeatsJoinWordsTest {
    @Test fun eachState() {
        assertNull(beatsJoinWords(BeatsJoin.State.Idle))
        // The number shows on the phone before the browser opens .
        assertEquals(
            "Siansa Beats' page will show 482 913. Check it's the same there, then tap Add this phone.",
            beatsJoinWords(BeatsJoin.State.Ready("482 913", "http://beats/add-tv")),
        )
        assertEquals("Waiting for Add this phone in Siansa Beats, which shows 482 913…", beatsJoinWords(BeatsJoin.State.Waiting("482 913", "http://beats/add-tv")))
        assertEquals("✓ Added as Siansa (Pixel 8): the phone has a key of its own", beatsJoinWords(BeatsJoin.State.Added("Siansa (Pixel 8)", "k")))
        assertEquals("✗ No answer", beatsJoinWords(BeatsJoin.State.Problem("No answer")))
    }

    @Test fun openFollowsTheNumberAndWaits() {
        BeatsJoin.cameTo(BeatsJoin.State.Ready("482 913", "http://beats/add-tv"))
        assertEquals("http://beats/add-tv", BeatsJoin.open())
        assertEquals(BeatsJoin.State.Waiting("482 913", "http://beats/add-tv"), BeatsJoin.state.value)
        // Open again while waiting: the same page.
        assertEquals("http://beats/add-tv", BeatsJoin.open())
        BeatsJoin.cameTo(BeatsJoin.State.Idle)
        assertNull(BeatsJoin.open())
    }

    @Test fun theKeyGoesInTheBoxOnceAndAddedStays() {
        // Gitar's review of #1702: once only, so a key typed later isn't replaced; the row keeps saying it was added.
        BeatsJoin.cameTo(BeatsJoin.State.Added("Siansa (Pixel 8)", "k"), key = "k")
        assertEquals("k", BeatsJoin.takeKey())
        assertNull(BeatsJoin.takeKey())
        assertEquals(BeatsJoin.State.Added("Siansa (Pixel 8)", "k"), BeatsJoin.state.value)
        BeatsJoin.cameTo(BeatsJoin.State.Idle)
    }

    @Test fun stoppedThereIsNoKeyForTheBox() {
        BeatsJoin.cameTo(BeatsJoin.State.Added("Siansa (Pixel 8)", "k"), key = "k")
        BeatsJoin.stop()
        assertEquals(BeatsJoin.State.Idle, BeatsJoin.state.value)
        assertNull(BeatsJoin.takeKey())
    }
}
