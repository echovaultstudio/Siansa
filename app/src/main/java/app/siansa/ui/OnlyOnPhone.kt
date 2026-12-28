package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.AppGraph
import app.siansa.data.LATEST_MIX
import app.siansa.data.LocalPlaylists
import app.siansa.mix.PinnedPage
import app.siansa.mix.favouriteAlbums
import app.siansa.mix.favouriteArtists
import app.siansa.offline.OfflineShelf

/** What's on the phone while only downloaded music shows, for a page to narrow what it has to ([app.siansa.offline.keep]); null while all of it shows. */
@Composable
internal fun rememberOnlyShelf(): OfflineShelf? {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val shelf by graph.downloads.shelf.collectAsStateWithLifecycle()
    return shelf.takeIf { settings.downloadedOnly }
}

/** [rememberOnlyShelf], where a page isn't being drawn. */
internal fun AppGraph.onlyShelf(): OfflineShelf? = if (settings.current.downloadedOnly) downloads.shelf.value else null

/**
 * Which of [routes], the pages shortcuts open, have something downloaded to play; all of them while everything shows.
 * A radio by mood, or like a playlist, is made by a server from everything there is: none while only downloads show.
 */
internal suspend fun AppGraph.routesOnPhone(routes: Collection<String>): Set<String> {
    val only = library.onlyDownloaded() ?: return routes.toSet()
    val songs = only.shelf.songs
    suspend fun has(route: String): Boolean {
        val id = PinnedPage.idOf(route)
        return when {
            route.startsWith(LATEST_MIX) ->
                beatsMixes.state.value?.shelves.orEmpty().flatMap { it.mixes }.any { "beats-${it.id}" == id && it.songIds.any(songs::contains) } ||
                    mixes.all().filter { it.selectorId == id }.maxByOrNull { it.createdAt }?.songs.orEmpty().any { it.id in songs }
            route.startsWith(GENRE_ROUTE) -> genreRadio.songsOf(PinnedPage.idOf(route.removePrefix("radio/"))).any { it.id in songs }
            else -> when (PinnedPage.of(route)) {
                PinnedPage.LIKED -> library.likedSongs().isNotEmpty()
                PinnedPage.FAVOURITE_ALBUMS -> favouriteAlbums(this).isNotEmpty()
                PinnedPage.FAVOURITE_ARTISTS -> favouriteArtists(this).isNotEmpty()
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
