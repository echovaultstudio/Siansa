package app.siansa.ui

import androidx.compose.ui.graphics.vector.PathNode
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

    /** Siansa Beats' S is as big as the servers' logos, in the middle of the same square. */
    @Test fun siansaBeatsSStandsInTheMiddle() {
        assertEquals(24f to 24f, BeatsS.viewportWidth to BeatsS.viewportHeight)
        val nodes = paths(BeatsS.root).single().pathData
        // Where its lines end: the S's own edges are among them.
        val xs = nodes.mapNotNull { (it as? PathNode.MoveTo)?.x ?: (it as? PathNode.LineTo)?.x ?: (it as? PathNode.HorizontalTo)?.x ?: (it as? PathNode.CurveTo)?.x3 }
        val ys = nodes.mapNotNull { (it as? PathNode.MoveTo)?.y ?: (it as? PathNode.LineTo)?.y ?: (it as? PathNode.CurveTo)?.y3 }
        assertEquals(12f, (xs.min() + xs.max()) / 2, 0.1f)
        assertEquals(12f, (ys.min() + ys.max()) / 2, 0.1f)
        assertTrue("as tall as a logo: ${ys.max() - ys.min()}", ys.max() - ys.min() in 18f..22f)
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
