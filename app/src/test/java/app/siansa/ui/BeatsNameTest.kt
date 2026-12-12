package app.siansa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siansa Beats' S in amber wherever a setting names it (issue #1697). */
class BeatsNameTest {
    private val amber = Color(0xFFFFB547)

    private fun amberAt(text: String): List<Int> = beatsNamed(text, amber).spanStyles.filter { it.item.color == amber }.map { it.start }

    @Test fun theSOfEachSiansaBeatsIsAmber() {
        assertEquals(listOf(4), amberAt("Use Siansa Beats"))
        assertEquals(listOf(0), amberAt("Siansa Beats"))
        assertEquals(listOf(0, 17), amberAt("Siansa Beats and Siansa Beats' AI"))
        // One letter each, nothing else.
        assertTrue(beatsNamed("Use Siansa Beats", amber).spanStyles.all { it.end - it.start == 1 })
    }

    @Test fun anUppercaseHeadingToo() {
        assertEquals(listOf(0), amberAt("SIANSA BEATS"))
        assertEquals("SIANSA BEATS ON THIS TV", beatsNamed("SIANSA BEATS ON THIS TV", amber).text)
    }

    @Test fun otherWordsAreLeftAlone() {
        assertEquals(emptyList<Int>(), amberAt("Siansa"))
        assertEquals(emptyList<Int>(), amberAt("Playback"))
        assertEquals("Use Siansa Beats", beatsNamed("Use Siansa Beats", amber).text)
    }

    @Test fun readableOnALightPageAsOnADarkOne() {
        // The logo's amber on dark; its deeper amber on light, where the bright one is hard to read.
        assertTrue(contrast(Brand.Amber, Color.Black) >= 4.5)
        assertTrue(contrast(Brand.AmberDeep, Color.White) >= 3.0)
    }

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance().toDouble(), b.luminance().toDouble()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }
}
