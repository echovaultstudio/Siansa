package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * The controls kit (docs/controls.md): each job has one control, and each control is one piece.
 *
 * - A word on a small rounded button is the pill ([SiansaPill], [SiansaChip]): never one of Material's chips.
 * - On or off is the switch ([SiansaSwitch], on a row of its own through SwitchRow and its kin): never Material's.
 * - Pick one of a few is the choice bar ([PickBar], [GlassPickBar], [MoodSegment]); of many, a list with [PickMark]:
 *   never Material's radio button or segmented button.
 * - Pick many in a list is the checkbox, and only there.
 *
 * Every toggle, choice bar, checkbox and pick list in the app is counted in the lists below, and so is every row
 * given a control's role by hand (`Role.Switch`, `Role.RadioButton`, `Role.Checkbox`). A new one fails this test
 * until it is added here, and this file has an owner (`.github/CODEOWNERS`), so a control is never added
 * without a review.
 */
class ControlsPolicyTest {
    private fun sources(): List<File> {
        val root = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).firstOrNull { it.isDirectory }
            ?: throw AssertionError("UI sources not found from ${File(".").absolutePath}")
        val files = root.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("found the UI files", files.size > 100)
        return files
    }

    @Test fun noControlIsMaterialsOwn() {
        val problems = sources().flatMap { f -> ControlsPolicy.materialsOwn(f.readText()).map { "${f.name}:${it.first}: ${it.second}" } }
        if (problems.isNotEmpty()) {
            fail(
                "Use the kit's piece (docs/controls.md): SiansaPill or SiansaChip for a pill, SiansaSwitch for on or off, PickBar or a " +
                    "list with PickMark to pick one. ${problems.size} found:\n" + problems.joinToString("\n"),
            )
        }
    }

    @Test fun pillsAreBuiltInOnePlace() {
        // The pill's fill and edge are for the pill itself and the few round glass buttons that share its look.
        val allowed = setOf("Glass.kt", "GlassPieces.kt", "HomeMenu.kt", "HomeSources.kt", "LibraryEntries.kt", "ArtistDiscovery.kt")
        val others = sources().filter { it.name !in allowed && Regex("""glassPill(Fill|Edge)\(""").containsMatchIn(it.readText()) }.map { it.name }
        if (others.isNotEmpty()) fail("A pill is SiansaPill or SiansaChip (ui/GlassPieces.kt), not built by hand, in: $others")
    }

    @Test fun everyChoiceBarIsAPill() {
        val bars = sources().filter { it.name != "Motion.kt" }.flatMap { f -> ControlsPolicy.choiceBarShapes(f.readText()).map { f.name to it } }
        assertEquals("The choice bars found: PickBar, GlassPickBar and MoodSegment", 3, bars.size)
        val others = bars.filterNot { (_, shapes) -> ControlsPolicy.ROUND.containsAll(shapes) }
        if (others.isNotEmpty()) fail("A choice bar is always fully round (docs/controls.md), not: $others")
    }

    private val toggles = mapOf(
        "BackupScreen.kt" to 1,
        "BeatsMixSettingsScreen.kt" to 2,
        // Whether a notice says how many.
        "CardEditor.kt" to 1,
        // Every row's cog and a card's own page: the title and the descriptions.
        "CardLookLines.kt" to 2,
        "CardScreens.kt" to 1,
        "CastSheet.kt" to 1,
        "ConnectionsHub.kt" to 3,
        "CrossfadeScreen.kt" to 4,
        // Whether downloaded songs' lyrics are saved with them.
        "DatabaseScreen.kt" to 1,
        "DesignLabScreen.kt" to 1,
        "DiscoveryScreen.kt" to 8,
        "DownloadsScreens.kt" to 3,
        "EqualiserScreen.kt" to 1,
        "HomeSources.kt" to 2,
        // Debug logs, whether to use a forum account, and that the problem was repeated.
        // The last one: whether a cleaned copy of a bug's log goes to the error tracker, asked with each report.
        "ProblemReportScreen.kt" to 4,
        "RowSettingsParts.kt" to 1,
        // Every row's cog: whether it's on Home, and its pictures in black and white.
        "RowSheet.kt" to 2,
        "ScrobblingScreen.kt" to 5,
        // Help: whether crashes are sent, debug logs and full requests; and the hub's own.
        "SettingsHub.kt" to 5,
        "SettingsPages.kt" to 2,
        "SituationPanel.kt" to 1,
        "SleepTimerSheet.kt" to 1,
        "StyleScreens.kt" to 12,
        "ThemesScreen.kt" to 2,
        "TimeMachineScreen.kt" to 1,
        "TvSetupSheet.kt" to 2,
        "VibesScreens.kt" to 7,
    )

    @Test fun everyToggleIsOnTheList() = listed("toggle", ControlsPolicy.TOGGLES, toggles)

    private val choiceBars = mapOf(
        "ArtistDiscovery.kt" to 1,
        "BackupScreen.kt" to 2,
        "BeatsMixSettingsScreen.kt" to 1,
        "ConnectionsHub.kt" to 1,
        "CrossfadeScreen.kt" to 6,
        // The last one: an album's, playlist's, mix's and radio's background, its cover's one colour or all of them (Aura).
        "DesignLabScreen.kt" to 9,
        "DownloadsScreens.kt" to 2,
        "EqualiserScreen.kt" to 1,
        "MoodShaper.kt" to 2,
        // The Portal: whose Your Sound it is (with other users shown), and the stretch of listening it's made of (once more
        // in the sample the screenshot tests draw).
        "PortalScreen.kt" to 3,
        // Report or suggest: a bug, a feature request or feedback.
        "ProblemReportScreen.kt" to 1,
        "ProfilePicture.kt" to 1,
        "RowSettingsParts.kt" to 1,
        "ScrobblingScreen.kt" to 1,
        "SettingsHub.kt" to 8,
        "SettingsKit.kt" to 1,
        "SettingsPages.kt" to 1,
        "StyleScreens.kt" to 4,
        "ThemesScreen.kt" to 2,
        "VibesScreens.kt" to 1,
    )

    @Test fun everyChoiceBarIsOnTheList() = listed("choice bar", ControlsPolicy.CHOICE_BARS, choiceBars)

    private val checkboxes = mapOf(
        "DownloadsScreens.kt" to 3,
        // The mark on each row while songs are ticked, in every song list.
        "SongTicks.kt" to 1,
        "SyncScreen.kt" to 1,
    )

    @Test fun everyCheckboxIsOnTheList() = listed("checkbox", ControlsPolicy.CHECKBOXES, checkboxes)

    private val pickMarks = mapOf(
        "CardScreens.kt" to 1,
        "CastSheet.kt" to 1,
        "PlaylistEditing.kt" to 1,
        "ReleaseTypeFilter.kt" to 1,
        "SettingsKit.kt" to 1,
    )

    @Test fun everyPickListIsOnTheList() = listed("pick list", ControlsPolicy.PICK_MARKS, pickMarks)

    /** Rows given a control's role by hand (a whole row that switches, a cell of a choice bar): counted the same way. */
    private val roles = mapOf(
        "ArtistDiscovery.kt" to 1,
        "CardScreens.kt" to 1,
        "CastSheet.kt" to 1,
        "GlassPieces.kt" to 4,
        // The swatches of a colour, in Arrange Home and in every cog.
        "HomeColour.kt" to 1,
        "HomeSources.kt" to 2,
        // The card types' examples to swipe through, one of them the row's: in place of the cards three across they were.
        "LookStrip.kt" to 1,
        "Motion.kt" to 1,
        "NoticeColours.kt" to 2,
        "PlaylistEditing.kt" to 1,
        "ProblemReportScreen.kt" to 1,
        "ReleaseTypeFilter.kt" to 1,
        "RowSettingsParts.kt" to 2,
        "SettingsKit.kt" to 2,
        "SettingsPages.kt" to 1,
        // A song's row while songs are ticked.
        "SongRows.kt" to 1,
        "ThemesScreen.kt" to 3,
        "TvSetupSheet.kt" to 2,
        "VibesScreens.kt" to 2,
        "YourColour.kt" to 1,
    )

    @Test fun everyRowWithAControlsRoleIsOnTheList() = listed("row with a control's role", ControlsPolicy.ROLES, roles, ControlsPolicy::countRoles)

    /** Each file has as many of a control as the list says: a new one is added to the list, with a review. */
    private fun listed(what: String, names: String, list: Map<String, Int>, count: (String, String) -> Int = ControlsPolicy::count) {
        val found = sources().associate { it.name to count(it.readText(), names) }.filterValues { it > 0 }
        val differs = (found.keys + list.keys).sorted().filter { found[it] != list[it] }.map { "$it: ${found[it] ?: 0} in the code, ${list[it] ?: 0} on the list" }
        if (differs.isNotEmpty()) {
            fail(
                "A $what was added or taken away. Controls are added with a review: follow docs/controls.md, then bring the list in " +
                    "ControlsPolicyTest up to date.\n" + differs.joinToString("\n"),
            )
        }
    }

    @Test fun theCheckerReadsABarsShape() {
        fun shapes(look: String) =
            ControlsPolicy.choiceBarShapes("val glide = rememberPillGlide(0)\nRow(\n    modifier.fillMaxWidth()$look.drawPill(glide, 3, gap, fill),\n) {}").single()
        assertEquals(listOf("Corner.Round"), shapes(".clip(Corner.Round)"))
        assertEquals(listOf("RoundedCornerShape(8.dp)"), shapes(".clip(RoundedCornerShape(8.dp))"))
        // Its outline too, whose shape comes last: a round bar with a square line round it is no pill.
        assertEquals(listOf("Corner.Round", "shape"), shapes(".clip(Corner.Round).border(1.dp, ink.copy(alpha = 0.5f), shape)"))
        assertEquals(listOf("Corner.Round", "CircleShape"), shapes(".clip(Corner.Round).border(BorderStroke(1.dp, ink.copy(alpha = 0.5f)), CircleShape)"))
        assertEquals(listOf("none"), shapes(""))
    }

    @Test fun theCheckerFindsThem() {
        val code = """
            RadioButton(selected = on, onClick = null)
            androidx.compose.material3.FilterChip(selected = on, onClick = {}, label = {})
            AssistChip(onClick = {}, label = {})
            BigRadioButton(colour, enabled = true) {}
            SiansaChip(selected = on, onClick = {}, label = {})
            // A RadioButton( in a comment is fine.
            .selectable(on, role = Role.RadioButton) {}
            SwitchRow("Shuffle", on) {}
            fun SwitchRow(label: String, checked: Boolean) {}
            Switch(checked = on, onCheckedChange = null)
            SingleChoiceSegmentedButtonRow { }
            SiansaSwitch(checked = on, onCheckedChange = null)
        """.trimIndent()
        assertEquals(listOf(1, 2, 3, 10, 11), ControlsPolicy.materialsOwn(code).map { it.first })
        assertEquals(2, ControlsPolicy.count(code, ControlsPolicy.TOGGLES))
        assertEquals(1, ControlsPolicy.countRoles(code, ControlsPolicy.ROLES))
        // Words in a string or a block comment are not code.
        assertEquals(0, ControlsPolicy.countRoles("val s = \"Role.Switch\"\n/* a Role.Checkbox here\n   and Role.Switch */", ControlsPolicy.ROLES))
    }
}

