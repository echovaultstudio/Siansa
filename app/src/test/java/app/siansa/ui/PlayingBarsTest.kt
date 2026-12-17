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

    @Test fun noBandBehindTheSongPlayingNow() {
        val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
        for (name in listOf("CollectionPage.kt", "PlayerScreen.kt")) {
            val code = File(ui, name).readText()
            assertFalse("$name still draws a band behind the song playing now", code.contains("NOW_PLAYING_BAND") || code.contains("NOW_PLAYING_TINT"))
        }
    }
}
