package app.siansa.mix

import app.siansa.net.DeezerAlbum
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Something new from an artist you play: who, and what (issue #1603). [servers]: their servers in Siansa Beats. */
@Serializable
data class NewRelease(
    val artist: String, val id: Long, val title: String, val released: String, val kind: String,
    val cover: String? = null, val link: String? = null, val servers: List<String> = emptyList(),
)

/** An artist's albums you don't have: how many of theirs the library has, of how many, and the ones it lacks. */
data class MissingAlbums(val have: Int, val total: Int, val albums: List<DeezerAlbum>)

/**
 * How Discover says albums (issue #1603): what kind, how long ago, and the filters over a list. Which albums are new
 * or missing is worked out by Siansa Beats (issue #1610).
 */
object DiscoverAlbums {
    /** The kinds a list can be narrowed to (issue #1605: "allow filtering new releases by single or album"). */
    enum class Kind(val label: String, val kinds: Set<String>) {
        ALL("All", emptySet()), ALBUMS("Albums", setOf("album")), EPS("EPs", setOf("ep")), SINGLES("Singles", setOf("single"))
    }

    /** Whether a release of the kind [kind] ("album", "ep", "single") shows under [filter]. */
    fun shows(filter: Kind, kind: String): Boolean = filter.kinds.isEmpty() || kind in filter.kinds

    /** The filters worth offering for releases of [kinds]: none when they're all one kind. */
    fun filters(kinds: Collection<String>): List<Kind> {
        val some = Kind.entries.filter { it != Kind.ALL && kinds.any { k -> k in it.kinds } }
        return if (some.size < 2) emptyList() else listOf(Kind.ALL) + some
    }

    private fun daysAgo(released: String, today: LocalDate): Long? =
        runCatching { ChronoUnit.DAYS.between(LocalDate.parse(released), today) }.getOrNull()

    /** "Album", "EP", "Single". */
    fun kindWord(kind: String): String = when (kind) {
        "ep" -> "EP"
        "single" -> "Single"
        else -> "Album"
    }

    /** "today", "yesterday", "5 days ago", "3 weeks ago", "2 months ago"; "" when the day isn't known. */
    fun ago(released: String, today: LocalDate): String {
        val days = daysAgo(released, today) ?: return ""
        return when {
            days <= 0 -> "today"
            days == 1L -> "yesterday"
            days < 14 -> "$days days ago"
            days < 60 -> "${days / 7} weeks ago"
            else -> "${days / 30} months ago"
        }
    }

    /** The year an album came out, or "" when Deezer doesn't say. */
    fun year(released: String): String = released.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty()
}
