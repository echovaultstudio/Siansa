package app.siansa.mix

import app.siansa.net.ApiException
import app.siansa.net.BeatsPick
import app.siansa.net.ClapHit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Today's mix's songs from Siansa Beats' pick, or the phone's own pick when that can't be (issue #2025): Siansa Beats
 * fails, has no songs, or too few of them are in the music shown.
 */
class BeatsPickedTest {
    private val said = mutableListOf<Pair<Boolean, String>>()
    private var resolved = 0
    private fun hits(n: Int) = (1..n).map { ClapHit("s$it", "Song $it", "Artist", null, 0.0) }

    /** The songs of a pick of [picked] songs when [shown] of them are in the music shown, 40 asked for. */
    private fun songs(picked: Int, shown: Int, fails: Exception? = null) = runBlocking {
        beatsPickedSongs(
            "Evening", asked = 40,
            pick = { fails?.let { throw it }; BeatsPick.Picked(hits(picked), known = 3, why = "The nearest to the words.") },
            resolve = { resolved++; it.take(shown).map { hit -> hit.id } },
            say = { problem, words -> said += problem to words },
        )
    }

    @Test fun aPickWithItsSongsInTheMusicShownMakesTheMix() {
        val (songs, picked) = songs(picked = 40, shown = 38)!!
        assertEquals(38, songs.size)
        assertEquals("s1", songs.first())
        assertEquals(3 to "The nearest to the words.", picked.known to picked.why)
        assertTrue("nothing to say when it worked", said.isEmpty())
        // Half the songs asked for is enough, as for a mix found by sound on the phone.
        assertEquals(20, songs(picked = 40, shown = 20)!!.first.size)
    }

    @Test fun whenSiansaBeatsCantAnswerThePhonePicksAndTheLogSaysWhy() {
        assertNull(songs(40, 40, fails = ApiException("Siansa Beats isn't answering at beats.local", 503)))
        assertEquals(listOf(true to "Evening: Siansa Beats couldn't pick the songs (Siansa Beats isn't answering at beats.local); picking on the phone"), said)
        assertEquals("nothing was looked up", 0, resolved)
        assertNull(songs(40, 40, fails = java.io.IOException("Unable to resolve host")))
    }

    @Test fun aPickWithNoSongsOrTooFewShownIsLeftToThePhone() {
        assertNull(songs(picked = 0, shown = 0))
        assertEquals("an empty pick isn't looked up", 0, resolved)
        assertEquals(false to "Evening: Siansa Beats picked 0 songs, 0 of them in the music shown; picking on the phone", said.single())
        said.clear()
        // The music shown is mostly not what Siansa Beats picked from (another library shown): the phone picks.
        assertNull(songs(picked = 40, shown = 19))
        assertEquals(false to "Evening: Siansa Beats picked 40 songs, 19 of them in the music shown; picking on the phone", said.single())
    }

    @Test fun aCancelledAskStaysCancelled() {
        try {
            songs(40, 40, fails = CancellationException("Home was left"))
            fail("it went on to the phone's pick")
        } catch (e: CancellationException) {
            assertTrue(said.isEmpty())
        }
    }
}
