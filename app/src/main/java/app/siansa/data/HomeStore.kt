package app.siansa.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * What each of Home's rows showed last, kept in memory and on the phone (the owner, 30 Nov: "better caching … of data
 * like cards and listening on the phone").
 *
 * Home used to open with its rows empty and fill them in as each list was fetched, every time it came back. Now a row
 * shows what it showed last from the first frame, also after the app was closed, and what's fetched takes its place
 * when it's there: a row is never blank in between. A list fetched a moment ago isn't fetched again ([fresh]).
 *
 * One small file a row, in [dir]: `<name>.json` with the [Kept.key] it was fetched for (the library's version, the
 * day), when, and the list itself.
 */
class HomeStore(private val dir: File, private val now: () -> Long = System::currentTimeMillis) {
    /** A row's list as kept: what it was fetched for ([key]), when ([at]) and the list as JSON. */
    @Serializable
    data class Kept(val key: String, val at: Long, val json: String)

    /** A row's list in memory: [value], with the [key] and time it was fetched for. */
    class Held<T>(val key: String, val at: Long, val value: T)

    private val held = ConcurrentHashMap<String, Held<*>>()

    /** What row [name] showed last, if it's in memory: there at once, for Home's first frame. */
    @Suppress("UNCHECKED_CAST")
    fun <T> held(name: String): Held<T>? = held[name] as Held<T>?

    /** What row [name] showed last, from memory or else its file; null when it never showed anything (or can't be read). */
    suspend fun <T> read(name: String, serializer: KSerializer<T>): Held<T>? = held(name) ?: withContext(Dispatchers.IO) {
        runCatching {
            val file = file(name)
            if (!file.exists()) return@runCatching null
            val kept = AppJson.decodeFromString(Kept.serializer(), file.readText())
            Held(kept.key, kept.at, AppJson.decodeFromString(serializer, kept.json))
        }.getOrNull()?.also { held.putIfAbsent(name, it) }
    }

    /** Row [name] now shows [value], fetched for [key]: kept in memory at once, and on the phone. */
    suspend fun <T> keep(name: String, key: String, value: T, serializer: KSerializer<T>) {
        val at = now()
        held[name] = Held(key, at, value)
        withContext(Dispatchers.IO) {
            runCatching {
                dir.mkdirs()
                val file = file(name)
                val temp = File(file.path + ".tmp")
                temp.writeText(AppJson.encodeToString(Kept.serializer(), Kept(key, at, AppJson.encodeToString(serializer, value))))
                if (!temp.renameTo(file)) { temp.copyTo(file, overwrite = true); temp.delete() }
            }
        }
    }

    /**
     * Whether what's [held] needn't be fetched again: it was fetched for the same [key], less than [forMs] ago. With
     * [forMs] 0 it's always fetched again (and shown meanwhile).
     */
    fun fresh(held: Held<*>?, key: String, forMs: Long): Boolean = held != null && held.key == key && now() - held.at in 0 until forMs

    private val seen = ConcurrentHashMap<String, Any>()

    /**
     * What part [name] of Home showed last, for as long as the app runs: for what isn't a plain list to keep on the
     * phone (a card's songs, a mix's artists) but should still be there in the first frame when Home comes back.
     */
    @Suppress("UNCHECKED_CAST")
    fun <T> seen(name: String): T? = seen[name] as T?

    fun see(name: String, value: Any) { seen[name] = value }

    /** Forgets every row: another user, or another server. */
    fun clear() {
        held.clear()
        seen.clear()
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    private fun file(name: String) = File(dir, "$name.json")
}
