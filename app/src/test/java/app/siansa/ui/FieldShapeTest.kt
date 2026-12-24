package app.siansa.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every box to type in has round corners from one place: [FieldShape.Line] for one line, [FieldShape.Block] for
 * several. None is left with Material's own nearly square corners.
 */
class FieldShapeTest {
    private val ui = listOf(File("src/main/java/app/siansa"), File("app/src/main/java/app/siansa")).first { it.isDirectory }

    /** Each call of a Material text field in the app's code, whole, with where it is. */
    private fun fields(): List<Pair<String, String>> = ui.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
        val code = file.readText()
        Regex("""(?<![A-Za-z.])(OutlinedTextField|TextField)\(""").findAll(code).map { hit ->
            var depth = 1
            var end = hit.range.last + 1
            while (depth > 0 && end < code.length) {
                when (code[end]) { '(' -> depth++; ')' -> depth-- }
                end++
            }
            "${file.name}:${code.substring(0, hit.range.first).count { it == '\n' } + 1}" to code.substring(hit.range.first, end)
        }
    }.toList()

    @Test fun oneLineIsRoundEndedAndSeveralLinesHaveACardsCorners() {
        assertEquals(Corner.Round, FieldShape.Line)
        assertEquals(RoundedCornerShape(Corner.Card), FieldShape.Block)
        assertEquals(FloatingShape, FieldShape.Line)
        assertEquals(FieldShape.Line, SearchShape)
    }

    @Test fun everyBoxToTypeInNamesItsShape() {
        val found = fields()
        assertTrue("found ${found.size}", found.size >= 30)
        val round = Regex("""shape = (FieldShape\.(Line|Block)|SearchShape|CircleShape)\b""")
        val square = found.filter { !round.containsMatchIn(it.second) }.map { it.first }
        assertEquals("boxes with Material's own corners", emptyList<String>(), square)
    }

    /** Round ends are for one line only: on a box of several lines they would cut into the words. */
    @Test fun severalLinesNeverHaveRoundEnds() {
        val wrong = fields().filter { (_, call) ->
            val oneLine = call.contains("singleLine = true")
            (call.contains("shape = FieldShape.Line") && !oneLine) || (call.contains("shape = FieldShape.Block") && oneLine)
        }.map { it.first }
        assertEquals(emptyList<String>(), wrong)
    }
}
