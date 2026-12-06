package app.siansa.mix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Issue #1516: a live or remastered version of a song is the same song for a mix and Keep playing. */
class SongVersionsTest {
    @Test fun versionsOfASongAreTheSong() {
        for (t in listOf(
            "Aozora (Live)", "Aozora [Live at Wembley 2014]", "Aozora - Live", "Aozora – Live in Perth",
            "Aozora (2011 Remaster)", "Aozora - Remastered 2011", "Aozora (Acoustic)", "Aozora (Demo)",
            "Aozora (Radio Edit)", "Aozora (Album Version)", "Aozora (Live) [Remastered]", "AOZORA",
        )) assertEquals(t, "aozora", SongVersions.title(t))
    }

    @Test fun aRemixAndTitlesThatOnlySayLiveStayTheirOwn() {
        assertEquals("aozora (remix)", SongVersions.title("Aozora (Remix)"))
        assertEquals("live and let die", SongVersions.title("Live and Let Die"))
        assertEquals("eat you alive", SongVersions.title("Eat You Alive"))
        assertEquals("(live)", SongVersions.title("(Live)"))
    }

    @Test fun theSameTitleByAnotherArtistIsAnotherSong() {
        assertEquals(SongVersions.key("Aozora (Live)", "Karnivool"), SongVersions.key("Aozora", "karnivool"))
        assertNotEquals(SongVersions.key("Hurt", "Johnny Cash"), SongVersions.key("Hurt (Live)", "Nine Inch Nails"))
    }

    @Test fun inADjMixARemixIsTheSameSongAgain() {
        // The owner, 5 Dec: "Free" then "Free (Hoax Remix)" in one mix.
        assertEquals("free", SongVersions.root("Free"))
        assertEquals("free", SongVersions.root("Free (Hoax Remix)"))
        assertEquals("free", SongVersions.root("Free - VIP"))
        assertEquals("lunar eclipse", SongVersions.root("Lunar Eclipse (Alix Perez Remix) [Mixed]"))
        assertEquals("a title that's only brackets stays", "(intro)", SongVersions.root("(Intro)"))
        assertNotEquals(SongVersions.root("Free"), SongVersions.root("Freedom"))
    }
}
