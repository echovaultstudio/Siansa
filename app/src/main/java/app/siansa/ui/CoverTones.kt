package app.siansa.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import app.siansa.AppGraph
import app.siansa.data.LocalPlaylists
import app.siansa.log.AppLog
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * What a cover's colours are worked out from: its own colour ([DynamicAccent.pick]) and its average. One reading per
 * cover gives both a page's header colour ([main]) and its Play button's ([DynamicAccent.of]), so they always agree
 * (an artist page's Play in the blue of the photo's eyes under a grey header). [others]: up to two more colours the
 * cover has a lot of, unlike [main] and each other ([coverOthers]), for now playing's background.
 */
data class CoverTones(val seed: Color?, val average: Color, val others: List<Color> = emptyList()) {
    /**
     * The colour a page's header is painted in: the cover's own colour, or for a cover in black, white and grey its
     * average grey. [Color.Unspecified] for a cover that couldn't be read.
     */
    val main: Color
        get() = when {
            seed == null -> Color.Unspecified
            else -> seed
        }

    companion object {
        /** A cover that couldn't be read: no colours of its own. Never kept, so another visit tries again. */
        val UNREADABLE = CoverTones(null, Color.Unspecified)

        /** One line of the kept file: `id`, seed, average, then each of [others], as ARGB with tabs between. */
        fun line(id: String, t: CoverTones): String? {
            val seed = t.seed ?: return null
            return (listOf(id, seed.toArgb(), t.average.toArgb()) + t.others.take(OTHERS).map { it.toArgb() }).joinToString("\t")
        }

        fun parse(line: String): Pair<String, CoverTones>? {
            val parts = line.split('\t')
            if (parts.size !in 3..3 + OTHERS) return null
            val colours = parts.drop(1).map { it.toIntOrNull() ?: return null }
            return parts[0] to CoverTones(Color(colours[0]), Color(colours[1]), colours.drop(2).map { Color(it) })
        }

        /** How many more colours are kept beside the main one. */
        const val OTHERS = 2
    }
}

/**
 * Every cover's [CoverTones], kept on the phone:
 * a page opened again, in this run or another, has its colours in its first frame, so nothing on it changes colour while
 * it's open. Covers are read ahead too: as they show in lists ([warm], from [Cover]) and by Download all covers, so a
 * page opened for the first time usually has them as well.
 *
 * The file is replaced, not mixed, when the way colours are picked changes ([VERSION]).
 */
object CoverToneStore {
    /** Raised whenever [CoverPaint.read] or [CoverTones.main] change: the colours kept before are read again. */
    const val VERSION = 6

    private val tones = ConcurrentHashMap<String, CoverTones>()
    private val reading = ConcurrentHashMap.newKeySet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // One cover at a time: reading ahead never competes with what's on screen.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val ahead = Dispatchers.IO.limitedParallelism(1)
    @Volatile private var file: File? = null
    @Volatile private var dirty = false

    private fun key(coverId: String) = app.siansa.covers.CoverVersions.cacheId(coverId)

    fun get(coverId: String): CoverTones? = tones[key(coverId)]

    /** Lets go of every cover's colours, so one test's don't show in the next. */
    @androidx.annotation.VisibleForTesting
    internal fun clear() = tones.clear()

    /** Drops what's kept for a cover that turned out to be the server's stand-in. */
    fun forget(coverId: String) {
        if (tones.remove(key(coverId)) != null) saveSoon()
    }

    fun has(coverId: String?): Boolean = coverId != null && tones.containsKey(key(coverId))

    /** Reads the kept colours (once, at start). */
    fun load(context: Context) {
        val f = File(context.filesDir, "cover-tones-v$VERSION.tsv")
        file = f
        context.filesDir.listFiles { it.name.startsWith("cover-tones-v") && it.name != f.name }?.forEach { it.delete() }
        if (!f.exists()) return
        runCatching {
            var n = 0
            f.forEachLine { line -> CoverTones.parse(line)?.let { (id, t) -> tones.putIfAbsent(id, t); n++ } }
            AppLog.d("Colours", "Colours of $n covers kept on the phone")
        }.onFailure { AppLog.w("Colours", "Kept cover colours not readable: ${it.message}") }
    }

    fun put(coverId: String, t: CoverTones) {
        if (t.seed == null) return
        // The server's stand-in for a picture it doesn't have (an artist's star) has no colours worth keeping.
        if (app.siansa.covers.StandIns.dueIn(key(coverId)) != null) {
            forget(coverId)
            return
        }
        if (tones.put(key(coverId), t) != t) saveSoon()
    }

    /** Keeps the colours as they are now on the phone, a moment later: a list scrolled past is one write, not one a cover. */
    private fun saveSoon() {
        if (dirty) return
        dirty = true
        scope.launch {
            delay(saveAfterMs)
            save()
        }
    }

    private fun save() {
        val f = file ?: return
        dirty = false
        runCatching {
            val tmp = File(f.parentFile, f.name + ".new")
            tmp.bufferedWriter().use { out -> tones.forEach { (id, t) -> CoverTones.line(id, t)?.let { out.write(it); out.newLine() } } }
            tmp.renameTo(f)
        }.onFailure { AppLog.w("Colours", "Couldn't keep cover colours: ${it.message}") }
    }

    /** Works [coverId]'s colours out in the background, when they aren't known yet: a page opened from it then has them. */
    fun warm(context: Context, graph: AppGraph, coverId: String?) {
        if (coverId == null || has(coverId) || !reading.add(key(coverId))) return
        scope.launch(ahead) {
            try {
                read(context, graph, coverId)?.let { put(coverId, it) }
            } finally {
                reading.remove(key(coverId))
            }
        }
    }

