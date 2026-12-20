package app.siansa.ui

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Boxes, tiles, pills and chips are filled from one place, so the Design lab's Surfaces (Glass or Solid) reaches every
 * page: a box is [glassBoxFill] with [glassBoxEdge] (or [glassBox]), a pill [glassPillFill], a chip [SiansaChip].
 */
class SurfacePolicyTest {
    private fun sources(): List<File> {
        val root = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).firstOrNull { it.isDirectory }
            ?: throw AssertionError("UI sources not found from ${File(".").absolutePath}")
        // The pieces themselves, and the theme page's small picture of the theme's own boxes.
        val files = root.walkTopDown().filter { it.extension == "kt" && it.name !in setOf("Glass.kt", "GlassPieces.kt", "ThemesScreen.kt") }.toList()
        assertTrue("found the UI files", files.size > 20)
        return files
    }

    private fun lines(find: Regex): List<String> = sources().flatMap { f ->
        f.readLines().mapIndexedNotNull { i, line -> if (find.containsMatchIn(line)) "${f.name}:${i + 1}" else null }
    }

    @Test fun aChipIsSiansaChip() {
        val raw = lines(Regex("""(?<![\w.])FilterChip\("""))
        if (raw.isNotEmpty()) fail("Use SiansaChip (GlassPieces.kt), which follows the Design lab's Surfaces, not FilterChip, at: $raw")
    }

    @Test fun aCardIsFilledFromTheSharedPiece() {
        // A card-cornered box, or a Surface, given one of the theme's box colours by hand.
        val raw = lines(Regex("""Corner\.Card\)\)\.background\(MaterialTheme\.colorScheme\.surfaceContainer|Surface\((color = MaterialTheme\.colorScheme\.surfaceContainer|shape = [^,]+, color = MaterialTheme\.colorScheme\.surfaceContainer)"""))
        if (raw.isNotEmpty()) fail("Fill a box with glassBoxFill and glassBoxEdge (or Modifier.glassBox), so Surfaces reaches it, at: $raw")
    }

    @Test fun theSharedPiecesAreUsedAcrossTheApp() {
        val all = sources().joinToString("\n") { it.readText() }
        assertTrue(Regex("""glassBox(Fill|\()""").findAll(all).count() >= 15)
        assertTrue(Regex("""SiansaChip\(""").findAll(all).count() >= 20)
    }
}
