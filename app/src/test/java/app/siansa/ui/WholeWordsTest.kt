package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Tile titles keep whole words, shrinking a little when one doesn't fit (issue #697). */
class WholeWordsTest {
    /** A pretend font: each letter is 10 px wide at full size. */
    private fun widest(words: List<String>) = { scale: Float -> (words.maxOf { it.length } * 10 * scale).toInt() }
    private fun lines(text: String, width: Int) = { scale: Float ->
        var lines = 1
        var used = 0
        for (w in text.split(" ")) {
            val need = (w.length * 10 * scale).toInt()
            if (used > 0 && used + 5 + need > width) { lines++; used = need } else used += if (used == 0) need else 5 + need
        }
        lines
    }

    @Test fun aWordThatFitsKeepsTheFullSize() {
        assertEquals(1f, wholeWordsScale(widest(listOf("Workout")), lines("Workout", 120), width = 120, maxLines = 3), 0.001f)
    }

    @Test fun aWordWiderThanTheTileShrinksInsteadOfBreaking() {
        // "Melancholy" is 100 px at full size; the tile has 90.
        val scale = wholeWordsScale(widest(listOf("Melancholy")), lines("Melancholy", 90), width = 90, maxLines = 3)
        assertEquals(0.9f, scale, 0.001f)
    }

    @Test fun tooManyLinesShrinksToo() {
        val text = "Rainy Window Early Hours"
        val scale = wholeWordsScale(widest(text.split(" ")), lines(text, 110), width = 110, maxLines = 2)
        assertEquals(true, scale < 1f)
        assertEquals(true, lines(text, 110)(scale) <= 2)
    }

    @Test fun aWordThatCantFitEvenSmallKeepsTheFloor() {
        assertEquals(MIN_TITLE_SCALE, wholeWordsScale({ 10_000 }, { 1 }, width = 50, maxLines = 1), 0.001f)
    }

    @Test fun aLongWordOnASmallTileShrinksPastTheFloorRatherThanBreaking() {
        // "Contemporary Jazz" (120 px for its longest word at full size) on a 64 px tile: whole only below 0.6.
        val text = "Contemporary Jazz"
        val scale = wholeWordsScale(widest(text.split(" ")), lines(text, 64), width = 64, maxLines = 3)
        assertEquals(true, scale < MIN_TITLE_SCALE)
        assertEquals(true, scale >= WORD_FLOOR_SCALE)
        assertEquals(true, widest(text.split(" "))(scale) <= 64)
    }

    @Test fun shortWordsStayWithTheirNeighbours() {
        // and "Drum n / Bass" on the pictures.
        val nb = '\u00A0'
        assertEquals("Easy Drum${nb}n${nb}Bass", keepTogether("Easy Drum n Bass"))
        assertEquals("New for${nb}you", keepTogether("New for you"))
        assertEquals("Rock${nb}&${nb}Roll", keepTogether("Rock & Roll"))
        assertEquals("On${nb}repeat", keepTogether("On repeat"))
        assertEquals("Hushed Alternative Rock", keepTogether("Hushed Alternative Rock"))
        assertEquals("Rediscover", keepTogether("Rediscover"))
    }

    @Test fun piecesHeldTogetherAreMeasuredWhole() {
        // On a phone \s matched the no-break space, so "On repeat" was measured as "On" and "repeat" and broke inside
        // a word ("On re / peat").
        assertEquals(listOf("On\u00A0repeat"), words(keepTogether("On repeat")))
        assertEquals(listOf("Easy", "Drum\u00A0n\u00A0Bass"), words(keepTogether("Easy Drum n Bass")))
    }

    @Test fun aLinesShortPartsStayWhole() {
        assertEquals("Andy\u00A0Weir · 16\u00A0h\u00A010\u00A0min · 6\u00A0h\u00A0left", keepParts("Andy Weir · 16 h 10 min · 6 h left"))
        // A long part can break, or the line would.
        assertEquals("Unbelievably Long Artist Name · 11\u00A0songs", keepParts("Unbelievably Long Artist Name · 11 songs"))
    }
}
