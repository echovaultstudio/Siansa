package app.siansa.ui

import app.siansa.net.soundReady
import app.siansa.data.Song
import app.siansa.data.isoMillis
import app.siansa.data.SongDatesCache
import app.siansa.data.cover
import app.siansa.data.toPlaylist
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import app.siansa.data.Album
import app.siansa.data.AlbumCategory
import app.siansa.data.category
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.Instant
import java.time.LocalDate

private fun parseTime(text: String?): Long =
    text?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L

/**
 * Navidrome's recently played albums (other apps too) from its last answer, for whose they are. The list
 * never waits for Navidrome: offline, each request took up to 15 seconds to give up (issue #161).
 */
@Volatile private var lastRecent: Pair<String, List<Album>>? = null

/** Your Library's songs (issue #497): an entry for each, and the song behind each entry, to play it. */
internal class SongEntries(val entries: List<LibraryEntry>, val byKey: Map<String, Song>)

/** Every song shown, as entries: when it was last heard and how often, from Siansa's history. */
internal suspend fun songEntries(graph: app.siansa.AppGraph): SongEntries {
    val list = graph.library.allSongs()
    val heardAt = HashMap<String, Long>()
    val plays = HashMap<String, Long>()
    graph.history.all().forEach { e ->
        if (e.skipped) return@forEach
        heardAt.merge(e.id, e.at) { a, b -> maxOf(a, b) }
        plays.merge(e.id, 1L) { a, b -> a + b }
    }
    val byKey = HashMap<String, Song>(list.size)
    val entries = list.map { song ->
        val key = "song-${song.id}"
        byKey[key] = song
        LibraryEntry(
            key = key,
            kind = LibraryKind.SONG,
            title = song.title,
            subtitle = "Song · ${song.artist}",
            route = song.albumId?.let { "album/$it" } ?: "liked",
            coverArt = song.cover,
            recentAt = heardAt[song.id] ?: 0L,
            addedAt = isoMillis(SongDatesCache[song.id]?.created) ?: 0L,
            plays = plays[song.id] ?: 0L,
            creator = song.artist,
        )
    }
    AppLog.i("Library", "Songs: ${entries.size}")
    return SongEntries(entries, byKey)
}

internal suspend fun loadLibrary(graph: app.siansa.AppGraph, me: String): Load<LibraryData> = try {
    Load.Ok(buildLibrary(graph, me))
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppLog.w("Library", "Loading the library failed: ${e.message}")
    Load.Err(e.message ?: e.javaClass.simpleName)
}

/**
 * Asks Navidrome for recently played albums, fresh playlists (stored with the library) and favourite albums, all at once.
 * False when offline, so nothing changed and the list needn't be built again.
 */
internal suspend fun refreshFromServer(graph: app.siansa.AppGraph, me: String): Boolean {
    if (graph.connection.current.offline) return false
    val started = System.currentTimeMillis()
    val recentOk = coroutineScope {
        val recent = async { runCatching { graph.source.albums("recent", 100, 0) }.getOrNull() }
        val playlists = async { runCatching { graph.library.refreshPlaylists { graph.source.playlists() } } }
        val favourites = async { graph.favouriteAlbums.refresh() }
        val favouriteArtists = async { graph.favouriteArtists.refresh() }
        // The server's radio stations (issue #353), kept for the next time the list is built.
        val stations = async { graph.stations.serverStations() }
        playlists.await()
        favourites.await()
        favouriteArtists.await()
        stations.await()
        // Pictures of stations that have none looked for yet, in the background (issue #353).
        graph.stations.findPicturesSoon()
        recent.await()?.also { lastRecent = me to it } != null
    }
    AppLog.d("Library", "Navidrome part of the library ${if (recentOk) "fetched" else "not reachable"} in ${System.currentTimeMillis() - started} ms")
    return true
}

