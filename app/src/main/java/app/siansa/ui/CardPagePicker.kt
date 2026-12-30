package app.siansa.ui

import kotlinx.coroutines.CancellationException
import app.siansa.log.AppLog
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.Playlist
import app.siansa.data.SearchResults
import app.siansa.data.picture
import app.siansa.data.toPlaylist
import app.siansa.mix.PinnedPage
import app.siansa.mix.holdsPage

/** Something to make a card of: the page it's pinned as, and how its line shows it. */
internal data class PageChoice(val pin: PagePin, val line: String, val round: Boolean = false, val colors: Pair<Color, Color>? = null)

/** What's there to pick before anything is typed: your favourites, then your playlists. */
internal fun firstChoices(playlists: List<Playlist>): List<PageChoice> = listOf(
    PageChoice(PagePin(PinnedPage.LIKED_ROUTE, "Liked songs", null), "Every song with a heart", colors = LikedGradient),
    PageChoice(PagePin(PinnedPage.ALBUMS_ROUTE, "Favourite albums", null), "Every album with a heart", colors = LikedGradient),
    PageChoice(PagePin(PinnedPage.ARTISTS_ROUTE, "Favourite artists", null), "Every artist with a heart", colors = LikedGradient),
) + playlists.map(::choiceOf)

/** What [query] finds: playlists by their names, then the artists and albums the library's search has. */
internal fun foundChoices(query: String, playlists: List<Playlist>, found: SearchResults): List<PageChoice> {
    val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    return playlists.filter { p -> words.all { it in p.name.lowercase() } }.map(::choiceOf) +
        found.artists.map { PageChoice(PagePin("artist/${it.id}", it.name, it.picture), "Artist", round = true) } +
        found.albums.map { PageChoice(PagePin("album/${it.id}", it.name, it.coverArt), "Album · ${it.artist}") }
}

private fun choiceOf(p: Playlist) = PageChoice(PagePin("playlist/${p.id}", p.name, p.coverArt), "Playlist · ${songsWord(p.songCount)}")

/** The page a card is pinned to ([picked], null while there's none), or the search for one: your favourites and playlists first. */
@Composable
internal fun PinBox(picked: PagePin?, onPick: (PagePin?) -> Unit) {
    val graph = LocalGraph.current
    var query by rememberSaveable { mutableStateOf("") }
    val cards by graph.pinnedCards.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.pinnedCards.all() }
    val playlists by loadState("card-page-playlists") {
        // Without the server the phone's own are still there to pick.
        val ofServer = graph.library.playlists().ifEmpty {
            try {
                graph.source.playlists()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Cards", "The server's playlists couldn't be read: ${e.message}")
                emptyList()
            }
        }
        ofServer + graph.localPlaylists.all().map { it.toPlaylist() }
    }
    val choices by loadState(query to playlists) {
        val lists = playlists.valueOrNull().orEmpty()
        if (query.isBlank()) firstChoices(lists) else foundChoices(query, lists, graph.library.search(query))
    }
    // The last answer stays while the next is looked for.
    var shown by remember { mutableStateOf<List<PageChoice>?>(null) }
    LaunchedEffect(choices) { choices.valueOrNull()?.let { shown = it } }
    BuilderBox(Modifier.testTag("pinBox")) {
        Column(Modifier.padding(vertical = Space.Small)) {
            if (picked != null) MediaRow(picked.title, "Tap to change", picked.cover, { onPick(null) }, colors = LikedGradient.takeIf { picked.cover == null })
            else CardPageChoices(query, { query = it }, shown, { route -> cards.orEmpty().any { it.holdsPage(route) } }) { onPick(it) }
        }
    }
}

/** The search field and the first of what it finds; one that's a card already ([onHome]) says so, and isn't added twice. */
@Composable
internal fun CardPageChoices(query: String, onQuery: (String) -> Unit, choices: List<PageChoice>?, onHome: (String) -> Boolean, onPick: (PagePin) -> Unit) {
    BuilderSearch(query, "Playlist, album, artist", "cardPageSearch", onQuery)
    if (choices?.isEmpty() == true) Hint("Nothing found.", Modifier.padding(horizontal = Space.Page))
    var most by remember(query) { mutableIntStateOf(FOUND_MOST) }
    choices?.take(most)?.forEach { choice ->
        key(choice.pin.route) {
            val there = onHome(choice.pin.route)
            MediaRow(choice.pin.title, if (there) "On Home" else choice.line, choice.pin.cover, { if (!there) onPick(choice.pin) }, choice.round, choice.colors)
        }
    }
    if (choices != null && choices.size > most) MoreFound { most += FOUND_MOST }
}
