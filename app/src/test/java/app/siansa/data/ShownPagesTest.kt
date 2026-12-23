package app.siansa.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What pages showed last, for their first frame when they're opened again. */
class ShownPagesTest {
    private var version = 1

    @Test fun aPageOpenedAgainHasEachOfItsParts() {
        val pages = ShownPages({ version })
        assertNull(pages.of<String>("artist/1", "page"))
        pages.keep("artist/1", "page", "Karnivool")
        pages.keep("artist/1", "top", listOf("All I Know"))
        pages.keep("album/1", "page", "Sound Awake")
        assertEquals("Karnivool", pages.of<String>("artist/1", "page"))
        assertEquals(listOf("All I Know"), pages.of<List<String>>("artist/1", "top"))
        assertEquals("Sound Awake", pages.of<String>("album/1", "page"))
        assertNull(pages.of<String>("album/1", "top"))
    }

    @Test fun whatItShowsNowTakesThePlaceOfWhatItShowed() {
        val pages = ShownPages()
        pages.keep("album/1", "pick up", "Continue from 3")
        pages.keep("album/1", "pick up", "Continue from 5")
        assertEquals("Continue from 5", pages.of<String>("album/1", "pick up"))
        pages.keep("album/1", "pick up", null)
        assertNull("Nothing any more", pages.of<String>("album/1", "pick up"))
    }

    @Test fun afterASyncPagesStartAfresh() {
        val pages = ShownPages({ version })
        pages.keep("album/1", "page", "Asymmetry")
        pages.keep("album/1", "songs", 14)
        version = 2
        assertNull(pages.of<String>("album/1", "page"))
        pages.keep("album/1", "page", "Asymmetry (Deluxe)")
        assertEquals("Asymmetry (Deluxe)", pages.of<String>("album/1", "page"))
        assertNull("Nothing of before the sync comes back with it", pages.of<Int>("album/1", "songs"))
    }

    @Test fun onlyThePagesLastOpenedAreKept() {
        val pages = ShownPages(most = 2)
        pages.keep("1", "page", "one")
        pages.keep("2", "page", "two")
        pages.of<String>("1", "page")  // opened again: the last one now
        pages.keep("3", "page", "three")
        assertEquals("one", pages.of<String>("1", "page"))
        assertNull(pages.of<String>("2", "page"))
        assertEquals("three", pages.of<String>("3", "page"))
    }
}
