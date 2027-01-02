package app.siansa.playback

import android.app.Application
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import android.os.SystemClock
import app.siansa.AppGraph
import app.siansa.SiansaApp
import app.siansa.data.AppSettings
import app.siansa.data.Song
import app.siansa.data.TestKeyStore
import kotlinx.coroutines.cancel
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowAudioTrack
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import org.robolectric.util.reflector.Direct
import org.robolectric.util.reflector.ForType
import org.robolectric.util.reflector.Reflector.reflector
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * Siansa's real playback on the build machine: [PlaybackService] with its player and mixer, reached by the app's own
 * [PlayerConnection] and playing songs from a small Navidrome ([server]) out of a sound card that keeps the test's clock
 * ([TestSoundCard]). Time only passes in [pass] and [waitFor], many times faster than a real one.
 */
class TestPhone(private val app: Application, change: (AppSettings) -> AppSettings = { it }) {
    val server = TestServer()
    val graph: AppGraph
    val music: PlayerConnection get() = graph.player
    val state: PlayerState get() = music.state.value
    val service: PlaybackService get() = running.get()
    private val running: ServiceController<PlaybackService>

    /** The song that's heard now, or null while nothing is. */
    val playing: String? get() = state.current?.id.takeIf { state.isPlaying }

    private val wifi = ShadowNetworkCapabilities.newInstance().also {
        shadowOf(it).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    init {
        TestKeyStore.install()
        TestSoundCard.on()
        val network = app.getSystemService(ConnectivityManager::class.java)
        shadowOf(network).setNetworkCapabilities(network.activeNetwork, wifi)
        graph = AppGraph(app)
        graph.settings.save(change(AppSettings(navidromeUrl = server.address, navidromeUser = "listener", navidromePassword = "secret")))
        running = Robolectric.buildService(PlaybackService::class.java)
        // The service asks its application for the graph. The app's own start-up does far more (syncing, background
        // work), so the service gets an application that has only this one.
        val siansa = SiansaApp()
        ReflectionHelpers.callInstanceMethod<Unit>(ContextWrapper::class.java, siansa, "attachBaseContext", ClassParameter.from(Context::class.java, app))
        ReflectionHelpers.setField(siansa, "graph", graph)
        ReflectionHelpers.setField(Service::class.java, service, "mApplication", siansa)
        running.create()
        val bind = Intent("androidx.media3.session.MediaSessionService").setComponent(ComponentName(app, PlaybackService::class.java))
        shadowOf(app).setComponentNameAndServiceForBindService(bind.component, service.onBind(bind))
        graph.connection.check("test")
        waitFor("the server to answer") { graph.connection.current.server == true }
    }

    private fun step() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP_MS))
        // The mixer and the player work on threads of their own: they get to finish this moment's work.
        Thread.sleep(1)
        var tries = 0
        while (!TestSoundCard.caughtUp() && tries++ < 50) Thread.sleep(1)
    }

    /** Lets [seconds] go by. */
    fun pass(seconds: Double) = repeat((seconds * 1000 / STEP_MS).toInt()) { step() }

    /** Lets time go by until [done], and fails when that takes more than [seconds]. */
    fun waitFor(what: String, seconds: Int = 30, done: () -> Boolean) {
        val until = SystemClock.elapsedRealtime() + seconds * 1000L
        while (!done()) {
            assertTrue("Waited $seconds s for $what. Now: ${state.current?.id} playing=${state.isPlaying} at ${music.positionMs()} ms, asked: ${server.asked}", SystemClock.elapsedRealtime() < until)
            step()
        }
    }

    /** Flight mode, at once: no network, and what was still coming in breaks off. Or the network is back. */
    fun flightMode(on: Boolean) {
        val network = app.getSystemService(ConnectivityManager::class.java)
        val none = ShadowNetworkCapabilities.newInstance()
        shadowOf(network).setNetworkCapabilities(network.activeNetwork, if (on) none else wifi)
        server.away = on
        shadowOf(network).networkCallbacks.toList().forEach { if (on) it.onLost(network.activeNetwork!!) else it.onAvailable(network.activeNetwork!!) }
    }

    fun close() {
        running.destroy()
        server.close()
        TestSoundCard.off()
        // Nothing of it goes on in the background, or is kept in memory, while the next test runs.
        graph.scope.cancel()
        graph.songCache.release()
        graph.history.close()
        TestKeyStore.uninstall()
    }

    companion object {
        private const val STEP_MS = 20L

        fun songs(vararg ids: String, seconds: Int = 20) = ids.map { Song(id = it, title = "Song $it", artist = "Northlane", album = "Alien", albumId = "al", durationSec = seconds) }
    }
}

/**
 * A Navidrome whose songs are silent WAV files of [seconds]. What it was [asked] for, and what goes wrong with it. It's
 * an Audiobookshelf too, whose every book has three such files, asked for as "file b1 1" to "file b1 3".
 */
