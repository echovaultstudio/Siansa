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
import androidx.palette.graphics.Palette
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
            DynamicAccent.chroma(seed) < DynamicAccent.GREY -> average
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
    /** Raised whenever [DynamicAccent.pick] or [CoverTones.main] change: the colours kept before are read again. */
    const val VERSION = 2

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
     * Reads [coverId]'s colours from its small cover (on the phone after it has shown once), or from the [middle] of it
     * only, a square that share of its side. [seen]: the colour seen most in it ([seenColour]) instead of the one a page
     * has. Null when it can't be read.
     */
    suspend fun read(context: Context, graph: AppGraph, coverId: String, middle: Float? = null, seen: Boolean = false): CoverTones? = withContext(Dispatchers.IO) {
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
            val whole = result.image.toBitmap()
            val bitmap = if (middle == null) whole else {
                val side = (minOf(whole.width, whole.height) * middle).toInt().coerceAtLeast(1)
                android.graphics.Bitmap.createBitmap(whole, (whole.width - side) / 2, (whole.height - side) / 2, side, side)
            }
            if (seen) return@runCatching seenColour(pixelsOf(bitmap)).let { CoverTones(it, it) }
            // Every colour, black and white too (the palette leaves them out at first): a black and white cover is
            // silver, and how much of a cover is black counts against a small bright spot (issue #994).
            val palette = Palette.from(bitmap).maximumColorCount(16).clearFilters().generate()
            val one = android.graphics.Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
            // The pixels too: a small title's true colour is in them, not in the palette's blend of it (issue #1027).
            val pixels = pixelsOf(bitmap)
            val swatches = palette.swatches.map { CoverSwatch(Color(it.rgb), it.population) }
            val tones = CoverTones(DynamicAccent.pick(swatches, pixels), Color(one))
            if (tones.seed == null) tones else tones.copy(others = coverOthers(swatches, tones.main))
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

/**
 * Up to two more colours a cover has a lot of, for now playing's background: the biggest [swatches] that are unlike
 * [main] and each other, in hue for colours and in brightness for greys. A cover of one colour gives none.
 */
internal fun coverOthers(swatches: List<CoverSwatch>, main: Color): List<Color> {
    val all = swatches.sumOf { it.population }.coerceAtLeast(1)
    val picked = mutableListOf(main)
    for (s in swatches.sortedByDescending { it.population }) {
        if (picked.size > CoverTones.OTHERS) break
        if (s.population < all * OTHER_SHARE) break
        if (picked.all { unlike(it, s.color) }) picked += s.color.copy(alpha = 1f)
    }
    return picked.drop(1)
}

/** Whether two colours read as different lights: far apart in hue, or, when either is a grey, in brightness. */
internal fun unlike(a: Color, b: Color): Boolean {
    val (ha, sa, la) = hslOf(a)
    val (hb, sb, lb) = hslOf(b)
    if (sa < GREYISH || sb < GREYISH) return kotlin.math.abs(la - lb) >= OTHER_LIGHT || (sa < GREYISH) != (sb < GREYISH) && maxOf(sa, sb) >= 0.3f
    val turn = kotlin.math.abs(ha - hb).let { minOf(it, 360f - it) }
    return turn >= OTHER_HUE || kotlin.math.abs(la - lb) >= OTHER_LIGHT * 1.5f
}

private const val OTHER_SHARE = 0.03f
private const val OTHER_HUE = 28f
private const val OTHER_LIGHT = 0.16f
private const val GREYISH = 0.12f
