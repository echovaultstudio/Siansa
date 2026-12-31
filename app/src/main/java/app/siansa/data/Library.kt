package app.siansa.data

import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.AbstractCoroutineContextElement
import android.content.Context
import androidx.room.withTransaction
import app.siansa.data.db.AlbumEntity
import app.siansa.data.db.AnswerEntity
import app.siansa.data.db.LABEL_MARK
import app.siansa.data.db.SongTitleRow
import app.siansa.data.db.ArtistEntity
import app.siansa.data.db.Held
import app.siansa.data.db.LibraryDatabase
import app.siansa.data.db.MetaEntity
import app.siansa.data.db.PlaylistEntity
import app.siansa.data.db.Placed
import app.siansa.data.db.PlaylistSongEntity
import app.siansa.data.db.SongEntity
import app.siansa.data.db.SongByRow
import app.siansa.data.db.SongFoundRow
import app.siansa.data.db.SongPlaysRow
import app.siansa.data.db.SongRow
import app.siansa.data.db.SongTitleEntity
import app.siansa.data.db.SourceEntity
import app.siansa.data.db.bytes
import app.siansa.data.db.held
import app.siansa.data.db.pack
import app.siansa.mix.SongIndex
import app.siansa.offline.OfflineShelf
import app.siansa.offline.OnlyDownloaded
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Normalizer
import java.util.Locale

/** A name with a join in it (", ", " & ", " feat"…): it may be several artists in one. */
private val JOINED = Regex(",\\s|\\s&\\s|\\s(feat|ft|vs|x)\\.?\\s", RegexOption.IGNORE_CASE)

/**
 * Whether every one of [terms] (from [normalizeKey]) is in [key], as it is or with its spaces left out: a name's
 * punctuation turns into spaces ("I'm" into "i m"), so "im" or "dont" typed without the apostrophe still match
 * (issue #661).
 */
fun searchMatches(key: String, terms: List<String>): Boolean {
    val compact by lazy(LazyThreadSafetyMode.NONE) { key.replace(" ", "") }
    return terms.all { key.contains(it) || compact.contains(it) }
}

/**
 * [value] for comparing names: in small letters, without accents, and with one space for whatever is between its words.
 * Worked out in one go over its letters, without patterns: a sync, a search and the matching of plays do it by the thousand.
 */
fun normalizeKey(value: String): String {
    val plain = if (value.all { it.code < ASCII }) value else withoutAccents(value)
    val key = StringBuilder(plain.length)
    var gap = false
    var i = 0
    while (i < plain.length) {
        val c = plain.codePointAt(i)
        i += Character.charCount(c)
        if (!inWord(c)) {
            gap = true
            continue
        }
        if (gap && key.isNotEmpty()) key.append(' ')
        gap = false
        key.appendCodePoint(if (c in 'A'.code..'Z'.code) c + ('a' - 'A') else c)
    }
    return key.toString()
}

private const val ASCII = 128

/** [value] in small letters, each with its accents and other marks taken off. */
private fun withoutAccents(value: String): String {
    val parts = Normalizer.normalize(value, Normalizer.Form.NFKD)
    val plain = StringBuilder(parts.length)
    var i = 0
    while (i < parts.length) {
        val c = parts.codePointAt(i)
        i += Character.charCount(c)
        if (c < ASCII || !isMark(c)) plain.appendCodePoint(c)
    }
    return plain.toString().lowercase(Locale.ROOT)
}

/** A letter or a number of any script. */
private fun inWord(c: Int): Boolean = when {
    c < ASCII -> c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code
    Character.isLetter(c) -> true
    else -> when (Character.getType(c).toByte()) {
        Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER -> true
        else -> false
    }
}

private fun isMark(c: Int): Boolean = when (Character.getType(c).toByte()) {
    Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
    else -> false
}

data class Genre(val name: String, val songCount: Int)

/** Copies of an album are merged in lists when they share this: name, album artist and library (issue #376). */
fun albumGroupKey(name: String, artist: String, folderId: String?): String =
    normalizeKey(name) + "|" + normalizeKey(artist) + (folderId?.let { "|$it" } ?: "")

/**
 * Labels for albums that are in more than one library (issue #376): each copy gets its library's name, so a FLAC
 * and a Dolby Atmos copy can be told apart on the artist page. Albums in one library get none.
 */
fun versionLabels(albums: List<Album>, folderNames: Map<String, String>): Map<String, String> =
    albums.groupBy { normalizeKey(it.name) + "|" + normalizeKey(it.artist) }.values
        .filter { copies -> copies.mapNotNull { it.folderId }.distinct().size > 1 }
        .flatten()
        .mapNotNull { album -> album.folderId?.let { folderNames[it] }?.let { album.id to it } }
        .toMap()

/** What the phone holds after a sync; null in [LibraryRepository.status] means never synced. */
data class LibraryStatus(val syncedAt: Long, val artists: Int, val albums: Int, val songs: Int)

private const val TYPE_SEPARATOR = "\u001F"
private const val CHUNK = 900
/** Rows read at a time of every song in the library. */
private const val PAGE = 4000
/** The songs a search looks at: a letter or two are in most of a large library's. */
private const val MOST_FOUND = 3000
/** The songs a search reads for the artists credited on them. */
private const val MOST_CREDITING = 500

/**
 * The synced library in an on-phone SQLite database. Screens ask for exactly what they show, so
 * nothing has to be loaded at start-up. [version] changes after every sync, for screens to reload.
 */
class LibraryRepository(context: Context) {
    private val db = LibraryDatabase.open(context)
    private val dao = db.dao()

    private val _ownHidden = MutableStateFlow(false)
    /**
     * Whether the user in use's own music is hidden, so only other shown users' music is listed (issue #427).
     * Their settings, history and playlists stay in use; nothing restarts.
     */
    val ownHidden: StateFlow<Boolean> = _ownHidden.asStateFlow()

    private val _status = MutableStateFlow<LibraryStatus?>(null)
    val status: StateFlow<LibraryStatus?> = _status.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    init {
        // The JSON library file of earlier versions is replaced by the database.
        File(context.filesDir, "library.json").delete()
    }

    val isSynced: Boolean get() = _status.value != null

    /**
     * What's on the phone while "Only downloaded music" is on (issue #141), else null. Every list this
     * gives out is then narrowed to it; looking up one song, album or artist by id still works.
     */
    @Volatile var downloadedOnly: () -> OfflineShelf? = { null }
    @Volatile private var onlyCache: OnlyDownloaded? = null

    /** Marks what [whole] runs. */
    private object Whole : AbstractCoroutineContextElement(WholeKey)
    private object WholeKey : CoroutineContext.Key<Whole>

    /**
     * Runs [block] with everything the library gives it whole, also while only downloaded music shows: for what is kept
     * (a list for later) or chosen for download, which mustn't be cut to what's on the phone now.
     */
    suspend fun <T> whole(block: suspend () -> T): T = withContext(Whole) { block() }

