package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * One heart for every page's dock ([DockHeart]): a radio's was drawn smaller and fainter than an album's, each page
 * having sized and coloured its own. A page hands the dock what its heart does; how it looks is the dock's.
 */
class DockHeartPolicyTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }

    /** Where a heart's outline may be drawn: the dock's own, and the hearts that aren't on a dock (a song's). */
    private val drawn = setOf(
        "PlayDock.kt",  // the dock's heart
        "NowPlayingParts.kt", "PlayerControls.kt", "Root.kt", "SongCard.kt", "SongTicks.kt",  // a song's heart: now playing, the mini player, a song card, ticked songs
        "StyleScreens.kt",  // the Design Lab's picture of the mini player's buttons
    )

    @Test fun onlyTheDockDrawsAPagesHeart() {
        val found = ui.walkTopDown().filter { it.extension == "kt" && "Icons.Rounded.FavoriteBorder" in it.readText() }.map { it.name }.toSet()
        assertEquals("A heart's outline is drawn in a new file: a page's heart is DockHeart; any other is added here with a review", drawn, found)
    }

    @Test fun aPagesHeartIsTheDocksOwn() {
        // Every heart handed to a dock is made by one of these, and each of them draws DockHeart.
        val makers = mapOf("LibraryScreens.kt" to listOf("fun FavouriteAlbumButton", "fun FavouriteArtistButton"), "GeneratedScreens.kt" to listOf("fun RadioHeart"))
        makers.forEach { (file, funs) ->
            val text = File(ui, file).readText()
            funs.forEach { f ->
                val body = text.substringAfter(f).substringBefore("\n}\n")
                assertTrue("$f draws the dock's heart", "DockHeart(" in body)
            }
        }
        val dock = File(ui, "PlayDock.kt").readText().substringAfter("internal fun DockHeart(")
        assertTrue("The dock's heart is as big as its other buttons", "Modifier.size(IconSize.Big)" in dock)
    }
}