class TestServer {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val address = "http://127.0.0.1:${socket.localPort}"
    /** Each request but pings, in order: "stream s1 raw", "scrobble s1 now", "scrobble s1 played". */
    val asked = CopyOnWriteArrayList<String>()
    /** From which byte each stream was asked for, in order. */
    val from = CopyOnWriteArrayList<Int>()
    /** What a song is answered with instead of its sound: an HTTP status. */
    val refuses = ConcurrentHashMap<String, Int>()
    /** Where the listener is in each book, in seconds, and the books they finished. */
    val places = ConcurrentHashMap<String, Double>()
    val finished: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** When another device last listened, epoch ms. */
    @Volatile var listenedAt = 0L
    /** How often a book's place was asked for. */
    @Volatile var placesAsked = 0
    /** Books aren't started: the call stays without an answer, as when the phone is away from home. */
    @Volatile var silent = false
    /** Songs whose original can't be decoded; converted to Opus they can. */
    val undecodable: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** Songs sent as MP3, whatever is asked for: nothing on the build machine decodes it. */
    val mp3: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile var seconds = 20

    /** Out of reach: every call breaks off, also the ones under way. */
    @Volatile var away = false
        set(value) {
            field = value
            if (value) calls.forEach { runCatching { it.close() } }
        }
    private val calls: MutableSet<Socket> = ConcurrentHashMap.newKeySet()

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) runCatching {
                val call = socket.accept()
                calls += call
                if (away) call.close()
                thread(isDaemon = true) {
                    runCatching { call.use(::answer) }
                    calls -= call
                }
            }
        }
    }

    fun close() = socket.close()

    private fun answer(call: Socket) {
        val sent = call.getInputStream().bufferedReader()
        val (method, address) = sent.readLine().split(' ')
        val headers = generateSequence { sent.readLine()?.ifEmpty { null } }.toList()
        val params = address.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
        val id = params["id"].orEmpty()
        val out = call.getOutputStream()
        val length = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }?.substringAfter(':')?.trim()?.toInt() ?: 0
        val told = CharArray(length).also { var at = 0; while (at < length) at += sent.read(it, at, length - at) }.concatToString()
        fun sound(body: ByteArray, refused: Int? = null) {
            val from = headers.firstOrNull { it.startsWith("Range:", ignoreCase = true) }?.substringAfter("bytes=")?.substringBefore('-')?.toInt() ?: 0
            this.from += from
            val head = when {
                refused != null -> "$refused No\r\nContent-Length: 0"
                from > 0 -> "206 Partial Content\r\nContent-Type: audio/wav\r\nContent-Range: bytes $from-${body.size - 1}/${body.size}\r\nContent-Length: ${body.size - from}"
                else -> "200 OK\r\nContent-Type: audio/wav\r\nContent-Length: ${body.size}"
            }
            out.write("HTTP/1.1 $head\r\nConnection: close\r\n\r\n".toByteArray())
            if (refused == null) out.write(body, from, body.size - from)
        }
        fun json(body: String) =
            out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
        val path = address.substringBefore('?').trim('/').split('/')
        if (path[0] == "file") {
            asked += path.joinToString(" ")
            return sound(wav(seconds))
        }
        if (path[0] == "api") return json(shelf(method, path, told))
        when (address.substringBefore('?').substringAfterLast('/')) {
            "stream" -> {
                val format = params["format"] ?: "raw"
                asked += "stream $id $format"
                val refused = refuses[id]
                val body = when {
                    id in mp3 -> silentMp3()
                    id in undecodable && format == "raw" -> ByteArray(4_000) { 7 }
                    else -> wav(seconds)
                }
                sound(body, refused)
            }
            else -> {
                if ("/scrobble" in address) asked += "scrobble $id ${if (params["submission"] == "false") "now" else "played"}"
                json("""{"subsonic-response":{"status":"ok","version":"1.16.1"}}""")
            }
        }
        out.flush()
    }

    /** Audiobookshelf's part: a book's session is named after the book. */
    private fun shelf(method: String, path: List<String>, told: String): String {
        val id = path.getOrNull(if (path[1] == "me") 3 else 2).orEmpty()
        Regex(""""currentTime":([0-9.]+)""").find(told)?.let { places[id] = it.groupValues[1].toDouble() }
        if ("\"isFinished\":true" in told) finished += id
        if (path[1] == "me" && method == "GET" && id.isNotEmpty()) placesAsked++
        while (silent && path.last() == "play") Thread.sleep(20)
        return when {
            path.last() == "play" -> """{"id":"$id","startTime":${places[id] ?: 0.0},"duration":${3 * seconds},"audioTracks":[${
                (1..3).joinToString { """{"startOffset":${(it - 1) * seconds},"duration":$seconds,"contentUrl":"/file/$id/$it"}""" }}]}"""
            path[1] == "me" && method == "GET" -> """{"libraryItemId":"$id","currentTime":${places[id] ?: 0.0},"duration":${3 * seconds},"lastUpdate":$listenedAt}"""
            else -> "{}"
        }
    }

    /** Some seconds of empty MP3 frames: 128 kbit/s, 44.1 kHz, 417 bytes each. */
    private fun silentMp3(): ByteArray {
        val frame = ByteArray(417).also { intArrayOf(0xFF, 0xFB, 0x90, 0x00).forEachIndexed { i, b -> it[i] = b.toByte() } }
        return ByteArray(frame.size * 400) { frame[it % frame.size] }
    }

    private fun wav(seconds: Int): ByteArray {
        val rate = 8_000
        val sound = rate * 2 * seconds
        return ByteBuffer.allocate(44 + sound).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + sound).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(sound).array()
    }
}

