package app.siansa.playback

import android.app.Application
import android.content.Context
import app.siansa.data.BookProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Which place in a book is the newest: the server's or the phone's. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BookPlacesTest {
    private val places = BookPlaces()

    private fun start(server: Double, chose: Double? = null) = places.start("b", server, chose)
    private fun onServer(sec: Double, finished: Boolean = false) = BookProgress("b", currentSec = sec, finished = finished)

    @Test fun aBookThisPhoneHasntPlayedStartsWhereTheServerSays() {
        assertEquals(10_800.0, start(server = 10_800.0), 0.0)
    }

    @Test fun aChosenPlaceWinsOverTheServers() {
        assertEquals(60.0, start(server = 10_800.0, chose = 60.0), 0.0)
    }

    @Test fun listenedOnElsewhereSinceTheServersWins() {
        start(server = 0.0)
        places.reached("b", 3600.0)
        places.saved("b", 3600.0)
        assertEquals(10_800.0, start(server = 10_800.0), 0.0)
    }

    @Test fun listenedOnBackwardsElsewhereTheServersWinsToo() {
        start(server = 3600.0)
        assertEquals(1200.0, start(server = 1200.0), 0.0)
    }

    @Test fun whatNeverReachedTheServerWinsWhileTheServerStandsStill() {
        start(server = 3600.0)
        places.reached("b", 5400.0)
        assertTrue(places.unsent("b"))
        assertEquals(5400.0, start(server = 3600.0), 0.0)
    }

    @Test fun onlyAnotherDevicesPlaceIsMovedElsewhere() {
        assertFalse("never played here", places.movedElsewhere("b", onServer(50.0)))
        start(server = 3600.0)
        assertFalse("as this phone left it", places.movedElsewhere("b", onServer(3601.0)))
        assertTrue(places.movedElsewhere("b", onServer(10_800.0)))
        assertFalse("finished", places.movedElsewhere("b", onServer(10_800.0, finished = true)))
        assertFalse("no record", places.movedElsewhere("b", null))
    }

    @Test fun eachBookHasItsOwn() {
        start(server = 3600.0)
        places.reached("b", 5400.0)
        assertEquals(3600.0, places.start("b/episode", 3600.0, null), 0.0)
    }

    // What's kept over a restart, and sent later.
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("places", Context.MODE_PRIVATE)
    private fun kept(login: Int = 1) = BookPlaces(prefs) { login }
    private fun heard(sec: Double, at: Long, finished: Boolean = false) =
        BookProgress("b", currentSec = sec, durationSec = 7200.0, updatedAt = at, finished = finished)

    @Test fun withoutTheServerItStartsAtTheLastPlaceKnownAlsoAfterARestart() {
        kept().heard(listOf(heard(3600.0, at = 5)))
        assertEquals(3600.0, kept().startHere("b", null), 0.0)
        assertTrue("nothing new to send", kept().waiting().isEmpty())
        kept().run { startHere("b", null); reached("b", 5400.0, 7200.0) }
        assertEquals(5400.0, kept().startHere("b", null), 0.0)
        assertEquals(listOf(5400.0), kept().waiting().map { it.currentSec })
    }

    @Test fun whatWaitsIsNeverReplacedByTheServersOlderPlace() {
        kept().run { startHere("b", null); reached("b", 5400.0, 7200.0); heard(listOf(heard(3600.0, at = Long.MAX_VALUE))) }
        assertEquals(5400.0, kept().startHere("b", null), 0.0)
    }

    @Test fun ofTwoPlacesThatBothMovedTheLaterCounts() {
        val places = kept()
        places.heard(listOf(heard(100.0, at = 5)))
        places.startHere("b", null)
        places.reached("b", 5400.0, 7200.0)
        assertFalse("it stood still", places.newerThere("b", heard(100.0, at = Long.MAX_VALUE)))
        assertFalse("moved before", places.newerThere("b", heard(900.0, at = 6)))
        assertTrue("moved after", places.newerThere("b", heard(900.0, at = Long.MAX_VALUE)))
    }

    @Test fun aBookFinishedWithoutTheServerWaitsAsFinishedAndStartsOver() {
        val places = kept()
        places.startHere("b", null)
        places.reached("b", 7199.0, 7200.0, finished = true)
        assertEquals(listOf(true to 7200.0), places.waiting().map { it.finished to it.currentSec })
        assertEquals(0.0, places.startHere("b", null), 0.0)
        places.saved("b", 7200.0)
        assertTrue("its end isn't known there yet", places.unsent("b"))
        places.saved("b", 7200.0, finished = true)
        assertFalse(places.unsent("b"))
    }

    @Test fun whatTheListenerWentOnToWhileItWasSentStillWaits() {
        start(server = 0.0)
        places.reached("b", 100.0)
        places.reached("b", 200.0)
        places.saved("b", 100.0)
        assertTrue(places.unsent("b"))
        places.saved("b", 200.0)
        assertFalse(places.unsent("b"))
    }

    @Test fun theLoadedBookIsLeftToThePlayer() {
        val places = kept()
        places.startHere("b", null)
        places.reached("b", 60.0, 7200.0)
        places.loaded = "b"
        assertTrue(places.waiting().isEmpty())
        assertEquals(60.0, places.waitingFor("b")?.currentSec)
    }

    @Test fun anotherLoginsPlacesAreLeftAlone() {
        kept(login = 1).run { startHere("b", null); reached("b", 5400.0, 7200.0) }
        assertTrue(kept(login = 2).waiting().isEmpty())
        assertEquals(0.0, kept(login = 2).startHere("b", null), 0.0)
    }

    @Test fun anEpisodesPlaceIsItsOwn() {
        val places = kept()
        places.startHere("p/e", null)
        places.reached("p/e", 60.0, 120.0)
        val waiting = places.waiting().single()
        assertEquals("p" to "e", waiting.bookId to waiting.episodeId)
        assertEquals("p/e", BookPlaces.keyOf(waiting))
    }

    @Test fun aFewSecondsNeverReplaceAPlaceThisPhoneHadntHeardOf() {
        val places = kept()
        places.startHere("b", null)
        places.reached("b", 40.0, 7200.0)
        assertTrue("further on there", places.newerThere("b", heard(3600.0, at = 5)))
        assertTrue(places.unheardOf("b", heard(3600.0, at = 5)))
        assertFalse("further on here", places.newerThere("b", heard(10.0, at = Long.MAX_VALUE)))
        places.saved("b", 40.0)
        assertFalse("known from then on", places.unheardOf("b", heard(3600.0, at = 5)))
    }
}
