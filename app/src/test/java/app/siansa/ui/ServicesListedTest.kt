package app.siansa.ui

import app.siansa.data.AppSettings
import app.siansa.data.Service
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings › Services' list (issue #1699): Siansa Beats has a card of its own on the TV, so it isn't listed there. */
class ServicesListedTest {
    @Test fun siansaBeatsIsListedOnThePhoneOnly() {
        val s = AppSettings()
        assertTrue(Service.BEATS in servicesListed(s, tv = false))
        assertFalse(Service.BEATS in servicesListed(s, tv = true))
        assertTrue(Service.LASTFM in servicesListed(s, tv = true))
    }

    @Test fun whatSiansaBeatsDoesStaysOutEither() {
        val withBeats = AppSettings(beatsUrl = "http://192.168.1.106:8090")
        for (tv in listOf(true, false)) {
            assertTrue(servicesListed(withBeats, tv).none { hiddenByBeats(withBeats, it) })
        }
    }
}