/** A book or podcast as a library row (issue #521): by title, author as the creator, its progress in the subtitle. */
private fun bookEntry(book: app.siansa.data.Book, progress: app.siansa.data.BookProgress?): LibraryEntry {
    val state = when {
        progress?.finished == true -> "Finished"
        progress?.started == true -> "Listening"
        book.podcast -> "New"
        else -> "Not started"
    }
    val where = when {
        progress?.finished == true -> "finished"
        progress?.started == true -> book.chapterAt(progress.currentSec)?.let { "chapter ${it.index + 1} of ${book.chapters.size}" } ?: "${(progress.fraction * 100).toInt()} %"
        else -> app.siansa.data.bookLength(book.durationSec.toDouble())
    }
    return LibraryEntry(
        key = "book-${book.id}",
        kind = if (book.podcast) LibraryKind.PODCASTS else LibraryKind.BOOKS,
        title = book.title,
        subtitle = listOfNotNull(book.author.takeIf { it.isNotBlank() }, where).joinToString(" · "),
        route = "book/${book.id}",
        coverArt = book.cover,
        recentAt = progress?.updatedAt ?: 0L,
        addedAt = book.addedAt,
        creator = book.author,
        tags = setOf(state) + (if (book.podcast) setOf("All") else emptySet()),
    )
}

/**
 * Your Stations (issue #353): each radio station under the Stations chip (the server's, then those added on this
 * phone), and each podcast feed added on this phone under the Podcasts chip, with Audiobookshelf's.
 */
private suspend fun stationEntries(graph: app.siansa.AppGraph): List<LibraryEntry> {
    val own = graph.stations.mine()
    val server = graph.stations.knownServerStations()
    val list = ArrayList<LibraryEntry>()
    (server + own.stations).forEach { st ->
        val image = app.siansa.data.OutsideMedia.cover(st.image)
        list += LibraryEntry(
            key = "station-${st.id}",
            kind = LibraryKind.STATIONS,
            title = st.name,
            subtitle = stationLine(st),
            route = "",
            coverArt = image,
            gradient = if (image == null) tileColors(st.id) else null,
            icon = Icons.Rounded.Radio,
            addedAt = st.addedAt,
            creator = st.name,
            station = st,
        )
    }
    own.podcasts.forEach { feed ->
        val image = app.siansa.data.OutsideMedia.cover(feed.image)
        list += LibraryEntry(
            key = "podcast-${feed.id}",
            kind = LibraryKind.PODCASTS,
            title = feed.title,
            subtitle = podcastLine(feed),
            route = "podcast/${feed.id}",
            coverArt = image,
            gradient = if (image == null) tileColors(feed.id) else null,
            icon = Icons.Rounded.Podcasts,
            addedAt = feed.addedAt,
            recentAt = feed.episodes.maxOfOrNull { it.publishedAt } ?: 0L,
            creator = feed.author,
            tags = setOf("All"),
            feed = feed,
        )
    }
    return list
}

