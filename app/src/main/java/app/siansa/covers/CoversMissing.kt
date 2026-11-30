package app.siansa.covers

import android.content.Context
import app.siansa.log.AppLog
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The pictures the server had none of, and the day it said so, kept on the phone: the cover download asks for those
 * again after [AGAIN_DAYS], not on every run.
 *
 * Each run used to ask for every one of them anew (the owner's log, 30 Nov: about 900 requests in half a minute for
 * artists' photos and disc covers, none of them new; his library has thousands the server has no picture for). They
 * still come once the server has them: within a week by the download, and at once wherever one is shown, as pages
 * ask the server themselves. Download covers now in Settings asks for all of them again.
 */
class CoversMissing(private val file: File, private val today: Long = System.currentTimeMillis() / DAY_MS) {
    private val asked = ConcurrentHashMap<String, Long>()

    init {
        runCatching {
            if (file.exists()) file.forEachLine { line ->
                val day = line.substringBefore(' ').toLongOrNull() ?: return@forEachLine
                val id = line.substringAfter(' ', "")
                // Old enough to ask again: not kept.
                if (id.isNotEmpty() && waits(day, today)) asked[id] = day
            }
        }.onFailure { AppLog.w("Covers", "Couldn't read the pictures the server has none of: ${it.message}") }
    }

    val size: Int get() = asked.size

    /** Whether [id] was asked for lately and the server had no picture: not asked for again yet. */
    fun waits(id: String): Boolean = asked[id]?.let { waits(it, today) } == true

    /** The server has no picture for [id] today. */
    fun none(id: String) { asked.putIfAbsent(id, today) }

    /** [id] has a picture now. */
    fun came(id: String) { asked.remove(id) }

    fun save() {
        runCatching {
            file.parentFile?.mkdirs()
            val temp = File(file.path + ".tmp")
            temp.bufferedWriter().use { out -> asked.forEach { (id, day) -> out.write("$day $id\n") } }
            if (!temp.renameTo(file)) { temp.copyTo(file, overwrite = true); temp.delete() }
        }.onFailure { AppLog.w("Covers", "Couldn't keep the pictures the server has none of: ${it.message}") }
    }

    companion object {
        const val AGAIN_DAYS = 7L
        private const val DAY_MS = 86_400_000L

        /** Asked on [day]: not again before [AGAIN_DAYS] have gone by. */
        fun waits(day: Long, today: Long): Boolean = today - day in 0 until AGAIN_DAYS

        fun file(context: Context): File = File(context.filesDir, "covers-missing.txt")

        /** Forgets them all: the next run asks the server for every picture again. */
        fun clear(context: Context) { file(context).delete() }
    }
}
