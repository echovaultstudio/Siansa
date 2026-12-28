package app.siansa.playback

import android.app.Application
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import app.siansa.BuildConfig
import app.siansa.car.CarCoverProvider
import app.siansa.data.OutsideMedia
import app.siansa.data.Song
import app.siansa.data.Station
import app.siansa.servers.EveryServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What other apps get of a queued song through the media session: nothing that holds the server's login. The song's
 * and the cover's own addresses carry it on every kind of server, so the song's stays with the player and the cover
 * is named by an address of Siansa's own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class QueuedSongForOthersTest {
    /** Every text in [bundle], however deep: what an app on the other side of the media session can read. */
    private fun texts(bundle: Bundle): List<String> = bundle.keySet().flatMap { key ->
        @Suppress("DEPRECATION")
        when (val value = bundle.get(key)) {
            is Bundle -> texts(value)
            null -> emptyList()
            else -> listOf(value.toString())
        }
    }

    @Test fun aQueuedSongShowsOtherAppsNoLogin() {
        for (server in EveryServer.all) {
            val api = server.source()
            val item = Song(id = server.songId, title = "Song", artist = "Artist", album = "Album", coverArt = server.songId).toMediaItem(api)

            assertEquals("$server: the player has the song's address", Uri.parse(api.streamUrl(server.songId)), item.localConfiguration?.uri)
            assertNull("$server: the request names no address", item.requestMetadata.mediaUri)
            assertEquals("$server", Uri.parse("content://${BuildConfig.APPLICATION_ID}.covers/cover/${server.songId}"), item.mediaMetadata.artworkUri)

            // As Media3 sends an item to another app, and as it fills the platform's session from it.
            val sent = texts(item.toBundle()) + listOf(item.mediaMetadata.artworkUri.toString(), item.requestMetadata.mediaUri.toString())
            val host = Uri.parse(server.settings.navidromeUrl).host!!
            assertFalse("$server: the server's address is in what other apps get: $sent", sent.any { host in it })
            for (secret in listOf("sesame", "api_key", "ApiKey", "apiKey", "&t=", "&s=", "&p=")) {
                assertFalse("$server: $secret is in what other apps get", sent.any { secret in it })
            }
        }
    }

    @Test fun aStationsPictureIsNamedBySiansasAddressToo() {
        val station = OutsideMedia.liveSong(Station(id = "s1", name = "Radio", streamUrl = "https://radio.example/live", image = "https://radio.example/logo.png"))
        val artwork = station.toMediaItem(EveryServer.all.first().source()).mediaMetadata.artworkUri!!
        assertEquals("content", artwork.scheme)
        assertEquals("web:https://radio.example/logo.png", CarCoverProvider.ownCoverIdOf(BuildConfig.APPLICATION_ID, artwork))
    }

    @Test fun onlySiansasOwnCoverAddressesNameACover() {
        val own = coverForOthers("al-1")
        assertEquals("al-1", CarCoverProvider.ownCoverIdOf(BuildConfig.APPLICATION_ID, own))
        assertNull(CarCoverProvider.ownCoverIdOf(BuildConfig.APPLICATION_ID, Uri.parse("content://other.app.covers/cover/al-1")))
        assertNull(CarCoverProvider.ownCoverIdOf(BuildConfig.APPLICATION_ID, Uri.parse("http://${BuildConfig.APPLICATION_ID}.covers/cover/al-1")))
        assertNull(CarCoverProvider.ownCoverIdOf(BuildConfig.APPLICATION_ID, Uri.parse("http://192.168.1.10:4533/rest/getCoverArt?id=al-1")))
    }

    @Test fun onlySiansaItselfSaysWhereASongPlaysFrom() {
        val server = { id: String -> "http://192.168.1.10:4533/rest/stream?id=$id" }
        val fromApp = MediaItem.Builder().setMediaId("tr-1").setUri("http://192.168.1.10:4533/rest/stream?id=tr-1&maxBitRate=96").build()
        assertEquals("The app's own address is kept", fromApp.localConfiguration!!.uri, playAddress(fromApp, own = true, server))

        val fromAnother = MediaItem.Builder().setMediaId("tr-1").setUri("http://elsewhere.example/listen")
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse("http://elsewhere.example/listen")).build()).build()
        assertEquals("Another app's address isn't opened", Uri.parse("http://192.168.1.10:4533/rest/stream?id=tr-1"), playAddress(fromAnother, own = false, server))

        val byIdAlone = MediaItem.Builder().setMediaId("tr-2").build()
        assertEquals(Uri.parse("http://192.168.1.10:4533/rest/stream?id=tr-2"), playAddress(byIdAlone, own = true, server))
        assertEquals(Uri.parse("http://192.168.1.10:4533/rest/stream?id=tr-2"), playAddress(byIdAlone, own = false, server))
    }
}
