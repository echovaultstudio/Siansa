package app.siansa.data

import app.siansa.data.db.AlbumCreditEntity

/**
 * Between the names in a song's artist credit: "A feat. B", "A, B & C", "A ft B", "A vs. B", "A / B", "A; B", and
 * "A • B", how Navidrome joins several artists by default (issue #504).
 */
private val CREDIT_SEPARATORS = Regex(
    "\\s*(?:,|;|/|•|&|\\+|\\bfeat\\b\\.?|\\bft\\b\\.?|\\bfeaturing\\b|\\bvs\\b\\.?)\\s*",
    RegexOption.IGNORE_CASE,
)

/** The artists named in a song's artist text, normalised: the whole text and each name in it. */
fun creditedNames(artistText: String): Set<String> {
    val whole = normalizeKey(artistText)
    val parts = artistText.split(CREDIT_SEPARATORS).map { normalizeKey(it) }
    return (parts + whole).filter { it.isNotEmpty() }.toSet()
}

/** Whether the artist ([artistId], [name]) is credited on [song]: as its artist, one of its artists, or by name. */
fun isCredited(song: Song, artistId: String, name: String): Boolean {
    if (song.artistId == artistId || song.artists.any { it.id == artistId }) return true
    val key = normalizeKey(name)
    return key.isNotEmpty() && key in creditedNames(song.artist)
}

/**
 * What a song is found by when one of its artists is looked for: the ids of the [artists] on it and the names in its
 * artist text ([artistText]), all that [isCredited] goes by besides its main artist.
 */
fun creditedAs(artistText: String, artists: List<ArtistRef>): Set<String> =
    artists.mapNotNullTo(LinkedHashSet()) { ref -> ref.id.takeIf { it.isNotBlank() } } + creditedNames(artistText)

/** Who is on which album, as the [songs] on it say ([AlbumCreditEntity]). Songs on no album are left out. */
internal fun albumCredits(songs: List<Song>): List<AlbumCreditEntity> =
    songs.filter { it.albumId != null }.distinctBy { Triple(it.albumId, it.artist, it.artists) }
        .flatMap { song -> creditedAs(song.artist, song.artists).map { AlbumCreditEntity(it, song.albumId!!) } }
        .distinct()

/**
 * The albums (ids, in the order first met) that the artist is credited on without being their album
 * artist: the "Appears on" of their page. [isOwnAlbum] says whether an album id is one of the artist's own.
 */
fun appearsOnAlbumIds(songs: List<Song>, artistId: String, name: String, isOwnAlbum: (String) -> Boolean): List<String> =
    songs.asSequence()
        .filter { isCredited(it, artistId, name) }
        .mapNotNull { it.albumId }
        .distinct()
        .filterNot(isOwnAlbum)
        .toList()

/**
 * The songs the artist is credited on, on albums that aren't their own ([isOwnAlbum]), in the order given: what an
 * artist with no releases of their own has to play. The same rule as [appearsOnAlbumIds].
 */
fun creditedSongs(songs: List<Song>, artistId: String, name: String, isOwnAlbum: (String) -> Boolean): List<Song> =
    songs.filter { isCredited(it, artistId, name) && it.albumId?.let(isOwnAlbum) != true }.distinctBy { it.id }
