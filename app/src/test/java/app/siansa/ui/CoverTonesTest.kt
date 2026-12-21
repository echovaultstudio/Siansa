package app.siansa.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One reading of a cover gives its page's header and its Play, kept on the phone. */
class CoverTonesTest {
    @Test fun aColourfulCoversHeaderIsItsOwnColour() {
        val red = Color(0.7f, 0.2f, 0.2f)
        assertEquals(red, CoverTones(red, Color(0.3f, 0.3f, 0.3f)).main)
    }

    @Test fun aGreyCoversHeaderIsItsAverageGrey() {
        val average = Color(0.35f, 0.35f, 0.36f)
        assertEquals(average, CoverTones(Color(0.5f, 0.5f, 0.5f), average).main)
    }

    @Test fun anUnreadableCoverHasNoHeaderColourAndIsntKept() {
        assertEquals(Color.Unspecified, CoverTones.UNREADABLE.main)
        assertNull(CoverTones.line("al-1", CoverTones.UNREADABLE))
    }

    @Test fun keptLinesReadBack() {
        val t = CoverTones(Color(0xFF8899AA), Color(0xFF223344))
        val (id, back) = CoverTones.parse(CoverTones.line("al-1_abc", t)!!)!!
        assertEquals("al-1_abc", id)
        assertEquals(t, back)
        assertNull(CoverTones.parse("broken"))
    }

    @Test fun theOtherColoursAreKeptToo() {
        val t = CoverTones(Color(0xFF8899AA), Color(0xFF223344), listOf(Color(0xFFAA3344), Color(0xFF33AA55)))
        assertEquals(t, CoverTones.parse(CoverTones.line("al-2", t)!!)!!.second)
        val one = t.copy(others = t.others.take(1))
        assertEquals(one, CoverTones.parse(CoverTones.line("al-2", one)!!)!!.second)
        assertNull(CoverTones.parse("al-2\t1\t2\t3\t4\t5"))
        assertNull(CoverTones.parse("al-2\t1\tx"))
    }

    @Test fun theOthersAreTheBigColoursUnlikeTheMainOne() {
        val teal = Color(0xFF2F8C96); val rose = Color(0xFFC8506A); val sand = Color(0xFFE0A560)
        val swatches = listOf(CoverSwatch(teal, 500), CoverSwatch(Color(0xFF2A8088), 400), CoverSwatch(rose, 300), CoverSwatch(sand, 100), CoverSwatch(Color(0xFF00FF00), 5))
        // The second teal is the main colour again; the speck of green is too small to count.
        assertEquals(listOf(rose, sand), coverOthers(swatches, teal))
        assertEquals(emptyList<Color>(), coverOthers(listOf(CoverSwatch(teal, 500), CoverSwatch(Color(0xFF2A8088), 400)), teal))
    }

    @Test fun aGreyCoversOthersDifferInBrightness() {
        val mid = Color(0xFF808080)
        val swatches = listOf(CoverSwatch(mid, 500), CoverSwatch(Color(0xFF858585), 400), CoverSwatch(Color(0xFFD8D8D8), 300), CoverSwatch(Color(0xFF303030), 200))
        assertEquals(listOf(Color(0xFFD8D8D8), Color(0xFF303030)), coverOthers(swatches, mid))
    }

    @Test fun aGreyPhotoWithABlueTintGivesANearSilverPlayNotSteelBlue() {
        // A dark grey with a little blue, as a black and white photo with blue eyes gives.
        val tinted = Color(0.30f, 0.33f, 0.40f)
        val play = DynamicAccent.of(tinted, Color(0.08f, 0.08f, 0.09f))!!.controls
        assertTrue("chroma ${DynamicAccent.chroma(play)}", DynamicAccent.chroma(play) < 0.2f)
    }
}
