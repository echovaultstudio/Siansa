package app.siansa.data

/** Songs without a track number sort last on their disc. */
private val AS_ON_THE_RELEASE = compareBy<Song>({ it.disc ?: 1 }, { it.track ?: Int.MAX_VALUE }, { it.title })

/**
 * The songs on [releases], in that order and as each release has them, every song once (issue #1839): what an artist's
 * page counts and plays. [songs] are those of every copy of the releases, and [albums] those copies by id.
 *
 * Whoever a song names first, it counts: it's on the artist's release. Two songs with one title on a release are two
 * songs, told apart by disc and track, as on the release's own page. The same release in two libraries (a FLAC and a
 * Dolby Atmos copy) is the same songs: they count once. Of such copies, a song in [preferred] is the one kept.
 */
internal fun songsOnReleases(releases: List<Album>, albums: Map<String, Album>, songs: List<Song>, preferred: Set<String> = emptySet()): List<Song> {
    val place = releases.withIndex().associate { (i, a) -> albumGroupKey(a.name, a.artist, a.folderId) to i }
    fun placeOf(song: Song): Int = albums[song.albumId]?.let { place[albumGroupKey(it.name, it.artist, it.folderId)] } ?: Int.MAX_VALUE
    return songs
        .filter { it.albumId in albums }
        .sortedWith(compareBy({ it.id !in preferred }, { placeOf(it) }))
        .distinctBy { song ->
            val album = albums.getValue(song.albumId!!)
            listOf(
                albumGroupKey(album.name, album.artist, folderId = null),
                song.disc ?: 1,
                song.track?.toString() ?: "d${song.durationSec / 3}",
                normalizeKey(song.title),
            )
        }
        .sortedWith(compareBy<Song> { placeOf(it) }.then(AS_ON_THE_RELEASE))
}
