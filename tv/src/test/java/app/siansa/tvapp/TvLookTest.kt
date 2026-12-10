package app.siansa.tvapp

import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The TV's look (issue #895): rows that keep whole covers in sight, and Now playing's line of what's on. */
class TvLookTest {
    // A 1080p TV at 2 px a dp: covers 272 px wide, 32 px apart, from a 64 px edge, in a 1920 px row.
    private val size = 272f
    private val gap = 32f
    private val edge = 64f
    private val row = 1920f
    private fun at(slot: Int, scrolled: Float = 0f) = edge + slot * (size + gap) - scrolled

    @Test fun theFocusedCoverLandsOnTheGridAThirdAcross() {
        // The third cover sits about a third across (576 px): no scroll for it; the fourth moves the row one cover.
        assertEquals(0f, wholeTileScroll(at(2), size, row, gap, edge), 0.01f)
        assertEquals(size + gap, wholeTileScroll(at(3), size, row, gap, edge), 0.01f)
        // The first covers ask to scroll back past the start, which the row stops at: nothing cut either way.
        assertTrue(wholeTileScroll(at(0), size, row, gap, edge) < 0f)
    }

    @Test fun aRowScrolledOffTheGridIsLinedUpAgain() {
        // The row's end stopped a scroll 100 px short; the next cover the remote lands on goes back onto the grid.
        val scrolled = 3 * (size + gap) - 100f
        val d = wholeTileScroll(at(5, scrolled), size, row, gap, edge)
        val landed = at(5, scrolled) - d
        assertEquals(0f, ((landed - edge) % (size + gap)), 0.01f)
    }

    @Test fun aWideCardStaysWhollyInTheRow() {
        // Today's mixes: 560 px cards. The slot nearest a third would leave the card past the row's end on a narrow row.
        val d = wholeTileScroll(edge + 4 * (560f + gap), 560f, 1200f, gap, edge)
        val landed = edge + 4 * (560f + gap) - d
        assertTrue(landed >= 0f && landed + 560f <= 1200f)
    }

    @Test fun theNextSongFollowsTheRepeatMode() {
        val queue = listOf(Song(id = "1", title = "One"), Song(id = "2", title = "Two"))
        assertEquals("2", nextSong(queue, 0, androidx.media3.common.Player.REPEAT_MODE_OFF)?.id)
        // Repeat one: this song again, nothing to name. Repeat all on the last: the first again.
        assertEquals(null, nextSong(queue, 0, androidx.media3.common.Player.REPEAT_MODE_ONE))
        assertEquals("1", nextSong(queue, 1, androidx.media3.common.Player.REPEAT_MODE_ALL)?.id)
        assertEquals(null, nextSong(queue, 1, androidx.media3.common.Player.REPEAT_MODE_OFF))
    }

    @Test fun nowPlayingSaysWhatsOnInOneLine() {
        val next = Song(id = "2", title = "Slow Return", artist = "Glass Harbour")
        assertEquals("♥ Liked  ·  Shuffle on  ·  Next: Slow Return · Glass Harbour", nowLine(liked = true, shuffle = true, next = next))
        assertEquals("Next: Slow Return · Glass Harbour", nowLine(liked = false, shuffle = false, next = next))
        assertEquals("Next: Untitled", nowLine(false, false, Song(id = "3", title = "Untitled")))
        assertEquals("", nowLine(false, false, null))
    }
}
