package app.siansa.data

import app.siansa.net.AudiobookshelfApi
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

/** Home's podcasts are every one on Audiobookshelf, not only those on its own shelves. */
class AllPodcastsTest {
    private fun item(id: String, type: String) = """{"id":"$id","mediaType":"$type","media":{"metadata":{"title":"T$id"}}}"""

    /** A server with a library of books and one of six podcasts, five of them on its shelf; [broken] paths fail. */
    private fun books(broken: String = "none"): BookRepository {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            val body = when {
                path == "/api/libraries" -> """{"libraries":[{"id":"b","name":"Books","mediaType":"book"},{"id":"p","name":"Podcasts","mediaType":"podcast"}]}"""
                path.endsWith("/p/personalized") -> """[{"id":"recently-added","label":"New","type":"podcast","entities":[${(1..5).joinToString(",") { item("$it", "podcast") }}]}]"""
                path.endsWith("/b/personalized") -> """[{"id":"recently-added","label":"New","type":"book","entities":[${item("b1", "book")}]}]"""
                path.endsWith("/p/items") -> """{"results":[${(1..6).joinToString(",") { item("$it", "podcast") }}]}"""
                else -> "{}"
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("")
                .code(if (path.endsWith(broken)) 500 else 200).body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val settings = AppSettings(audiobookshelfUrl = "http://abs.local", audiobookshelfToken = "t")
        return BookRepository(AudiobookshelfApi(http) { settings }) { settings }
    }

    @Test fun everyPodcastIsOnAShelfOfItsOwn() = runBlocking {
        val shelves = books().shelves(podcasts = true)
        assertEquals(listOf("recently-added", BookShelf.ALL), shelves.map { it.id })
        assertEquals((1..6).map { "$it" }, shelves.last().books.map { it.id })
    }

    @Test fun theShelvesStillComeWhenTheWholeListFails() = runBlocking {
        assertEquals(listOf("recently-added"), books(broken = "/p/items").shelves(podcasts = true).map { it.id })
    }

    @Test fun booksKeepAudiobookshelfsOwnShelves() = runBlocking {
        assertEquals(listOf("recently-added"), books().shelves(podcasts = false).map { it.id })
    }
}
