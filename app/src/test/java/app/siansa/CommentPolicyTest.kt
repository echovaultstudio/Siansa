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
    private fun sources(): List<File> {
        val roots = listOf("src", "app/src").map(::File).firstOrNull { File(it, "main/java/app/siansa").isDirectory }
            ?: throw AssertionError("Sources not found from ${File(".").absolutePath}")
        val files = roots.walkTopDown().filter { it.extension == "kt" && it.name != "CommentPolicyTest.kt" }.toList()
        assertTrue("found the app's files", files.size > 200)
        return files
    }

    @Test fun noCommentNamesWhoAskedAndWhen() {
        val dated = Regex("""(?i)\bthe\s+owner(?:'s\s+\w+)?,?\s+\(?\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)""")
        val said = Regex("""(?i)\bthe\s+owner(?:'s\s+\w+)?\s*:\s*"""" + "|" + """(?i)\bthe\s+owner\s+(?:said|asked|wants|wanted)\b""")
        val found = sources().filter { f -> f.readText().let { dated.containsMatchIn(it) || said.containsMatchIn(it) } }.map { it.name }
        if (found.isNotEmpty()) fail("Say what the code does and why, not who asked for it and when, in: $found")
    }
}
