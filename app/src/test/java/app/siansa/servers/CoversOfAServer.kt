package app.siansa.servers

import android.content.Context
import android.graphics.Bitmap
import app.siansa.covers.CoverAddress
import app.siansa.covers.CoverCache
import app.siansa.covers.KeepRealCovers
import app.siansa.net.SourceKind
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.ImageResult
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Path.Companion.toOkioPath
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * The covers of one kind of [server], loaded as the app loads them (Coil with [KeepRealCovers]), kept in [folder]. A
 * cover it doesn't have is answered as that server does: Navidrome sends its stand-in picture, marked "don't keep";
 * Emby and Jellyfin say 404.
 */
@OptIn(ExperimentalCoilApi::class)
class CoversOfAServer(private val context: Context, private val server: TestServer, folder: File) {
    /** The covers the server has. */
    val has = mutableSetOf<String>()

    /** How many more times each cover's request ends in the server's own error (502). */
    val fails = mutableMapOf<String, Int>()

    /** Every cover asked for, in order. */
    val asked = mutableListOf<String>()

    private val picture = ByteArrayOutputStream().also { Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    private val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        val id = checkNotNull(CoverAddress.of(chain.request().url.toString())) { "not a cover's address" }.id
        synchronized(asked) { asked += id }
        val answer = Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
        fun picture() = answer.code(200).message("OK").body(picture.toResponseBody("image/png".toMediaType()))
        val left = fails[id] ?: 0
        when {
            left > 0 -> { fails[id] = left - 1; answer.code(502).message("Bad Gateway").body("".toResponseBody()) }
            id in has -> picture().header("ETag", "\"$id\"")
            server.kind == SourceKind.OPENSUBSONIC -> picture().header("Cache-Control", "no-store")
            else -> answer.code(404).message("Not Found").body("".toResponseBody())
        }.build()
    }).build()

    private val source = server.source()

    val loader: ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { http }, cacheStrategy = { KeepRealCovers() })) }
        .memoryCache(null)
        .diskCache { DiskCache.Builder().directory(folder.toOkioPath()).maxSizeBytes(10L shl 20).build() }
        .build()

    /** Loads cover [id], from what's kept or from the server. */
    suspend fun load(id: String): ImageResult =
        loader.execute(ImageRequest.Builder(context).data(source.coverUrl(id, SIZE)).diskCacheKey(CoverCache.diskKey(id, SIZE)).build())

    private companion object {
        const val SIZE = 300
    }
}
