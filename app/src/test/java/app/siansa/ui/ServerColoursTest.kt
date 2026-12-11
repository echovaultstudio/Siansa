package app.siansa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.siansa.net.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Each kind of server in its own colour (issue #1678; the owner, 10 Dec: Subsonic's yellow, Emby's green, Jellyfin's
 * purple), readable on the pages it's on: at least 4.5 to 1 against the darkest and lightest card colours, light and
 * dark.
 */
class ServerColoursTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private val darkCards = listOf(Color(0xFF121212), Color(0xFF1D1B20), Color(0xFF2B2930))
    private val lightCards = listOf(Color.White, Color(0xFFF7F2FA), Color(0xFFECE6F0))
    private val servers = SourceKind.entries.filter { it.ready }

    @Test fun eachServerKindIsReadableInDarkAndLight() {
        for (kind in servers) {
            darkCards.forEach { card -> assertTrue("$kind on $card in dark", contrast(serverColour(kind, dark = true)!!, card) >= 4.5) }
            lightCards.forEach { card -> assertTrue("$kind on $card in light", contrast(serverColour(kind, dark = false)!!, card) >= 4.5) }
        }
    }

    @Test fun theOwnersColours() {
        // Subsonic's yellow and Emby's green as they are in dark; Jellyfin's purple a little lighter, to be read.
        assertEquals(Color(0xFFFFC820), serverColour(SourceKind.OPENSUBSONIC, dark = true))
        assertEquals(Color(0xFF52B54B), serverColour(SourceKind.EMBY, dark = true))
        val jellyfin = serverColour(SourceKind.JELLYFIN, dark = true)!!
        assertTrue("purple: more red and blue than green", jellyfin.red > jellyfin.green && jellyfin.blue > jellyfin.green)
    }

    @Test fun eachServerKindHasItsOwnColour() {
        assertEquals(servers.size, servers.map { serverColour(it, dark = true) }.toSet().size)
        assertEquals(servers.size, servers.map { serverColour(it, dark = false) }.toSet().size)
    }

    @Test fun filesOnThisPhoneHaveNoServerColour() {
        assertNull(serverColour(SourceKind.LOCAL, dark = true))
    }

    @Test fun onAnyThemesCardTheColourIsMadeReadable() {
        // Gitar's review of #1679: whatever the theme's card is (its own colours, a tinted one, Your colour), the words
        // are at least 4.5 to 1 on it, the kind's own colour where it already is.
        val cards = listOf(
            Color.Black, Color(0xFF161124), Color(0xFF1D2A1F), Color(0xFF3A3250), Color(0xFF5A4A70),
            Color.White, Color(0xFFFBF8FF), Color(0xFFE8F0E0), Color(0xFFFFF4D0), Color(0xFFC9C0DA),
        )
        for (kind in servers) for (card in cards) {
            val c = serverColourOn(kind, card)!!
            assertTrue("$kind on $card: ${contrast(c, card)}", contrast(c, card) >= 4.5)
        }
        assertEquals("kept as it is where it reads", serverColour(SourceKind.EMBY, dark = true), serverColourOn(SourceKind.EMBY, Color(0xFF161124)))
    }
}
