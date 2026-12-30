package app.siansa.mix

import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.LocalPlaylists
import app.siansa.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/** What a card's rules came to: what it shows, and how many matched before "how many, at most" ([matching], without the [picked] ones). */
data class RuleAnswer<T>(val shown: List<T>, val picked: Int, val matching: Int)

/**
 * What a card's rules are answered from. Each part of the library is read when a rule first asks for it and kept while
 * this is: a card on Home has one for each time it's made, the card's own page one for as long as it's open, so the
 * count beside a rule follows every change to it without reading the library again.
 */
class RuleLibrary(private val graph: AppGraph) {
    private val lock = Mutex()
    private val read = HashMap<String, Any>()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> once(part: String, make: suspend () -> T): T = lock.withLock { read.getOrPut(part) { make() } as T }

    /** The albums of [card]: the picked ones, then what its rules match. */
    suspend fun albums(card: PinnedCard, random: Random): RuleAnswer<Album> = withContext(Dispatchers.Default) {
        val rules = card.everyRule
        val all = once("albums") { graph.library.albums("name") }
        val favourites = if (rules.any { it.field == RuleField.FAVOURITE }) favouriteAlbums() else emptySet()
        val stats = if (rules.any { it.field in PLAY_FIELDS }) albumStats() else emptyMap()
        val picked = pickedAlbums(all, card, if (card.picks.isEmpty()) emptyMap() else copies())
        val first = picked.mapTo(HashSet()) { it.id }
        val matching = matchingAlbums(all, card, favourites, stats, facts(rules, albums = true)).filter { it.id !in first }
        RuleAnswer(orderAlbums(picked, matching, card, random), picked.size, matching.size)
    }

    /** The songs [card]'s rules match, with only what the rules go by. */
    suspend fun songs(card: PinnedCard, random: Random): RuleAnswer<Song> = withContext(Dispatchers.Default) {
        val rules = card.everyRule
        val artists = rules.any { it.field == RuleField.ARTIST }
        val all = once("songs-$artists") { graph.library.songsForRules(artists) }
        val needsAlbums = rules.any { it.field in ALBUM_FIELDS } || card.sort in setOf(CardSort.ADDED, CardSort.PLAYED)
        val albums = if (needsAlbums) once("albumsById") { graph.library.albumsById() } else emptyMap()
        val stats = if (rules.any { it.field in PLAY_FIELDS } || card.sort == CardSort.PLAYED) songStats() else emptyMap()
        val matching = matchingSongs(all, card, albums, stats, facts(rules, albums = false))
        RuleAnswer(orderSongs(matching, card, random, albums = albums, stats = stats), 0, matching.size)
    }

    /** How many [card] comes to. */
    suspend fun count(card: PinnedCard): CardCount {
        val found = if (card.contents == CardContents.ALBUMS) albums(card, Random) else songs(card, Random)
        return CardCount(found.shown.size, found.picked, found.matching)
    }

    /** What the play history and the server's counts say about each song's plays. */
    private suspend fun songStats(): Map<String, PlayStats> =
        once("songStats") { playStats(graph.history.bySong(), serverPlays(graph.library.songPlays(), graph.playCounts.latest())) }

    private suspend fun albumStats(): Map<String, PlayStats> {
        val songs = songStats()
        val copies = copies()
        return once("albumStats") { albumPlayStats(songs, graph.library.albumIdsOf(songs.keys).mapValues { copies[it.value] ?: it.value }) }
    }

    private suspend fun favouriteAlbums(): Set<String> {
        val copies = copies()
        return once("favouriteAlbums") { graph.library.starredSongs().mapNotNullTo(HashSet()) { s -> s.albumId?.let { copies[it] ?: it } } }
    }

    /** An album in several libraries is one in lists: what its copies have counts for it. */
    private suspend fun copies(): Map<String, String> = once("copies") { graph.library.albumCopies() }

    /** What [rules] ask that songs, or with [albums] albums, don't say themselves. */
    private suspend fun facts(rules: List<CardRule>, albums: Boolean): RuleFacts {
        fun asks(field: RuleField) = rules.any { it.field == field }
        val copies = if (albums) copies() else emptyMap()
        val lists = rules.filter { it.field == RuleField.PLAYLIST }.flatMap { it.value.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return RuleFacts(
            stars = if (asks(RuleField.STARS)) stars(copies) else emptyMap(),
            likedDays = if (asks(RuleField.LIKED)) likedDays(albums, copies) else emptyMap(),
            playlists = lists.associateWith { onPlaylist(it, albums, copies) },
            downloaded = if (asks(RuleField.DOWNLOADED)) downloaded(albums, copies) else emptySet(),
            fileTypes = if (albums && asks(RuleField.FILE_TYPE)) fileTypes(copies) else emptyMap(),
        )
    }

    private fun stars(copies: Map<String, String>): Map<String, Int> =
        graph.ratings.stars.value.entries.groupBy({ copies[it.key] ?: it.key }, { it.value }).mapValues { it.value.max() }

    private suspend fun likedDays(albums: Boolean, copies: Map<String, String>): Map<String, Long> {
        val songs = once("liked") {
            graph.library.likedDates().mapValues { (_, at) -> Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay() }
        }
        if (!albums) return songs
        return once("likedAlbums") {
            val on = graph.library.albumIdsOf(songs.keys)
            songs.entries.mapNotNull { (id, day) -> on[id]?.let { (copies[it] ?: it) to day } }.groupBy({ it.first }, { it.second }).mapValues { it.value.max() }
        }
    }

    private fun downloaded(albums: Boolean, copies: Map<String, String>): Set<String> {
        val shelf = graph.downloads.shelf.value
        return if (albums) shelf.albums.mapTo(HashSet()) { copies[it] ?: it } else shelf.songs
    }

    private suspend fun fileTypes(copies: Map<String, String>): Map<String, Set<String>> = once("fileTypes") {
        graph.library.albumFileTypes().entries.groupBy({ copies[it.key] ?: it.key }, { it.value }).mapValues { it.value.flatten().toSet() }
    }

    /** What's on playlist [id]: its songs, or their albums. Nothing once it's deleted; one that can't be read is said on the card. */
    private suspend fun onPlaylist(id: String, albums: Boolean, copies: Map<String, String>): Set<String> {
        val songs = once("playlist-$id") {
            val there = LocalPlaylists.isLocal(id) || graph.library.whole { graph.library.playlists() }.any { it.id == id }
            if (there) graph.playlistSongs(id) else emptyList()
        }
        return if (albums) songs.mapNotNullTo(HashSet()) { s -> s.albumId?.let { copies[it] ?: it } } else songs.mapTo(HashSet()) { it.id }
    }

    /** The types of file in the library, for a rule to pick from. */
    suspend fun allFileTypes(): List<String> = once("allFileTypes") { graph.library.albumFileTypes().values.flatten().groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
}
