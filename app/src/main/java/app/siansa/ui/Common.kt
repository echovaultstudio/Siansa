package app.siansa.ui

import app.siansa.net.soundReady
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.Image
import coil3.compose.asPainter
import coil3.memory.MemoryCache
import coil3.SingletonImageLoader
import app.siansa.data.cover
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.ui.draw.alpha
import android.os.VibratorManager
import android.os.Vibrator
import android.os.VibrationEffect
import android.content.Context
import android.os.Build
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBox
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.data.LocalPlaylists
import app.siansa.data.Song
import app.siansa.log.AppLog
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("AppGraph not provided") }
val LocalNav = staticCompositionLocalOf<NavController> { error("NavController not provided") }
val LocalSnack = staticCompositionLocalOf<SnackbarHostState> { error("Snackbar not provided") }

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Err(val message: String) : Load<Nothing>
}

fun <T> Load<T>.valueOrNull(): T? = if (this is Load.Ok<T>) value else null

/** Runs [block] when [key] changes and exposes loading / result / error. */
// Lint can't see the assignment through the generic result; it's on the last line of the producer.
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun <T> loadState(key: Any?, block: suspend () -> T): State<Load<T>> =
    produceState<Load<T>>(Load.Loading, key) {
        val result: Load<T> = try {
            Load.Ok(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Loading failed: ${e.message}")
            Load.Err(e.message ?: e.javaClass.simpleName)
        }
        this.value = result
    }

/**
 * Like [loadState], for one of Home's rows ([name]): it starts with what the row showed last ([app.siansa.data.HomeStore]),
 * from memory at once or from the phone a moment later, and what [block] fetches takes its place when it's there. The
 * row is never empty in between (the owner, 30 Nov), and a fetch that fails leaves what it showed. A list fetched for
 * the same [key] less than [freshMs] ago isn't fetched again.
 */
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun <T> keptLoadState(
    store: app.siansa.data.HomeStore,
    name: String,
    key: Any?,
    serializer: kotlinx.serialization.KSerializer<T>,
    freshMs: Long = 0,
    block: suspend () -> T,
): State<Load<T>> {
    val first: Load<T> = store.held<T>(name)?.let { Load.Ok(it.value) } ?: Load.Loading
    return produceState(first, key) {
        val wanted = key.toString()
        val held = store.read(name, serializer)
        if (held != null && value !is Load.Ok) value = Load.Ok(held.value)
        if (store.fresh(held, wanted, freshMs)) return@produceState
        try {
            val fetched = block()
            store.keep(name, wanted, fetched, serializer)
            value = Load.Ok(fetched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Loading $name failed: ${e.message}" + if (held != null) " (showing what it had)" else "")
            if (held == null) value = Load.Err(e.message ?: e.javaClass.simpleName)
        }
    }
}

/**
 * A part of Home ([name]) that's worked out a moment after it's drawn: it starts with what it showed last while the app
 * has been running ([app.siansa.data.HomeStore.seen]) and [initial] the first time, so coming back to Home draws it at
 * once, and what [producer] makes takes its place.
 */
@Composable
fun <T : Any> seenState(name: String, initial: T, vararg keys: Any?, producer: suspend () -> T): State<T> {
    val store = LocalGraph.current.homeStore
    return produceState(store.seen<T>(name) ?: initial, *keys) { value = producer().also { store.see(name, it) } }
}

/** [loadState] for a part of Home ([name]), starting with what it showed last while the app has been running ([seenState]). */
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun <T : Any> seenLoadState(name: String, key: Any?, block: suspend () -> T): State<Load<T>> {
    val store = LocalGraph.current.homeStore
    val seen: T? = store.seen(name)
    val first: Load<T> = if (seen != null) Load.Ok(seen) else Load.Loading
    return produceState(first, key) {
        try {
            value = Load.Ok(block().also { store.see(name, it) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Loading $name failed: ${e.message}")
            // What it can't show any more (a card whose service is down) says so, as before.
            value = Load.Err(e.message ?: e.javaClass.simpleName)
        }
    }
}

/**
 * Like [loadState], but back to [Load.Loading] as soon as [key] changes, so a page shows the spinner while
 * the new choice loads instead of the old result, which looks like the app hanging (issue #189, time machine).
 */
@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
fun <T> loadStateFresh(key: Any?, block: suspend () -> T): State<Load<T>> =
    produceState<Load<T>>(Load.Loading, key) {
        this.value = Load.Loading
        val result: Load<T> = try {
            Load.Ok(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Ui", "Loading failed: ${e.message}")
            Load.Err(e.message ?: e.javaClass.simpleName)
        }
        this.value = result
    }

@Composable
fun <T> LoadBox(load: Load<T>, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    when (load) {
        is Load.Loading -> Box(modifier.fillMaxWidth().padding(Space.Large), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is Load.Err -> ErrorText(load.message, modifier)
        // [modifier] (a page's padding) applies once it has loaded too: search's show-all pages started under the
        // title bar (issue #488). Pages pass their Scaffold padding here once, not again inside. Without a modifier
        // the content stays in its parent, so it can still align itself there (the lyrics' "No lyrics").
        is Load.Ok -> if (modifier == Modifier) content(load.value) else Box(modifier) { content(load.value) }
    }
}

@Composable
fun ErrorText(message: String, modifier: Modifier = Modifier) {
    Text(
        message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.padding(Space.Page),
    )
}

/** Player position, polled twice a second while visible. */
@Composable
fun rememberPosition(): State<Long> {
    val graph = LocalGraph.current
    return produceState(0L) {
        while (true) {
            value = graph.player.positionMs()
            delay(500)
        }
    }
}

/**
 * Starts playback of a list that takes a moment to build (a radio), with a short note while it loads
 * and a readable message if it fails. [PlayLauncher.progressive] starts at once with a quick list
 * and adds the rest to the queue when it arrives.
 */
class PlayLauncher(
    private val graph: AppGraph,
    private val snack: SnackbarHostState,
    private val scope: CoroutineScope,
) {
    // Songs added after the start keep coming even if you leave the screen, so this part runs app-wide.
    private val appScope: CoroutineScope get() = graph.scope
    fun notify(message: String) {
        scope.launch { snack.showSnackbar(message) }
    }

    operator fun invoke(label: String, build: suspend () -> List<Song>) {
        scope.launch {
            val note = launch { snack.showSnackbar("Starting $label…") }
            try {
                val songs = build()
                note.cancel()
                graph.player.play(songs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                note.cancel()
                AppLog.w("Radio", "$label failed: ${e.message}")
                snack.showSnackbar(e.message ?: "Couldn't start $label")
            }
        }
    }

    fun progressive(label: String, first: suspend () -> List<Song>, more: suspend (List<Song>) -> List<Song>) =
        progressivePicks(label, first) { app.siansa.mix.RadioSongs(more(it)) }

    /** As [progressive], with the songs AudioMuse picked among the later ones marked in the queue. */
    fun progressivePicks(label: String, first: suspend () -> List<Song>, more: suspend (List<Song>) -> app.siansa.mix.RadioSongs) {
        scope.launch {
            val started = System.currentTimeMillis()
            val firstSongs = try {
                first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snack.showSnackbar(e.message ?: "Couldn't start $label")
                return@launch
            }
            if (firstSongs.isNotEmpty()) graph.player.play(firstSongs)
            // The list this radio started; if another starts or playback is stopped meanwhile, its later songs are dropped.
            val generation = graph.player.queueGeneration
            AppLog.i("Radio", "$label started with ${firstSongs.size} songs in ${System.currentTimeMillis() - started}ms")
            appScope.launch {
                val batch = runCatching { more(firstSongs) }
                    .onFailure { AppLog.w("Radio", "$label: more songs failed: ${it.message}") }
                    .getOrDefault(app.siansa.mix.RadioSongs(emptyList()))
                val rest = batch.songs
                AppLog.i("Radio", "$label added ${rest.size} more after ${System.currentTimeMillis() - started}ms")
                withContext(Dispatchers.Main) {
                    when (radioMore(firstSongs.isEmpty(), rest.isEmpty(), generation, graph.player.queueGeneration)) {
                        RadioMore.PLAY -> graph.player.play(rest, picked = batch.picked)
                        RadioMore.ADD -> graph.player.addAll(rest, batch.picked)
                        RadioMore.DROP -> AppLog.i("Radio", "$label: ${rest.size} more songs dropped, something else plays now (or playback was stopped)")
                        RadioMore.NOTHING -> Unit
                    }
                }
            }
        }
    }
}

@Composable
fun rememberPlayLauncher(): PlayLauncher {
    val graph = LocalGraph.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    return remember(graph, snack, scope) { PlayLauncher(graph, snack, scope) }
}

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
 * (`StandIns`, the owner, 11 Nov). size = null would ask for the original file; screens use [LARGE_COVER] instead.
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
    shape: Shape = RoundedCornerShape(8.dp),
    // A colour filter over the cover; null draws it as it is.
    colorFilter: androidx.compose.ui.graphics.ColorFilter? = null,
) {
    val graph = LocalGraph.current
    // An artist's picture as looked up this run (ArtistPhotos), wherever it shows: their page, Fans also like, Home,
    // lists. The id a list holds may be from before Navidrome found the photo, and stand for its placeholder star; the
    // new one shows as soon as it's known, without the page being opened again (the owner, 10 Nov).
    val freshArtists by graph.artistPhotos.covers.collectAsStateWithLifecycle()
    @Suppress("NAME_SHADOWING")
    val coverId = coverId?.let { app.siansa.covers.CoverVersions.current(app.siansa.data.freshArtistCover(it, freshArtists)) }
    val context = LocalContext.current
    val loader = SingletonImageLoader.get(context)
    // A stand-in showing here is asked for again when its time comes (StandIns: soon the first times), without the
    // cover having to leave the screen and come back (the owner, 12 Nov: a song's row kept the blue disc).
    var again by remember(coverId) { androidx.compose.runtime.mutableIntStateOf(0) }
    // Cleared by hand (hold an album's cover): fetched fresh here at once, wherever it shows (the owner, 21 Nov).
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
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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

/**
 * A screen with a top bar, optional back arrow and actions. Every page runs on behind and below the bottom bar, its
 * scrolling content ending with [endBehindBars] or [bottomBarPadding] itself (the owner, 5 Dec: Search stopped in a black
 * box above the floating bar; 10 Dec, issue #1674: Settings did too). ScreensEndBehindBarsTest checks each page does.
 */
@Composable
fun Screen(
    title: String,
    nav: NavController?,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(beatsNamed(title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (nav != null) {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                    }
                },
                actions = { actions() },
            )
        },
    ) { padding ->
        // Every page runs on to the screen's edge behind the mini player and the tabs (issue #1674): its scroll ends
        // with the bars' height ([endBehindBars], [bottomBarPadding]) so its last row scrolls clear of them. It ended
        // above them before, in a straight line with the screen's colour below it.
        Box { content(padding) }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, top: Dp = LocalSectionGap.current) {
    // A section of Home set to show no title (issue #961) keeps only the gap above it.
    if (!LocalSectionTitleShown.current) {
        Spacer(modifier.height(top + headingAir()))
        return
    }
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = Space.Page, end = Space.Page, top = top, bottom = Space.Medium).testTag("sectionTitle"),
    )
}

/**
 * Whether a section's title shows (issue #961): Home sets it per section from Arrange Home; everywhere else it's shown.
 * Without it, a section keeps the gap above where its title was.
 */
val LocalSectionTitleShown = androidx.compose.runtime.compositionLocalOf { true }

/** In place of a hidden title: the gap that was above it, to where its letters were ([bareGap]). */
@Composable
fun HiddenTitleGap() {
    Spacer(Modifier.height(bareGap()))
}

/**
 * The air above a section title's letters, inside its own line: measured from the title's type, so it grows with the
 * font size. A title's gap ([LocalSectionGap]) is to its line, and the eye measures to its letters.
 */
@Composable
fun headingAir(): Dp {
    val style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    return remember(style, density) {
        val line = measurer.measure("H", style)
        val paint = android.graphics.Paint().apply {
            textSize = with(density) { style.fontSize.toPx() }
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val letter = android.graphics.Rect().also { paint.getTextBounds("H", 0, 1, it) }
        with(density) { (line.firstBaseline + letter.top).coerceAtLeast(0f).toDp() }
    }
}

/**
 * The gap above a row with no title over it (a card like Your listening, a row with its title hidden): Home's gap and
 * the air a title has above its letters, so it looks the same as the gap above a title (the owner, 1 Dec: "the top of
 * your listening card doesn't respect the spacing").
 */
@Composable
fun bareGap(): Dp = LocalSectionGap.current + headingAir()

/** The space above a section's heading: between one section's last row and the next heading. */
val SECTION_GAP = Space.Section

/**
 * The gap above a section's title. Home sets it from Arrange Home's spacing slider (#554); everywhere else it's
 * [SECTION_GAP].
 */
val LocalSectionGap = compositionLocalOf { SECTION_GAP }

/** Home's section gap for a step of the slider (0 tight … 4 airy): the spacing scale's steps, [Space.Page] by default. */
fun homeGap(step: Int): Dp = when (step.coerceIn(0, app.siansa.data.AppSettings.HOME_GAP_MAX)) {
    0 -> Space.Small
    1 -> Space.Medium
    2 -> Space.Page
    3 -> Space.Section
    else -> Space.Large
}

/**
 * The space an [AlbumTile] keeps around itself: a small gap in grids, where it makes the gutters, and none in Home's
 * rows (#560), so an album's cover lines up with the page's edge and the row's gaps as a genre or radio tile does.
 */
val LocalTileInset = compositionLocalOf { Space.Small }

/**
 * Whether the music player's queue is [songs] (#562): the same songs, in any order (shuffled counts), leaving out the
 * ones keep playing or a radio added by itself ([auto]). How a card on Home knows its mix is the one playing.
 */
internal fun queueIsList(queue: List<app.siansa.data.Song>, auto: Set<Int>, songs: List<app.siansa.data.Song>): Boolean {
    if (songs.isEmpty() || queue.isEmpty()) return false
    val own = queue.filterIndexed { i, _ -> i !in auto }
    if (own.size != songs.size) return false
    val ids = own.mapTo(HashSet()) { it.id }
    return songs.all { it.id in ids }
}

/** A card's play button for [songs] (#562): ⏸ while they're the queue and playing; a tap then pauses or plays on. */
data class CardPlay(val loaded: Boolean, val playing: Boolean)

@Composable
fun rememberCardPlay(songs: List<app.siansa.data.Song>): CardPlay {
    val state by LocalGraph.current.player.state.collectAsStateWithLifecycle()
    val loaded = remember(state.queue, state.auto, songs) { queueIsList(state.queue, state.auto, songs) }
    return CardPlay(loaded, loaded && state.isPlaying)
}

/** What the slider's step is called. */
fun homeGapLabel(step: Int): String = HOME_GAP_LABELS[step.coerceIn(0, app.siansa.data.AppSettings.HOME_GAP_MAX)]

/** The spacing steps' names, tight to airy. */
val HOME_GAP_LABELS = listOf("Tight", "Compact", "Normal", "Roomy", "Airy")

/** Room for a song length up to "59:59", so the lengths in a list line up (issue #309). */
internal val DURATION_WIDTH = 36.dp

fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    else "%d:%02d".format(s / 60, s % 60)
}

/** A song's usual line under its title: "artist · album". */
fun artistAndAlbum(song: Song): String? =
    listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }

/**
 * A song row. Tap plays; swipe it from right to left to add it to the queue; the menu queues it, starts a
 * radio from it, opens its album or artist, or shows its details.
 */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    leading: String? = null,
    highlighted: Boolean = false,
    showCover: Boolean = true,
    // The line under the title; null shows none.
    subtitle: String? = artistAndAlbum(song),
    // Swipe from right to left adds the song to the queue (not in the queue itself).
    swipeToQueue: Boolean = true,
    // In the queue: swipe from right to left takes the song out of it (red, issue #915).
    swipeToRemove: (() -> Unit)? = null,
    // In the queue: swipe from left to right moves the song to play next (amber, issue #915).
    swipeToPlayNext: (() -> Unit)? = null,
    /** What a swiped queue row covers its strip with: now playing's queue is on a see-through surface. */
    swipeRowColour: Color = MaterialTheme.colorScheme.surface,
    // Extra items at the end of the ⋮ menu (such as removing it from a playlist); call close() when picked.
    extraMenu: @Composable (close: () -> Unit) -> Unit = {},
    // The song playing now (queue, album and playlist pages): its cover, or its number when covers are
    // hidden, shows play or pause, and a tap on it pauses or plays on (issue #345).
    nowPlaying: Boolean = false,
    // Added by keep playing or a song radio rather than chosen: a small mark beside it (issue #337).
    autoAdded: Boolean = false,
    // The subtitle in the accent colour, for a note about the song rather than its artist (issue #367).
    subtitleAccent: Boolean = false,
) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val sheet = LocalPlayerSheet.current
    val openArtist = rememberArtistOpener(beforeOpen = { sheet.close() })
    val launch = rememberPlayLauncher()
    var menu by remember { mutableStateOf(false) }
    var pickPlaylist by remember { mutableStateOf(false) }
    var rate by remember { mutableStateOf(false) }
    // Offline, songs that aren't downloaded are dimmed: they can't play until the connection is back.
    val connection by graph.connection.state.collectAsStateWithLifecycle()
    val unavailable = connection.offline && !graph.downloads.isDownloaded(song.id)
    val row: @Composable (Modifier) -> Unit = { rowBackground ->
        Row(
            Modifier
                .fillMaxWidth()
                .then(rowBackground)
                .alpha(if (unavailable) 0.38f else 1f)
                .clickable(onClick = onClick)
                .padding(start = Space.Page, end = Space.Tight, top = Space.Small, bottom = Space.Small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                if (nowPlaying && !showCover) {
                    // No cover on this page: the number's place holds the play/pause toggle instead (issue #345).
                    Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
                        NowPlayingToggle(Modifier.size(28.dp), RoundedCornerShape(14.dp), overCover = false)
                    }
                } else {
                    Text(
                        leading,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(32.dp),
                    )
                }
            }
            if (showCover) {
                Box(Modifier.size(48.dp)) {
                    Cover(song.cover, 150, Modifier.size(48.dp), RoundedCornerShape(6.dp))
                    if (nowPlaying) NowPlayingToggle(Modifier.size(48.dp), RoundedCornerShape(6.dp), overCover = true)
                }
                Spacer(Modifier.width(Space.Medium))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (subtitleAccent) Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (autoAdded) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    "Added automatically",
                    Modifier.padding(start = Space.Small).size(16.dp).testTag("autoAdded"),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            DownloadedMark(song.id)
            if (song.durationSec > 0) {
                // A gap after a long title, and the same width for every length so they line up (issue #309).
                Text(
                    formatDuration(song.durationSec.toLong()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.padding(start = Space.Small).widthIn(min = DURATION_WIDTH).testTag("songLength"),
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Play next") }, onClick = {
                        menu = false
                        graph.player.playNext(song)
                    })
                    DropdownMenuItem(text = { Text("Add to queue") }, onClick = {
                        menu = false
                        graph.player.addToQueue(song)
                    })
                    val liked = graph.favorites.isLiked(song)
                    DropdownMenuItem(text = { Text(if (liked) "Remove from liked songs" else "Add to liked songs") }, onClick = {
                        menu = false
                        graph.favorites.toggle(song)
                    })
                    DropdownMenuItem(text = { Text("Add to playlist") }, onClick = {
                        menu = false
                        pickPlaylist = true
                    })
                    // Star ratings (issue #1043): when they're on, on a server that keeps them.
                    if (ratingShown(graph.settings.current.stars.on, graph.ratings.kept, song.id)) {
                        DropdownMenuItem(text = { Text("Rate…") }, onClick = {
                            menu = false
                            rate = true
                        })
                    }
                    DropdownMenuItem(text = { Text("Start a mix") }, onClick = {
                        menu = false
                        if (graph.connection.current.offline) launch.notify("You're offline: a mix needs the server")
                        else RadioChooser.ask(song)
                    })
                    if (graph.settings.current.soundReady) {
                        DropdownMenuItem(text = { Text("Song path…") }, onClick = {
                            menu = false
                            sheet.close()
                            nav.openSongPath(song.id)
                        })
                    }
                    DropdownMenuItem(text = { Text("Similar songs") }, onClick = {
                        menu = false
                        sheet.close()
                        nav.openSimilarSongs(song.id)
                    })
                    if (graph.settings.current.soundReady && song.albumId != null) {
                        DropdownMenuItem(text = { Text("Similar albums") }, onClick = {
                            menu = false
                            sheet.close()
                            nav.openSimilarAlbums(song.id)
                        })
                    }
                    song.albumId?.let { albumId ->
                        DropdownMenuItem(text = { Text("Go to album") }, onClick = {
                            menu = false
                            sheet.close()
                            nav.navigate("album/$albumId")
                        })
                    }
                    if (song.artistId != null || song.artists.isNotEmpty()) {
                        DropdownMenuItem(text = { Text("Go to artist") }, onClick = {
                            menu = false
                            openArtist(song)
                        })
                    }
                    DropdownMenuItem(text = { Text("Show details") }, onClick = {
                        menu = false
                        sheet.close()
                        nav.openSongDetails(song.id)
                    })
                    SongDownloadMenuItem(song) { menu = false }
                    extraMenu { menu = false }
                }
            }
        }
    }
    if (swipeToRemove != null || swipeToPlayNext != null) {
        QueueSwipes(rowColour = swipeRowColour, onRemove = swipeToRemove, onPlayNext = swipeToPlayNext, content = row)
    } else {
        SwipeToQueue(song, enabled = swipeToQueue, onQueued = { launch.notify("Added to the queue") }, content = row)
    }
    if (pickPlaylist) {
        AddToPlaylistDialog(listOf(song)) { message ->
            pickPlaylist = false
            message?.let { launch.notify(it) }
        }
    }
    if (rate) RateDialog(song, notify = { launch.notify(it) }) { rate = false }
}

