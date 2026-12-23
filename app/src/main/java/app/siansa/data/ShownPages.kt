package app.siansa.data

/**
 * What each page showed last while the app has been running: a page opened again, or come back to, has its name, its
 * picture and its songs in its first frame, and is read again behind that. Pages used to start empty every time and
 * fill themselves in, the name first, then its picture, which showed as a flash.
 *
 * What a page showed counts for as long as the library is the one it was read from ([version]): after a sync, or once
 * other libraries are chosen, pages start afresh.
 */
class ShownPages(private val version: () -> Int = { 0 }, private val most: Int = MOST) {
    private class Shown(val version: Int, val parts: HashMap<String, Any> = HashMap())

    private val pages = LinkedHashMap<String, Shown>(most, 0.75f, true)

    /** What [page] (its route) showed last as its [part], or null when that isn't kept (any more). */
    @Suppress("UNCHECKED_CAST")
    @Synchronized
    fun <T : Any> of(page: String, part: String): T? = pages[page]?.takeIf { it.version == version() }?.parts?.get(part) as T?

    /** [page] shows [value] as its [part] now; null when it has nothing of that. */
    @Synchronized
    fun keep(page: String, part: String, value: Any?) {
        val now = version()
        val shown = pages[page]?.takeIf { it.version == now } ?: Shown(now).also { pages[page] = it }
        if (value == null) shown.parts.remove(part) else shown.parts[part] = value
        while (pages.size > most) pages.remove(pages.keys.first())
    }

    private companion object {
        /** The pages last opened that are kept: an artist's holds all their songs, so not every page of a long evening. */
        const val MOST = 24
    }
}
