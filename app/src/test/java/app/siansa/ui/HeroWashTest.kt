package app.siansa.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** An artist's page: the picture runs into the page with no line anywhere, however far it's scrolled. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class HeroWashTest {
    @get:Rule val compose = createComposeRule()

    private data class Case(val name: String, val photo: Color, val colour: Color)

    private val cases = listOf(
        Case("green", Color(0xFF00D000), Color(0xFF008200)),
        Case("blue", Color(0xFF2A4FA0), Color(0xFF031E3A)),
        Case("grey", Color(0xFF9D9D9D), Color(0xFF070707)),
        Case("yellow", Color(0xFFD0B000), Color(0xFF684A00)),
        Case("white", Color.White, Color(0xFFA6A6A6)),
        Case("black", Color.Black, Color(0xFF030000)),
    )

    /** The screen's rows, each the mean of its red, green and blue at its right side, away from the words and the arrow. */
    private fun rows(shot: Bitmap): List<FloatArray> {
        val edge = shot.width / 10
        val line = IntArray(shot.width)
        return (0 until shot.height).map { y ->
            shot.getPixels(line, 0, shot.width, 0, y, shot.width, 1)
            val sum = FloatArray(3)
            for (x in shot.width - edge until shot.width) {
                sum[0] += (line[x] shr 16 and 255).toFloat(); sum[1] += (line[x] shr 8 and 255).toFloat(); sum[2] += (line[x] and 255).toFloat()
            }
            FloatArray(3) { sum[it] / edge }
        }
    }

    /** The page as it's drawn, at every pixel; never compared with a kept picture. */
    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    private fun shot(): Bitmap {
        val file = java.io.File.createTempFile("hero", ".png")
        try {
            compose.onNodeWithTag("page").captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
            return android.graphics.BitmapFactory.decodeFile(file.path)
        } finally {
            file.delete()
        }
    }

    /** How far the row that stands out most does, from [from] down, in [channel]; and which row it is. */
    private fun worstLine(rows: List<FloatArray>, from: Int, channel: Int): Pair<Double, Int> {
        // The step at a row: eight rows' mean after it less eight before (a dither's pattern is eight tall). A smooth
        // fade's is much the same a few rows up and down; a line's stands out from both.
        fun step(y: Int) = (1..8).sumOf { (rows[y + it][channel] - rows[y + 1 - it][channel]).toDouble() } / 8
        return (from.coerceAtLeast(24) until rows.size - 26).map { y -> abs(step(y) - (step(y - 16) + step(y + 16)) / 2) to y }.maxBy { it.first }
    }

    @Test fun aLineOfThreeShadesIsFound() {
        val rows = (0 until 600).map { y -> FloatArray(3) { 100f - y * 0.15f - if (y > 300) 3f else 0f } }
        assertTrue(worstLine(rows, 50, 0).first > A_LINE)
    }

    private fun noLines(theme: ThemeMode, carry: Boolean, tall: androidx.compose.ui.unit.Dp = 891.dp) {
        var case by mutableStateOf(cases.first())
        var scrolled by mutableStateOf(0f)
        compose.setContent {
            SiansaTheme(ThemeChoice(mode = theme)) {
                androidx.compose.runtime.CompositionLocalProvider(LocalGlassLook provides app.siansa.data.GlassLook(artistCarry = carry)) {
                    Box(Modifier.fillMaxWidth().height(tall).testTag("page")) {
                        HeroPage("Name", 308.dp, scrolled, {}, case.colour, image = { m -> Box(m.background(case.photo)) }) { page -> Box(page.fillMaxSize()) }
                    }
                }
            }
        }
        val dp = 420f / 160f
        for (c in cases) for (by in listOf(0, 1, 37, 90, 160, 215)) {
            case = c
            scrolled = by * dp
            compose.waitForIdle()
            val rows = rows(shot())
            // From the very top, or under the title bar once it's coming in (its edge is meant to show).
            val from = ((if (by < 160) 8 else 100) * dp).toInt()
            for (channel in 0..2) {
                val (line, y) = worstLine(rows, from, channel)
                assertTrue("${c.name}, $theme, carry $carry, scrolled $by dp: a line of $line at ${y / dp} dp", line <= A_LINE)
            }
            if (tall < 600.dp) continue
            // The page's own colour by the end of the run.
            val last = rows[rows.size - 1]
            val end = rows[((308 + 200 - by) * dp).toInt()]
            for (channel in 0..2) assertEquals("${c.name}, $theme: the end of the colour", last[channel], end[channel], 0.6f)
        }
    }

    /** The picture rides up with the name: scrolled anywhere, the name is on the same spot of it. */
    @Test fun theNameKeepsItsPlaceOnThePicture() {
        var scrolled by mutableStateOf(0f)
        compose.setContent {
            SiansaTheme(ThemeChoice(mode = ThemeMode.DARK)) {
                HeroPage("Name", 308.dp, scrolled, {}, Color.DarkGray, image = { m -> Box(m.testTag("photo")) }, about = "7 releases") { page -> Box(page.fillMaxSize()) }
            }
        }
        fun top(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
        compose.waitForIdle()
        val rest = top("photo")
        val apart = top("heroName") - rest
        for (by in listOf(40f, 200f, 500f)) {
            scrolled = by
            compose.waitForIdle()
            assertEquals("The picture moves with the page, at $by", rest - by, top("photo"), 1f)
            assertEquals("The name on the same spot of it, at $by", apart, top("heroName") - top("photo"), 1f)
        }
    }

    @Test fun noLineOnADarkPage() = noLines(ThemeMode.DARK, carry = true)
    @Test fun noLineOnALightPage() = noLines(ThemeMode.LIGHT, carry = true)
    /** Split screen: shorter than the picture. */
    @Test fun noLineOnAShortScreen() = noLines(ThemeMode.LIGHT, carry = true, tall = 200.dp)
    @Test fun noLineWithoutTheColourRunningDown() = noLines(ThemeMode.DARK, carry = false)

    /** An album's page: its head draws the colour on under the rows after it, in a real list, scrolled. */
    private fun noLinesInAList(theme: ThemeMode, head: androidx.compose.ui.unit.Dp, aura: Boolean = false) {
        var case by mutableStateOf(cases.first())
        val state = androidx.compose.foundation.lazy.LazyListState()
        val dp = 420f / 160f
        compose.setContent {
            SiansaTheme(ThemeChoice(mode = theme)) {
                val surface = androidx.compose.material3.MaterialTheme.colorScheme.surface
                Box(Modifier.fillMaxSize().background(surface).testTag("page")) {
                    androidx.compose.foundation.lazy.LazyColumn(state = state) {
                        item {
                            val there = { 1f - smooth((state.firstVisibleItemScrollOffset / (255 * dp)).coerceIn(0f, 1f)) }
                            val lights = CoverPaint.cardAura(case.colour, listOf(Color(0xFFC8506A), Color(0xFFE0A560)), CardStrength.FULL)
                            Box(Modifier.fillMaxWidth().then(if (aura) Modifier.pageAura(lights, surface, there) else Modifier.pageWash(case.colour, surface, there)).height(head))
                        }
                        items(30) { Box(Modifier.fillMaxWidth().height(64.dp)) }
                    }
                }
            }
        }
        for (c in cases) for (by in listOf(0, 37, 90, 160, 230)) {
            case = c
            compose.runOnIdle { kotlinx.coroutines.runBlocking { state.scrollToItem(0, (by * dp).toInt()) } }
            compose.waitForIdle()
            val rows = rows(shot())
            for (channel in 0..2) {
                val (line, y) = worstLine(rows, 24, channel)
                assertTrue("${c.name}, $theme, head $head, scrolled $by dp: a line of $line at ${y / dp} dp", line <= A_LINE)
            }
            if (by > 0) continue
            // The colour is still there where the head ends, and gone by its end.
            val foot = rows[(head.value * dp).toInt().coerceAtMost(rows.size - 1)]
            val last = rows[rows.size - 1]
            if (head < 700.dp && c.name != "black" && c.name != "grey") assertTrue("${c.name}, $theme: some colour at the head's foot", (0..2).any { abs(foot[it] - last[it]) > 2f })
            for (channel in 0..2) if (head < 700.dp) assertEquals("${c.name}, $theme: the end of the colour", last[channel], rows[((head.value + HeroWash.PAGE_BELOW + 4) * dp).toInt()][channel], 0.6f)
        }
    }

    @Test fun noLineOnADarkAlbumPage() = noLinesInAList(ThemeMode.DARK, 568.dp)
    @Test fun noLineOnALightAlbumPage() = noLinesInAList(ThemeMode.LIGHT, 568.dp)
    @Test fun noLineOnADarkPageOnAura() = noLinesInAList(ThemeMode.DARK, 568.dp, aura = true)
    @Test fun noLineOnALightPageOnAura() = noLinesInAList(ThemeMode.LIGHT, 568.dp, aura = true)
    /** A page with little on it, and a book with a long description. */
    @Test fun noLineUnderAShortHead() = noLinesInAList(ThemeMode.DARK, 420.dp)
    @Test fun noLineUnderALongHead() = noLinesInAList(ThemeMode.LIGHT, 1100.dp)

    @Test fun theFadeIsLevelAtBothEndsAndOnlyGoesDown() {
        val left = (0..1000).map { HeroWash.left(it.toFloat(), 0f, 1000f) }
        assertEquals(1f, left.first(), 0f)
        assertEquals(0f, left.last(), 0f)
        val drops = left.zipWithNext { a, b -> a - b }
        assertTrue(drops.all { it >= -1e-6f })
        assertTrue(drops.first() < 1e-4f && drops.last() < 1e-4f)
        // No corner: each step is nearly the one before.
        assertTrue(drops.zipWithNext().all { (a, b) -> abs(a - b) < 2e-5f })
    }

    @Test fun whiteWordsReadOnEveryColourOfADarkPage() {
        for (r in 0..4) for (g in 0..4) for (b in 0..4) {
            val tone = HeroWash.tone(Color(r / 4f, g / 4f, b / 4f), Color.Black)
            assertTrue("$r $g $b", lightness(tone) >= 0.18f)
            val page = HeroWash.tone(Color(r / 4f, g / 4f, b / 4f), Color.Black, lift = false)
            assertTrue("a page's: $r $g $b", 1.05 / (luminance(page) + 0.05) >= 7)
            // The small grey line under an album's title, where about four fifths of the colour are left.
            val behind = HeroWash.mix(Color.Black, page, 0.78f)
            assertTrue("a page's grey line: $r $g $b", (luminance(Color(0xFFB0B0B0)) + 0.05) / (luminance(behind) + 0.05) >= 4.0)
            assertTrue("$r $g $b", 1.05 / (luminance(tone) + 0.05) >= 4.5)
        }
    }

    @Test fun aNearlyBlackPictureGivesGreyNotItsTraceOfColour() {
        val tone = HeroWash.tone(Color(3, 0, 0), Color.Black)
        assertTrue(tone.red - tone.green < 0.06f)
    }

    private fun luminance(c: Color): Double {
        fun l(v: Float) = if (v <= 0.04045f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        return 0.2126 * l(c.red) + 0.7152 * l(c.green) + 0.0722 * l(c.blue)
    }

    private companion object {
        /**
         * Shades of 255 a row may stand out by. A screen's colours go in whole shades, and the picture, the colour and
         * their fading as the page scrolls each round to one, up in one row and down in the next: that leaves about 2
         * at the most. The line this was made for was 18. That the fade itself has no corner is tested on its numbers.
         */
        const val A_LINE = 2.4
    }
}
