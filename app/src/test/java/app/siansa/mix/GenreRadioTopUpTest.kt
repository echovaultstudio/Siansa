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

    /** The new list ends with the radio's last song, so the radio itself can't tell that it isn't its own. */
    @Test fun songsFoundForAReplacedQueueAreDropped() {
        startRadio()
        val radio = GenreRadio::class.java.getDeclaredField("session").apply { isAccessible = true }.get(graph.genreRadio)
        GenreRadio::class.java.getDeclaredMethod("topUp", radio.javaClass).apply { isAccessible = true }.invoke(graph.genreRadio, radio)
        val chosen = songs.filter { it.id != queue().last() }.take(9) + songs.first { it.id == queue().last() }
        graph.player.play(chosen)
        waitFor("the new list") { queue().size == chosen.size }
        settle()
        assertEquals(chosen.map { it.id }, queue())
    }

    private fun ids(range: IntRange) = range.map { "s$it" }

    @Test fun playGoesThroughTheListInItsOrder() {
        graph.genreRadio.startInOrder("Trance", songs)
        waitFor("the first songs") { queue().size == GenreRadio.PICKS }
        settle()
        assertEquals(ids(1..30), queue())
        for (round in 2..3) {
            skipToTheLastSongs()
            waitFor("batch $round") { queue().size == GenreRadio.PICKS * round }
            assertEquals(ids(1..GenreRadio.PICKS * round), queue())
        }
    }

    @Test fun aTappedSongPlaysTheListFromItToItsEnd() {
        graph.genreRadio.startInOrder("Trance", songs, songs[149])
        waitFor("the first songs") { queue().size == GenreRadio.PICKS }
        settle()
        assertEquals(ids(150..179), queue())
        skipToTheLastSongs()
        waitFor("the rest of the list") { queue().size == 51 }
        assertEquals(ids(150..200), queue())
        assertFalse("What follows the list is left to When the queue ends", graph.genreRadio.active)
        skipToTheLastSongs()
        settle()
        assertEquals("The list doesn't start over", 51, queue().size)
    }

    @Test fun aShortListIsQueuedWhole() {
        graph.genreRadio.startInOrder("Trance", songs, songs[197])
        waitFor("its songs") { queue() == ids(198..200) }
        assertFalse(graph.genreRadio.active)
    }

    @Test fun withoutAConnectionTheDownloadedOnesPlayInOrder() {
        graph.player.isOffline = { true }
        graph.player.isDownloaded = { it.drop(1).toInt() % 4 == 0 }
        graph.genreRadio.startInOrder("Trance", songs, songs[0])
        waitFor("the first songs") { queue().size == GenreRadio.PICKS }
        assertEquals((4..120 step 4).map { "s$it" }, queue())
        settle()
        skipToTheLastSongs()
        waitFor("the rest") { queue().size == 50 }
        assertEquals((4..200 step 4).map { "s$it" }, queue())
    }

    @Test fun shuffledWithoutAConnectionOnlyDownloadedOnesArePicked() {
        graph.player.isOffline = { true }
        graph.player.isDownloaded = { it.drop(1).toInt() <= 40 }
        assertEquals(GenreRadio.PICKS, graph.genreRadio.start("Trance", songs))
        waitFor("the first songs") { queue().size == GenreRadio.PICKS }
        assertTrue(queue().all { it in ids(1..40) })
        settle()
        skipToTheLastSongs()
        waitFor("the rest of them") { queue().size == 40 }
        assertEquals(ids(1..40).toSet(), queue().toSet())
    }

    @Test fun nothingDownloadedStartsNothing() {
        graph.player.isOffline = { true }
        graph.player.isDownloaded = { false }
        assertEquals(0, graph.genreRadio.start("Trance", songs))
        graph.genreRadio.startInOrder("Trance", songs)
        settle()
        assertFalse(graph.genreRadio.active)
        assertTrue(queue().isEmpty())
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
