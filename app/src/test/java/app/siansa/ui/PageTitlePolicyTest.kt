package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A page named after what it shows never shows a word in place of that name while it's read: "Artist" or "Album" flashed
 * before the name. [pageTitle] gives such a page its title; one whose words are really meant is listed in [MEANT].
 */
class PageTitlePolicyTest {
    @Test fun noPageHasAWordInPlaceOfItsName() {
        val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
        val files = ui.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("found the UI files", files.size > 100)
        val found = files.flatMap { file -> standIns(file.readText()).map { "${file.name}: $it" } }
        assertEquals("Give the page its title with pageTitle (ui/Loading.kt), which shows nothing until the name is known.", emptyList<String>(), found - MEANT)
        assertEquals("Not there any more: take it off the list", emptyList<String>(), MEANT - found.toSet())
    }

    @Test fun theCheckerFindsThem() {
        assertEquals(
            listOf("Album", "Similar songs", "Book", "Your listening"),
            standIns(
                """
                title = d?.album?.name ?: "Album",
                val title = song?.let { "Like ${'$'}{it.title}" } ?: "Similar songs"
                GlassTitleBar(book?.title ?: "Book", onBack = { })
                ReportTitle(r?.title ?: "Your listening", r?.subtitle.orEmpty()) {
                title = pageTitle(album?.name, detail, "Album"),
                title = feed?.title ?: if (mine == null) "" else "Podcast",
                title = mix?.title ?: "${'$'}{selector.name} mix",
                Text(artist ?: "Unknown artist")
                """.trimIndent(),
            ),
        )
    }

    private companion object {
        /** A title (`title =`, or the first thing given to a title or a page) that falls back to fixed words. */
        val STAND_IN = Regex("(?:\\btitle = |Title(?:Bar)?\\(|\\bScreen\\()[^\\n]*?\\?: \"([A-Za-z][^\"$]*)\"")

        fun standIns(code: String): List<String> = STAND_IN.findAll(code).map { it.groupValues[1] }.toList()

        val MEANT = listOf(
            // The page of every server, unless it's opened for one service.
            "ConnectionsHub.kt: Your server",
            // What is going on, for as long as the AI takes.
            "GeneratedScreens.kt: Making your playlist…",
        )
    }
}
