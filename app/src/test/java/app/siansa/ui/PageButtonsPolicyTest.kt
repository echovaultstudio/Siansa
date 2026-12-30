package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The buttons most pages have are drawn in one place each, so they can't differ from page to page: the back arrow
 * ([BackButton]), the three dots of a menu ([MoreButton]), and a page's own button on the dock ([DockButton]). A page
 * says what its button does; its size and ink are the shared piece's.
 *
 * And what a page with a dock offers is on the dock or in its +, never in a button of the page's own over the bar: a
 * vibe and a song path once had Save as playlist and Pin to Home there, and missed them in the +.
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

    /** What each CollectionPage in [text] is called with. */
    private fun calls(text: String): List<String> =
        text.split(Regex("""(?<!fun )\bCollectionPage\(""")).drop(1).map { it.take(closing(it, '(', ')', 1)) }

    /** What [text] hands [name] of each CollectionPage in it: the words between the brackets after "name =". */
    private fun handed(text: String, name: String): List<String> =
        calls(text).mapNotNull { call ->
            Regex("""\b$name = \{""").find(call)?.let { at -> call.substring(at.range.last + 1).let { it.take(closing(it, '{', '}', 1)) } }
        }

    /** Where the bracket [open] levels deep at the start of [text] closes. */
    private fun closing(text: String, up: Char, down: Char, open: Int): Int {
        var depth = open
        text.forEachIndexed { i, c ->
            if (c == up) depth++ else if (c == down && --depth == 0) return i
        }
        return text.length
    }

    private val button = Regex("""\b(\w*(Button|Pill|Chip|Switch|DropdownMenu)|clickable)\b""")

    /** The parts over and around the dock where [text] draws a button of its own. */
    private fun ownPageButtons(text: String): List<String> = listOf("header", "actions", "aboveList").flatMap { part ->
        handed(text, part).filter { button.containsMatchIn(it) }.map { "$part: ${button.find(it)?.value}" } +
            // Written any other way ("if (x) ({ … }) else …") it couldn't be read here, so it isn't allowed.
            calls(text).filter { Regex("""\b$part = (?!\{)""").containsMatchIn(it) }.map { "$part: not in plain braces" }
    }

    @Test fun aPageWithADockHasNoButtonsOfItsOwnAroundIt() {
        val pages = ui.walkTopDown().filter { it.extension == "kt" }.associate { it.name to it.readText() }
        assertEquals("The check reads every page's head", pages.values.sumOf { calls(it).size }, pages.values.sumOf { handed(it, "header").size })
        val found = pages.mapValues { ownPageButtons(it.value) }.filterValues { it.isNotEmpty() }
        assertEquals("A page has a button beside its dock: put it in the + (sheetExtras, saveAsPlaylist, homePin) or on the dock (onSimilar, onNewPicks)", emptyMap<String, List<String>>(), found)
    }

    @Test fun theCheckFindsAButtonInAPagesHead() {
        val page = """
            CollectionPage(
                nav = nav,
                header = {
                    if (vibe != null) { Text(vibe.description) }
                    TextButton(onClick = { save() }) { Text("Save as playlist") }
                },
                actions = { if (checking) CheckingCog() },
            )
            TextButton(onClick = {}) { Text("After the page") }
        """
        assertEquals(listOf("header: TextButton"), ownPageButtons(page))
        assertEquals(emptyList<String>(), ownPageButtons(page.replace("TextButton(onClick = { save() }) { Text(\"Save as playlist\") }", "")))
        assertEquals(listOf("header: TextButton", "actions: not in plain braces"), ownPageButtons(page.replace("actions = { if (checking) CheckingCog() }", "actions = if (own) ({ MoreButton() }) else none")))
    }

    @Test fun saveAsPlaylistIsOneLineOfThePlus() {
        // The line is drawn in one place; every list Siansa puts together asks for it.
        val drawn = ui.walkTopDown().filter { it.extension == "kt" && Regex("""ActionLine\([^\n]*"Save as playlist"|Text\([^\n]*"Save as playlist"""").containsMatchIn(it.readText()) }.map { it.name }.toSet()
        assertEquals("Save as playlist is SaveAsPlaylistLine (ui/PageActions.kt): a page asks for it with saveAsPlaylist", setOf("PageActions.kt"), drawn)
        listOf(
            "DscvrScreen.kt" to "fun VibeScreen", "SongPathScreens.kt" to "fun SongPathScreen", "SimilarScreens.kt" to "fun SimilarSongsScreen",
            "SearchMore.kt" to "fun SearchMoreScreen", "CardScreens.kt" to "fun CardScreen", "PinnedCardViews.kt" to "fun PinnedCardScreen",
            "GeneratedScreens.kt" to "fun RadioScreen", "GeneratedScreens.kt" to "fun BlendScreen", "GeneratedScreens.kt" to "fun MoodScreen",
            "LibraryScreens.kt" to "fun MixScreen",
        ).forEach { (file, page) ->
            val text = File(ui, file).readText()
            assertTrue("$page is in $file", "$page(" in text)
            assertTrue("$page can be saved as a playlist", "saveAsPlaylist = true" in text.substringAfter("$page(").substringBefore("\n}\n"))
        }
    }

    @Test fun everyBarIsOneTheGapTestDraws() {
        // DockGapTest draws the bar of CollectionPage and of an artist with all they can have: a third would go unchecked.
        val drawn = ui.walkTopDown().filter { it.extension == "kt" && Regex("""(?<!fun )\bPlayDock\(""").containsMatchIn(it.readText()) }.map { it.name }.toSet()
        assertEquals("A page draws its own bar: use CollectionPage, or add it to DockGapTest", setOf("ArtistScreen.kt", "CollectionPage.kt"), drawn)
        // The similar button faces the heart: without one it would show nowhere.
        ui.walkTopDown().filter { it.extension == "kt" }.forEach { file ->
            calls(file.readText()).filter { "onSimilar = " in it }.forEach { assertTrue("${file.name}: a page with onSimilar needs a heart (rowExtras)", "rowExtras = " in it) }
        }
        // A heart drawn only sometimes leaves its place empty the other times: it's always drawn, disabled by the maker.
        val hearts = ui.walkTopDown().filter { it.extension == "kt" }.flatMap { handed(it.readText(), "rowExtras") }.toList()
        assertTrue("The check reads the pages' hearts", hearts.size >= 4)
        hearts.forEach { assertTrue("A page's heart is drawn on a condition: $it", Regex("""^\s*(RadioHeart|FavouriteAlbumButton)\(""").containsMatchIn(it)) }
    }

    @Test fun aPagesBigPlayIsTheDocks() {
        // A book's page isn't a list of songs, and has its own row.
        val drawn = ui.walkTopDown().filter { it.extension == "kt" && Regex("""(?<!fun )\bBigPlayButton\(""").containsMatchIn(it.readText()) }.map { it.name }.toSet()
        assertEquals("A page draws its own big Play: use CollectionPage or PlayDock", setOf("ArtistScreen.kt", "BooksScreens.kt", "CollectionPage.kt"), drawn)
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
