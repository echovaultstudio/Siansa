package app.siansa.ui

import androidx.compose.ui.graphics.Color
import app.siansa.data.Mix
import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * The one rule for what a picture is painted in, and its page (issue #1672; a Made for Kids mix of
 * cut-outs painted in Moss green, on a maroon page made up from the mix's id).
 */
class PictureGroundTest {
    private val green = Color(0xFF2E9A3A)
    private val blue = Color(0xFF2F6FB0)
    private val tones = mapOf("arne" to green, "pinocchio" to blue, "black" to Color(0xFF101010))
    private val tone: (String) -> Color? = { tones[it] }
    private val own = Color(0xFF7A2040) to Color(0xFF402030)

    @Test fun aPictureOfCoversIsPaintedInTheCoversColours() {
        val paint = pictureGround(chosen = null, top = "arne", distinct = listOf("arne", "pinocchio"), fallback = own, tone = tone)
        assertEquals(PicturePaint.of(green, blue), paint)
    }

    @Test fun withNoCoversItsTheCardsOwn() {
        assertEquals(PicturePaint.of(own.first, own.second), pictureGround(chosen = null, top = null, distinct = emptyList(), fallback = own, tone = tone))
    }

    @Test fun theMoodsWinWhenTheyreItsColour() {
        val mood = PicturePaint(Color.Red, Color.Yellow, Color.Black)
        assertEquals(mood, pictureGround(chosen = mood, top = "arne", distinct = listOf("arne"), fallback = own, tone = tone))
    }

    @Test fun withOneColourAmongTheCoversTheSecondIsAShadeOfItNotTheCardsOwn() {
        val (first, second) = pictureColors("arne", listOf("arne"), own, tone)
        assertEquals(green, first)
        assertEquals(CoverPaint.deeper(green), second)
    }

    @Test fun coversWhoseColoursArentReadYetFallBackToTheCardsOwn() {
        assertEquals(PicturePaint.of(own.first, own.second), pictureGround(null, "unknown", listOf("unknown"), own, tone))
    }

    private val kids = listOf(
        Song(id = "1", title = "Ut i naturen", albumId = "a1", coverArt = "arne"),
        Song(id = "2", title = "Till Godislandet", albumId = "a2", coverArt = "pinocchio"),
    )
    private val mix = Mix("m1", "beats-now", "2026-12-10", "Candlelit Cabin Chorus", "", "", kids, 0L, false)

    @Test fun aMixsPageIsTheColourOfItsCovers() {
        // Two covers, green then blue: the page is the first cover's green as the picture paints it (made bright
        // enough), darkened as a page is, whatever colour the mix's id makes (Gitar's review of #1673).
        val green = PicturePaint.of(this.green, blue).first
        assertEquals(CoverPaint.page(green), mixPageColour(mix, mix.id, drawn = null, tone = tone))
        assertNotEquals(CoverPaint.page(tileColors(mix.selectorId).first), mixPageColour(mix, mix.id, drawn = null, tone = tone))
    }

    @Test fun aMixsMosaicPageTakesTheCoversTheMosaicShows() {
        // Fewer than four covers: the mosaic shows one, so the page is its colour; four or more: the four it draws.
        assertEquals(listOf("arne"), mixPageCovers(mix, mosaic = true))
        val six = (1..6).map { Song(id = "$it", title = "Song $it", albumId = "a$it", coverArt = "c$it") }
        assertEquals(listOf("c1", "c2", "c3", "c4"), mixPageCovers(mix.copy(songs = six), mosaic = true))
        assertEquals(6, mixPageCovers(mix.copy(songs = six), mosaic = false).size)
        // A cover the mosaic doesn't show never sets the page's colour.
        val tones5 = mapOf("c5" to Color.Red)
        val idColours = tileColors("m1")
        assertEquals(CoverPaint.page(PicturePaint.of(idColours.first, idColours.second).first), mixPageColour(mix.copy(songs = six), "m1", null, mosaic = true, tone = { tones5[it] }))
    }

    @Test fun aMixsPageShowingTheCoverSiansaBeatsDrewTakesThatCoversColour() {
        val drawn = Color(0xFF334455)
        assertEquals(drawn, mixPageColour(null, "m1", drawn, tone = tone))
    }

    @Test fun aMixsPageOnAuraHasItsCoversOwnColours() {
        val six = (1..6).map { Song(id = "$it", title = "Song $it", albumId = "a$it", coverArt = "c$it") }
        val red = Color(0xFFC02020)
        val tones = mapOf("c1" to green, "c2" to green, "c3" to blue, "c4" to red)
        assertEquals(CoverTones(green, green, listOf(blue, red)), mixPageTones(mix.copy(songs = six), mosaic = true, tone = { tones[it] }))
        // No cover read: none, not a second colour from the mix's own. Without a cover at all, its own two.
        assertEquals(null, mixPageTones(mix, tone = { null }))
        assertEquals(tonesOf(tileColors(mix.id)), mixPageTones(mix.copy(songs = emptyList()), tone = { null }))
    }
}