/** "Rate…" from a song's menu in a list (issue #1043): the song's name and its five stars. */
@Composable
internal fun RateDialog(song: Song, notify: (String) -> Unit, onDismiss: () -> Unit) {
    val graph = LocalGraph.current
    val rated by graph.ratings.stars.collectAsStateWithLifecycle()
    val stars = rated[song.id] ?: 0
    // The server's own rating, in case it was changed elsewhere.
    LaunchedEffect(song.id) { graph.ratings.refresh(song.id) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(song.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.fillMaxWidth().testTag("rateDialog"), horizontalAlignment = Alignment.CenterHorizontally) {
                StarRow(stars, big = true, tag = "dialogStars", dim = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)) { graph.ratings.rate(song.id, it, notify) }
                Text(app.siansa.data.StarRatings.words(stars), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Space.Small))
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** What the play/pause toggle on the song playing now says to a screen reader: what a tap will do (issue #345). */
internal fun playPauseLabel(isPlaying: Boolean): String = if (isPlaying) "Pause" else "Play"

/**
 * The play/pause toggle on the song playing now in a list (issue #345): pause while it plays, play while it's
 * paused. Over a cover it dims the cover so the symbol reads on any artwork; in place of a track number it's
 * the plain symbol in the theme's colour.
 */
@Composable
private fun NowPlayingToggle(modifier: Modifier, shape: Shape, overCover: Boolean) {
    val graph = LocalGraph.current
    val state by graph.player.state.collectAsStateWithLifecycle()
    val playing = state.isPlaying
    Box(
        modifier
            .clip(shape)
            .background(if (overCover) Color.Black.copy(alpha = 0.45f) else Color.Transparent)
            .clickable(onClickLabel = playPauseLabel(playing)) {
                AppLog.d("Ui", "Now playing row: ${if (playing) "pause" else "play"}")
                graph.player.togglePlay()
            }
            .testTag("nowPlayingToggle"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            playPauseLabel(playing),
            tint = if (overCover) Color.White else MaterialTheme.colorScheme.primary,
        )
    }
}

/** A square cover with a title and subtitle under it, as in a streaming app's shelves. */
@Composable
fun AlbumTile(
    name: String,
    subtitle: String,
    coverArt: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    round: Boolean = false,
    // Held: an artist's radio opens the artist (the owner, 26 Nov).
    onLongClick: (() -> Unit)? = null,
) {
    @Suppress("NAME_SHADOWING")
    val subtitle = if (LocalCardLines.current) subtitle else ""
    // An artist's name and line sit centred under its round photo, whole on two lines (the owner, 26 Nov: "perfectly
    // centred and readable"); an album's stay at the left, one line each.
    val align = if (round) androidx.compose.ui.text.style.TextAlign.Center else null
    val lines = if (round) 2 else 1
    val tap = if (onLongClick == null) Modifier.clickable(onClick = onClick)
        else Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Open the artist")
    // The name sits a step under the cover, and the subtitle straight under the name, as one block (issue #338):
    // an even gap between all three left the artist floating away from the album name.
    Column(modifier.then(tap).padding(LocalTileInset.current), horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
        // Through LocalCoverDraw (the app's covers, a sample in the screenshot test).
        LocalCoverDraw.current(
            coverArt,
            300,
            Modifier.fillMaxWidth().aspectRatio(1f).testTag("albumTileCover"),
            if (round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(8.dp),
            null,
        )
        Spacer(Modifier.height(Space.Small))
        // As tall as the row's tallest words (the owner, 29 Nov): a long name swiped in doesn't push the page down.
        Column(Modifier.fillMaxWidth().heightIn(min = LocalTileWordsMin.current).testTag("albumTileWords")) {
            Text(name, style = albumTileWords(round).name, maxLines = lines,
                overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.fillMaxWidth().testTag("albumTileName"))
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = albumTileWords(round).line,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = align,
                    modifier = Modifier.fillMaxWidth().testTag("albumTileLine"),
                )
            }
        }
    }
}

/** How an [AlbumTile] sets its name and line: two lines each under a round photo, one each under a cover. */
@Composable
fun albumTileWords(round: Boolean): TileWordsLook = TileWordsLook(
    MaterialTheme.typography.bodyMedium.copy(fontWeight = if (round) FontWeight.SemiBold else FontWeight.Medium), if (round) 2 else 1,
    MaterialTheme.typography.bodySmall, if (round) 2 else 1,
)

/** Two colours picked from a name, so generated tiles keep the same look every day. */
fun tileColors(seed: String): Pair<Color, Color> {
    val palette = listOf(
        0xFF2E8B9A to 0xFF143A52, 0xFFE8572A to 0xFF7A1530, 0xFF4B5FD6 to 0xFF1C1F55,
        0xFFF2B33D to 0xFFD9542B, 0xFFD6338A to 0xFF4A1470, 0xFF5D6B8A to 0xFF1E2433,
        0xFF3A9A5B to 0xFF0F3B2A, 0xFF8E44AD to 0xFF2C0F3D, 0xFFC2416B to 0xFF4D0F2A,
        0xFF00897B to 0xFF0B2E3A,
    )
    val (a, b) = palette[abs(seed.hashCode()) % palette.size]
    return Color(a) to Color(b)
}

/**
 * A generated tile in the style of "Made for you" and radio tiles: a colour gradient with a bold
 * title, an optional cover peeking in the corner, and a label underneath.
 */
@Composable
fun GradientTile(
    title: String,
    colors: Pair<Color, Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    caption: String? = null,
    coverArt: String? = null,
    size: Dp = 160.dp,
    busy: Boolean = false,
    // Its songs, for a row coloured By mood (the owner, 1 Dec); none for a radio or a genre.
    songIds: List<String> = emptyList(),
) {
    @Suppress("NAME_SHADOWING")
    val caption = caption.takeIf { LocalCardLines.current }
    // In the look chosen for Home's cards (the owner, 13 Nov): its own colours, softened, plain, or its cover's.
    val paint = cardPaint(colors, coverArt, "tile-$title", songIds = songIds)
    Column(modifier.width(size).clickable(onClick = onClick)) {
        Box(
            Modifier
                .size(size)
                .testTag("gradientTileArt")
                .clip(RoundedCornerShape(Corner.Piece))
                .cardFill(paint, RoundedCornerShape(Corner.Piece)),
        ) {
            if (coverArt != null) {
                Cover(
                    coverArt,
                    300,
                    Modifier.size(size * 0.45f).align(Alignment.BottomEnd).padding(Space.Small),
                    RoundedCornerShape(6.dp),
                )
            }
            // Whole words only (issue #697): "Melancholy" shrinks a little rather than breaking.
            WholeWordsText(
                title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = paint.text,
                maxLines = 3,
                modifier = Modifier.align(Alignment.TopStart).padding(Space.Medium).testTag("gradientTileTitle"),
            )
            if (busy) {
                CircularProgressIndicator(
                    Modifier.size(22.dp).align(Alignment.BottomStart).padding(2.dp),  // spacing: exact (the badge's inset)
                    color = paint.text,
                    strokeWidth = 2.dp,
                )
            }
        }
        // The same step under the tile whichever line comes first (issue #338: Made for you shows only the count).
        if (subtitle != null || caption != null) Spacer(Modifier.height(Space.Small))
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (caption != null) {
            Text(
                caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A quick access tile's height and corners: Home's menu takes them too, so it lies on the tiles (the owner, 12 Nov). */
val QUICK_TILE_HEIGHT = 56.dp
val QUICK_TILE_CORNER = Corner.Piece

/** A compact "quick access" tile: small cover on the left, name on the right. */
@Composable
fun QuickTile(
    title: String,
    coverArt: String?,
    colors: Pair<Color, Color>?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    // The tile's height (the owner, 20 Nov): [QUICK_TILE_SMALL] three a row, [QUICK_TILE_BIG] with [subtitle] under the name.
    tall: Dp = QUICK_TILE_HEIGHT,
    subtitle: String? = null,
    // A mix's songs and their covers, for its row's Colours (By mood) and Pictures.
    songIds: List<String> = emptyList(),
    covers: List<String?> = emptyList(),
) {
    // Plain, unless its row has a colour of its own (#1261), in the colours its row's Colours say.
    val chosen = shortcutColours(title, songIds)
    val paint = LocalShortcutLook.current?.let { look -> shortcutPaint(colors ?: tileColors(title), chosen, coverArt, title, look) }
    // With no cover, its square is in its row's colours too, the other way round so it stands off the tile.
    val square = chosen?.let { it.second to it.first } ?: colors
    val style = LocalPictureStyle.current
    val small = tall < QUICK_TILE_HEIGHT
    val big = tall > QUICK_TILE_HEIGHT
    Row(
        modifier
            .height(tall)
            .clip(RoundedCornerShape(QUICK_TILE_CORNER))
            .then(if (paint != null) Modifier.cardFill(paint, RoundedCornerShape(QUICK_TILE_CORNER)) else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (coverArt != null && style != app.siansa.data.PictureStyle.AUTO) {
            // Its picture in the row's Pictures (the owner, 23 Nov: every setting for every card), without its name:
            // the tile says that beside it.
            CardPicture(covers, coverArt, colors ?: tileColors(title), title, Modifier.size(tall),
                RoundedCornerShape(topStart = QUICK_TILE_CORNER, bottomStart = QUICK_TILE_CORNER), if (big) 300 else 150, names = false, style = style, songIds = songIds)
        } else if (coverArt != null) {
            Cover(coverArt, if (big) 300 else 150, Modifier.size(tall), RoundedCornerShape(topStart = QUICK_TILE_CORNER, bottomStart = QUICK_TILE_CORNER))
        } else {
            Box(
                Modifier.size(tall).background(
                    Brush.linearGradient(listOf(square?.first ?: Color.Gray, square?.second ?: Color.DarkGray))
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) Icon(icon, null, tint = if (chosen != null && wordsDarkOn(square!!)) Color(0xFF14181C) else Color.White, modifier = Modifier.size(if (small) 20.dp else if (big) 32.dp else 26.dp))
            }
        }
        Column(Modifier.padding(horizontal = if (small) Space.Small else Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            if (small || big) {
                // Every tile's name the same size (the owner, 20 Nov): a word too long for a narrow tile is hyphenated
                // where it may be, and a name too long for two lines ends with "…".
                Text(
                    title,
                    style = (if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall).copy(
                        fontWeight = if (big) FontWeight.Bold else FontWeight.SemiBold,
                        hyphens = androidx.compose.ui.text.style.Hyphens.Auto,
                        lineBreak = androidx.compose.ui.text.style.LineBreak.Paragraph,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = paint?.text ?: androidx.compose.ui.graphics.Color.Unspecified,
                )
            } else {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = paint?.text ?: androidx.compose.ui.graphics.Color.Unspecified,
                )
            }
            if (big && !subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = paint?.faint ?: MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Shortcut tiles three a row (the owner, 20 Nov): the space of four holds six. */
val QUICK_TILE_SMALL = 44.dp
/** Big shortcut tiles, two a row with what each is under its name (the owner, 20 Nov). */
val QUICK_TILE_BIG = 76.dp

/**
 * A shortcut as a pill (the owner, 20 Nov): a round picture (its cover, else its colours and icon) and its name, as
 * wide as the name; the pills flow on to as many lines as they need.
 */
@Composable
fun ShortcutChip(
    title: String, coverArt: String?, colors: Pair<Color, Color>?, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
    songIds: List<String> = emptyList(),
) {
    val chosen = shortcutColours(title, songIds)
    val paint = LocalShortcutLook.current?.let { look -> shortcutPaint(colors ?: tileColors(title), chosen, coverArt, title, look) }
    val square = chosen?.let { it.second to it.first } ?: colors
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier
            .height(QUICK_CHIP_HEIGHT)
            .clip(shape)
            .then(if (paint != null) Modifier.cardFill(paint, shape) else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
            .clickable(onClick = onClick)
            .padding(start = Space.Tight, end = Space.Medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        if (coverArt != null) {
            Cover(coverArt, 100, Modifier.size(QUICK_CHIP_PICTURE), androidx.compose.foundation.shape.CircleShape)
        } else {
            Box(
                Modifier.size(QUICK_CHIP_PICTURE).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Brush.linearGradient(listOf(square?.first ?: Color.Gray, square?.second ?: Color.DarkGray))),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) Icon(icon, null, tint = if (chosen != null && wordsDarkOn(square!!)) Color(0xFF14181C) else Color.White, modifier = Modifier.size(16.dp))
            }
        }
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = paint?.text ?: androidx.compose.ui.graphics.Color.Unspecified)
    }
}

/** A shortcut pill's height and its picture: a touch target, the picture inside it with room round it. */
val QUICK_CHIP_HEIGHT = 44.dp
val QUICK_CHIP_PICTURE = 32.dp

/**
 * A horizontal shelf of tiles under a section title. With [onOpenAll], a shelf with more than a handful of
 * items gets a tappable title that opens the full list (no arrow, issue #268).
 */
@Composable
fun <T> Shelf(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    onOpenAll: (() -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return
    Column {
        if (!LocalSectionTitleShown.current) {
            HiddenTitleGap()
        } else if (onOpenAll != null && homeRowOpensFullList(items.size)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "Show all", onClick = onOpenAll)
                    .padding(start = Space.Page, end = Space.Page, top = LocalSectionGap.current, bottom = Space.Medium),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // No arrow beside the title (issue #268); tapping the title still opens the full list.
            }
        } else {
            SectionTitle(title)
        }
        // Every row the same (#560): tiles start at the page's edge, a medium gap apart, with nothing added around them.
        CompositionLocalProvider(LocalTileInset provides 0.dp) {
            LazyRow(contentPadding = PaddingValues(horizontal = Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium),
                modifier = Modifier.keepTallest(items.size, LocalCardLines.current).testTag("shelfRow")) {
                items(items, key = key) { content(it) }
            }
        }
    }
}

/**
 * Swipe to queue: drag a song row from right to left past a third of its width and let go, and
 * the song is added to the queue (after the songs queued before it). The row slides back; an amber strip
 * with the queue icon shows behind it while dragging. [content] gets a background for the row, solid
 * only while it's dragged so the row looks as usual otherwise.
 */
@Composable
fun SwipeToQueue(song: Song, enabled: Boolean, onQueued: () -> Unit, content: @Composable (Modifier) -> Unit) {
    if (!enabled) {
        content(Modifier)
        return
    }
    val graph = LocalGraph.current
    val current by rememberUpdatedState(song)
    val queued by rememberUpdatedState(onQueued)
    SongSwipe(
        endToStart = SwipeAction(
            label = "Add to queue",
            icon = Icons.AutoMirrored.Rounded.QueueMusic,
            colour = Accent,
            onColour = OnAccent,
            done = QueueHaptics.Kind.ADDED,
            motion = SwipeMotion.ADDED,
            onDone = {
                AppLog.i("Queue", "Swiped ${current.id} into the queue")
                graph.player.addToQueue(current)
                queued()
            },
        ),
        content = content,
    )
}

/**
 * The swipes inside the queue (issue #915): from right to left, the way a song is swiped into the queue, takes it out,
 * behind a red strip whose bin gives a little shake once it's done; from left to right moves it to play next, behind
 * an amber strip whose arrow nudges forward. Either may be null, leaving that way alone. [rowColour] is what the row
 * covers the strip with: now playing's surface is see-through.
 */
@Composable
fun QueueSwipes(rowColour: Color, onRemove: (() -> Unit)?, onPlayNext: (() -> Unit)?, content: @Composable (Modifier) -> Unit) {
    val remove by rememberUpdatedState(onRemove)
    val next by rememberUpdatedState(onPlayNext)
    SongSwipe(
        endToStart = if (onRemove == null) null else SwipeAction(
            label = "Remove from queue",
            icon = Icons.Rounded.Delete,
            colour = RemoveRed,
            onColour = Color.White,
            done = QueueHaptics.Kind.REMOVED,
            motion = SwipeMotion.REMOVED,
            removes = true,
            onDone = { remove?.invoke() },
        ),
        startToEnd = if (onPlayNext == null) null else SwipeAction(
            label = "Play next",
            icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
            colour = Accent,
            onColour = OnAccent,
            done = QueueHaptics.Kind.ADDED,
            motion = SwipeMotion.NEXT,
            onDone = { next?.invoke() },
        ),
        rowColour = rowColour,
        content = content,
    )
}

/** The red behind a queued song swiped away: a warning, unlike the amber of anything that plays. */
val RemoveRed = Color(0xFFE5534B)

/** How a swipe's icon moves once the swipe is done (issue #915). */
enum class SwipeMotion {
    /** Added to the queue: the icon pops up and settles. */
    ADDED,
    /** Taken out: the bin shakes. */
    REMOVED,
    /** Moved to play next: the icon nudges forward and back. */
    NEXT;

    /** The icon's scale, turn (degrees) and move (in icon widths, across and down) at [progress] 0..1 of the motion. */
    fun at(progress: Float): Triple<Float, Float, Pair<Float, Float>> {
        val p = progress.coerceIn(0f, 1f)
        val swell = kotlin.math.sin(p * Math.PI).toFloat()
        return when (this) {
            ADDED -> Triple(1f + 0.35f * swell, 0f, 0f to -0.25f * swell)
            REMOVED -> Triple(1f + 0.2f * swell, 16f * kotlin.math.sin(p * 3 * Math.PI).toFloat() * (1f - p), 0f to 0f)
            NEXT -> Triple(1f + 0.2f * swell, 0f, 0.35f * swell to 0f)
        }
    }
}

/** One way of a [SongSwipe]: its strip, its buzz and icon motion, and what it does. [removes]: the row goes with it. */
class SwipeAction(
    val label: String,
    val icon: ImageVector,
    val colour: Color,
    val onColour: Color,
    val done: QueueHaptics.Kind,
    val motion: SwipeMotion,
    val removes: Boolean = false,
    val onDone: () -> Unit,
)

/**
 * A swipe on a song row past [SWIPE_TO_QUEUE_FRACTION] of its width, from right to left ([endToStart]) or left to
 * right ([startToEnd]). A strip in the action's colour with its label and icon shows behind the row while dragging, on
 * the side the row slides away from, with a click as it appears. Let go past the line, and the row stays aside a
 * moment while the action runs with its buzz and the icon moves ([SwipeMotion]); then the row slides back, or, for an
 * action that [SwipeAction.removes] the song, the action runs once the motion is over and the row goes with the song.
 * [content] gets a background for the row, [rowColour] (the theme's surface by default), solid only while the strip
 * shows, so the strip shows only where the row has moved.
 */
@Composable
private fun SongSwipe(
    endToStart: SwipeAction? = null,
    startToEnd: SwipeAction? = null,
    rowColour: Color = MaterialTheme.colorScheme.surface,
    content: @Composable (Modifier) -> Unit,
) {
    val context = LocalContext.current
    val leftward by rememberUpdatedState(endToStart)
    val rightward by rememberUpdatedState(startToEnd)
    fun actionFor(value: SwipeToDismissBoxValue): SwipeAction? = when (value) {
        SwipeToDismissBoxValue.EndToStart -> leftward
        SwipeToDismissBoxValue.StartToEnd -> rightward
        SwipeToDismissBoxValue.Settled -> null
    }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value -> value == SwipeToDismissBoxValue.Settled || actionFor(value) != null },
        positionalThreshold = { width -> width * SWIPE_TO_QUEUE_FRACTION },
    )
    val motion = remember { androidx.compose.animation.core.Animatable(0f) }
    // Let go past the line: the action, its buzz and the icon's motion, then the row comes back (or goes, removed).
    LaunchedEffect(state.currentValue) {
        val action = actionFor(state.currentValue) ?: return@LaunchedEffect
        QueueHaptics.vibrate(context, action.done)
        if (!action.removes) action.onDone()
        motion.snapTo(0f)
        motion.animateTo(1f, androidx.compose.animation.core.tween(SWIPE_MOTION_MS))
        if (action.removes) {
            action.onDone()
            // The row goes as the queue changes, a moment later: until then it stays aside, rather than coming back
            // only to vanish.
            kotlinx.coroutines.withTimeoutOrNull(SWIPE_REMOVE_WAIT_MS) { kotlinx.coroutines.awaitCancellation() }
        }
        // Still here (not removed, or the action changed nothing): back in place.
        state.reset()
        motion.snapTo(0f)
    }
    val action = actionFor(state.dismissDirection)
    val swiping = action != null
    // A clear tap the moment the strip shows, as the swipe starts.
    LaunchedEffect(swiping) {
        if (swiping) QueueHaptics.vibrate(context, QueueHaptics.Kind.START)
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = startToEnd != null,
        enableDismissFromEndToStart = endToStart != null,
        backgroundContent = {
            val fromStart = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Row(
                Modifier.fillMaxSize().background(action?.colour ?: Color.Transparent).padding(horizontal = Space.Section).testTag("swipeStrip"),
                verticalAlignment = Alignment.CenterVertically,
                // The label and icon sit on the side the row slides away from, where the strip shows first.
                horizontalArrangement = if (fromStart) Arrangement.Start else Arrangement.End,
            ) {
                if (action != null) {
                    val icon: @Composable () -> Unit = {
                        val (scale, turn, move) = action.motion.at(motion.value)
                        Icon(
                            action.icon, null, tint = action.onColour,
                            modifier = Modifier.testTag("swipeIcon").graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                rotationZ = turn
                                translationX = move.first * size.width
                                translationY = move.second * size.height
                            },
                        )
                    }
                    if (fromStart) {
                        icon()
                        Spacer(Modifier.width(Space.Medium))
                        Text(action.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = action.onColour)
                    } else {
                        Text(action.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = action.onColour)
                        Spacer(Modifier.width(Space.Medium))
                        icon()
                    }
                }
            }
        },
    ) {
        content(if (swiping) Modifier.background(rowColour) else Modifier)
    }
}

/**
 * The vibrations of swipe to queue. They use the phone's vibration motor directly (predefined click
 * effects, or a short pulse on older phones), which is clearly stronger than a touch-feedback tick,
 * but they're skipped when touch vibration is turned off in the phone's settings.
 */
object QueueHaptics {
    enum class Kind { START, ADDED, REMOVED }

    /** What to play: a predefined effect id (Android 10+), else a pulse of [pulseMs]. */
    data class Effect(val predefined: Int?, val pulseMs: Long)

    @android.annotation.SuppressLint("InlinedApi") // the effect ids are only used on Android 10+
    fun effect(kind: Kind, sdk: Int): Effect = when (kind) {
        // As the amber strip appears: a crisp click.
        Kind.START -> if (sdk >= 29) Effect(VibrationEffect.EFFECT_CLICK, 0) else Effect(null, 25)
        // Song added or taken out of the queue: a heavier click.
        Kind.ADDED, Kind.REMOVED -> if (sdk >= 29) Effect(VibrationEffect.EFFECT_HEAVY_CLICK, 0) else Effect(null, 45)
    }

    fun vibrate(context: Context, kind: Kind) {
        val touchFeedback = runCatching {
            android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED, 1)
        }.getOrDefault(1)
        if (touchFeedback == 0) return
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        val e = effect(kind, Build.VERSION.SDK_INT)
        runCatching {
            if (Build.VERSION.SDK_INT >= 29 && e.predefined != null) {
                vibrator.vibrate(VibrationEffect.createPredefined(e.predefined))
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(e.pulseMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }.onFailure { AppLog.w("Queue", "Vibration failed: ${it.javaClass.simpleName}") }
    }
}

/** How far a song row has to be dragged (part of its width) to be added to the queue. */
const val SWIPE_TO_QUEUE_FRACTION = 0.35f

/** How long a swipe's icon moves once it's done, the row held aside meanwhile (issue #915). */
const val SWIPE_MOTION_MS = 380

/** How long a row swiped out of the queue waits aside for the queue to drop it before it comes back. */
private const val SWIPE_REMOVE_WAIT_MS = 1_500L

/**
 * Shown instead of an AI tool (mixes, mood playlists, sound search) while AudioMuse can't be used: a sad
 * face, "AI backend is currently not available :(" and why ("You're offline."). Null [problem] shows nothing.
 */
@Composable
fun AiUnavailable(problem: String?, modifier: Modifier = Modifier, onDark: Boolean = false) {
    if (problem == null) return
    val text = if (onDark) Color.White else MaterialTheme.colorScheme.onSurface
    val subtle = if (onDark) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth().padding(vertical = Space.Small), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.SentimentDissatisfied, null, tint = subtle, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(Space.Medium))
        Column {
            Text("AI backend is currently not available :(", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = text)
            Text(problem, style = MaterialTheme.typography.bodySmall, color = subtle)
        }
    }
}

/** Why the AI tools can't be used right now, or null when they can; follows the connection as it changes. */
@Composable
fun rememberAiProblem(): String? {
    val graph = LocalGraph.current
    val connection by graph.connection.state.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    return connection.aiProblem(settings)
}

/** What a radio does with the songs that arrive after it started (beta report 95a30366). */
internal enum class RadioMore { PLAY, ADD, DROP, NOTHING }

/**
 * A radio's later songs: played when it had none to start with, added when its list is still the one playing,
 * and dropped when another list started or playback was stopped meanwhile ([startedAt] vs [now] generations).
 */
internal fun radioMore(startedEmpty: Boolean, restEmpty: Boolean, startedAt: Long, now: Long): RadioMore = when {
    restEmpty -> RadioMore.NOTHING
    startedAt != now -> RadioMore.DROP
    startedEmpty -> RadioMore.PLAY
    else -> RadioMore.ADD
}

/**
 * How a list is sorted, as one control everywhere (the owner, 10 Nov: playlists had chips, Your Library the arrows):
 * the up-and-down arrows with the order's name, opening a "Sort by" menu with the chosen one ticked.
 */
@Composable
internal fun <T> SortPicker(label: String, options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Sort by") { open = true }.padding(Space.Small).testTag("sortPicker"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SwapVert, null, Modifier.size(20.dp).testTag("sortArrows"))
            Spacer(Modifier.width(Space.Small))
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                "Sort by",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Small),
            )
            options.forEach { (option, name) ->
                DropdownMenuItem(
                    text = { Text(name, color = if (option == selected) Accent else MaterialTheme.colorScheme.onSurface) },
                    trailingIcon = { if (option == selected) Icon(Icons.Rounded.Check, null, tint = Accent) },
                    onClick = { open = false; onPick(option) },
                    modifier = Modifier.testTag("sort-$option"),
                )
            }
        }
    }
}

/**
 * The round Play button in the accent colour, a pause sign while [playing]: the one way it's built (Home's hero and
 * carousel, a book's cover and the sonic fingerprint each wrote their own). [size] is the button's, [icon] the sign's.
 */
@Composable
fun RoundPlayButton(
    playing: Boolean,
    description: String,
    size: androidx.compose.ui.unit.Dp,
    icon: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    androidx.compose.material3.FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(size),
        colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = Accent, contentColor = OnAccent),
    ) {
        androidx.compose.material3.Icon(
            if (playing) androidx.compose.material.icons.Icons.Rounded.Pause else androidx.compose.material.icons.Icons.Rounded.PlayArrow,
            description,
            Modifier.size(icon),
        )
    }
}

