package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * The motion kit (`ui/Motion.kt`, docs/motion.md): every animation on the phone and the TV takes its length, curve or
 * spring from [Motion], and every buzz is one of [Buzz]'s three. None brings its own. A line that must be exact says
 * `// motion: exact` and why.
 */
class MotionPolicyTest {
    private fun sources(): List<File> {
        val phone = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).firstOrNull { it.isDirectory }
            ?: throw AssertionError("UI sources not found from ${File(".").absolutePath}")
        val tv = listOf(File("../tv/src/main/java"), File("tv/src/main/java")).firstOrNull { it.isDirectory }
        assertTrue("found the TV's UI files", tv != null)
        val files = listOfNotNull(phone, tv).flatMap { root -> root.walkTopDown().filter { it.extension == "kt" && it.name != "Motion.kt" }.toList() }
        assertTrue("found the UI files", files.size > 100)
        return files
    }

    private fun check(help: String, find: (String) -> List<MotionPolicy.Found>) {
        val problems = sources().flatMap { f -> find(f.readText()).map { "${f.name}:${it.line}: ${it.text}" } }
        if (problems.isNotEmpty()) fail("$help ${problems.size} found:\n" + problems.joinToString("\n"))
    }

    @Test fun noAnimationBringsItsOwnLengthCurveOrSpring() = check(
        "Take the length, curve or spring from Motion (ui/Motion.kt: fast, medium, slow, enter, exit, drag, sheet, snappy, gentle…), " +
            "or add what is missing to the kit, which needs a review (docs/motion.md).",
        MotionPolicy::ownSpecs,
    )

    @Test fun everyAnimationNamesTheKit() = check(
        "Give the animation one of Motion's specs: left out, it moves at Compose's own pace, unlike the rest of the app.",
        MotionPolicy::unnamed,
    )

    @Test fun everyBuzzIsTheKits() = check(
        "Use rememberBuzz() and its tick, hold or confirm (ui/Motion.kt), or holdClickable for a hold.",
        MotionPolicy::ownBuzz,
    )

    @Test fun theCheckerFindsThem() {
        val code = """
            val a by animateFloatAsState(if (on) 1f else 0f, tween(140), label = "a")
            val b by animateFloatAsState(if (on) 1f else 0f, label = "b")
            val c by animateFloatAsState(if (on) 1f else 0f, Motion.fast(), label = "c")
            val d by animateColorAsState(
                target,
                label = "d",
            )
            offset.animateTo(0f, spring(stiffness = Spring.StiffnessLow))
            offset.animateTo(0f)
            offset.animateTo(0f, Motion.drag())
            AnimatedVisibility(open) { }
            AnimatedVisibility(open, enter = Motion.expandIn(), exit = Motion.expandOut()) { }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            row.animateItem(fadeInSpec = null) // motion: exact (follows the finger)
            // tween(100) in a comment is fine.
            val e = FastOutSlowInEasing.transform(t)
            row.animateItem(fadeInSpec = null, placementSpec = null)
            fun lift() = offset.animateTo(1f)
            internal suspend fun Animatable<Float, *>.animateTo(target: Float) {}
            vibrator.vibrate(VibrationEffect.createOneShot(30, 255))
            QueueHaptics.vibrate(context, QueueHaptics.Kind.START)
            val f by transition.animateColor(label = "f") { Color.Red }
        """.trimIndent()
        assertEquals(listOf(1, 8, 16), MotionPolicy.ownSpecs(code).map { it.line })
        assertEquals(listOf(1, 2, 4, 8, 9, 11, 17, 18, 22), MotionPolicy.unnamed(code).map { it.line })
        assertEquals(listOf(13, 20), MotionPolicy.ownBuzz(code).map { it.line })
    }

    @Test fun theKitHasItsThreeLengths() {
        assertEquals(listOf(150, 300, 500), listOf(Motion.FAST, Motion.MEDIUM, Motion.SLOW))
        // No bounce in what follows a finger (none at all when it goes back to its place); the bouncy ones are named.
        assertEquals(1f, Motion.drag<Float>().dampingRatio)
        listOf(Motion.sheet<Float>(), Motion.snappy()).forEach { assertTrue(it.dampingRatio >= 0.9f) }
        assertTrue(Motion.bounce<Float>().dampingRatio < 0.6f)
    }
}

internal object MotionPolicy {
    data class Found(val line: Int, val text: String)

    private const val EXACT = "motion: exact"

    private fun lines(source: String) = source.split('\n')

    private fun code(line: String): String = line.substringBefore("//")

    private fun skipped(line: String) = line.contains(EXACT) || line.trimStart().let { it.startsWith("import ") || it.startsWith("*") || it.startsWith("/*") || it.startsWith("//") }

    private val own = Regex("""(?<![A-Za-z0-9_.])(?:androidx\.compose\.animation\.core\.)?(tween|spring|keyframes|infiniteRepeatable|repeatable|snap|CubicBezierEasing|TweenSpec|SpringSpec)\s*[<({]|\b(FastOutSlowInEasing|LinearOutSlowInEasing|FastOutLinearInEasing|LinearEasing|EaseIn\w*|EaseOut\w*)\b""")

    /** A length, a curve or a spring written where it is used. */
    fun ownSpecs(source: String): List<Found> =
        lines(source).mapIndexedNotNull { i, l -> if (!skipped(l) && own.containsMatchIn(code(l))) Found(i + 1, l.trim()) else null }

    private val calls = Regex("""(?<![A-Za-z0-9_])(animate(?:Float|Dp|Color|Int|IntOffset|Offset|Size|Value)AsState|animateTo|animateFloat|animateColor|animateValue|animateRect|animateDecay|Crossfade|AnimatedVisibility|AnimatedContent|animateContentSize|animateItem|animateScrollTo|animateScrollBy)\s*\(""")

    /** An animation whose call names nothing of the kit's, so it runs at Compose's own pace. */
    fun unnamed(source: String): List<Found> {
        val starts = lines(source).runningFold(0) { at, l -> at + l.length + 1 }
        return calls.findAll(source).mapNotNull { m ->
            val line = starts.indexOfLast { it <= m.range.first }
            val text = lines(source)[line]
            val before = text.substringBefore(m.value)
            // A declaration of one (`fun …animateTo(`) is no call; a call on a one-line function body is.
            if (skipped(text) || before.contains("//") || Regex("""\bfun\s+[^=(]*$""").containsMatchIn(before)) return@mapNotNull null
            val args = source.substring(m.range.last + 1, closing(source, m.range.last))
            if (args.contains("Motion.")) null else Found(line + 1, text.trim())
        }.toList()
    }

    private val buzz = Regex("""performHapticFeedback\(|\.vibrate\(\s*VibrationEffect|VibrationEffect\.create""")

    /** A buzz asked of the phone directly, through Compose or through Android's vibrator. */
    fun ownBuzz(source: String): List<Found> =
        lines(source).mapIndexedNotNull { i, l -> if (!skipped(l) && buzz.containsMatchIn(code(l))) Found(i + 1, l.trim()) else null }

    /** Where the bracket opened at [open] closes. */
    private fun closing(text: String, open: Int): Int {
        var depth = 0
        for (i in open until text.length) {
            when (text[i]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return i
            }
        }
        return text.length
    }
}
