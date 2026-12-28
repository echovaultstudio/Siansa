package app.siansa.playback

import app.siansa.data.BookProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which place in a book is the newest: the server's or the phone's. */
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
}
