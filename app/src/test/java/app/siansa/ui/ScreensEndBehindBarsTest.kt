package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every page runs on behind the mini player and the tabs to the screen's edge (issue #1674; it ended above the mini player in a black band). Screen no
 * longer ends a page above the bars, so each page's scroll ends with their height itself, and its last row still
 * scrolls clear of them.
 */
class ScreensEndBehindBarsTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }

    /**
     * What ends a page behind the bars, on the scroll itself (Gitar's review of #1675: not any mention on the page): a
     * scrolling column's verticalScroll followed by endBehindBars(), a lazy list's contentPadding whose bottom is
     * bottomBarPadding, or a shared list that ends so itself (checked in theSharedListsEndBehindTheBarsThemselves).
     */
    private val ends = listOf(
        Regex("""\.verticalScroll\([^()]*(?:\([^()]*\))?[^()]*\)\s*\.endBehindBars\(\)"""),
        // The same with the fade under the title bar (HeaderTuck.kt; checked below).
        Regex("""\.pageScroll\((?:scroll)?\)"""),
        Regex("""contentPadding = [\w.]*PaddingValues\([^{}]{0,240}?bottom = [^,\n]*bottomBarPadding\("""),
        Regex("""(?<![\w.])(AlbumsGridOrList|ArtistsGridOrList|CoverRowsPage|SavedArrangeHome)\("""),
    )

    /** Pages with nothing to scroll: a line of text. */
    private val nothingToScroll = setOf("HomeSections.kt:Not found")

    /** Pages whose lists are in their own parts further down their file, each ending behind the bars (checked below). */
    private val endInTheirParts = setOf("SearchScreen.kt:Search")

    /** Each Screen(…) page in the app: the file, the line, its title's first words and its code. */
    private fun pages(): List<Triple<String, String, String>> = ui.listFiles()!!.filter { it.name.endsWith(".kt") }.flatMap { f ->
        val text = f.readText()
        Regex("""(?<![A-Za-z.])Screen\(""").findAll(text).filter { m -> "fun " !in text.substring(maxOf(0, m.range.first - 12), m.range.first) }.map { m ->
            val end = text.indexOf("\n}\n", m.range.first).let { if (it < 0) text.length else it }
            val line = text.substring(0, m.range.first).count { it == '\n' } + 1
            val title = Regex("""Screen\(\s*(?:title = )?"?([^",\n)]*)""").find(text, m.range.first)?.groupValues?.get(1).orEmpty().trim()
            Triple("${f.name}:$line", "${f.name}:$title", text.substring(m.range.first, end))
        }.toList()
    }

    @Test fun everyPageEndsBehindTheBars() {
        val all = pages()
        assertTrue("found the pages (${all.size})", all.size > 40)
        val short = all.filter { (_, named, code) -> named !in nothingToScroll && named !in endInTheirParts && ends.none { it.containsMatchIn(code) } }.map { it.first }
        assertEquals("These pages end above the mini player and the tabs", emptyList<String>(), short)
    }

    @Test fun screenNoLongerEndsAPageAboveTheBars() {
        val common = File(ui, "Common.kt").readText()
        val screen = common.substringAfter("fun Screen(").substringBefore("\n}\n")
        assertTrue("Screen pads its page by the bars' height", "LocalBottomBarPadding" !in screen)
        assertTrue("Screen has no behindBar any more: every page runs behind", "behindBar" !in screen)
    }

    @Test fun theSharedListsEndBehindTheBarsThemselves() {
        val grid = File(ui, "GridOrList.kt").readText()
        assertTrue(Regex("""bottom = bottomBarPadding\(""").findAll(grid).count() >= 2)
        assertTrue("bottom = bottomBarPadding(" in File(ui, "CoverRowsCard.kt").readText())
        assertTrue("contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = LocalBottomBarPadding.current)" in File(ui, "ArrangeHome.kt").readText())
        assertTrue("verticalScroll(state).endBehindBars()" in File(ui, "HeaderTuck.kt").readText().substringAfter("fun Modifier.pageScroll("))
        // Search's results, its recent searches and its genres.
        assertTrue(Regex("""contentPadding = PaddingValues\([^)]*bottom = bottomBarPadding\(""").findAll(File(ui, "SearchScreen.kt").readText()).count() >= 3)
    }
}
