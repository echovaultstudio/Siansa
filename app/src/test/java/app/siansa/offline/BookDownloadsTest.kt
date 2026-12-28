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

/** A downloaded audiobook is the whole book or none of it, and its files go when it's removed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BookDownloadsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val asked = Collections.synchronizedList(mutableListOf<String>())
    private val book = Book(id = "li_1", title = "The Tide Keeper")

    /** Files Audiobookshelf can't send now. */
    private val broken = Collections.synchronizedSet(mutableSetOf<String>())

    /** The request that isn't answered until [letGo], and [held] once it was asked. */
    @Volatile private var heldBack = ""
    private val held = CountDownLatch(1)
    private val letGo = CountDownLatch(1)

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val path = chain.request().url.encodedPath
        asked += path
        if (path == heldBack) { held.countDown(); letGo.await() }
        val (code, type, body) = when {
            path == "/api/items/li_1/play" -> Triple(200, "application/json",
                """{"id":"s1","startTime":0,"duration":30,"audioTracks":[${(1..3).joinToString { """{"startOffset":${it * 10 - 10},"duration":10,"contentUrl":"/file/$it"}""" }}]}""")
            path in broken -> Triple(500, "text/plain", "")
            path.startsWith("/file/") -> Triple(200, "audio/mp4", "sound of $path")
            else -> Triple(200, "application/json", "{}")
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody(type.toMediaType())).build()
    }.build()

    private fun books() = BookDownloads(context, http, AudiobookshelfApi(http) { AppSettings(audiobookshelfUrl = "http://books.test", audiobookshelfToken = "t") })

    private fun fetched() = asked.filter { it.startsWith("/file/") }

    @Test fun aBookIsKeptWithEveryFileAndIsThereAfterARestart() = runBlocking {
        val books = books()
        assertFalse(books.isDownloaded(book.id))
        books.download(book)
        assertEquals(BookDownloadState(done = setOf("li_1")), books.state.value)
        for (n in 0..2) assertEquals("sound of /file/${n + 1}", books.fileFor(book.id, n)?.readText())
        assertNull(books.fileFor(book.id, 3))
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
        held.await()
        page.cancel()
        letGo.countDown()
        withTimeout(10_000) { download.join() }
        assertEquals("not left as downloading", BookDownloadState(done = setOf("li_1")), books.state.value)
        assertEquals(listOf("/file/1", "/file/2", "/file/3"), fetched())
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
