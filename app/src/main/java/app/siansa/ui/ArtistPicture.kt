package app.siansa.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.siansa.covers.CoverVersions
import app.siansa.covers.StandIns
import app.siansa.log.AppLog
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.network.HttpException
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** What fills the top of an artist's page. */
internal sealed interface ArtistPicture {
    /** Their photo. */
    data object Photo : ArtistPicture
    /** No photo: the cover [id] of a release of theirs, blurred until it's only its colours. */
    data class Release(val id: String) : ArtistPicture
    /** Nor a cover: the theme's own colour. */
    data object None : ArtistPicture
}

/** What is known of a cover: a picture of its own, only the server's stand-in for one (or nothing), or not known yet. */
internal enum class CoverIs { REAL, MISSING, UNKNOWN }

/**
 * The first of [photo] and [releases] (cover ids, best first) that is a real picture; null while one before it isn't
 * known yet, so nothing is shown that is taken away again. No [photo] while the server is still being asked for one
 * ([photoFinal] false) isn't known yet either: it may turn out to have one. Null [releases] haven't been read yet.
 */
internal fun pickArtistPicture(photo: String?, releases: List<String>?, photoFinal: Boolean = true, look: (String) -> CoverIs): ArtistPicture? {
    if (photo == null && !photoFinal) return null
    if (photo != null) when (look(photo)) {
        CoverIs.REAL -> return ArtistPicture.Photo
        CoverIs.UNKNOWN -> return null
        CoverIs.MISSING -> Unit
    }
    if (releases == null) return null
    for (id in releases) when (look(id)) {
        CoverIs.REAL -> return ArtistPicture.Release(id)
        CoverIs.UNKNOWN -> return null
        CoverIs.MISSING -> Unit
    }
    return ArtistPicture.None
}

/**
 * Asks for [photo], then for the [releases]' covers, with [load], until one is a picture of its own, and gives what to
 * show ([pickArtistPicture]). The photo is worth a second try after a [pause] (null: none), and it doesn't wait for the
 * releases: they're only waited for when it isn't a picture of its own.
 */
internal suspend fun findArtistPicture(
    photo: String?, releases: suspend () -> List<String>, photoFinal: Boolean, pause: (suspend () -> Unit)?, load: suspend (String) -> ImageResult,
): ArtistPicture? {
    val seen = HashMap<String, CoverIs>()
    suspend fun ask(cover: String): CoverIs {
        val answer = suspend { askedOf(load(cover)) }
        val got = (if (cover == photo && pause != null) askedTwice(pause, answer) else answer()) == Asked.CAME
        val standIn = StandIns.dueIn(CoverVersions.cacheId(cover)) != null
        if (standIn) CoverToneStore.forget(cover)
        return when {
            got && !standIn -> CoverIs.REAL
            cover == photo && !photoFinal -> CoverIs.UNKNOWN
            else -> CoverIs.MISSING
        }.also { seen[cover] = it }
    }
    val covers = if (photo != null && ask(photo) != CoverIs.MISSING) emptyList() else releases()
    for (cover in covers) if (ask(cover) != CoverIs.MISSING) break
    return pickArtistPicture(photo, covers, photoFinal) { seen[it] ?: CoverIs.UNKNOWN }
}

/** How asking for a picture went: it came, the server has none (its answer said so), or the asking itself failed. */
internal enum class Asked { CAME, NONE, FAILED }

/**
 * How [ask] went, asked once more after a [pause] when it failed on the way (no connection, the server's own error):
 * that says nothing about the picture. Failing again it's left at that, so the page shows something rather than wait on.
 */
internal suspend fun askedTwice(pause: suspend () -> Unit, ask: suspend () -> Asked): Asked {
    val first = ask()
    if (first != Asked.FAILED) return first
    pause()
    return ask()
}

/** What an answer of Coil's says: only the server's "not found" means there's no picture. */
internal fun askedOf(result: ImageResult): Asked = when (result) {
    is SuccessResult -> Asked.CAME
    is ErrorResult -> if ((result.throwable as? HttpException)?.response?.code in NOT_FOUND) Asked.NONE else Asked.FAILED
}

