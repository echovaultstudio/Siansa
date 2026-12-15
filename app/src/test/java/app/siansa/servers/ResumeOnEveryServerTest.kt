package app.siansa.servers

import android.app.Application
import app.siansa.data.Song
import app.siansa.playback.SavedQueue
import app.siansa.playback.streamSongId
import app.siansa.playback.toMediaItem
import app.siansa.playback.toSong
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A saved queue resumed by headphones or a car (issue #1752) plays from every server: each song gets an address the
 * player finds it in ([streamSongId], issue #903), and keeps its details.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ResumeOnEveryServerTest {
    @Test fun aResumedQueuePlaysOnEveryServer() {
        EveryServer.all.forEach { server ->
            val song = Song(id = server.songId, title = "Night Drive", artist = "Glass Coast", album = "Harbour", durationSec = 214)
            val saved = SavedQueue(listOf(song), 0, 30_000)
            val item = saved.songs.map { it.toMediaItem(server.source()) }[saved.index]
            assertEquals(server.name, server.songId, item.mediaId)
            assertEquals(server.name, server.songId, streamSongId(item.localConfiguration!!.uri))
            assertEquals(server.name, "Night Drive", item.mediaMetadata.title.toString())
            assertEquals(server.name, song, item.toSong())
        }
    }
}
