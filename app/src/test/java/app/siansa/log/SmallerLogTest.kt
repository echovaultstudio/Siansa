package app.siansa.log

import app.siansa.covers.CoversMissing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * A log that isn't all requests (the owner, 30 Nov: "these logs are huge even though I just switched them on"):
 * pictures are counted, and the cover download doesn't ask each run for the pictures the server has none of.
 */
class SmallerLogTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun picturesAreToldFromOtherRequests() {
        // Navidrome, Emby and Jellyfin, Audiobookshelf.
        assertTrue(RequestTally.isPicture("/rest/getCoverArt"))
        assertTrue(RequestTally.isPicture("/rest/getCoverArt.view?id=al-1"))
        assertTrue(RequestTally.isPicture("/Items/abc/Images/Primary"))
        assertTrue(RequestTally.isPicture("/api/items/li_1/cover"))
        assertFalse(RequestTally.isPicture("/rest/getAlbumList2"))
        assertFalse(RequestTally.isPicture("/api/me/items-in-progress"))
    }

    @Test fun picturesAreCountedIntoOneLine() {
        RequestTally.take(0)
        // Nothing is written for ten seconds of pictures, then one line with how many.
        repeat(900) { RequestTally.add(ms = 20L + it % 7, local = it % 3 == 0, now = 1_000L + it) }
        val line = RequestTally.take(now = 1_000L + RequestTally.EVERY_MS)
        assertEquals("900 pictures asked for in 10s (300 from the phone) · slowest 26ms", line)
        // Counted from nothing again.
        assertNull(RequestTally.take(now = 30_000))
        assertEquals("1 picture asked for in 1s · slowest 5ms", RequestTally.line(1, 0, 5, 300))
    }

    @Test fun aPictureTheServerHasNoneOfIsAskedForAgainAfterAWeek() {
        val file = File(folder.root, "covers-missing.txt")
        val monday = CoversMissing(file, today = 100)
        assertFalse(monday.waits("ar-1"))
        monday.none("ar-1")
        monday.none("dc-7")
        monday.none("al-2")
        // Its picture came after all: asked for as any other.
        monday.came("al-2")
        monday.save()

        // The next days' runs don't ask the server for them.
        val thursday = CoversMissing(file, today = 103)
        assertTrue(thursday.waits("ar-1"))
        assertTrue(thursday.waits("dc-7"))
        assertFalse(thursday.waits("al-2"))
        assertEquals(2, thursday.size)
        // Still none on Thursday: the week counts from the first asking.
        thursday.none("ar-1")
        thursday.save()

        // A week on they're asked for again.
        val nextMonday = CoversMissing(file, today = 100 + CoversMissing.AGAIN_DAYS)
        assertFalse(nextMonday.waits("ar-1"))
        assertEquals(0, nextMonday.size)
        assertTrue(CoversMissing.waits(day = 100, today = 106))
        assertFalse(CoversMissing.waits(day = 100, today = 107))
        // A phone whose clock went back: asked again.
        assertFalse(CoversMissing.waits(day = 100, today = 99))
    }
}