internal object ControlsPolicy {
    const val TOGGLES = "SiansaSwitch|SwitchRow|SwitchLine|StyleSwitchRow|BeatsUseSwitch"
    const val CHOICE_BARS = "PickBar|GlassPickBar|MoodSegment|PickOne"
    const val CHECKBOXES = "Checkbox"
    const val PICK_MARKS = "PickMark"
    const val ROLES = "RadioButton|Switch|Checkbox"

    /** The fully round shapes. */
    val ROUND = setOf("Corner.Round", "CircleShape")

    /** For each choice bar in [source], the shapes it is cut to and outlined with, between its glide and its pill; "none" when it isn't cut. */
    fun choiceBarShapes(source: String): List<List<String>> =
        Regex("""rememberPillGlide\([\s\S]*?\.drawPill\(""").findAll(codeOnly(source)).map { bar ->
            listOf(lastArgument(bar.value, ".clip(") ?: "none") + listOfNotNull(lastArgument(bar.value, ".border("))
        }.toList()

    /** The last argument of the first [call] in [code], whatever brackets are inside it; null without one. */
    private fun lastArgument(code: String, call: String): String? {
        val start = code.indexOf(call).takeIf { it >= 0 }?.plus(call.length) ?: return null
        var depth = 0
        var from = start
        for (i in start until code.length) {
            when (code[i]) {
                '(' -> depth++
                ')' -> if (depth-- == 0) return code.substring(from, i).trim()
                ',' -> if (depth == 0) from = i + 1
            }
        }
        return null
    }

