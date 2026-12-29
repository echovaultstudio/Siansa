package app.siansa.ui

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * The design set's sizes (issue #1726, step 4): corners come from [Corner], icon sizes from [IconSize] and text from
 * [TextStyles] (all in `ui/DesignSet.kt`), on the phone and the TV alike, never raw numbers. A line marked
 * `// shape: exact`, `// icon: exact` or `// text: exact` is drawing that must be exact (a speech-bubble shape, a big
 * glyph used as a picture, a giant letter behind a card) and is let through.
 */
class DesignSetPolicyTest {
    private fun sources(): List<File> {
        val phone = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).firstOrNull { it.isDirectory }
            ?: throw AssertionError("UI sources not found from ${File(".").absolutePath}")
        val tv = listOf(File("../tv/src/main/java"), File("tv/src/main/java")).firstOrNull { it.isDirectory }
        val files = (listOfNotNull(phone, tv)).flatMap { root -> root.walkTopDown().filter { it.extension == "kt" }.toList() }
            .filter { it.name != "DesignSet.kt" && it.name != "Spacing.kt" }
        assertTrue("found the UI files", files.size > 20)
        assertTrue("found the TV's UI files", tv != null)
        return files
    }

    private fun check(what: String, help: String, find: (String) -> List<DesignSetPolicy.Violation>, phoneOnly: Boolean = false) {
        val files = sources().filter { !phoneOnly || it.path.replace('\\', '/').contains("app/siansa/ui") }
        val problems = files.flatMap { f -> find(f.readText()).map { "${f.name}:${it.line}: ${it.text}" } }
        if (problems.isNotEmpty()) fail("$help ${problems.size} $what found:\n" + problems.joinToString("\n"))
    }

    @Test fun cornersComeFromTheSet() = check(
        "corners",
        "Use Corner.Piece/Card/Sheet or Corner.Round (ui/DesignSet.kt) for corners, or mark exact drawing with // shape: exact.",
        DesignSetPolicy::corners,
    )

    @Test fun iconSizesComeFromTheSet() = check(
        "icon sizes",
        "Use IconSize.Small/Normal/Big (ui/DesignSet.kt) for icons and keep icon buttons at least IconSize.TapArea, " +
            "or mark a glyph used as a picture with // icon: exact.",
        DesignSetPolicy::icons,
    )

    @Test fun textComesFromTheSet() = check(
        "text sizes",
        "Use TextStyles.Display/Headline/Title/Heading/Body/Detail/Small (ui/DesignSet.kt) instead of " +
            "MaterialTheme.typography or a raw .sp size, or mark exact drawing with // text: exact.",
        DesignSetPolicy::text,
    )

    /** Every toggle and pill selector moves the design set's way (Motion.kt): none drawn by Material on its own. */
    @Test fun controlsMoveTheSetsWay() = check(
        "controls",
        "Use SiansaSwitch for a toggle, and PickBar or MoodSegment (or rememberPillGlide with drawPill) for a pill selector " +
            "(ui/Motion.kt), so they move as the design set says (docs/design-set.md, Motion).",
        DesignSetPolicy::controls,
        phoneOnly = true,
    )

    @Test fun theCheckerFindsOtherControls() {
        val code = """
            SiansaSwitch(checked = on, onCheckedChange = null)
            Switch(checked = on, onCheckedChange = null)
            androidx.compose.material3.Switch(checked = on, onCheckedChange = {})
            SingleChoiceSegmentedButtonRow { }
            SegmentedButton(selected = true, onClick = {}, shape = s) { }
            // A Switch( in a comment is fine.
        """.trimIndent()
        assertTrue(DesignSetPolicy.controls(code).map { it.line } == listOf(2, 3, 4, 5))
    }

    @Test fun theSetHasItsSizes() {
        // Piece and Card are the look's, read where something is drawn (CornersTest): 8 and 16 as the look comes.
        assertTrue(app.siansa.data.GlassLook.Default.pieceCornerDp == 8f && app.siansa.data.GlassLook.Default.cardCornerDp == 16f && Corner.Sheet.value == 24f)
        assertTrue(IconSize.Small.value == 16f && IconSize.Normal.value == 24f && IconSize.Big.value == 32f && IconSize.TapArea.value == 48f)
    }

    @Test fun theCheckerFindsRawCorners() {
        val code = """
            RoundedCornerShape(12.dp)
            RoundedCornerShape(Corner.Card)
            RoundedCornerShape(50)
            RoundedCornerShape(Space.Small)
            RoundedCornerShape(topStart = Corner.Piece, bottomEnd = 0.dp)
            private val BOX_CORNER = 10.dp
            RoundedCornerShape(topStartPercent = 50, bottomEndPercent = 8) // shape: exact
            RoundedCornerShape(topStart = if (row == 0) Corner.Piece else 0.dp)
            private val BIG_CORNER = Corner.Sheet
            RoundedCornerShape( // shape: exact
                topStart = 3.dp,
            )
            RoundedCornerShape(
                topStart = 3.dp,
            )
        """.trimIndent()
        val found = DesignSetPolicy.corners(code).map { it.line }
        assertTrue("found: $found", found == listOf(1, 3, 4, 6, 14))
    }

    @Test fun theCheckerFindsRawIconSizes() {
        val code = """
            Icon(Icons.Rounded.Add, null, Modifier.size(20.dp))
            Icon(Icons.Rounded.Add, null, Modifier.size(IconSize.Normal))
            Icon(Icons.Rounded.Add, null, Modifier.size(if (big) 44.dp else IconSize.Normal))
            Icon(Icons.Rounded.Add, null, Modifier.size(MARK))
            Icon(Icons.Rounded.Add, null, Modifier.size(SIGN))
            IconButton(onClick = {}, modifier = Modifier.size(36.dp)) {}
            IconButton(onClick = {}, modifier = Modifier.size(56.dp)) {}
            Icon(Icons.Rounded.Add, null, Modifier.size(72.dp)) // icon: exact
            private val MARK = 18.dp
            private val SIGN = IconSize.Big
            Icon( // icon: exact
                Icons.Rounded.Add, null, Modifier.size(20.dp),
            )
            IconButton( // icon: exact
                onClick = {}, modifier = Modifier.size(36.dp),
            ) {}
            IconButton(
                onClick = {}, modifier = Modifier.size(36.dp),
            ) {}
            Icon(
                Icons.Rounded.Add, null, Modifier.size(20.dp),
            )
        """.trimIndent()
        val found = DesignSetPolicy.icons(code).map { it.line }
        assertTrue("found: $found", found == listOf(1, 3, 6, 9, 18, 21))
    }

    @Test fun theCheckerFindsRawText() {
        val code = """
            Text("a", style = MaterialTheme.typography.bodySmall)
            Text("a", style = TextStyles.Small)
            Text("a", fontSize = 11.sp)
            Text("a", style = TextStyles.Body.copy(letterSpacing = 2.sp, lineHeight = 20.sp))
            Text("a", fontSize = 30.sp) // text: exact
            MaterialTheme(typography = MaterialTheme.typography) {}
            Text("a", fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp))
            Text("a", style = TextStyles.Small.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(1.5f, androidx.compose.ui.unit.TextUnitType.Sp)))
        """.trimIndent()
        val found = DesignSetPolicy.text(code).map { it.line }
        assertTrue("found: $found", found == listOf(1, 3, 7))
    }
}

