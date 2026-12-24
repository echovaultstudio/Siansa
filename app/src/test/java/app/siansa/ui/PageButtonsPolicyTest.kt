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

    /** The dock calls in [text] that hand it a button of the page's own making: all a call says before its `play`. */
    private fun ownButtons(text: String): List<String> =
        text.split("PlayDock(").drop(1).map { it.substringBefore("play =") }.filter { Regex("""\b(IconButton|Icon)\(""").containsMatchIn(it) }

    @Test fun aPagesButtonOnTheDockIsTheDocksOwn() {
        // What a page hands the dock (its heart, its side button) is DockHeart or DockButton, never a button drawn there.
        listOf("CollectionPage.kt", "ArtistScreen.kt").forEach { name ->
            val text = File(ui, name).readText()
            assertEquals("$name hands the dock a button of its own: use DockButton or DockHeart", emptyList<String>(), ownButtons(text))
            assertTrue("$name uses DockButton", "DockButton(" in text)
        }
        val dock = File(ui, "PlayDock.kt").readText().substringAfter("internal fun DockButton(")
        assertTrue("The dock's side button is as big as its others", "Modifier.size(IconSize.Big)" in dock)
    }

    @Test fun theCheckFindsAButtonOfThePagesOwnBesideASharedOne() {
        val mixed = """
            PlayDock(
                onPlus = onPlus,
                similar = onSimilar?.let { open -> { DockButton(icon, "Find similar albums", "findSimilarAlbums", open) } }
                    ?: onNewPicks?.let { pick ->
                        {
                            IconButton(onClick = pick) { Icon(Icons.Rounded.Refresh, "New picks") }
                        }
                    },
                onShuffle = onShuffle,
                play = { BigPlayButton() },
            )
        """
        assertEquals(1, ownButtons(mixed).size)
        assertEquals(0, ownButtons(mixed.replace(Regex("""\{\s*IconButton\(onClick = pick\) \{ Icon\(Icons\.Rounded\.Refresh, "New picks"\) \}\s*\}"""), "{ DockButton(refresh, \"New picks\", \"newPicks\", pick) }")).size)
    }
}
