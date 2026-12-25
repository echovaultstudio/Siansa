package app.siansa.net

import app.siansa.data.CardNames
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.PictureStyle
import app.siansa.ui.MixPictures
import app.siansa.mix.CardRow
import app.siansa.ui.RowOf
import app.siansa.ui.pictureChoices
import app.siansa.ui.rowLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A Siansa Beats mix's own cover (Siansa Beats 0.85).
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

    @Test fun aCoverIsAskedForAsACardShowsIt() {
        val b = "http://beats.lan:8090"
        val id = BeatsCovers.idOf(path, named = true)!!
        assertTrue(BeatsCovers.canName(id))
        // As it comes, and on a page: its pictures alone, without its name or a colour over them. Both are the app's to paint.
        assertEquals("$b/$path&colour=none&size=300&name=0", BeatsCovers.url(b, id, 300))
        // Small: one album.
        val small = BeatsCovers.tiny(id)
        assertEquals("$b/$path&colour=none&tiny=1&size=300&name=0", BeatsCovers.url(b, small, 150))
        assertEquals("$b/api/mixes/cover/k?colour=none&tiny=1&size=300&name=0", BeatsCovers.url(b, BeatsCovers.tiny(BeatsCovers.idOf("api/mixes/cover/k", named = true)!!), 300))
        // Kept on the phone apart from the cover it was before, with Siansa Beats' colour in it, so that one is never shown again.
        assertNotEquals(BeatsCovers.PREFIX + path, id.substringBefore('#'))
        // A cover of its own to the cover cache, and still Siansa Beats'.
        assertNotEquals(id, small)
        assertTrue(BeatsCovers.handles(small))
    }

    @Test fun aNameItCantWriteAndAnOlderSiansaBeats() {
        val other = BeatsCovers.idOf(path, named = false)!!
        assertFalse(BeatsCovers.canName(other))
        // Before 1.4: only ever as it is.
        val old = BeatsCovers.idOf(path)!!
        assertFalse(BeatsCovers.canName(old))
        assertEquals(old, BeatsCovers.tiny(old))
        assertNull(BeatsCovers.idOf("$path#named"))
    }

    @Test fun itsNameIsOnTheCoverUnlessTheRowPutsItUnder() {
        assertEquals(listOf(CardNames.ON, CardNames.UNDER), CardNames.forPicture(PictureStyle.BEATS))
        assertEquals(CardNames.entries.toList(), CardNames.forPicture(PictureStyle.MOSAIC))
        assertEquals(CardNames.ON, CardNames.AUTO.shown(PictureStyle.BEATS))
        assertEquals(CardNames.UNDER, CardNames.UNDER.shown(PictureStyle.BEATS))
        assertEquals(CardNames.AUTO, CardNames.AUTO.shown(PictureStyle.COVER))
    }

    @Test fun theAppsKeyGoesOnlyWithAMixesCoverAtSiansaBeats() {
        assertTrue(BeatsCovers.isCover("http://beats.lan:8090/", "http://beats.lan:8090/api/mixes/cover/k?size=300"))
        assertFalse(BeatsCovers.isCover("http://beats.lan:8090", "http://beats.lan:8090/api/art/cover/1"))
        assertFalse(BeatsCovers.isCover("http://beats.lan:8090", "http://music.lan/rest/getCoverArt?id=1"))
        assertFalse(BeatsCovers.isCover("http://beats.lan:8090", "http://beats.lan:8090.elsewhere.example/api/mixes/cover/k"))
        assertFalse(BeatsCovers.isCover("", "http://beats.lan:8090/api/mixes/cover/k"))
    }

    @Test fun siansaBeatsOwnCoverIsALookOfTheRowsItFills() {
        fun pictures(look: HomeLook, beats: Boolean) = pictureChoices(RowOf(HomeSection.MADE_FOR_YOU, beats = beats), CardRow(look))
        fun colour(row: CardRow) = rowLines(RowOf(HomeSection.MADE_FOR_YOU, beats = true), row).colour
        val beats = pictures(HomeLook.TILES, beats = true)
        val phone = pictures(HomeLook.TILES, beats = false)
        assertTrue(PictureStyle.BEATS in beats)
        assertFalse(PictureStyle.BEATS in phone)
        assertTrue(PictureStyle.MOSAIC in beats && PictureStyle.MOSAIC in phone)
        // Every type of Siansa's own shows it, so each offers it; Material's draw a thing's picture as it is.
        for (look in (HomeLook.OFFERED - HomeLook.MATERIAL)) assertTrue("$look", PictureStyle.BEATS in pictures(look, beats = true))
        // It comes with it, so there's no Auto there: the card's colour is round it from the start.
        for (picture in listOf(PictureStyle.BEATS, PictureStyle.AUTO)) for (look in (HomeLook.OFFERED - HomeLook.MATERIAL)) assertNull("$look $picture", colour(CardRow(look, picture = picture)))
        assertEquals(listOf(PictureStyle.MOSAIC, PictureStyle.COVER, PictureStyle.BEATS), beats)
        assertTrue(PictureStyle.AUTO in phone)
        // One picked for the row stays, and a retired one is as none picked.
        assertEquals(PictureStyle.BEATS, PictureStyle.AUTO.shown(beats = true))
        assertEquals(PictureStyle.AUTO, PictureStyle.AUTO.shown(beats = false))
        assertEquals(PictureStyle.MOSAIC, PictureStyle.MOSAIC.shown(beats = true))
        assertEquals(PictureStyle.BEATS, PictureStyle.POSTER.shown(beats = true))
        assertEquals(PictureStyle.AUTO, PictureStyle.POSTER.shown(beats = false))
        // Kept and read back as any look is.
        assertEquals(mapOf(HomeSection.MADE_FOR_YOU to PictureStyle.BEATS), PictureStyle.parse(PictureStyle.format(mapOf(HomeSection.MADE_FOR_YOU to PictureStyle.BEATS))))
    }

    @Test fun aMixesPageIsToldHowItsCardWasShown() {
        val cover = BeatsCovers.idOf(path)
        val kept = linkedMapOf("beats-a" to MixPictures.Shown(PictureStyle.BEATS, cover), "beats-b" to MixPictures.Shown(PictureStyle.CUTOUTS, null),
            "beats-d" to MixPictures.Shown(PictureStyle.BEATS, cover, named = false))
        assertEquals(kept, MixPictures.parse(MixPictures.format(kept)))
        // Kept before a line said where the names are: on the cover, as Siansa Beats' come.
        assertEquals(mapOf("beats-a" to MixPictures.Shown(PictureStyle.BEATS, cover, named = true)), MixPictures.parse("beats-a\tbeats\t$cover"))
        // What isn't a line of it, a look that's gone or a cover that isn't Siansa Beats' is left out.
        assertEquals(mapOf("beats-c" to MixPictures.Shown(PictureStyle.GLOW, null)),
            MixPictures.parse("junk\nbeats-x\tshape\t\nbeats-c\tglow\thttp://elsewhere.example/x.jpg\n\tglow\t"))
        assertEquals(emptyMap<String, MixPictures.Shown>(), MixPictures.parse(null))
        MixPictures.note("beats-a", PictureStyle.BEATS, cover, named = true)
        assertEquals(MixPictures.Shown(PictureStyle.BEATS, cover), MixPictures.of("beats-a"))
        MixPictures.note("beats-a", PictureStyle.BEATS, cover, named = false)  // its row's names went under the pictures: the page follows
        assertEquals(false, MixPictures.of("beats-a")?.named)
        MixPictures.note("beats-a", PictureStyle.POSTER, cover, named = true)  // as it does when the row's look changes
        assertEquals(PictureStyle.POSTER, MixPictures.of("beats-a")?.style)
        assertNull(MixPictures.of("beats-never-opened"))
    }

    @Test fun aMixesPageTakesItsColourFromTheCoverSiansaBeatsDrew() {
        // Issue #1597 (the page had the wrong colour): from the cover when that's the picture
        // the page shows; any other picture, or no cover, keeps the colour of its kind of mix.
        val cover = BeatsCovers.idOf(path)
        assertEquals(cover, app.siansa.ui.mixPageCover(MixPictures.Shown(PictureStyle.BEATS, cover)))
        assertNull(app.siansa.ui.mixPageCover(MixPictures.Shown(PictureStyle.POSTER, cover)))
        assertNull(app.siansa.ui.mixPageCover(MixPictures.Shown(PictureStyle.BEATS, null)))
        assertNull(app.siansa.ui.mixPageCover(null))
    }

    @Test fun aMixesPageHasItsNameOnTheCoverSiansaBeatsDrew() {
        fun named(own: String?, style: PictureStyle = PictureStyle.BEATS, on: Boolean = true) = app.siansa.ui.mixPageNamed(MixPictures.Shown(style, own, on))
        val cover = BeatsCovers.idOf(path, named = true)
        assertTrue(named(cover))
        assertFalse("its row has the names under", named(cover, on = false))
        assertFalse("its row shows one cover", named(cover, PictureStyle.COVER))
        // Without Siansa Beats' large letters it's the title under the cover.
        assertFalse("a name Siansa Beats has no letters for", named(BeatsCovers.idOf(path, named = false)))
        assertFalse("an older Siansa Beats", named(BeatsCovers.idOf(path)))
        assertFalse("no cover of its own", named(null))
        assertFalse("never opened from a card", app.siansa.ui.mixPageNamed(null))
    }
}
