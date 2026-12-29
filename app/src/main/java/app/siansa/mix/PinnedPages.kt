package app.siansa.mix

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.LATEST_MIX
import app.siansa.data.favouriteArtistList
import app.siansa.data.isFavouriteAlbum
import app.siansa.data.normalizeKey
import app.siansa.data.picture
import app.siansa.ui.latestMix
import app.siansa.ui.likedOnPhone
import app.siansa.ui.likedSongs

/** What a page pinned to Home as a card of its own is ([CardSource.PAGE]), by its address; [label] is said on the card. */
enum class PinnedPage(val label: String, val contents: CardContents = CardContents.SONGS) {
    PLAYLIST("Playlist"),
    ALBUM("Album"),
    ARTIST("Artist", CardContents.ALBUMS),
    MIX("Mix"),
    RADIO("Radio"),
    BOOK("Book", CardContents.BOOKS),
    LIKED("Your hearts"),
    FAVOURITE_ALBUMS("Your hearts", CardContents.ALBUMS),
    FAVOURITE_ARTISTS("Your hearts");

    /** A page with one cover and a Play comes as a hero; one that's a row of albums or artists comes as tiles. */
    val look: CardLook get() = if (contents == CardContents.ALBUMS || this == FAVOURITE_ARTISTS) CardLook.TILES else CardLook.BANNER

    companion object {
        const val LIKED_ROUTE = "liked"
        const val ALBUMS_ROUTE = "favourite-albums"
        const val ARTISTS_ROUTE = "favourite-artists"

        /** What [route] is, or null for a page that can't be a card. */
        fun of(route: String): PinnedPage? {
            val parts = route.substringBefore('?').split('/')
            return when {
                route == LIKED_ROUTE -> LIKED
                route == ALBUMS_ROUTE -> FAVOURITE_ALBUMS
                route == ARTISTS_ROUTE -> FAVOURITE_ARTISTS
                parts.size == 3 && parts[0] == "radio" && parts[1] in RADIOS && parts[2].isNotBlank() -> RADIO
                parts.size != 2 || parts[1].isBlank() -> null
                parts[0] == "playlist" -> PLAYLIST
                parts[0] == "album" -> ALBUM
                parts[0] == "artist" -> ARTIST
                parts[0] == "mix" || parts[0] == LATEST_MIX.removeSuffix("/") -> MIX
                parts[0] == "blend" -> RADIO
                parts[0] == "book" -> BOOK
                else -> null
            }
        }

        /** The radios [Radios.ofRoute] makes. */
        private val RADIOS = setOf("mood", "centre", "genre")

        /** The id at the end of [route], as it is in the library: a page's own address has it encoded. */
        fun idOf(route: String): String = route.substringBefore('?').substringAfter('/').let { id ->
            runCatching { java.net.URLDecoder.decode(id.replace("+", "%2B"), "UTF-8") }.getOrDefault(id)
        }
    }
}

/** What the page at [route] holds now, for its card; a radio's songs are new each time it's asked. */
internal suspend fun pageContent(graph: AppGraph, route: String): CardContent {
    val id = PinnedPage.idOf(route)
    return when (PinnedPage.of(route)) {
        PinnedPage.PLAYLIST -> songs(graph.playlistSongs(id), graph.library.playlists().firstOrNull { it.id == id }?.coverArt)
        PinnedPage.ALBUM -> graph.library.album(id).let { album -> songs(graph.albumSongs(id), album?.coverArt, album?.artist) }
        PinnedPage.ARTIST -> artistContent(graph, id)
        PinnedPage.MIX -> {
            val mix = if (route.startsWith(LATEST_MIX)) latestMix(graph, id) else graph.mixes.get(id)
            mix ?: throw MixException("This mix isn't made yet")
            CardContent(mix.songs, emptyList(), mix = mix)
        }
        PinnedPage.RADIO -> songs(graph.radios.ofRoute(route).take(PinnedCard.SIZE))
        PinnedPage.BOOK -> CardContent(emptyList(), emptyList(), books = listOf(graph.books.known(id) ?: withContext(Dispatchers.IO) { graph.bookDownloads.book(id) } ?: graph.books.book(id)))
        PinnedPage.LIKED -> songs(likedOnPhone(graph) ?: likedSongs(graph))
        PinnedPage.FAVOURITE_ALBUMS -> favouriteAlbums(graph).let { albums -> CardContent(albums.take(PLAY_ALBUMS).flatMap { graph.library.songsOf(it) }, albums) }
        PinnedPage.FAVOURITE_ARTISTS -> CardContent(emptyList(), emptyList(), artists = favouriteArtists(graph))
        null -> throw MixException("This page can't be a card")
    }
}

private fun songs(songs: List<app.siansa.data.Song>, cover: String? = null, by: String? = null) = CardContent(songs, emptyList(), cover = cover, by = by.orEmpty())

/** An artist's releases, the newest first, else the albums they're on; Play plays all their songs. */
private suspend fun artistContent(graph: AppGraph, id: String): CardContent {
    val artist = graph.library.artist(id) ?: return graph.source.artist(id).let { found ->
        CardContent(found.albums.take(PLAY_ALBUMS).flatMap { graph.albumSongs(it.id) }, found.albums, cover = found.artist.picture)
    }
    val songs = graph.library.allSongsOf(artist)
    val own = graph.library.albumsOf(artist).sortedByDescending { it.year ?: 0 }
    val albums = own.ifEmpty { albumIdsOf(songs).mapNotNull { graph.library.album(it) } }
    return CardContent(songs, albums, cover = graph.artistPhotos.covers.value[id] ?: artist.picture)
}

/**
 * The favourite albums to list: those still favourites (a heart taken off on an album page shows at once), the synced
 * copy when there is one; the phone's own while the server hasn't been reached.
 */
suspend fun favouriteAlbums(graph: AppGraph): List<Album> {
    val fresh = graph.favouriteAlbums.refresh()
    val ids = graph.favouriteAlbums.ids.value
    return fresh.filter { isFavouriteAlbum(it, ids) }.map { a -> graph.library.album(a.id) ?: a }
        .ifEmpty { ids.mapNotNull { graph.library.album(it) } }
        .distinctBy { it.id }
        .let { list -> graph.library.onlyDownloaded()?.albums(list) ?: list }
        .sortedBy { normalizeKey(it.artist) + "|" + normalizeKey(it.name) }
}

/** The favourite artists to list, as [favouriteAlbums]. */
suspend fun favouriteArtists(graph: AppGraph): List<Artist> {
    val fresh = graph.favouriteArtists.refresh()
    val ids = graph.favouriteArtists.ids.value
    val local = ids.mapNotNull { graph.library.artist(it) }.associateBy { it.id }
    return favouriteArtistList(fresh.ifEmpty { local.values.toList() }, ids, local).let { list -> graph.library.onlyDownloaded()?.artists(list) ?: list }
}

/** A card of albums plays this many of them, in turn. */
internal const val PLAY_ALBUMS = 10
