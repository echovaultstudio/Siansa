package app.siansa.mix

import kotlinx.serialization.Serializable

/**
 * An artist you don't have yet, suggested because it's like artists you play. Worked out by Siansa Beats each night
 * from your listening (issue #1610), with Deezer's photo, albums and fans.
 */
@Serializable
data class SuggestedArtist(
    val name: String,
    val photo: String,
    val albums: Int = 0,
    val fans: Int = 0,
    /** Deezer page, to listen or read more. */
    val link: String? = null,
    /** The artists you like that it's similar to, most liked first. */
    val because: List<String> = emptyList(),
    /** Siansa Beats' ids of the music servers the artists it's like are on: left out with them. */
    val servers: List<String> = emptyList(),
    /** Its id on Deezer, for a preview. */
    val deezerId: Long? = null,
)

/** The users on this phone Discover leaves out, kept as "2,3" (issue #1600). */
object SuggestionSeeds {
    /** The ids in a stored "2,3". */
    fun parse(stored: String): Set<Int> = stored.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()

    fun format(off: Set<Int>): String = off.sorted().joinToString(",")

    /** [off] with [user] turned off or back on; never every one of [shown] off, as nothing would be left to go on. */
    fun toggled(off: Set<Int>, user: Int, shown: Collection<Int>): Set<Int> {
        val next = if (user in off) off - user else off + user
        return if (shown.all { it in next }) off else next.intersect(shown.toSet())
    }

    /**
     * Siansa Beats' ids of the servers to leave out: those of the users [off], unless a user who's on is on the same
     * server. [serverOf] is Siansa Beats' id for a user's server, null when it names none.
     */
    fun beatsServersOff(off: Set<Int>, shown: Collection<Int>, serverOf: (Int) -> String?): Set<String> {
        if (off.isEmpty()) return emptySet()
        val on = shown.filter { it !in off }.mapNotNull(serverOf).toSet()
        return off.mapNotNull(serverOf).filter { it !in on }.toSet()
    }
}
