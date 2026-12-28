package app.siansa.mix

import android.app.Application
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.Song
import app.siansa.playback.PlayerConnection
import app.siansa.playback.toMediaItem
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A genre's radio near the end of its queue, with a real MediaController: it refuses calls from any thread but the main
 * one, which is how the radio used to end after its first songs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class GenreRadioTopUpTest {
    private val context = RuntimeEnvironment.getApplication()
    private val graph = AppGraph(context)
    private val songs = (1..SONGS).map {
        Song(id = "s$it", title = "Song $it", artist = "Northlane", artistId = "a", album = "Alien", albumId = "al", genre = "Trance", durationSec = 200)
    }
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private lateinit var controller: MediaController

    @Before fun aLibraryAndAPlayer() {
        runBlocking {
            graph.library.replaceArtists(listOf(Artist("a", "Northlane")))
            graph.library.putAlbumsAndSongs(listOf(Album("al", "Alien", artist = "Northlane", artistId = "a")), songs, emptyList(), emptyList())
            graph.library.showFolders(emptySet())
        }
        player = ExoPlayer.Builder(context).build()
        session = MediaSession.Builder(context, player).setCallback(TakesSongs).build()
        val building = MediaController.Builder(context, session.token).buildAsync()
        waitFor("the controller") { building.isDone }
        controller = building.get()
        graph.player.isOffline = { false }  // there is no server here, and only downloads play without one
        graph.player.onPlayStarted = {}  // nor a book player to pause
        // The app's connection, with this controller in place of the one to its playback service.
        field("controller").set(graph.player, controller)
        controller.addListener(field("listener").get(graph.player) as Player.Listener)
    }

    @After fun close() {
        graph.genreRadio.stop()
        controller.release()
        session.release()
        player.release()
        graph.history.close()
    }

    private fun field(name: String) = PlayerConnection::class.java.getDeclaredField(name).apply { isAccessible = true }

    private fun waitFor(what: String, done: () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000
        while (!done()) {
            assertTrue("Waited too long for $what", System.currentTimeMillis() < until)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    /** Lets work that should not change anything run its course. */
    private fun settle() = repeat(30) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(10)
    }

    private fun queue() = graph.player.state.value.queue.map { it.id }

    private fun startRadio() {
        graph.genreRadio.start("Trance", songs)
        waitFor("the first songs") { queue().size == GenreRadio.PICKS }
        settle()
        assertEquals("Nothing is added while there's plenty left", GenreRadio.PICKS, queue().size)
    }

    private fun skipToTheLastSongs() = controller.seekTo(controller.mediaItemCount - 1 - GenreRadio.WHEN_LEFT, 0L)

    @Test fun moreSongsAreAddedEachTimeTheQueueNearsItsEnd() {
        startRadio()
        for (round in 2..4) {
            skipToTheLastSongs()
            waitFor("batch $round") { queue().size == GenreRadio.PICKS * round }
            settle()
            assertTrue("The radio is still on after batch $round", graph.genreRadio.active)
        }
        assertEquals("No song comes twice while there are new ones", queue().size, queue().toSet().size)
    }

    @Test fun yourOwnSongAfterTheRadiosEndsIt() {
        startRadio()
        skipToTheLastSongs()
        waitFor("the second batch") { queue().size == GenreRadio.PICKS * 2 }
        controller.addMediaItem(Song(id = "mine", title = "Mine", artist = "Me").toMediaItem(graph.source))
        waitFor("the radio to end") { !graph.genreRadio.active }
        skipToTheLastSongs()
        settle()
        assertEquals("mine", queue().last())
        assertFalse(graph.genreRadio.active)
    }

    /** A song's address isn't sent to the session, which finds it again itself, as the app's own does. */
    private object TakesSongs : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { it.buildUpon().setUri("http://127.0.0.1:1/${it.mediaId}").build() }.toMutableList())
    }

    private companion object {
        const val SONGS = 200
    }
}
