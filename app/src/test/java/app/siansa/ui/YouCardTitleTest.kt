package app.siansa.ui

import androidx.compose.ui.graphics.Color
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
}
