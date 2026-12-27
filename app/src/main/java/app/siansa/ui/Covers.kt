package app.siansa.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.Image
import coil3.compose.asPainter
import coil3.memory.MemoryCache
import coil3.SingletonImageLoader
import app.siansa.data.cover
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Context
import app.siansa.AppGraph
import app.siansa.data.LocalPlaylists
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.delay

/**
 * Pixel size for big covers and photos. Navidrome resizes and compresses them (at its cover quality
 * setting), so there's no need to download multi-megabyte originals. The exception is an animated WebP,
 * which Navidrome always sends whole; CoverStore keeps that once and answers with a still of it.
 */
const val LARGE_COVER = 1000

/** What Navidrome is asked for: small sizes all share one, since each size of an animated cover costs it a conversion. */
fun coverServerPx(size: Int?): Int? = size?.let { if (it <= SMALL_COVER) SMALL_COVER else it }

/**
 * The size a cover is decoded at on the phone. List rows (48–56 dp) need about 192 px, not the 300 px
 * file: a quarter of the memory per cover, so several hundred stay in memory and scrolling back is instant.
 */
fun coverDecodePx(size: Int?): Int? = when {
    size == null -> null
    size <= 150 -> 192
    size <= SMALL_COVER -> SMALL_COVER
    else -> size
}

internal fun coverMemoryKey(id: String, size: Int?) = "cover:${app.siansa.covers.CoverVersions.cacheId(id)}:${coverServerPx(size) ?: "full"}@${coverDecodePx(size) ?: "full"}"

/**
 * The memory keys of the same cover at the other sizes the app shows it, biggest first: what can stand
 * in while the size asked for loads. Opening now playing from a list finds the list's small cover
 * (or the mini player's) there, so the big cover never starts as an empty grey square.
 */
internal fun coverFallbackKeys(id: String, size: Int?): List<String> {
    val own = coverMemoryKey(id, size)
    return listOf(null, LARGE_COVER, SMALL_COVER, 150).map { coverMemoryKey(id, it) }.distinct().filter { it != own }
}

/** How long a cover shows before its colours are read ahead ([CoverToneStore.warm]). */
private const val WARM_AFTER_MS = 600L

/** How often a cover on screen looks whether it's showing a stand-in that's due to be asked for again. */
private const val STAND_IN_POLL_MS = 2_000L

/** The request [Cover] makes, so covers can be loaded ahead of time into the same cache entries. */
fun coverRequest(context: android.content.Context, graph: app.siansa.AppGraph, id: String, size: Int?): ImageRequest {
    val px = coverServerPx(size)
    // The server's stand-in, shown a while ago: asked for again now (StandIns).
    app.siansa.covers.CoverCache.askAgain(SingletonImageLoader.get(context), id)
    val builder = ImageRequest.Builder(context).memoryCacheKey(coverMemoryKey(id, size))
    // A phone playlist's own picture, already on the phone.
    if (id.startsWith(LocalPlaylists.FILE_COVER)) builder.data(java.io.File(id.removePrefix(LocalPlaylists.FILE_COVER)))
    else builder.data(graph.source.coverUrl(id, px)).diskCacheKey(app.siansa.covers.CoverCache.diskKey(id, px))
    // A fixed size lets the load start straight away instead of waiting for the layout.
    coverDecodePx(size)?.let { builder.size(it) }
    return builder.build()
}

/**
 * Album art from the server, shown as the server sends it: a picture it has is kept on the phone; its stand-in for a
 * picture it doesn't have right now is shown but never kept, and asked for again the next time it's needed
 * (`StandIns`). size = null would ask for the original file; screens use [LARGE_COVER] instead.
 * The cache key leaves out the per-session login token, so covers are reused from disk across app starts.
 * Always a still picture (the first frame of an animated cover); [BigCover] shows animations.
 *
 * A cover already in memory is drawn in the same frame, with no placeholder: Coil on its own only looks
 * at its memory cache after the first layout, so even cached covers flashed the placeholder for a frame.
 */
