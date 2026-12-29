package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.AppGraph
import app.siansa.data.LATEST_MIX
import app.siansa.data.LocalPlaylists
import app.siansa.data.Song
import app.siansa.mix.PinnedPage
import app.siansa.offline.OfflineShelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What's on the phone while only downloaded music shows, for a page to narrow what it has to ([app.siansa.offline.keep]); null while all of it shows. */
@Composable
internal fun rememberOnlyShelf(): OfflineShelf? {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val shelf by graph.downloads.shelf.collectAsStateWithLifecycle()
    return shelf.takeIf { settings.downloadedOnly }
}

/**
 * All of a page's songs, where it shows [songs], cut to the downloaded ones while only those show: what its Download
 * goes by. [read] gets them from the library, again when [changes] does (a heart given to a song that isn't downloaded
 * changes nothing in [songs]); [songs] until then, and when it has none.
 */
@Composable
internal fun rememberWholeSongs(songs: List<Song>, changes: Any? = null, read: suspend AppGraph.() -> List<Song>): List<Song> {
    val graph = LocalGraph.current
    val only = rememberOnlyShelf() != null
    val whole by produceState(songs, songs, only, changes) {
        value = if (!only) songs else withContext(Dispatchers.IO) { graph.library.whole { graph.read() } }.ifEmpty { songs }
    }
    return if (only) whole.ifEmpty { songs } else songs
}

/** [rememberOnlyShelf], where a page isn't being drawn. */
internal fun AppGraph.onlyShelf(): OfflineShelf? = if (settings.current.downloadedOnly) downloads.shelf.value else null

/**
 * Which of [routes], the pages shortcuts open, have something downloaded to play; all of them while everything shows.
 * A radio by mood, or like a playlist, is made by a server from everything there is: none while only downloads show.
 * Answered from the phone alone: Home, Your Library and the car wait for it, with or without a connection.
 */
internal suspend fun AppGraph.routesOnPhone(routes: Collection<String>): Set<String> {
    val only = library.onlyDownloaded() ?: return routes.toSet()
    val songs = only.shelf.songs
    suspend fun has(route: String): Boolean {
        val id = PinnedPage.idOf(route)
        return when {
            route.startsWith(LATEST_MIX) -> latestMixSongIds(this, id).any { it in songs }
            // By its tags, or by what Siansa Beats heard in it since the app started: it isn't asked here.
            route.startsWith(GENRE_ROUTE) -> PinnedPage.idOf(route.removePrefix("radio/")).let { genre ->
                library.songsOfGenre(genre, 1).isNotEmpty() || beatsGenres.weightsOf(genre).keys.any { it in songs }
            }
            else -> when (PinnedPage.of(route)) {
                PinnedPage.LIKED -> library.likedSongs().isNotEmpty()
                PinnedPage.FAVOURITE_ALBUMS -> favouriteAlbums.ids.value.any { it in only.albumIds }
                PinnedPage.FAVOURITE_ARTISTS -> favouriteArtists.ids.value.any { it in only.shelf.artists }
                PinnedPage.ALBUM -> id in only.albumIds
                PinnedPage.ARTIST -> id in only.shelf.artists
                PinnedPage.PLAYLIST -> if (LocalPlaylists.isLocal(id)) localPlaylists.get(id)?.songs.orEmpty().any { it.id in songs } else id in only.shelf.playlists
                PinnedPage.MIX -> mixes.get(id)?.songs.orEmpty().any { it.id in songs }
                PinnedPage.BOOK -> bookDownloads.isDownloaded(id)
                PinnedPage.RADIO, null -> false
            }
        }
    }
    return routes.filterTo(HashSet()) { has(it) }
}

private const val GENRE_ROUTE = "radio/genre/"
