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
}
