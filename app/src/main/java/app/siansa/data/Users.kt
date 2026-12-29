package app.siansa.data

import android.content.Context
import android.content.Intent
import app.siansa.log.AppLog
import app.siansa.net.SourceKind
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File

/**
 * File names for each Navidrome user. The first user keeps the original names (so nothing moves when
 * several users arrive); every other user's settings, library and history get their own copy, with
 * `__u<id>` before the extension: `history.json` → `history__u2.json`, `settings` → `settings__u2`.
 */
object UserFiles {
    const val FIRST = 0

    private val SUFFIX = Regex("__u(\\d+)(?=\\.|$)")

    /** What a user shown beside another has: `beats_mixes__shown2.json`. */
    private val SHOWN = Regex("__shown(\\d+)(?=\\.|$)")

    fun scoped(name: String, user: Int): String {
        if (user == FIRST) return name
        val dot = name.lastIndexOf('.')
        return if (dot <= 0) "${name}__u$user" else "${name.substring(0, dot)}__u$user${name.substring(dot)}"
    }

    /** The name shared by every user's copy: `history__u2.json` → `history.json`. */
    fun base(name: String): String = name.replace(SUFFIX, "")

    /** Which user a file belongs to. */
    fun userOf(name: String): Int = SUFFIX.find(name)?.groupValues?.get(1)?.toIntOrNull() ?: FIRST

    /**
     * The settings stores, files and folders kept per user, by the first user's names. Every other user's are known by
     * their ending ([ownerOf]); the first user's have none, so a new one is added here too, or it stays behind when the
     * first user is removed (`UserFilesListTest` checks it against the code).
     */
    val PREFS = listOf(
        "settings", "library_pins", "artist_suggestions", "emby", "library_view", "mix_resume", "last_queue", "ratings",
        "favourite_albums", "favourite_artists", "notices", "removed_playlists",
    )

    /** In the app's files folder; `offline` and `home` are folders. */
    val FILES = listOf(
        "history.json", "mixes.json", "selectors.json", "pending_scrobbles.json", "offline", "downloads.json", "home",
        "beats_mixes.json", "beats_discover.json", "beats_portal_90.json", "beats_portal_year.json", "beats_portal_all.json",
        "made_for_you_cards.json", "pinned_cards.json", "time_card.json", "play_counts.json", "report_koito.json", "fingerprint.json",
        "time_machine_plays.json", "pinned_shortcuts.json", "favourite_radios.json", "recent_plays.json",
        "recent_searches.json", "local_playlists.json", "playlist-songs.json", "carousels.json", "vibes.json",
        "stations.json", "server_stations.json", "station_pictures.json",
    )

    /** In the app's cache folder. */
    val CACHE_FILES = listOf("top_songs.json")

    /**
     * Whose [name] is, of what's in the app's folders: by its ending, else the first user's when it's one of [firsts]
     * (a file still being written, `mixes.json.tmp`, and a database's own `-wal` count as theirs). Null when it's no one
     * user's, such as the covers.
     */
    fun ownerOf(name: String, firsts: Collection<String>): Int? {
        val ending = SUFFIX.find(name) ?: SHOWN.find(name)
        if (ending != null) return ending.groupValues[1].toIntOrNull()
        return FIRST.takeIf { firsts.any { name == it || name.startsWith("$it.") || name.startsWith("$it-") } }
    }

    const val DATABASE = "library.db"

    /** A user's play history ([PlayHistory]). */
    const val PLAYS = "plays.db"

    /** A user's row, first line (#571): their login name, or a note when not set up yet. */
    fun title(user: String): String = user.ifBlank { "New user" }

    /**
     * What kind of server (#571): OpenSubsonic, Emby… An OpenSubsonic server isn't called Navidrome, as it may be
     * Gonic, Airsonic or another; the app doesn't know which.
     */
    fun kindName(kind: SourceKind): String = when (kind) {
        SourceKind.OPENSUBSONIC -> "OpenSubsonic"
        SourceKind.EMBY -> "Emby"
        SourceKind.JELLYFIN -> "Jellyfin"
    }

    /**
     * A user's row, second line in smaller type (#571): the kind of server, then the name the user gave it (the pencil
     * in Settings › Connections), if any: "OpenSubsonic", "Emby · Living room". "Not connected yet" before set-up.
     */
    fun serverLine(kind: SourceKind, serverName: String?, connected: Boolean): String =
        if (!connected) "Not connected yet"
        else listOfNotNull(kindName(kind), serverName?.takeIf { it.isNotBlank() }).joinToString(" · ")

