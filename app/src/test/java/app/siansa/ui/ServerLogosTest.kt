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

    /** Siansa Beats' logo is its own icon: the black disc, the half circles and its name, the S in amber. */
    @Test fun siansaBeatsHasItsOwnIcon() {
        val xml = listOf("src/main/res/drawable/beats_icon.xml", "app/src/main/res/drawable/beats_icon.xml").map { java.io.File(it) }.first { it.isFile }.readText()
        assertTrue("a disc as wide as the picture", "M0,256a256,256 0 1,0 512,0" in xml)
        assertEquals("four half circles, and the eleven letters of its name", 16, Regex("<path ").findAll(xml).count())
        assertTrue("the S in amber", "#FFFFC56E" in xml)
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
