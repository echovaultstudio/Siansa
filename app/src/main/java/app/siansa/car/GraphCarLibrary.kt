package app.siansa.car

import app.siansa.ui.onlyShelf
import app.siansa.ui.routesOnPhone
import app.siansa.offline.keep
import app.siansa.net.soundReady
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.Mix
import app.siansa.data.Playlist
import app.siansa.data.PlaylistDetail
import app.siansa.data.RecentPlay
import app.siansa.data.SearchResults
import app.siansa.data.Song
import app.siansa.mix.MoodRadio
import app.siansa.mix.moodRadios

/** The car's browse tree (issue #62) made from the phone's synced library, its mixes and the server's search. */
class GraphCarLibrary(private val graph: AppGraph) : CarLibrary {
    override suspend fun mixes(): List<Mix> = latestMixes(graph.mixes.all()).mapNotNull { graph.onlyShelf().keep(it) }
    override suspend fun mix(id: String): Mix? = graph.mixes.get(id)?.let { graph.onlyShelf().keep(it) }
    override fun moods(): List<MoodRadio> = if (graph.settings.current.soundReady && graph.onlyShelf() == null) moodRadios else emptyList()
    override suspend fun moodSongs(id: String): List<Song> = moodRadios.firstOrNull { it.id == id }?.let { graph.radios.mood(it) }.orEmpty()
    override suspend fun recent(): List<RecentPlay> = graph.recentPlays.all().let { all -> graph.routesOnPhone(all.map { it.route }).let { shown -> all.filter { it.route in shown } } }
    override suspend fun playlists(): List<Playlist> = graph.library.playlists()
    override suspend fun playlist(id: String): PlaylistDetail? = runCatching { graph.playlistCache.get(id) }.getOrNull()?.let { it.copy(songs = graph.onlyShelf().keep(it.songs)) }
    override suspend fun albums(): List<Album> = graph.library.albums("name")
    override suspend fun album(id: String): Album? = graph.library.album(id)
    override suspend fun albumSongs(id: String): List<Song> =
        graph.albumSongs(id)
    override suspend fun artists(): List<Artist> = graph.library.artists()
    override suspend fun artist(id: String): Artist? = graph.library.artist(id)
    override suspend fun artistSongs(id: String): List<Song> = graph.library.artist(id)?.let { graph.library.allSongsOf(it) }.orEmpty()
    override suspend fun search(query: String): SearchResults =
        // Only downloaded shows: found on the phone, so nothing else is played either.
        if (graph.onlyShelf() != null) graph.library.search(query) else graph.source.search(query)
    override suspend fun anything(): List<Song> = graph.library.randomSongs(100)
}

/**
 * What the car browses: the phone's library, or the one the emulator's car test has put in [standIn], so the test can
 * ask the real service, as a car does, about a library far larger than the test server's (issues #1040, #1041).
 */
class CarLibraryOrStandIn(private val real: CarLibrary) : CarLibrary {
    private val now: CarLibrary get() = standIn ?: real
    override suspend fun mixes() = now.mixes()
    override suspend fun mix(id: String) = now.mix(id)
    override fun moods() = now.moods()
    override suspend fun moodSongs(id: String) = now.moodSongs(id)
    override suspend fun recent() = now.recent()
    override suspend fun playlists() = now.playlists()
    override suspend fun playlist(id: String) = now.playlist(id)
    override suspend fun albums() = now.albums()
    override suspend fun album(id: String) = now.album(id)
    override suspend fun albumSongs(id: String) = now.albumSongs(id)
    override suspend fun artists() = now.artists()
    override suspend fun artist(id: String) = now.artist(id)
    override suspend fun artistSongs(id: String) = now.artistSongs(id)
    override suspend fun search(query: String) = now.search(query)
    override suspend fun anything() = now.anything()

    companion object {
        /** Only ever set by a test. */
        @Volatile var standIn: CarLibrary? = null
    }
}

/** The newest mix of each vibe, newest first: what Home shows as today's mixes. */
fun latestMixes(all: List<Mix>): List<Mix> =
    all.groupBy { it.selectorId }.values.mapNotNull { mixes -> mixes.maxByOrNull { it.createdAt } }
        .filter { it.songs.isNotEmpty() }
        .sortedByDescending { it.createdAt }