    /**
     * How a user is shown in the list: "anna on music.example.com", or "anna on Home Navidrome" when their server has
     * a name ([serverName]), or a note when not set up yet.
     */
    fun label(user: String, address: String, serverName: String? = null): String {
        val host = serverName?.takeIf { it.isNotBlank() } ?: address.toHttpUrlOrNull()?.host
        return when {
            user.isNotBlank() && host != null -> "$user on $host"
            user.isNotBlank() -> user
            else -> "New user, not connected yet"
        }
    }

    /**
     * Which server an address is, for "show together": scheme, host, port (the scheme's default when none) and path,
     * without case or a trailing slash. Null when it isn't an address.
     */
    fun serverKey(address: String): String? {
        val url = address.trim().toHttpUrlOrNull() ?: return null
        return "${url.scheme}://${url.host.lowercase()}:${url.port}${url.encodedPath.trimEnd('/').lowercase()}"
    }

    /**
     * Whether two users are on the same server, the only ones whose music can be shown together: the same kind
     * (Navidrome, Emby…) at the same address. Users on other servers are switched to instead.
     */
    fun sameServer(kindA: SourceKind, addressA: String, kindB: SourceKind, addressB: String): Boolean {
        val a = serverKey(addressA) ?: return false
        return kindA == kindB && a == serverKey(addressB)
    }

    /** Longest name a server can be given. */
    const val SERVER_NAME_MAX = 40

    /** A name as typed, made fit to show: one line, trimmed, not too long; blank for none. */
    fun cleanServerName(name: String): String =
        name.replace(Regex("\\s+"), " ").trim().take(SERVER_NAME_MAX).trim()

    /** Server names as stored, "<server key>\n<name>" each, by server key ([serverKey]). */
    fun parseServerNames(stored: Set<String>): Map<String, String> = stored.mapNotNull { entry ->
        val cut = entry.indexOf('\n')
        if (cut <= 0) null else entry.substring(0, cut) to cleanServerName(entry.substring(cut + 1))
    }.filter { it.second.isNotEmpty() }.toMap()

    fun formatServerNames(names: Map<String, String>): Set<String> =
        names.mapNotNull { (key, name) -> cleanServerName(name).takeIf { it.isNotEmpty() }?.let { "$key\n$it" } }.toSet()

    /**
     * The name shown for user [id]'s server: the one that user gave it ([userNames], by user id), else one kept by
     * server from before names were each user's own ([serverNames]).
     */
    fun nameFor(id: Int, server: String?, userNames: Map<String, String>, serverNames: Map<String, String>): String? =
        userNames[id.toString()] ?: server?.let { serverNames[it] }

    /**
     * The names after user [id] names their server [name]; blank shows its address again. A name kept by server
     * from before first goes to every user on that server without one of their own, so naming one user's server
     * doesn't rename it for the others. [servers] is each user's server key. Returns (by user, by server).
     */
    fun withUserName(
        id: Int,
        name: String,
        servers: Map<Int, String?>,
        userNames: Map<String, String>,
        serverNames: Map<String, String>,
    ): Pair<Map<String, String>, Map<String, String>> {
        val byUser = userNames.toMutableMap()
        val byServer = serverNames.toMutableMap()
        servers[id]?.let { server ->
            byServer.remove(server)?.let { old ->
                servers.forEach { (other, s) -> if (s == server) byUser.putIfAbsent(other.toString(), old) }
            }
        }
        val clean = cleanServerName(name)
        if (clean.isEmpty()) byUser.remove(id.toString()) else byUser[id.toString()] = clean
        return byUser to byServer
    }

    /** The stored list of users; before a second user is added, just the first. */
    fun parseIds(stored: String?): List<Int> =
        stored?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.distinct()?.sorted()?.ifEmpty { null } ?: listOf(FIRST)

    /**
     * The id for a new user: one more than the highest so far, those of removed users ([lastRemoved] the highest)
     * included, so nobody gets what was kept for another.
     */
    fun nextId(existing: Collection<Int>, lastRemoved: Int = FIRST): Int = maxOf(existing.maxOrNull() ?: FIRST, lastRemoved) + 1

    /**
     * Whose music shows (issue #141), from what's stored: always the user in use, plus any others shown
     * with them that still exist.
     */
    fun parseShown(stored: String?, active: Int, ids: Collection<Int>): Set<Int> =
        (stored?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty().filter { it in ids } + active).toSortedSet()

    fun formatShown(shown: Set<Int>): String = shown.sorted().joinToString(",")

