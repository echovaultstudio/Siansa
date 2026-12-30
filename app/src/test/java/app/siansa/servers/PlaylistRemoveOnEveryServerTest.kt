package app.siansa.servers

import android.app.Application
import app.siansa.data.LibraryRepository
import app.siansa.data.LocalPlaylists
import app.siansa.data.PlaylistEditor
import app.siansa.data.RemovedPlaylists
import app.siansa.data.Song
import app.siansa.net.EmbyApi
import app.siansa.net.MusicSource
import app.siansa.net.NavidromeNativeApi
import app.siansa.net.SourceKind
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * "Remove from this playlist" takes out the song that was tapped, also while the page still shows an older list than the
 * server has. Navidrome removes by place in the list and Emby and Jellyfin by an entry looked up by place, so a place
 * from an older list is another song's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlaylistRemoveOnEveryServerTest {
    private val context = RuntimeEnvironment.getApplication()

    /** [server] with a playlist "p1" of [ids], which it changes as asked; [removals] counts how often. */
    private class Playlisted(val server: TestServer, ids: List<String>) {
        /** Each song with its entry's own id. */
        private val entries = ids.mapIndexed { i, id -> "entry$i" to id }.toMutableList()
        var removals = 0
        val ids get() = entries.map { it.second }

        private fun navidrome(url: HttpUrl): String {
            // All by their places before any goes, as Navidrome does.
            url.queryParameterValues("songIndexToRemove").mapNotNull { it?.toInt() }.takeIf { it.isNotEmpty() }?.let { gone ->
                gone.sortedDescending().forEach { entries.removeAt(it) }
                removals++
            }
            val songs = entries.joinToString(",") { (_, id) -> """{"id":"$id","title":"Song $id","duration":200}""" }
            return """{"subsonic-response":{"status":"ok","version":"1.16.1","playlist":{"id":"p1","name":"Mine","entry":[$songs]}}}"""
        }

        private fun embyLike(url: HttpUrl, method: String): String = when {
            method == "DELETE" -> {
                val gone = url.queryParameter("EntryIds").orEmpty().split(",")
                entries.removeAll { it.first in gone }
                removals++
                ""
            }
            url.encodedPath.endsWith("/Playlists/p1/Items") -> """{"Items":[""" +
                entries.joinToString(",") { (entry, id) -> """{"Id":"$id","Name":"Song $id","Type":"Audio","PlaylistItemId":"$entry"}""" } + "]}"
            url.encodedPath.endsWith("/Items/p1") -> """{"Id":"p1","Name":"Mine","Type":"Playlist"}"""
            else -> "{}"
        }

        private val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val url = chain.request().url
            val body = if (server.kind == SourceKind.OPENSUBSONIC) navidrome(url) else embyLike(url, chain.request().method)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }).build()

        val source: MusicSource = server.settings.let { s ->
            if (server.kind == SourceKind.OPENSUBSONIC) SubsonicApi(http) { s }
            else EmbyApi(http, { s }, recall = { EmbyApi.Login(s.navidromeUrl.trimEnd('/') + "|" + s.navidromeUser, "u1", "token") },
                jellyfin = server.kind == SourceKind.JELLYFIN)
        }
    }

    private val local = LocalPlaylists(context)

    private fun editor(on: Playlisted) = PlaylistEditor(
        on.source, NavidromeNativeApi(OkHttpClient()) { on.server.settings }, LibraryRepository(context), local, RemovedPlaylists(context),
        isOffline = { false },
    )

    private fun song(id: String) = Song(id, "Song $id")

    @Test fun theTappedSongGoesWhileThePageShowsTheListFromBefore() = runBlocking {
        for (server in EveryServer.all) {
            val on = Playlisted(server, listOf("a", "b", "c", "d", "e"))
            val editor = editor(on)
            assertTrue(server.name, editor.remove("p1", song("b"), 1).isSuccess)
            // The page still shows a, b, c, d, e: d is at 3 there, where the server has e by now.
            assertTrue(server.name, editor.remove("p1", song("d"), 3).isSuccess)
            assertEquals(server.name, listOf("a", "c", "e"), on.ids)
        }
    }

    @Test fun aSongThatIsGoneAlreadyTakesNoOtherWithIt() = runBlocking {
        for (server in EveryServer.all) {
            val on = Playlisted(server, listOf("a", "c"))
            val result = editor(on).remove("p1", song("b"), 1)
            assertTrue(server.name, result.exceptionOrNull() is PlaylistEditor.NotInPlaylist)
            assertEquals(server.name, listOf("a", "c"), on.ids)
            assertEquals(server.name, 0, on.removals)
        }
    }

    @Test fun ofASongThatIsInItTwiceTheTappedOneGoes() = runBlocking {
        for (server in EveryServer.all) {
            val on = Playlisted(server, listOf("a", "b", "c", "a", "d"))
            assertTrue(server.name, editor(on).remove("p1", song("a"), 3).isSuccess)
            assertEquals(server.name, listOf("a", "b", "c", "d"), on.ids)
        }
    }

    /** Several at once (issue #2083), from a page that still shows a and b, which are gone: the first two copies of c, and e. */
    @Test fun tickedSongsGoTogether() = runBlocking {
        for (server in EveryServer.all) {
            val on = Playlisted(server, listOf("c", "d", "c", "e", "c"))
            val page = listOf("a", "b", "c", "d", "c", "e", "c").map(::song)
            val gone = editor(on).remove("p1", listOf(song("b") to 1, song("c") to 2, song("c") to 4, song("e") to 5), page)
            assertEquals("${server.name}: b was gone already", 3, gone.getOrNull())
            assertEquals("${server.name}: the last c stays, after d", listOf("d", "c"), on.ids)
            assertEquals(server.name, 1, on.removals)
        }
        val id = local.create("Mine", listOf("a", "b", "a", "c").map(::song)).id
        assertTrue(editor(Playlisted(EveryServer.all.first(), emptyList())).remove(id, listOf(song("a") to 0, song("a") to 2)).isSuccess)
        assertEquals(listOf("b", "c"), local.get(id)?.songs?.map { it.id })
    }

    @Test fun aPlaylistOnThePhoneGoesBySongToo() = runBlocking {
        val editor = editor(Playlisted(EveryServer.all.first(), emptyList()))
        val id = local.create("Mine", listOf("a", "b", "c", "d").map(::song)).id
        assertTrue(editor.remove(id, song("a"), 0).isSuccess)
        assertTrue(editor.remove(id, song("c"), 2).isSuccess)
        assertTrue(editor.remove(id, song("c"), 2).exceptionOrNull() is PlaylistEditor.NotInPlaylist)
        assertEquals(listOf("b", "d"), local.get(id)?.songs?.map { it.id })
    }

    @Test fun theNearestCopyIsTheOneShown() {
        val songs = listOf("a", "b", "a", "c", "a").map(::song)
        assertEquals(0, PlaylistEditor.placeOf(songs, "a", 0))
        assertEquals(2, PlaylistEditor.placeOf(songs, "a", 2))
        assertEquals("Two were taken out above it", 4, PlaylistEditor.placeOf(songs, "a", 6))
        assertNull(PlaylistEditor.placeOf(songs, "x", 1))
    }
}
