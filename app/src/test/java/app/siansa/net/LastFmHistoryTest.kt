package app.siansa.net

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** On this day from Last.fm alone (the owner, 29 Nov: "On this day doesn't work only with lastfm"). */
class LastFmHistoryTest {
    private val asked = CopyOnWriteArrayList<okhttp3.HttpUrl>()

    /** A Last.fm with two pages of scrobbles, the first with the song playing now on top. */
    private fun api(pages: Map<Int, String>, totalPages: Int) = HistoryApi(
        OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url
            asked += url
            val page = url.queryParameter("page")!!.toInt()
            val body = """{"recenttracks":{"track":${pages[page] ?: "[]"},"@attr":{"page":"$page","totalPages":"$totalPages"}}}"""
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build(),
        lastFmRoot = "https://lastfm.test/2.0/",
    )

    private fun scrobble(artist: String, title: String, now: Boolean = false) =
        """{"artist":{"#text":"$artist"},"name":"$title"${if (now) ""","@attr":{"nowplaying":"true"}""" else ""","date":{"uts":"1"}"""}}"""

    @Test fun aDayIsCountedFromItsScrobbles() = runBlocking {
        val api = api(
            mapOf(
                1 to "[${scrobble("Now", "Playing", now = true)},${scrobble("Björk", "Joga")},${scrobble("björk", "joga")},${scrobble("Air", "La femme d'argent")}]",
                2 to "[${scrobble("Air", "Sexy boy")},${scrobble("Björk", "Joga")}]",
            ),
            totalPages = 2,
        )
        val tracks = api.lastFmTracks("key", "me", 1_000, 87_400, limit = 10)
        assertEquals(listOf("Joga" to 3L), tracks.take(1).map { it.title to it.count })
        assertEquals(3, tracks.size)
        assertTrue("the song playing now isn't a play", tracks.none { it.artist == "Now" })
        // The scrobbles in the day, not Last.fm's weekly chart; the day's last second is its end.
        assertEquals("user.getRecentTracks", asked.first().queryParameter("method"))
        assertEquals("1000", asked.first().queryParameter("from"))
        assertEquals("87399", asked.first().queryParameter("to"))

        // The artists come from the same scrobbles, without asking again.
        val before = asked.size
        val artists = api.lastFmArtists("key", "me", 1_000, 87_400, limit = 10)
        assertEquals(listOf("Björk" to 3L, "Air" to 2L), artists.map { it.artist to it.count })
        assertEquals(before, asked.size)
    }

    @Test fun oneScrobbleComesAsAnObject() = runBlocking {
        val tracks = api(mapOf(1 to scrobble("Air", "Talisman")), totalPages = 1).lastFmTracks("key", "me", 0, 10, limit = 10)
        assertEquals(listOf("Talisman"), tracks.map { it.title })
    }

    @Test fun aLongYearIsReadInAtMostItsPages() = runBlocking {
        val api = api(emptyMap(), totalPages = 400)
        api.lastFmTracks("key", "me", 0, 10, limit = 10)
        assertEquals(HistoryApi.LASTFM_MAX_PAGES, asked.size)
    }
}
