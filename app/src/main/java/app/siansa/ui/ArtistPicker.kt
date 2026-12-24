package app.siansa.ui


import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.siansa.AppGraph
import app.siansa.data.Artist
import app.siansa.data.picture
import app.siansa.data.Song
import app.siansa.data.Album
import app.siansa.data.ArtistRef
import app.siansa.data.creditedNames
import app.siansa.data.normalizeKey
import app.siansa.data.splitArtists
import app.siansa.log.AppLog
import kotlinx.coroutines.launch


/**
 * Opening "the artist" of a song. A song with several artists shows a small chooser with each artist's
 * photo in a circle; a song with one artist goes straight to that artist.
 *
 * Returns a function to call with the song; [beforeOpen] runs just before navigating (e.g. to close the player), and
 * [onNone] when no artist is found.
 *
 * The lookup runs in the caller's composition, so a caller that goes away while it runs (a card closed first) cancels
 * it: close such a caller in [beforeOpen], not before calling (issue #1786).
 */
@Composable
fun rememberArtistOpener(beforeOpen: () -> Unit = {}, onNone: () -> Unit = {}): (Song) -> Unit {
    val graph = LocalGraph.current
    val open = rememberArtistsOpener(beforeOpen, onNone)
    return { song: Song -> open { artistsOf(graph, song) } }
}

/**
 * Opens one of the artists [find] returns: straight to it when there's one, with the chooser when there are
 * several (a song's artists, or the artists a combined album artist names, issue #359).
 */
@Composable
fun rememberArtistsOpener(beforeOpen: () -> Unit = {}, onNone: () -> Unit = {}): (find: suspend () -> List<Artist>) -> Unit {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var choices by remember { mutableStateOf<List<Artist>>(emptyList()) }

    fun go(artist: Artist) {
        choices = emptyList()
        beforeOpen()
        nav.navigate("artist/${artist.id}")
    }

    if (choices.size > 1) {
        Dialog(onDismissRequest = { choices = emptyList() }) {
            Surface(shape = RoundedCornerShape(Corner.Card), tonalElevation = 6.dp) {
                Column(Modifier.padding(vertical = Space.Page)) {
                    Text(
                        "Choose artist",
                        style = TextStyles.Heading,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Small),
                    )
                    choices.forEach { artist ->
                        Row(
                            Modifier.fillMaxWidth().clickable { go(artist) }.padding(horizontal = Space.Page, vertical = Space.Small),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtistCircle(artist, Modifier.size(48.dp))
                            Spacer(Modifier.width(Space.Medium))
                            Text(artist.name, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    return { find: suspend () -> List<Artist> ->
        scope.launch {
            val artists = find()
            // Navigation and screen state only on the main thread, whatever thread the lookup ended on.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                when {
                    artists.size > 1 -> choices = artists
                    artists.size == 1 -> go(artists.first())
                    else -> {
                        AppLog.w("Artist", "No artist found to open")
                        onNone()
                    }
                }
            }
        }
    }
}

/** A small round artist photo: Navidrome's artist image through its cover endpoint (issue #206). */
@Composable
fun ArtistCircle(artist: Artist, modifier: Modifier) {
    Cover(artist.picture, 150, modifier, CircleShape)
}

/** The artist with [id], or the artists it names when it's several artists in one name (issue #359). */
internal suspend fun artistsNamedBy(graph: AppGraph, id: String, name: String): List<Artist> =
    graph.library.expandArtists(listOf(graph.library.artist(id) ?: Artist(id, name)), serverArtistsNamed(graph))

/**
 * Every artist of [album] (an album by "Fred again.. • LATIN MAFIA" opened only Fred again..): the
 * server's list of album artists ([serverArtists]) when it has more than one, else the artists in its shown name split
 * where names are joined, else its one artist ([artistsNamedBy]). As artists in the library where possible.
 */
internal suspend fun albumArtistsOf(graph: AppGraph, album: Album, serverArtists: List<ArtistRef>, artistId: String): List<Artist> {
    if (serverArtists.size > 1) {
        val found = graph.library.expandArtists(serverArtists.map { ref -> graph.library.artist(ref.id) ?: Artist(ref.id, ref.name) }, serverArtistsNamed(graph))
        AppLog.d("Artist", "Album ${album.id}: ${found.size} artists from the server's list")
        if (found.size > 1) return found
    }
    val known = graph.library.artists().map { normalizeKey(it.name) }.toSet()
    val byName = splitArtists(album.artist) { normalizeKey(it) in known }
        .mapNotNull { graph.library.artistByName(it) }
        .distinctBy { it.id }
    if (byName.size > 1) return byName
    return artistsNamedBy(graph, artistId, album.artist)
}

/**
 * Who is on [song] as the library has it: its list of artists, or its main artist alone when it has none
 * ([app.siansa.data.Credits.encode]) and its artist text names nobody else. [main] is that artist's name in the library,
 * for one whose own name reads as several ("Chase & Status"). Empty when several are named without saying who they are.
 */
internal fun artistsHere(song: Song, main: String?): List<ArtistRef> {
    if (song.artists.isNotEmpty()) return song.artists
    val id = song.artistId ?: return emptyList()
    val alone = creditedNames(song.artist).size == 1 || (main != null && normalizeKey(main) == normalizeKey(song.artist))
    return if (alone) listOf(ArtistRef(id, main ?: song.artist)) else emptyList()
}

/** Every artist on the song, as artists in the library where possible. */
private suspend fun artistsOf(graph: AppGraph, song: Song): List<Artist> {
    // The phone's own copy of the song knows who is on it, so their page opens at once, without a connection too.
    val here = song.artists.ifEmpty {
        graph.library.song(song.id)?.let { own -> artistsHere(own, own.artistId?.let { graph.library.artist(it) }?.name) }.orEmpty()
    }
    // Else Navidrome is asked: its list has every artist tag, also when the name shown is only the main artist
    // ("Fred again.." on a song with Skrillex).
    val refs = here.ifEmpty {
        runCatching { graph.source.song(song.id).artists }
            .onFailure { AppLog.w("Artist", "Couldn't load the artists of ${song.id}: ${it.message}") }
            .getOrDefault(emptyList())
    }
    // A name that's several artists in one (tagged without the server's separator) offers each of them (issue #359).
    val found = graph.library.expandArtists(refs.map { ref -> graph.library.artist(ref.id) ?: Artist(ref.id, ref.name) }, serverArtistsNamed(graph))
    AppLog.d("Artist", "Song ${song.id}: ${found.size} artists from ${if (here.isEmpty()) "Navidrome's list" else "the phone"}")
    if (found.isNotEmpty()) return found

    // No list from Navidrome (older servers, offline): split the name, keeping library artists whose
    // name has a join in it ("Chase & Status") whole, and look each part up.
    val known = graph.library.artists().map { normalizeKey(it.name) }.toSet()
    val byName = splitArtists(song.artist) { normalizeKey(it) in known }
        .mapNotNull { graph.library.artistByName(it) }
        .distinctBy { it.id }
    if (byName.size > 1) return byName
    val single = song.artistId?.let { graph.library.artist(it) ?: Artist(it, song.artist) }
    return graph.library.expandArtists(listOfNotNull(single ?: byName.firstOrNull()), serverArtistsNamed(graph))
}

/** The music server's artists named exactly [name] (by its search), for parts of a joined name the library lacks. */
private fun serverArtistsNamed(graph: AppGraph): suspend (String) -> List<Artist> = { name ->
    val key = normalizeKey(name)
    graph.source.search(name).artists.filter { normalizeKey(it.name) == key }
}
