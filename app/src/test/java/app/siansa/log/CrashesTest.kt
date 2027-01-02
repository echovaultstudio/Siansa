package app.siansa.log

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.data.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext

/** Crashes are sent only while the switch is on, once, and without anything that says whose phone or music it is. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CrashesTest {
    private val asked = java.util.concurrent.CopyOnWriteArrayList<Request>()
    private var code: Int? = 200
    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        asked += chain.request()
        val answer = code ?: throw IOException("offline")
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(answer).message("x").body("{}".toResponseBody()).build()
    }.build()
    private val context: Context = ApplicationProvider.getApplicationContext<Context>().also {
        for (prefs in listOf(MyReports.PREFS, Crashes.PREFS)) it.getSharedPreferences(prefs, Context.MODE_PRIVATE).edit().clear().commit()
    }
    private val reports = MyReports(context, http)
    private val waiting = File(context.filesDir, Crashes.DIR).apply { deleteRecursively() }
    private fun started(client: OkHttpClient = http) = Crashes(context, client, reports, CoroutineScope(Dispatchers.Unconfined)) { "Jellyfin" }
    private val crashes = started()

    private fun sent(at: Int = 0) = Buffer().also { asked[at].body!!.writeTo(it) }.readUtf8()

    @Test fun offAtFirst() = assertFalse(SettingsRepository(context).current.sendCrashes)

    @Test fun theTestCrashOnlyBreaksSiansaWhileOn() {
        testCrash(false)
        assertThrows(IllegalStateException::class.java) { testCrash(true) }
    }

    @Test fun nothingIsKeptOrSentWhileOff() = runBlocking {
        crashes.keep(IllegalStateException("x"))
        crashes.failed("sync.failed", emptyMap(), IllegalStateException("x"))
        assertFalse(waiting.exists())
        crashes.start()
        assertEquals(emptyList<Request>(), asked)
        assertFalse("no ID is made either", reports.anySent)
    }

    @Test fun sentOnceAtTheNextStart() = runBlocking {
        crashes.setOn(true)
        crashes.keep(IllegalStateException("x"))
        assertEquals("nothing is sent while crashing", emptyList<Request>(), asked)
        val next = started().apply { setOn(true) }
        next.start()
        next.start()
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
        slow = started(client).apply { setOn(true) }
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
            assertEquals("after $answer", kept, !waiting.list().isNullOrEmpty())
            waiting.deleteRecursively()
        }
    }

    @Test fun carriesTheReportsRandomIdAndNeverTheKey() = runBlocking {
        crashes.setOn(true)
        crashes.keep(IllegalStateException("x"))
        crashes.sendKept()
        val user = Json.parseToJsonElement(sent()).jsonObject["user"]!!.jsonObject
        assertEquals(setOf("id"), user.keys)
        assertEquals(reports.senderId(), user["id"]!!.jsonPrimitive.content)
        assertEquals(64, reports.senderId().length)
        assertFalse(sent().contains(reports.keyForSending()))
        assertNotEquals(reports.senderId(), reports.keyForSending())
    }

    @Test fun saysWhereItBroke() {
        val event = CrashEvent.of(RuntimeException("outer", IllegalStateException("inner")), "id", "Emby", 0)
        val errors = event["exception"]!!.jsonObject["values"]!!.jsonArray.map { it.jsonObject }
        assertEquals("the first cause first", listOf("IllegalStateException", "RuntimeException"), errors.map { it["type"]!!.jsonPrimitive.content })
        val last = errors[1]["stacktrace"]!!.jsonObject["frames"]!!.jsonArray.last().jsonObject
        assertEquals("app.siansa.log.CrashesTest", last["module"]!!.jsonPrimitive.content)
        assertEquals("saysWhereItBroke", last["function"]!!.jsonPrimitive.content)
        assertEquals("true", last["in_app"]!!.jsonPrimitive.content)
        assertEquals("1970-01-01T00:00:00.000Z", event["timestamp"]!!.jsonPrimitive.content)
        assertEquals("app.siansa.log.CrashesTest.saysWhereItBroke", event["transaction"]!!.jsonPrimitive.content)
        assertEquals("Emby", event["tags"]!!.jsonObject["server"]!!.jsonPrimitive.content)
        assertTrue(event["event_id"]!!.jsonPrimitive.content.matches(Regex("[0-9a-f]{32}")))
    }

    @Test fun theSameBreakIsOneEntryWhateverItsMessage() {
        fun broken(message: String) = CrashEvent.of(IllegalStateException(message), "id", "Emby")["fingerprint"]
        assertEquals(broken("Index 5"), broken("Index 6"))
        assertNotEquals(broken("Index 5"), CrashEvent.of(IllegalArgumentException("Index 5"), "id", "Emby")["fingerprint"])
    }

    @Test fun theOldestMakeRoom() {
        crashes.setOn(true)
        repeat(30) { crashes.keep(IllegalStateException("x")) }
        assertEquals(20, waiting.list()!!.size)
    }

    @Test fun aFailureIsSentOnceARunWithoutTheSong() = runBlocking {
        crashes.setOn(true)
        repeat(3) { n -> crashes.failed("playback.error", mapOf("song_id" to "secretSong$n", "code" to "ERROR_CODE_DECODING_FAILED"), IllegalStateException("x")) }
        // Sent on another thread: this waits for its turn, then finds nothing left.
        withTimeout(10_000) { while (asked.isEmpty()) delay(10) }
        crashes.sendKept()
        assertEquals(1, asked.size)
        assertFalse(sent().contains("secretSong"))
        val event = Json.parseToJsonElement(sent()).jsonObject
        assertEquals("error", event["level"]!!.jsonPrimitive.content)
        val named = event["exception"]!!.jsonObject["values"]!!.jsonArray.last().jsonObject
        assertEquals("Song didn't play", named["type"]!!.jsonPrimitive.content)
        assertEquals("code ERROR_CODE_DECODING_FAILED", named["value"]!!.jsonPrimitive.content)
    }

    @Test fun aServersWordsAreNeverSent() {
        val event = CrashEvent.of(RuntimeException("Wrong password for anna", app.siansa.net.ApiException("No song Blue Moon")), "id", "Emby").toString()
        for (secret in listOf("anna", "Blue Moon")) assertFalse(event, event.contains(secret))
        assertEquals("HTTP 500", CrashEvent.message(IOException("HTTP 500")))
        assertEquals("", CrashEvent.message(IOException("HTTP 500 for anna")))
        assertEquals("Index 5 out of bounds for length 3", CrashEvent.message(IndexOutOfBoundsException("Index 5 out of bounds for length 3")))
    }

    @Test fun whatWasBegunBeforeSwitchingOffStaysForgotten() = runBlocking {
        val queued = java.util.concurrent.CopyOnWriteArrayList<Runnable>()
        val held = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) { queued += block }
        }
        val work = kotlinx.coroutines.Job()
        val slow = Crashes(context, http, reports, CoroutineScope(held + work)) { "Emby" }
        slow.setOn(true)
        slow.failed("sync.failed", emptyMap(), IllegalStateException("x"))
        slow.setOn(false)
        slow.setOn(true)
        // The work goes on only now, to its end. It comes back to the same queue after a step, but not after every one:
        // a step that's done before the work has let go of its thread goes straight on, so how many come isn't fixed
        // (waiting for two of them timed out when only one came).
        withTimeout(10_000) {
            while (work.children.any { it.isActive }) { if (queued.isEmpty()) delay(5) else queued.removeAt(0).run() }
        }
        slow.sendKept()
        assertEquals(emptyList<Request>(), asked)
    }

    @Test fun anUnreachableServerIsNoFailure() {
        assertNull(Failures.of("sync.failed", emptyMap(), RuntimeException(java.net.UnknownHostException("nas"))))
        assertNull(Failures.of("sync.failed", emptyMap(), java.net.SocketTimeoutException()))
        assertNull(Failures.of("download.failed", mapOf("error_type" to "ConnectException"), null))
        assertNull(Failures.of("playback.error", mapOf("code" to "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"), null))
        assertNull("only what's on the list", Failures.of("network.failed", emptyMap(), IllegalStateException()))
        assertEquals(mapOf("status" to "404"), Failures.of("download.failed", mapOf("song_id" to "x", "status" to 404), null)!!.fields)
        assertEquals("40", Failures.of("sync.failed", emptyMap(), app.siansa.net.ApiException("Wrong password for anna", 40))!!.fields["server_code"])
    }

    @Test fun aSongGivenUpSaysWhyButNotWhichSong() {
        val fields = mapOf("song_id" to "secretSong", "reason" to "stuck", "stall" to "loaded_but_silent", "tried" to "transcode_opus + restart_decoder", "attempts" to 2)
        val failure = Failures.of("playback.recovery_failed", fields, null)!!
        val value = CrashEvent.of(failure, "id", "Emby")["exception"]!!.jsonObject["values"]!!.jsonArray.last().jsonObject["value"]!!.jsonPrimitive.content
        assertEquals("reason stuck, stall loaded_but_silent, tried transcode_opus + restart_decoder, attempts 2", value)
        val again = Failures.of("playback.recovery_failed", fields + ("attempts" to 3), null)!!
        assertEquals("The same failure, however often it was tried", failure.key, again.key)
        assertNotEquals(failure.key, Failures.of("playback.recovery_failed", fields + ("stall" to "playing_no_progress"), null)!!.key)
    }

    @Test fun theLogTellsOfNamedFailuresOnly() {
        val heard = mutableListOf<String>()
        AppLog.onFailure = { event, _, _ -> heard += event }
        try {
            AppLog.e("Sync", "Failed", event = "sync.failed")
            AppLog.w("Sync", "Something")
            AppLog.i("Sync", "Fine", event = "sync.completed")
        } finally {
            AppLog.onFailure = null
        }
        assertEquals(listOf("sync.failed"), heard)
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