    /** How many times [source] gives something one of [roles] by hand. */
    fun countRoles(source: String, roles: String): Int {
        val role = Regex("""\bRole\.($roles)\b""")
        return codeOnly(source).split('\n').sumOf { l -> code(l)?.let { role.findAll(it).count() } ?: 0 }
    }

    private fun code(line: String): String? {
        val t = line.trimStart()
        if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*") || t.startsWith("import ")) return null
        return line.substringBefore("//")
    }

    /** [source] with its comments and the words inside its strings taken out, so only code is counted. */
    private fun codeOnly(source: String): String =
        source.replace(Regex("""/\*[\s\S]*?\*/""")) { m -> m.value.replace(Regex("[^\n]"), " ") }
            .replace(Regex(""""(?:\\.|[^"\\\n])*""""), "\"\"")

    private val materials = Regex("""(?<![A-Za-z0-9_])(?:androidx\.compose\.material3\.)?(RadioButton|AssistChip|SuggestionChip|InputChip|FilterChip|ElevatedAssistChip|ElevatedFilterChip|ElevatedSuggestionChip|TriStateCheckbox|Switch|SegmentedButton|SingleChoiceSegmentedButtonRow|MultiChoiceSegmentedButtonRow)\s*[({]""")

    /** Material's own radio buttons and chips: line and text. */
    fun materialsOwn(source: String): List<Pair<Int, String>> =
        source.split('\n').mapIndexedNotNull { i, l -> code(l)?.takeIf { materials.containsMatchIn(it) }?.let { i + 1 to l.trim() } }

    /** How many times [names] (a control's pieces) are used in [source], not counting where they are written. */
    fun count(source: String, names: String): Int {
        val call = Regex("""(?<![A-Za-z0-9_.])(?:$names)\(""")
        return source.split('\n').sumOf { l -> code(l)?.takeIf { !Regex("""\bfun\b""").containsMatchIn(it) }?.let { call.findAll(it).count() } ?: 0 }
    }
}
