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

    /** After a cover's path in its id: Siansa Beats 1.4 or newer drew it, and the app may write the mix's name on it or not. */
    private const val NAMED = "#named"
    private const val DRAWN = "#drawn"

    /**
     * The cover id for a mix's [path], or null when it isn't a mix's cover at Siansa Beats (an older one says none).
     * [named]: whether the mix's name goes on it (its `cover_named`, 1.4); null from an older one, whose covers are only
     * ever shown as they are. The others are asked for as their pictures alone (`colour=none`, 1.4.3; one before that
     * answers with its own colour in them), as the card they're on is painted here.
     */
    fun idOf(path: String?, named: Boolean? = null): String? {
        val clean = path?.trim()?.removePrefix("/") ?: return null
        if (!clean.startsWith(PATH) || clean.length == PATH.length || ".." in clean || "://" in clean || '#' in clean) return null
        return PREFIX + if (named == null) clean else clean.with("colour=none") + if (named) NAMED else DRAWN
    }

    /** This path with [more] asked. */
    private fun String.with(more: String): String = this + (if ('?' in this) "&" else "?") + more

    /** Whether the mix's name goes on the cover [id], in Siansa Beats' large letters. */
    fun canName(id: String?): Boolean = handles(id) && id!!.endsWith(NAMED)

    /**
     * The id of the same cover for a picture shown small: one album, not several. An older Siansa Beats' cover stays as
     * it is. Its colour and the mix's name are the app's own to paint, so neither is ever asked for.
     */
    fun tiny(id: String): String = if ('#' !in id) id else id.substringBefore('#').with("tiny=1")

    /**
     * Where the picture of [id] is at Siansa Beats' [base], [size] pixels a side or the next size up, without the mix's
     * name on it (`name=0`, Siansa Beats 0.86.1).
     */
    fun url(base: String, id: String, size: Int?): String {
        val path = id.removePrefix(PREFIX).substringBefore('#')
        val px = SIZES.firstOrNull { it >= (size ?: 300) } ?: SIZES.last()
        return base.trimEnd('/') + "/" + path.with("size=$px&name=0")
    }

    /** Whether [url] is a mix's cover at Siansa Beats' [base]: the one picture request that carries the app's key. */
    fun isCover(base: String, url: String): Boolean = base.isNotBlank() && url.startsWith(base.trimEnd('/') + "/" + PATH)
}

/** The source a mix's cover id is routed to: only [MusicSource.coverUrl] is ever asked of it. */
class BeatsCoverSource(private val address: () -> String, music: MusicSource) : MusicSource by music {
    override fun coverUrl(id: String, size: Int?): String = BeatsCovers.url(address(), id, size)
}