@Composable
fun Cover(
    coverId: String?,
    size: Int?,
    modifier: Modifier = Modifier,
    // A cover's corner follows the look's (the Design lab's Corners), wherever a cover is drawn.
    shape: Shape = glassPieceShape,
    // A colour filter over the cover; null draws it as it is, or as its row on Home says ([pictureFilter]).
    colorFilter: androidx.compose.ui.graphics.ColorFilter? = null,
) {
    @Suppress("NAME_SHADOWING")
    val colorFilter = pictureFilter(colorFilter)
    val graph = LocalGraph.current
    // An artist's picture as looked up this run (ArtistPhotos), wherever it shows: their page, Fans also like, Home,
    // lists. The id a list holds may be from before Navidrome found the photo, and stand for its placeholder star; the
    // new one shows as soon as it's known, without the page being opened again.
    val freshArtists by graph.artistPhotos.covers.collectAsStateWithLifecycle()
    @Suppress("NAME_SHADOWING")
    val coverId = coverId?.let { app.siansa.covers.CoverVersions.current(app.siansa.data.freshArtistCover(it, freshArtists)) }
    val context = LocalContext.current
    val loader = SingletonImageLoader.get(context)
    // A stand-in showing here is asked for again when its time comes (StandIns: soon the first times), without the
    // cover having to leave the screen and come back (a song's row kept the blue disc).
    var again by remember(coverId) { androidx.compose.runtime.mutableIntStateOf(0) }
    // Cleared by hand (hold an album's cover): fetched fresh here at once, wherever it shows.
    val clearedAll by app.siansa.covers.CoverCache.cleared.collectAsStateWithLifecycle()
    val cleared = coverId?.let { clearedAll[app.siansa.covers.CoverVersions.cacheId(it)] } ?: 0
    LaunchedEffect(coverId) {
        val id = coverId ?: return@LaunchedEffect
        val cacheId = app.siansa.covers.CoverVersions.cacheId(id)
        while (true) {
            val due = app.siansa.covers.StandIns.dueIn(cacheId)
            if (due == null) { kotlinx.coroutines.delay(STAND_IN_POLL_MS); continue }
            kotlinx.coroutines.delay(due + 50)
            if (app.siansa.covers.StandIns.askAgain(cacheId)) {
                app.siansa.covers.CoverCache.forgetInMemory(loader, cacheId)
                again++
            }
        }
    }
    val cached = remember(coverId, size, again, cleared) {
        coverId?.let {
            // The server's stand-in, shown a while ago, is dropped here, so the cover is asked for again.
            app.siansa.covers.CoverCache.askAgain(loader, it)
            loader.memoryCache?.get(MemoryCache.Key(coverMemoryKey(it, size)))?.image
        }
    }
    // Not in memory at this size: show the same cover at another size that is, until this one is ready.
    val standIn = remember(coverId, size, cached) {
        if (cached != null || coverId == null) null
        else coverFallbackKeys(coverId, size).firstNotNullOfOrNull { loader.memoryCache?.get(MemoryCache.Key(it))?.image }
    }
    val request = remember(coverId, size, again, cleared) { coverId?.let { coverRequest(context, graph, it, size) } }
    // Its colours, worked out in the background while it shows (CoverToneStore): the page it opens has them in its
    // first frame. A cover only scrolled past isn't read.
    LaunchedEffect(coverId) {
        kotlinx.coroutines.delay(WARM_AFTER_MS)
        CoverToneStore.warm(context, graph, coverId)
    }
    Box(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when {
            cached != null -> Image(
                painter = remember(cached) { cached.asPainter(context) },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize(),
            )
            request != null -> {
                if (standIn != null) {
                    Image(
                        painter = remember(standIn) { standIn.asPainter(context) },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Draws over the stand-in once loaded (and nothing until then).
                AskedAgain(request, loader, colorFilter, Modifier.fillMaxSize())
            }
            else -> Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * [request]'s picture, asked for again while it's on screen when it couldn't be had: after 5 s, 30 s, then every two
 * minutes ([app.siansa.covers.StandIns.waitMs]), as a stand-in is. A picture that failed once (its server was busy or
 * away, a mix's cover not there yet) stayed an empty box until the page was left or refreshed.
 */
@Composable
internal fun AskedAgain(request: ImageRequest, loader: coil3.ImageLoader, colorFilter: androidx.compose.ui.graphics.ColorFilter?, modifier: Modifier = Modifier) {
    var failed by remember(request) { androidx.compose.runtime.mutableIntStateOf(0) }
    var asked by remember(request) { androidx.compose.runtime.mutableIntStateOf(0) }
    if (failed > asked) LaunchedEffect(request, failed) {
        delay(app.siansa.covers.StandIns.waitMs(failed))
        asked = failed
    }
    // A new picture each time: the same request in the same one isn't asked for twice.
    androidx.compose.runtime.key(request, asked) {
        AsyncImage(
            model = request,
            contentDescription = null,
            imageLoader = loader,
            onError = { failed = asked + 1 },
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = modifier,
        )
    }
}

/**
 * Loads the covers just beyond what's on screen into memory while a list scrolls, so they're ready
 * (drawn in the same frame) when they come into view, as Glide-based apps do.
 */
@Composable
fun PrefetchCovers(firstVisible: Int, visibleCount: Int, covers: List<String?>, size: Int, ahead: Int = 24) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    LaunchedEffect(firstVisible / 4, covers.size) {
        val loader = SingletonImageLoader.get(context)
        val from = (firstVisible + visibleCount).coerceAtLeast(0)
        val to = (from + ahead).coerceAtMost(covers.size)
        val behind = (firstVisible - 8).coerceAtLeast(0) until firstVisible.coerceAtMost(covers.size)
        (from until to).plus(behind).mapNotNull { covers.getOrNull(it) }.distinct().forEach { id ->
            if (loader.memoryCache?.get(MemoryCache.Key(coverMemoryKey(id, size))) == null) {
                loader.enqueue(coverRequest(context.applicationContext, graph, id, size))
            }
        }
    }
}
