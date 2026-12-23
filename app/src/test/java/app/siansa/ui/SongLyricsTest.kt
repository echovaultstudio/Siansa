package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import app.siansa.data.AppSettings
import app.siansa.data.KeptAnswers
import app.siansa.data.LibraryRepository
import app.siansa.data.LyricLine
import app.siansa.data.Lyrics
import app.siansa.data.Song
import app.siansa.net.MusicSource
import app.siansa.net.SubsonicApi
import app.siansa.offline.DownloadExtras
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The lyrics now playing has of the song that plays, as songs change and the connection comes and goes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SongLyricsTest {
    @get:Rule val compose = createComposeRule()

    private val words = Lyrics(false, listOf(LyricLine(null, "One")))
    private var away = false
    private val server = object : MusicSource by SubsonicApi(OkHttpClient(), settings = { AppSettings() }) {
        override suspend fun lyrics(song: Song): Lyrics? = if (away) throw java.io.IOException("No route to host") else words.takeIf { song.id == "a" || song.id == "here" }
    }
    private val library = LibraryRepository(RuntimeEnvironment.getApplication())
    private val here = Song("here", "Downloaded")
    private val extras = DownloadExtras(library, KeptAnswers(library), server, { mapOf(here.id to here) }, { true }, { true }, { true }, CoroutineScope(Dispatchers.Default))

    @Test fun eachSongHasItsOwnFromItsFirstMoment() {
        var song by mutableStateOf<Song?>(null)
        val seen = mutableListOf<Pair<String?, Load<Lyrics?>>>()
        compose.setContent {
            val lyrics by lyricsState(extras, song)
            (song?.id to lyrics).let { if (seen.lastOrNull() != it) seen += it }
        }
        fun plays(next: Song?): List<Load<Lyrics?>> {
            seen.clear()
            song = next
            // The library answers on a thread of its own, which the page's clock knows nothing of.
            val until = System.currentTimeMillis() + 5_000
            while (seen.lastOrNull()?.second.let { it == null || it is Load.Loading } && System.currentTimeMillis() < until) {
                compose.waitForIdle()
                Thread.sleep(10)
            }
            return seen.filter { it.first == next?.id }.map { it.second }
        }
        compose.waitForIdle()
        assertEquals("Nothing plays", listOf(null to Load.Ok(null)), seen)
        assertEquals(listOf(Load.Loading, Load.Ok(words)), plays(Song("a", "With lyrics")))
        assertEquals("Not the last song's for a moment", listOf(Load.Loading, Load.Ok(null)), plays(Song("b", "Without")))
        assertEquals(listOf(Load.Loading, Load.Ok(words)), plays(here))
        away = true
        assertEquals(listOf(Load.Loading, Load.Err("No route to host")), plays(Song("a", "With lyrics")))
        assertEquals("On the phone with its file", listOf(Load.Loading, Load.Ok(words)), plays(here))
    }
}
