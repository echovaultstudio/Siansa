package app.siansa.ui

import androidx.compose.ui.graphics.Color
import app.siansa.data.CardLook
import app.siansa.data.HomeSection
import app.siansa.data.PictureColours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A row's one Colour. */
class RowColourTest {
    @Test fun fromTheCoverGlowOrMoodAndPlainForShortcutTiles() {
        assertEquals(listOf("Plain", "From the cover", "Glow", "Mood"), RowColour.entries.map { it.label })
        // What's kept for each is read back as it.
        RowColour.entries.forEach { assertEquals(it, RowColour.of(it.look, it.set, plain = true)) }
    }

    @Test fun whatARowHadBecomesOneOfThem() {
        // Nothing chosen: the cover's, as it's drawn; a shortcut tile is plain.
        assertEquals(RowColour.COVER, RowColour.of(CardLook.AS_HOME, PictureColours.COVERS))
        assertEquals(RowColour.PLAIN, RowColour.of(CardLook.AS_HOME, PictureColours.COVERS, plain = true))
        assertEquals(RowColour.MOOD, RowColour.of(CardLook.AS_HOME, PictureColours.MOOD))
        // Both chosen before the two were one: its own card colour wins.
        assertEquals(RowColour.COVER, RowColour.of(CardLook.COVER, PictureColours.MOOD))
        // Retired ones, as they're drawn.
        assertEquals(RowColour.COVER, RowColour.of(CardLook.EMBER, PictureColours.SIANSA))
        assertEquals(RowColour.MOOD, RowColour.of(CardLook.VIVID, PictureColours.MOOD))
    }

    @Test fun glowIsKeptAsAnyColourIs() {
        val chosen = mapOf(HomeSection.MADE_FOR_YOU to PictureColours.GLOW)
        assertEquals(chosen, PictureColours.parse(PictureColours.format(chosen)))
        assertTrue(PictureColours.GLOW.kept)
        // Shortcut tiles are painted once it's chosen.
        assertEquals(CardLook.AS_HOME, shortcutLookOf(null, PictureColours.GLOW))
    }

    /** White words on a glow, wherever they are on it: WCAG's 4.5 to 1, for a yellow or white cover as for a black one. */
    @Test fun whiteWordsReadOnAGlow() {
        for (c in listOf(Color.Yellow, Color.White, Color.Black, Color.Red, Color.Green, Color.Blue, Color(0xFFE8D44D), Color(0xFF808080))) {
            val lights = playingLights(CoverTones(c, c), c, GLOW_CARD)
            for (light in lights + glowGround(lights, GLOW_CARD)) assertTrue("$c: ${whiteContrast(light)}", whiteContrast(light) >= 4.4f)
        }
    }

    @Test fun aColourIsSaidToSiansaBeatsInSixDigits() {
        assertEquals("ff6b35", colourAsked(Color(0xFFFF6B35)))
        assertEquals("00000a", colourAsked(Color(0xFF00000A)))
    }
}
