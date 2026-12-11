package app.siansa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.siansa.net.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The top of Settings: the kind of server in its own colour, as in Your server (issue #1680). */
class YouCardTitleTest {
    @Test fun theKindIsInItsColourAndTheNameIsNot() {
        val yellow = serverColour(SourceKind.OPENSUBSONIC, dark = true)!!
        val title = youCardTitle("max", SourceKind.OPENSUBSONIC, yellow)
        assertEquals("max · OpenSubsonic", title.text)
        val span = title.spanStyles.single()
        assertEquals(yellow, span.item.color)
        assertEquals("OpenSubsonic", title.text.substring(span.start, span.end))
    }

    @Test fun withNoColourItsPlain() {
        val title = youCardTitle("max", SourceKind.LOCAL, null)
        assertTrue(title.spanStyles.isEmpty())
        assertEquals("max · ${SourceKind.LOCAL.label}", title.text)
    }

    @Test fun eachKindHasItsOwn() {
        val colours = listOf(SourceKind.OPENSUBSONIC, SourceKind.JELLYFIN, SourceKind.EMBY)
            .map { youCardTitle("max", it, serverColour(it, dark = true)).spanStyles.single().item.color }
        assertEquals(3, colours.toSet().size)
        assertTrue(colours.none { it == Color.Unspecified })
    }

    @Test fun theKindIsReadableOnTheCardInEitherTheme() {
        // Gitar's review of #1681: the colour the card draws (made readable on it), not the raw one.
        fun contrast(a: Color, b: Color): Double {
            val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
            return (hi + 0.05) / (lo + 0.05)
        }
        for (card in listOf(Color.White, Color(0xFFF7F2FA), Color(0xFF1B1B1F), Color(0xFF161124))) {
            for (kind in listOf(SourceKind.OPENSUBSONIC, SourceKind.EMBY, SourceKind.JELLYFIN)) {
                val drawn = youCardTitle("max", kind, serverColourOn(kind, card)).spanStyles.single().item.color
                assertTrue("$kind on $card", contrast(drawn, card) >= 4.5)
            }
        }
    }
}
