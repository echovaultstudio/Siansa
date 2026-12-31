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
import app.siansa.data.Artist
import app.siansa.data.picture
import app.siansa.data.Song
import app.siansa.log.AppLog
import app.siansa.data.cover
import app.siansa.mix.CardContent
import app.siansa.mix.CardContents
import app.siansa.mix.CardSource
import app.siansa.mix.PinnedCard
import app.siansa.mix.PinnedPage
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
    val page = pageVersion(card)
    // Starts with what the card showed last: back on Home it's there at once.
    val content by seenLoadState("pinned-${card.id}", "pinned-${card.id}-${card.contentKey}-$version-$blocked-$page") {
        if (blocked != null) throw IllegalStateException(blocked) else graph.pinnedCards.content(card)
    }
    // A pinned page's card opens that page.
    val open = { nav.navigate(if (card.source == CardSource.PAGE) card.page else "pinned/${card.id}") }
    fun play(songs: List<Song>, from: Int = 0, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        graph.player.play(songs, startIndex = from, shuffle = shuffle)
    }

    // Only downloaded music shows and the card has none (or can't be made without a server): the card goes too.
    val nothing = (content as? Load.Ok)?.value?.isEmpty == true || content is Load.Err
    if (nothing && rememberOnlyShelf() != null) return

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
                if (card.contents.fromBooks || card.source == CardSource.PAGE) "Nothing here yet." else "Nothing matches yet. Change the card in Settings › Home › Cards.",
                style = TextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.Page).testTag("pinnedProblem"),
            )
        }
    }
}

