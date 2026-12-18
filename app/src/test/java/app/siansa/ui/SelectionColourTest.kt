package app.siansa.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The accent colour, chosen in Themes (issues #313, #404). */
class SelectionColourTest {
    @Test fun matchThemeUsesTheThemesAccent() {
        assertEquals(Brand.Amber, selectionColourOf(SelectionColour.THEME, Brand.Amber, dark = true))
        val ocean = Color(0xFF1F6FD1)
        assertEquals(ocean, selectionColourOf(SelectionColour.THEME, ocean, dark = false))
    }

    @Test fun monoIsBlackOnLightAndWhiteOnDark() {
        // Issue #404: a mid grey (or amber) was hard to see on a white artist page.
        assertEquals(MonoOnLight, selectionColourOf(SelectionColour.THEME, Color(0xFF777777), dark = false))
        assertEquals(MonoOnDark, selectionColourOf(SelectionColour.THEME, Color(0xFF777777), dark = true))
    }

    /**
     * Issue #1727 (the owner, 14 Dec 2026: "activated stuff like search bar takes on theme colour instead of accent"):
     * what Material draws as on or focused (a field's line, a switch, a loading ring, a text button) is the accent.
     */
    @Test fun controlsTakeTheAccentNotTheThemesColour() {
        val ocean = androidx.compose.material3.lightColorScheme(primary = Color(0xFF1F6FD1), onPrimary = Color.White)
        val scheme = ocean.withAccent(Brand.Amber)
        assertEquals(Brand.Amber, scheme.primary)
        assertEquals(onSelectionColourOf(Brand.Amber), scheme.onPrimary)
        // Only the two change: pages, boxes and the chosen items' fill are as they were.
        assertEquals(ocean.surface, scheme.surface)
        assertEquals(ocean.primaryContainer, scheme.primaryContainer)
        assertEquals(ocean.secondaryContainer, scheme.secondaryContainer)
        assertEquals(ocean.tertiary, scheme.tertiary)
        // Every accent that can be picked: what's written on a filled control can be read.
        for (choice in SelectionColour.entries) for (dark in listOf(true, false)) {
            val page = if (dark) Color(0xFF121212) else Color(0xFFFCFCFC)
            val accent = accentFor(selectionColourOf(choice, Color(0xFF1F6FD1), dark), page)
            val made = ocean.withAccent(accent)
            assertTrue("${choice.label}, dark $dark: on the page", contrastOf(made.primary, page) >= ACCENT_MIN_CONTRAST)
            assertTrue("${choice.label}, dark $dark: as words", contrastOf(made.primary, page) >= ACCENT_WORDS_CONTRAST)
            // Words on a button: near black or white, whichever is better (Pink and Red had white at 3.6). The worst
            // colour for both still gives 4.3 to 1.
            assertTrue("${choice.label}, dark $dark: its text", contrastOf(made.onPrimary, made.primary) >= 4.2f)
        }
    }

    /** Your colour's preview: the play button is the picked colour with "Match theme", else the accent that's set. */
    @Test fun aPreviewShowsTheAccentThatThemeWouldHave() {
        val picked = Color(0xFF6CB0FF); val page = Color(0xFF121212)
        assertEquals(picked, previewAccent(SelectionColour.THEME, picked, page, dark = true))
        assertEquals(Color(0xFF2BB5A8), previewAccent(SelectionColour.TEAL, picked, page, dark = true))
        // On a light preview it's the shade for that page.
        assertTrue(contrastOf(previewAccent(SelectionColour.AMBER, picked, Color.White, dark = false), Color.White) >= ACCENT_WORDS_CONTRAST)
    }

    /** On a light page amber is a deep amber, not the brown that mixing it with black gave (#1727). */
    @Test fun aDeeperAccentKeepsItsColour() {
        val deep = accentFor(Brand.Amber, Color(0xFFFCFCFC))
        assertTrue(contrastOf(deep, Color(0xFFFCFCFC)) >= ACCENT_WORDS_CONTRAST)
        val (hue, strength, _) = hslOf(deep)
        assertEquals(hslOf(Brand.Amber).first, hue, 2f)
        assertTrue("strength $strength", strength > 0.9f)
        // Readable already: left as it is.
        assertEquals(Brand.Amber, accentFor(Brand.Amber, Color(0xFF121212)))
    }

    /** A light page's deep accent on something dark (the taped card's label) is made light again. */
    @Test fun anAccentForALightPageCanStillBeReadOnADarkLabel() {
        val label = Color(0xFF1A1206)
        for (choice in SelectionColour.entries) {
            val onLightPage = accentFor(selectionColourOf(choice, Color(0xFF777777), dark = false), Color(0xFFFCFCFC))
            assertTrue(choice.label, contrastOf(accentFor(onLightPage, label), label) >= ACCENT_WORDS_CONTRAST)
        }
    }

    @Test fun aChosenColourIsUsedAsItIs() {
        assertEquals(Color(0xFF2BB5A8), selectionColourOf(SelectionColour.TEAL, Brand.Amber, dark = true))
    }

    @Test fun aFaintAccentGetsAShadeThatStandsOut() {
        val white = Color.White
        val deeper = readableOn(Brand.Amber, white)
        assertNotEquals(Brand.Amber, deeper)
        assertTrue(contrastOf(deeper, white) >= ACCENT_MIN_CONTRAST)
        // Already readable: left as it is.
        assertEquals(Brand.Amber, readableOn(Brand.Amber, Color.Black))
        // A dark blue on black gets lighter.
        val navy = Color(0xFF1F3F8F)
        assertTrue(luminanceOf(readableOn(navy, Color.Black)) > luminanceOf(navy))
    }

    /** Every theme × every accent × light, dark and pure black: the accent can be seen on the page. */
    @Test fun everyAccentCanBeSeenOnEveryTheme() {
        data class Page(val name: String, val themeAccent: Color, val surface: Color, val dark: Boolean)
        val pages = buildList {
            add(Page("Siansa light", Brand.Amber, Color(0xFFFBF8FF), false))
            add(Page("Siansa dark", Brand.Amber, Brand.Plum, true))
            add(Page("Siansa black", Brand.Amber, Color.Black, true))
            ThemeColours.entries.filter { it.seed != null }.forEach { t ->
                for ((label, dark, black) in listOf(Triple("light", false, false), Triple("dark", true, false), Triple("black", true, true))) {
                    val r = ThemeTones.scheme(t.seed!!.toInt(), dark, mono = t == ThemeColours.MONO, black = black)
                    add(Page("${t.label} $label", Color(r.primary), Color(r.surface), dark))
                }
            }
        }
        for (page in pages) for (choice in SelectionColour.entries) {
            val accent = accentFor(selectionColourOf(choice, page.themeAccent, page.dark), page.surface)
            val ratio = contrastOf(accent, page.surface)
            assertTrue("${choice.label} on ${page.name}: $ratio", ratio >= ACCENT_MIN_CONTRAST)
        }
    }

    @Test fun textOnItStaysReadable() {
        assertEquals(Color(0xFF1A1400), onSelectionColourOf(Brand.Amber))
        assertEquals(Color.White, onSelectionColourOf(Color(0xFF5B3FD0)))
        assertEquals(Color.White, onSelectionColourOf(MonoOnLight))
        assertEquals(Color(0xFF1A1400), onSelectionColourOf(MonoOnDark))
    }

    @Test fun greyIsTold() {
        assertTrue(isGreyish(Color(0xFF777777)))
        assertFalse(isGreyish(Brand.Amber))
    }

    @Test fun unknownSavedValueIsTheTheme() {
        assertEquals(SelectionColour.THEME, SelectionColour.parse(null))
        assertEquals(SelectionColour.THEME, SelectionColour.parse("gone"))
        assertEquals(SelectionColour.PINK, SelectionColour.parse("PINK"))
        assertEquals("Match theme", SelectionColour.THEME.label)
    }

    /**
     * Issue #1796: the colour picker's own buttons take the accent the picked colour will give, as it changes: with
     * Match theme a new colour is a new accent; with an accent of its own, the accent stays.
     */
    @Test fun thePickersButtonsTakeThePickedColoursAccent() {
        val darkPage = Color(0xFF1E1E1E)
        val pink = 0xFFEB3E86.toInt()
        val teal = 0xFF0E9AA7.toInt()
        val pinkAccent = pickedAccent(SelectionColour.THEME, pink, darkPage, dark = true)
        val tealAccent = pickedAccent(SelectionColour.THEME, teal, darkPage, dark = true)
        assertNotEquals("A new colour, a new accent", pinkAccent, tealAccent)
        val (pinkHue) = hslOf(pinkAccent)
        assertTrue("Pink stays pink: $pinkHue", pinkHue in 300f..360f)
        assertTrue("It can be read on the page", contrastOf(pinkAccent, darkPage) >= 3f)
        assertEquals(
            "An accent of its own stays as the colour changes",
            pickedAccent(SelectionColour.BLUE, pink, darkPage, dark = true),
            pickedAccent(SelectionColour.BLUE, teal, darkPage, dark = true),
        )
        val lightPage = Color(0xFFFAFAFA)
        assertTrue("And on a light page", contrastOf(pickedAccent(SelectionColour.THEME, pink, lightPage, dark = false), lightPage) >= 3f)
    }
}
