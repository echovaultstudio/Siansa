package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * One Play on every card: the look's round button ([GlassPlay]) in the Design lab's style and at its size. No card
 * gives it a size of its own, but a slim tile, which is lower than the button; none draws another Play; only a line
 * inside a list has the plain mark ([QuietPlay]).
 */
class CardPlayTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }

    /** Each call of [name] in the app's pages, whole, with where it is. */
    private fun calls(name: String): List<Pair<String, String>> = ui.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
        val code = file.readText()
        Regex("""(?<![A-Za-z.])$name\(""").findAll(code).filter { !code.substring(0, it.range.first).endsWith("fun ") }.map { hit ->
            var depth = 1
            var end = hit.range.last + 1
            while (depth > 0 && end < code.length) {
                when (code[end]) { '(' -> depth++; ')' -> depth-- }
                end++
            }
            file.name to code.substring(hit.range.first, end)
        }
    }.toList()

    @Test fun everyCardsPlayIsAtTheLooksSize() {
        val plays = calls("GlassPlay")
        // A hero, a tile's row, a wide card, Where you're heading, your sides, the sound map, Your listening, the lab's own.
        assertTrue("found ${plays.size}", plays.size >= 8)
        val sized = plays.filter { (_, call) -> call.contains("size =") || Regex("""_PLAY\b""").containsMatchIn(call) || Regex("""\d+\.dp""").containsMatchIn(call) }
        // The one that may: a slim tile is lower than the look's Play, so its Play is fitted to the tile.
        assertEquals("a Play with a size of its own", listOf("HomeLooks.kt"), sized.map { it.first })
        assertTrue(sized.single().second.contains("slimCardPlay") && sized.single().second.contains("SLIM_PLAY"))
    }

    @Test fun yourSidesAndYourListeningHaveTheSamePlay() {
        val byFile = calls("GlassPlay").groupBy({ it.first }, { it.second })
        assertTrue(byFile.getValue("PortalCards.kt").any { it.contains("portalSidePlay") })
        assertTrue(byFile.getValue("PortalCards.kt").any { it.contains("portalHeadingPlay") })
        assertTrue(byFile.getValue("ListeningCard.kt").any { it.contains("listeningPlay") })
        // Your listening has no Material button of its own any more.
        val listening = File(ui, "ListeningCard.kt").readText()
        assertFalse(listening.contains("material3.Button("))
        assertFalse(listening.contains("OutlinedIconButton("))
        // Its second button is the kit's glass button.
        assertTrue(Regex("""GlassButton\("Shuffle",[^\n]*listeningShuffle""").containsMatchIn(listening))
    }

    @Test fun thePlainMarkIsOnlyOnLinesInsideAList() {
        assertEquals(setOf("ListShelf.kt", "HomeHero.kt"), calls("QuietPlay").map { it.first }.toSet())
    }
}
