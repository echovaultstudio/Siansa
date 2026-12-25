package app.siansa.log

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.data.SettingsRepository
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** Crashes are sent only while the switch is on, once, and without anything that says whose phone or music it is. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CrashesTest {
    private val asked = mutableListOf<Request>()
    private var code: Int? = 200
    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        asked += chain.request()
        val answer = code ?: throw IOException("offline")
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(answer).message("x").body("{}".toResponseBody()).build()
    }.build()
    private val context: Context = ApplicationProvider.getApplicationContext<Context>().also {
        it.getSharedPreferences(MyReports.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }
    private val reports = MyReports(context, http)
    private val waiting = File(context.filesDir, "logs/${Crashes.FILE}").apply { delete() }
    private val crashes = Crashes(context, http, reports)

    private fun sent(at: Int = 0) = Buffer().also { asked[at].body!!.writeTo(it) }.readUtf8()

    @Test fun offAtFirst() = assertFalse(SettingsRepository(context).current.sendCrashes)

    @Test fun nothingIsKeptOrSentWhileOff() = runBlocking {
        crashes.keep(IllegalStateException("x"))
        assertFalse(waiting.exists())
        crashes.sendKept()
        assertEquals(emptyList<Request>(), asked)
        assertFalse("no ID is made either", reports.anySent)
    }

    @Test fun sentOnceAtTheNextStart() = runBlocking {
        crashes.setOn(true)
        crashes.keep(IllegalStateException("x"))
        assertEquals("nothing is sent while crashing", emptyList<Request>(), asked)
        val next = Crashes(context, http, reports).apply { setOn(true) }
        next.sendKept()
        next.sendKept()
        assertEquals(1, asked.size)
        assertEquals("https://errors.siansa.app/api/1/store/?sentry_key=d8d065c46b9046d9935dc0d6988c6303", asked[0].url.toString())
        assertEquals("POST", asked[0].method)
    }

    @Test fun switchingOffForgetsTheCrashThatWaits() = runBlocking {
        crashes.setOn(true)
        crashes.keep(IllegalStateException("x"))
        crashes.setOn(false)
        crashes.setOn(true)
        crashes.sendKept()
        assertEquals(emptyList<Request>(), asked)
    }

    @Test fun switchingOffStopsTheCrashBeingSent() = runBlocking {
        // The switch goes off while the request is on its way: it's called off before it reaches the server.
        var reached = false
        lateinit var slow: Crashes
        var cancelled = false
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            slow.setOn(false)
            cancelled = chain.call().isCanceled()
            chain.proceed(chain.request())
        }.addInterceptor { chain ->
            reached = !chain.call().isCanceled()
            throw IOException("called off")
        }.build()
        slow = Crashes(context, client, reports).apply { setOn(true) }
        slow.keep(IllegalStateException("x"))
        slow.sendKept()
        assertTrue(cancelled)
        assertFalse(reached)
        assertFalse(waiting.exists())
    }

    @Test fun keptForLaterOnlyWhenTheServerCouldNotTakeIt() = runBlocking {
        crashes.setOn(true)
        for ((answer, kept) in listOf(null to true, 503 to true, 429 to true, 400 to false)) {
            crashes.keep(IllegalStateException("x"))
            code = answer
            crashes.sendKept()
            assertEquals("after $answer", kept, waiting.exists())
        }
    }

    @Test fun carriesTheReportsRandomIdAndNeverTheKey() = runBlocking {
        crashes.setOn(true)
        crashes.keep(IllegalStateException("x"))
        crashes.sendKept()
        val user = kotlinx.serialization.json.Json.parseToJsonElement(sent()).jsonObject["user"]!!.jsonObject
        assertEquals(setOf("id"), user.keys)
        assertEquals(reports.senderId(), user["id"]!!.jsonPrimitive.content)
        assertEquals(64, reports.senderId().length)
        assertFalse(sent().contains(reports.keyForSending()))
        assertNotEquals(reports.senderId(), reports.keyForSending())
    }

    @Test fun saysWhereItBroke() {
        val event = CrashEvent.of(RuntimeException("outer", IllegalStateException("inner")), "id", 0)
        val errors = event["exception"]!!.jsonObject["values"]!!.jsonArray.map { it.jsonObject }
        assertEquals("the first cause first", listOf("IllegalStateException", "RuntimeException"), errors.map { it["type"]!!.jsonPrimitive.content })
        val last = errors[1]["stacktrace"]!!.jsonObject["frames"]!!.jsonArray.last().jsonObject
        assertEquals("app.siansa.log.CrashesTest", last["module"]!!.jsonPrimitive.content)
        assertEquals("saysWhereItBroke", last["function"]!!.jsonPrimitive.content)
        assertEquals("true", last["in_app"]!!.jsonPrimitive.content)
        assertEquals("1970-01-01T00:00:00.000Z", event["timestamp"]!!.jsonPrimitive.content)
        assertTrue(event["event_id"]!!.jsonPrimitive.content.matches(Regex("[0-9a-f]{32}")))
    }

    @Test fun messagesLoseAddressesFilesAndNames() {
        val cleaned = mapOf(
            "Failed to connect to music.home.example/192.168.1.20:4533" to "Failed to connect to [address]/[address]",
            "Failed to connect to nas/10.0.0.2:80" to "Failed to connect to [address]/[address]",
            "Unable to resolve host \"nas\": No address" to "Unable to resolve host [text]: No address",
            "Bad answer from https://me:pw@host.example/rest/x?t=1&s=2 twice" to "Bad answer from [address] twice",
            "/data/user/0/app.siansa/files/Some Artist - Song.flac: open failed" to "[file]",
            "Failed to reach [fe80::1ff:fe23:4567:890a]:80" to "Failed to reach [address]:80",
            "Mail me@example.org" to "Mail [address]",
            "Unexpected JSON token\nJSON input: {\"title\":\"Song\"}" to "Unexpected JSON token",
        )
        cleaned.forEach { (from, to) -> assertEquals(to, CrashEvent.clean(from)) }
    }

    @Test fun messagesKeepWhatHelps() {
        for (kept in listOf(
            "Index 5 out of bounds for length 3", "lateinit property graph has not been initialized",
            "java.lang.String cannot be cast to java.lang.Integer", "Attempt to invoke virtual method on a null object reference", "Took 1.5 s",
        )) assertEquals(kept, CrashEvent.clean(kept))
    }
}
