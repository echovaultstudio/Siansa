package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.AppGraph
import app.siansa.data.Genre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The genres to browse (Search, Home's "Your genres" and its page of all): the genres Siansa Beats hears in the
 * songs, as last saved on the phone, or the songs' tags when there are none (no Siansa Beats, or it hasn't heard enough yet):
 * Siansa works fully without Siansa Beats. Genres only in hidden libraries are left out. At most [limit].
 */
suspend fun AppGraph.browseGenres(limit: Int): List<Genre> {
    if (!library.isSynced) return emptyList()
    // Only downloaded music: its own genres, as its songs' tags have them (Siansa Beats counts all your music).
    if (settings.current.downloadedOnly) return library.genres(limit)
    val heard = withContext(Dispatchers.IO) { beatsGenres.saved(shownLibraries()) }
    return heard?.take(limit) ?: library.genres(limit)
}

/**
 * [AppGraph.browseGenres] for a page, at once (the saved list, never waiting on Siansa Beats), then Siansa Beats'
 * newest list when the saved one is old and it answers within a few seconds. null while the first is read.
 */
@Composable
fun rememberBrowseGenres(limit: Int): State<List<Genre>?> {
    val graph = LocalGraph.current
    val version by graph.library.version.collectAsStateWithLifecycle()
    // Starts with the genres it showed last while the app has been running: back on Home they're there at once.
    val name = "genres-$limit"
    return produceState<List<Genre>?>(initialValue = graph.homeStore.seen(name), version, limit) {
        value = graph.browseGenres(limit).also { graph.homeStore.see(name, it) }
        if (graph.library.isSynced && !graph.settings.current.downloadedOnly && graph.beatsGenres.stale()) graph.beatsGenres.refresh(graph.shownLibraries())?.let { value = it.take(limit).also { g -> graph.homeStore.see(name, g) } }
    }
}

/**
 * The libraries whose songs are on the phone: those chosen to sync in Home's filter (empty: every library), so a genre
 * only in hidden libraries isn't offered ([app.siansa.mix.BeatsGenres.inLibraries]).
 */
fun AppGraph.shownLibraries(): Set<String> = settings.current.syncFolders
