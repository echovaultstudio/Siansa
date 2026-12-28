package app.siansa.playback

import android.app.Application
import app.siansa.data.Book
import app.siansa.data.Chapter
import app.siansa.playback.TestPhone.Companion.songs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** An audiobook of three files and three chapters, heard through the real playback service. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [TestSoundCard::class], instrumentedPackages = ["androidx.media3.common.util", "androidx.media3.exoplayer.audio"])
class BookPlaysTest {
    private lateinit var phone: TestPhone
    private val server get() = phone.server
    private val books get() = phone.graph.bookPlayer
    private val sec get() = books.state.value.positionSec

    // Its chapters don't begin where its files do: at 0, 15 and 45 of 60 seconds.
    private val book = Book(
        id = "b1", title = "The Tide Keeper", durationSec = 60,
        chapters = listOf(0.0 to 15.0, 15.0 to 45.0, 45.0 to 60.0).mapIndexed { i, (from, to) -> Chapter(i, "Chapter ${i + 1}", from, to) },
    )

    @Before fun start() {
        phone = TestPhone(RuntimeEnvironment.getApplication())
        phone.graph.settings.save(phone.graph.settings.current.copy(audiobookshelfUrl = server.address, audiobookshelfToken = "t"))
    }

    @After fun close() = phone.close()

    /** The book is heard: its place moves on. */
    private fun heard() {
        phone.waitFor("the book to load") { books.state.value.playing && !books.state.value.buffering }
        val from = sec
        phone.waitFor("the book to be heard") { sec > from + 1 }
    }

    private fun play(fromSec: Double? = null) {
        books.play(book, fromSec)
        heard()
    }

    private fun near(what: String, expected: Double, actual: Double?) = assertEquals(what, expected, actual ?: -1.0, 3.0)

    @Test fun itsFilesPlayOnAsOneAndItEndsFinished() {
        play()
        phone.waitFor("the second file") { sec > 22 }
        assertTrue(books.state.value.playing)
        phone.waitFor("the end", seconds = 60) { "b1" in server.finished }
        assertFalse(books.state.value.playing)
        assertEquals(listOf("file b1 1", "file b1 2", "file b1 3"), server.asked.filter { it.startsWith("file") }.distinct())
    }

    @Test fun itCarriesOnWhereTheListenerWasInTheRightFile() {
        server.places["b1"] = 50.0
        play()
        near("starts", 51.0, sec)
        assertEquals("file b1 3", server.asked.first { it.startsWith("file") })
    }

    @Test fun pausingSavesThePlace() {
        play(30.0)
        books.togglePlay()
        phone.waitFor("the pause to be saved") { !books.state.value.playing && (server.places["b1"] ?: 0.0) > 30 }
        near("saved", sec, server.places["b1"])
        val at = sec
        phone.pass(5.0)
        near("stays", at, sec)
        books.togglePlay()
        heard()
        near("goes on from there", at + 1, sec)
    }

    @Test fun chaptersAreJumpedToAcrossFiles() {
        play(5.0)
        books.nextChapter()
        books.nextChapter()
        heard()
        near("the third chapter", 46.0, sec)
        books.previousChapter()
        heard()
        near("the second chapter", 16.0, sec)
    }

    @Test fun atTheEndOfTheChapterItStopsForTheNight() {
        play(8.0)
        books.toggleSleepAtChapterEnd()
        phone.waitFor("the pause") { !books.state.value.playing }
        near("where the chapter ended", 15.0, sec)
        assertFalse("off again", books.sleepAtChapterEnd)
        phone.pass(5.0)
        near("stays", 15.0, sec)
    }

    @Test fun musicAndABookNeverPlayAtOnce() {
        phone.music.play(songs("a", "b", seconds = 20))
        phone.waitFor("a") { phone.playing == "a" }
        play()
        assertEquals(null, phone.playing)
        phone.music.togglePlay()
        phone.waitFor("a again") { phone.playing == "a" }
        phone.waitFor("the book to stop") { !books.state.value.playing }
    }

    @Test fun twiceTheSpeedIsHeardAndKeptForTheBook() {
        play()
        books.setSpeed(2f)
        phone.pass(1.0)
        val from = sec
        phone.pass(5.0)
        near("ten seconds of the book in five", from + 10, sec)
        books.stop()
        play(0.0)
        assertEquals(2f, books.state.value.speed)
    }

    @Test fun aDownloadedBookPlaysFromThePhone() {
        runBlocking(Dispatchers.IO) { phone.graph.bookDownloads.download(book) }
        server.asked.clear()
        play()
        phone.waitFor("the second file") { sec > 22 }
        assertEquals(emptyList<String>(), server.asked.filter { it.startsWith("file") })
    }

    private fun downloaded(place: Double = 0.0) {
        server.places["b1"] = place
        runBlocking(Dispatchers.IO) { phone.graph.bookDownloads.download(book) }
    }

