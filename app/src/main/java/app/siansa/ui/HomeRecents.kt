package app.siansa.ui

import androidx.compose.foundation.layout.size
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.normalizeKey
import app.siansa.log.AppLog
import app.siansa.mix.ArtistRadioPicks
import app.siansa.mix.mixArtistRadios
import kotlinx.coroutines.launch

internal suspend fun recentlyPlayedAlbums(graph: AppGraph, limit: Int = 15): List<Album> {
    if (!graph.library.isSynced) return emptyList()
    // The full list looks further back in the history than the row on Home.
    val heard = graph.library.songs(graph.history.recent(if (limit > 15) 2000 else 300).map { it.id }.distinct())
    // With "Only downloaded music" on, only songs on the phone count.
    val songs = graph.library.onlyDownloaded()?.songs(heard) ?: heard
    val heardAlbums = songs.mapNotNull { it.albumId }.distinct()
    // Only albums the source filter shows (beta #17): not a hidden library's or a hidden user's.
    val shown = graph.library.shownAlbums(heardAlbums)
    val albumIds = heardAlbums.filter { shown == null || it in shown }.take(limit)
    return albumIds.mapNotNull { graph.library.album(it) }.distinctBy { it.id }
}

internal suspend fun recentlyPlayedArtists(graph: AppGraph, limit: Int = 10): List<Artist> {
    if (!graph.library.isSynced) return emptyList()
    // The last few hundred plays first; when they're all a few artists (a long mix), further back (issue #377).
    for (plays in listOf(300, 2000)) {
        val played = graph.library.songs(graph.history.recent(plays).map { it.id }.distinct())
        // Only songs on albums the source filter shows (beta #17).
        val shown = graph.library.shownAlbums(played.mapNotNull { it.albumId })
        val heard = played.filter { s -> shown == null || s.albumId == null || s.albumId in shown }
        val songs = graph.library.onlyDownloaded()?.songs(heard) ?: heard
        val artists = songs.distinctBy { it.artistId ?: it.artist }.take(limit).mapNotNull { s ->
            s.artistId?.let { graph.library.artist(it) } ?: graph.library.artistByName(s.artist)
        }.distinctBy { it.id }
        if (artists.size >= limit || plays == 2000) return artists
    }
    return emptyList()
}

/**
 * Home's artist radios (issue #377): always [count] when the library has that many artists, mixing artists you
 * played lately with artists like them (the Siansa plugin's "Fans also like"), then the ones you play most.
 */
internal suspend fun artistRadioArtists(graph: AppGraph, count: Int = ArtistRadioPicks.HOME): List<Artist> {
    if (!graph.library.isSynced) return emptyList()
    val recent = recentlyPlayedArtists(graph, count)
    val similar = recent.take(ArtistRadioPicks.SIMILAR_FROM).map { artist ->
        runCatching { graph.similar.artists(artist.name) }.getOrDefault(emptyList()).mapNotNull { s ->
            val id = s.id ?: return@mapNotNull null
            graph.library.artist(id) ?: Artist(id, s.name, coverArt = s.coverArt)
        }
    }
    val library = graph.library.artists()
    val byKey = library.associateBy { normalizeKey(it.name) }
    val mostPlayed = graph.history.lately().groupingBy { normalizeKey(it.artist) }.eachCount()
        .entries.sortedByDescending { it.value }.mapNotNull { byKey[it.key] }
    // Artists like yours may have nothing downloaded: only those who have, while only that shows.
    val only = graph.library.onlyDownloaded()
    val picked = mixArtistRadios(recent, similar.map { list -> only?.artists(list) ?: list }, mostPlayed + library.shuffled(), count)
    // Their photos as the server has them now, once per run (beta report 95a30366); the tiles pick them up at once.
    graph.scope.launch { graph.artistPhotos.refresh(picked) }
    AppLog.d("Home", "Artist radios: ${picked.size} (${recent.size} played lately, ${similar.sumOf { it.size }} like them)")
    return picked
}
