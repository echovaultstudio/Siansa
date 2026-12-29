package app.siansa.ui

import app.siansa.data.LATEST_MIX
import app.siansa.data.Mix
import app.siansa.mix.BeatsToday
import app.siansa.mix.MixGenerator
import app.siansa.net.BeatsMixes

/** A mix as Your Library lists it. [tag] is its chip there, and what its line says it is. */
internal data class LibraryMix(
    val key: String,
    val title: String,
    val songs: Int,
    val route: String,
    val face: MixFace?,
    /** What its colours are made from. */
    val colours: String,
    val at: Long,
    val tag: String,
    val today: Boolean,
) {
    val cover: String? get() = face?.covers?.firstOrNull { it.isNotBlank() }
    val subtitle: String get() = "Mix · $tag · $songs songs"
}

/**
 * What a mix's picture in Your Library is made of, so it's the one its own page has: the mix's [id] there, its albums'
 * [covers], and how [home]'s row shows it now, where it's one of Siansa Beats' there. Any other is as its page was last
 * opened from a card ([MixPictures]), else four of its covers.
 */
internal data class MixFace(val id: String, val covers: List<String>, val home: MixPictures.Shown? = null) {
    val shown: MixPictures.Shown? get() = home ?: MixPictures.of(id)

    /** Its page opens with the picture it has here. */
    fun noteForPage() { home?.let { MixPictures.note(id, it.style, it.own, it.named) } }
}

/** How [row] on Home shows a Siansa Beats mix whose own cover is [own]: as [RowChoices] and [BeatsPictures] have it. */
internal fun shownOnHome(row: app.siansa.mix.CardRow, own: String?): MixPictures.Shown {
    val style = row.picture.drawn.shown(beats = own != null)
    return MixPictures.Shown(style, own, named = row.names.shown(row.picture).shown(style) != app.siansa.data.CardNames.UNDER)
}

/** Home's row for a shelf of Siansa Beats' ([app.siansa.data.HomeSection.shelfOf]). */
internal fun rowOfShelf(shelf: String): app.siansa.data.HomeSection = when (shelf) {
    "now" -> app.siansa.data.HomeSection.CAROUSEL
    "daily" -> app.siansa.data.HomeSection.MADE_FOR_YOU
    else -> app.siansa.data.HomeSection.MORE_OF_YOU
}

/** The chips over Your Library's mixes, in their order. */
internal val LIBRARY_MIX_TAGS = listOf("Today", "For now", "Made for you", "More of you", "Vibes", "Earlier")

/**
 * The mixes Your Library lists, the same ones as Home ("Hide
 * phone mixes when siansa beats is on"):
 * - [beatsOn] (Siansa Beats makes Home's mixes): Siansa Beats' mixes as it has them now ([beats]), opened or not, each
 *   under its row's name, and today's Today's mix: Siansa Beats' when it made one (issue #2025), else the phone's. The phone's own earlier mixes aren't
 *   listed (they're kept, and back when the phone makes them again). While Siansa Beats can't be reached ([beats]
 *   null), the ones of its mixes kept here.
 * - else: the phone's own, the newest of each kind (issue #486), and none of Siansa Beats'.
 *
 * [faces]: what a Siansa Beats mix's picture is made of, by its id.
 */
internal fun libraryMixes(kept: List<Mix>, beats: BeatsMixes.Shelves?, beatsOn: Boolean, today: String, faces: Map<String, MixFace> = emptyMap()): List<LibraryMix> {
    val personal = MixGenerator.Personal.entries.map { it.id }.toSet()
    fun ofBeats(m: Mix) = m.selectorId.startsWith("beats-")
    fun own(m: Mix, tag: String) = LibraryMix("mix-${m.id}", m.title, m.songs.size, "mix/${m.id}", MixFace(m.id, app.siansa.data.albumCovers(m.songs, FACE_COVERS)), m.selectorId, m.createdAt, tag, m.date == today)
    // A shown user's Siansa Beats mixes (issue #1624) are theirs, on Home: not in the user in use's Library.
    val newest = kept.filter { BeatsMixes.madeFor(it.selectorId) == null }.groupBy { it.selectorId }.values.mapNotNull { list -> list.maxByOrNull { it.createdAt } }
    if (!beatsOn) return newest.filterNot(::ofBeats).map { own(it, if (it.selectorId in personal) "Made for you" else "Vibes") }
    // Today's mix: Siansa Beats' own when it made one today, else the day's vibe's, the phone's.
    // With neither, Siansa Beats' last one, which Home still shows (its Auto update off, or it can't be reached).
    val todays = (newest.filter { it.selectorId == BeatsToday.KIND && it.date == today }
        .ifEmpty { newest.filter { !ofBeats(it) && it.selectorId !in personal && it.date == today } }
        .ifEmpty { newest.filter { it.selectorId == BeatsToday.KIND } }).map { own(it, "Today") }
    if (beats == null) return todays + newest.filter { ofBeats(it) && it.selectorId != BeatsToday.KIND }.map { own(it, beatsRow(it.selectorId.removePrefix("beats-"))) }
    // As Siansa Beats lists them, the first the newest; Forgotten artists is its artists on Home, not a mix there.
    val theirs = beats.shelves.flatMap { shelf -> shelf.mixes.map { shelf to it } }.filter { it.second.people.isEmpty() }.distinctBy { it.second.id }
    return todays + theirs.mapIndexed { n, (shelf, mix) ->
        LibraryMix("mix-beats-${mix.id}", mix.name, mix.songIds.size, LATEST_MIX + "beats-${mix.id}", faces[mix.id], "beats-${mix.id}",
            beats.askedAt - n, BeatsMixes.title(shelf), today = true)
    }
}

/** The row a Siansa Beats mix of [kind] ("now-2", "repeat") is in on Home. */
internal fun beatsRow(kind: String): String = when {
    kind.startsWith("now-") -> "For now"
    kind.startsWith("daily-") -> "Made for you"
    else -> "More of you"
}

/** The most covers a mix's picture is made of, as on its page ([MixPagePicture]). */
internal const val FACE_COVERS = 6

/** Covers of songs the phone's library doesn't have yet, asked of the server once while the app runs: by song id. */
private val serverCovers = java.util.concurrent.ConcurrentHashMap<String, String>()

/**
 * A cover for song [id] from the server ([ask]) when the phone's copy of the library has none of a mix's songs, kept for
 * the next time Your Library is built; null offline or when the server has none. The picture itself is kept by the
 * picture cache once shown.
 */
internal suspend fun serverCover(id: String, offline: Boolean, ask: suspend () -> String?): String? {
    serverCovers[id]?.let { return it }
    if (offline) return null
    val cover = try { ask() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }?.takeIf { it.isNotBlank() }
    if (cover != null) serverCovers[id] = cover
    else app.siansa.log.AppLog.d("Library", "No cover for a mix from the server (song $id)")
    return cover
}