    @Test fun aDownloadedBookPlaysWithoutAConnectionFromWhereTheListenerWas() {
        downloaded()
        play(30.0)
        books.stop()
        phone.waitFor("the stop to be saved") { (server.places["b1"] ?: 0.0) > 30 }
        phone.flightMode(true)
        play()
        near("starts", 32.0, sec)
        phone.waitFor("the next file") { sec > 42 }
        assertTrue(books.state.value.playing)
    }

    @Test fun whereItGotToWithoutAConnectionIsSentOnceThereIsOne() {
        downloaded(place = 5.0)
        phone.flightMode(true)
        play(30.0)
        books.stop()
        phone.pass(1.0)
        assertEquals(5.0, server.places["b1"])
        phone.flightMode(false)
        phone.waitFor("the place to be sent") { (server.places["b1"] ?: 0.0) > 30 }
    }

    @Test fun pausedWithoutAConnectionItsPlaceIsSentTooOnceThereIsOne() {
        downloaded(place = 5.0)
        phone.flightMode(true)
        play(30.0)
        books.togglePlay()
        phone.waitFor("the pause") { !books.state.value.playing }
        phone.pass(1.0)
        phone.flightMode(false)
        phone.waitFor("the place to be sent") { (server.places["b1"] ?: 0.0) > 30 }
    }

    @Test fun finishedWithoutAConnectionItIsMarkedFinishedOnceThereIsOne() {
        downloaded()
        phone.flightMode(true)
        play(55.0)
        phone.waitFor("the end") { !books.state.value.playing }
        books.stop()
        phone.pass(1.0)
        phone.flightMode(false)
        phone.waitFor("it to be finished") { "b1" in server.finished }
    }

    @Test fun listenedOnElsewhereAfterwardsThatPlaceStays() {
        downloaded(place = 5.0)
        phone.flightMode(true)
        play(20.0)
        books.stop()
        phone.pass(1.0)
        server.places["b1"] = 50.0
        server.listenedAt = Long.MAX_VALUE
        phone.flightMode(false)
        phone.waitFor("the server to be reached") { !phone.graph.connection.current.offline }
        phone.waitFor("its place to be read") { phone.graph.bookPlaces.waitingFor("b1") == null }
        assertEquals(50.0, server.places["b1"])
        play()
        near("starts", 51.0, sec)
    }

    @Test fun leftPausedWithoutAConnectionANewerPlaceElsewhereStays() {
        downloaded(place = 5.0)
        phone.flightMode(true)
        play()
        books.togglePlay()
        phone.waitFor("the pause") { !books.state.value.playing }
        phone.pass(1.0)
        server.places["b1"] = 50.0
        server.listenedAt = Long.MAX_VALUE
        val asked = server.placesAsked
        phone.flightMode(false)
        phone.waitFor("the server to be asked") { server.placesAsked > asked }
        phone.pass(2.0)
        assertEquals(50.0, server.places["b1"])
    }

    /** The server had moved, but before this phone went on: just after a start that isn't a reason to go back. */
    @Test fun startedAgainWithoutAConnectionAnOlderPlaceElsewhereDoesntWin() {
        downloaded(place = 5.0)
        phone.flightMode(true)
        play(30.0)
        books.stop()
        phone.pass(1.0)
        server.places["b1"] = 15.0
        server.listenedAt = 1
        play()
        val asked = server.placesAsked
        server.silent = true
        phone.flightMode(false)
        books.togglePlay()
        phone.waitFor("the server to be asked") { server.placesAsked > asked }
        phone.waitFor("its own place to be sent") { (server.places["b1"] ?: 0.0) > 30 }
        assertTrue("at $sec s", sec > 30)
        server.silent = false
    }

    @Test fun anotherBookStartedWithoutAConnectionTheFirstOnesPlaceIsKept() {
        downloaded()
        val second = book.copy(id = "b2", title = "Salt and Lanterns")
        runBlocking(Dispatchers.IO) { phone.graph.bookDownloads.download(second) }
        phone.flightMode(true)
        play(10.0)
        phone.pass(4.0)
        val at = sec
        books.play(second, null)
        heard()
        near("kept", at, phone.graph.bookPlaces.waitingFor("b1")?.currentSec)
    }

    @Test fun aServerThatDoesntAnswerDoesntHoldADownloadedBookUp() {
        downloaded()
        server.silent = true
        books.play(book, 10.0)
        val until = System.nanoTime() + 15_000_000_000
        while (sec < 12 && System.nanoTime() < until) phone.pass(0.1)
        server.silent = false
        assertTrue("at $sec s", sec >= 12)
    }

    @Test fun aBookThatIsntOnThePhoneSaysTheServerCantBeReached() {
        phone.flightMode(true)
        val said = mutableListOf<String>()
        val listening = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined).launch { phone.music.notices.collect { said += "$it" } }
        books.play(book, null)
        phone.waitFor("the book to give up") { books.state.value.book == null }
        phone.waitFor("it to be said") { said.any { "Can't reach Audiobookshelf" in it } }
        listening.cancel()
    }
}
