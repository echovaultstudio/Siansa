package app.siansa.data

import android.content.Context
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * Shortcuts the listener put at the top of Home themselves (the owner, 30 Nov: "the shortcut cards doesn't actually allow
 * adding a shortcut"): pinned from a page's pin, first in Shortcuts in the order set in its cog, the rest filled as
 * [ShortcutFill] says. A mix is pinned by its kind ([shortcutRoute]): Rediscover, On repeat, New for you… open the
 * newest one.
 */
class PinnedShortcuts(context: Context) {
    private val json = JsonFile(File(context.filesDir, Users.scoped("pinned_shortcuts.json")), ListSerializer(RecentPlay.serializer())) { emptyList() }

    val state: StateFlow<List<RecentPlay>?> = json.state

    suspend fun all(): List<RecentPlay> = json.read()

    suspend fun pin(shortcut: RecentPlay) = json.update { pinnedWith(it, shortcut) }

    suspend fun unpin(route: String) = json.update { list -> list.filter { it.route != route } }

    /** Moves the shortcut to [route] [by] places (−1 up, +1 down). */
    suspend fun move(route: String, by: Int) = json.update { movedPin(it, route, by) }

    companion object {
        /** As many as the most tiles Shortcuts shows: four rows of three. */
        const val MAX = 12
    }
}

/** [list] with [shortcut] last, once; a page pinned already keeps its place. At most [PinnedShortcuts.MAX]. */
fun pinnedWith(list: List<RecentPlay>, shortcut: RecentPlay): List<RecentPlay> =
    if (list.any { it.route == shortcut.route }) list else (list + shortcut).takeLast(PinnedShortcuts.MAX)

/** [list] with the shortcut to [route] moved [by] places, kept within the list. */
fun movedPin(list: List<RecentPlay>, route: String, by: Int): List<RecentPlay> {
    val from = list.indexOfFirst { it.route == route }
    if (from < 0) return list
    val to = (from + by).coerceIn(0, list.lastIndex)
    if (to == from) return list
    return list.toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * What a page is pinned as: its own route, but a mix by its kind (`latest/<selector>`), as mixes are made again each
 * day and a day's one is gone after a while (the owner, 30 Nov: "pin the Siansa mixes as shortcuts, for example
 * Rediscover or New for you, On repeat"). [mixSelector] is the mix's kind, "" for none.
 */
fun shortcutRoute(route: String, mixSelector: String?): String =
    if (route.startsWith("mix/") && !mixSelector.isNullOrBlank()) "$LATEST_MIX${mixSelector}" else route

/** A shortcut to the newest mix of a kind: `latest/beats-rediscover`, `latest/you-repeat`. */
const val LATEST_MIX = "latest/"

/** What fills Shortcuts after what's pinned (the owner, 30 Nov). */
enum class ShortcutFill(val id: String, val label: String, val short: String) {
    /** What you played last, then today's mixes, playlists and recent albums: as Shortcuts always was. */
    RECENT("recent", "Recently played", "Played"),
    /** Your mixes: Siansa Beats' while it makes Home's, else this phone's of today. */
    MIXES("mixes", "Your mixes", "Mixes"),
    PLAYLISTS("playlists", "Your playlists", "Playlists"),
    /** Only what's pinned. */
    NONE("none", "Nothing", "Nothing");

    companion object {
        fun of(id: String?): ShortcutFill = entries.firstOrNull { it.id == id } ?: RECENT
    }
}
