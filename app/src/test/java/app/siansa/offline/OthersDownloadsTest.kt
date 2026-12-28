package app.siansa.offline

import android.app.Application
import androidx.work.NetworkType
import app.siansa.data.LibraryRepository
import app.siansa.data.Song
import app.siansa.net.EmbyApi
import app.siansa.net.MusicSource
import app.siansa.net.SourceKind
import app.siansa.net.SubsonicApi
import app.siansa.servers.EveryServer
import app.siansa.servers.TestServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.ConnectException

/** Songs downloaded from another login go when it's removed, and never one a login still here can play. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OthersDownloadsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After fun stop() = scope.cancel()

    private fun answer(request: Request, code: Int, body: String, type: String = "application/json") =
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("x").body(body.toResponseBody(type.toMediaType())).build()

    /** A login on [server] that has the songs [has], each in the album "al" and nothing else. */
    private fun login(server: TestServer, has: Set<String>, reachable: Boolean = true): MusicSource {
        val s = server.settings
        val emby = server.kind != SourceKind.OPENSUBSONIC
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            if (!reachable) throw ConnectException("refused")
            val request = chain.request()
            if (emby) embyAnswer(request, has) else subsonicAnswer(request, has)
        }.build()
        if (!emby) return SubsonicApi(http) { s }
        val key = s.navidromeUrl.trimEnd('/') + "|" + s.navidromeUser
        return EmbyApi(http, { s }, recall = { EmbyApi.Login(key, "u1", "token") }, jellyfin = server.kind == SourceKind.JELLYFIN)
    }

    private fun subsonicAnswer(request: Request, has: Set<String>): Response {
        val id = request.url.queryParameter("id")
        val inside = when (request.url.pathSegments.last().removeSuffix(".view")) {
            "getAlbum" -> if (has.isEmpty() || id != "al") null else """"album":{"id":"al","name":"A","song":[${has.joinToString { """{"id":"$it","title":"T"}""" }}]}"""
            "getSong" -> if (id in has) """"song":{"id":"$id","title":"T"}""" else null
            else -> """"type":"navidrome""""
        }
        val status = if (inside == null) """"status":"failed","error":{"code":70,"message":"not found"}""" else """"status":"ok",$inside"""
        return answer(request, 200, """{"subsonic-response":{"version":"1.16.1",$status}}""")
    }

    private fun embyAnswer(request: Request, has: Set<String>): Response {
        val path = request.url.encodedPath
        val id = path.substringAfterLast('/')
        return when {
            path.endsWith("/System/Info/Public") -> answer(request, 200, """{"ServerName":"S","Version":"10.10.0","ProductName":"Jellyfin Server"}""")
            // The hello before asking logs in, so a wrong address or login is noticed there.
            path.endsWith("/AuthenticateByName") -> answer(request, 200, """{"AccessToken":"token","User":{"Id":"u1"}}""")
            request.url.queryParameter("ParentId") != null ->
                answer(request, 200, """{"Items":[${has.joinToString { """{"Id":"$it","Name":"T","Type":"Audio"}""" }}],"TotalRecordCount":${has.size}}""")
            id in has || id == "al" && has.isNotEmpty() -> answer(request, 200, """{"Id":"$id","Name":"T","Type":"Audio"}""")
            else -> answer(request, 404, "Not found", "text/plain")
        }
    }

    private object NoAlarm : DownloadAlarm {
        override fun set(network: NetworkType, minutes: Long) = Unit
        override fun cancel() = Unit
    }

    private val song = "s1"
    private val shared = "s2"
    private val own = "s3"

    /** The login in use's downloads: [own], and [song] and [shared], which came with login 1. */
    private fun downloads(server: TestServer): Downloads {
        File(context.filesDir, "downloads.json").delete()
        val settings = server.settings.copy(downloadWifiOnly = false)
        val http = OkHttpClient.Builder().addInterceptor { answer(it.request(), 200, "sound", "audio/flac") }.build()
        val downloads = Downloads(context, server.source(), LibraryRepository(context), http, { settings }, scope, NoAlarm)
        val songs = listOf(song, shared).map { Song(id = it, title = it, albumId = "al") }
        fun until(songs: Int) = runBlocking {
            withTimeout(10_000) { while (downloads.list.value.done.size < songs) delay(5) }
            downloads.runShared("test")  // waits for the round to end, so the next album starts one of its own
        }
        downloads.choose(OfflineItem(OfflineKind.ALBUM, "al", "Theirs"), songs)
        until(songs = 2)
        downloads.choose(OfflineItem(OfflineKind.ALBUM, "mine", "Mine"), listOf(Song(id = own, title = own, albumId = "mine")))
        until(songs = 3)
        runBlocking { downloads.noteOthers(mapOf(song to 1, shared to 1)) }
        return downloads
    }

    private fun Downloads.here() = list.value.done.map { it.song.id }.toSet()

    @Test fun aRemovedLoginsSongsGoButNotOnesTheOwnLoginHasOnEveryServer() = EveryServer.all.forEach { server ->
        val downloads = downloads(server)
        // Nothing about [own] is asked, or it would go here: this login's server doesn't list it.
        runBlocking { downloads.clearRemoved(listOf(0), mapOf(null to login(server, setOf(shared)))) }
        assertEquals(server.name, setOf(shared, own), downloads.here())
        assertNull(server.name, downloads.fileFor(song))
        assertNotNull(server.name, downloads.fileFor(shared))
        assertEquals(server.name, emptyMap<String, Int>(), downloads.list.value.others)
    }

    @Test fun anAlbumTheOwnLoginDoesntHaveGoesOnEveryServer() = EveryServer.all.forEach { server ->
        val downloads = downloads(server)
        runBlocking { downloads.clearRemoved(listOf(0), mapOf(null to login(server, emptySet()))) }
        assertEquals(server.name, setOf(own), downloads.here())
        assertEquals(server.name, listOf("ALBUM:mine"), downloads.list.value.items.map { it.key })
    }

    @Test fun aSongWhoseAlbumIsGoneIsAskedForItselfOnEveryServer() = EveryServer.all.forEach { server ->
        val moved = listOf(song, shared).map { Song(id = it, title = it, albumId = "old album") }
        val has = runBlocking { OthersDownloads.has(login(server, setOf(shared)), moved) }
        assertEquals(server.name, setOf(shared), has)
    }

    @Test fun aSongAnotherShownLoginHasStays() {
        val server = EveryServer.all.first()
        val downloads = downloads(server)
        runBlocking { downloads.clearRemoved(listOf(0, 2), mapOf(null to login(server, emptySet()), 2 to login(server, setOf(song)))) }
        assertEquals(setOf(song, own), downloads.here())
        assertEquals(mapOf(song to 2), downloads.list.value.others)
    }

    @Test fun nothingGoesWhileTheServerCantBeAskedOnEveryServer() = EveryServer.all.forEach { server ->
        val downloads = downloads(server)
        runBlocking { downloads.clearRemoved(listOf(0), mapOf(null to login(server, emptySet(), reachable = false))) }
        assertEquals(server.name, setOf(song, shared, own), downloads.here())
        // Asked again later, it can.
        runBlocking { downloads.clearRemoved(listOf(0), mapOf(null to login(server, emptySet()))) }
        assertEquals(server.name, setOf(own), downloads.here())
    }

    @Test fun aLoginThatIsOnlyHiddenKeepsItsSongs() {
        val server = EveryServer.all.first()
        val downloads = downloads(server)
        runBlocking { downloads.clearRemoved(listOf(0, 1), mapOf(null to login(server, emptySet()))) }
        assertEquals(setOf(song, shared, own), downloads.here())
    }
}