    /** Who is used after [leaving] is removed: the first other user, or null when it was the only one. */
    fun nextAfterRemoving(ids: List<Int>, leaving: Int): Int? = ids.firstOrNull { it != leaving }

    /**
     * Who shows after switching from [old] to [new] in the users list: when only [old] was shown, only
     * [new]; when several were shown together, they stay and [new] joins them.
     */
    fun shownAfterSwitch(shown: Set<Int>, old: Int, new: Int): Set<Int> =
        if (shown - old - new == emptySet<Int>() && new !in shown) setOf(new) else shown + new
}

/** One Navidrome login on this phone. */
data class UserEntry(
    val id: Int,
    val label: String,
    val connected: Boolean,
    val emby: Boolean = false,
    /** Their server's address as a key ([UserFiles.serverKey]), for naming it; null when not set up. */
    val server: String? = null,
    /** The name this user gave their server, or null. */
    val serverName: String? = null,
    /** Their login name, the first line of their row (#571). */
    val user: String = "",
    val kind: SourceKind = SourceKind.OPENSUBSONIC,
) {
    /** Their row's first line: the user. */
    val title: String get() = UserFiles.title(user)
    /** Their row's second line: the kind of server and its name, if given. */
    val serverLine: String get() = UserFiles.serverLine(kind, serverName, connected)
}

/**
 * Several Navidrome logins (on the same or different servers), each with its own settings, library and
 * history. One is in use at a time (its history, playlists and settings); switching restarts the app with
 * the chosen user's files. Other users' music can show alongside it ([shown]).
 */
object Users {
    private const val PREFS = "users"
    private const val KEY_ACTIVE = "active"
    /** A user that was in use when it was removed: removed at the next start, once another user is in use. */
    private const val KEY_REMOVE_AT_START = "removeAtStart"
    private const val KEY_IDS = "ids"
    /** The highest id a removed user had: never given out again. */
    private const val KEY_LAST_REMOVED = "lastRemoved"
    /** The first user is removed and nothing of theirs is left, so their files aren't looked for at every start. */
    private const val KEY_FIRST_CLEARED = "firstCleared"
    private const val KEY_SHOWN = "shown"
    /** Names kept by server, from before each user named their own (still read until a user on it renames). */
    private const val KEY_SERVER_NAMES = "serverNames"
    /** The name each user gave their server, by user id. */
    private const val KEY_USER_NAMES = "userServerNames"

    /** The user whose files are in use, read once when the app starts. */
    @Volatile var active: Int = UserFiles.FIRST
        private set

    fun init(context: Context) {
        val stored = prefs(context).getInt(KEY_ACTIVE, UserFiles.FIRST)
        val ids = ids(context)
        active = if (stored in ids) stored else ids.first()
        val leaving = prefs(context).getInt(KEY_REMOVE_AT_START, -1)
        if (leaving >= 0) {
            prefs(context).edit().remove(KEY_REMOVE_AT_START).commit()
            if (leaving != active) forget(context, leaving)
        }
        clearInBackground(context)
        if (active != UserFiles.FIRST) AppLog.i("Users", "Using user ${active + 1} of ${ids(context).size}")
    }

    /** This user's copy of a settings store or file name. */
    fun scoped(name: String): String = UserFiles.scoped(name, active)

    fun ids(context: Context): List<Int> = UserFiles.parseIds(prefs(context).getString(KEY_IDS, null))

    fun all(context: Context): List<UserEntry> {
        val byServer = serverNames(context)
        val byUser = userNames(context)
        return ids(context).map { id -> entry(context, id, byUser, byServer) }
    }

    private fun entry(context: Context, id: Int, byUser: Map<String, String>, byServer: Map<String, String>): UserEntry {
        val settings = context.getSharedPreferences(UserFiles.scoped("settings", id), Context.MODE_PRIVATE)
        val user = settings.getString("nd_user", "").orEmpty()
        val address = settings.getString("nd_url", "").orEmpty()
        val server = UserFiles.serverKey(address)
        val name = UserFiles.nameFor(id, server, byUser, byServer)
        val kind = SourceKind.parse(settings.getString("source_kind", null))
        return UserEntry(
            id, UserFiles.label(user, address, name), connected = address.isNotBlank() && (user.isNotBlank() || settings.getString("nd_api_key", "").orEmpty().isNotBlank()),
            emby = kind.embyLike,
            server = server, serverName = name, user = user, kind = kind,
        )
    }

