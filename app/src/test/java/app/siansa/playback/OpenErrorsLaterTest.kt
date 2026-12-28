package app.siansa.playback

import android.app.Application
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/** A song's source that can't be opened: the player hears of it at its first read, with the reason unchanged. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OpenErrorsLaterTest {
    private val spec = DataSpec(Uri.parse("http://music.example/rest/stream?id=a"))
    private var wrong: IOException? = null
    private val source = OpenErrorsLater.Factory {
        object : BaseDataSource(true) {
            override fun open(dataSpec: DataSpec): Long { wrong?.let { throw it }; return 100 }
            override fun read(buffer: ByteArray, offset: Int, length: Int) = length
            override fun getUri(): Uri? = spec.uri
            override fun getResponseHeaders() = mapOf("ETag" to listOf("x"))
            override fun close() = Unit
        }
    }.createDataSource()

    @Test fun whatOpensIsReadAsItIs() {
        assertEquals(100, source.open(spec))
        assertEquals(10, source.read(ByteArray(10), 0, 10))
        assertEquals(setOf("ETag"), source.responseHeaders.keys)
    }

    @Test fun whatDoesNotOpenFailsAtTheFirstRead() {
        wrong = IOException("gone")
        assertEquals(C.LENGTH_UNSET.toLong(), source.open(spec))
        assertEquals("No answer, so none of the last one's", emptyMap<String, List<String>>(), source.responseHeaders)
        assertSame(wrong, assertThrows(IOException::class.java) { source.read(ByteArray(10), 0, 10) })
        source.close()
        wrong = null
        assertEquals("And the next try is a fresh one", 100, source.open(spec))
        assertEquals(10, source.read(ByteArray(10), 0, 10))
    }
}
