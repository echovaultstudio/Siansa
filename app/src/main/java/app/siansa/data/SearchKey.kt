package app.siansa.data

/**
 * What a song is searched by, kept with it ([app.siansa.data.db.SongEntity.searchKey]): its title, artist, album and
 * then each artist credited on it, normalised ([normalizeKey]) and without their spaces, with a [MARK] between them. The
 * spaces are left out so "im" finds "I'm" ("i m" normalised) and "dont" finds "Don't" (issue #661). No name has a mark
 * in it, so nothing typed is found across the end of one name and the start of the next.
 */
object SearchKey {
    const val MARK = '|'
    /** The character after [MARK]: the keys of the songs called so and so are between its name with one and with the other. */
    const val AFTER_MARK = '}'
    /** The title, the artist and the album; the credited artists come after these. */
    private const val NAMES = 3

    fun of(title: String, artist: String, album: String, credited: List<ArtistRef>): String =
        (listOf(title, artist, album) + credited.map { it.name }).joinToString(MARK.toString()) { compact(it) }

    /** [value] normalised, without its spaces. */
    fun compact(value: String): String = normalizeKey(value).replace(" ", "")

    /** The title, artist and album of [key]: the same for two copies of a song. */
    fun song(key: String): String = end(key, NAMES).let { if (it < 0) key else key.substring(0, it) }

    /** The artist of [key]. */
    fun artist(key: String): String = key.substring(end(key, 1) + 1).substringBefore(MARK)

    /** The credited artists of [key], a [MARK] before each; empty when there are none. */
    fun credited(key: String): String = end(key, NAMES).let { if (it < 0) "" else key.substring(it) }

    /** Where the [count]th name of [key] ends: the place of the mark after it, or -1 when the key ends there. */
    private fun end(key: String, count: Int): Int {
        var at = -1
        repeat(count) {
            at = key.indexOf(MARK, at + 1)
            if (at < 0) return -1
        }
        return at
    }
}
