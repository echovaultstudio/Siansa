package app.siansa.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * A source that couldn't be opened says so at the first read instead of at once.
 *
 * Media3 (up to 1.9 at least) loses the place in a song when the seek bar is moved while the server can't be reached:
 * the first try at the new spot fails as it opens, and the next try carries on where the load *before* the seek had
 * come to, with the new spot's time on it. The bar then shows 9:10 while the first minute of the song is heard, once
 * the connection is back or when that part is in the song cache. A try that fails while reading keeps its place.
 * Media3's own code has this put right since (`inputInitialized` in ProgressiveMediaPeriod): this can go with the
 * version that brings it.
 */
@OptIn(UnstableApi::class)
internal class OpenErrorsLater(private val source: DataSource) : DataSource {
    private var failure: IOException? = null

    override fun addTransferListener(transferListener: TransferListener) = source.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        failure = null
        return try {
            source.open(dataSpec)
        } catch (e: IOException) {
            failure = e
            C.LENGTH_UNSET.toLong()
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        failure?.let { throw it }
        return source.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = source.uri

    override fun getResponseHeaders(): Map<String, List<String>> = if (failure == null) source.responseHeaders else emptyMap()

    override fun close() {
        failure = null
        source.close()
    }

    class Factory(private val source: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = OpenErrorsLater(source.createDataSource())
    }
}
