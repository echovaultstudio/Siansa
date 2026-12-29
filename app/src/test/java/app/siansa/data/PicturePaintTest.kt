package app.siansa.data

import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.siansa.ui.hsl
import app.siansa.ui.CoverPaint
import app.siansa.ui.lift
import app.siansa.ui.stickerSpots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A card's picture colours. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class PicturePaintTest {
    @Test fun aDullColourIsMadeBright() {
        val c = lift(Color(0xFF6B5E4E))
        assertTrue("$c", CoverPaint.toneOf(c) > 60 && !CoverPaint.isGrey(c))
    }

    @Test fun aGreyCoverTurnsSilverNotGrey() {
        val c = lift(Color(0xFF777777))
        assertTrue("cool and light: $c", c.blue > c.red && CoverPaint.toneOf(c) > 70)
    }

    @Test fun stickersSitTheSameForOneCardAndDifferentlyForAnother() {
        assertEquals(stickerSpots(PictureStyle.PILE, 7).map { it.x to it.angle }, stickerSpots(PictureStyle.PILE, 7).map { it.x to it.angle })
        assertNotEquals(stickerSpots(PictureStyle.PILE, 7).map { it.angle }, stickerSpots(PictureStyle.PILE, 8).map { it.angle })
        assertEquals(4, stickerSpots(PictureStyle.CUTOUTS, 1).size)
        assertTrue(stickerSpots(PictureStyle.CUTOUTS, 1).first().round)
    }

    /** Issue #1518: a picture of stickers never shows one cover twice, whatever the number of albums. */
    @Test fun stickersShowEachCoverOnce() {
        for (kind in listOf(PictureStyle.PILE, PictureStyle.TAPED, PictureStyle.CUTOUTS)) for (n in 1..7) for (seed in listOf(-3, 0, 7, 1234567)) {
            val covers = (1..n).map { "c$it" }
            val placed = app.siansa.ui.stickerCovers(kind, seed, covers)
            assertEquals("$kind $n $seed", minOf(n, stickerSpots(kind, seed).size), placed.size)
            assertEquals("$kind $n $seed", placed.size, placed.map { it.second }.distinct().size)
        }
        assertEquals(3, app.siansa.ui.stickerCovers(PictureStyle.PILE, 1, listOf("a", "b", "a", "c")).size)
    }
}
