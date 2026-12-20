package app.siansa.ui

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Press and hold buzzes everywhere (`ui/Hold.kt`): what's tapped and held is [holdClickable], and a hold found another
 * way gives the buzz itself.
 */
class HoldPolicyTest {
    private fun sources(): List<File> {
        val root = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).firstOrNull { it.isDirectory }
            ?: throw AssertionError("UI sources not found from ${File(".").absolutePath}")
        val files = root.walkTopDown().filter { it.extension == "kt" && it.name != "Hold.kt" }.toList()
        assertTrue("found the UI files", files.size > 20)
        return files
    }

    @Test fun whatIsTappedAndHeldGoesThroughHoldClickable() {
        val raw = sources().filter { Regex("""\bcombinedClickable\(""").containsMatchIn(it.readText()) }.map { it.name }
        if (raw.isNotEmpty()) fail("Use holdClickable (ui/Hold.kt), which buzzes as the hold takes, not combinedClickable, in: $raw")
    }

    @Test fun aHoldFoundAnotherWayBuzzesToo() {
        val holds = Regex("""onLongPress\s*=|detectDragGesturesAfterLongPress\(""")
        val buzz = Regex("""performHapticFeedback\(|rememberHoldBuzz\(""")
        val silent = sources().filter { f -> f.readText().let { holds.containsMatchIn(it) && !buzz.containsMatchIn(it) } }.map { it.name }
        if (silent.isNotEmpty()) fail("A press and hold with no buzz (see ui/Hold.kt) in: $silent")
    }

    @Test fun theCheckFindsTheHolds() {
        assertTrue("holdClickable is used across the app", sources().count { it.readText().contains("holdClickable(") } >= 8)
    }
}