/** Plays a pinned card's [mix] from where it was left; Siansa Beats' is kept on the phone first, [whole], as only a kept one is followed. */
private fun app.siansa.AppGraph.playPinnedMix(mix: app.siansa.data.Mix, whole: app.siansa.data.Mix) {
    scope.launch {
        if (mix.selectorId.startsWith("beats-") && mixes.get(mix.id) == null) {
            runCatching { mixes.save(whole) }.onFailure { AppLog.w("Cards", "The mix \"${mix.title}\" wasn't kept: ${it.message}") }
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { mixResume.play(mix) }
    }
}

/** What a pinned page's card is read again for while Home shows: a heart given or taken, a mix made. */
@Composable
private fun pageVersion(card: PinnedCard): Int {
    val graph = LocalGraph.current
    if (card.pinnedPage == PinnedPage.MIX) {
        // Siansa Beats' mixes and Portal as whoever's mix it is has them ([latestMix]), and the ones kept here: Today's
        // mix and the phone's own are only there.
        val id = PinnedPage.idOf(card.page)
        val shown by graph.guests.shown.collectAsStateWithLifecycle()
        val user = remember(id, shown) { mixUser(graph, id) } ?: app.siansa.data.Users.active
        val beats by remember(user) { graph.beatsMixesOf(user).state }.collectAsStateWithLifecycle()
        val portal by remember(user) { graph.beatsPortalOf(user).state }.collectAsStateWithLifecycle()
        val picked by graph.beatsPortal.picked.collectAsStateWithLifecycle()
        val kept by graph.mixes.state.collectAsStateWithLifecycle()
        return remember(beats, portal, picked, kept, id) { 31 * listOf(beats, portal, picked).hashCode() + kept.orEmpty().filter { it.id == id || it.selectorId == id }.map { it.id to it.createdAt }.hashCode() }
    }
    val changes: kotlinx.coroutines.flow.StateFlow<Any?> = when (card.pinnedPage) {
        PinnedPage.LIKED -> graph.favorites.saved
        PinnedPage.FAVOURITE_ALBUMS -> graph.favouriteAlbums.ids
        PinnedPage.FAVOURITE_ARTISTS -> graph.favouriteArtists.ids
        else -> return 0
    }
    val now by changes.collectAsStateWithLifecycle()
    return remember(now) { now.hashCode() }
}

@Composable
private fun PinnedCardLook(card: PinnedCard, whole: CardContent, open: () -> Unit, play: (List<Song>, Int, Boolean) -> Unit, nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val look = card.homeLook
    // A playlist or the liked songs can be thousands: the row shows the first of them, and Play plays them all.
    val content = remember(whole) { if (whole.songs.size > PinnedCard.SIZE) whole.copy(songs = whole.songs.take(PinnedCard.SIZE)) else whole }
    if (content.artists.isNotEmpty()) {
        HomeLookRow(look, "pinned-${card.id}", card.title, artistItems(content.artists, { nav.navigate("artist/$it") }) { artist ->
            scope.launch {
                val all = graph.library.allSongsOf(artist)
                StartedList.started("artist/${artist.id}", all)
                play(all, 0, false)
            }
        }, openAll = open)
        return
    }
    // Albums, songs, books or episodes with their details beside them, and more to do with each when held (issue #782).
    if (look == app.siansa.data.HomeLook.LIST) {
        ListCard(nav, card, content, open, whole.songs)
        return
    }
    // As any row of Home in that card type:
    // its songs, albums, books or episodes as the row's cards, with every choice the row's cog has.
    val songs = whole.songs
    if (card.contents.fromBooks) {
        // Each is its own, with how far along you are; there's no Play for all of them.
        HomeLookRow(look, "pinned-${card.id}", card.pinnedPage?.label ?: card.title, rememberCoverRowActions(nav, card, content).map(::itemOf), openAll = open)
        return
    }
    val items = pinnedItems(card, content, { i -> play(songs, i, false) }) { nav.navigate("album/$it") }
    val variant = variantOf(look)
    val slim = variant == app.siansa.data.LookVariant.WIDE
    // A hero and a slim card are the card's own: its name and how many songs, with a Play for all of them.
    if (look == app.siansa.data.HomeLook.BANNER || slim) {
        val itself = cardItself(card, whole, items.firstOrNull()?.coverArt, open).let { if (LocalCardLines.current) it else it.copy(subtitle = "") }
        val player by graph.player.state.collectAsStateWithLifecycle()
        val under = heroLines(card, content, items.take(variant?.rowsUnder ?: 0), player.current, player.isPlaying, graph.player::togglePlay,
            { album -> scope.launch { graph.player.play(graph.library.songsOf(album)) } }) { i -> play(songs, i, false) }
        val playback = rememberRowPlayback(listOf(itself) + under)
        val start = if (songs.isEmpty()) null else ({ playback.press(itself) { whole.mix?.let { graph.playPinnedMix(it, whole.wholeMix ?: it) } ?: play(songs, 0, false) } })
        if (slim) SlimCard(itself, Modifier.padding(start = Space.Page, end = Space.Page, top = bareGap()), start, playback.playing(itself))
        else HomeHero(card.pinnedPage?.label ?: "Your card", itself, start, playback.playing(itself), under, playback, open)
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

/**
 * The card as one thing, for a hero and a slim card: its name, how many songs it has, and its picture: a pinned page's
 * own (an artist's round, a radio's its colours alone, a mix's covers), else the [first] of what it shows.
 */
internal fun cardItself(card: PinnedCard, content: CardContent, first: String?, open: () -> Unit): HomeItem {
    val page = card.pinnedPage
    val drawn = if (page != null) generatedCoverColors(card.page) else null
    val line = if (page == null) listOfNotNull(countText(card, content.songs), card.detail) else listOf(pageCount(content), content.by).filter { it.isNotBlank() }
    return HomeItem(
        "pinned-${card.id}", card.title, line.joinToString(" · "),
        if (drawn != null) null else content.cover ?: card.pageCover.takeIf { page != null } ?: first,
        drawn ?: if (page == PinnedPage.LIKED) LikedGradient else tileColors(card.id),
        round = page == PinnedPage.ARTIST, open = open, songs = content.songs,
        mosaic = content.mix?.let { app.siansa.data.albumCovers(it.songs) }.orEmpty(),
    )
}

/** "12 albums" or "24 songs", of what a pinned page holds. */
private fun pageCount(content: CardContent): String =
    if (content.albums.isEmpty()) songsWord(content.songs.size) else if (content.albums.size == 1) "1 album" else "${content.albums.size} albums"

/** Favourite artists as a row's cards: a tap opens one ([open]), and Play plays all their songs. */
internal fun artistItems(artists: List<Artist>, open: (String) -> Unit, play: (Artist) -> Unit): List<HomeItem> =
    artists.map { a -> HomeItem(a.id, a.name, "", a.picture, round = true, open = { open(a.id) }, play = { play(a) }, page = "artist/${a.id}") }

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
            if (c.sort == app.siansa.mix.CardSort.RANDOM && c.hasRule) IconButton(onClick = { round++ }) { Icon(Icons.Rounded.Refresh, "New albums") }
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
        tones = tonesOf(colors),
        header = {
            CollectionByline(null, null, null, listOfNotNull("Your card", c?.detail, content.valueOrNull()?.songs?.let { "${it.size} songs" }).joinToString(" · "))
        },
        // A new set only for cards from the library: a sound search gives the same answer again.
        onNewPicks = if (c?.source == CardSource.LIBRARY) ({ round++ }) else null,
    )
}

