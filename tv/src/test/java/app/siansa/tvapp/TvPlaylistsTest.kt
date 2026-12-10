package app.siansa.tvapp

import org.junit.Assert.assertTrue
import org.junit.Test

/** Changing playlists on the TV (issue #895), said as the phone says it. */
class TvPlaylistsTest {
    @Test fun removingSaysWhatHappensToIt() {
        // A server's playlist stays on the server; one kept here is gone for good.
        assertTrue("stays on your server" in removeQuestion("Road trip", onPhone = false))
        assertTrue("gone for good" in removeQuestion("Road trip", onPhone = true))
        assertTrue("“Road trip”" in removeQuestion("Road trip", onPhone = false))
    }
}
