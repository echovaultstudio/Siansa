package app.siansa

import app.siansa.mix.SuggestedArtist
import app.siansa.ui.artistFacts
import app.siansa.ui.shortCount
import app.siansa.ui.similarToText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** "Artists you might like": how a suggested artist is said (Siansa Beats finds them, issue #1610). */
class ArtistSuggestionsTest {
    @Test fun factsAndReasonsReadPlainly() {
        assertEquals("12 albums · 1.2M fans on Deezer", artistFacts(SuggestedArtist("X", "p", albums = 12, fans = 1_234_567)))
        assertEquals("1 album on Deezer", artistFacts(SuggestedArtist("X", "p", albums = 1)))
        assertNull(artistFacts(SuggestedArtist("X", "p")))
        assertNull(similarToText(emptyList()))
        assertEquals("Similar to A", similarToText(listOf("A")))
        assertEquals("Similar to A and B", similarToText(listOf("A", "B")))
        assertEquals("Similar to A, B and C", similarToText(listOf("A", "B", "C", "D")))
        assertEquals("950", shortCount(950))
        assertEquals("1.2K", shortCount(1_234))
        assertEquals("35K", shortCount(35_400))
        assertEquals("2M", shortCount(2_000_000))
    }
}
