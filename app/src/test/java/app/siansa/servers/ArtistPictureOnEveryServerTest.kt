package app.siansa.servers

import android.app.Application
import app.siansa.covers.StandIns
import app.siansa.ui.ArtistPicture
import app.siansa.ui.findArtistPicture
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What an artist's page shows at its top, from each server's own answers: a photo, a release's cover, or neither. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ArtistPictureOnEveryServerTest {
    @get:Rule val folder = TemporaryFolder()

    @Before @After fun forgetStandIns() = StandIns.forget()

    private var pauses = 0
    private var releasesAsked = 0

    /** Runs [check] with each server's covers, of which it has [has]. */
    private fun onEvery(vararg has: String, check: suspend (server: TestServer, covers: CoversOfAServer) -> Unit) = runBlocking {
        for (server in EveryServer.all) {
            StandIns.forget()
            pauses = 0
            releasesAsked = 0
            check(server, CoversOfAServer(RuntimeEnvironment.getApplication(), server, folder.newFolder()).also { it.has += has })
        }
    }

    private suspend fun CoversOfAServer.find(photo: String?, vararg releases: String, photoFinal: Boolean = true) =
        findArtistPicture(photo, { releasesAsked++; releases.toList() }, photoFinal, pause = { pauses++ }, load = ::load)

    @Test fun theirPhoto() = onEvery("artist", "first") { server, covers ->
        assertEquals("$server", ArtistPicture.Photo, covers.find("artist", "first"))
        assertEquals("$server", listOf("artist"), covers.asked)
        assertEquals("$server: a photo doesn't wait for the releases", 0, releasesAsked)
    }

    @Test fun aReleasesCoverWhenThereIsNoPhoto() = onEvery("second") { server, covers ->
        assertEquals("$server", ArtistPicture.Release("second"), covers.find("artist", "first", "second"))
        assertEquals("$server: an answer is taken at once", 0, pauses)
    }

    @Test fun nothingYetWhileThePhotoIsLookedUp() = onEvery("first") { server, covers ->
        assertNull("$server", covers.find("artist", "first", photoFinal = false))
    }

    @Test fun theThemesColourWithNeither() = onEvery { server, covers ->
        assertEquals("$server", ArtistPicture.None, covers.find("artist", "first", "second"))
        assertEquals("$server", ArtistPicture.None, covers.find(null))
    }

    @Test fun aPhotoThatFailedOnceIsStillFound() = onEvery("artist", "first") { server, covers ->
        covers.fails["artist"] = 1
        assertEquals("$server", ArtistPicture.Photo, covers.find("artist", "first"))
        assertEquals("$server", 1, pauses)
    }

    @Test fun aPhotoThatKeepsFailingGivesWayToARelease() = onEvery("artist", "first") { server, covers ->
        covers.fails["artist"] = 2
        assertEquals("$server", ArtistPicture.Release("first"), covers.find("artist", "first"))
        assertEquals("$server", listOf("artist", "artist", "first"), covers.asked)
    }
}
