package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import app.siansa.data.ShownPages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Music's parts, its sub-chips (issue #497). */
internal val MUSIC_PARTS = listOf(LibraryKind.ALBUM, LibraryKind.ARTIST, LibraryKind.SONG)

/** What Your Library is to show: the chips picked, the order, what's searched for in it and what's pinned. */
internal data class LibraryAsk(
    val kind: LibraryKind? = null,
    /** The chip's sub-chip: a tag ("By you", "EPs"), or under Music the part shown ("Albums"). */
    val sub: String? = null,
    /** Under Music's Albums or Artists, one of their own tags ("EPs", "Not played yet"). */
    val tag: String? = null,
    val sort: LibrarySort = LibrarySort.RECENTS,
    val query: String = "",
    val pinned: Set<String> = emptySet(),
) {
    /** Under Music: Albums, Artists or Songs, when one is picked. */
    val part: LibraryKind? get() = if (kind == LibraryKind.MUSIC) MUSIC_PARTS.firstOrNull { it.label == sub } else null

    /** Every song is in it, which is only while Music is shown: there can be tens of thousands (issue #497). */
    val songs: Boolean get() = kind == LibraryKind.MUSIC && (part == null || part == LibraryKind.SONG)

    private fun has(e: LibraryEntry): Boolean = when {
        e.kind == LibraryKind.SONG -> songs
        kind == null -> true
        kind == LibraryKind.MUSIC -> e.kind in MUSIC_PARTS && (part == null || e.kind == part)
        else -> e.kind == kind || (e.alwaysPinned && kind == LibraryKind.PLAYLIST && e.heart) || (kind == LibraryKind.FAVOURITES && e.favourite)
    }

    /** Whether [e] is in the list. */
    fun shows(e: LibraryEntry): Boolean {
        val tag = if (kind == LibraryKind.MUSIC) tag else sub
        return has(e) && (tag == null || tag in e.tags) && (query.isBlank() || e.title.contains(query, true) || e.subtitle.contains(query, true))
    }
}

/** Your Library's list as [ask] wants it: what's pinned first ([pinned] of them), then the rest in order. */
internal class LibraryList(val ask: LibraryAsk, val shown: List<LibraryEntry>, pinned: Int) {
    val covers: List<String?> = shown.map { it.coverArt }

    /** Where in [shown] each letter starts, for a long list sorted by name or creator (its A to Z bar); null for any other. */
    val letterStarts: Map<Char, Int>? = nameOf(ask.sort)?.let { name ->
        val rest = shown.subList(pinned, shown.size)
        val starts = AlphabetIndex.starts(rest.map(name))
        if (AlphabetIndex.shouldShow(rest.size, starts)) starts.mapValues { it.value + pinned } else null
    }

    /** The same the other way round: which letter starts at each place. */
    val letterAt: List<Pair<Int, Char>>? = letterStarts?.entries?.sortedBy { it.value }?.map { it.value to it.key }

    /**
     * What the handle of a long list in any other order says of where it is (issue #374); null when the list has its A to
     * Z bar, or is short.
     */
    val scrollLabel: ((LibraryEntry) -> String)? = if (letterStarts != null || shown.size < AlphabetIndex.MIN_ITEMS) null else when (ask.sort) {
        LibrarySort.RECENTS -> { e -> FastScroll.monthLabel(e.recentAt, "Not played") }
        LibrarySort.ADDED -> { e -> FastScroll.monthLabel(e.addedAt, "No date") }
        LibrarySort.PLAYS -> { e -> FastScroll.playsLabel(e.plays) }
        LibrarySort.ALPHABETICAL -> { e -> AlphabetIndex.letterOf(e.title).toString() }
        LibrarySort.CREATOR -> { e -> AlphabetIndex.letterOf(e.creator).toString() }
    }

    val sideBar: Boolean get() = letterStarts != null || scrollLabel != null

    /** The song [e] and the songs after it, as far as one tap plays them: their ids. */
    fun songsFrom(e: LibraryEntry): List<String> {
        val at = shown.indexOfFirst { it.key == e.key }.coerceAtLeast(0)
        return shown.asSequence().drop(at).mapNotNull { it.song }.take(SONG_QUEUE).toList()
    }

    private companion object {
        /** What a list sorted by name goes by; null for one that isn't. */
        fun nameOf(sort: LibrarySort): ((LibraryEntry) -> String)? = when (sort) {
            LibrarySort.ALPHABETICAL -> LibraryEntry::title
            LibrarySort.CREATOR -> LibraryEntry::creator
            else -> null
        }
    }
}

/** Whether the list for [ask] is still to come. The songs can take a moment to read and sort: another chip's list doesn't show for them meanwhile. */
internal fun LibraryList?.waitsFor(ask: LibraryAsk): Boolean = this == null || (ask.songs && !this.ask.songs)

/** The list [ask] wants of the library's [entries] and its [songs]. */
internal fun libraryList(ask: LibraryAsk, entries: List<LibraryEntry>, songs: List<LibraryEntry>): LibraryList {
    val list = (entries.asSequence() + (if (ask.songs) songs else emptyList())).filter(ask::shows).toList()
    val sorted = when (ask.sort) {
        LibrarySort.RECENTS -> list.sortedWith(compareByDescending<LibraryEntry> { it.recentAt }.thenByDescending { it.addedAt })
        LibrarySort.ADDED -> list.sortedByDescending { it.addedAt }
        LibrarySort.ALPHABETICAL -> AlphabetIndex.sort(list, { it.title })
        LibrarySort.CREATOR -> AlphabetIndex.sort(list, { it.creator }, { it.title })
        LibrarySort.PLAYS -> list.sortedWith(compareByDescending<LibraryEntry> { it.plays }.thenByDescending { it.recentAt })
    }
    // Pinned first (Liked songs and your listening always), then the rest in the chosen order.
    val (top, rest) = sorted.partition { it.alwaysPinned || it.key in ask.pinned }
    return LibraryList(ask, top.sortedBy { if (it.alwaysPinned) 0 else 1 } + rest, top.size)
}

/** Your Library's page in [ShownPages]. */
internal const val LIBRARY_PAGE = "library"

/**
 * The list [ask] wants, once the [data] and the [songs] it takes are there. It's put in order away from the screen's
 * thread: with every song of a large library that took long enough to hold up the tap that asked for it. The one before
 * shows meanwhile, and a page come back to has the list it had ([shown]) in its first frame, at the place it was left.
 */
@Composable
internal fun rememberLibraryList(shown: ShownPages, ask: LibraryAsk, data: LibraryData?, songs: List<LibraryEntry>?): State<LibraryList?> =
    produceState(shown.of<LibraryList>(LIBRARY_PAGE, "list")?.takeIf { it.ask == ask }, ask, data, songs) {
        if (data == null || (ask.songs && songs == null)) return@produceState
        value = withContext(Dispatchers.Default) { libraryList(ask, data.entries, songs.orEmpty()) }.also { shown.keep(LIBRARY_PAGE, "list", it) }
    }
