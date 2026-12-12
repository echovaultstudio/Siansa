package app.siansa.net

/**
 * A Siansa Beats mix's own cover (Siansa Beats 0.85; the owner, 7 Dec: "allow Siansa Dev to show the new AI images"):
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

    /** The cover id for a mix's [path], or null when it isn't a mix's cover at Siansa Beats (an older one says none). */
    fun idOf(path: String?): String? {
        val clean = path?.trim()?.removePrefix("/") ?: return null
        if (!clean.startsWith(PATH) || clean.length == PATH.length || ".." in clean || "://" in clean) return null
        return PREFIX + clean
    }

    /**
     * Where the picture of [id] is at Siansa Beats' [base], [size] pixels a side or the next size up. Without the
     * mix's name on it (`name=0`, Siansa Beats 0.86.1): a card here puts its name where its row's look says.
     */
    fun url(base: String, id: String, size: Int?): String {
        val path = id.removePrefix(PREFIX)
        val px = SIZES.firstOrNull { it >= (size ?: 300) } ?: SIZES.last()
        return base.trimEnd('/') + "/" + path + (if ('?' in path) "&" else "?") + "size=$px&name=0"
    }

    /** Whether [url] is a mix's cover at Siansa Beats' [base]: the one picture request that carries the app's key. */
    fun isCover(base: String, url: String): Boolean = base.isNotBlank() && url.startsWith(base.trimEnd('/') + "/" + PATH)
}

/** The source a mix's cover id is routed to: only [MusicSource.coverUrl] is ever asked of it. */
class BeatsCoverSource(private val address: () -> String, music: MusicSource) : MusicSource by music {
    override fun coverUrl(id: String, size: Int?): String = BeatsCovers.url(address(), id, size)
}
