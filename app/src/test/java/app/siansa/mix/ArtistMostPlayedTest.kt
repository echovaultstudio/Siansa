package app.siansa.mix

import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

/** The radio from an artist's page: their most played songs, the most played first. */
class ArtistMostPlayedTest {
    private fun own(n: Int) = (1..n).map { Song("s$it", "Song $it", artist = "Mat Zo", album = "Album") }
    private fun plays(vararg counts: Pair<String, Long>) =
        counts.map { (id, n) -> SongPlays(Song(id, "Song ${id.drop(1)}", artist = "Mat Zo", album = "Album"), n, null) }

    @Test fun theFifteenMostPlayedComeFirstInOrder() {
        val counts = (1..20).map { "s$it" to it.toLong() }.toTypedArray()
        val songs = ArtistRadioMix.mostPlayed(own(20), plays(*counts))
        assertEquals(15, songs.size)
        assertEquals((20 downTo 6).map { "s$it" }, songs.map { it.id })
    }

    @Test fun withFewPlayedTheirOtherSongsFollowShuffled() {
        val songs = ArtistRadioMix.mostPlayed(own(10), plays("s4" to 9, "s2" to 3, "s7" to 0), random = Random(1))
        assertEquals(10, songs.size)
        assertEquals(listOf("s4", "s2"), songs.take(2).map { it.id })
        assertEquals((1..10).map { "s$it" }.toSet(), songs.map { it.id }.toSet())
    }

    @Test fun withoutAnyCountsItsTheirSongsAtRandom() {
        val songs = ArtistRadioMix.mostPlayed(own(30), emptyList(), random = Random(2))
        assertEquals(15, songs.size)
        assertEquals(15, songs.map { it.id }.distinct().size)
    }

    @Test fun copiesInTwoLibrariesAddUp() {
        // s1 is played 3 + 3 times as two copies (s1 on the phone, x1 in another library); s2 5 times.
        val copy = SongPlays(Song("x1", "Song 1", artist = "Mat Zo", album = "Album"), 3, null)
        val key = { s: Song -> s.title + "|" + s.album }
        val songs = ArtistRadioMix.mostPlayed(own(2), plays("s1" to 3, "s2" to 5) + copy, keyOf = key)
        assertEquals(listOf("s1", "s2"), songs.map { it.id })
    }

    @Test fun songsOfOtherArtistsOnTheirAlbumsArentAdded() {
        val songs = ArtistRadioMix.mostPlayed(own(2), plays("s1" to 1) + SongPlays(Song("g", "Guest"), 50, null))
        assertTrue(songs.none { it.id == "g" })
    }

    @Test fun offlineTheServerIsntAsked() = runBlocking {
        var asked = false
        val counts = ArtistRadioMix.playCounts(offline = true) { asked = true; plays("s1" to 3) }
        assertTrue(counts.isEmpty())
        assertTrue(!asked)
    }

    @Test fun theServersCountsAreUsedWhenTheyCome() = runBlocking {
        val counts = ArtistRadioMix.playCounts(offline = false) { plays("s1" to 3) }
        assertEquals(listOf("s1"), counts.map { it.song.id })
    }

    @Test fun whenTheCountsFailTheRadioStillHasItsSongs() = runBlocking {
        val why = ArrayList<String>()
        val counts = ArtistRadioMix.playCounts(offline = false, onMissing = { why += it }) { error("HTTP 500") }
        assertTrue(counts.isEmpty())
        assertEquals(listOf("HTTP 500"), why)
        assertEquals(15, ArtistRadioMix.mostPlayed(own(20), counts).size)
    }

    @Test fun aSlowServerIsntWaitedForLong() = runBlocking {
        val why = ArrayList<String>()
        val started = System.currentTimeMillis()
        val counts = ArtistRadioMix.playCounts(offline = false, waitMs = 50, onMissing = { why += it }) { delay(10_000); plays("s1" to 3) }
        assertTrue(counts.isEmpty())
        assertTrue("waited ${System.currentTimeMillis() - started} ms", System.currentTimeMillis() - started < 5_000)
        assertEquals(1, why.size)
    }
}
