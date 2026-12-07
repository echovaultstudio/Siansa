package app.siansa.net

import app.siansa.ui.homeMixCovers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A Siansa Beats mix's own cover (Siansa Beats 0.85; the owner, 7 Dec: "allow Siansa Dev to show the new AI images").
 */
class BeatsCoversTest {
    private val path = "api/mixes/cover/2026-12-07-flow-1?user=max&v=ab12cd34ef"

    @Test fun aMixesPathIsACoverIdOfItsOwnKind() {
        val id = BeatsCovers.idOf(path)!!
        assertEquals(BeatsCovers.PREFIX + path, id)
        assertTrue(BeatsCovers.handles(id))
        assertEquals(id, BeatsCovers.idOf("/$path"))
        assertFalse(BeatsCovers.handles("al-123"))
        assertFalse(BeatsCovers.handles(null))
    }

    @Test fun onlyAMixesCoverAtSiansaBeatsIsTaken() {
        // An address of its own, another path, a way out of the folder, or nothing: no cover.
        for (given in listOf(null, "", " ", "api/mixes/cover/", "https://elsewhere.example/api/mixes/cover/x", "api/art/cover/1",
            "api/mixes/cover/../../secret", "//elsewhere.example/api/mixes/cover/x")) {
            assertNull(given, BeatsCovers.idOf(given))
        }
    }

    @Test fun askedForAtSiansaBeatsOwnAddressAtTheNextSizeUpWithoutItsName() {
        val id = BeatsCovers.idOf(path)!!
        assertEquals("http://beats.lan:8090/$path&size=300&name=0", BeatsCovers.url("http://beats.lan:8090/", id, 300))
        assertEquals("http://beats.lan:8090/$path&size=96&name=0", BeatsCovers.url("http://beats.lan:8090", id, 64))
        assertEquals("http://beats.lan:8090/$path&size=640&name=0", BeatsCovers.url("http://beats.lan:8090", id, 400))
        assertEquals("http://beats.lan:8090/$path&size=640&name=0", BeatsCovers.url("http://beats.lan:8090", id, 2000))
        assertEquals("http://beats.lan:8090/$path&size=300&name=0", BeatsCovers.url("http://beats.lan:8090", id, null))
        assertEquals("http://b/api/mixes/cover/k?size=300&name=0", BeatsCovers.url("http://b", BeatsCovers.idOf("api/mixes/cover/k")!!, 300))
    }

    @Test fun theAppsKeyGoesOnlyWithAMixesCoverAtSiansaBeats() {
        assertTrue(BeatsCovers.isCover("http://beats.lan:8090/", "http://beats.lan:8090/api/mixes/cover/k?size=300"))
        assertFalse(BeatsCovers.isCover("http://beats.lan:8090", "http://beats.lan:8090/api/art/cover/1"))
        assertFalse(BeatsCovers.isCover("http://beats.lan:8090", "http://music.lan/rest/getCoverArt?id=1"))
        assertFalse(BeatsCovers.isCover("http://beats.lan:8090", "http://beats.lan:8090.elsewhere.example/api/mixes/cover/k"))
        assertFalse(BeatsCovers.isCover("", "http://beats.lan:8090/api/mixes/cover/k"))
    }

    @Test fun aMixesCardShowsItsOwnCoverAloneWhenThereIsOneAndItsWanted() {
        val albums = { listOf("al-1", "al-2", "al-3", "al-4") }
        assertEquals(listOf("beats-cover:x"), homeMixCovers("beats-cover:x", true, albums))
        assertEquals(albums(), homeMixCovers("beats-cover:x", false, albums))  // switched off on Siansa Beats' card
        assertEquals(albums(), homeMixCovers(null, true, albums))  // an older Siansa Beats
    }
}