    /** Names kept by server key, from before each user named their own server. */
    private fun serverNames(context: Context): Map<String, String> =
        UserFiles.parseServerNames(prefs(context).getStringSet(KEY_SERVER_NAMES, null).orEmpty())

    /** The name each user gave their server, by user id. */
    private fun userNames(context: Context): Map<String, String> =
        UserFiles.parseServerNames(prefs(context).getStringSet(KEY_USER_NAMES, null).orEmpty())

    /**
     * Names user [id]'s server, for that user only: it tells logins apart in the app and changes nothing on the
     * server. A blank name shows its address again.
     */
    fun setServerName(context: Context, id: Int, name: String) {
        val servers = all(context).associate { it.id to it.server }
        val (byUser, byServer) = UserFiles.withUserName(id, name, servers, userNames(context), serverNames(context))
        prefs(context).edit()
            .putStringSet(KEY_USER_NAMES, UserFiles.formatServerNames(byUser))
            .putStringSet(KEY_SERVER_NAMES, UserFiles.formatServerNames(byServer))
            .commit()
    }

    /** Users whose music shows; always includes the user in use (issue #141). */
    fun shown(context: Context): Set<Int> =
        UserFiles.parseShown(prefs(context).getString(KEY_SHOWN, null), active, ids(context))

    /** Other users whose music shows alongside the user in use. */
    fun guests(context: Context): Set<Int> = shown(context) - active

    fun setShown(context: Context, ids: Set<Int>) {
        prefs(context).edit().putString(KEY_SHOWN, UserFiles.formatShown(ids + active)).commit()
        AppLog.i("Users", "Showing music of ${(ids + active).size} user(s)")
    }

    /**
     * Adds a user whose server [setUp] saves first (issue #828): no switch and no restart, so the music plays on, and
     * nothing is added when [setUp] throws (a login that couldn't be kept). Returns the new user's id.
     */
    @Synchronized
    fun add(context: Context, setUp: (id: Int) -> Unit): Int {
        val ids = ids(context)
        val id = UserFiles.nextId(ids, prefs(context).getInt(KEY_LAST_REMOVED, UserFiles.FIRST))
        setUp(id)
        prefs(context).edit().putString(KEY_IDS, (ids + id).joinToString(",")).commit()
        AppLog.i("Users", "Added user ${id + 1}")
        return id
    }

    /** Restarts the app as [id]. */
    fun switchTo(context: Context, id: Int) {
        switchTo(context, id, UserFiles.shownAfterSwitch(shown(context), active, id))
    }

    /** Restarts the app as [id], showing the music of [shown] users. */
    fun switchTo(context: Context, id: Int, shown: Set<Int>) {
        if (id == active || id !in ids(context)) return
        val component = launcher(context) ?: return
        prefs(context).edit().putInt(KEY_ACTIVE, id).putString(KEY_SHOWN, UserFiles.formatShown(shown + id)).commit()
        AppLog.i("Users", "Switching user; the app restarts")
        restart(context, component)
    }

    /** What starts the app again: the TV app (issue #860) has only a TV launcher entry. Null when there's none. */
    private fun launcher(context: Context): android.content.ComponentName? {
        val app = context.applicationContext
        val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: app.packageManager.getLeanbackLaunchIntentForPackage(app.packageName)
        return launch?.component ?: run { AppLog.w("Users", "Can't restart the app: no launcher entry"); null }
    }

