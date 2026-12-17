package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The playing bars that mark the song playing now in a list ([PlayingBars]). */
class PlayingBarsTest {
    @Test fun fourBarsAndThreeGapsFillASquare() {
        assertEquals(BARS_SIZE.value, 4 * BAR_WIDTH.value + 3 * BAR_APART.value, 0.01f)
    }

    @Test fun aPausedBarIsARoundDot() {
        val height = barHeight(barDot(), BAR_WIDTH.value, BARS_SIZE.value)
        assertEquals(BAR_WIDTH.value, height, 0.01f)
    }

    @Test fun aBarIsNeverShorterThanItsWidthNorTallerThanTheBars() {
        assertEquals(3f, barHeight(0f, 3f, 18f), 0f)
        assertEquals(18f, barHeight(1.4f, 3f, 18f), 0f)
        assertEquals(9f, barHeight(0.5f, 3f, 18f), 0f)
        assertTrue("The lowest point while moving is still taller than a dot", barHeight(BAR_LOW, 3f, 18f) > 3f)
    }

    @Test fun theBarsNeverMoveTogether() {
        assertEquals(4, BAR_MS.size)
        assertEquals("Each bar has its own pace", 4, BAR_MS.toSet().size)
        assertEquals("Each starts at its own point", 4, BAR_START_MS.toSet().size)
    }

    @Test fun standingStillTheyAreFourHeights() {
        assertEquals(4, BARS_STILL.size)
        assertTrue(BARS_STILL.all { it > barDot() && it <= 1f })
        assertEquals("Not all the same", 4, BARS_STILL.toSet().size)
    }

    @Test fun theBarsGoOverTheCoverElseInTheNumbersPlace() {
        // A cover in the row: always over it, a rank beside it stays (Your listening's top songs).
        assertEquals(BarsSpot.COVER, barsSpot(playing = true, hasNumber = true, showCover = true))
        assertEquals(BarsSpot.COVER, barsSpot(playing = true, hasNumber = false, showCover = true))
        // No cover (an album): in the number's place.
        assertEquals(BarsSpot.NUMBER, barsSpot(playing = true, hasNumber = true, showCover = false))
        assertEquals(BarsSpot.NONE, barsSpot(playing = true, hasNumber = false, showCover = false))
        assertEquals(BarsSpot.NONE, barsSpot(playing = false, hasNumber = true, showCover = true))
    }

    @Test fun noBandBehindTheSongPlayingNow() {
        val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
        // The row of the song playing now, from the start of its Box to its tag: nothing painted behind it.
        for ((name, tag) in listOf("CollectionPage.kt" to "\"collectionNowPlaying\"", "PlayerScreen.kt" to "\"queueNowPlaying\"")) {
            val code = File(ui, name).readText()
            val at = code.indexOf(tag)
            assertTrue("$name marks the song playing now with $tag", at >= 0)
            val row = code.substring(code.lastIndexOf("Box(", at), at)
            assertFalse("$name paints a band behind the song playing now:\n$row", row.contains(".background("))
        }
    }

    @Test fun overACoverTheBarsStandOutOnAnyArtwork() {
        // The accents in Settings › Theme, Siansa's amber in light mode's deeper shade too: at least 3:1 on the lightest
        // a dimmed cover gets (white under the dim) and on the darkest (black).
        val accents = listOf(0xFFFFB547, 0xFFB86A00, 0xFF9C7CFF, 0xFF4F8EF7, 0xFF2BB5A8, 0xFF4CAF6A, 0xFFE5508F, 0xFFE5534B, 0xFF777777)
        for (hex in accents) {
            val bars = barsOnCover(androidx.compose.ui.graphics.Color(hex))
            assertTrue("${hex.toString(16)} on a light cover: ${contrastOf(bars, DIMMED_COVER_LIGHTEST)}", contrastOf(bars, DIMMED_COVER_LIGHTEST) >= 3f)
            assertTrue("${hex.toString(16)} on a dark cover", contrastOf(bars, androidx.compose.ui.graphics.Color.Black) >= 3f)
        }
    }

    @Test fun theBarsTakeTheTitlesColour() {
        // The queue in now playing sets only its accent: the bars come from it, as the title does, never from a colour
        // the page doesn't set (they were grey there).
        val amber = androidx.compose.ui.graphics.Color(0xFFFFB547)
        assertEquals(amber, barsColour(overCover = false, amber))
        assertEquals("Amber already stands out on a dimmed cover", amber, barsColour(overCover = true, amber))
        val deep = androidx.compose.ui.graphics.Color(0xFFB86A00)
        val onCover = barsColour(overCover = true, deep)
        assertTrue("Lightened over a cover", contrastOf(onCover, DIMMED_COVER_LIGHTEST) >= 3f)
        val (h1, _, _) = hslOf(onCover); val (h0, _, _) = hslOf(deep)
        assertEquals("Still the same hue", h0, h1, 2f)
    }
}