    /** The filter for "Only downloaded music", or null when it's off, and for [whole]. */
    suspend fun onlyDownloaded(): OnlyDownloaded? {
        if (currentCoroutineContext()[WholeKey] != null) return null
        val shelf = downloadedOnly() ?: return null
        onlyCache?.let { if (it.shelf === shelf) return it }
        val albums = shelf.albums.toList().chunked(CHUNK).flatMap { dao.albumGroupIds(it) }.toSet() + shelf.albums
        return OnlyDownloaded(shelf, albums).also { onlyCache = it }
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        _ownHidden.value = meta(META_OWN_HIDDEN) == "1"
        refreshStatus()
        _loaded.value = true
        bump()
    }

    suspend fun refreshStatus() {
        val syncedAt = dao.meta(META_SYNCED_AT)?.toLongOrNull()
        _status.value = syncedAt?.let { LibraryStatus(it, dao.artistCount(), dao.albumCount(), dao.songCount()) }
    }

    fun bump() {
        _version.value++
    }

    // ---- Reading ----

    suspend fun song(id: String): Song? = dao.song(id)?.toSong()

    /** The album cover of the song whose own cover is [songCover] ("mf-<the song's id>…"). */
    suspend fun albumCoverOfSongCover(songCover: String): String? = GuestMusic.itemOfCover(songCover)?.let { dao.albumCoverOf(it) }

    /** The cover ids songs show, exactly as Navidrome sends them (its cover settings decide which picture). */
    suspend fun songCoverIds(): List<String> = withContext(Dispatchers.IO) { dao.songCoverIds() }

    /**
     * The songs shown that one of [titles] may mean, for [SongIndex] to say which it is: matching many songs from other
     * services takes one lookup of their titles, not a read of the whole library.
     */
    suspend fun songsTitled(titles: Collection<String>): List<SongTitleRow> =
        titled(titles.map { SongIndex.compactKey(it) }) { dao.songsTitled(it) }

    /**
     * The songs your listening history may mean by [titles], any version of them: from the songs shown, or while the
     * music of the user in use is hidden ([ownHidden]), from that user's own songs, since the history is theirs (issue
     * #1788: hidden, none of the plays matched and Your listening was empty).
     */
    suspend fun listeningTitled(titles: Collection<String>): List<SongTitleRow> =
        titled(titles.flatMap { SongIndex.keysOf(it) }) { if (_ownHidden.value) dao.ownSongsTitled(it) else dao.songsTitled(it) }

    /** In the library's order, so the same one of several copies of a song is found whatever it's looked up with. */
    private suspend fun titled(keys: List<String>, find: suspend (List<String>) -> List<SongTitleRow>): List<SongTitleRow> =
        withContext(Dispatchers.IO) {
            keys.filter { it.isNotEmpty() }.distinct().chunked(CHUNK).flatMap { find(it) }.distinctBy { it.id }.sortedBy { it.place }
        }

    /** Songs by id for your listening history, in the order asked for, from the songs [listeningTitled] finds. */
    suspend fun listeningSongs(ids: List<String>): List<Song> {
        if (!_ownHidden.value) return songs(ids)
        if (ids.isEmpty()) return emptyList()
        val found = withContext(Dispatchers.IO) { ids.distinct().chunked(CHUNK).flatMap { dao.ownSongs(it) } }.associateBy { it.id }
        return ids.mapNotNull { found[it]?.toSong() }
    }

    /** How many songs the libraries shown have. */
    suspend fun songCount(): Int = dao.songCount()

    /** Every song in the libraries you sync, only downloaded ones while that's on (Your Library's Songs, issue #497). */
    suspend fun allSongs(): List<Song> {
        val all = everyRow({ after -> dao.allSongs(after, PAGE) }) { it.song.toSong() }.distinctBy { it.id }
        return onlyDownloaded()?.songs(all) ?: all
    }

    /** Every song shown, with just what a list of them shows and is sorted by; [songs] has the whole of those that play. */
    suspend fun songRows(): List<SongRow> {
        val all = everyRow({ after -> dao.songRows(after, PAGE) }) { it }.distinctBy { it.id }
        val only = onlyDownloaded() ?: return all
        return all.filter { it.id in only.shelf.songs }
    }

    /**
     * [made] of every row [page] gives after a place, a page at a time: a long answer is read in parts anyway, and for
     * each part Android goes through all the rows before it again. A song a sync puts in again meanwhile can come twice.
     */
    private suspend fun <T : Placed, R> everyRow(page: suspend (after: Long) -> List<T>, made: (T) -> R): List<R> = withContext(Dispatchers.IO) {
        val all = ArrayList<R>()
        var after = Long.MIN_VALUE
        do {
            val rows = page(after)
            rows.mapTo(all, made)
            after = rows.lastOrNull()?.place ?: after
        } while (rows.size == PAGE)
        all
    }

