package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The buttons most pages have are drawn in one place each, so they can't differ from page to page: the back arrow
 * ([BackButton]), the three dots of a menu ([MoreButton]), and a page's own button on the dock ([DockButton]). A page
 * says what its button does; its size and ink are the shared piece's.
 */
class PageButtonsPolicyTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
    private fun drawnIn(icon: String) = ui.walkTopDown().filter { it.extension == "kt" && Regex("""Icons\.[A-Za-z.]*\.$icon\b""").containsMatchIn(it.readText()) }.map { it.name }.toSet()

    @Test fun theBackArrowIsDrawnInOnePlace() {
        assertEquals("A page draws its own back arrow: use BackButton (ui/Common.kt)", setOf("Common.kt"), drawnIn("ArrowBack"))
    }

    @Test fun theThreeDotsAreDrawnInOnePlace() {
        assertEquals("A page draws its own three dots: use MoreButton (ui/Common.kt)", setOf("Common.kt"), drawnIn("MoreVert"))
    }

    @Test fun aPagesButtonOnTheDockIsTheDocksOwn() {
        // What a page hands the dock for the place beside Play is made by DockButton, not an IconButton of its own.
        listOf("CollectionPage.kt", "ArtistScreen.kt").forEach { name ->
            val text = File(ui, name).readText()
            Regex("""similar = [^\n]*\n(?:[^\n]*\n){0,3}""").findAll(text).filter { "PlayDock" !in it.value && "similar = similar" !in it.value }.forEach {
                assertTrue("$name: the dock's side button is DockButton\n${it.value}", "DockButton(" in it.value || "IconButton(" !in it.value)
            }
            assertTrue("$name uses DockButton", "DockButton(" in text)
        }
        val dock = File(ui, "PlayDock.kt").readText().substringAfter("internal fun DockButton(")
        assertTrue("The dock's side button is as big as its others", "Modifier.size(IconSize.Big)" in dock)
    }
}
