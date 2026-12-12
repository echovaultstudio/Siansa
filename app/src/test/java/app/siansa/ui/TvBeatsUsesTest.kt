package app.siansa.ui

import app.siansa.data.AppSettings
import app.siansa.data.BeatsUse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The TV's switches for Siansa Beats (issue #1695): all the phone's but Moods in Flow, which the TV doesn't have. */
class TvBeatsUsesTest {
    @Test fun everythingButFlowsMoods() {
        val s = AppSettings(beatsUrl = "http://192.168.1.106:8090")
        val tv = tvBeatsUses(s).map { it.tag }
        assertFalse("beatsUse-${BeatsUse.MOODS}" in tv)
        assertEquals(beatsUses(s).map { it.tag }.filter { it != "beatsUse-${BeatsUse.MOODS}" }, tv)
        assertEquals(
            listOf("beatsUse-scrobble", "beatsUse-loudness", "beatsUse-dj", "beatsUse-genres", "beatsUse-sound", "beatsUse-mixes"),
            tv,
        )
    }
}
