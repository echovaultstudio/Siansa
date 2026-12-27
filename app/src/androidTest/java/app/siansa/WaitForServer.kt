package app.siansa

import android.os.SystemClock
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val SERVER_WAIT_MS = 60_000L
private const val SERVER_TRY_MS = 2_000

/**
 * Waits until the test server at [url] answers. An emulator that has just started can take some seconds to reach the
 * computer it runs on, and a test that syncs before that fails on a refused connection. Any answer will do; without one
 * in a minute the test fails, saying so.
 */
internal fun waitForServer(url: String) {
    val start = SystemClock.elapsedRealtime()
    var tries = 0
    while (true) {
        tries++
        val error = try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = SERVER_TRY_MS
            connection.readTimeout = SERVER_TRY_MS
            connection.instanceFollowRedirects = false
            try {
                connection.responseCode
            } finally {
                connection.disconnect()
            }
            null
        } catch (e: IOException) {
            e
        }
        val waited = SystemClock.elapsedRealtime() - start
        if (error == null) {
            if (tries > 1) println("Test server answered after $waited ms, on try $tries")
            return
        }
        if (waited >= SERVER_WAIT_MS) throw AssertionError("The test server at $url didn't answer in $waited ms", error)
        SystemClock.sleep(500)
    }
}