    /**
     * Reads [coverId]'s colours from its small cover (on the phone after it has shown once). A group of artists
     * Siansa Beats drew ([beatsDiscs]) is read picture by picture ([readDiscs]), as the rest is Siansa Beats' own ground.
     * Null when it can't be read.
     */
    suspend fun read(context: Context, graph: AppGraph, coverId: String): CoverTones? = withContext(Dispatchers.IO) {
        runCatching {
            val builder = ImageRequest.Builder(context)
            if (coverId.startsWith(LocalPlaylists.FILE_COVER)) builder.data(File(coverId.removePrefix(LocalPlaylists.FILE_COVER)))
            else builder.data(graph.source.coverUrl(coverId, SMALL_COVER)).diskCacheKey(app.siansa.covers.CoverCache.diskKey(coverId, SMALL_COVER))
            val request = builder
                .memoryCacheKey("cover:${key(coverId)}:palette")
                .allowHardware(false)
                .size(120)
                .build()
            val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return@runCatching null
            val bitmap = result.image.toBitmap()
            if (beatsDiscs(coverId)) readDiscs(pixelsOf(bitmap), bitmap.width, bitmap.height) else CoverPaint.read(pixelsOf(bitmap))
        }.onFailure {
            if (it is kotlinx.coroutines.CancellationException) throw it
            AppLog.w("Colours", "Couldn't read the colours of cover $coverId: ${it.message}")
        }.getOrNull()?.takeIf { it.seed != null }
    }

    private fun pixelsOf(bitmap: android.graphics.Bitmap): IntArray =
        IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }

    /** How long after a change the colours are written, so many covers are one write (the tests don't wait as long). */
    @Volatile internal var saveAfterMs = 5_000L
}

/** The two [colours] of a cover Siansa draws, as a picture's. */
internal fun tonesOf(colours: Pair<Color, Color>): CoverTones = CoverTones(colours.first, colours.first, listOf(colours.second))

/**
 * [coverId]'s [CoverTones]: at once when they're known (kept on the phone, or read ahead), else read now. Null while
 * they're being read, [CoverTones.UNREADABLE] for a cover that couldn't be read, null for no cover.
 */
@Composable
fun rememberCoverTones(coverId: String?): CoverTones? {
    var tones by remember(coverId) { mutableStateOf(coverId?.let { CoverToneStore.get(it) }) }
    // Read before: nothing to ask the app for.
    tones?.let { return it }
    val graph = LocalGraph.current
    val context = LocalContext.current
    LaunchedEffect(coverId) {
        if (coverId == null || tones != null) return@LaunchedEffect
        val read = CoverToneStore.read(context, graph, coverId)
        if (read != null) CoverToneStore.put(coverId, read)
        tones = read ?: CoverTones.UNREADABLE
    }
    return tones
}

/** Reads a cover's colours for a card; none in screenshot scenes, which have no server. */
val LocalCoverReader = androidx.compose.runtime.staticCompositionLocalOf<(suspend (String) -> CoverTones?)?> { null }

/**
 * The colour a card takes from the [picture] on it, the same as the page it opens has ([CoverTones.main]). A quiet grey
 * until the picture is read, never a colour made up from the card's name.
 */
@Composable
internal fun coverSeed(picture: String): Color =
    rememberCardTones(picture)?.main?.takeIf { it != Color.Unspecified } ?: NO_ARTIST_TINT

/** All the colours of the [picture] on a card, for its glow; null until they're read ([LocalCoverReader]). */
@Composable
internal fun rememberCardTones(picture: String): CoverTones? {
    var tones by remember(picture) { mutableStateOf(CoverToneStore.get(picture)) }
    val reader = LocalCoverReader.current
    if (reader != null && tones == null) LaunchedEffect(picture) {
        tones = reader(picture)?.also { CoverToneStore.put(picture, it) } ?: CoverTones.UNREADABLE
    }
    return tones
}

/**
 * The colours of a group of artists Siansa Beats drew, from the cover's [pixels] ([wide] by [high]): those of the big
 * picture in the middle, or where that one is black, white and grey, of the first beside it with a colour of its own.
 * Grey only when all three are. The two at the foot aren't asked: a card with the name on its picture doesn't show them.
 */
internal fun readDiscs(pixels: IntArray, wide: Int, high: Int): CoverTones {
    val read = DISC_SQUARES.asSequence().map { CoverPaint.read(it.of(pixels, wide, high)) }
    var grey: CoverTones? = null
    for (tones in read) {
        if (tones.main == Color.Unspecified) continue
        if (!CoverPaint.isGrey(tones.main)) return tones
        if (grey == null) grey = tones
    }
    return grey ?: CoverTones.UNREADABLE
}

/** A part of a cover, its edges as shares of the cover's sides. */
private class Part(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun of(pixels: IntArray, wide: Int, high: Int): IntArray {
        val (x, y) = (left * wide).toInt() to (top * high).toInt()
        val across = (right * wide).toInt() - x
        return IntArray(across * ((bottom * high).toInt() - y)) { pixels[(y + it / across) * wide + x + it % across] }
    }
}

/** What is only artist on such a cover, in the order they're asked: a square inside the disc in the middle, then in the ones at its left and right (`DISCS`, cut off by the edge). */
private val DISC_SQUARES = listOf(Part(0.3f, 0.3f, 0.7f, 0.7f), Part(0f, 0.085f, 0.225f, 0.345f), Part(0.775f, 0.085f, 1f, 0.345f))
