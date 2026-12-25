package app.siansa.log

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.InputStream

/** One call of a stack: Siansa's or Android's own code, or a native library's ([module]). */
data class CrashFrame(val module: String, val function: String, val file: String? = null, val line: Int = 0) {
    val inApp: Boolean get() = module.startsWith(CrashEvent.OWN)
    val name: String get() = if (module.isEmpty()) function else "$module.$function"

    companion object {
        fun of(at: StackTraceElement) = CrashFrame(at.className, at.methodName, at.fileName, at.lineNumber)
    }
}

/** How the app closed when it couldn't say so itself. [frames] from the innermost call out. */
class CrashExit(val type: String, val message: String, val frames: List<CrashFrame>, val timeMs: Long)

/**
 * Freezes and crashes in native code (the audio decoder, the image library), which end the app before it can write anything
 * down: Android 11 and newer keeps a record of them, read at the next start. Crashes of the app's own code are left out,
 * [Crashes.keep] has those.
 */
object CrashExits {
    const val FREEZE = "Freeze"
    const val NATIVE = "Native crash"

    fun since(context: Context, sinceMs: Long): List<CrashExit> = if (Build.VERSION.SDK_INT < 30) emptyList() else read(context, sinceMs)

    @RequiresApi(30)
    private fun read(context: Context, sinceMs: Long): List<CrashExit> {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return emptyList()
        // One from before an update would be told as the new version's.
        val updated = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        return manager.getHistoricalProcessExitReasons(context.packageName, 0, 10)
            .filter { it.timestamp > maxOf(sinceMs, updated) }
            .mapNotNull { exit ->
                when (exit.reason) {
                    ApplicationExitInfo.REASON_ANR -> CrashExit(FREEZE, "", trace(exit) { mainThread(it.bufferedReader().readText()) }.orEmpty(), exit.timestamp)
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> {
                        val stone = trace(exit) { Tombstone.read(it.readBytes()) }
                        CrashExit(NATIVE, stone?.signal.orEmpty(), stone?.frames.orEmpty(), exit.timestamp)
                    }
                    else -> null
                }
            }.sortedBy { it.timeMs }
    }

    @RequiresApi(30)
    private fun <T> trace(exit: ApplicationExitInfo, read: (InputStream) -> T): T? =
        runCatching { exit.traceInputStream?.use(read) }.onFailure { AppLog.d("Crashes", "No trace for how it closed: ${it.message}") }.getOrNull()

    private val JAVA_FRAME = Regex("""^\s*at (.+)\.([^.(]+)\((?:([^:)]*)(?::(\d+))?)\)""")

    /** The main thread's calls in Android's record of a freeze: what kept the app from answering. */
    fun mainThread(trace: String): List<CrashFrame> = trace.lineSequence()
        .dropWhile { !it.startsWith("\"main\"") }.drop(1).takeWhile { it.isNotBlank() }
        .mapNotNull { JAVA_FRAME.find(it)?.destructured }
        .map { (module, function, file, line) -> CrashFrame(module, function, file.ifEmpty { null }, line.toIntOrNull() ?: 0) }
        .toList()
}

/**
 * Android's record of a native crash (its tombstone, a protobuf message: debuggerd's tombstone.proto), only the parts that say
 * what broke: the signal, and the crashed thread's calls with their library's file name. Its log lines, memory, open files
 * and abort message could hold a song or an address, and are never read.
 */
class Tombstone(val signal: String, val frames: List<CrashFrame>) {
    companion object {
        private const val TID = 6
        private const val SIGNAL = 10
        private const val THREADS = 16

        fun read(bytes: ByteArray): Tombstone {
            val all = Proto(bytes)
            val signal = all.message(SIGNAL)
            val crashed = all.number(TID)
            // A map is a list of entries: the key is 1, the thread is 2.
            val thread = all.messages(THREADS).firstOrNull { it.number(1) == crashed }?.message(2)
            return Tombstone(listOfNotNull(signal?.text(2), signal?.text(4)).joinToString(" "), thread?.messages(4).orEmpty().map(::frame))
        }

        private fun frame(at: Proto): CrashFrame {
            val library = at.text(6).orEmpty().substringAfterLast('/')
            // Without a name, how far into the library it is: a build's symbols turn that back into a name.
            return CrashFrame(library, at.text(4).orEmpty().ifEmpty { "0x" + at.number(1).toString(16) })
        }
    }
}

/** The fields of a protobuf message, by their numbers; enough to read a [Tombstone] without a library for it. */
internal class Proto(private val bytes: ByteArray) {
    private val numbers = HashMap<Int, Long>()
    private val parts = HashMap<Int, MutableList<ByteArray>>()
    private var at = 0

    init {
        while (at < bytes.size) {
            val tag = varint()
            val field = (tag ushr 3).toInt()
            when ((tag and 7).toInt()) {
                0 -> numbers[field] = varint()
                1 -> skip(8)
                2 -> parts.getOrPut(field) { mutableListOf() } += take(varint())
                5 -> skip(4)
                else -> error("Not a protobuf message")
            }
        }
    }

    fun number(field: Int): Long = numbers[field] ?: 0
    fun text(field: Int): String? = parts[field]?.last()?.decodeToString()
    fun message(field: Int): Proto? = parts[field]?.last()?.let(::Proto)
    fun messages(field: Int): List<Proto> = parts[field].orEmpty().map(::Proto)

    private fun varint(): Long {
        var value = 0L
        var shift = 0
        while (true) {
            val b = bytes[at++].toLong()
            value = value or ((b and 0x7f) shl shift)
            if (b >= 0) return value
            shift += 7
            check(shift < 70) { "Not a protobuf message" }
        }
    }

    private fun take(size: Long): ByteArray {
        require(size in 0..(bytes.size - at).toLong()) { "Not a protobuf message" }
        return bytes.copyOfRange(at, at + size.toInt()).also { at += size.toInt() }
    }

    private fun skip(size: Int) { take(size.toLong()) }
}