    suspend fun songs(ids: List<String>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            val found = ids.distinct().chunked(CHUNK).flatMap { dao.songs(it) }.associateBy { it.id }
            ids.mapNotNull { found[it]?.toSong() }
        }
    }

    /**
     * True when some Navidrome libraries are unchecked in Settings → Library sync. Then songs and albums
     * Navidrome sends that the phone doesn't have are from a left-out library and must not show or play.
     */
    suspend fun leavesOutLibraries(): Boolean = !app.siansa.mix.mayFetchUnsynced(meta(META_FOLDERS))

    /**
     * [songs] from Navidrome (popular songs, radios, liked songs…) without those from unchecked libraries,
     * using the phone's copy of each. Unchanged when every library is synced.
     */
    suspend fun keepSyncedSongs(songs: List<Song>, why: String): List<Song> {
        onlyDownloaded()?.let { return it.songs(songs) }
        if (songs.isEmpty() || !hidesSome()) return songs
        val kept = keepKnown(songs, songs(songs.map { it.id }).associateBy { it.id })
        if (kept.size < songs.size) AppLog.i("Library", "$why: left out ${songs.size - kept.size} of ${songs.size} songs from unchecked libraries")
        return kept
    }

    /** [albums] from Navidrome without those from unchecked libraries. Unchanged when every library is synced. */
    suspend fun keepSyncedAlbums(albums: List<Album>, why: String): List<Album> {
        onlyDownloaded()?.let { return it.albums(albums) }
        if (albums.isEmpty() || !leavesOutLibraries()) return albums
        val known = albums.map { it.id }.distinct().chunked(CHUNK).flatMap { dao.knownAlbumIds(it) }.toSet()
        val kept = albums.filter { it.id in known }
        if (kept.size < albums.size) AppLog.i("Library", "$why: left out ${albums.size - kept.size} of ${albums.size} albums from unchecked libraries")
        return kept
    }

    /** Which of [ids] are songs in the library (any user's, any library). */
    suspend fun knownSongIds(ids: List<String>): Set<String> = ids.distinct().chunked(500).flatMap { dao.knownSongIds(it) }.toSet()

    /** Which of [ids] are albums shown now (not in a hidden library, not a hidden user's); null before the first sync. */
    suspend fun shownAlbums(ids: Collection<String>): Set<String>? {
        if (!isSynced) return null
        return ids.distinct().chunked(500).flatMap { dao.shownAlbumIds(it) }.toSet()
    }

    /** The album for any of its ids, with every id of the same album in other libraries. */
    suspend fun album(id: String): Album? {
        val entity = dao.album(id) ?: return null
        val group = dao.albumGroup(entity.groupKey)
        val primary = group.firstOrNull { it.isPrimary } ?: entity
        return primary.toAlbum().copy(ids = group.map { it.id })
    }

    /** Every song of the albums [ids], as the library has them. */
    suspend fun songsOfAlbums(ids: List<String>): List<Song> =
        withContext(Dispatchers.IO) { ids.chunked(CHUNK).flatMap { dao.songsOfAlbums(it) }.map { it.toSong() } }

    /** The album each of the songs [ids] is on. */
    suspend fun albumIdsOf(ids: Collection<String>): Map<String, String> =
        ids.chunked(CHUNK).flatMap { dao.albumIdsOf(it) }.associate { it.id to it.albumId }

    /** Songs of an album and its copies in other libraries, without duplicates, in disc and track order. */
    suspend fun songsOf(album: Album): List<Song> {
        val ids = album.allIds
        val all = ids.chunked(CHUNK).flatMap { dao.songsOfAlbums(it) }
        val order = ids.withIndex().associate { it.value to it.index }
        return all
            .sortedBy { order[it.albumId] ?: Int.MAX_VALUE }
            .distinctBy { listOf(it.disc ?: 1, it.track?.toString() ?: "d${it.durationSec / 3}", normalizeKey(it.title)) }
            .sortedWith(compareBy({ it.disc ?: 1 }, { it.track ?: Int.MAX_VALUE }, { it.title }))
            .map { it.toSong() }
            .let { songs -> onlyDownloaded()?.songs(songs) ?: songs }
    }

    suspend fun albums(sort: String): List<Album> = when (sort) {
        "newest" -> dao.albumsByNewest()
        "frequent" -> dao.albumsByPlays()
        "year" -> dao.albumsByYear()
        "random" -> dao.albumsRandom(100_000)
        else -> dao.albumsByName()
    }.map { it.toAlbum() }.onlyDownloadedAlbums()

    /** Every album, copies in other libraries too, by id: for a song's album details in custom cards (issue #663). */
    suspend fun albumsById(): Map<String, Album> = withContext(Dispatchers.IO) { dao.allAlbums().associate { it.id to it.toAlbum() } }

    /** For every album's id, the album that lists show for it: itself, or the one that stands for another library's copy. */
    suspend fun shownAlbumsById(): Map<String, Album> {
        val copies = albumCopies()
        val all = albumsById()
        return all.mapValues { (id, album) -> all[copies[id]] ?: album }
    }

    /** Every record label on an album, the most used first, for picking one in a card's rules (issue #663). */
    suspend fun labels(limit: Int = 60): List<String> = withContext(Dispatchers.IO) {
        dao.primaryAlbums().flatMap { a -> unmarkLabels(a.labels) }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(limit).map { it.key }
    }

    /** The albums with one of these [names], in any case and without their accents and punctuation; what's shown only. */
    suspend fun albumsNamed(names: Collection<String>): List<Album> =
        names.map { normalizeKey(it) }.filter { it.isNotEmpty() }.distinct().chunked(CHUNK).flatMap { dao.albumsNamed(it) }.map { it.toAlbum() }.onlyDownloadedAlbums()

    /** Every album tagged with [genre] (#558), newest first; what's shown only, as the other album lists. */
    suspend fun albumsWithGenre(genre: String): List<Album> = dao.albumsWithGenre(genre.trim()).map { it.toAlbum() }.onlyDownloadedAlbums()

    /** Every album on the record label [label] (#558), newest first. Empty until a sync has read the labels. */
    suspend fun albumsWithLabel(label: String): List<Album> =
        dao.albumsWithLabel(likeLiteral(LABEL_MARK + label.trim() + LABEL_MARK)).map { it.toAlbum() }.onlyDownloadedAlbums()

    suspend fun randomAlbums(count: Int): List<Album> {
        val only = onlyDownloaded() ?: return dao.albumsRandom(count).map { it.toAlbum() }
        return only.albums(dao.albumsRandom(100_000).map { it.toAlbum() }).take(count)
    }

    private suspend fun List<Album>.onlyDownloadedAlbums(): List<Album> = onlyDownloaded()?.albums(this) ?: this

    /** Release categories present, in display order, with album counts. */
    suspend fun categories(): List<Pair<AlbumCategory, Int>> = (onlyDownloaded()?.let { only -> only.albums(dao.primaryAlbums().map { it.toAlbum() }) }
        ?: dao.albumTypes().map { Album(id = "", name = "", releaseTypes = splitTypes(it.releaseTypes), isCompilation = it.isCompilation) })
        .map { it.category }
        .groupingBy { it }.eachCount()
        .toList()
        .sortedBy { it.first.ordinal }

    /** Every artist, without names that are several library artists in one (issue #359). */
    suspend fun artists(): List<Artist> {
        val all = dao.artists().map { it.toArtist() }
        val list = CombinedArtists.withoutCombined(all, combinedArtists(all))
        return onlyDownloaded()?.artists(list) ?: list
    }
    suspend fun artist(id: String): Artist? = dao.artist(id)?.toArtist()
    /** Which of [ids] are in the library's list of artists. */
    suspend fun artistIds(ids: Collection<String>): Set<String> = ids.chunked(CHUNK).flatMap { dao.knownArtistIds(it) }.toSet()
    suspend fun artistByName(name: String): Artist? = dao.artistByKey(normalizeKey(name))?.toArtist()

    @Volatile private var combined: Map<String, CombinedArtist>? = null

    /**
     * Artists Navidrome made from several artists tagged in one name ("Rudimental, Orginal Koffee & Winny"),
     * by id, with the library artists they name (issue #359). Worked out once per sync.
     */
    suspend fun combinedArtists(all: List<Artist>? = null): Map<String, CombinedArtist> {
        combined?.let { return it }
        val artists = all ?: dao.artists().map { it.toArtist() }
        val found = CombinedArtists.find(artists)
        // Names that look like several artists but stay one, and why, so a wrong one can be traced (0.52.0-dev).
        val kept = artists.asSequence().filter { it.id !in found && JOINED.containsMatchIn(it.name) }
            .mapNotNull { a -> CombinedArtists.whyKept(a, artists)?.let { "${a.name} (${it})" } }.take(5).toList()
        if (kept.isNotEmpty()) AppLog.d("Library", "Kept as one artist: ${kept.joinToString("; ")}")
        if (found.isNotEmpty()) {
            AppLog.i(
                "Library",
                "${found.size} artists are several artists in one name; shown as their own artists: " +
                    found.values.take(5).joinToString("; ") { c -> "${c.combined.name} → ${(c.parts.map { it.name } + c.unknown).joinToString(" | ")}" },
            )
        }
        combined = found
        combinedIndex = CombinedArtists.Index(artists)
        return found
    }

    @Volatile private var combinedIndex: CombinedArtists.Index? = null

    /**
     * [refs] (a song's artists) as the artists to offer: a name that's several artists in one is replaced by them
     * (issue #359), also when it isn't in the library's artist list (only a song's artist, never an album's).
     */
    suspend fun expandArtists(refs: List<Artist>, server: (suspend (String) -> List<Artist>)? = null): List<Artist> {
        val found = combinedArtists()
        val index = combinedIndex ?: CombinedArtists.Index(dao.artists().map { it.toArtist() }).also { combinedIndex = it }
        val extra = refs.filter { it.id !in found && artist(it.id) == null }
            .mapNotNull { ref -> CombinedArtists.of(ref, index)?.let { ref.id to it } }
        var all = if (extra.isEmpty()) found else found + extra
        // Names the library doesn't have are looked up on the server, once each (remembered until the next sync).
        if (server != null) {
            val wanted = refs.mapNotNull { all[it.id] }.filter { it.unknown.isNotEmpty() }
            if (wanted.isNotEmpty()) {
                val names = wanted.flatMap { it.unknown }.map { normalizeKey(it) to it }.distinctBy { it.first }
                for ((key, name) in names) {
                    if (serverArtists.containsKey(key)) continue
                    serverArtists[key] = runCatching { server(name) }
                        .onFailure { AppLog.d("Library", "Couldn't look up the artist \"$name\" on the server: ${it.message}") }
                        .getOrNull() ?: continue
                }
                val resolved = wanted.associate { c -> c.combined.id to CombinedArtists.withServer(c, serverArtists) }
                resolved.values.filter { it.unknown.isEmpty() || it != all[it.combined.id] }.takeIf { it.isNotEmpty() }?.let { list ->
                    AppLog.d("Library", "Song artists with the server's: ${list.joinToString("; ") { c -> "${c.combined.name} → ${(c.parts.map { it.name } + c.unknown).joinToString(" | ")}" }}")
                }
                all = all + resolved
            }
        }
        if (extra.isNotEmpty()) AppLog.d("Library", "Song artists split: ${extra.joinToString("; ") { (_, c) -> "${c.combined.name} → ${(c.parts.map { it.name } + c.unknown).joinToString(" | ")}" }}")
        return CombinedArtists.expand(refs, all)
    }

    /** Artists the music server has by name ([normalizeKey]), as looked up for joined names. */
    private val serverArtists = java.util.concurrent.ConcurrentHashMap<String, List<Artist>>()

    /** The artist's albums, with those of names it's tagged in together with others (issue #359). */
    suspend fun albumsOf(artist: Artist): List<Album> {
        val also = CombinedArtists.containing(artist, combinedArtists())
        return (listOf(artist) + also)
            .flatMap { a -> dao.albumsOfArtist(a.id, normalizeKey(a.name)) }
            .distinctBy { it.id }
            .map { it.toAlbum() }
            .onlyDownloadedAlbums()
    }

    /**
     * All the artist's songs (issue #1839): what their page counts, plays and downloads. Every song on their releases
     * ([albumsOf]), whoever it names first, in the page's order and as each release has them; then the songs they're
     * credited on elsewhere ([songsCredited], the albums under Appears on). Nothing is left out as a double: a release
     * in two formats has its songs in both.
     */
    suspend fun allSongsOf(artist: Artist): List<Song> {
        val releases = albumsOf(artist)
        val place = releases.withIndex().associate { (i, a) -> albumGroupKey(a.name, a.artist, a.folderId) to i }
        // Every shown copy of the releases: an album that's twice in one library shows as one.
        val placeOf = releases.map { it.id }.chunked(CHUNK).flatMap { dao.shownCopies(it) }
            .associate { it.id to (place[it.groupKey] ?: releases.size) }
        val onReleases = placeOf.keys.chunked(CHUNK).flatMap { dao.songsOfAlbums(it) }.map { it.toSong() }
            .sortedWith(
                compareBy({ placeOf[it.albumId] }, { it.albumId }, { it.disc ?: 1 }, { it.track ?: Int.MAX_VALUE }, { it.title }),
            )
            .onlyDownloadedSongs()
        val all = (onReleases + songsCredited(artist) + songsOf(artist)).distinctBy { it.id }
        AppLog.d("Library", "\"${artist.name}\": ${onReleases.size} songs on ${releases.size} releases, ${all.size - onReleases.size} elsewhere")
        return all
    }

    /**
     * The songs that name the artist first, with those of names it's tagged in together with others (issue #359), on
     * anyone's albums: for radios and popular songs. What their page counts and plays is [allSongsOf].
     */
    suspend fun songsOf(artist: Artist): List<Song> {
        val also = CombinedArtists.containing(artist, combinedArtists())
        return (listOf(artist) + also)
            .flatMap { a -> dao.songsOfArtist(a.id, a.name) }
            .map { it.toSong() }
            .distinctBy { songKey(it) }
            .onlyDownloadedSongs()
    }

    private suspend fun List<Song>.onlyDownloadedSongs(): List<Song> = onlyDownloaded()?.songs(this) ?: this

    /** The songs shown to look for [artist] on, by their id and their name: [isCredited] says which they're on. */
    private suspend fun songsThatMayCredit(artist: Artist): List<Song> =
        dao.songsCrediting(artist.id, listOf(artist.id, normalizeKey(artist.name)).filter { it.isNotEmpty() }.distinct()).map { it.toSong() }

    /**
     * The artist [id] by the songs that credit them, for one with no album of their own (a featured singer, someone on a
     * compilation), who isn't in the library's list of artists: their page opens from the phone too. Null when no song
     * shown names them by that id.
     */
    suspend fun creditedArtist(id: String): Artist? =
        dao.songsCrediting(id, listOf(id)).firstNotNullOfOrNull { song ->
            val named = Credits.decode(song.credits).firstOrNull { it.id == id }?.name
                // The main artist's name is the song's artist text, when that's one name and not "A feat. B".
                ?: song.artist.takeIf { song.artistId == id && creditedNames(it).size == 1 }
            named?.let { Artist(id, it) }
        }

    /**
     * Albums the artist appears on without being the album artist (a feature, a compilation, a split),
     * newest first. Only from the synced library; empty before a sync.
     */
    suspend fun appearsOn(artist: Artist): List<Album> {
        val ownKey = normalizeKey(artist.name)
        val own = albumsOf(artist).map { it.id }.toSet()
        val songs = songsThatMayCredit(artist)
        val ids = appearsOnAlbumIds(songs, artist.id, artist.name) { it in own }
        return ids.mapNotNull { album(it) }
            .distinctBy { it.id }
            .filterNot { it.id in own || it.artistId == artist.id || normalizeKey(it.artist) == ownKey }
            .sortedWith(compareByDescending<Album> { it.year ?: 0 }.thenBy { normalizeKey(it.name) })
            .onlyDownloadedAlbums()
            .also { AppLog.d("Library", "Appears on: ${it.size} albums from ${songs.size} songs checked") }
    }

    /**
     * The songs [artist] is credited on, on others' albums (a feature, a compilation), of what's shown: what their page
     * plays when they have no releases of their own. Ordered by album and track.
     */
    suspend fun songsCredited(artist: Artist): List<Song> {
        val own = albumsOf(artist).map { it.id }.toSet()
        val found = songsThatMayCredit(artist)
        val songs = creditedSongs(found, artist.id, artist.name) { it in own }
            .sortedWith(compareBy<Song>({ it.album }, { it.disc ?: 0 }, { it.track ?: 0 }))
        val shown = onlyDownloaded()?.songs(songs) ?: songs
        AppLog.d("Library", "Songs crediting \"${artist.name}\": ${shown.size} of ${found.size} checked")
        return shown
    }

    suspend fun genres(limit: Int = 60): List<Genre> {
        val only = onlyDownloaded() ?: return dao.genres(limit).map { Genre(it.name, it.songCount) }
        val songs = only.shelf.songs.toList().chunked(CHUNK).flatMap { dao.songsWithGenre(it) }.map { it.toSong() }
        return OnlyDownloaded.genres(songs, limit)
    }

    /** Random songs of what's shown: chosen libraries, shown users, and only downloads when that's on. */
    suspend fun randomSongs(limit: Int): List<Song> {
        val only = onlyDownloaded()
        return dao.randomSongs(if (only != null) 100_000 else limit).map { it.toSong() }
            .let { list -> only?.songs(list)?.take(limit) ?: list }
    }

    /**
     * Whether some of the music on the phone is hidden (beta report 37b60d15): libraries not chosen, or the user in
     * use's own music. Then lists straight from the server must be checked against what's shown.
     */
    suspend fun hidesSome(): Boolean = _ownHidden.value || leavesOutLibraries()

    /** Whose each of the songs [ids] is and which album it's on, of those shown. */
    suspend fun songsBy(ids: Collection<String>): List<SongByRow> = ids.chunked(CHUNK).flatMap { dao.songsBy(it) }

    /** The genre of each of these songs that has one. */
    suspend fun genresOf(ids: Collection<String>): Map<String, String> = ids.chunked(CHUNK).flatMap { dao.genresOf(it) }.associate { it.id to it.genre }

    suspend fun songsOfGenre(genre: String, limit: Int): List<Song> {
        val only = onlyDownloaded()
        return dao.songsOfGenre(genre, if (only != null) 100_000 else limit).map { it.toSong() }.distinctBy { songKey(it) }
            .let { list -> only?.songs(list)?.take(limit) ?: list }
    }

    suspend fun starredSongs(): List<Song> = dao.starredSongs().map { it.toSong() }.distinctBy { songKey(it) }.onlyDownloadedSongs()

    /** The songs you like, the newest liked first. */
    suspend fun likedSongs(): List<Song> = dao.likedSongs().map { it.toSong() }.onlyDownloadedSongs()

    /** A song was liked or not any more, here on the phone. */
    suspend fun setStarred(id: String, starred: Boolean) = change(id) { dao.setStarred(id, starred, if (starred) System.currentTimeMillis() else 0) }

    /** A song or an album got [stars] on the phone; 0 takes them away. */
    suspend fun setStars(id: String, stars: Int) = change(id) {
        dao.setStars(id, stars)
        dao.setAlbumStars(id, stars)
    }

    /** A play of a song that began [at] counted, and was sent to the server. */
    suspend fun played(id: String, at: Long) = change(id) { dao.addPlay(id, at) }

    /** What's known of a song is kept first, so [what] changes that, and lists see it at once. */
    private suspend fun change(id: String, what: suspend () -> Unit) {
        keepFacts()
        what()
        song(id)
    }

    /** Keeps what servers said of songs since the last time ([SongFactsCache]) with the songs the library has. */
    suspend fun keepFacts() {
        val news = SongFactsCache.takeNews()
        if (news.isEmpty()) return
        db.withTransaction { news.forEach { (id, f) -> dao.setFacts(id, f.likedAt, f.addedAt, f.playedAt, f.plays, f.stars) } }
        AppLog.d("Library", "Kept what the server said of ${news.size} songs")
    }

    /** The stars of every rated song and album. */
    suspend fun rated(): Map<String, Int> = dao.rated().associate { it.id to it.stars }

    /** The songs and albums of [ids] that the server says have no stars. */
    suspend fun unrated(ids: Collection<String>): Set<String> = ids.chunked(CHUNK).flatMap { dao.unrated(it) }.toSet()

    // ---- What servers answered (KeptAnswers) ----

    suspend fun answer(kind: String, id: String): AnswerEntity? = dao.answer(kind, id)
    suspend fun answers(kind: AnswerKind): List<AnswerEntity> = dao.answers(kind.key)
    suspend fun answers(kind: AnswerKind, ids: Collection<String>): List<AnswerEntity> = ids.distinct().chunked(CHUNK).flatMap { dao.answersAbout(kind.key, it) }

    /** What answers of [kind] are kept about, those asked for [since] then. */
    suspend fun answerIds(kind: AnswerKind, since: Long = 0): Set<String> = dao.answerIds(kind.key, since).toSet()
    suspend fun deleteAnswers(kind: AnswerKind, ids: Collection<String>) = ids.chunked(CHUNK).forEach { dao.deleteAnswersAbout(kind.key, it) }
    suspend fun deleteAnswers(kind: AnswerKind) = dao.deleteAnswers(kind.key)
    suspend fun putAnswers(answers: List<AnswerEntity>) = dao.putAnswers(answers)

    /** Answers nobody has asked for again since [before] go, but those that last as long as what they're about. */
    suspend fun deleteOldAnswers(before: Long) = dao.deleteOldAnswers(AnswerKind.entries.filter { !it.lasts }.map { it.key }, before)

    /** A server's playlist ([head]) and its [songs], in its order: from the library, or as they are where it doesn't have them. */
    suspend fun putPlaylist(head: AnswerEntity, songs: List<PlaylistSongEntity>) = db.withTransaction {
        dao.putAnswers(listOf(head))
        dao.deletePlaylistSongs(head.id)
        songs.chunked(CHUNK).forEach { dao.putPlaylistSongs(it) }
    }

    suspend fun playlistSongs(id: String): List<PlaylistSongEntity> = dao.playlistSongs(id)

    /** The songs of [ids] the library has, by their id, in a library that's off too. */
    suspend fun anySongs(ids: Collection<String>): Map<String, Song> =
        ids.distinct().chunked(CHUNK).flatMap { dao.anySongs(it) }.associate { it.id to it.toSong() }

    suspend fun deletePlaylist(id: String) = db.withTransaction {
        dao.deleteAnswer(AnswerKind.PLAYLIST.key, id)
        dao.deletePlaylistSongs(id)
    }

    /** How often each song was played, as the server says. */
    suspend fun songPlays(): List<SongPlaysRow> = withContext(Dispatchers.IO) { dao.songPlays() }

    /**
     * Every song shown with only what a card's rules go by: a card of your own looks at them all to pick its songs. With
     * every artist credited on them only when [artists] are asked for, which takes as long as all the rest.
     */
    suspend fun songsForRules(artists: Boolean): List<Song> {
        val all = everyRow({ after -> dao.songsForRules(after, PAGE) }) {
            Song(
                id = it.id, title = it.title, artist = it.artist, album = it.album, albumId = it.albumId, genre = it.genre, year = it.year,
                durationSec = it.durationSec, starred = it.starred, artists = if (artists) Credits.decode(it.credits) else emptyList(),
                suffix = it.suffix,
            )
        }.distinctBy { it.id }
        return onlyDownloaded()?.songs(all) ?: all
    }

    /** The types of file each album's songs have, by the album's id. */
    suspend fun albumFileTypes(): Map<String, Set<String>> =
        withContext(Dispatchers.IO) { dao.albumSuffixes() }.groupBy({ it.albumId }, { it.suffix.lowercase() }).mapValues { it.value.toSet() }

    /** For an album that's another library's copy, the one that stands for it in lists. */
    suspend fun albumCopies(): Map<String, String> = withContext(Dispatchers.IO) { dao.albumCopies() }.associate { it.id to it.albumId }

    suspend fun playlists(): List<Playlist> = dao.playlists().map {
        Playlist(it.id, it.name, it.songCount, it.durationSec, it.coverArt, it.owner, it.comment, it.changed)
    }.let { list ->
        // The other users' ids are only needed (and read) while the user in use's own music is hidden.
        val hidden = _ownHidden.value
        shownPlaylists(list, hidden, if (hidden) dao.sources().mapTo(HashSet()) { it.id } else emptySet())
    }
        .let { list -> onlyDownloaded()?.playlists(list) ?: list }

    /**
     * Playlists fresh from Navidrome ([fetch], the user in use's) stored and returned together with other
     * shown users' playlists. When Navidrome can't be reached, the stored ones; before a first sync, the error.
     */
    suspend fun refreshPlaylists(fetch: suspend () -> List<Playlist>): List<Playlist> {
        runCatching { fetch() }
            .onSuccess { updatePlaylists(it) }
            .onFailure { if (!isSynced) throw it }
        return playlists()
    }

    suspend fun updatePlaylists(playlists: List<Playlist>) {
        db.withTransaction {
            dao.deleteAllPlaylists()
            playlists.chunked(CHUNK).forEach { chunk -> dao.forgetSources(chunk.map { it.id }) }
            dao.putPlaylists(playlists.mapIndexed { i, p ->
                PlaylistEntity(p.id, p.name, p.songCount, p.durationSec, p.coverArt, p.owner, p.comment, p.changed, i)
            })
        }
    }

    /**
     * Every word must appear in the name (accents and case ignored), with or without the spaces punctuation leaves:
     * "Im looking" finds "I'm Looking Through You" (issue #661), see [searchMatches].
     */
    suspend fun search(query: String): SearchResults = withContext(Dispatchers.IO) {
        val terms = normalizeKey(query).split(' ').filter { it.isNotEmpty() }
        if (terms.isEmpty()) return@withContext SearchResults(emptyList(), emptyList(), emptyList())
        val first = terms.maxBy { it.length }
        fun all(key: String) = searchMatches(key, terms)
        val only = onlyDownloaded()
        val albumArtists = dao.searchArtists(first, 200).filter { all(it.sortKey) }.map { it.toArtist() }
            .let { CombinedArtists.withoutCombined(it, combinedArtists()) }
        val found = dao.songsFound(SearchKey.compact(query), first, MOST_FOUND).filter { all(it.searchKey) }
        val artists = rankByName(query, albumArtists + creditedOn(found, first, terms, albumArtists.mapTo(HashSet()) { it.id })) { it.name }
        val albums = dao.searchAlbums(first, 400).filter { all(it.sortKey + " " + it.artistKey) }.map { it.toAlbum() }
        // The best answers first, before the lists are cut: the song called just what was typed, not the first of
        // thousands with those letters somewhere in a word. Only the songs that show are read whole.
        val songs = bestFirst(query, if (only == null) found else found.filter { it.id in only.shelf.songs }, { it.title }) { "${it.artist} ${it.album}" }
            .asSequence().distinctBy { SearchKey.song(it.searchKey) }.take(100).map { it.id }.toList()
        SearchResults(
            artists = (only?.artists(artists) ?: artists).take(30),
            albums = bestFirst(query, only?.albums(albums) ?: albums, { it.name }) { it.artist }.take(40),
            songs = songs(songs),
        )
    }

    /**
     * Artists only credited on songs (featured, or on a compilation) aren't album artists (beta testers #34): those with
     * every one of [terms] in their name, of the songs [found], besides the ones [known]. Of thousands of songs, those
     * with a name that starts with the word looked for ([first]) are read first.
     */
    private suspend fun creditedOn(found: List<SongFoundRow>, first: String, terms: List<String>, known: Set<String>): List<Artist> {
        val crediting = found.filter { row ->
            searchMatches(SearchKey.credited(row.searchKey), terms) ||
                (row.artistId != null && row.artistId !in known && searchMatches(SearchKey.artist(row.searchKey), terms))
        }
        val start = SearchKey.MARK + first
        val ids = crediting.sortedBy { if (start in it.searchKey) 0 else 1 }.take(MOST_CREDITING).map { it.id }
        return Credits.matching(songs(ids), terms, known).map { (ref, _) -> Artist(ref.id, ref.name) }
    }

    // ---- Writing (used by sync) ----

    /** Album id → its cover id, for [app.siansa.covers.CoverVersions] (issue #639). */
    suspend fun albumCovers(): Map<String, String?> = withContext(Dispatchers.IO) { dao.albumCovers().associate { it.id to it.coverArt } }

    suspend fun albumSignatures(): Map<String, String> = dao.albumSignatures().associate { it.id to it.signature }
    suspend fun meta(key: String): String? = dao.meta(key)
    suspend fun putMeta(key: String, value: String) = dao.putMeta(MetaEntity(key, value))

    /** Keeps [id]'s new picture id, so lists ask for the photo the server has now (beta report 95a30366). */
    suspend fun setArtistCover(id: String, coverArt: String) = dao.setArtistCover(id, coverArt)

    suspend fun replaceArtists(artists: List<Artist>) = db.withTransaction {
        combined = null
        serverArtists.clear()
        // Picture ids found by looking artists up (ArtistPhotos) outlive the sync, when the server lists the artist
        // without a version (keptArtistCover).
        val keptCovers = dao.artists().associate { it.id to it.coverArt }
        dao.deleteAllArtists()
        artists.distinctBy { it.id }.map { it.copy(coverArt = keptArtistCover(it.coverArt, keptCovers[it.id])) }.chunked(CHUNK).forEach { chunk ->
            dao.forgetSources(chunk.map { it.id })
            dao.putArtists(chunk.map { it.toEntity() })
        }
    }

    /**
     * The library made anew of what the server just said: whatever else the database had goes in that same change, so the
     * old library is there until the new one is whole. Since when songs are liked stays, as Emby and Jellyfin don't say,
     * and so does what's kept with downloads. Playlists and other users' music stay until they've been read again too
     * ([updatePlaylists], [Guests]).
     */
    suspend fun startOver(artists: List<Artist>, albums: List<Album>, songs: List<Song>) = db.withTransaction {
        val liked = likedDates()
        dao.deleteAllArtists()
        dao.deleteAllAlbums()
        dao.deleteAllSongs()
        dao.deleteAllPlaylistSongs()
        dao.deleteUnusedCredits()
        dao.deleteUnusedTitles()
        dao.deleteAllAnswersBut(listOf(AnswerKind.LYRICS.key, AnswerKind.MEASURES.key))
        replaceArtists(artists)
        putAlbumsAndSongs(albums, emptyList(), emptyList(), emptyList())
        songs.chunked(500).forEach { chunk ->
            dao.forgetSources(chunk.map { it.id })
            putSongs(chunk, liked)
        }
    }

    /** Stores albums and their songs; [replaceSongsOf] are albums whose songs are swapped for [songs]. */
    suspend fun putAlbumsAndSongs(albums: List<Album>, songs: List<Song>, replaceSongsOf: Collection<String>, removedAlbums: Collection<String>) =
        db.withTransaction {
            val liked = likedDates()
            replaceSongsOf.toList().chunked(CHUNK).forEach { deleteSongsOfAlbums(it) }
            removedAlbums.toList().chunked(CHUNK).forEach {
                deleteSongsOfAlbums(it)
                dao.deleteAlbums(it)
            }
            albums.chunked(500).forEach { chunk ->
                dao.forgetSources(chunk.map { it.id })
                putAlbums(chunk)
            }
            songs.chunked(500).forEach { chunk ->
                dao.forgetSources(chunk.map { it.id })
                putSongs(chunk, liked)
            }
        }

    suspend fun replaceAllSongs(songs: List<Song>) = db.withTransaction {
        val liked = likedDates()
        dao.deleteAllSongs()
        dao.deleteUnusedCredits()
        dao.deleteUnusedTitles()
        songs.chunked(500).forEach { chunk ->
            dao.forgetSources(chunk.map { it.id })
            putSongs(chunk, liked)
        }
    }

    /**
     * Songs go into the library with what they're found by, and out with it: who is on their albums, for an artist's
     * songs, and their titles, for plays. [liked] is when the songs liked were, from before they went ([likedDates]).
     */
    private suspend fun putSongs(songs: List<Song>, liked: Map<String, Long> = emptyMap()) {
        dao.putSongs(songs.map { it.toEntity(liked) })
        SongFactsCache.stored(songs.map { it.id })
        dao.putAlbumCredits(albumCredits(songs))
        dao.putSongTitles(songs.flatMap { song -> SongIndex.keysOf(song.title).map { SongTitleEntity(it, song.id) } })
    }

    /**
     * Albums go in with what their pages show besides, when the server's list of them said so. A list can say less than
     * an album's own answer: what that said besides stays, and the list's doesn't count as a new one, so the page still asks.
     */
    private suspend fun putAlbums(albums: List<Album>) {
        dao.putAlbums(albums.map { it.toEntity() })
        val listed = System.currentTimeMillis() - 2 * AnswerKind.ALBUM.freshMs // no longer new
        val said = albums.mapNotNull { album -> album.extra?.let { album.id to it } }
        val before = answers(AnswerKind.ALBUM, said.map { it.first }).associateBy { it.id }
        dao.putAnswers(
            said.map { (id, extra) ->
                val kept = before[id]
                val older = kept?.let { KeptAnswers.valueOf(it, AlbumExtra.serializer()) }
                KeptAnswers.entity(AnswerKind.ALBUM, id, if (older == null) extra else extra.over(older), AlbumExtra.serializer(), maxOf(kept?.at ?: 0, listed))
            },
        )
    }

    /** When the songs liked were. Emby and Jellyfin only say that a song is liked: the day it was liked here stays then. */
    suspend fun likedDates(): Map<String, Long> = dao.likedDates().associate { it.id to it.likedAt }

    private suspend fun deleteSongsOfAlbums(ids: List<String>) {
        dao.deleteTitlesOfAlbums(ids)
        dao.deleteSongsOfAlbums(ids)
        dao.deleteCreditsOfAlbums(ids)
    }

    // ---- Other users' music (issue #141) ----

    /** Which items come from which other user, for sending their requests with that user's login. */
    suspend fun sources(): Map<String, Int> = dao.sources().associate { it.id to it.source }

    /** Which user's library a song or album is from: another user's when it came with their music, else yours. */
    suspend fun userOf(id: String): Int = dao.sourceOf(id) ?: Users.active

    /** Users whose music is in the library besides the user in use's. */
    suspend fun sourceUsers(): List<Int> = dao.sourceUsers()

    /** Removes everything that came from [user]. */
    suspend fun removeSource(user: Int) {
        combined = null
        serverArtists.clear()
        db.withTransaction { deleteEverythingOf(user) }
        recomputePrimaries()
    }

    private suspend fun deleteEverythingOf(user: Int) {
        dao.deleteSongsOfSource(user)
        dao.deleteUnusedCredits()
        dao.deleteUnusedTitles()
        dao.deleteAlbumsOfSource(user)
        dao.deleteArtistsOfSource(user)
        dao.deletePlaylistsOfSource(user)
        dao.deleteSource(user)
    }

    /**
     * Replaces [user]'s music with [music]. Items the library already has from someone else (the same
     * server, so the same song) are left as they are; the rest are stored and listed as [user]'s.
     * Returns how many songs were added.
     */
    suspend fun putSource(user: Int, music: GuestMusic): Int {
        combined = null
        serverArtists.clear()
        val added = db.withTransaction {
            deleteEverythingOf(user)
            suspend fun known(ids: List<String>, query: suspend (List<String>) -> List<String>) =
                ids.distinct().chunked(CHUNK).flatMap { query(it) }.toSet()
            val plan = GuestMusic.plan(
                music,
                knownSongs = known(music.songs.map { it.id }) { dao.knownSongIds(it) },
                // With the songs' own artists and albums (GuestMusic.Plan.links), which may be the user in use's.
                knownAlbums = known(music.albums.map { it.id } + music.songs.mapNotNull { it.albumId }) { dao.knownAlbumIds(it) },
                knownArtists = known(music.artists.map { it.id } + music.songs.flatMap { GuestMusic.songLinks(it) }) { dao.knownArtistIds(it) },
                knownPlaylists = known(music.playlists.map { it.id }) { dao.knownPlaylistIds(it) },
            )
            plan.artists.chunked(CHUNK).forEach { chunk -> dao.putArtists(chunk.map { it.toEntity() }) }
            plan.albums.chunked(500).forEach { putAlbums(it) }
            plan.songs.chunked(500).forEach { putSongs(it) }
            // After the user in use's own playlists.
            dao.putPlaylists(plan.playlists.mapIndexed { i, p ->
                PlaylistEntity(p.id, p.name, p.songCount, p.durationSec, p.coverArt, p.owner, p.comment, p.changed, GUEST_POSITION + user * 10_000 + i)
            })
            plan.ids.chunked(500).forEach { chunk -> dao.putSources(chunk.map { SourceEntity(it, user) }) }
            plan.songs.size
        }
        recomputePrimaries()
        return added
    }

    /**
     * Picks one album per name + album artist + library (the copy with most songs) to stand for the group in
     * lists, among the albums whose library is shown (issue #376). Copies in different libraries stay apart.
     */
    suspend fun recomputePrimaries(): Int = db.withTransaction {
        val rows = dao.albumGroups().filter { it.visible }
        val primaries = rows.groupBy { it.groupKey }.values.map { group -> group.maxBy { it.songCount }.id }
        dao.clearPrimary()
        primaries.chunked(CHUNK).forEach { dao.markPrimary(it) }
        rows.size - primaries.size
    }

    /**
     * Shows the albums, songs and artists of the libraries in [chosen] (all when empty or every one) and hides the
     * rest, at once: every library is on the phone (issue #376). Returns how many copies were merged.
     */
    suspend fun showFolders(chosen: Set<String>): Int {
        val all = folderNames().keys
        val every = chosen.isEmpty() || all.isEmpty() || all.all { it in chosen }
        db.withTransaction {
            if (every) dao.showAllFolders() else dao.showFolders(chosen.toList())
            if (_ownHidden.value) dao.hideOwnAlbums()
        }
        val merged = recomputePrimaries()
        putMeta(META_FOLDERS, if (every) "*" else chosen.sorted().joinToString(","))
        combined = null
        serverArtists.clear()
        refreshStatus()
        bump()
        AppLog.i("Library", if (every) "Showing every library" else "Showing ${chosen.size} of ${all.size} libraries")
        return merged
    }

    /**
     * Hides or shows the user in use's own music at once (issue #427), keeping the libraries chosen in [chosen].
     * Kept across starts; a library sync keeps it hidden.
     */
    suspend fun setOwnHidden(hidden: Boolean, chosen: Set<String>) {
        if (_ownHidden.value == hidden) return
        _ownHidden.value = hidden
        putMeta(META_OWN_HIDDEN, if (hidden) "1" else "0")
        AppLog.i("Library", if (hidden) "Hiding the music of the user in use" else "Showing the music of the user in use again")
        showFolders(chosen)
    }

    /** Whether every Navidrome library is on the phone, so switching one on needs no sync (issue #376). */
    suspend fun keepsEveryLibrary(): Boolean = meta(META_SCOPE) != null

    /** The server's libraries by id, as of the last sync (issue #376). */
    suspend fun folderNames(): Map<String, String> = meta(META_FOLDER_NAMES).orEmpty().lineSequence()
        .mapNotNull { line -> line.split('\t', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
        .toMap()

    suspend fun putFolderNames(folders: List<MusicFolder>) =
        putMeta(META_FOLDER_NAMES, folders.joinToString("\n") { "${it.id}\t${it.name.replace('\n', ' ').replace('\t', ' ')}" })

    /** The server says you like [songs], and no others of the libraries shown (it's asked about those only). */
    suspend fun setLiked(songs: List<Song>) = db.withTransaction {
        keepFacts()
        val dates = likedDates()
        dao.clearStarred()
        songs.forEach { dao.setStarred(it.id, true, SongFactsCache[it.id]?.likedAt?.takeIf { at -> at > 0 } ?: dates[it.id] ?: 0) }
    }

    // ---- The database itself ([DatabaseCare]) ----

    /** What it takes on the phone. */
    fun bytes(): Long = db.bytes()

    /** What's in it, table by table, and what was asked of servers by what it was about ([AnswerKind]). */
    internal fun held(): List<Held> = db.openHelper.readableDatabase.held(apart = mapOf("answers" to "kind"))

    /** Packs it; how many bytes that freed. */
    fun pack(): Long = db.pack()

    // ---- Mapping ----

    private fun songKey(s: Song) = normalizeKey(s.title) + "|" + normalizeKey(s.artist) + "|" + normalizeKey(s.album)

    private fun splitTypes(value: String): List<String> = if (value.isEmpty()) emptyList() else value.split(TYPE_SEPARATOR)

    private fun SongEntity.toSong(): Song {
        SongFactsCache.kept(id, SongFacts(likedAt, addedAt, playedAt, plays, stars))
        return Song(
            id, title, artist, artistId, album, albumId, coverArt, durationSec, track, disc, year, genre,
            trackGain, albumGain, trackPeak, albumPeak, starred, artists = Credits.decode(credits), suffix = suffix,
        )
    }

    private fun Song.toEntity(liked: Map<String, Long>): SongEntity {
        val facts = SongFactsCache[id] ?: SongFacts()
        return SongEntity(
            id, title, artist, artistId, album, albumId, coverArt, durationSec, track, disc, year, genre,
            trackGain, albumGain, trackPeak, albumPeak, starred,
            searchKey = SearchKey.of(title, artist, album, artists),
            credits = Credits.encode(this),
            suffix = suffix, likedAt = facts.likedAt.takeIf { it > 0 || !starred } ?: liked[id] ?: 0,
            addedAt = facts.addedAt, playedAt = facts.playedAt, plays = facts.plays, stars = facts.stars,
        )
    }

    private fun AlbumEntity.toAlbum() = Album(
        id = id, name = name, artist = artist, artistId = artistId, coverArt = coverArt, songCount = songCount,
        durationSec = durationSec, year = year, genre = genre, created = created, playCount = playCount,
        releaseTypes = splitTypes(releaseTypes), isCompilation = isCompilation, folderId = folderId,
        labels = unmarkLabels(labels),
    )

    private fun Album.toEntity() = AlbumEntity(
        id = id, name = name, artist = artist, artistId = artistId, coverArt = coverArt, songCount = songCount,
        durationSec = durationSec, year = year, genre = genre, created = created, playCount = playCount,
        releaseTypes = releaseTypes.joinToString(TYPE_SEPARATOR), isCompilation = isCompilation,
        sortKey = normalizeKey(name), artistKey = normalizeKey(artist),
        // The same album in two libraries (a FLAC and a Dolby Atmos copy) stays two albums (issue #376).
        groupKey = albumGroupKey(name, artist, folderId),
        signature = signature(),
        folderId = folderId,
        labels = markLabels(labels),
        stars = userRating ?: 0,
    )

    private fun ArtistEntity.toArtist() = Artist(id, name, albumCount, coverArt, imageUrl, mbid)
    private fun Artist.toEntity() = ArtistEntity(id, name, albumCount, coverArt, imageUrl, normalizeKey(name), mbid)

    companion object {
        const val META_SYNCED_AT = "syncedAt"
        const val META_LAST_SCAN = "lastScan"
        const val META_FOLDERS = "folders"
        const val META_OWN_HIDDEN = "own_hidden"
        /** Which libraries the phone keeps: every one, as "all:<ids>" (issue #376). */
        const val META_SCOPE = "scope"
        const val META_FOLDER_NAMES = "folderNames"
        private const val GUEST_POSITION = 1_000_000

        /** What decides whether an album's songs need fetching again. Play counts are left out on purpose. */
        fun Album.signature(): String =
            listOf(name, artist, songCount, durationSec, year, created, coverArt, releaseTypes.joinToString(","), isCompilation)
                .joinToString("|")
    }
}

/** Labels as the library keeps them: each between two [LABEL_MARK]s, so a LIKE matches a whole label (#558). */
internal fun markLabels(labels: List<String>): String =
    labels.map { it.trim() }.filter { it.isNotEmpty() && LABEL_MARK !in it }.distinct().joinToString("") { LABEL_MARK + it + LABEL_MARK }

internal fun unmarkLabels(stored: String): List<String> = stored.split(LABEL_MARK).filter { it.isNotBlank() }

/** [text] for a LIKE with ESCAPE '\\': its own % and _ match only themselves ("100% Records"). */
internal fun likeLiteral(text: String): String = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

/** Songs from Navidrome that the phone has (by id), in their order, as the phone's copy; the rest left out. */
internal fun keepKnown(songs: List<Song>, local: Map<String, Song>): List<Song> = songs.mapNotNull { local[it.id] }

/**
 * Only shown users' playlists: with the user in use's own music hidden, their own playlists go too, and only
 * other shown users' ([othersIds], from the sources table) are left. Playlists on this phone are listed apart.
 */
internal fun shownPlaylists(playlists: List<Playlist>, ownHidden: Boolean, othersIds: Set<String>): List<Playlist> =
    if (ownHidden) playlists.filter { it.id in othersIds } else playlists