private val NOT_FOUND = setOf(404, 410)

/** How long an artist's page waits before it asks for the photo a second time. */
private const val ASK_AGAIN_MS = 1_500L

/** How many of an artist's releases are looked at for a cover when there's no photo. */
internal const val RELEASES_TRIED = 3

/**
 * What to show at the top of artist [id]'s page, settled once per visit so the page keeps its picture and colours while
 * it's open; null until then. Once it's known who they are ([ready]): [photo] is their picture's id, and [releases] their
 * releases' covers, newest first (null while those are read). [photoFinal]: the server has been asked for the photo, so a
 * stand-in now means there is none.
 */
@Composable
internal fun rememberArtistPicture(id: String, ready: Boolean, photo: String?, releases: List<String>?, photoFinal: Boolean): ArtistPicture? {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val loader = SingletonImageLoader.get(context)
    // At any size: the page shows a small one from a list until it has its own ([Cover]).
    fun inMemory(cover: String): CoverIs = when {
        StandIns.dueIn(CoverVersions.cacheId(cover)) != null -> if (cover == photo && !photoFinal) CoverIs.UNKNOWN else CoverIs.MISSING
        (coverFallbackKeys(cover, LARGE_COVER) + coverMemoryKey(cover, LARGE_COVER)).any { loader.memoryCache?.get(MemoryCache.Key(it)) != null } -> CoverIs.REAL
        else -> CoverIs.UNKNOWN
    }
    var settled by remember(id) { mutableStateOf<ArtistPicture?>(null) }
    // A picture in memory is there in the same frame as the artist's name. Only asked for, it came a frame or two later,
    // and the page flashed grey without it each time it was opened.
    val picture = settled ?: if (ready) pickArtistPicture(photo, releases, photoFinal, ::inMemory) else null
    SideEffect { if (settled == null) settled = picture }
    val covers by rememberUpdatedState(releases)
    LaunchedEffect(id, ready, photo, photoFinal) {
        if (!ready || settled != null || (photo == null && !photoFinal)) return@LaunchedEffect
        // Without a connection only what's on the phone counts, so there's no waiting for a second try.
        val pause = if (graph.connection.state.value.offline) null else suspend { delay(ASK_AGAIN_MS) }
        // The same request the page then shows it with, so it's drawn from memory.
        val found = findArtistPicture(photo, { snapshotFlow { covers }.filterNotNull().first() }, photoFinal, pause) {
            loader.execute(coverRequest(context, graph, it, LARGE_COVER))
        }
        if (found != null && found != ArtistPicture.Photo) {
            AppLog.d("Artist", "No photo of artist $id: ${if (found is ArtistPicture.Release) "cover ${found.id}, blurred" else "the theme's colour"}")
        }
        settled = found
    }
    return picture
}

/** [picture] drawn as the page's top; nothing while it isn't known, and for none: the page's colour is there behind it. */
@Composable
internal fun ArtistTop(picture: ArtistPicture?, photo: String, modifier: Modifier) {
    when (picture) {
        // Navidrome's artist image through its cover endpoint (ND_ARTISTARTPRIORITY), cached and downloaded like every
        // cover (issue #206).
        ArtistPicture.Photo -> Cover(photo, LARGE_COVER, modifier.testTag("artistPhoto"), RectangleShape)
        // Before Android 12 there's no blur, so the cover's colour alone (docs/glass/rules.md).
        is ArtistPicture.Release -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Box(modifier.clipToBounds().background(MaterialTheme.colorScheme.surface).testTag("artistReleaseBlurred")) {
                Cover(
                    picture.id, LARGE_COVER,
                    // Larger than its room, so the blur's soft edge is outside it.
                    Modifier.fillMaxSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }.blur(48.dp),
                    RectangleShape,
                )
            }
        }
        ArtistPicture.None, null -> Unit
    }
}
