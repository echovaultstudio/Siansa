package app.siansa.ui

import app.siansa.data.LATEST_MIX
import app.siansa.data.Mix
import app.siansa.data.cover
import app.siansa.mix.MixGenerator
import app.siansa.net.BeatsMixes

/** A mix as Your Library lists it. [tag] is its chip there, and what its line says it is. */
internal data class LibraryMix(
    val key: String,
    val title: String,
    val songs: Int,
    val route: String,
    val cover: String?,
    /** What its colours are made from. */
    val colours: String,
    val at: Long,
    val tag: String,
    val today: Boolean,
) {
    val subtitle: String get() = "Mix · $tag · $songs songs"
}

/** The chips over Your Library's mixes, in their order. */
internal val LIBRARY_MIX_TAGS = listOf("Today", "For now", "Made for you", "More of you", "Vibes", "Earlier")

/**
 * The mixes Your Library lists, the same ones as Home (the owner, 1 Dec: "I have my settings set to show siansa beats
 * mixes. But when I go to my library mixes it shows the vibes mixes and doesn't show the more of you mixes"; "Hide
 * phone mixes when siansa beats is on"):
 * - [beatsOn] (Siansa Beats makes Home's mixes): Siansa Beats' mixes as it has them now ([beats]), opened or not, each
 *   under its row's name, and today's Today's mix, which is still the phone's. The phone's own earlier mixes aren't
 *   listed (they're kept, and back when the phone makes them again). While Siansa Beats can't be reached ([beats]
 *   null), the ones of its mixes kept here.
 * - else: the phone's own, the newest of each kind (issue #486), and none of Siansa Beats'.
 *
 * [covers]: a Siansa Beats mix's cover, by its id.
 */
internal fun libraryMixes(kept: List<Mix>, beats: BeatsMixes.Shelves?, beatsOn: Boolean, today: String, covers: Map<String, String?> = emptyMap()): List<LibraryMix> {
    val personal = MixGenerator.Personal.entries.map { it.id }.toSet()
    fun ofBeats(m: Mix) = m.selectorId.startsWith("beats-")
    fun own(m: Mix, tag: String) = LibraryMix("mix-${m.id}", m.title, m.songs.size, "mix/${m.id}", firstCover(m.songs.take(COVER_LOOK).map { it.cover }), m.selectorId, m.createdAt, tag, m.date == today)
    // A shown user's Siansa Beats mixes (issue #1624) are theirs, on Home: not in the user in use's Library.
    val newest = kept.filter { BeatsMixes.madeFor(it.selectorId) == null }.groupBy { it.selectorId }.values.mapNotNull { list -> list.maxByOrNull { it.createdAt } }
    if (!beatsOn) return newest.filterNot(::ofBeats).map { own(it, if (it.selectorId in personal) "Made for you" else "Vibes") }
    // Today's mix: the day's vibe's, the phone's own beside Siansa Beats' (the owner, 26 Nov).
    val todays = newest.filter { !ofBeats(it) && it.selectorId !in personal && it.date == today }.map { own(it, "Today") }
    if (beats == null) return todays + newest.filter(::ofBeats).map { own(it, beatsRow(it.selectorId.removePrefix("beats-"))) }
    // As Siansa Beats lists them, the first the newest; Forgotten artists is its artists on Home, not a mix there.
    val theirs = beats.shelves.flatMap { shelf -> shelf.mixes.map { shelf to it } }.filter { it.second.people.isEmpty() }.distinctBy { it.second.id }
    return todays + theirs.mapIndexed { n, (shelf, mix) ->
        LibraryMix("mix-beats-${mix.id}", mix.name, mix.songIds.size, LATEST_MIX + "beats-${mix.id}", covers[mix.id], "beats-${mix.id}",
            beats.askedAt - n, BeatsMixes.title(shelf), today = true)
    }
}

/** The row a Siansa Beats mix of [kind] ("now-2", "repeat") is in on Home. */
internal fun beatsRow(kind: String): String = when {
    kind.startsWith("now-") -> "For now"
    kind.startsWith("daily-") -> "Made for you"
    else -> "More of you"
}

/** Songs of a mix looked at for its cover in Your Library. */
internal const val COVER_LOOK = 12

/**
 * A mix's cover in Your Library: the first of its songs' that has one (the owner, 1 Dec: "Not all mixes show a cover":
 * its first song alone was looked at, and a song without one, or not in the library yet, left the mix without).
 */
internal fun firstCover(covers: List<String?>): String? = covers.firstOrNull { !it.isNullOrBlank() }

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
