package app.siansa.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.Album
import app.siansa.data.Song
import app.siansa.data.cover
import app.siansa.mix.CardContent
import app.siansa.mix.CardContents
import app.siansa.mix.CardSource
import app.siansa.mix.PinnedCard
import kotlinx.coroutines.launch

/**
 * A custom card on Home (issue #622), in the card type its row has ([PinnedCard.homeRow]). Its title opens the card's
 * page with every song.
 */
@Composable
fun PinnedCardSection(nav: NavController, card: PinnedCard, aiDown: String?) {
    // Siansa Beats' mixes you picked.
    if (card.source == CardSource.BEATS) {
        BeatsCardRow(nav, card)
        return
    }
    val graph = LocalGraph.current
    val version by graph.library.version.collectAsStateWithLifecycle()
    // A card by sound needs AudioMuse; while it can't be reached the card says so instead of trying.
    val blocked = if (card.source == CardSource.SOUND) aiDown else null
    // Starts with what the card showed last: back on Home it's there at once.
    val content by seenLoadState("pinned-${card.id}", "pinned-${card.id}-${card.contentKey}-$version-$blocked") {
        if (blocked != null) throw IllegalStateException(blocked) else graph.pinnedCards.content(card)
    }
    val open = { nav.navigate("pinned/${card.id}") }
    fun play(songs: List<Song>, from: Int = 0, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        graph.player.play(songs, startIndex = from, shuffle = shuffle)
    }

    when (val load = content) {
        is Load.Loading -> Unit  // The card appears once its songs are in, like Home's other rows.
        is Load.Err -> {
            // Your own card: when it can't show, say why, so it isn't a mystery (AudioMuse down, library not synced).
            SectionTitle(card.title)
            Text(
                load.message,
                style = TextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.Page).testTag("pinnedProblem"),
            )
        }
        is Load.Ok -> if (!load.value.isEmpty) PinnedCardLook(card, load.value, open, ::play, nav)
        else {
            SectionTitle(card.title)
            Text(
                if (card.contents.fromBooks) "Nothing here yet." else "No songs match yet. Change the card in Settings › Home › Cards.",
                style = TextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.Page).testTag("pinnedProblem"),
            )
        }
    }
}

@Composable
private fun PinnedCardLook(card: PinnedCard, content: CardContent, open: () -> Unit, play: (List<Song>, Int, Boolean) -> Unit, nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val look = card.homeLook
    // Albums, songs, books or episodes with their details beside them, and more to do with each when held (issue #782).
    if (look == app.siansa.data.HomeLook.LIST) {
        ListCard(nav, card, content, open)
        return
    }
    // As any row of Home in that card type:
    // its songs, albums, books or episodes as the row's cards, with every choice the row's cog has.
    val songs = content.songs
    if (card.contents.fromBooks) {
        // Each is its own, with how far along you are; there's no Play for all of them.
        HomeLookRow(look, "pinned-${card.id}", card.title, rememberCoverRowActions(nav, card, content).map(::itemOf), openAll = open)
        return
    }
    val items = pinnedItems(card, content, { i -> play(songs, i, false) }) { nav.navigate("album/$it") }
    val variant = variantOf(look)
    val slim = variant == app.siansa.data.LookVariant.WIDE
    // A hero and a slim card are the card's own: its name and how many songs, with a Play for all of them.
    if (look == app.siansa.data.HomeLook.BANNER || slim) {
        val itself = HomeItem("pinned-${card.id}", card.title, listOfNotNull(countText(card, songs), card.detail).joinToString(" · ").takeIf { LocalCardLines.current }.orEmpty(),
            items.firstOrNull()?.coverArt, tileColors(card.id), open = open, songs = songs)
        val player by graph.player.state.collectAsStateWithLifecycle()
        val under = heroLines(card, content, items.take(variant?.rowsUnder ?: 0), player.current, player.isPlaying, graph.player::togglePlay,
            { album -> scope.launch { graph.player.play(graph.library.songsOf(album)) } }) { i -> play(songs, i, false) }
        val playback = rememberRowPlayback(listOf(itself) + under)
        val start = if (songs.isEmpty()) null else ({ playback.press(itself) { play(songs, 0, false) } })
        if (slim) SlimCard(itself, Modifier.padding(start = Space.Page, end = Space.Page, top = bareGap()), start, playback.playing(itself))
        else HomeHero("Your card", itself, start, playback.playing(itself), under, playback, open)
        return
    }
    HomeLookRow(look, "pinned-${card.id}", card.title, items, openAll = open, play = { play(songs, 0, false) }, songs = songs, gridSize = card.homeRow.gridSize)
}

