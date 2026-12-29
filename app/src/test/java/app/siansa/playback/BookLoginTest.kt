package app.siansa.playback

import android.app.Application
import android.content.Context
import app.siansa.data.AppSettings
import app.siansa.data.BookRepository
import app.siansa.net.AudiobookshelfApi
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A place reached without a connection goes to the Audiobookshelf user who reached it, whoever is set up by then. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BookLoginTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("places", Context.MODE_PRIVATE)

    /** Whose token each is on the server, what is written with which, and what happens while a place is looked up. */
    private val users = mapOf("max-1" to "Max", "max-2" to "Max", "kids-1" to "Kids")
    private val written = mutableListOf<String>()
    private var down = false
    private var onLookup = {}

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val token = request.header("Authorization").orEmpty().removePrefix("Bearer ")
        val path = request.url.encodedPath
        if (request.method == "PATCH") written += token
        if (request.method == "GET" && path.startsWith("/api/me/progress/")) onLookup()
        val code = if (down) 500 else if (request.method == "GET" && path != "/api/me") 404 else 200
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("").code(code)
            .body("""{"username":"${users[token]}","mediaProgress":[]}""".toResponseBody("application/json".toMediaType())).build()
    }.build()

    private var settings = login("max-1")
    private fun login(token: String, name: String = "") = AppSettings(audiobookshelfUrl = "http://books.local", audiobookshelfToken = token, audiobookshelfUser = name)

    private val logins = BookLogins(prefs)
    private val places = BookPlaces(prefs, logins) { logins.of(settings) }
    private val books = BookRepository(AudiobookshelfApi(http) { settings }, places) { settings }

    private fun listenOffline() {
        places.startHere("b", null)
        places.reached("b", 600.0, 7200.0)
    }
    private fun refresh() = runBlocking { books.refreshProgress(force = true) }

    @Test fun aPlaceOnItsWayStaysWithItsUserWhenAnotherIsSetUp() {
        listenOffline()
        onLookup = { settings = login("kids-1") }
        refresh()
        assertEquals(listOf("max-1"), written)
        assertNull(places.waitingFor("b", places.whose(login("max-1"))))
        assertEquals("nothing of it is the other's", emptyList<Any>(), places.all())
    }

    @Test fun aTokenOfSomeoneElseNextToANameSendsNothingOfThatName() {
        settings = login("", "max")
        listenOffline()
        settings = login("kids-1", "max")
        refresh()
        assertEquals(emptyList<String>(), written)
        assertNull(places.waitingFor("b"))
        settings = login("max-2", "max")
        refresh()
        assertEquals("it still waits for its own", listOf("max-2"), written)
    }

    @Test fun aNewTokenOfTheSameUserSendsWhatWaited() {
        refresh()
        listenOffline()
        settings = login("max-2")
        refresh()
        assertEquals(listOf("max-2"), written)
    }

    @Test fun whatWasKeptUnderATokenAloneIsItsUsersOnceKnown() {
        listenOffline()
        val before = places.whose()
        places.learn(settings, "Max")
        assertEquals(emptyList<Any>(), places.waiting(before))
        assertEquals(listOf(600.0), places.waiting(places.whose(login("", "max"))).map { it.currentSec })
        val again = BookPlaces(prefs, BookLogins(prefs)) { BookLogins(prefs).of(settings) }
        assertEquals("also after a restart", 600.0, again.waitingFor("b")?.currentSec)
    }

    @Test fun whileTheServerCantSayWhoseATokenIsNothingIsSent() {
        listenOffline()
        down = true
        refresh()
        assertEquals(emptyList<String>(), written)
        assertEquals(600.0, places.waitingFor("b")?.currentSec)
        down = false
        refresh()
        assertEquals(listOf("max-1"), written)
    }
}