private suspend fun buildLibrary(graph: app.siansa.AppGraph, me: String): LibraryData {
    val entries = ArrayList<LibraryEntry>()
    val now = LocalDate.now()
    // Audiobookshelf's books and podcasts (issue #521), live from the server: a server that can't be reached
    // leaves the rest of the library as it is.
    if (graph.settings.current.booksReady && !graph.connection.current.offline) {
        runCatching { graph.books.refreshProgress() }
        for (podcasts in listOf(false, true)) {
            runCatching { graph.books.all(podcasts, app.siansa.data.BookSort.TITLE) }
                .onFailure { AppLog.w("Library", "${if (podcasts) "Podcasts" else "Books"} not loaded: ${it.message}") }
                .getOrDefault(emptyList())
                .forEach { book -> entries += bookEntry(book, graph.books.progress.value[book.id]) }
        }
    }
    stationEntries(graph).forEach { entries += it }

    // Favourite albums as Navidrome last sent them (refreshed in refreshFromServer), or the phone's copy (issue #275).
    val favouriteAlbums = graph.favouriteAlbums.albums
    // And favourite artists the same way (issue #397).
    val favouriteArtists = graph.favouriteArtists.artists

    // What you've played: Siansa's own history, and Navidrome's recently played albums (other apps too).
    val history = graph.history.all()
    val heard = runCatching { graph.library.songs(history.map { it.id }.distinct()) }.getOrDefault(emptyList()).associateBy { it.id }
    val albumRecent = HashMap<String, Long>()
    val artistRecent = HashMap<String, Long>()
    val artistPlays = HashMap<String, Long>()
    history.forEach { ev ->
        val song = heard[ev.id] ?: return@forEach
        song.albumId?.let { albumRecent.merge(it, ev.at) { a, b -> maxOf(a, b) } }
        val artistKey = song.artistId ?: song.artist.lowercase()
        artistRecent.merge(artistKey, ev.at) { a, b -> maxOf(a, b) }
        if (!ev.skipped) artistPlays.merge(artistKey, 1L) { a, b -> a + b }
    }
    val recentAlbums = lastRecent?.takeIf { it.first == me }?.second.orEmpty()
    graph.library.keepSyncedAlbums(recentAlbums, "Recently played").forEach { a ->
        val at = parseTime(a.played)
        if (at > 0) a.allIds.forEach { id -> albumRecent.merge(id, at) { x, y -> maxOf(x, y) } }
    }

    // Pinned: Liked songs.
    entries += LibraryEntry(
        key = "liked",
        kind = LibraryKind.PLAYLIST,
        title = "Liked songs",
        subtitle = "Playlist · ${me.ifBlank { "You" }}",
        route = "liked",
        gradient = LikedGradient,
        heart = true,
        alwaysPinned = true,
        tags = setOf("By you"),
        favourite = true,
    )

    // Your listening: this month pinned in the full list; all of them under their own filter.
    listeningReports(now).forEach { (id, title, period, tileText) ->
        entries += LibraryEntry(
            key = "report-$id",
            kind = LibraryKind.LISTENING,
            title = title,
            subtitle = "Your listening · ${period.lowercase().replaceFirstChar { it.uppercase() }}",
            route = "report/$id",
            gradient = tileColors("report-$id"),
            // A short word on the small tile ("Sep", "2026") so it never wraps.
            badge = tileText,
            alwaysPinned = id == "month",
            recentAt = System.currentTimeMillis(),
            tags = setOf(period),
        )
    }

    // The time machine (issue #186): your most played songs from any month or year.
    entries += LibraryEntry(
        key = "time-machine",
        kind = LibraryKind.LISTENING,
        title = "Time machine",
        subtitle = "Your listening · Any month or year",
        route = "timemachine",
        gradient = Color(0xFF2B6AA8) to Color(0xFFB86A00),
        badge = "${now.year - 1}",
        recentAt = System.currentTimeMillis() - 2,
        tags = setOf("Time machine"),
    )

    // Your sonic fingerprint (issue #255, was on Home): what you play most sounds like, with its numbers.
    if (graph.settings.current.soundReady) {
        entries += LibraryEntry(
            key = "sonic-fingerprint",
            kind = LibraryKind.LISTENING,
            title = "Your sonic fingerprint",
            subtitle = "Your listening · How your music sounds",
            route = "fingerprint",
            gradient = Brand.VioletDeep to Brand.Plum,
            badge = "Sound",
            recentAt = System.currentTimeMillis() - 3,
            tags = setOf("Sound"),
        )
    }

    // Playlists kept only on this phone.
    graph.localPlaylists.all().forEach { local ->
        val p = local.toPlaylist()
        entries += LibraryEntry(
            key = "playlist-${p.id}",
            kind = LibraryKind.PLAYLIST,
            title = p.name,
            subtitle = "Playlist · On this phone",
            route = "playlist/${p.id}",
            coverArt = p.coverArt,
            recentAt = local.changedAt,
            addedAt = local.createdAt,
            creator = me,
            tags = setOf("By you", "On this phone"),
        )
    }

    // Playlists from Navidrome.
    val playlists = graph.library.playlists().let(graph.playlists.removed::visible)
    playlists.forEach { p ->
        val mine = me.isNotBlank() && p.owner.equals(me, ignoreCase = true)
        entries += LibraryEntry(
            key = "playlist-${p.id}",
            kind = LibraryKind.PLAYLIST,
            title = p.name,
            subtitle = playlistSubtitle(p, fallbackOwner = ServerWords.name(graph.settings.current.sourceKind)),
            route = "playlist/${p.id}",
            coverArt = p.coverArt,
            recentAt = parseTime(p.changed),
            addedAt = parseTime(p.changed),
            creator = p.owner.orEmpty(),
            tags = setOf(if (mine) "By you" else "By others"),
        )
    }

    // The mixes Home has: Siansa Beats' while it makes them, as it has them now, else the phone's
    // own, the newest of each kind, whatever the source filter showed when they were made (issue #486).
    val s = graph.settings.current
    val beatsOn = s.beatsReady && s.beatsFor(app.siansa.data.BeatsUse.MIXES) && app.siansa.net.BeatsSound.mixes.value
    val beats = if (beatsOn) graph.beatsMixes.state.value ?: runCatching { graph.beatsMixes.refresh() }.getOrNull() else null
    val beatsCovers = beats?.shelves.orEmpty().flatMap { it.mixes }.distinctBy { it.id }
        .associate { mix ->
            val here = firstCover(runCatching { graph.library.songs(mix.songIds.take(COVER_LOOK)) }.getOrNull().orEmpty().map { it.cover })
            // None of its songs in the phone's copy yet: its first song asked of the server, once while the app runs.
            mix.id to (here ?: mix.songIds.firstOrNull()?.let { id -> serverCover(id, graph.connection.current.offline) { graph.source.song(id).cover } })
        }
    val listed = libraryMixes(graph.mixes.all(), beats, beatsOn, now.toString(), beatsCovers)
    AppLog.i("Library", "Mixes: ${listed.size} listed, " + if (!beatsOn) "the phone's own" else if (beats == null) "Siansa Beats' kept here (it can't be reached)" else "Siansa Beats' ${listed.count { it.route.startsWith(app.siansa.data.LATEST_MIX) }} and today's mix")
    listed.forEach { m ->
        entries += LibraryEntry(
            key = m.key,
            kind = LibraryKind.MIX,
            title = m.title,
            subtitle = m.subtitle,
            route = m.route,
            coverArt = m.cover,
            gradient = tileColors(m.colours),
            recentAt = m.at,
            addedAt = m.at,
            creator = "Siansa",
            tags = setOfNotNull(m.tag, "Earlier".takeIf { !m.today }),
        )
    }

    // Albums.
    graph.library.albums("name").forEach { a ->
        val recent = a.allIds.maxOfOrNull { albumRecent[it] ?: 0L } ?: 0L
        val category = a.category
        entries += LibraryEntry(
            key = "album-${a.id}",
            kind = LibraryKind.ALBUM,
            title = a.name,
            subtitle = (if (category == AlbumCategory.ALBUM) "Album" else category.single) + " · " + a.artist,
            route = "album/${a.id}",
            coverArt = a.coverArt,
            recentAt = recent,
            addedAt = parseTime(a.created),
            plays = a.playCount,
            creator = a.artist,
            tags = buildSet {
                add(category.plural)
                if (recent > 0) add("Played")
                if (a.playCount == 0L && recent == 0L) add("Not played yet")
            },
        )
    }
    // One card for all favourite albums (issue #289): its page lists them, as a grid or a list.
    entries += LibraryEntry(
        key = "favourite-albums",
        kind = null,
        title = "Favourite albums",
        subtitle = "Albums · " + when (favouriteAlbums.size) {
            0 -> "tap the heart on an album to add it"
            1 -> "1 album"
            else -> "${favouriteAlbums.size} albums"
        },
        route = "favourite-albums",
        gradient = Color(0xFFB8336A) to Color(0xFFFFB547),
        heart = true,
        recentAt = System.currentTimeMillis() - 4,
        favourite = true,
    )
    // One card for all favourite artists (issue #397), next to the albums one.
    entries += LibraryEntry(
        key = "favourite-artists",
        kind = null,
        title = "Favourite artists",
        subtitle = "Artists · " + when (favouriteArtists.size) {
            0 -> "tap the heart on an artist to add them"
            1 -> "1 artist"
            else -> "${favouriteArtists.size} artists"
        },
        route = "favourite-artists",
        gradient = Color(0xFF2B5FD6) to Color(0xFF7FE0D0),
        heart = true,
        round = true,
        recentAt = System.currentTimeMillis() - 5,
        favourite = true,
    )

    // Favourite radios: each its own entry, in its cover's colours, opening its page.
    graph.favouriteRadios.all.value.forEach { r ->
        entries += LibraryEntry(
            key = "radio-${r.route}",
            kind = null,
            title = r.title,
            subtitle = "Radio · Favourite",
            route = r.route,
            gradient = Color(r.from.toInt()) to Color(r.to.toInt()),
            icon = Icons.Rounded.Radio,
            recentAt = r.at,
            addedAt = r.at,
            creator = "Siansa",
            favourite = true,
        )
    }

    // Artists.
    graph.library.artists().forEach { ar ->
        val recent = artistRecent[ar.id] ?: artistRecent[ar.name.lowercase()] ?: 0L
        val plays = artistPlays[ar.id] ?: artistPlays[ar.name.lowercase()] ?: 0L
        entries += LibraryEntry(
            key = "artist-${ar.id}",
            kind = LibraryKind.ARTIST,
            title = ar.name,
            subtitle = "Artist" + if (ar.albumCount > 0) " · ${ar.albumCount} album${if (ar.albumCount == 1) "" else "s"}" else "",
            route = "artist/${ar.id}",
            coverArt = ar.coverArt ?: "ar-${ar.id}",
            round = true,
            recentAt = recent,
            plays = plays,
            creator = ar.name,
            tags = if (recent > 0) setOf("Played") else setOf("Not played yet"),
        )
    }

    // Sub-filters per kind, only those that have something in them, in a sensible order.
    fun present(kind: LibraryKind, order: List<String>): List<String> {
        val have = entries.filter { it.kind == kind }.flatMap { it.tags }.toSet()
        return order.filter { it in have } + (have - order.toSet()).sorted()
    }
    val albumOrder = listOf("Played", "Not played yet") + AlbumCategory.entries.map { it.plural }
    val subFilters = mapOf(
        LibraryKind.PLAYLIST to present(LibraryKind.PLAYLIST, listOf("By you", "By others", "On this phone")),
        LibraryKind.MIX to present(LibraryKind.MIX, LIBRARY_MIX_TAGS),
        LibraryKind.ALBUM to present(LibraryKind.ALBUM, albumOrder),
        LibraryKind.ARTIST to present(LibraryKind.ARTIST, listOf("Played", "Not played yet")),
        LibraryKind.LISTENING to present(LibraryKind.LISTENING, listOf("This month", "Last month", "This year", "This time last year")),
        LibraryKind.BOOKS to present(LibraryKind.BOOKS, listOf("Listening", "Not started", "Finished")),
        LibraryKind.PODCASTS to present(LibraryKind.PODCASTS, listOf("Listening", "New", "All")),
    )
    return LibraryData(entries, subFilters)
}