    private fun restart(context: Context, component: android.content.ComponentName) {
        context.applicationContext.startActivity(Intent.makeRestartActivityTask(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Runtime.getRuntime().exit(0)
    }

    /**
     * Removes the user in use: Siansa restarts as another user (a new, empty one when it was the only one, so setup
     * asks for a server), and this one is removed as that start begins ([init]).
     */
    fun removeInUse(context: Context) {
        val component = launcher(context) ?: return  // nothing is written when the app couldn't start again
        prepareRemoveInUse(context)
        restart(context, component)
    }

    /**
     * Writes the removal of the user in use and who's used next in one change, so a stopped app never has one
     * without the other; the removal itself happens at the next start ([init]). Who's used next.
     */
    internal fun prepareRemoveInUse(context: Context): Int {
        val leaving = active
        val next = UserFiles.nextAfterRemoving(ids(context), leaving) ?: add(context) {}
        prefs(context).edit()
            .putInt(KEY_REMOVE_AT_START, leaving)
            .putInt(KEY_ACTIVE, next)
            .putString(KEY_SHOWN, UserFiles.formatShown(shown(context) - leaving + next))
            .commit()
        AppLog.i("Users", "Removing the user in use; Siansa restarts as user ${next + 1}")
        return next
    }

    /**
     * Removes another user and everything kept for them on this phone. The user in use can't be removed. Their login
     * goes at once; their files, which can be thousands of songs, right after it in the background ([clearRemoved]).
     */
    fun remove(context: Context, id: Int) {
        if (forget(context, id)) clearInBackground(context)
    }

    /** Takes [id] off the list, with their settings and sign-in. False when they're in use or not there. */
    @Synchronized
    private fun forget(context: Context, id: Int): Boolean {
        val ids = ids(context)
        if (id == active || id !in ids) return false
        prefs(context).edit().putString(KEY_IDS, (ids - id).joinToString(","))
            .putInt(KEY_LAST_REMOVED, maxOf(id, prefs(context).getInt(KEY_LAST_REMOVED, UserFiles.FIRST)))
            .putString(KEY_SHOWN, UserFiles.formatShown(shown(context) - id))
            .putStringSet(KEY_USER_NAMES, UserFiles.formatServerNames(userNames(context) - id.toString()))
            .commit()
        UserFiles.PREFS.forEach { context.deleteSharedPreferences(UserFiles.scoped(it, id)) }
        AppLog.i("Users", "Removed a user")
        return true
    }

    private fun clearInBackground(context: Context) {
        val app = context.applicationContext
        Thread({
            runCatching { clearRemoved(app) }.onFailure { AppLog.w("Users", "Couldn't clear what removed users left: ${it.message}") }
        }, "removed-users").start()
    }

    /** One clearing at a time: a start's own can still be going when a user is removed. */
    private val clearing = Any()

    /** Runs [restore] while nothing of removed users is cleared: a user it brings back would lose the files just written. */
    internal fun <T> withoutClearing(restore: () -> T): T = synchronized(clearing, restore)

    /** Something kept for one user: a settings store by its name, or a file or folder. */
    private class Left(val owner: Int, val delete: () -> Boolean)

    /**
     * Deletes everything on the phone kept for a user who isn't there any more: one just removed, one whose clearing
     * was cut short, and those removed by a Siansa that left most of it behind.
     */
    internal fun clearRemoved(context: Context) = synchronized(clearing) {
        // Asked before looking: a first user removed while this deletes is left to the next clearing, which that removal starts.
        val firstGone = UserFiles.FIRST !in ids(context)
        val left = leftBehind(context)
        val failed = left.filterNot { it.delete() }
        if (left.isNotEmpty()) {
            AppLog.i("Users", "Cleared ${left.size - failed.size} of ${left.size} files and folders of removed users")
        }
        if (firstGone && failed.none { it.owner == UserFiles.FIRST }) {
            prefs(context).edit().putBoolean(KEY_FIRST_CLEARED, true).commit()
        }
    }

    /**
     * What removed users left. Not while a user is being added ([add] saves their server before they're on the list), and
     * none of these ids is given out afterwards, so deleting it can take its time.
     */
    @Synchronized
    private fun leftBehind(context: Context): List<Left> {
        val ids = ids(context)
        val firstCleared = prefs(context).getBoolean(KEY_FIRST_CLEARED, false)
        fun of(folder: File?, firsts: List<String>, delete: (File) -> Boolean): List<Left> =
            folder?.listFiles().orEmpty().mapNotNull { file ->
                val owner = UserFiles.ownerOf(file.name, firsts) ?: return@mapNotNull null
                if (owner in ids || owner == UserFiles.FIRST && firstCleared) null else Left(owner) { delete(file) }
            }
        val stores = of(File(context.applicationInfo.dataDir, "shared_prefs"), UserFiles.PREFS) {
            context.deleteSharedPreferences(it.name.substringBefore(".xml"))
        }
        val files = of(context.filesDir, UserFiles.FILES) {
            if (UserFiles.base(it.name) == LocalPlaylists.FILE && !LocalPlaylists.deletePictures(context, it)) false else it.deleteRecursively()
        }
        val cached = of(context.cacheDir, UserFiles.CACHE_FILES, File::deleteRecursively)
        val databases = of(context.getDatabasePath(UserFiles.DATABASE).parentFile, listOf(UserFiles.DATABASE, UserFiles.PLAYS)) {
            it.delete() || !it.exists()
        }
        val left = stores + files + cached + databases
        val highest = left.maxOfOrNull { it.owner } ?: return left
        if (highest > prefs(context).getInt(KEY_LAST_REMOVED, UserFiles.FIRST)) prefs(context).edit().putInt(KEY_LAST_REMOVED, highest).commit()
        return left
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