/** Finds sizes outside the design set (see [DesignSetPolicyTest]). */
object DesignSetPolicy {
    data class Violation(val line: Int, val text: String)

    private val dp = Regex("""(?<![A-Za-z0-9_.])(\d+(?:\.\d+)?)\.dp\b""")
    /** A raw text size: `11.sp`, or `TextUnit(11f, TextUnitType.Sp)` written out. */
    private val sp = Regex("""(?<![A-Za-z0-9_.])\d+(?:\.\d+)?\.sp\b|(?:[\w.]*\.)?TextUnit\(\s*-?\d+(?:\.\d+)?f?\s*,\s*[\w.]*TextUnitType\.Sp\s*\)""")

    /** Each call to [name] in [source]: where its arguments start, and the arguments. */
    private fun calls(source: String, name: String): List<Pair<Int, String>> =
        Regex("""(?<![A-Za-z0-9_.])$name\(""").findAll(source).map { m ->
            val start = m.range.last + 1
            start to source.substring(start, closing(source, start))
        }.toList()

    /** Where the call whose arguments start at [args] begins: the line its name is on. */
    private fun callStart(source: String, args: Int) = source.lastIndexOf('\n', args - 1) + 1

    /** The calls to size( or requiredSize( in [args]: where each one's arguments start, and the arguments. */
    private fun sizes(args: String): List<Pair<Int, String>> =
        Regex("""(?<![A-Za-z0-9_])(size|requiredSize)\(""").findAll(args).map { m ->
            val start = m.range.last + 1
            start to args.substring(start, closing(args, start))
        }.toList()

