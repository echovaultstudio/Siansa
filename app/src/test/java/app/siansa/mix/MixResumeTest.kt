package app.siansa.mix

import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Carrying a mix on where it was left (issue #269). */
class MixResumeTest {
    private val songs = listOf(Song("a", "A", durationSec = 200), Song("b", "B", durationSec = 180), Song("c", "C", durationSec = 240))
    private fun at(id: String, pos: Long, dur: Long = 180_000) = ResumePoint(id, pos, dur, 0)

    @Test fun nothingSavedStartsFromTheTop() = assertNull(resumeStart(songs, null))

    @Test fun carriesOnAtTheExactSpot() = assertEquals(1 to 95_000L, resumeStart(songs, at("b", 95_000)))

    @Test fun aSongJustStartedStartsFromItsBeginning() = assertEquals(1 to 0L, resumeStart(songs, at("b", 3_000)))

    @Test fun aSongThatHadEndedCarriesOnWithTheNext() {
        assertEquals(2 to 0L, resumeStart(songs, at("b", 175_000)))
        assertEquals(2 to 0L, resumeStart(songs, at("b", 177_000)))
    }

    @Test fun afterTheLastSongItStartsOver() = assertNull(resumeStart(songs, at("c", 238_000, 240_000)))

    @Test fun aSongNoLongerInTheMixStartsOver() = assertNull(resumeStart(songs, at("gone", 50_000)))

    @Test fun withoutAKnownLengthHalfDecides() {
        val noLength = listOf(Song("x", "X"), Song("y", "Y"))
        assertEquals(0 to 0L, resumeStart(noLength, at("x", 10_000, 0)))
        assertEquals(1 to 0L, resumeStart(noLength, at("x", 60_000, 0)))
    }

    @Test fun theSongsOwnLengthIsUsedWhenThePlayerDidntSay() =
        assertEquals(0 to 120_000L, resumeStart(songs, at("a", 120_000, 0)))

    private fun mix(id: String, vararg songs: String) = app.siansa.data.Mix(id, "k", "2026-12-01", id, "", "", songs.map { Song(it, it) }, 1, false)
    private fun queue(vararg songs: String) = songs.map { Song(it, it) }

    @Test fun theMixPlayingIsKnownByItsSongs() {
        val mixes = listOf(mix("one", "a", "b", "c"), mix("two", "d", "e"))
        assertEquals("shuffled counts too", "one", mixOfQueue(mixes, queue("c", "a", "b"))?.id)
        assertNull(mixOfQueue(mixes, queue("a", "b")))
        assertNull(mixOfQueue(mixes, emptyList()))
    }

    @Test fun aMixWithOnlyItsDownloadedSongsIsStillThatMix() {
        val mixes = listOf(mix("one", "a", "b", "c"), mix("two", "d", "e"))
        val here = app.siansa.offline.OfflineShelf(songs = setOf("a", "c", "x"))
        assertEquals("one", mixOfQueue(mixes, queue("a", "c"), here)?.id)
        assertEquals("one started whole, before only downloads showed", "two", mixOfQueue(mixes, queue("d", "e"), here)?.id)
        assertNull("none of it downloaded is no mix", mixOfQueue(listOf(mix("two", "d")), emptyList(), here))
    }

    @Test fun ofMixesWithTheSameDownloadsItIsTheOneItWasPlayedFrom() {
        val mixes = listOf(mix("one", "shared", "a"), mix("two", "shared", "b"))
        val here = app.siansa.offline.OfflineShelf(songs = setOf("shared"))
        assertEquals("two", mixOfQueue(mixes, queue("shared"), here, "mix/two")?.id)
        assertNull("not said, and both fit", mixOfQueue(mixes, queue("shared"), here))
        assertNull("its songs aren't the queue any more", mixOfQueue(mixes, queue("other"), here, "mix/two"))
    }
}
