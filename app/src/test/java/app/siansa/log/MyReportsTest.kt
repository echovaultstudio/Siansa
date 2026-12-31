package app.siansa.log

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.data.BackupRules
import app.siansa.mix.NoticeKind
import app.siansa.mix.Notices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The reports sent from this phone: whose they are, what became of them, and hearing about it once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MyReportsTest {
    private val asked = mutableListOf<Request>()
    private val askedOnce = CountDownLatch(1)
    private val mayAnswer = CountDownLatch(1)
    private var code = 200
    private var answer = LIST
    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        asked += chain.request()
        askedOnce.countDown()
        if (chain.request().url.encodedPath == "/report/forget") mayAnswer.await(HOLD_MS, TimeUnit.MILLISECONDS)
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x").body(answer.toResponseBody()).build()
    }.build()
    private val context: Context = ApplicationProvider.getApplicationContext<Context>().also {
        it.getSharedPreferences(MyReports.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }
    private val reports = MyReports(context, http)

    private fun report(status: ReportStatus, kind: ReportKind? = ReportKind.BUG, version: String = "") =
        MyReport("r1", kind, "Words", 0, status, version, news = status.finished)

    @Test fun nothingIsAskedBeforeSomethingWasSent() = runBlocking {
        reports.check()
        assertTrue(reports.refresh())
        assertTrue(reports.deleteAll())
        assertEquals(emptyList<Request>(), asked)
    }

    @Test fun thePhoneKeepsOneRandomKey() {
        val key = reports.keyForSending()
        assertTrue(Regex("[A-Za-z0-9_-]{43}").matches(key))
        assertEquals(key, reports.keyForSending())
        assertEquals(key, MyReports(context, http).keyForSending())
        assertNotEquals(key, MyReports.newKey())
        assertFalse("Two phones with one key would be one sender", BackupRules.includesPrefs(MyReports.PREFS))
    }

    @Test fun newsIsHeardOnceAndKept() = runBlocking {
        val key = reports.keyForSending()
        reports.check()
        assertEquals(listOf("r1"), reports.list.value.filter { it.news }.map { it.id })
        assertEquals(key, asked.single().header(MyReports.HEADER))
        assertFalse(asked.single().url.toString().contains(key))
        reports.check()
        assertEquals("Asked again too soon", 1, asked.size)
        reports.seen(reports.list.value)
        assertEquals("/report/seen", asked.last().url.encodedPath)
        assertFalse(reports.list.value.any { it.news })
        assertEquals(reports.list.value, MyReports(context, http).list.value)
        reports.seen(reports.list.value)
        assertEquals("Told the server twice", 2, asked.size)
        reports.sent()
        reports.check()
        assertEquals(3, asked.size)
    }

    @Test fun anErrorChangesNothing() = runBlocking {
        reports.keyForSending()
        reports.refresh()
        val before = reports.list.value
        code = 500
        assertFalse(reports.refresh())
        assertFalse(reports.deleteAll())
        assertEquals(before, reports.list.value)
        code = 200
        answer = "not json"
        assertFalse(reports.refresh())
        assertEquals(before, reports.list.value)
    }

    /** Read offline: not news here from then on, also when the server still thinks so, and it's told with the next look. */
    @Test fun newsReadOfflineStaysReadAndIsSaidLater() = runBlocking {
        reports.keyForSending()
        reports.refresh()
        code = 500
        reports.seen(reports.list.value)
        assertFalse(reports.list.value.any { it.news })
        val later = MyReports(context, http)
        assertFalse("News again after a restart", later.list.value.any { it.news })
        code = 200
        asked.clear()
        assertTrue(later.refresh())
        assertEquals(listOf("/report/seen", "/report/mine"), asked.map { it.url.encodedPath })
        asked.clear()
        later.refresh()
        assertEquals("Told the server twice", listOf("/report/mine"), asked.map { it.url.encodedPath })
    }

    /** Leaving the page while the server deletes: the key, name and list here go too. */
    @Test fun deletingFinishesWhenThePageIsLeft() = runBlocking {
        reports.keyForSending()
        reports.name = "Anna"
        assertTrue(reports.anySent)
        val page = launch(Dispatchers.IO) { reports.deleteAll() }
        assertTrue("Never asked", askedOnce.await(5, TimeUnit.SECONDS))
        page.cancel()
        mayAnswer.countDown()
        page.join()
        assertFalse(reports.anySent)
        assertEquals("", reports.name)
    }

    /** A report sent while everything is being deleted waits, and goes with the new key, which stays. */
    @Test fun aReportSentWhileDeletingGetsTheNewKey() = runBlocking {
        val old = reports.keyForSending()
        val deleting = launch(Dispatchers.IO) { reports.deleteAll() }
        assertTrue("Never asked", askedOnce.await(5, TimeUnit.SECONDS))
        val sent = async(Dispatchers.IO) { reports.sending("Anna") { it } }
        mayAnswer.countDown()
        deleting.join()
        assertNotEquals(old, sent.await())
        assertEquals(sent.await() to "Anna", reports.keyForSending() to reports.name)
    }

    @Test fun deletingForgetsTheKeyAndTheName() = runBlocking {
        val key = reports.keyForSending()
        reports.name = "  Anna   B "
        assertEquals("Anna B", reports.name)
        reports.email = " anna@example.com "
        assertEquals("anna@example.com", reports.email)
        reports.refresh()
        assertTrue(reports.deleteAll())
        assertEquals("/report/forget", asked.last().url.encodedPath)
        assertEquals("" to emptyList<MyReport>(), reports.name to reports.list.value)
        assertEquals("", reports.email)
        assertEquals("" to false, reports.account.value to reports.wantsAccount)
        assertNotEquals(key, reports.keyForSending())
    }

    @Test fun theConnectedAccountIsRead() {
        assertEquals("anna@example.com", MyReports.parseAccount("""{"account":"anna@example.com","reports":[]}"""))
        listOf(LIST, """{"account":null}""", "not json").forEach { assertEquals("", MyReports.parseAccount(it)) }
    }

    @Test fun theServersListIsRead() {
        val list = MyReports.parse(LIST)!!
        assertEquals(listOf("r1", "r2"), list.map { it.id })
        val fixed = list[0]
        assertEquals(listOf(ReportStatus.FIXED, "2.1.0", "Thanks!", 1_700_000_000_000), listOf(fixed.status, fixed.version, fixed.note, fixed.time))
        // A status this app doesn't know, an address that isn't GitHub's, and news of something not finished.
        assertEquals(MyReport("r2", null, "Later", 0, ReportStatus.RECEIVED), list[1])
        assertNull(MyReports.parse("""{"error":"no key"}"""))
        assertEquals(listOf("https://forum.siansa.app/t/seek-bar/7", null), list.map { it.topic })
        assertEquals(list, MyReports.parse(MyReports.format(list)))
    }

    @Test fun theStatusSaysWhetherToUpdate() {
        assertEquals("Fixed in Siansa 2.1.0. Update to get it.", report(ReportStatus.FIXED, version = "2.1.0").statusLine("2.0.1"))
        assertEquals("Fixed in Siansa 2.1.0", report(ReportStatus.FIXED, version = "2.1.0").statusLine("2.1.0"))
        assertEquals("Done in Siansa 2.1.0", report(ReportStatus.FIXED, ReportKind.IDEA, "2.1.0").statusLine("2.1.0"))
        assertEquals("Not planned", report(ReportStatus.DECLINED).statusLine("2.1.0"))
    }

    @Test fun homeSaysWhatTheNewsIs() {
        assertNull(Notices.reports(emptyList()))
        val fixed = Notices.reports(listOf(report(ReportStatus.FIXED)))!!
        assertEquals(listOf(NoticeKind.REPORTS, "A problem you reported is fixed", "settings/my-reports"), listOf(fixed.kind, fixed.text, fixed.route))
        assertEquals("A feature you asked for is here", Notices.reports(listOf(report(ReportStatus.FIXED, ReportKind.IDEA)))!!.text)
        assertEquals("News on your report", Notices.reports(listOf(report(ReportStatus.DECLINED)))!!.text)
        assertEquals("News on 2 of your reports", Notices.reports(listOf(report(ReportStatus.FIXED), report(ReportStatus.FIXED)))!!.text)
    }

    private companion object {
        /** How long a delete waits for the test to let it answer. */
        const val HOLD_MS = 500L
        const val LIST = """{"reports":[
            {"id":"r1","kind":"bug","text":"The seek bar stops","time":1700000000,"status":"fixed","version":"2.1.0","note":"Thanks!","issue":7,"url":"https://github.com/echovaultstudio/Siansa/issues/7","topic":"https://forum.siansa.app/t/seek-bar/7","news":true},
            {"id":"r2","kind":"new","text":"Later","time":0,"status":"queued","version":"","note":"","issue":null,"url":"https://evil.example/x","topic":"https://evil.example/x","news":true}]}"""
    }
}
