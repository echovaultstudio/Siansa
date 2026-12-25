package app.siansa.mix

import app.siansa.log.MyReport
import app.siansa.log.ReportKind
import app.siansa.log.ReportStatus
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * The kinds of notice in the chips row at the top of Home (issue #784). [tier] orders them when they're automatic:
 * what needs you first, then what you're partway through, then what's new.
 */
enum class NoticeKind(
    val id: String,
    val label: String,
    val hint: String,
    val tier: Int,
    /** How it shows until it's set: Automatic, or Off for one you add yourself (Liked songs, issue #935). */
    val defaultMode: NoticeMode = NoticeMode.AUTO,
) {
    NEEDS_YOU("needs", "Needs you", "When the library sync failed", 0),
    UPDATE("update", "Update ready", "When a newer Siansa is out", 0),
    REPORTS("reports", "Your reports", "When something you reported is fixed or decided", 0),
    CARRY_ON("carry_on", "Carry on", "A book or episode you're partway through", 1),
    NEW_ALBUMS("new_albums", "New in your library", "Albums added in the last 30 days", 2),
    YOUR_MONTH("month", "Your month", "Last month's listening, in the first week", 2),
    NEW_ARTISTS("artists", "Artists for you", "Today's new artists to try", 2),
    LIKED("liked", "Liked songs", "Your liked songs, a tap away. Off until you add it", 3, NoticeMode.OFF),
    // Issue #1234: notices of your own, from rules on any of the songs' or albums' details.
    CUSTOM("custom", "Your own notices", "What your own notices find, below", 2);

    companion object {
        fun byId(id: String): NoticeKind? = entries.firstOrNull { it.id == id.trim() }
    }
}

/** How a kind of notice shows (Settings › Home › Notices): always first, ordered for you, or never. */
enum class NoticeMode(val id: String, val label: String) {
    PINNED("pinned", "Pinned"),
    AUTO("auto", "Automatic"),
    OFF("off", "Off");

    companion object {
        fun byId(id: String): NoticeMode? = entries.firstOrNull { it.id == id.trim() }
    }
}

/**
 * The chosen modes. Kinds not in [modes] are automatic. [pinned] keeps the pinned kinds in the order they were
 * pinned, which is the order they show.
 */
data class NoticePrefs(val modes: Map<NoticeKind, NoticeMode> = emptyMap(), val pinned: List<NoticeKind> = emptyList()) {
    fun modeOf(kind: NoticeKind): NoticeMode = modes[kind] ?: kind.defaultMode

    /** [kind] set to [mode]; a newly pinned kind goes after the ones already pinned. */
    fun with(kind: NoticeKind, mode: NoticeMode): NoticePrefs {
        val newModes = if (mode == kind.defaultMode) modes - kind else modes + (kind to mode)
        val newPinned = when {
            mode != NoticeMode.PINNED -> pinned - kind
            kind in pinned -> pinned
            else -> pinned + kind
        }
        return NoticePrefs(newModes, newPinned)
    }

    /** "carry_on:pinned,month:off,liked:auto": pinned ones first in their order, then the rest (each not at its default). */
    fun format(): String = (pinned.map { it to NoticeMode.PINNED } + modes.filter { it.value != NoticeMode.PINNED }.toList().sortedBy { it.first.ordinal })
        .joinToString(",") { (kind, mode) -> "${kind.id}:${mode.id}" }

    companion object {
        fun parse(saved: String?): NoticePrefs {
            if (saved.isNullOrBlank()) return NoticePrefs()
            val modes = LinkedHashMap<NoticeKind, NoticeMode>()
            for (part in saved.split(',')) {
                val kind = NoticeKind.byId(part.substringBefore(':')) ?: continue
                val mode = NoticeMode.byId(part.substringAfter(':', "")) ?: continue
                if (kind !in modes && mode != kind.defaultMode) modes[kind] = mode
            }
            return NoticePrefs(modes, modes.filterValues { it == NoticeMode.PINNED }.keys.toList())
        }
    }
}

/** One chip. [key] names what it's about ("carry_on:book-12", "month:2026-10"), so the row can tell two apart. */
/** [icon]: a notice of your own's icon, by its key ([NOTICE_ICONS]); the others' come from their [kind]. */
/** [colour]: its icon's colour as it was picked ([NoticeIconColours]); "" is Auto, the colour that suits the icon. */
data class Notice(val kind: NoticeKind, val key: String, val text: String, val route: String, val icon: String = "", val colour: String = "")

/**
 * The colour picked for each kind of notice's icon (issue #1733), by the colour's name; a kind that isn't here is Auto. A notice of your own keeps its colour on its card.
 */
data class NoticeIconColours(val picked: Map<NoticeKind, String> = emptyMap()) {
    fun of(kind: NoticeKind): String = picked[kind].orEmpty()

    /** [kind]'s icon in [colour]; "" puts it back to Auto. */
    fun with(kind: NoticeKind, colour: String): NoticeIconColours =
        NoticeIconColours(if (colour.isBlank()) picked - kind else picked + (kind to colour.trim()))

    /** "liked:PINK,update:QUIET", in the kinds' order. */
    fun format(): String = NoticeKind.entries.mapNotNull { k -> picked[k]?.let { "${k.id}:$it" } }.joinToString(",")

    companion object {
        /** [saved] read back; an unknown kind or an empty colour is left out. Whether a colour's name is known is for the one that draws it. */
        fun parse(saved: String?): NoticeIconColours = NoticeIconColours(saved.orEmpty().split(',').mapNotNull { part ->
            val kind = NoticeKind.byId(part.substringBefore(':')) ?: return@mapNotNull null
            val colour = part.substringAfter(':', "").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            kind to colour
        }.toMap())
    }
}

object Notices {
    /** At most this many chips. */
    const val MAX = 5

    /** A book counts as "carry on" when it was played this recently. */
    const val CARRY_ON_DAYS = 7

    /** Albums this new count as new in your library (issue #922, the last 30 days). */
    const val NEW_ALBUM_DAYS = 30

    /** The newest albums looked at for New in your library: enough for a month of new albums. */
    const val NEW_ALBUM_LOOK = 200

    /** Your month shows in the first days of the next month. */
    const val MONTH_DAYS = 7

    /**
     * The chips to show, in order: pinned kinds first, in the order they were pinned, and always, however many there
     * are (issue #794); the automatic ones fill what's left of [max], by tier, and within a tier the kinds you tap
     * most first ([taps]). Off kinds are left out.
     */
    fun order(candidates: List<Notice>, prefs: NoticePrefs, taps: Map<NoticeKind, Int>, max: Int = MAX): List<Notice> {
        val shown = candidates.filter { prefs.modeOf(it.kind) != NoticeMode.OFF }.distinctBy { it.key }
        val pinned = prefs.pinned.flatMap { kind -> shown.filter { it.kind == kind } }
        val auto = shown.filter { prefs.modeOf(it.kind) == NoticeMode.AUTO }
            .withIndex()
            .sortedWith(compareBy<IndexedValue<Notice>> { it.value.kind.tier }.thenByDescending { taps[it.value.kind] ?: 0 }.thenBy { it.index })
            .map { it.value }
        return pinned + auto.take((max - pinned.size).coerceAtLeast(0))
    }

    fun needsYou(): Notice = Notice(NoticeKind.NEEDS_YOU, "needs:sync:${LocalDate.now()}", "Library sync failed", "settings/connections")

    /** A newer Siansa is out ([app.siansa.update.UpdateCheck]): opens the store the app came from. */
    fun update(version: String): Notice = Notice(NoticeKind.UPDATE, "update:$version", "Siansa $version is out", UPDATE_ROUTE)

    /** Not a page: the notice's tap opens the store ([app.siansa.update.UpdateCheck.openStore]). */
    const val UPDATE_ROUTE = "siansa:update"

    /** What the person reported and is finished ([news]); null when there's none. Its page says the rest. */
    fun reports(news: List<MyReport>): Notice? = when {
        news.isEmpty() -> null
        news.size > 1 -> "News on ${news.size} of your reports"
        news[0].status == ReportStatus.FIXED && news[0].kind == ReportKind.BUG -> "A problem you reported is fixed"
        news[0].status == ReportStatus.FIXED && news[0].kind == ReportKind.IDEA -> "A feature you asked for is here"
        else -> "News on your report"
    }?.let { Notice(NoticeKind.REPORTS, "reports:" + news.joinToString("+") { it.id }, it, "settings/my-reports") }

    fun carryOn(bookId: String, title: String): Notice =
        Notice(NoticeKind.CARRY_ON, "carry_on:$bookId", "Carry on: $title", "book/$bookId")

    /** Whether a book last played at [updatedAt] still counts as one you're in the middle of. */
    fun recentlyPlayed(updatedAt: Long, now: Long): Boolean = updatedAt > 0 && now - updatedAt <= CARRY_ON_DAYS * DAY_MS

    /** [count] albums added recently; [newestId] tells one batch from the next. Null when there are none. */
    fun newAlbums(count: Int, newestId: String): Notice? = if (count <= 0) null else
        Notice(NoticeKind.NEW_ALBUMS, "new_albums:$newestId", if (count == 1) "1 new album" else "$count new albums", "home/newest")

    /**
     * How many of [created] (the albums' "created" dates, ISO) are from the last [NEW_ALBUM_DAYS] days: today and the
     * days before it, on the phone's calendar ([zone]). A date with a time is read in [zone], so an album added late
     * in the evening counts on the day it was here, not the server's UTC day.
     */
    fun newAlbumCount(created: List<String?>, today: LocalDate, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Int {
        val from = today.minusDays(NEW_ALBUM_DAYS.toLong() - 1)
        return created.count { date ->
            val day = date?.let { localDay(it, zone) } ?: return@count false
            !day.isBefore(from) && !day.isAfter(today)
        }
    }

    /** The calendar day of an ISO date or date-time, in [zone] when it has a time; null when it can't be read. */
    private fun localDay(iso: String, zone: java.time.ZoneId): LocalDate? =
        runCatching { java.time.OffsetDateTime.parse(iso).atZoneSameInstant(zone).toLocalDate() }.getOrNull()
            ?: runCatching { java.time.Instant.parse(iso).atZone(zone).toLocalDate() }.getOrNull()
            ?: runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()

    /** "Your October", in the first [MONTH_DAYS] days of November; null the rest of the month. */
    fun yourMonth(today: LocalDate): Notice? {
        if (today.dayOfMonth > MONTH_DAYS) return null
        val last = today.minusMonths(1)
        val name = last.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
        return Notice(NoticeKind.YOUR_MONTH, "month:${last.year}-${last.monthValue}", "Your $name", "report/${ReportRange.LAST_MONTH.id}")
    }

    /** Liked songs, always there once you've added it (issue #935). */
    fun liked(): Notice = Notice(NoticeKind.LIKED, "liked", "Liked songs", "liked")

    /** A notice of your own: how many its rules found and its name ("12 new releases"); none while it finds none. */
    fun custom(id: String, name: String, found: Int, icon: String = "", showCount: Boolean = true, colour: String = ""): Notice? = if (found <= 0) null else
        Notice(NoticeKind.CUSTOM, "custom:$id:$found", if (showCount) "$found ${name.trim()}" else name.trim().replaceFirstChar { it.uppercase() }, "pinned/$id", icon, colour)

    fun newArtists(count: Int, today: LocalDate): Notice? = if (count <= 0) null else
        Notice(NoticeKind.NEW_ARTISTS, "artists:$today", if (count == 1) "1 artist for you" else "$count artists for you", "discover")

    private const val DAY_MS = 24L * 60 * 60 * 1000
}
