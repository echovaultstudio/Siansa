package app.siansa.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import coil3.request.SuccessResult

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
 * ([photoFinal] false) isn't known yet either: it may turn out to have one.
 */
internal fun pickArtistPicture(photo: String?, releases: List<String>, photoFinal: Boolean = true, look: (String) -> CoverIs): ArtistPicture? {
    if (photo == null && !photoFinal) return null
    if (photo != null) when (look(photo)) {
        CoverIs.REAL -> return ArtistPicture.Photo
        CoverIs.UNKNOWN -> return null
        CoverIs.MISSING -> Unit
    }
    for (id in releases) when (look(id)) {
        CoverIs.REAL -> return ArtistPicture.Release(id)
        CoverIs.UNKNOWN -> return null
        CoverIs.MISSING -> Unit
    }
    return ArtistPicture.None
}

/** How many of an artist's releases are looked at for a cover when there's no photo. */
internal const val RELEASES_TRIED = 3

/**
 * What to show at the top of artist [id]'s page, settled once per visit so the page keeps its picture and colours while
 * it's open; null until then. [photo] is their picture's id, [releases] their covers', newest first. [photoFinal]: the
 * server has been asked for the photo, so a stand-in now means there is none.
 */
@Composable
internal fun rememberArtistPicture(id: String, ready: Boolean, photo: String?, releases: List<String>, photoFinal: Boolean): ArtistPicture? {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val loader = SingletonImageLoader.get(context)
    fun inMemory(cover: String): CoverIs = when {
        StandIns.dueIn(CoverVersions.cacheId(cover)) != null -> if (cover == photo && !photoFinal) CoverIs.UNKNOWN else CoverIs.MISSING
        loader.memoryCache?.get(MemoryCache.Key(coverMemoryKey(cover, LARGE_COVER))) != null -> CoverIs.REAL
        else -> CoverIs.UNKNOWN
    }
    // Known in the first frame when the pictures are in memory (coming back to the page).
    var settled by remember(id) { mutableStateOf(if (ready) pickArtistPicture(photo, releases, photoFinal, ::inMemory) else null) }
    LaunchedEffect(id, ready, photo, releases, photoFinal) {
        if (!ready || settled != null || (photo == null && !photoFinal)) return@LaunchedEffect
        val seen = HashMap<String, CoverIs>()
        for (cover in listOfNotNull(photo) + releases) {
            // The same request the page then shows it with, so it's drawn from memory.
            val got = loader.execute(coverRequest(context, graph, cover, LARGE_COVER)) is SuccessResult
            val standIn = StandIns.dueIn(CoverVersions.cacheId(cover)) != null
            seen[cover] = when {
                got && !standIn -> CoverIs.REAL
                cover == photo && !photoFinal -> CoverIs.UNKNOWN
                else -> CoverIs.MISSING
            }
            if (standIn) CoverToneStore.forget(cover)
            if (seen[cover] != CoverIs.MISSING) break
        }
        settled = pickArtistPicture(photo, releases, photoFinal) { seen[it] ?: CoverIs.UNKNOWN }?.also {
            if (it != ArtistPicture.Photo) AppLog.d("Artist", "No photo of artist $id: ${if (it is ArtistPicture.Release) "cover ${it.id}, blurred" else "the theme's colour"}")
        }
    }
    return settled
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
