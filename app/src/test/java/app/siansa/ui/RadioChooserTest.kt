package app.siansa.ui

import app.siansa.data.Song
import app.siansa.mix.ContinuousMode
import app.siansa.playback.PlayerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Song radio asks Steady or DJ, and the queue marks what it added by itself (issue #337). */
class RadioChooserTest {
    @Test fun eachChoiceHasItsOwnIcon() {
        // Issue #916: a wave for Steady, a turntable for DJ, in place of the descriptions.
        assertNotEquals(radioModeIcon(ContinuousMode.STEADY).name, radioModeIcon(ContinuousMode.DJ).name)
        assertEquals("Siansa.Turntable", radioModeIcon(ContinuousMode.DJ).name)
    }

    @Test fun theMixingDocsLinkGoesToTheCrossfadeDocs() {
        assertEquals("${AboutLinks.DOCS}/crossfade", AboutLinks.MIXING)
        // The page it points at is one the forum shows.
        val docs = listOf(File("../docs"), File("docs")).first { File(it, "forum.json").isFile }
        assertTrue(File(docs, "forum.json").readText().contains("\"id\": \"crossfade\", \"file\": \"docs/crossfade.md\""))
        assertTrue(File(docs, "crossfade.md").isFile)
        // Versions before the move open this section on GitHub: it stays, and leads to the page.
        assertTrue(File(docs, "playback.md").readText().contains("\n## Crossfade\n"))
    }

    @Test fun askingHoldsTheSongUntilAChoice() {
        val song = Song("s1", "Song")
        RadioChooser.ask(song)
        assertEquals(song, RadioChooser.song.value)
        RadioChooser.song.value = null
        assertNull(RadioChooser.song.value)
    }

    @Test fun nothingIsMarkedAutoByDefault() {
        assertTrue(PlayerState().auto.isEmpty())
    }

    @Test fun everyStartSongRadioGoesThroughTheChooser() {
        val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
        val direct = ui.walkTopDown().filter { it.extension == "kt" && it.name != "RadioChooser.kt" }
            .filter { it.readText().contains("songRadio.start(") }
            .map { it.name }
            .toList()
        assertFalse("Start song radio without asking Steady or DJ in: $direct", direct.isNotEmpty())
    }
}
