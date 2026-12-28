package app.siansa.offline

import android.app.Application
import app.siansa.data.AppSettings
import app.siansa.data.Book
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
        val onItsWay = mapOf("li_1" to BookFetch(1, 3))
        assertEquals(BookDownloadState(setOf("li_2"), onItsWay), books.state.value)
        books.download(book)
        books.remove("li_2")
        assertEquals("still on its way after another tap, and after the other is removed", BookDownloadState(fetching = onItsWay), books.state.value)
        letGo.countDown()
        withTimeout(10_000) { first.join() }
        assertEquals(BookDownloadState(done = setOf("li_1")), books.state.value)
        assertEquals("each file once", listOf(1, 4, 5, 2, 3).map { "/file/$it" }.sorted(), fetched().sorted())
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
}
