package app.siansa.tvapp

import app.siansa.log.AppLog
import app.siansa.net.LanAddress
import app.siansa.pairing.Pairing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException

/**
 * The TV's side of setting up from the phone (issues #860, #1710): a small web server on the home network, open only
 * while the code shows. It answers the QR code's page (which hands the key to the phone's Siansa) and takes the sealed
 * setup at [Pairing.PATH], answering with [onSetup]'s reply sealed with the same key. Anything not sealed with this
 * code's key, or sent from outside the home network, is turned away; after [MAX_REFUSED] of those the server closes,
 * and a setup is taken once.
 */
class PairingServer(
    private val key: ByteArray,
    /** Where a phone may send from: the home network (a test may say otherwise). */
    private val fromHome: (String) -> Boolean = ::isHomeAddress,
    /** Puts a setup in place and answers it; null when it couldn't be (the phone is told it failed). */
    private val onSetup: suspend (Pairing.Setup) -> Pairing.Reply?,
) {
    private var refused = 0

    /** Whether a setup was taken (the server then closes). */
    @Volatile var taken: Boolean = false
        private set
    private var socket: ServerSocket? = null

    /** Where the QR code points, or null when the TV has no home-network address. */
    var pageUrl: String? = null
        private set

    /** Opens the server on any free port of [address] (the TV's on the home network); returns the page's address, or null. */
    fun open(address: String? = homeAddress()): String? {
        address ?: run {
            AppLog.w("Pairing", "No home-network address to show a sign-in code on")
            return null
        }
        val server = ServerSocket(0, BACKLOG, InetAddress.getByName(address))
        socket = server
        pageUrl = Pairing.pageUrl(address, server.localPort, key)
        AppLog.i("Pairing", "Waiting for a phone at $address:${server.localPort}")
        return pageUrl
    }

    /** Answers requests until [close], or until a phone has signed the TV in. */
    suspend fun serve() = withContext(Dispatchers.IO) {
        val server = socket ?: return@withContext
        while (!server.isClosed) {
            val client = try { server.accept() } catch (_: SocketException) { break }
            val done = runCatching { client.use { answer(it, server.localPort) } }
                .onFailure { AppLog.w("Pairing", "A request to the TV failed: ${it.message}") }
                .getOrDefault(false)
            if (done) close()
        }
    }

    fun close() {
        runCatching { socket?.close() }
        socket = null
    }

    /** One request; true once a setup was taken, or too many were turned away (the server then closes). */
    private suspend fun answer(client: Socket, port: Int): Boolean {
        client.soTimeout = READ_TIMEOUT_MS
        val input = BufferedInputStream(client.getInputStream())
        val requestLine = readLine(input) ?: return false
        val (method, path) = requestLine.split(' ').let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
        var length = 0
        while (true) {
            val header = readLine(input) ?: break
            if (header.isEmpty()) break
            if (header.startsWith("Content-Length:", ignoreCase = true)) length = header.substringAfter(':').trim().toIntOrNull() ?: 0
        }
        val out = client.getOutputStream()
        return when {
            method == "GET" && (path == "/" || path.startsWith("/?")) -> {
                respond(out, 200, "text/html; charset=utf-8", page(client.localAddress.hostAddress.orEmpty(), port))
                false
            }
            method == "POST" && path == Pairing.PATH -> {
                // Only a phone on the home network (issue #1710): the server listens there, and asks anyway.
                val from = client.inetAddress.hostAddress.orEmpty()
                if (!fromHome(from)) {
                    AppLog.w("Pairing", "A setup from $from, outside the home network, was turned away")
                    // Counted (and closed at the limit) before answering, so nothing queued behind it is heard.
                    val closing = refusedOnce()
                    respond(out, 403, "text/plain", "Not for this TV")
                    return closing
                }
                if (length !in 1..MAX_BODY) { respond(out, 413, "text/plain", "Too large"); return false }
                val body = ByteArray(length)
                var read = 0
                while (read < length) {
                    val n = input.read(body, read, length - read)
                    if (n < 0) break
                    read += n
                }
                val setup = Pairing.openSetup(String(body, 0, read, Charsets.UTF_8), key)
                if (setup == null) {
                    AppLog.w("Pairing", "A setup that wasn't sealed with this screen's code was turned away")
                    val closing = refusedOnce()
                    respond(out, 403, "text/plain", "Not for this TV")
                    closing
                } else {
                    AppLog.i("Pairing", "Set up from $from: " + setup.servers.joinToString { AppLog.redact(it.login.url) + (if (it.inUse) " (in use)" else "") } +
                        if (setup.beats) ", and Siansa Beats" else "")
                    val reply = runCatching { onSetup(setup) }.onFailure { AppLog.w("Pairing", "Setting up failed: ${it.message}") }.getOrNull()
                    if (reply == null) {
                        respond(out, 500, "text/plain", "Couldn't set up")
                        false
                    } else {
                        // Closed before answering, so nothing queued behind it is heard: one setup per code.
                        taken = true
                        close()
                        respond(out, 200, "text/plain", Pairing.sealReply(reply, key))
                        true
                    }
                }
            }
            else -> { respond(out, 404, "text/plain", "Not found"); false }
        }
    }

    /** One more request turned away; true (the server closes) once there were too many. */
    private fun refusedOnce(): Boolean {
        refused++
        if (refused < MAX_REFUSED) return false
        AppLog.w("Pairing", "Too many setups turned away: the code is closed")
        close()
        return true
    }

    private fun readLine(input: InputStream): String? {
        val line = StringBuilder()
        while (line.length < MAX_LINE) {
            val c = input.read()
            if (c < 0) return if (line.isEmpty()) null else line.toString()
            if (c == '\n'.code) return line.toString().trimEnd('\r')
            line.append(c.toChar())
        }
        return line.toString()
    }

    private fun respond(out: OutputStream, code: Int, type: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val reason = when (code) { 200 -> "OK"; 403 -> "Forbidden"; 413 -> "Payload Too Large"; 500 -> "Internal Server Error"; else -> "Not Found" }
        out.write("HTTP/1.1 $code $reason\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    companion object {
        private const val BACKLOG = 4
        private const val READ_TIMEOUT_MS = 10_000
        // Sixteen servers with their services fit (issue #1710).
        private const val MAX_BODY = 131_072
        /** Requests turned away before the code closes (a new one shows). */
        const val MAX_REFUSED = 10
        private const val MAX_LINE = 8_192

        /** Whether [address] is on a home network: a private IPv4 address, not a loopback. */
        fun isHomeAddress(address: String): Boolean =
            LanAddress.ipv4(address)?.let { LanAddress.usableAddress(it) && LanAddress.private(it) } == true

        /** The TV's IPv4 address on the home network: Ethernet or Wi-Fi, never a VPN's or a loopback. */
        fun homeAddress(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual && !it.name.startsWith("tun") && !it.name.startsWith("ppp") }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .mapNotNull { it.hostAddress }
                .firstOrNull { isHomeAddress(it) }
        }.getOrNull()

        /**
         * The page the QR code opens on the phone. The key stays after the `#` in the browser, which never sends it;
         * the page builds the link to Siansa from it. No key ever goes over the network in the clear.
         */
        fun page(address: String, port: Int): String = """<!doctype html>
<html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Set up your TV</title>
<style>
body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#000;color:#EEF2F5;
font-family:system-ui,sans-serif;text-align:center}
main{max-width:22rem;padding:2rem}
h1{font-size:1.6rem;margin:0 0 1rem}
p{color:#9DB4C8;line-height:1.5}
a.b{display:block;margin:2rem 0 1rem;padding:1rem;border-radius:999px;background:#FFB547;color:#000;font-weight:700;text-decoration:none;font-size:1.1rem}
</style></head><body><main>
<h1>Set up your TV</h1>
<p>Siansa on your phone asks which servers, libraries and services to set up on the TV, and sends only those.</p>
<a class="b" id="go" href="#">Open in Siansa</a>
<p>No Siansa on this phone? Pick “Type it in” on the TV instead.</p>
</main><script>
var k=location.hash.slice(1);
document.getElementById('go').href='${Pairing.SCHEME}://${Pairing.HOST}?tv='+encodeURIComponent('$address:$port')+'&k='+encodeURIComponent(k);
</script></body></html>"""
    }
}
