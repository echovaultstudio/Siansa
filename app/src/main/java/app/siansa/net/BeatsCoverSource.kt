package app.siansa.net

/**
 * A Siansa Beats mix's own cover (Siansa Beats 0.85):
 * a picture Siansa Beats draws for the mix, from a design its AI service made or one it made itself.
 *
 * A mix says where its cover is as a path at Siansa Beats ("api/mixes/cover/<key>?user=&v="). Here that's a cover id
 * of its own kind ([PREFIX] and the path), routed to [BeatsCoverSource], so it goes through the same cover cache,
 * memory keys and downloads as every album cover, as a book's does ([BookCoverSource]). Only a path under
 * `api/mixes/cover/` is ever taken: the address is always Siansa Beats' own, never one an answer names.
 */
object BeatsCovers {
    const val PREFIX = "beats-cover:"
    private const val PATH = "api/mixes/cover/"

    /** The sizes Siansa Beats draws: the smallest that's big enough is asked for. */
    private val SIZES = listOf(96, 300, 640)

    fun handles(id: String?): Boolean = id != null && id.startsWith(PREFIX)

    /** After a cover's path in its id: Siansa Beats draws it in a colour asked for (1.4), and can write its name on it or not. */
    private const val NAMED = "#named"
    private const val DRAWN = "#drawn"

    /**
     * The cover id for a mix's [path], or null when it isn't a mix's cover at Siansa Beats (an older one says none).
     * [named]: whether Siansa Beats can write the mix's name on it (its `cover_named`, 1.4); null from an older one,
     * whose covers are only ever asked for as they are.
     */
    fun idOf(path: String?, named: Boolean? = null): String? {
        val clean = path?.trim()?.removePrefix("/") ?: return null
        if (!clean.startsWith(PATH) || clean.length == PATH.length || ".." in clean || "://" in clean || '#' in clean) return null
        return PREFIX + clean + when (named) { null -> ""; true -> NAMED; false -> DRAWN }
    }

    /** Whether Siansa Beats can write the mix's name on the cover [id]. */
    fun canName(id: String?): Boolean = handles(id) && id!!.endsWith(NAMED)

    /**
     * The id of the same cover drawn as a card shows it: with the mix's name on it ([named], where it can be), for a
     * picture shown [tiny] (one artist, not a circle of them), and in [colour] ("glow", or one or two as
     * "rrggbb-rrggbb"; null for its pictures' own). An older Siansa Beats' cover stays as it is.
     */
    fun drawn(id: String, named: Boolean = false, tiny: Boolean = false, colour: String? = null): String {
        if ('#' !in id) return id
        val asked = listOfNotNull("name=1".takeIf { named && canName(id) }, "tiny=1".takeIf { tiny }, colour?.let { "colour=$it" })
        if (asked.isEmpty()) return id
        val path = id.substringBefore('#')
        return path + (if ('?' in path) "&" else "?") + asked.joinToString("&")
    }

    /**
     * Where the picture of [id] is at Siansa Beats' [base], [size] pixels a side or the next size up. Without the
     * mix's name on it (`name=0`, Siansa Beats 0.86.1), unless it's asked for ([drawn]).
     */
    fun url(base: String, id: String, size: Int?): String {
        val path = id.removePrefix(PREFIX).substringBefore('#')
        val px = SIZES.firstOrNull { it >= (size ?: 300) } ?: SIZES.last()
        return base.trimEnd('/') + "/" + path + (if ('?' in path) "&" else "?") + "size=$px" + if (NAME_ASKED.containsMatchIn(path)) "" else "&name=0"
    }

    private val NAME_ASKED = Regex("[?&]name=1(&|$)")

    /** Whether [url] is a mix's cover at Siansa Beats' [base]: the one picture request that carries the app's key. */
    fun isCover(base: String, url: String): Boolean = base.isNotBlank() && url.startsWith(base.trimEnd('/') + "/" + PATH)
}

/** The source a mix's cover id is routed to: only [MusicSource.coverUrl] is ever asked of it. */
class BeatsCoverSource(private val address: () -> String, music: MusicSource) : MusicSource by music {
    override fun coverUrl(id: String, size: Int?): String = BeatsCovers.url(address(), id, size)
}
