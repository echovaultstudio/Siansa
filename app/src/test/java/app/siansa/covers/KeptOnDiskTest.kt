package app.siansa.covers

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the image loader may keep on disk ([keptOnDisk], used by [KeepRealCovers]). */
class KeptOnDiskTest {
    @Test fun aPictureIsKept() {
        for (code in listOf(200, 206)) assertTrue("$code", keptOnDisk(code))
    }

    /** "Not changed" confirms the picture already kept, so it goes through. */
    @Test fun notChangedKeepsThePictureThereIs() {
        assertTrue(keptOnDisk(304))
    }

    /** A missing cover (404 from Emby or Jellyfin) and the other answers Coil would keep by itself are asked for again. */
    @Test fun aFailureIsNeverKept() {
        for (code in listOf(300, 301, 404, 405, 410, 414, 500, 501, 503)) assertFalse("$code", keptOnDisk(code))
    }
}
