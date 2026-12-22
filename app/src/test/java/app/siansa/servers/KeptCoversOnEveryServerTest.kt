package app.siansa.servers

import android.app.Application
import app.siansa.covers.StandIns
import coil3.request.SuccessResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What stays on the phone of each server's answers to a cover: its picture, never that there was none. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class KeptCoversOnEveryServerTest {
    @get:Rule val folder = TemporaryFolder()

    @Before @After fun forgetStandIns() = StandIns.forget()

    private fun onEvery(check: suspend (server: TestServer, covers: CoversOfAServer) -> Unit) = runBlocking {
        for (server in EveryServer.all) {
            StandIns.forget()
            check(server, CoversOfAServer(RuntimeEnvironment.getApplication(), server, folder.newFolder()))
        }
    }

    @Test fun aCoverAddedLaterShowsAndIsKept() = onEvery { server, covers ->
        covers.load("cover")
        assertEquals("$server: asked for", 1, covers.asked.size)
        covers.has += "cover"
        assertTrue("$server: the picture shows", covers.load("cover") is SuccessResult)
        assertEquals("$server: asked for again", 2, covers.asked.size)
        assertTrue("$server: the kept picture shows", covers.load("cover") is SuccessResult)
        assertEquals("$server: kept, so not asked for", 2, covers.asked.size)
    }

    @Test fun aServersErrorIsNotKeptEither() = onEvery { server, covers ->
        covers.has += "cover"
        covers.fails["cover"] = 1
        covers.load("cover")
        assertTrue("$server", covers.load("cover") is SuccessResult)
        assertEquals("$server", 2, covers.asked.size)
    }
}
