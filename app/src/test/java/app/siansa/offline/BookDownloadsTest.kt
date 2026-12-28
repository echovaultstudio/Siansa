package app.siansa.offline

import android.app.Application
import app.siansa.data.AppSettings
import app.siansa.data.Book
import app.siansa.data.Chapter
import app.siansa.net.AudiobookshelfApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A downloaded audiobook is the whole book or none of it, and its files go when it's removed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BookDownloadsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val asked = Collections.synchronizedList(mutableListOf<String>())
    private val book = Book(id = "li_1", title = "The Tide Keeper")

    /** Files Audiobookshelf can't send now. */
    private val broken = Collections.synchronizedSet(mutableSetOf<String>())

    /** What was sent as the file list's session was closed. */
    private val closedWith = Collections.synchronizedList(mutableListOf<String>())

    /** The request that isn't answered until [letGo], and [held] once it was asked. */
    @Volatile private var heldBack = ""
    private val held = CountDownLatch(1)
    private val letGo = CountDownLatch(1)

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val path = chain.request().url.encodedPath
        asked += path
        if (path.endsWith("/close")) closedWith += Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
        if (path == heldBack) { held.countDown(); letGo.await(10, TimeUnit.SECONDS) }
        val (code, type, body) = when {
            path == "/api/items/li_1/play" -> session("s1", 1..3)
            path == "/api/items/li_2/play" -> session("s2", 4..5)
            path == "/api/items/li_3" && path !in broken -> Triple(200, "application/json", """{"id":"li_3","mediaType":"book","media":{"metadata":{"title":"Salt and Lanterns"},
                "tracks":[{"startOffset":0,"duration":10,"contentUrl":"/a"},{"startOffset":10,"duration":20,"contentUrl":"/b"}]}}""")
            path == "/api/items/li_big/play" -> Triple(200, "application/json",
                """{"id":"s9","startTime":0,"duration":30,"audioTracks":[{"startOffset":0,"duration":30,"contentUrl":"/big","metadata":{"size":$BIG}}]}""")
            path == "/big" -> Triple(200, "audio/mp4", "x".repeat(BIG))
            path in broken -> Triple(500, "text/plain", "")
            path.startsWith("/file/") -> Triple(200, "audio/mp4", "sound of $path")
            else -> Triple(200, "application/json", "{}")
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody(type.toMediaType())).build()
    }.build()

    private fun session(id: String, files: IntRange) = Triple(200, "application/json",
        """{"id":"$id","startTime":0,"duration":30,"audioTracks":[${files.joinToString { """{"startOffset":${(it - files.first) * 10},"duration":10,"contentUrl":"/file/$it"}""" }}]}""")

    private fun books() = BookDownloads(context, http, AudiobookshelfApi(http) { AppSettings(audiobookshelfUrl = "http://books.test", audiobookshelfToken = "t") })

    private fun fetched() = asked.filter { it.startsWith("/file/") }

    @Test fun aBookIsKeptWithEveryFileAndIsThereAfterARestart() = runBlocking {
        val books = books()
        assertFalse(books.isDownloaded(book.id))
        books.download(book)
        assertEquals(BookDownloadState(done = setOf("li_1")), books.state.value)
        for (n in 0..2) assertEquals("sound of /file/${n + 1}", books.fileFor(book.id, n)?.readText())
        assertNull(books.fileFor(book.id, 3))
        assertEquals("closed once", 1, closedWith.size)
        assertFalse("the listener's place stays as it is: ${closedWith[0]}", "currentTime" in closedWith[0])
        val again = books()
        assertTrue(again.isDownloaded(book.id))
        assertEquals(setOf("li_1"), again.state.value.done)
    }

    @Test fun halfABookIsntOfferedAndTheRestIsFetchedNextTime() = runBlocking {
        val books = books()
        broken += "/file/2"
        val problem = runCatching { books.download(book) }.exceptionOrNull()
        assertEquals("Audiobookshelf answered HTTP 500 for file 2", problem?.message)
        assertEquals("not downloading any more, nor downloaded", BookDownloadState(), books.state.value)
        assertFalse(books.isDownloaded(book.id))
        assertNull("the first file alone isn't played from the phone", books.fileFor(book.id, 0))
        broken.clear()
        asked.clear()
        books.download(book)
        assertEquals("the first is here already", listOf("/file/2", "/file/3"), fetched())
        assertTrue(books.isDownloaded(book.id))
    }

    @Test fun aBookWhosePageIsLeftBeforeTheServerAnswersStillComes() = leftDuring("/api/items/li_1/play")

    @Test fun aBookWhosePageIsLeftWhileAFileIsOnItsWayStillComes() = leftDuring("/file/2")

    private fun leftDuring(request: String) = runBlocking {
        heldBack = request
        val books = books()
        val page = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val download = page.launch { books.download(book) }
        assertTrue(held.await(10, TimeUnit.SECONDS))
        page.cancel()
        letGo.countDown()
        withTimeout(10_000) { download.join() }
        assertEquals("not left as downloading", BookDownloadState(done = setOf("li_1")), books.state.value)
        assertEquals(listOf("/file/1", "/file/2", "/file/3"), fetched())
    }

    @Test fun aSecondBookKeepsTheFirstOnItsWay() = runBlocking {
        heldBack = "/file/2"
        val books = books()
        val first = launch(Dispatchers.Default) { books.download(book) }
        assertTrue(held.await(10, TimeUnit.SECONDS))
        books.download(Book(id = "li_2", title = "Salt and Lanterns"))
        val onItsWay = mapOf("li_1" to BookFetch(1, 3, bytes = "sound of /file/1".length.toLong(), book = book))
        assertEquals(BookDownloadState(setOf("li_2"), onItsWay), books.state.value)
        books.download(book)
        books.remove("li_2")
        assertEquals("still on its way after another tap, and after the other is removed", BookDownloadState(fetching = onItsWay), books.state.value)
        letGo.countDown()
        withTimeout(10_000) { first.join() }
        assertEquals(BookDownloadState(done = setOf("li_1")), books.state.value)
        assertEquals("each file once", listOf(1, 4, 5, 2, 3).map { "/file/$it" }.sorted(), fetched().sorted())
    }

    /** A book that is one big file: its ring can't wait for whole files. */
    @Test fun aBookOfOneFileShowsHowMuchOfItIsHere() = runBlocking {
        val books = books()
        val seen = Collections.synchronizedList(mutableListOf<BookFetch>())
        val watching = launch(Dispatchers.Unconfined) { books.state.collect { s -> s.fetching["li_big"]?.let { seen += it } } }
        books.download(Book(id = "li_big", title = "One File"))
        watching.cancel()
        assertTrue("$seen", seen.any { it.fetched == 0 && it.total == BIG.toLong() && it.part > 0f && it.part < 1f })
        assertEquals(1f, seen.last().part)
        assertEquals("by files when no size is known", 0.5f, BookFetch(1, 2).part)
        assertEquals(0f, BookFetch().part)
    }

    @Test fun aDownloadedBookIsListedWithWhatItIsAndItsSizeAlsoAfterARestart() = runBlocking {
        books().download(book.copy(authors = listOf("Ada Quill")))
        val kept = books().books.value.single()
        assertEquals("The Tide Keeper" to "Ada Quill", kept.book?.title to kept.book?.author)
        assertEquals(3L * "sound of /file/1".length, kept.bytes)
        assertEquals(listOf(0.0, 10.0, 20.0), kept.files.map { it.startSec })
    }

    @Test fun removingAllLeavesNoBook() = runBlocking {
        val books = books()
        books.download(book)
        books.download(Book(id = "li_2", title = "Salt and Lanterns"))
        assertEquals(2, books.books.value.size)
        books.removeAll()
        assertEquals(emptyList<DownloadedBook>(), books.books.value)
        assertEquals(BookDownloadState(), books.state.value)
    }

    @Test fun aRemovedBookLeavesNothing() = runBlocking {
        val books = books()
        books.download(book)
        books.remove(book.id)
        assertFalse(books.isDownloaded(book.id))
        assertNull(books.fileFor(book.id, 0))
        assertEquals(emptySet<String>(), books.state.value.done)
        assertEquals(0, File(context.filesDir, "books").list().orEmpty().size)
    }

    @Test fun theBookAndItsFilesPlacesAreKeptForWhenTheServerIsAway() = runBlocking {
        val chapters = listOf(Chapter(0, "One", 0.0, 30.0))
        books().download(book.copy(chapters = chapters))
        val again = books()
        assertEquals(book.copy(chapters = chapters), again.book(book.id))
        assertEquals(listOf(book.title), again.books.value.map { it.book?.title })
        assertEquals(listOf(0.0, 10.0, 20.0), again.files(book.id)?.map { it.startSec })
        again.remove(book.id)
        assertNull(again.files(book.id))
        assertNull(again.book(book.id))
    }

    @Test fun aBookDownloadedBeforeThatIsAskedAboutOnce() = runBlocking {
        val d = File(context.filesDir, "books/li_3").apply { mkdirs() }
        for (n in 0..1) File(d, "$n.audio").writeText("sound")
        File(d, "done").writeText("li_3")
        val books = books()
        assertNull(books.files("li_3"))
        broken += "/api/items/li_3"
        books.fillIn()
        assertEquals("still listed", listOf(null), books.books.value.map { it.book })
        broken.clear()
        asked.clear()
        books.fillIn()
        assertEquals("Salt and Lanterns", books.book("li_3")?.title)
        assertEquals(listOf(10.0, 20.0), books.files("li_3")?.map { it.durationSec })
        books.fillIn()
        assertEquals(1, asked.count { it == "/api/items/li_3" })
    }

    private companion object {
        const val BIG = 1_000_000
    }
}
