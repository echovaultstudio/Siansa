package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every colour taken from a picture is made in one place ([CoverPaint]), on the phone and the TV: no page reads a picture's
 * colours another way, or darkens, lightens or mixes one itself, which is how cards, pages and players came to be
 * differently strong. A new need is a new shade in CoverPaint.
 */
class CoverPaintPolicyTest {
    private val root = listOf("..", ".").map(::File).first { File(it, "tv/src/main/java/app/siansa").isDirectory }
    private val sources = listOf("app", "tv").flatMap { m -> File(root, "$m/src/main/java/app/siansa").walkTopDown().filter { it.extension == "kt" && it.name != "CoverPaint.kt" } }

    /** Files that mix colours which aren't a picture's, and why. */
    private val others = mapOf(
        "Theme.kt" to "the app's own theme and accent",
        "Glass.kt" to "the Play button's glass, in the accent",
        "PicturePaint.kt" to "the moods' own fixed colours",
        "DjBar.kt" to "the DJ bar's white track",
    )

    /** Files that look at a picture's pixels, and what for. */
    private val pixels = mapOf(
        "CoverTones.kt" to "hands them to CoverPaint, for every page",
        "CoverMatch.kt" to "whether two covers are the same picture",
        "TvBackdrop.kt" to "blurs the cover itself",
    )

    private val byHand = listOf(
        Regex("""lerp\([^)\n]*Color\.(Black|White)\b"""),
        Regex("""lerp\(\s*Color\.(Black|White)\b"""),
        Regex("""\bColor\.hsl\(|\bhslColor\("""),
        Regex("""androidx\.palette|com\.materialkolor"""),
    )

    private fun found(): Map<String, List<String>> = sources.associate { f -> f.name to f.readLines().filter { line -> !line.trimStart().startsWith("*") && !line.trimStart().startsWith("//") && byHand.any { it.containsMatchIn(line) } } }
        .filterValues { it.isNotEmpty() }

    @Test fun noScreenMixesAPicturesColourItself() {
        // Now playing's own backdrop is worked out, not painted.
        val left = found().filterKeys { it !in others }.mapValues { (_, lines) -> lines.filter { "0.85f * 0.55f" !in it } }.filterValues { it.isNotEmpty() }
        assertEquals("Take these from CoverPaint", emptyMap<String, List<String>>(), left)
    }

    @Test fun onlyOnePlaceReadsAPicturesColours() {
        val readers = sources.filter { Regex("""getPixels?\(|toPixelMap\(|readPixels\(""").containsMatchIn(it.readText()) }.map { it.name }.toSet()
        assertEquals("A page takes its colour from rememberCoverColor, rememberCoverTones or coverSeed", pixels.keys, readers)
    }

    @Test fun theListHasNothingTooMany() {
        assertTrue(others.keys.toString(), found().keys.containsAll(others.keys))
    }
}
