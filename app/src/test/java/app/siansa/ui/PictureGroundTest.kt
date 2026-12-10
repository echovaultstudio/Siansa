package app.siansa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import app.siansa.data.Mix
import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * The one rule for what a picture is painted in, and its page (issue #1672; the owner, 10 Dec: a Made for Kids mix of
 * cut-outs painted in Moss green, on a maroon page made up from the mix's id).
 */
class PictureGroundTest {
    private val green = Color(0xFF2E9A3A)
    private val blue = Color(0xFF2F6FB0)
    private val tones = mapOf("arne" to green, "pinocchio" to blue, "black" to Color(0xFF101010))
    private val tone: (String) -> Color? = { tones[it] }
    private val moss = PicturePaint(Color(0xFF6B8E23), Color(0xFF8FBC4F), Color(0xFF2F3F10))
    private val own = Color(0xFF7A2040) to Color(0xFF402030)

    @Test fun aPictureOfCoversIsPaintedInTheCoversColoursNotTheCardColour() {
        val paint = pictureGround(chosen = null, look = moss, top = "arne", distinct = listOf("arne", "pinocchio"), fallback = own, tone = tone)
        assertEquals(PicturePaint.of(green, blue), paint)
        assertNotEquals(moss, paint)
    }

    @Test fun theCardColourPaintsOnlyAPictureWithNoCovers() {
        assertEquals(moss, pictureGround(chosen = null, look = moss, top = null, distinct = emptyList(), fallback = own, tone = tone))
    }

    @Test fun aSetOrMoodsTheRowPicksWin() {
        val mood = PicturePaint(Color.Red, Color.Yellow, Color.Black)
        assertEquals(mood, pictureGround(chosen = mood, look = moss, top = "arne", distinct = listOf("arne"), fallback = own, tone = tone))
    }

    @Test fun withOneColourAmongTheCoversTheSecondIsAShadeOfItNotTheCardsOwn() {
        val (first, second) = pictureColors("arne", listOf("arne"), own, tone)
        assertEquals(green, first)
        assertEquals(lerp(green, Color.Black, 0.4f), second)
    }

    @Test fun coversWhoseColoursArentReadYetFallBackToTheCardsOwn() {
        assertEquals(PicturePaint.of(own.first, own.second), pictureGround(null, null, "unknown", listOf("unknown"), own, tone))
    }

    @Test fun aMixsPageIsTheColourOfItsPicture() {
        val songs = listOf(Song(id = "1", title = "Ut i naturen", albumId = "a1", coverArt = "arne"), Song(id = "2", title = "Till Godislandet", albumId = "a2", coverArt = "pinocchio"))
        val mix = Mix("m1", "beats-now", "2026-12-10", "Candlelit Cabin Chorus", "", "", songs, 0L, false)
        val picture = pictureGround(null, null, topCover(albumCoversOf(songs), null), albumCoversOf(songs).distinct(), tileColors(mix.id), tone)
        assertEquals(lerp(picture.first, Color.Black, 0.25f), mixPageColour(mix, mix.id, drawn = null, tone = tone))
        // Not the colour made up from its kind of mix, as before.
        assertNotEquals(lerp(tileColors(mix.selectorId).first, Color.Black, 0.25f), mixPageColour(mix, mix.id, drawn = null, tone = tone))
    }

    @Test fun aMixsPageShowingTheCoverSiansaBeatsDrewTakesThatCoversColour() {
        val drawn = Color(0xFF334455)
        assertEquals(drawn, mixPageColour(null, "m1", drawn, tone))
    }

    private fun albumCoversOf(songs: List<Song>) = app.siansa.data.albumCovers(songs, 6)
}
