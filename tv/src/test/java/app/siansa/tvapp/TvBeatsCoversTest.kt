package app.siansa.tvapp

import app.siansa.net.BeatsCovers
import app.siansa.net.BeatsMixes
import app.siansa.ui.keptBeatsMix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Siansa Beats' mixes show the covers it drew on the TV, as on the phone (issue #1717). */
class TvBeatsCoversTest {
    private val drawn = BeatsCovers.idOf("api/mixes/cover/k123.png")
    private fun mix(key: String = "k123", cover: String? = drawn) =
        BeatsMixes.BeatsMix("now-1", "Late light", "why", false, listOf("ambient"), emptyList(), null, listOf("s1"), 1, key = key, cover = cover)

    @Test fun homesTileShowsTheCoverSiansaBeatsDrew() {
        assertEquals(drawn, tvBeatsMixCover(mix(), emptyList()))
        // An older Siansa Beats draws none: its first song's (none here).
        assertNull(tvBeatsMixCover(mix(cover = null), emptyList()))
    }

    @Test fun aKeptMixsPageFindsItsCover() {
        val mixes = listOf(mix(key = "other", cover = null), mix())
        // As the TV keeps it when it's opened: for the user in use, and for a shown user.
        assertEquals(drawn, tvKeptBeatsCover(keptBeatsMix(mix(), emptyList(), 0).id, mixes))
        assertEquals(drawn, tvKeptBeatsCover(keptBeatsMix(mix(), emptyList(), 0, whose = "Kids").id, mixes))
        // Another mix, one whose key only starts the same, or one of the phone's own: none.
        assertNull(tvKeptBeatsCover("beats-k1234", mixes))
        assertNull(tvKeptBeatsCover("daily-2026-12-12", mixes))
    }
}
