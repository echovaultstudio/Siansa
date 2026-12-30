package app.siansa.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class GlassLookTest {
    @Test fun `what is saved reads back the same`() {
        val look = GlassLook(blur = 10, strength = 85, corner = 0, edge = 100, play = 40, playStyle = PlayStyle.GLASS, font = GlassFont.GEOLOGICA)
        assertEquals(look, GlassLook.parse(look.format()))
    }

    @Test fun `nothing saved, or something damaged, is Siansa's own look`() {
        assertEquals(GlassLook.Default, GlassLook.parse(null))
        assertEquals(GlassLook.Default, GlassLook.parse(""))
        assertEquals(GlassLook.Default, GlassLook.parse("50,60,50"))
        assertEquals(GlassLook.Default, GlassLook.parse("50,sixty,50,35,25"))
        assertEquals(GlassLook.Default, GlassLook.parse("50,60,50,35,25,1,2,0,0,1,0,50,0,7"))
    }

    @Test fun `Siansa's own look is the one tuned on a phone`() {
        assertEquals(GlassLook(blur = 30, strength = 100, corner = 50, edge = 45, play = 50, playStyle = PlayStyle.SOLID, font = GlassFont.ORIGINAL, pills = PillStyle.GLASS, pageTop = PageTop.NONE), GlassLook.Default)
    }

    @Test fun `a look kept before there were fonts, or with one that doesn't exist, takes Siansa's own font`() {
        assertEquals(GlassFont.DEFAULT, GlassLook.parse("10,20,30,40,50,1").font)
        assertEquals(GlassFont.DEFAULT, GlassLook.parse("10,20,30,40,50,1,9").font)
        assertEquals(GlassFont.NUNITO, GlassLook.parse("10,20,30,40,50,1,${GlassFont.NUNITO.ordinal}").font)
    }

    // A look is kept by a font's place in the list: one that moved would change every kept look.
    @Test fun `the fonts keep their places`() {
        assertEquals(listOf("RUBIK", "NUNITO", "GEOLOGICA", "MANROPE", "ORIGINAL", "POPPINS"), GlassFont.entries.map { it.name })
    }

    @Test fun `a look kept before Play had styles still reads, with the solid Play`() {
        assertEquals(GlassLook(10, 20, 30, 40, 50, PlayStyle.SOLID), GlassLook.parse("10,20,30,40,50"))
    }

    @Test fun `a style that doesn't exist is the solid Play`() {
        assertEquals(PlayStyle.SOLID, GlassLook.parse("10,20,30,40,50,9").playStyle)
        // The tinted Play was the third: a look kept with it has the solid one, and the rest of it as it was.
        assertEquals(GlassLook(10, 20, 30, 40, 50, PlayStyle.SOLID, GlassFont.NUNITO), GlassLook.parse("10,20,30,40,50,2,${GlassFont.NUNITO.ordinal}"))
        assertEquals(listOf("SOLID", "GLASS"), PlayStyle.entries.map { it.name })
        // A whole look as kept today, with the tinted Play in it: only Play changes.
        val whole = GlassLook(10, 20, 30, 40, 50, PlayStyle.GLASS, GlassFont.NUNITO, PillStyle.SOLID, PageTop.THEME, artistCarry = false, PlayingBackground.GLOW, 80)
        assertEquals(whole.copy(playStyle = PlayStyle.SOLID), GlassLook.parse(whole.format().split(',').mapIndexed { i, part -> if (i == 5) "2" else part }.joinToString(",")))
        assertEquals(PlayStyle.GLASS, GlassLook.parse("10,20,30,40,50,1").playStyle)
    }

    @Test fun `an amount outside its slider is brought back onto it`() {
        assertEquals(GlassLook(0, 100, 0, 100, 0, PlayStyle.SOLID), GlassLook.parse("-40,900,-1,101,-7"))
    }

    @Test fun `every amount stays within what may be drawn`() {
        for (percent in listOf(-50, 0, 1, 50, 99, 100, 250)) {
            val look = GlassLook(percent, percent, percent, percent, percent)
            assertTrue(look.blurDp in GlassLook.BLUR_LEAST..GlassLook.BLUR_MOST)
            assertTrue(look.dim in GlassLook.DIM_LEAST..GlassLook.DIM_MOST)
            assertTrue(look.cardCornerDp in GlassLook.CORNER_LEAST..GlassLook.CORNER_MOST)
            assertEquals(look.cardCornerDp / 2f, look.pieceCornerDp, 0.001f)
            assertTrue(look.edgeAlpha in 0f..GlassLook.EDGE_MOST)
            assertTrue(look.playDp in GlassLook.PLAY_LEAST..GlassLook.PLAY_MOST)
        }
    }

    @Test fun `more glass strength lets more of the picture through`() {
        assertTrue(GlassLook(strength = 100).dim < GlassLook(strength = 0).dim)
    }

    // The worst picture for white words is a white one, and for dark words on a light page a black one. With the
    // least dim the sliders allow, both still reach the contrast body text needs (WCAG AA, 4.5 to 1).
    @Test fun `words read on any picture at the strongest glass`() {
        val dim = GlassLook(strength = 100).dim
        val whitePictureDimmed = luminance(1f - dim)
        assertTrue(contrast(1f, whitePictureDimmed) >= 4.5f)
        val blackPictureLightened = luminance(dim)
        assertTrue(contrast(blackPictureLightened, luminance(0.1f)) >= 4.5f)
    }

    private fun luminance(grey: Float): Float = if (grey <= 0.04045f) grey / 12.92f else ((grey + 0.055f) / 1.055f).pow(2.4f)
    private fun contrast(lighter: Float, darker: Float): Float = (lighter + 0.05f) / (darker + 0.05f)

    @Test fun `a look kept before the newer choices takes Siansa's own for them`() {
        val old = GlassLook.parse("10,20,30,40,50,1,2")
        assertEquals(PillStyle.GLASS, old.pills)
        assertEquals(PageTop.NONE, old.pageTop)
        assertEquals(true, old.artistCarry)
        assertEquals(PlayingBackground.BLUR, old.playingBackground)
        assertEquals(GlassLook.PLAYING_AMOUNT, old.playingAmount)
    }

    @Test fun `the newer choices are kept and read back`() {
        val look = GlassLook(pills = PillStyle.SOLID, pageTop = PageTop.SONG, artistCarry = false, playingBackground = PlayingBackground.GLOW, playingAmount = 80)
        assertEquals(look, GlassLook.parse(look.format()))
        assertEquals(PlayingBackground.BLUR, GlassLook.parse("10,20,30,40,50,1,2,0,0,1,9,50").playingBackground)
        assertEquals(100, GlassLook.parse("10,20,30,40,50,1,2,0,0,1,0,400").playingAmount)
    }

    // Each is kept by its place in its list: one that moved would change every kept look.
    @Test fun `the newer choices keep their places`() {
        assertEquals(listOf("GLASS", "SOLID"), PillStyle.entries.map { it.name })
        assertEquals(listOf("SONG", "THEME", "NONE"), PageTop.entries.map { it.name })
        assertEquals(listOf("BLUR" to 0, "GRADIENT" to 1, "GLOW" to 2, "AURA" to 4), PlayingBackground.entries.map { it.name to it.kept })
        assertEquals(listOf("COLOUR", "AURA"), PageBackground.entries.map { it.name })
    }

    @Test fun `a look kept with the background that was taken out shows Blur`() {
        assertEquals(PlayingBackground.BLUR, GlassLook.parse("10,20,30,40,50,1,2,0,0,1,3,50").playingBackground)
        assertEquals(listOf(PlayingBackground.GLOW, PlayingBackground.AURA, PlayingBackground.BLUR, PlayingBackground.GRADIENT), PlayingBackground.offered)
    }

    @Test fun `Aura is kept behind now playing and on pages, and a look from before has neither`() {
        val look = GlassLook(playingBackground = PlayingBackground.AURA, pageBackground = PageBackground.AURA)
        assertEquals(look, GlassLook.parse(look.format()))
        // A look kept before pages had a choice: as it was, its pages in one colour.
        val before = GlassLook.parse("10,20,30,40,50,1,2,0,0,1,2,75")
        assertEquals(PlayingBackground.GLOW to 75, before.playingBackground to before.playingAmount)
        assertEquals(PageBackground.COLOUR, before.pageBackground)
        assertEquals(PageBackground.COLOUR, GlassLook.parse("10,20,30,40,50,1,2,0,0,1,2,75,9").pageBackground)
    }
}
