package app.siansa.offline

import android.content.Context
import app.siansa.data.Book
import app.siansa.log.AppLog
import app.siansa.net.AudiobookshelfApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Whole-book downloads (issue #521: the whole book, never part): a book's files under
 * books/<id>/, one per file as Audiobookshelf sends them, so the book player plays them off the phone when
 * there, with the same positions. Progress still syncs to the server when it can be reached.
 */
class BookDownloads(context: Context, private val http: OkHttpClient, private val api: AudiobookshelfApi) {
    private val root = File(context.filesDir, "books")
    private val _state = MutableStateFlow(BookDownloadState(done = onPhone()))
    /** Downloaded book ids, and the ones being fetched, each with its own progress. */
    val state: StateFlow<BookDownloadState> = _state.asStateFlow()

    private fun dir(id: String) = File(root, id.replace(Regex("[^A-Za-z0-9_-]"), "_"))

    private fun onPhone(): Set<String> = root.listFiles()?.filter { File(it, DONE).isFile }?.map { it.name }?.toSet().orEmpty()

    fun isDownloaded(bookId: String): Boolean = File(dir(bookId), DONE).isFile

    /** The downloaded file for the book's file [index], or null when the book isn't on the phone. */
    fun fileFor(bookId: String, index: Int): File? = File(dir(bookId), "$index.audio").takeIf { isDownloaded(bookId) && it.isFile }

    /**
     * Fetches every file of [book]. Opens a session for the file list, then closes it without a listen. Once begun it
     * goes on to its end, also when the page it was asked on is left. Books can come at the same time; a book that's
     * already on its way isn't fetched twice.
     */
    suspend fun download(book: Book) = withContext(Dispatchers.IO + NonCancellable) {
        val before = _state.getAndUpdate { if (book.id in it.fetching) it else it.at(book.id, BookFetch()) }
        if (book.id in before.fetching) return@withContext
        val d = dir(book.id)
        d.mkdirs()
        try {
            val session = api.startSession(book.id)
            _state.update { it.at(book.id, BookFetch(of = session.tracks.size)) }
            AppLog.i("BookDownloads", "Downloading \"${book.title}\": ${session.tracks.size} files")
            session.tracks.forEachIndexed { i, track ->
                val target = File(d, "$i.audio")
                if (!target.isFile) {
                    val part = File(d, "$i.part")
                    http.newCall(Request.Builder().url(api.trackUrl(track.contentUrl)).build()).execute().use { response ->
                        if (!response.isSuccessful) throw IOException("Audiobookshelf answered HTTP ${response.code} for file ${i + 1}")
                        val body = response.body ?: throw IOException("No data for file ${i + 1}")
                        part.outputStream().use { out -> body.byteStream().copyTo(out) }
                    }
                    if (!part.renameTo(target)) throw IOException("Couldn't save file ${i + 1}")
                }
                _state.update { it.at(book.id, BookFetch(i + 1, session.tracks.size)) }
            }
            // Without a place: the one it began with may be old by now, and would put the listener back.
            runCatching { api.closeSession(session.id) }
            File(d, DONE).writeText(book.id)
            ended(book.id)
            AppLog.i("BookDownloads", "Downloaded \"${book.title}\" (${session.tracks.size} files)")
        } catch (e: Exception) {
            AppLog.w("BookDownloads", "Download of \"${book.title}\" failed: ${e.message}")
            ended(book.id)
            throw e
        }
    }

    private fun ended(bookId: String) = _state.update { BookDownloadState(onPhone(), it.fetching - bookId) }

    fun remove(bookId: String) {
        dir(bookId).deleteRecursively()
        _state.update { it.copy(done = onPhone()) }
        AppLog.i("BookDownloads", "Removed the download of $bookId")
    }

    companion object {
        private const val DONE = "done"
    }
}

/** The books on the phone ([done]) and the ones on their way ([fetching]), by id. */
data class BookDownloadState(val done: Set<String> = emptySet(), val fetching: Map<String, BookFetch> = emptyMap()) {
    internal fun at(bookId: String, progress: BookFetch) = copy(fetching = fetching + (bookId to progress))
}

/** Files here ([fetched]) of all the book's files ([of]; 0 until the server has said how many). */
data class BookFetch(val fetched: Int = 0, val of: Int = 0)
