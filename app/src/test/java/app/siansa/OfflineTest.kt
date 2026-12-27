package app.siansa

import app.siansa.data.AppSettings
import app.siansa.data.Song
import app.siansa.net.ConnectionState
import app.siansa.net.offlinePick
import app.siansa.net.retryDelayMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Offline: what can play, and when the AI tools say they're not available. */
class OfflineTest {
    private fun songs(vararg ids: String) = ids.map { Song(id = it, title = it) }
    private val downloaded = setOf("b", "d")

    @Test fun onlyDownloadedSongsPlayFromTheChosenOne() {
        val pick = offlinePick(songs("a", "b", "c", "d"), 1, downloaded::contains)
        assertEquals(listOf("b", "d"), pick.songs.map { it.id })
        assertEquals(0, pick.start)
        assertFalse(pick.skipped)
    }

    @Test fun aSongNotDownloadedStartsAtTheNextDownloadedOne() {
        val pick = offlinePick(songs("a", "b", "c", "d"), 2, downloaded::contains)
        assertEquals("d", pick.songs[pick.start].id)
        assertTrue(pick.skipped)
    }

    @Test fun afterTheLastDownloadedSongItWrapsRound() {
        val pick = offlinePick(songs("a", "b", "c", "d", "e"), 4, downloaded::contains)
        assertEquals("b", pick.songs[pick.start].id)
    }

    @Test fun nothingDownloadedPlaysNothing() {
        assertTrue(offlinePick(songs("a", "c"), 0, downloaded::contains).songs.isEmpty())
    }

    private val withAudioMuse = AppSettings(audioMuseUrl = "http://am")

    @Test fun offlineMeansNoNetworkOrServerDown() {
        assertTrue(ConnectionState(network = false).offline)
        assertTrue(ConnectionState(network = true, server = false).offline)
        assertFalse(ConnectionState(network = true, server = null).offline)
        assertFalse(ConnectionState(network = true, server = true).offline)
    }

    @Test fun aiToolsSayWhyTheyCantRun() {
        assertEquals("You're offline.", ConnectionState(network = false).aiProblem(withAudioMuse))
        assertEquals("AudioMuse-AI isn't answering.", ConnectionState(network = true, audioMuse = false).aiProblem(withAudioMuse))
        assertNull(ConnectionState(network = true, audioMuse = true).aiProblem(withAudioMuse))
        assertNull(ConnectionState(network = true, audioMuse = null).aiProblem(withAudioMuse))
        // Nothing set up for sound: said as neither, with where to add one (issue #2020).
        assertEquals("Neither Siansa Beats nor AudioMuse-AI is set up: add one in Settings › Services.", ConnectionState().aiProblem(AppSettings()))
    }

    @Test fun looksAgainSoonAfterTheConnectionIsLostThenEveryFewMinutes() {
        assertEquals(listOf(5_000L, 15_000L, 30_000L, 180_000L, 180_000L), (0..4).map { retryDelayMs(it) })
    }

    @Test fun theReachabilityCheckSendsNoSubsonicRequest() {
        // Navidrome logged "missing parameter: 'u'" twice for every check of /rest/ping.view without a login.
        org.junit.Assert.assertEquals("http://192.168.1.20:30043/", app.siansa.net.reachabilityUrl("http://192.168.1.20:30043/"))
        org.junit.Assert.assertEquals("https://music.example.com/navidrome/", app.siansa.net.reachabilityUrl("https://music.example.com/navidrome"))
        org.junit.Assert.assertFalse(app.siansa.net.reachabilityUrl("http://nd:4533").contains("/rest/"))
    }
}
