package app.siansa.offline

import android.app.Application
import app.siansa.data.AnswerKind
import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.KeptAnswers
import app.siansa.data.LibraryRepository
import app.siansa.data.LyricLine
import app.siansa.data.LyricWord
import app.siansa.data.Lyrics
import app.siansa.data.Song
import app.siansa.net.MusicSource
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Downloaded songs' lyrics, loudness and beats, kept with them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DownloadExtrasTest {
    private lateinit var library: LibraryRepository
    private lateinit var kept: KeptAnswers
    private var now = 1_000_000_000_000L
    private val day = 24 * 3_600_000L
    private val sung = Lyrics(true, listOf(LyricLine(1_000, "One two", listOf(LyricWord(1_000, "One "), LyricWord(1_400, "two"))), LyricLine(3_000, "Three")))

    private val here = LinkedHashMap<String, Song>()
    /** Whether the list of downloads has been read. */
    private var read = true
    private var lyricsOn = true
    private var mayFetch = true
    /** What Siansa Beats knows; null while it's away. */
    private var measured: List<String>? = emptyList()
    private val measuresAsked = mutableListOf<List<String>>()

    /** A music server with [words] for its songs, and none for the others; out of reach once [words] is null. */
    private inner class Server(var words: Map<String, Lyrics>?) : MusicSource by SubsonicApi(OkHttpClient(), settings = { AppSettings() }) {
        val asked = mutableListOf<String>()
        var wait: CompletableDeferred<Unit>? = null
        override suspend fun lyrics(song: Song): Lyrics? {
            synchronized(asked) { asked += song.id }
            wait?.await()
            return (words ?: throw java.io.IOException("No route to host"))[song.id]
        }
    }

    private val server = Server(mapOf("a" to sung))

    private fun profile(id: String) = AppJson.parseToJsonElement("""{"track_id":"$id","ref_lufs":-9.5}""") as JsonObject

    /** The extras of [here], working in [scope], with a Siansa Beats that measured [measured]. */
    private fun extras(scope: CoroutineScope): DownloadExtras {
        lateinit var made: DownloadExtras
        made = DownloadExtras(library, kept, server, { if (read) here.toMap() else null }, { lyricsOn }, { mayFetch }, { ids ->
            measuresAsked += ids
            measured?.let { known -> made.keepMeasures(ids.associateWith { id -> if (id in known) profile(id) else null }, now) } != null
        }, scope)
        return made
    }

    private suspend fun lyricsKept() = library.answerIds(AnswerKind.LYRICS)
    private suspend fun measuresKept() = library.answers(AnswerKind.MEASURES).filter { it.value.length > 2 }.map { it.id }.toSet()

    @Before fun open() {
        library = LibraryRepository(RuntimeEnvironment.getApplication())
        kept = KeptAnswers(library) { now }
        listOf("a", "b").forEach { here[it] = Song(it, "Song $it") }
    }

    @Test fun aDownloadedSongHasItsLyricsAndMeasuresWithoutAConnection() = runBlocking {
        measured = listOf("a", "b")
        val extras = extras(this)
        extras.catchUp("downloaded")
        extras.settled()
        assertEquals(setOf("a", "b"), lyricsKept())
        assertEquals(setOf("a", "b"), measuresKept())
        server.words = null
        assertEquals("Every word with its time", listOf(sung), extras.lyricsOf(here.getValue("a")).toList())
        assertEquals("That it has none is known too", listOf(null), extras.lyricsOf(here.getValue("b")).toList())
        assertEquals(listOf(profile("a") to now), extras.measures(listOf("a", "gone")))
        // Nothing is asked for twice, and what goes with a download isn't tidied away.
        now += 6 * day
        val before = server.asked.size to measuresAsked.size
        kept.tidy()
        extras.catchUp("at the start")
        extras.settled()
        assertEquals(before, server.asked.size to measuresAsked.size)
        now += 200 * day
        kept.tidy()
        assertEquals(setOf("a", "b"), lyricsKept())
        assertEquals(setOf("a", "b"), measuresKept())
    }

    @Test fun anotherSongsLyricsAreTheServersAndNotKept() = runBlocking {
        val other = Song("other", "Not downloaded")
        server.words = mapOf("other" to sung)
        val extras = extras(this)
        assertEquals(listOf(sung), extras.lyricsOf(other).toList())
        extras.keepMeasures(mapOf("other" to profile("other")), now)
        assertEquals(emptySet<String>(), lyricsKept() + measuresKept())
        server.words = null
        assertEquals("No route to host", runCatching { extras.lyricsOf(other).toList() }.exceptionOrNull()?.message)
    }

    @Test fun keptLyricsShowFirstAndAreAskedForAgainAfterADay() = runBlocking {
        val song = here.getValue("a")
        val extras = extras(this)
        extras.lyricsOf(song).toList()
        extras.lyricsOf(song).toList()
        assertEquals("Kept as they're shown, and not asked for again the same day", listOf("a"), server.asked)
        now += day + 1
        assertEquals("The same ones once", listOf(sung), extras.lyricsOf(song).toList())
        assertEquals(2, server.asked.size)
        now += day + 1
        val better = sung.copy(synced = false)
        server.words = mapOf("a" to better)
        assertEquals(listOf(sung, better), extras.lyricsOf(song).toList())
        assertEquals(listOf(better), extras.lyricsOf(song).toList())
        now += day + 1
        server.words = null
        assertEquals("Out of reach: those kept", listOf(better), extras.lyricsOf(song).toList())
    }

    @Test fun whatIsKeptGoesWithTheDownload() = runBlocking {
        measured = listOf("a", "b")
        val extras = extras(this)
        extras.catchUp("downloaded")
        extras.settled()
        here -= "a"
        extras.forget(listOf("a"))
        assertEquals(setOf("b"), lyricsKept())
        assertEquals(setOf("b"), measuresKept())
        // One that went while the app wasn't looking.
        here -= "b"
        here["c"] = Song("c", "Song c")
        extras.catchUp("at the start")
        extras.settled()
        assertEquals(setOf("c"), lyricsKept())
        assertEquals(emptySet<String>(), measuresKept())
    }

    @Test fun lyricsTurnedOffGoAndComeBackOnceTheyAreOn() = runBlocking {
        measured = listOf("a")
        val extras = extras(this)
        extras.catchUp("downloaded")
        extras.settled()
        lyricsOn = false
        extras.catchUp("lyrics turned off")
        extras.settled()
        assertEquals(emptySet<String>(), lyricsKept())
        assertEquals("How it sounds stays", setOf("a"), measuresKept())
        assertEquals("Shown from the server, and not kept", listOf(sung), extras.lyricsOf(here.getValue("a")).toList())
        assertEquals(emptySet<String>(), lyricsKept())
        lyricsOn = true
        extras.catchUp("lyrics turned on")
        extras.settled()
        assertEquals(setOf("a", "b"), lyricsKept())
    }

    @Test fun nothingIsFetchedWhereDownloadsMayNotBe() = runBlocking {
        mayFetch = false
        val extras = extras(this)
        extras.catchUp("at the start")
        extras.settled()
        assertEquals(emptyList<String>(), server.asked)
        assertEquals(emptyList<List<String>>(), measuresAsked)
    }

    @Test fun aServiceThatIsAwayIsAskedAtTheNextStart() = runBlocking {
        server.words = null
        measured = null
        val extras = extras(this)
        extras.catchUp("downloaded")
        extras.settled()
        assertEquals(emptySet<String>(), lyricsKept() + measuresKept())
        server.words = mapOf("a" to sung)
        measured = listOf("a")
        extras.catchUp("at the start")
        extras.settled()
        assertEquals(setOf("a", "b"), lyricsKept())
        assertEquals(setOf("a"), measuresKept())
        // One Siansa Beats didn't have yet is asked for again the next day, and one it had once a week.
        val before = measuresAsked.size
        extras.catchUp("downloaded")
        extras.settled()
        assertEquals(before, measuresAsked.size)
        assertEquals("Not one with nothing in it", listOf(profile("a")), extras.measures(listOf("a", "b")).map { it.first })
        now += day + 1
        extras.catchUp("at the start")
        extras.settled()
        assertEquals(listOf("b"), measuresAsked.last())
        now += 8 * day
        measured = listOf("b")
        extras.catchUp("at the start")
        extras.settled()
        assertEquals(listOf("a", "b"), measuresAsked.last())
        assertEquals("What was measured before stays", setOf("a", "b"), measuresKept())
    }

    @Test fun nothingGoesBeforeTheListOfDownloadsHasBeenRead() = runBlocking {
        measured = listOf("a", "b")
        val extras = extras(this)
        extras.catchUp("downloaded")
        extras.settled()
        read = false
        extras.catchUp("at the start")
        extras.settled()
        assertEquals(setOf("a", "b"), lyricsKept())
        assertEquals(setOf("a", "b"), measuresKept())
        // Nor when that list couldn't be read, and has nothing in it.
        read = true
        val before = here.toMap()
        here.clear()
        extras.catchUp("at the start")
        extras.settled()
        assertEquals(setOf("a", "b"), lyricsKept())
        here += before
        extras.keepMeasures(mapOf("a" to null), now)
        assertEquals(listOf(profile("a")), extras.measures(listOf("a")).map { it.first })
    }

    @Test fun songsDownloadedMeanwhileAreNotMissed() = runBlocking {
        val extras = extras(this)
        val answer = CompletableDeferred<Unit>()
        server.wait = answer
        extras.catchUp("downloaded")
        while (server.asked.isEmpty()) kotlinx.coroutines.delay(5)
        here["c"] = Song("c", "Song c")
        extras.catchUp("downloaded")
        assertNull("Not until those before it are there", server.asked.find { it == "c" })
        answer.complete(Unit)
        extras.settled()
        assertEquals(setOf("a", "b", "c"), lyricsKept())
    }
}
