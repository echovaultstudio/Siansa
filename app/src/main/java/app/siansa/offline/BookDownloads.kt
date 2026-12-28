package app.siansa.offline

import android.content.Context
import android.os.SystemClock
import app.siansa.data.AppJson
import app.siansa.data.Book
import app.siansa.log.AppLog
import app.siansa.net.AudiobookshelfApi
import app.siansa.net.PlayTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Whole-book downloads (issue #521: the whole book, never part): a book's files under
 * books/<id>/, one per file as Audiobookshelf sends them, so the book player plays them off the phone when
 * there, with the same positions. The book itself and how its files follow each other are kept beside them, so it opens
 * and starts without the server too. Progress still syncs to the server when it can be reached.
 */
class BookDownloads(
    context: Context,
    private val http: OkHttpClient,
    private val api: AudiobookshelfApi,
    private val transfers: Transfers = Transfers(),
) {
    private val root = File(context.filesDir, "books")
    private val _state = MutableStateFlow(BookDownloadState(done = onPhone()))
    /** Downloaded book ids, and the ones being fetched, each with its own progress. */
    val state: StateFlow<BookDownloadState> = _state.asStateFlow()

    private val _books = MutableStateFlow(kept())
    /** The books on the phone with what's known of them, the last downloaded first. */
    val books: StateFlow<List<DownloadedBook>> = _books.asStateFlow()

    private fun dir(id: String) = File(root, id.replace(Regex("[^A-Za-z0-9_-]"), "_"))

    private fun onPhone(): Set<String> = root.listFiles()?.filter { File(it, DONE).isFile }?.map { it.name }?.toSet().orEmpty()

    private fun kept(): List<DownloadedBook> = root.listFiles().orEmpty().filter { File(it, DONE).isFile }.map { d ->
        val about = runCatching { AppJson.decodeFromString(KeptBook.serializer(), File(d, ABOUT).readText()) }.getOrNull()
        DownloadedBook(d.name, about?.book, about?.files.orEmpty(), bytes = d.listFiles().orEmpty().filter { it.extension == "audio" }.sumOf { it.length() }, at = File(d, DONE).lastModified())
    }.sortedByDescending { it.at }

    /** Asks the server about the books downloaded before what they are, and where each file is in them, was kept. */
    suspend fun fillIn() = withContext(Dispatchers.IO) {
        val old = _books.value.filter { it.book == null || it.files.isEmpty() }
        if (old.isEmpty()) return@withContext
        for (one in old) {
            val about = try {
                val (book, tracks) = api.bookWithTracks(one.id)
                about(book, tracks)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.d("BookDownloads", "Nothing on the downloaded book ${one.id} yet: ${e.message}")
                continue
            }
            if (isDownloaded(one.id)) runCatching { note(about) }
        }
        _books.update { kept() }
    }

    private fun about(book: Book, tracks: List<PlayTrack>) = KeptBook(book, tracks.map { KeptFile(it.index, it.startOffsetSec, it.durationSec) })

    /** A downloaded book as it was then; null when it isn't on the phone. */
    fun book(id: String): Book? = _books.value.firstOrNull { it.book?.id == id }?.book

    /** Where a downloaded book's files are in it, to play it without the server; null when they aren't all known and here. */
    fun files(id: String): List<KeptFile>? =
        _books.value.firstOrNull { it.book?.id == id }?.files?.takeIf { files -> files.isNotEmpty() && files.all { fileFor(id, it.index) != null } }

    private fun note(about: KeptBook) = File(dir(about.book.id), ABOUT).writeText(AppJson.encodeToString(KeptBook.serializer(), about))

    fun isDownloaded(bookId: String): Boolean = File(dir(bookId), DONE).isFile

    /** The downloaded file for the book's file [index], or null when the book isn't on the phone. */
    fun fileFor(bookId: String, index: Int): File? = File(dir(bookId), "$index.audio").takeIf { isDownloaded(bookId) && it.isFile }

    /**
     * Fetches every file of [book]. Opens a session for the file list, then closes it without a listen. Once begun it
     * goes on to its end, also when the page it was asked on is left. Books can come at the same time; a book that's
     * already on its way isn't fetched twice.
     */
    suspend fun download(book: Book) = withContext(Dispatchers.IO + NonCancellable) {
        val before = _state.getAndUpdate { if (book.id in it.fetching) it else it.at(book.id, BookFetch(book = book)) }
        if (book.id in before.fetching) return@withContext
        val d = dir(book.id)
        d.mkdirs()
        val key = Transfers.book(book.id)
        transfers.begin(key)
        try {
            val session = api.startSession(book.id)
            // How big the whole book is, when the server says it of every file.
            var total = if (session.tracks.all { it.bytes > 0 }) session.tracks.sumOf { it.bytes } else 0L
            var here = 0L
            var came = 0L
            val began = SystemClock.elapsedRealtime()
            fun show(files: Int) = _state.update { it.at(book.id, BookFetch(files, session.tracks.size, here, total, book)) }
            show(0)
            AppLog.i("BookDownloads", "Downloading \"${book.title}\": ${session.tracks.size} files" + if (total > 0) ", ${total / 1_048_576} MB" else "")
            session.tracks.forEachIndexed { i, track ->
                val target = File(d, "$i.audio")
                if (!target.isFile) {
                    val part = File(d, "$i.part")
                    http.newCall(Request.Builder().url(api.trackUrl(track.contentUrl)).build()).execute().use { response ->
                        if (!response.isSuccessful) throw IOException("Audiobookshelf answered HTTP ${response.code} for file ${i + 1}")
                        val body = response.body ?: throw IOException("No data for file ${i + 1}")
                        if (session.tracks.size == 1 && body.contentLength() > 0) total = body.contentLength()
                        var lastShown = -SHOW_EVERY_MS
                        part.outputStream().use { out ->
                            body.byteStream().use { input ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    out.write(buffer, 0, n)
                                    here += n
                                    came += n
                                    transfers.got(key, n)
                                    val at = SystemClock.elapsedRealtime()
                                    if (at - lastShown >= SHOW_EVERY_MS) {
                                        lastShown = at
                                        show(i)
                                    }
                                }
                            }
                        }
                    }
                    if (!part.renameTo(target)) throw IOException("Couldn't save file ${i + 1}")
                } else {
                    here += target.length()
                }
                show(i + 1)
            }
            // Without a place: the one it began with may be old by now, and would put the listener back.
            runCatching { api.closeSession(session.id) }
            // The one asked for may be from a list, without its chapters.
            val whole = if (book.chapters.isNotEmpty()) book else runCatching { api.book(book.id) }.getOrDefault(book)
            note(about(whole, session.tracks))
            File(d, DONE).writeText(book.id)
            ended(book.id)
            AppLog.i("BookDownloads", "Downloaded \"${book.title}\" (${session.tracks.size} files): ${Transfers.described(came, SystemClock.elapsedRealtime() - began)}")
        } catch (e: Exception) {
            AppLog.w("BookDownloads", "Download of \"${book.title}\" failed: ${e.message}")
            ended(book.id)
            throw e
        } finally {
            transfers.ended(key)
        }
    }

    private fun ended(bookId: String) {
        // update, so a book removed while the phone is read isn't put back.
        _books.update { kept() }
        _state.update { BookDownloadState(onPhone(), it.fetching - bookId) }
    }

    fun remove(bookId: String) {
        val d = dir(bookId)
        if (!d.deleteRecursively()) AppLog.w("BookDownloads", "Some files of $bookId couldn't be deleted")
        // Taken out of the lists, not read again from the phone: this runs on the main thread, once per book for all.
        _books.update { all -> all.filterNot { it.id == d.name } }
        _state.update { it.copy(done = it.done - d.name) }
        AppLog.i("BookDownloads", "Removed the download of $bookId")
    }

    /** Removes every downloaded book; one still on its way goes on. */
    fun removeAll() = _books.value.forEach { remove(it.id) }

    companion object {
        private const val DONE = "done"
        /** What's known of the book, so it can be listed without a connection. */
        private const val ABOUT = "book.json"
        private const val SHOW_EVERY_MS = 250L
    }
}