    /** Where the bracket opened just before [start] closes (its own index, not past it). */
    private fun closing(text: String, start: Int): Int {
        var depth = 1
        var i = start
        while (i < text.length && depth > 0) {
            when (text[i]) { '(' -> depth++; ')' -> depth-- }
            i++
        }
        return (i - 1).coerceAtLeast(start)
    }

    private class Found(source: String, private val mark: String) {
        val lines = source.lines()
        private val starts = IntArray(lines.size).also { var at = 0; lines.forEachIndexed { i, l -> it[i] = at; at += l.length + 1 } }
        val out = LinkedHashMap<Int, Violation>()
        private fun lineOf(offset: Int) = starts.indexOfLast { it <= offset } + 1

        /** A size at [offset], in a call that starts at [call]: the mark may be on either line. */
        fun add(offset: Int, call: Int = offset) {
            val line = lineOf(offset)
            val text = lines[line - 1]
            if (mark !in text && mark !in lines[lineOf(call) - 1]) out.putIfAbsent(line, Violation(line, text.trim()))
        }
        fun result() = out.values.sortedBy { it.line }
    }

    fun corners(source: String): List<Violation> {
        val found = Found(source, "shape: exact")
        for ((at, args) in calls(source, "RoundedCornerShape")) {
            val call = callStart(source, at)
            dp.findAll(args).filter { it.groupValues[1].toDouble() != 0.0 }.forEach { found.add(at + it.range.first, call) }
            Regex("""Space\.|^\s*\d+\s*$|[pP]ercent\s*=\s*\d+""").findAll(args).forEach { found.add(at + it.range.first, call) }
        }
        Regex("""val\s+[A-Z_]*CORNER[A-Z_]*\s*(?::\s*Dp)?\s*=\s*([^\n]*)""").findAll(source).forEach { m ->
            if (dp.findAll(m.groupValues[1]).any { it.groupValues[1].toDouble() != 0.0 }) found.add(m.range.first)
        }
        return found.result()
    }

    fun icons(source: String): List<Violation> {
        val found = Found(source, "icon: exact")
        for ((at, args) in calls(source, "Icon")) {
            val call = callStart(source, at)
            for ((sizeAt, size) in sizes(args)) {
                if (dp.containsMatchIn(size)) found.add(at + sizeAt, call)
                // A named size is checked where it's written.
                Regex("""\b[A-Z][A-Z0-9_]+\b""").findAll(size).forEach { name ->
                    val written = Regex("""val\s+${name.value}\b[^=\n]*=\s*([^\n]*)""").find(source)
                    if (written != null && dp.containsMatchIn(written.groupValues[1])) found.add(written.range.first)
                }
            }
        }
        for ((at, args) in calls(source, "IconButton")) {
            val call = callStart(source, at)
            for ((sizeAt, size) in sizes(args)) {
                if (dp.findAll(size).any { it.groupValues[1].toDouble() < IconSize.TapArea.value }) found.add(at + sizeAt, call)
            }
        }
        return found.result()
    }

    /** A Material switch or segmented button, which don't move the design set's way (Motion.kt). */
    fun controls(source: String): List<Violation> {
        val found = Found(source, "motion: exact")
        Regex("""(?<![A-Za-z0-9_])(?:androidx\.compose\.material3\.)?(Switch|SegmentedButton|SingleChoiceSegmentedButtonRow|MultiChoiceSegmentedButtonRow)\s*[({]""")
            .findAll(source)
            .filter { m -> !source.substring(source.lastIndexOf('\n', m.range.first) + 1, m.range.first).contains("//") }
            .forEach { found.add(it.range.first) }
        return found.result()
    }

    fun text(source: String): List<Violation> {
        val found = Found(source, "text: exact")
        Regex("""\.typography\.[a-z]""").findAll(source).forEach { found.add(it.range.first) }
        sp.findAll(source).forEach { m ->
            // Letter spacing and line height aren't sizes.
            val before = source.substring((m.range.first - 40).coerceAtLeast(0), m.range.first)
            if (!Regex("""(letterSpacing|lineHeight)\s*=\s*[^,]*$""").containsMatchIn(before)) found.add(m.range.first)
        }
        return found.result()
    }
}
