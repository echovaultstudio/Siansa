package app.siansa.ui

import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import app.siansa.data.picture
import androidx.compose.runtime.setValue
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.Mix
import app.siansa.data.Playlist
import app.siansa.data.RecentPlay
import app.siansa.data.Song

/** The songs of a pinned mix read for its picture: enough for four different covers. */
internal const val PIN_COVERS = 12

/** The most shortcuts on Home, and the fewest (Settings › Home, issue #934). */
internal const val QUICK_COUNT = 8
internal const val QUICK_MIN = 2

/** How many rows of shortcut tiles can be chosen. */
internal val SHORTCUT_ROWS = 1..4

/**
 * How many shortcuts Home shows for the [saved] number (2 to 8, two to a row) in the row's layout: a wide card is a row
 * of its own, so the rows chosen stay the rows shown.
 */
internal fun shortcutCount(saved: Int, variant: app.siansa.data.LookVariant?): Int =
    if (variant == app.siansa.data.LookVariant.WIDE) shortcutRows(saved) else saved.coerceIn(QUICK_MIN, QUICK_COUNT)

/** The album a shortcut opens ("album/123"), or null for any other page. */
internal fun recentAlbumId(route: String): String? =
    route.takeIf { it.startsWith("album/") }?.removePrefix("album/")?.substringBefore('?')?.takeIf { it.isNotBlank() }

/** Shortcuts without albums the source filter hides; [shownAlbums] null (not synced yet) keeps them all. */
internal fun shownRecents(played: List<RecentPlay>, shownAlbums: Set<String>?): List<RecentPlay> =
    if (shownAlbums == null) played else played.filter { r -> recentAlbumId(r.route)?.let { it in shownAlbums } ?: true }

/**
 * Home's shortcuts (issue #934): what was played last first, newest first, then [fill] (today's mixes, playlists,
 * recent albums) until there are [count] (2 to 8), each page once. Nothing is pinned: Liked songs is there only when it
 * was played.
 */
internal fun quickShortcuts(played: List<RecentPlay>, fill: List<RecentPlay>, count: Int, pinned: List<RecentPlay> = emptyList()): List<RecentPlay> =
    (pinned + played + fill).distinctBy { it.route }.take(count.coerceIn(1, QUICK_COUNT))

/**
 * Home's shortcuts with what's pinned: [pinned] first, in their order, then what [fill] chooses of
 * [recent] (played last, then the old fill), [mixes] or [playlists], until there are [count]. A mix's page ("mix/<id>")
 * already pinned by its kind ([mixKinds]: its id to its selector) isn't shown twice.
 */
internal fun pinnedShortcuts(
    pinned: List<RecentPlay>,
    fill: app.siansa.data.ShortcutFill,
    recent: List<RecentPlay>,
    mixes: List<RecentPlay>,
    playlists: List<RecentPlay>,
    count: Int,
    mixKinds: Map<String, String> = emptyMap(),
): List<RecentPlay> {
    val chosen = when (fill) {
        app.siansa.data.ShortcutFill.RECENT -> recent
        app.siansa.data.ShortcutFill.MIXES -> mixes
        app.siansa.data.ShortcutFill.PLAYLISTS -> playlists
        app.siansa.data.ShortcutFill.NONE -> emptyList()
    }
    val pinnedRoutes = pinned.mapTo(HashSet()) { it.route }
    val rest = chosen.filterNot { r ->
        val kind = r.route.takeIf { it.startsWith("mix/") }?.let { mixKinds[it.removePrefix("mix/")] }
        kind != null && app.siansa.data.shortcutRoute(r.route, kind) in pinnedRoutes
    }
    return quickShortcuts(rest, emptyList(), count, pinned)
}

/** What a shortcut is, under its name on a wide card: "Mix", "Album", "Your hearts"… */
internal fun shortcutKind(route: String): String = when {
    route == "liked" -> "Your hearts"
    route.startsWith("mix/") || route.startsWith(app.siansa.data.LATEST_MIX) -> "Mix"
    route.startsWith("book/") -> "Book"
    route.startsWith("album/") -> "Album"
    route.startsWith("playlist/") -> "Playlist"
    route.startsWith("artist/") -> "Artist"
    route.startsWith("radio/") -> "Radio"
    route.startsWith("blend/") -> "Blend"
    route.startsWith("mood/") -> "Mood"
    route.startsWith("genre") -> "Genre"
    else -> ""
}

/**
 * The album or playlist a wide shortcut's ▶ started last, with its songs, which are only read then: its card can show ⏸
 * while they play. One is enough, as only one can be the queue.
 */
internal object StartedShortcut {
    private var last by mutableStateOf<Pair<String, List<Song>>?>(null)

    fun started(route: String, songs: List<Song>) { last = route to songs }

    /** [route]'s songs when it's the one started last, else none. */
    fun songsOf(route: String): List<Song> = last?.takeIf { it.first == route }?.second.orEmpty()
}
