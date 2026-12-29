package app.siansa.ui

import kotlinx.coroutines.CancellationException
import app.siansa.log.AppLog
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.Playlist
import app.siansa.data.SearchResults
import app.siansa.data.picture
import app.siansa.data.toPlaylist
import app.siansa.mix.PinnedCard
import app.siansa.mix.PinnedPage
import app.siansa.mix.holdsPage
import kotlinx.coroutines.launch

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

/** Arrange Home › Create a card › Something from your library: what's picked goes on Home as a card of its own, first there. */
@Composable
fun CardPagePickerScreen(nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val launcher = rememberPlayLauncher()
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
    var adding by androidx.compose.runtime.remember { mutableStateOf(false) }
    Screen(title = "From your library", nav = nav) { padding ->
        CardPageChoices(query, { query = it }, choices.valueOrNull(), { route -> cards.orEmpty().any { it.holdsPage(route) } },
            Modifier.padding(top = padding.calculateTopPadding()), contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Section))) { pin ->
            val card = PinnedCard.ofPage(pin.route, pin.title, pin.cover)
            if (card == null || adding) return@CardPageChoices
            adding = true
            scope.launch {
                if (cardSaved(launcher::notify) { graph.pinnedCards.addFirst(card) }) {
                    launcher.notify("Pinned to Home as a card")
                    nav.back()
                } else {
                    adding = false
                }
            }
        }
    }
}

/** The picker's search field and its lines; one that's a card already ([onHome]) says so, and isn't added twice. */
@Composable
internal fun CardPageChoices(
    query: String, onQuery: (String) -> Unit, choices: List<PageChoice>?, onHome: (String) -> Boolean, modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(bottom = Space.Section), onPick: (PagePin) -> Unit,
) {
    LazyColumn(modifier.fillMaxSize().testTag("cardPages"), contentPadding = contentPadding) {
        item(key = "search") {
            OutlinedTextField(
                query, onQuery, singleLine = true, shape = FieldShape.Line,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text("Find in your library") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Small).testTag("cardPageSearch"),
            )
        }
        if (choices != null && choices.isEmpty()) item(key = "none") {
            Text("Nothing found.", style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Space.Page))
        }
        items(choices.orEmpty(), key = { it.pin.route }) { choice ->
            val there = onHome(choice.pin.route)
            MediaRow(choice.pin.title, if (there) "On Home as a card" else choice.line, choice.pin.cover, { if (!there) onPick(choice.pin) }, choice.round, choice.colors)
        }
    }
}
