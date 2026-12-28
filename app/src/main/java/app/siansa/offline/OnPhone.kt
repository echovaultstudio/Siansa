package app.siansa.offline

import app.siansa.data.Book
import app.siansa.data.Mix
import app.siansa.data.Song
import app.siansa.data.normalizeKey
import app.siansa.mix.RangeData
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.net.BeatsMixes

/*
 * What "Only downloaded music" leaves of the things that hold songs but aren't the library's own lists: mixes, Your
 * listening and On this day, books. The shelf is what's on the phone while it's on, null while it's off (all stays as
 * it is). Only what's shown is narrowed: what's kept stays whole, so all of it is back once it's switched off.
 */

/** Those of [songs] on the phone. */
fun OfflineShelf?.keep(songs: List<Song>): List<Song> = if (this == null) songs else songs.filter { it.id in this.songs }

/** [mix] with its songs on the phone; null when it has none there. */
fun OfflineShelf?.keep(mix: Mix): Mix? {
    if (this == null) return mix
    val here = keep(mix.songs)
    return if (here.size == mix.songs.size) mix.takeIf { here.isNotEmpty() } else if (here.isEmpty()) null else mix.copy(songs = here)
}

/** Siansa Beats' mixes with their songs on the phone; one with none, and a shelf without mixes, are left out. */
fun OfflineShelf?.keep(shelves: BeatsMixes.Shelves): BeatsMixes.Shelves {
    if (this == null) return shelves
    return shelves.copy(shelves = shelves.shelves.map { shelf ->
        shelf.copy(mixes = shelf.mixes.map { m -> m.copy(songIds = m.songIds.filter { it in songs }) }.filter { it.songIds.isNotEmpty() })
    }.filter { it.mixes.isNotEmpty() })
}

/** A look back list with its songs on the phone, each with its plays; null when it has none there. */
fun OfflineShelf?.keep(list: TimeCardList): TimeCardList? {
    if (this == null) return list
    val here = list.songIds.indices.filter { list.songIds[it] in songs }
    if (here.isEmpty()) return null
    return list.copy(
        songIds = here.map { list.songIds[it] },
        plays = if (list.plays.size == list.songIds.size) here.map { list.plays[it] } else emptyList(),
        artists = list.artists.filter { it.id in artists },
    )
}

/** Your listening and On this day with only what's on the phone. */
fun OfflineShelf?.keep(card: TimeCard): TimeCard {
    if (this == null) return card
    return card.copy(
        lists = card.lists.mapNotNull { keep(it) },
        // A time without any of its songs here has no genres to show either.
        ranges = card.ranges.map { r -> keep(r) },
    )
}

private fun OfflineShelf.keep(r: RangeData): RangeData {
    val list = r.songs?.let { keep(it) }
    return r.copy(songs = list, artists = r.artists.filter { it.id in artists }, genres = if (list == null) emptyList() else r.genres)
}

/** The downloaded books, or podcasts, that are known by name, with every word of [query] in their title or author. */
fun List<DownloadedBook>.shownBooks(podcasts: Boolean? = null, query: String = ""): List<Book> {
    val words = normalizeKey(query).split(' ').filter { it.isNotEmpty() }
    return mapNotNull { it.book }.filter { b ->
        val name = normalizeKey("${b.title} ${b.author}")
        (podcasts == null || b.podcast == podcasts) && words.all { it in name }
    }
}