/**
 * An output that takes sound as fast as it plays it, by the test's clock. Robolectric's own takes none of the mixer's
 * sound (floats), so nothing would ever be heard. A book's player writes 16-bit sound of the file's own rate instead.
 */
@Implements(AudioTrack::class)
@Suppress("unused", "FunctionName")
class TestSoundCard : ShadowAudioTrack() {
    @Volatile private var frames = 0L
    /** When frame 0 would have been heard, had the sound never stopped. */
    @Volatile private var since = 0L

    private fun now() = SystemClock.uptimeMillis()
    private fun heard(): Long = minOf(frames, ((stuckAt ?: pausedAt ?: now()) - since) * rate / 1000)

    @RealObject private lateinit var track: AudioTrack
    @Volatile private var rate = RATE
    /** Since when a book's sound is paused: none of it is heard meanwhile. */
    @Volatile private var pausedAt: Long? = null

    /** A book's sound: as much as there's room for, without waiting. */
    @Implementation
    override fun native_write_native_bytes(data: ByteBuffer, position: Int, size: Int, format: Int, blocking: Boolean): Int {
        rate = track.sampleRate
        if (heard() >= frames) since = (pausedAt ?: now()) - frames * 1000 / rate
        val frameBytes = 2 * track.channelCount
        val taken = minOf(size / frameBytes, (rate / 2 - (frames - heard())).toInt().coerceAtLeast(0))
        frames += taken
        if (taken > 0) bookWrite = now()
        book = this
        return taken * frameBytes
    }

    /** A book that plays has less than a fifth of a second left, though it was still being written just now. */
    private fun runsDry() = pausedAt == null && frames - heard() < rate / 5 && now() - bookWrite <= 500

    @Implementation
    protected fun pause() {
        if (pausedAt == null) pausedAt = now()
        reflector(AudioTrackReflector::class.java, track).pause()
    }

    @Implementation
    override fun play() {
        pausedAt?.let { since += now() - it }
        pausedAt = null
        reflector(AudioTrackReflector::class.java, track).play()
    }

    @ForType(AudioTrack::class)
    private interface AudioTrackReflector {
        @Direct fun pause()
        @Direct fun play()
    }

    @Implementation
    protected fun native_write_float(data: FloatArray, offset: Int, size: Int, format: Int, blocking: Boolean): Int {
        // It ran dry, or just started: what comes now is heard from now.
        if (heard() >= frames) since = now() - frames * 1000 / RATE
        frames += size / 2
        while (!off && frames - heard() > AHEAD) {
            waiting = true
            Thread.sleep(0, 200_000)
        }
        waiting = false
        lastWrite = now()
        return size
    }

    @Implementation
    override fun getPlaybackHeadPosition(): Int = heard().toInt()

    @Implementation
    protected fun native_get_timestamp(stamp: LongArray): Int {
        // A book's player goes by the playback position alone.
        if (track.audioFormat != AudioFormat.ENCODING_PCM_FLOAT) return AudioTrack.ERROR_INVALID_OPERATION
        stamp[0] = heard()
        stamp[1] = System.nanoTime()
        return AudioTrack.SUCCESS
    }

    companion object {
        private const val RATE = 44_100
        private const val AHEAD = RATE / 10
        @Volatile private var off = false
        @Volatile private var waiting = false
        @Volatile private var lastWrite = 0L

        /** Since when the output takes no more sound, though it's asked to play. */
        @Volatile private var stuckAt: Long? = null
        fun stuck(on: Boolean) { stuckAt = if (on) SystemClock.uptimeMillis() else null }

        @Volatile private var bookWrite = 0L
        @Volatile private var book: TestSoundCard? = null

        /** Whether the mixer has written all that this moment takes, or has nothing to write; the book's player too. */
        fun caughtUp() = (waiting || SystemClock.uptimeMillis() - lastWrite > 500) && book?.runsDry() != true

        /** Lets go of a mixer still waiting to write, so it can end. */
        fun off() { off = true }
        fun on() { off = false; stuckAt = null; waiting = false; lastWrite = 0L; bookWrite = 0L; book = null }
    }
}
