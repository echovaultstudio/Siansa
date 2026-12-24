package app.siansa.log

import android.app.Application
import android.util.Log
import app.siansa.AppGraph
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A request that Siansa called off itself, such as a cover that scrolled away before it was there, is no warning in the log; one that failed is. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CalledOffRequestTest {
    private val graph = AppGraph(RuntimeEnvironment.getApplication())
    /** Takes a request and never answers it. */
    private val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    private val over = CountDownLatch(1)

    @Before fun logging() = AppLog.setEnabled(true)

    @After fun close() {
        AppLog.setEnabled(false)
        server.close()
        graph.history.close()
    }

    private fun ask(): Call =
        graph.http.newCall(Request.Builder().url("http://127.0.0.1:${server.localPort}/rest/getCoverArt?id=al-1").build()).also { call ->
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = over.countDown()
                override fun onResponse(call: Call, response: Response) = response.close()
            })
        }

    private fun warnings(): List<String> {
        assertTrue("The request is over", over.await(20, TimeUnit.SECONDS))
        return ShadowLog.getLogsForTag("Siansa/Http").filter { it.type == Log.WARN }.map { it.msg }
    }

    @Test fun calledOff() {
        val call = ask()
        server.accept().use { call.cancel() }
        assertEquals(emptyList<String>(), warnings())
    }

    @Test fun failed() {
        ask()
        // The server hangs up without a word.
        server.accept().close()
        server.close()
        assertTrue(warnings().single().startsWith("GET http://127.0.0.1:"))
    }
}