/** The books on the phone ([done]) and the ones on their way ([fetching]), by id. */
data class BookDownloadState(val done: Set<String> = emptySet(), val fetching: Map<String, BookFetch> = emptyMap()) {
    internal fun at(bookId: String, progress: BookFetch) = copy(fetching = fetching + (bookId to progress))
}

/**
 * A book on its way: files here ([fetched]) of all its files ([of]; 0 until the server has said how many), and [bytes]
 * here of its [total] (0 when the server doesn't say how big it is).
 */
data class BookFetch(val fetched: Int = 0, val of: Int = 0, val bytes: Long = 0, val total: Long = 0, val book: Book? = null) {
    /** How much is here, 0 to 1: by size when it's known, as a book is often one big file; else by files. */
    val part: Float get() = when {
        total > 0 -> (bytes.toFloat() / total).coerceIn(0f, 1f)
        of > 0 -> fetched.toFloat() / of
        else -> 0f
    }
}

/** A book on the phone: [book] is null for one downloaded before that was kept with it, until the server is asked. */
data class DownloadedBook(val id: String, val book: Book?, val files: List<KeptFile>, val bytes: Long, val at: Long)

/** What's kept beside a downloaded book's files: the book, and its [files], empty for one downloaded before they were kept. */
@Serializable
data class KeptBook(val book: Book, val files: List<KeptFile> = emptyList())

/** A downloaded book's file: where it starts in the whole book and how long it is, in seconds. */
@Serializable
data class KeptFile(val index: Int, val startSec: Double, val durationSec: Double)