/**
 * A card's songs or albums as a row's cards: an album card's albums (and an old Album row card's, its songs' albums),
 * each opening its album ([openAlbum]); else its songs, each playing the card from there ([playFrom]).
 */
internal fun pinnedItems(card: PinnedCard, content: CardContent, playFrom: (Int) -> Unit, openAlbum: (String) -> Unit): List<HomeItem> =
    if (card.showsAlbums) {
        content.albums.map { a -> HomeItem(a.id, a.name, a.artist, a.coverArt, open = { openAlbum(a.id) }) }
    } else {
        content.songs.mapIndexed { i, song -> HomeItem("$i-${song.id}", song.title, song.artist, song.cover, open = { playFrom(i) }, songIdList = listOf(song.id)) }
    }

/**
 * [lines] of a card's hero with what ▶ on each does, as the card's List has it: an album or a song starts, and the one
 * that's playing pauses ([toggle]) and plays on.
 */
internal fun heroLines(
    card: PinnedCard, content: CardContent, lines: List<HomeItem>, current: Song?, isPlaying: Boolean,
    toggle: () -> Unit, playAlbum: (Album) -> Unit, playFrom: (Int) -> Unit,
): List<HomeItem> = lines.mapIndexed { i, line ->
    val album = if (card.showsAlbums) content.albums[i] else null
    val here = current != null && if (album != null) current.albumId in album.allIds else current.id == content.songs[i].id
    line.copy(playing = here && isPlaying, play = { if (here) toggle() else if (album != null) playAlbum(album) else playFrom(i) })
}

/** "24 songs"; nothing for an album card, whose details already say Albums. */
private fun countText(card: PinnedCard, songs: List<Song>): String? = if (card.contents == CardContents.ALBUMS) null else "${songs.size} songs"

/** A custom card's page (issue #622): every song, ready to play or save as a playlist, with a button for a new set. */
@Composable
fun PinnedCardScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    var round by remember { mutableIntStateOf(0) }
    val card by loadState("pinned-$id") { graph.pinnedCards.get(id) ?: error("This card was removed") }
    val c = card.valueOrNull()
    val content by loadStateFresh("pinned-songs-$id-$round-${c?.hashCode()}") { c?.let { graph.pinnedCards.content(it, round) } }
    val title = pageTitle(c?.title, card, "Your card")
    val colors = tileColors(id)
    // A card of books or episodes (issue #782): its page lists every row the way the card shows them.
    if (c?.contents?.fromBooks == true) {
        Screen(title = title, nav = nav) { padding ->
            LoadBox(content, Modifier.padding(top = padding.calculateTopPadding())) { found ->
                if (found == null || found.isEmpty) {
                    Text("Nothing here yet.", style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(Space.Page).testTag("pinnedProblem"))
                } else {
                    CoverRowsPage(nav, c, found, Modifier.fillMaxSize())
                }
            }
        }
        return
    }
    // An album card's page is its albums, like a label's (issue #663).
    if (c?.contents == CardContents.ALBUMS) {
        Screen(title = title, nav = nav, actions = {
            if (c.sort == app.siansa.mix.CardSort.RANDOM) IconButton(onClick = { round++ }) { Icon(Icons.Rounded.Refresh, "New albums") }
        }) { padding ->
            LoadBox(content, Modifier.padding(top = padding.calculateTopPadding())) { found ->
                val albums = found?.albums.orEmpty()
                if (albums.isEmpty()) {
                    Text("No albums match yet. Change the card in Settings › Home › Cards.", style = TextStyles.Detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Space.Page).testTag("pinnedProblem"))
                } else {
                    AlbumsGridOrList(albums, page = "pinned-albums", onOpen = { nav.navigate("album/${it.id}") }, modifier = Modifier.fillMaxSize(),
                        title = "${c.detail} · ${albums.size} ${if (albums.size == 1) "album" else "albums"}")
                }
            }
        }
        return
    }
    CollectionPage(
        nav = nav,
        title = title,
        color = CoverPaint.page(colors.first),
        songs = content.valueOrNull()?.songs,
        error = (card as? Load.Err)?.message ?: (content as? Load.Err)?.message,
        saveAsPlaylist = true,
        cover = { m -> GeneratedCover(title, colors, m) },
        // Its name is on its cover, and Play takes the cover's colour, as every page with a drawn cover.
        showTitle = false,
        coverColour = colors.first,
        header = {
            CollectionByline(null, null, null, listOfNotNull("Your card", c?.detail, content.valueOrNull()?.songs?.let { "${it.size} songs" }).joinToString(" · "))
        },
        // A new set only for cards from the library: a sound search gives the same answer again.
        onNewPicks = if (c?.source == CardSource.LIBRARY) ({ round++ }) else null,
    )
}

