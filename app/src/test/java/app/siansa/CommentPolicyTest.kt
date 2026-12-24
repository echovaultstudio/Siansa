package app.siansa

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Comments say what the code does and why, in the code's own words: none says who asked for it and when. A reason
 * that needs a source points to an issue number.
 */
class CommentPolicyTest {
    private val dated = Regex("""(?i)\bthe\s+owner(?:'s\s+\w+)?,?\s+\(?\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)""")
    private val said = Regex("""(?i)\bthe\s+owner(?:'s\s+\w+)?\s*:""" + "|" + """(?i)\bthe\s+owner\s+(?:said|asked|wants|wanted)\b""")

    // A comment wraps: a line break and the next line's comment mark count as one space.
    private val wrap = Regex("""\s*\n\s*(?://+|\*)?\s*""")

    private fun names(text: String): Boolean = text.replace(wrap, " ").let { dated.containsMatchIn(it) || said.containsMatchIn(it) }

    private fun sources(): List<File> {
        val roots = listOf("src", "app/src").map(::File).firstOrNull { File(it, "main/java/app/siansa").isDirectory }
            ?: throw AssertionError("Sources not found from ${File(".").absolutePath}")
        val files = roots.walkTopDown().filter { it.extension == "kt" && it.name != "CommentPolicyTest.kt" }.toList()
        assertTrue("found the app's files", files.size > 200)
        return files
    }

    @Test fun noCommentNamesWhoAskedAndWhen() {
        val found = sources().filter { names(it.readText()) }.map { it.name }
        if (found.isNotEmpty()) fail("Say what the code does and why, not who asked for it and when, in: $found")
    }

    @Test fun theCheckReadsAcrossAWrappedLine() {
        assertTrue(names("/**\n * A row (the\n * owner, 3 Nov).\n */"))
        assertTrue(names("// A row (the\n    // owner, 3 Nov)"))
        assertTrue(names("// Tiles (the owner: keep them small)"))
        assertTrue(!names("// The owner of the mini player is the player started last."))
    }
}
