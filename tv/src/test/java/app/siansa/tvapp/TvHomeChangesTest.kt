package app.siansa.tvapp

import app.siansa.data.SyncPhase
import app.siansa.data.SyncProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The owner's TV list of 14 Nov: Home's Sync pill, the lyrics alone (Today's mixes left the TV with issue #1670). */
class TvHomeChangesTest {
    @Test
    fun aRowCanBeLandscapeCards() {
        assertTrue(TvRow("Wide cards", emptyList(), landscape = true).landscape)
        assertFalse(TvRow("Recently added", emptyList()).landscape)
    }

    @Test
    fun theSyncPillTurnsWhileItRunsAndGoesRedWhenItFailed() {
        assertEquals(SyncPill.IDLE, syncPill(SyncProgress()))
        assertEquals(SyncPill.SYNCING, syncPill(SyncProgress(phase = SyncPhase.ALBUMS)))
        assertEquals(SyncPill.FAILED, syncPill(SyncProgress(error = "Couldn't reach the server")))
        // The quiet check at start says nothing when it fails.
        assertEquals(SyncPill.IDLE, syncPill(SyncProgress(error = "offline", quiet = true)))
        assertEquals(listOf("Sync", "Syncing…", "Sync failed"), SyncPill.entries.map { it.label })
    }

    @Test
    fun theLyricsHaveTheScreenToThemselves() {
        assertFalse(showsGuide(Panel.LYRICS))
        assertTrue(showsGuide(Panel.NONE))
        assertTrue(showsGuide(Panel.QUEUE))
    }

    @Test
    fun similarSongsOpenTheTvsOwnPage() {
        assertTrue(TvRoutes.SIMILAR_SONGS in TvRoutes.own)
    }
}
