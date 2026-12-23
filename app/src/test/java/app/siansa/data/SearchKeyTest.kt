package app.siansa.data

import java.text.Normalizer
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How names are compared ([normalizeKey]), and what a song is searched by ([SearchKey]). */
class SearchKeyTest {
    /** What a name's key is, said with patterns: the library's names are kept as this made them. */
    private fun byPatterns(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    @Test fun aNamesKeyHasItsLettersAndNumbersOnly() {
        assertEquals("deja vu", normalizeKey("  Déjà  Vu! "))
        assertEquals("i m looking through you", normalizeKey("I'm Looking Through You"))
        assertEquals("ac dc", normalizeKey("AC/DC"))
        assertEquals("東京 事変", normalizeKey("東京・事変"))
        assertEquals("", normalizeKey("???"))
    }

    @Test fun everyCharacterCountsAsItDid() {
        for (c in 0..0x2FFFF) {
            if (c in 0xD800..0xDFFF) continue
            val text = "a" + String(Character.toChars(c)) + "B"
            assertEquals("U+%04X".format(c), byPatterns(text), normalizeKey(text))
        }
    }

    @Test fun wholeNamesDoToo() {
        val random = kotlin.random.Random(7)
        val some = "abZ09 -'/&•éÉßİıŞşΣσςΟ̈ñあア漢한🎵𝒜①½Ⅳـّ".codePoints().toArray()
        repeat(20_000) {
            val text = String(IntArray(random.nextInt(12)) { some[random.nextInt(some.size)] }.flatMap { Character.toChars(it).toList() }.toCharArray())
            assertEquals(text, byPatterns(text), normalizeKey(text))
        }
    }

    @Test fun aSongsKeyKeepsItsNamesApart() {
        val key = SearchKey.of("I'm Yours", "Jason Mraz & Tom", "We Sing. We Dance.", listOf(ArtistRef("m", "Jason Mraz"), ArtistRef("t", "Tom")))
        assertEquals("imyours|jasonmraztom|wesingwedance|jasonmraz|tom", key)
        assertEquals("imyours|jasonmraztom|wesingwedance", SearchKey.song(key))
        assertEquals("jasonmraztom", SearchKey.artist(key))
        assertEquals("|jasonmraz|tom", SearchKey.credited(key))
        fun finds(query: String) = searchMatches(key, normalizeKey(query).split(' '))
        assertTrue("Words of any of them, with the apostrophe or without", finds("im yours mraz") && finds("I'm yours tom"))
        assertFalse("Not the end of the title with the start of the artist", finds("yoursjason"))
    }

    @Test fun aSongWithNoOneElseOnItHasNoMore() {
        val key = SearchKey.of("One", "", "", emptyList())
        assertEquals("one||", key)
        assertEquals(key, SearchKey.song(key))
        assertEquals("", SearchKey.artist(key))
        assertEquals("", SearchKey.credited(key))
        assertEquals("Two copies are one song", key, SearchKey.song(SearchKey.of("ONE!", "", "", listOf(ArtistRef("a", "A")))))
    }
}
