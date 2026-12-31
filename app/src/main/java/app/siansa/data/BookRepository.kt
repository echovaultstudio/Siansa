package app.siansa.data

import app.siansa.log.AppLog
import app.siansa.net.AbsLibrary
import app.siansa.net.ApiException
import app.siansa.net.AudiobookshelfApi
import app.siansa.playback.BookPlaces
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One Audiobookshelf login as it was when something began: what asks the server more than once keeps to it, so nothing of
 * one user's reaches another who is set up meanwhile.
 */
class BookLogin(val settings: AppSettings, val api: AudiobookshelfApi, private val places: BookPlaces) {
    /** Whose places are this login's. Read again each time: the server may only just have said whose token it is. */
    val whose: Int get() = places.whose(settings)
    /** The login of the name typed next to a token nobody has been asked about yet, or null. */
    val typed: Int? get() = places.typed(settings)
}

/**
 * Books and podcasts from Audiobookshelf for the screens (issue #521): the libraries, the Books panel's shelves,
 * all books, progress. Read live from the server (no library sync for books), with the last answers kept while
 * the app runs so pages open at once. Progress is the server's record; the player updates it. While the server can't be
 * reached, the downloaded books ([onPhone]) and the last places known ([places]) are what there is.
 */
class BookRepository(
    private val api: AudiobookshelfApi,
    private val places: BookPlaces = BookPlaces(),
    private val onPhone: () -> List<Book> = { emptyList() },
    private val settings: () -> AppSettings,
) {
    private var libraries: List<AbsLibrary>? = null
    private val booksById = HashMap<String, Book>()
    private val _progress = MutableStateFlow<Map<String, BookProgress>>(emptyMap())
    /** Progress by book id, as last read from the server or set by the player. */
    val progress: StateFlow<Map<String, BookProgress>> = _progress.asStateFlow()

    val ready: Boolean get() = settings().booksReady

    /** The login set up now, to keep to. */
    fun login(): BookLogin = settings().let { BookLogin(it, api.signedInAs(it), places) }

    /** [before], as it's set up now when that's still the same user: their token or password may be a new one. */
    fun stillThe(before: BookLogin): BookLogin = login().takeIf { it.whose == before.whose } ?: before

    /**
     * [stillThe], once the server has said whose the two are: a new token of the same user can't be told from another's
     * before that. While it can't be asked it stays [before].
     */
    suspend fun renewed(before: BookLogin): BookLogin {
        val now = login()
        if (now.whose != before.whose) {
            try {
                identify(now)
                identify(before)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.d("Books", "Can't tell yet whether it's the same user: ${e.message}")
            }
        }
        return if (now.whose == before.whose) now else before
    }

    /** Asks the server whose [login] is, unless that's known: once for each token. Throws when it can't be asked. */
    suspend fun identify(login: BookLogin) {
        if (!places.known(login.settings)) places.learn(login.settings, login.api.userName())
    }

    private val _sync = MutableStateFlow(BookSync())
    /** The last sync from Home's Source filter (issue #693): running, what it found, or why it failed. */
    val sync: StateFlow<BookSync> = _sync.asStateFlow()

    /**
     * Reads everything from Audiobookshelf again (issue #693): its libraries, how many books and podcasts each has,
     * Home's shelves and the progress. Nothing is kept on the phone, so this is what a sync is for books.
     */
    suspend fun syncAll() {
        if (_sync.value.running || !ready) return
        _sync.value = BookSync(running = true)
        try {
            forget()
            val libs = libraries()
            var books = 0
            var podcasts = 0
            for (lib in libs) {
                val n = api.itemCount(lib.id)
                if (lib.podcasts) podcasts += n else books += n
            }
            refreshShelves(podcasts = false, force = true)
            refreshShelves(podcasts = true, force = true)
            _sync.value = BookSync(libraries = libs.size, books = books, podcasts = podcasts, done = true)
            AppLog.i("Books", "Synced: ${libs.size} libraries, $books books, $podcasts podcasts")
        } catch (e: CancellationException) {
            _sync.value = BookSync()
            throw e
        } catch (e: Exception) {
            AppLog.w("Books", "Sync failed: ${e.message}")
            _sync.value = BookSync(error = e.message ?: "Couldn't reach Audiobookshelf")
        }
    }

    suspend fun libraries(): List<AbsLibrary> = libraries ?: api.libraries().also { libraries = it }

    /**
     * After a scan or a new login (#582): the next read asks the server for everything again. It waits for a read that's
     * under way, so that one can't put what the server said before back in after this.
     */
    suspend fun forget() = refreshing.withLock {
        libraries = null
        shelvesAt.clear()
        everything.clear()
        everythingAt.clear()
        progressAt = 0L
        forgotten++
    }

    private val _shelves = MutableStateFlow<Map<Boolean, List<BookShelf>>>(emptyMap())
    /**
     * Home's shelves as last read, books under false and podcasts under true (#569). Kept while the app runs, so the
     * carousel comes back with its cards, at its full height, when it scrolls into view again.
     */
    val shelvesState: StateFlow<Map<Boolean, List<BookShelf>>> = _shelves.asStateFlow()
    private val shelvesAt = HashMap<Boolean, Long>()
    /** Every book under false and every podcast under true, and when they were read. */
    private val everything = HashMap<Boolean, List<Book>>()
    private val everythingAt = HashMap<Boolean, Long>()
    private var progressAt = 0L
    private val refreshing = Mutex()

    /**
     * Reads Home's shelves and the progress again when the last read is older than [FRESH_MS] (#569), else keeps them.
     * Once at a time, so the books and podcasts carousels don't both ask. With no library of that kind, nothing is
     * asked at all.
     */
    suspend fun refreshShelves(podcasts: Boolean, force: Boolean = false) = refreshing.withLock {
        val now = System.currentTimeMillis()
        if (!force && isFresh(shelvesAt[podcasts], now)) return@withLock
        val libs = attempt("Libraries") { libraries() }
        if (libs == null) {
            // Siansa was started without a connection: the downloaded books can still be opened from Home.
            val here = onPhone().filter { it.podcast == podcasts }
            if (_shelves.value[podcasts].isNullOrEmpty() && here.isNotEmpty()) {
                _shelves.value = _shelves.value + (podcasts to listOf(BookShelf(BookShelf.ALL, "All", here)))
            }
            return@withLock
        }
        if (libs.none { it.podcasts == podcasts }) {
            shelvesAt[podcasts] = now
            _shelves.value = _shelves.value + (podcasts to emptyList())
            return@withLock
        }
        refreshProgressLocked(force, now)
        _shelves.value = _shelves.value + (podcasts to shelves(podcasts, force))
        shelvesAt[podcasts] = now
    }

    /**
     * The shelves of every library of that kind, in Audiobookshelf's own home order, then one more with everything in them
     * ([BookShelf.ALL]): its own shelves hold only the newest, and leave some out. That one is kept for [ALL_FRESH_MS]
     * unless [force]d, as a large library is many pages to read; something just added is on the server's own shelves.
     */
    suspend fun shelves(podcasts: Boolean, force: Boolean = false, now: Long = System.currentTimeMillis()): List<BookShelf> {
        val libs = libraries().filter { it.podcasts == podcasts }
        val own = libs.flatMap { lib -> attempt("Shelves of ${lib.name}") { api.shelves(lib.id) } ?: emptyList() }
        if (libs.isNotEmpty() && (force || !isFresh(everythingAt[podcasts], now, ALL_FRESH_MS))) {
            attempt(if (podcasts) "All podcasts" else "All books") { all(podcasts, BookSort.TITLE) }?.let {
                everything[podcasts] = it
                everythingAt[podcasts] = now
            }
        }
        val shelves = own + listOfNotNull(everything[podcasts]?.takeIf { libs.isNotEmpty() }?.let { BookShelf(BookShelf.ALL, "All", it) })
        shelves.forEach { s -> s.books.forEach { booksById[it.id] = it } }
        AppLog.i("Books", "${if (podcasts) "Podcast" else "Book"} shelves: ${shelves.size} from ${libs.size} libraries, ${shelves.sumOf { it.books.size }} items")
        return shelves
    }

    /** Every book (or podcast) the user can see, [sort] as Audiobookshelf names it, across all its libraries. */
    suspend fun all(podcasts: Boolean, sort: BookSort): List<Book> {
        val libs = libraries().filter { it.podcasts == podcasts }
        val out = ArrayList<Book>()
        for (lib in libs) {
            var page = 0
            while (true) {
                val items = api.items(lib.id, page, PAGE, sort.field, sort.desc)
                out += items
                if (items.size < PAGE) break
                page++
            }
        }
        out.forEach { booksById[it.id] = it }
        AppLog.i("Books", "All ${if (podcasts) "podcasts" else "books"}: ${out.size}")
        return out
    }

    /** A book with its chapters: from the server, then kept. */
    /** Books and podcasts across every library matching [query]; a library that fails is skipped (issue #531). */
    suspend fun search(query: String): List<Book> = libraries().flatMap { lib ->
        runCatching { api.search(lib.id, query) }.onFailure { AppLog.w("Books", "Search in ${lib.name}: ${it.message}") }.getOrDefault(emptyList())
    }.distinctBy { it.id }.also { list -> list.forEach { booksById[it.id] = it } }

    suspend fun book(id: String): Book = api.book(id).also { booksById[id] = it }

    /** The book as last seen, without asking the server; null when never loaded. */
    fun known(id: String): Book? = booksById[id]

    /**
     * [block]'s answer, or null with a warning when the server fails. A cancelled call (the screen asking for it has
     * gone) is passed on, not logged as the server's failure (#553).
     */
    private suspend fun <T> attempt(what: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w("Books", "$what: ${e.message}")
        null
    }

    /** Reads every progress the user has, unless read within [FRESH_MS] (#569); the player keeps it current between. */
    suspend fun refreshProgress(force: Boolean = false) = refreshing.withLock { refreshProgressLocked(force, System.currentTimeMillis()) }

    private suspend fun refreshProgressLocked(force: Boolean, now: Long) {
        if (!force && isFresh(progressAt, now)) return
        val login = login()
        attempt("Whose login it is") { identify(login) } ?: return
        for (key in places.waiting(login.whose).map { BookPlaces.keyOf(it) }) {
            fun notLoaded() = key != places.loaded // the player sends that one itself
            val reached = places.sending.withLock { !notLoaded() || send(key, login, ::notLoaded) }
            if (!reached) return
        }
        val asked = System.currentTimeMillis()
        val all = attempt("Progress") { login.api.progressList() } ?: return
        if (!places.heard(all, asked, login.whose)) return
        val waiting = places.waiting().associateBy { BookPlaces.keyOf(it) }
        _progress.value = AudiobookshelfApi.latestProgress(all.filter { BookPlaces.keyOf(it) !in waiting } + waiting.values)
        progressAt = now
    }

    /** The last places known, until the server has answered: right after a start, or without a connection. */
    fun showKeptProgress() {
        val kept = AudiobookshelfApi.latestProgress(places.all().filter { it.started })
        _progress.update { kept + it }
    }

    /**
     * Sends the place in [key] that waits, if any: reached by [login] while the server couldn't be, before the server's
     * own is read. When another device has listened on since, that place counts instead. Nothing changes any more once it
     * isn't [wanted]. False when the server still can't be reached. Called with [BookPlaces.sending] held.
     */
    suspend fun send(key: String, login: BookLogin, wanted: () -> Boolean): Boolean {
        var place: BookProgress? = null
        try {
            identify(login)
            val whose = login.whose
            place = places.waitingFor(key, whose) ?: return true
            val there = login.api.progress(key)
            if (!wanted()) return true
            if (there != null && places.newerThere(key, there, whose = whose)) {
                AppLog.i("Books", "$key went on elsewhere, at ${there.currentSec.toInt()} s: ${place.currentSec.toInt()} s isn't sent")
                places.take(key, there, whose)
            } else {
                places.trying(key, place.currentSec, whose)
                login.api.setProgress(key, place.currentSec, place.durationSec, place.finished)
                places.saved(key, place.currentSec, place.finished, whose)
                AppLog.i("Books", "Sent the place reached without a connection: $key at ${place.currentSec.toInt()} s")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Books", "Couldn't send the place in $key: ${e.message}")
            if (e !is ApiException) return false
            // Gone from the server, it seems for good: a proxy may say so while Audiobookshelf is only down.
            if (place != null && e.code == 404 && System.currentTimeMillis() - place.updatedAt > GONE_MS) places.dropped(key, login.whose)
        }
        return true
    }

    /** What the player found out, kept here so the screens follow. */
    fun noteProgress(p: BookProgress) {
        _progress.value = _progress.value + (p.bookId to p)
    }

    /** Books the listener is part-way through, newest first, for "Continue listening". */
    suspend fun inProgress(): List<Book> = api.inProgress().also { list -> list.forEach { booksById[it.id] = it } }

    /** How often [forget] ran: what was asked before the last one isn't used. */
    @Volatile private var forgotten = 0

    /** The books in progress as last read: when, and after how many [forget]s it was asked. */
    private class InProgress(val books: List<Book>, val at: Long, val asked: Int)
    @Volatile private var inProgressKept: InProgress? = null

    /**
     * [inProgress], read again only when the last read is older than [FRESH_MS] (issue #784): Home's notices ask
     * each time their row comes back into view, and scrolling past mustn't ask the server each time (#569). What's kept
     * says when it was asked, in one piece, and counts only while nothing was forgotten since: an answer from before a
     * new login is the old server's, whenever it arrives. Not under the shelves' lock, so a notice never waits for a
     * long read of every book.
     */
    suspend fun inProgressFresh(now: Long = System.currentTimeMillis()): List<Book> {
        inProgressKept?.takeIf { it.asked == forgotten && isFresh(it.at, now) }?.let { return it.books }
        val asked = forgotten
        return inProgress().also { inProgressKept = InProgress(it, now, asked) }
    }

    companion object {
        const val PAGE = 100
        /** How long Home's shelves and the progress count as fresh: scrolling past doesn't ask the server again (#569). */
        const val FRESH_MS = 60_000L
        /** How long a place waits for a book the server doesn't have (30 days). */
        const val GONE_MS = 30 * 24 * 3_600_000L
        /** How long the list of everything does ([shelves]). */
        const val ALL_FRESH_MS = 10 * 60_000L

        /** Whether something read at [at] is still fresh at [now]; never read is never fresh. */
        fun isFresh(at: Long?, now: Long, freshMs: Long = FRESH_MS): Boolean = at != null && at > 0 && now - at in 0 until freshMs
    }
}

/** How a list of books is sorted (issue #521), by Audiobookshelf's field names. */
enum class BookSort(val label: String, val field: String, val desc: Boolean) {
    RECENT("Recents", "mtimeMs", true),
    TITLE("Title", "media.metadata.title", false),
    AUTHOR("Author", "media.metadata.authorName", false),
    SERIES("Series", "media.metadata.seriesName", false),
    ADDED("Recently added", "addedAt", true),
}

/** A sync of the books and podcasts (issue #693). */
data class BookSync(
    val running: Boolean = false,
    val libraries: Int = 0,
    val books: Int = 0,
    val podcasts: Int = 0,
    val error: String? = null,
    val done: Boolean = false,
)
