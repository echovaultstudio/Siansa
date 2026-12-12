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
        // Named as the phone's Home pill (issue #1709): it opens Sources.
        assertEquals(listOf("Sources", "Syncing…", "Sync failed"), SyncPill.entries.map { it.label })
    }

    @Test
    fun homesPillOpensSourcesAsOnThePhone() {
        val dir = listOf(java.io.File("src/main/java/app/siansa/tvapp"), java.io.File("tv/src/main/java/app/siansa/tvapp")).first { it.isDirectory }
        val home = java.io.File(dir, "TvHome.kt").readText()
        val pill = home.substringAfter("private fun SyncPillButton(").substringBefore("\n}\n")
        // OK opens the page, whatever the pill shows; it doesn't start a sync by itself any more.
        assertTrue(pill.contains("onOpen()"))
        assertFalse(pill.contains("sync.start("))
        assertTrue(home.contains("SyncPillButton(sync, onOpen = { nav.navigate(TvRoutes.SOURCES)"))
        // The page is the phone's Sources panel, with no second title above it.
        val sources = java.io.File(dir, "TvSettings.kt").readText().substringAfter("fun TvSources(").substringBefore("\n}\n")
        assertTrue(sources.contains("SourcesPanel("))
        assertFalse(sources.contains("Show music from"))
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
