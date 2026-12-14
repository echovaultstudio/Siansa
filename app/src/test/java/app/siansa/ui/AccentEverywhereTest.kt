package app.siansa.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The accent is what Material's own controls are drawn in (issue #1727; the owner, 14 Dec 2026: "activated stuff
 * like search bar takes on theme colour instead of accent"), in the theme as the app really builds it: every
 * colour scheme, accent, background and light or dark, on that theme's own page (Gitar's review of #1728: the
 * first test used two made-up pages and never went through `SiansaTheme`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AccentEverywhereTest {
    @get:Rule val compose = createComposeRule()

    private class Seen(val what: String, val primary: Color, val onPrimary: Color, val page: Color, val accent: Color, val onAccent: Color)

    /** Wallpaper colours come from the phone, so there is nothing fixed to check. */
    private val choices = buildList {
        for (colours in ThemeColours.entries - ThemeColours.WALLPAPER) for (selection in SelectionColour.entries)
            for (surfaces in SurfaceColour.entries) for (mode in listOf(ThemeMode.LIGHT, ThemeMode.DARK)) {
                add(ThemeChoice(mode = mode, colours = colours, selection = selection, surfaces = surfaces))
                if (mode == ThemeMode.DARK) add(ThemeChoice(mode = mode, colours = colours, selection = selection, surfaces = surfaces, pureBlack = true))
            }
    }

    private fun name(c: ThemeChoice) = "${c.colours.label}, ${c.selection.label}, ${c.surfaces.label}, ${c.mode.label}${if (c.pureBlack) ", pure black" else ""}"

    private fun check(seen: List<Seen>) {
        assertEquals(choices.size, seen.size)
        for (s in seen) {
            assertEquals("${s.what}: controls are the accent", s.accent, s.primary)
            assertEquals("${s.what}: what's on them", s.onAccent, s.onPrimary)
            assertTrue("${s.what}: seen on its page", contrastOf(s.primary, s.page) >= ACCENT_WORDS_CONTRAST)
            // Near black or white, whichever is better: the worst colour for both still gives 4.3 to 1.
            assertTrue("${s.what}: read on a button, ${contrastOf(s.onPrimary, s.primary)}", contrastOf(s.onPrimary, s.primary) >= 4.2f)
        }
    }

    @Test fun everyThemeDrawsItsControlsInTheAccent() {
        val seen = mutableListOf<Seen>()
        compose.setContent {
            for (choice in choices) SiansaTheme(choice) {
                val scheme = MaterialTheme.colorScheme
                seen += Seen(name(choice), scheme.primary, scheme.onPrimary, scheme.surface, Accent, OnAccent)
            }
        }
        compose.waitForIdle()
        check(seen)
    }

    /** Cover pages, dark whatever the phone is set to. */
    @Test fun soDoTheDarkPages() {
        val seen = mutableListOf<Seen>()
        compose.setContent {
            for (choice in choices) SiansaTheme(choice) {
                SiansaDarkTheme {
                    val scheme = MaterialTheme.colorScheme
                    seen += Seen(name(choice) + ", dark page", scheme.primary, scheme.onPrimary, scheme.surface, Accent, OnAccent)
                }
            }
        }
        compose.waitForIdle()
        check(seen)
    }
}
