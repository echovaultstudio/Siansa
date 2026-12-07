package app.siansa.net

import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.PictureStyle
import app.siansa.ui.MixPictures
import app.siansa.ui.rowOptions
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

    @Test fun siansaBeatsOwnCoverIsALookOfTheRowsItFills() {
        // The owner, 7 Dec: "a separate toggle for picture from beats… selecting cut outs shows generated ones".
        val beats = rowOptions(HomeSection.MADE_FOR_YOU, HomeLook.TILES, null, beats = true).pictures
        val phone = rowOptions(HomeSection.MADE_FOR_YOU, HomeLook.TILES, null, beats = false).pictures
        assertTrue(PictureStyle.BEATS in beats)
        assertFalse(PictureStyle.BEATS in phone)
        assertTrue(PictureStyle.CUTOUTS in beats && PictureStyle.CUTOUTS in phone)
        // Kept and read back as any look is.
        assertEquals(mapOf(HomeSection.MADE_FOR_YOU to PictureStyle.BEATS), PictureStyle.parse(PictureStyle.format(mapOf(HomeSection.MADE_FOR_YOU to PictureStyle.BEATS))))
    }

    @Test fun aMixesPageIsToldHowItsCardWasShown() {
        // The owner, 7 Dec: "whatever is selected needs to be the image on the actual list page".
        val cover = BeatsCovers.idOf(path)
        val kept = linkedMapOf("beats-a" to MixPictures.Shown(PictureStyle.BEATS, cover), "beats-b" to MixPictures.Shown(PictureStyle.CUTOUTS, null))
        assertEquals(kept, MixPictures.parse(MixPictures.format(kept)))
        // What isn't a line of it, a look that's gone or a cover that isn't Siansa Beats' is left out.
        assertEquals(mapOf("beats-c" to MixPictures.Shown(PictureStyle.GLOW, null)),
            MixPictures.parse("junk\nbeats-x\tshape\t\nbeats-c\tglow\thttp://elsewhere.example/x.jpg\n\tglow\t"))
        assertEquals(emptyMap<String, MixPictures.Shown>(), MixPictures.parse(null))
        MixPictures.note("beats-a", PictureStyle.BEATS, cover)
        assertEquals(MixPictures.Shown(PictureStyle.BEATS, cover), MixPictures.of("beats-a"))
        MixPictures.note("beats-a", PictureStyle.POSTER, cover)  // its row's look changed: the page follows
        assertEquals(PictureStyle.POSTER, MixPictures.of("beats-a")?.style)
        assertNull(MixPictures.of("beats-never-opened"))
    }

    @Test fun aMixesPageTakesItsColourFromTheCoverSiansaBeatsDrew() {
        // Issue #1597 (the owner, 7 Dec: the page's colour "seems totally off"): from the cover when that's the picture
        // the page shows; any other picture, or no cover, keeps the colour of its kind of mix.
        val cover = BeatsCovers.idOf(path)
        assertEquals(cover, app.siansa.ui.mixPageCover(MixPictures.Shown(PictureStyle.BEATS, cover)))
        assertNull(app.siansa.ui.mixPageCover(MixPictures.Shown(PictureStyle.POSTER, cover)))
        assertNull(app.siansa.ui.mixPageCover(MixPictures.Shown(PictureStyle.BEATS, null)))
        assertNull(app.siansa.ui.mixPageCover(null))
    }
}
