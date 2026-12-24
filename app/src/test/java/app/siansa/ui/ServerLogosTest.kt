package app.siansa.ui

import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import app.siansa.net.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerLogosTest {
    private fun paths(group: VectorGroup): List<VectorPath> = group.flatMap {
        when (it) {
            is VectorPath -> listOf(it)
            is VectorGroup -> paths(it)
        }
    }

    @Test fun everyServersLogoDrawsSomething() {
        for (kind in SourceKind.entries) {
            for (dark in listOf(true, false)) {
                val drawn = paths(serverLogo(kind, dark).root)
                assertTrue("$kind draws something", drawn.isNotEmpty() && drawn.all { it.pathData.size > 2 })
            }
        }
    }

    @Test fun theSubmarineIsYellowOnBothPages() {
        for ((dark, yellow) in listOf(true to SUBMARINE_DARK, false to SUBMARINE_LIGHT)) {
            val fill = paths(serverLogo(SourceKind.OPENSUBSONIC, dark).root).single().fill
            assertEquals(androidx.compose.ui.graphics.SolidColor(yellow), fill)
            assertTrue("yellow: lots of red and green, little blue", yellow.red > 0.7f && yellow.green > 0.5f && yellow.blue < 0.2f)
        }
        assertNotEquals(SUBMARINE_DARK, SUBMARINE_LIGHT)
    }

    @Test fun embyAndJellyfinKeepTheirOwnColoursOnEitherPage() {
        assertEquals(serverLogo(SourceKind.EMBY, true), serverLogo(SourceKind.EMBY, false))
        assertEquals(serverLogo(SourceKind.JELLYFIN, true), serverLogo(SourceKind.JELLYFIN, false))
        assertEquals(2, paths(serverLogo(SourceKind.EMBY, true).root).size)
        assertEquals(2, paths(serverLogo(SourceKind.JELLYFIN, true).root).size)
    }
}
