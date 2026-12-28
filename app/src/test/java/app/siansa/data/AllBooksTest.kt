package app.siansa.data

import app.siansa.net.AudiobookshelfApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

/** Home's books and podcasts are every one on Audiobookshelf, not only those on its own shelves. */
class AllBooksTest {
    private fun item(id: String, type: String) = """{"id":"$id","mediaType":"$type","media":{"metadata":{"title":"T$id"}}}"""

    private var bookReads = 0
    private var progressReads = 0
    @Volatile private var heldProgress: java.util.concurrent.CountDownLatch? = null

    /** While set, the list of every book waits for it. */
    @Volatile private var held: java.util.concurrent.CountDownLatch? = null

    /** A server with a library of books and one of six podcasts, five of them on its shelf; [broken] paths fail. */
    private fun books(broken: String = "none", onPhone: List<Book> = emptyList()): BookRepository {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            val body = when {
                path == "/api/libraries" -> """{"libraries":[{"id":"b","name":"Books","mediaType":"book"},{"id":"p","name":"Podcasts","mediaType":"podcast"}]}"""
                path.endsWith("/p/personalized") -> """[{"id":"recently-added","label":"New","type":"podcast","entities":[${(1..5).joinToString(",") { item("$it", "podcast") }}]}]"""
                path.endsWith("/b/personalized") -> """[{"id":"recently-added","label":"New","type":"book","entities":[${item("b1", "book")}]}]"""
                path.endsWith("/b/items") -> { bookReads++; held?.await(); """{"results":[${item("b1", "book")},${item("b2", "book")}]}""" }
                path.endsWith("/p/items") -> """{"results":[${(1..6).joinToString(",") { item("$it", "podcast") }}]}"""
                path.endsWith("/items-in-progress") -> { progressReads++; heldProgress?.await(); """{"libraryItems":[${item("b1", "book")}]}""" }
                else -> "{}"
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("")
                .code(if (path.endsWith(broken)) 500 else 200).body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val settings = AppSettings(audiobookshelfUrl = "http://abs.local", audiobookshelfToken = "t")
        return BookRepository(AudiobookshelfApi(http) { settings }, onPhone = { onPhone }) { settings }
    }

    @Test fun everyPodcastIsOnAShelfOfItsOwn() = runBlocking {
        val shelves = books().shelves(podcasts = true)
        assertEquals(listOf("recently-added", BookShelf.ALL), shelves.map { it.id })
        assertEquals((1..6).map { "$it" }, shelves.last().books.map { it.id })
    }

    @Test fun theShelvesStillComeWhenTheWholeListFails() = runBlocking {
        assertEquals(listOf("recently-added"), books(broken = "/p/items").shelves(podcasts = true).map { it.id })
    }

    @Test fun everyBookToo() = runBlocking {
        assertEquals(listOf("b1", "b2"), books().shelves(podcasts = false).last().books.map { it.id })
    }

    /** A large library is many pages: the whole list isn't read each time the shelves are. */
    @Test fun theWholeListIsKeptForAWhile() = runBlocking {
        val books = books()
        books.shelves(podcasts = false, now = 1_000)
        assertEquals(2, books.shelves(podcasts = false, now = 1_000 + BookRepository.FRESH_MS).last().books.size)
        assertEquals(1, bookReads)
        books.shelves(podcasts = false, now = 1_000 + BookRepository.ALL_FRESH_MS)
        books.shelves(podcasts = false, force = true, now = 2_000 + BookRepository.ALL_FRESH_MS)
        assertEquals(3, bookReads)
    }

    /** A new login while Home's shelves are being read: what the read brings isn't kept as the new server's. */
    @Test fun forgettingWaitsForAReadUnderWay() = runBlocking {
        val books = books()
        held = java.util.concurrent.CountDownLatch(1)
        val read = launch(kotlinx.coroutines.Dispatchers.IO) { books.refreshShelves(podcasts = false) }
        while (bookReads == 0) kotlinx.coroutines.delay(10)
        val forget = launch(kotlinx.coroutines.Dispatchers.IO) { books.forget() }
        kotlinx.coroutines.delay(100)
        assertEquals("it waits for the read", true, forget.isActive)
        held!!.countDown()
        read.join()
        forget.join()
        held = null
        books.refreshShelves(podcasts = false)
        assertEquals("asked again after it", 2, bookReads)
    }

    /** The books in progress, asked just before a new login: the answer isn't kept as the new server's. */
    @Test fun booksInProgressFromBeforeANewLoginAreNotKept() = runBlocking {
        val books = books()
        heldProgress = java.util.concurrent.CountDownLatch(1)
        val read = launch(kotlinx.coroutines.Dispatchers.IO) { books.inProgressFresh(now = 1_000) }
        while (progressReads == 0) kotlinx.coroutines.delay(10)
        books.forget()
        heldProgress!!.countDown()
        read.join()
        heldProgress = null
        books.inProgressFresh(now = 1_001)
        assertEquals("asked again, not kept from before", 2, progressReads)
        books.inProgressFresh(now = 1_002)
        assertEquals("and kept from then on", 2, progressReads)
    }

    @Test fun withoutTheServerHomeHasTheDownloadedBooks() = runBlocking {
        val here = listOf(Book(id = "b9", title = "The Tide Keeper"), Book(id = "p9", title = "Night Shift", podcast = true))
        val books = books(broken = "/libraries", onPhone = here)
        books.refreshShelves(podcasts = false)
        assertEquals(listOf("b9"), books.shelvesState.value[false]?.flatMap { it.books }?.map { it.id })
        val back = books(onPhone = here)
        back.refreshShelves(podcasts = false)
        assertEquals("the server's own once it answers", listOf("b1", "b2"), back.shelvesState.value[false]?.last()?.books?.map { it.id })
    }
}
