package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.Song
import app.siansa.data.cover
import app.siansa.mix.CardContent
import app.siansa.mix.CardContents
import app.siansa.mix.CardLook
import app.siansa.mix.CardSource
import app.siansa.mix.PinnedCard

/**
 * A custom card on Home (issue #622), in the look chosen for it: a row of song tiles, a row of albums, a wide
 * banner, a short song list, or a slim play button. Its title opens the card's page with every song.
 */
@Composable
fun PinnedCardSection(nav: NavController, card: PinnedCard, aiDown: String?) {
    // Siansa Beats' mixes you picked (the owner, 26 Nov).
    if (card.source == CardSource.BEATS) {
        BeatsCardRow(nav, card)
        return
    }
    val graph = LocalGraph.current
    val version by graph.library.version.collectAsStateWithLifecycle()
    // A card by sound needs AudioMuse; while it can't be reached the card says so instead of trying.
    val blocked = if (card.source == CardSource.SOUND) aiDown else null
    // Starts with what the card showed last (the owner, 30 Nov): back on Home it's there at once.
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
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.Page).testTag("pinnedProblem"),
            )
        }
        is Load.Ok -> if (!load.value.isEmpty) PinnedCardLook(card, load.value, open, ::play, nav)
        else {
            SectionTitle(card.title)
            Text(
                if (card.contents.fromBooks) "Nothing here yet." else "No songs match yet. Change the card in Settings › Home › Cards.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.Page).testTag("pinnedProblem"),
            )
        }
    }
}

@Composable
private fun PinnedCardLook(card: PinnedCard, content: CardContent, open: () -> Unit, play: (List<Song>, Int, Boolean) -> Unit, nav: NavController) {
    val look = card.homeLook
    // Cover rows (issue #782): albums, songs, books or episodes, a cover with its details beside it and ⋮ for more.
    // Books and episodes only come in this look.
    if (look == app.siansa.data.HomeLook.COVER_ROWS || card.contents.fromBooks) {
        CoverRowsCard(nav, card, content, open)
        return
    }
    // As any row of Home in that card type (the owner, 1 Dec: "custom cards need the same design as normal cards"):
    // its songs or albums as the row's cards, with every choice the row's cog has. It had its own, older drawing.
    val songs = content.songs
    val items = pinnedItems(card, content, { i -> play(songs, i, false) }) { nav.navigate("album/$it") }
    // The banner and the play button stay the card's own: its name and how many songs, Play and Shuffle for all of them.
    if (look == app.siansa.data.HomeLook.BUTTON) return PinnedPlayButton(card, songs, open, play, rememberListPlayback(songs))
    if (look == app.siansa.data.HomeLook.BANNER && LocalLookVariant.current?.hero != true) return PinnedBanner(card, songs, open, play, rememberListPlayback(songs))
    HomeLookRow(look, "pinned-${card.id}", card.title, items, openAll = open, play = { play(songs, 0, false) }, songs = songs, gridSize = card.homeRow.gridSize)
}

/**
 * A card's songs or albums as a row's cards: an album card's albums (and an old Album row card's, its songs' albums),
 * each opening its album ([openAlbum]); else its songs, each playing the card from there ([playFrom]).
 */
internal fun pinnedItems(card: PinnedCard, content: CardContent, playFrom: (Int) -> Unit, openAlbum: (String) -> Unit): List<HomeItem> =
    if (card.contents == CardContents.ALBUMS || (card.look == CardLook.ALBUMS && card.row == null)) {
        content.albums.map { a -> HomeItem(a.id, a.name, a.artist, a.coverArt, open = { openAlbum(a.id) }) }
    } else {
        content.songs.mapIndexed { i, song -> HomeItem("$i-${song.id}", song.title, song.artist, song.cover, open = { playFrom(i) }, songIdList = listOf(song.id)) }
    }

/** One wide card: the title, a few covers fanned at the right, and Play and Shuffle. Tapping it opens the page. */
@Composable
internal fun PinnedBanner(
    card: PinnedCard,
    songs: List<Song>,
    open: () -> Unit,
    play: (List<Song>, Int, Boolean) -> Unit,
    // Whether the card's songs are playing (issue #644); passed in, so the card draws without the player too.
    playback: ListPlayback = ListPlayback.IDLE,
) {
    val colors = tileColors(card.id)
    Column(Modifier.padding(start = Space.Page, end = Space.Page, top = bareGap())) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Corner.Card))
                .background(Brush.linearGradient(listOf(colors.first, lerp(colors.second, Color.Black, 0.2f))))
                .clickable(onClick = open)
                .testTag("pinnedBanner"),
        ) {
            // The first three covers, each a little over the one before, like a fanned stack.
            val covers = songs.mapNotNull { it.cover }.distinct().take(3)
            Box(Modifier.align(Alignment.TopEnd).padding(Space.Medium)) {
                covers.forEachIndexed { i, c ->
                    Cover(c, 300, Modifier.offset(x = (-(covers.size - 1 - i) * 36).dp, y = (i * 8).dp).size(80.dp), RoundedCornerShape(8.dp))  // spacing: exact (the fan)
                }
            }
            Column(Modifier.padding(Space.Page).fillMaxWidth(0.55f)) {
                WholeWordsText(card.title, MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, maxLines = 2)
                Spacer(Modifier.height(Space.Tight))
                Text(listOfNotNull(countText(card, songs), card.detail).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(Space.Page))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = { playback.press { play(songs, 0, false) } }, modifier = Modifier.testTag("pinnedPlay")) {
                        Icon(if (playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                        Text(if (playback.playing) "Pause" else "Play", Modifier.padding(start = Space.Tight))
                    }
                    IconButton(onClick = { play(songs, 0, true) }) { Icon(Icons.Rounded.Shuffle, "Shuffle", tint = Color.White) }
                }
            }
        }
    }
}

/** A slim card: a play badge, the title and the song count. The ▶ plays the songs; the rest of the card opens the page (issue #730). */
@Composable
internal fun PinnedPlayButton(
    card: PinnedCard,
    songs: List<Song>,
    open: () -> Unit,
    play: (List<Song>, Int, Boolean) -> Unit,
    // ⏸ while this card's songs play: a tap pauses them (issue #644). Passed in, so the card draws without the player.
    playback: ListPlayback = ListPlayback.IDLE,
) {
    val colors = tileColors(card.id)
    Row(
        Modifier
            .padding(start = Space.Page, end = Space.Page, top = bareGap())
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(Corner.Piece))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClickLabel = "Open ${card.title}", onClick = open)
            .testTag("pinnedButton"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayBadge(colors, playing = playback.playing, title = card.title, onPlay = { playback.press { play(songs, 0, true) } }, tag = "pinnedButtonPlay")
        Column(Modifier.weight(1f).padding(horizontal = Space.Medium)) {
            Text(card.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(pinnedButtonCaption(playback.playing, countText(card, songs)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What a custom play button card says under its title: "Playing", else its song count or "Tap to open". */
internal fun pinnedButtonCaption(playing: Boolean, count: String?): String = when {
    playing -> "Playing" + (count?.let { " · $it" } ?: "")
    else -> count ?: "Tap to open"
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
    val title = c?.title ?: "Your card"
    val colors = tileColors(id)
    // A card of books or episodes (issue #782): its page lists every row the way the card shows them.
    if (c?.contents?.fromBooks == true) {
        Screen(title = title, nav = nav) { padding ->
            LoadBox(content, Modifier.padding(top = padding.calculateTopPadding())) { found ->
                if (found == null || found.isEmpty) {
                    Text("Nothing here yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    Text("No albums match yet. Change the card in Settings › Home › Cards.", style = MaterialTheme.typography.bodyMedium,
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
        color = lerp(colors.first, Color.Black, 0.25f),
        songs = content.valueOrNull()?.songs,
        error = (card as? Load.Err)?.message ?: (content as? Load.Err)?.message,
        saveAsPlaylist = true,
        cover = { m -> GeneratedCover(title, colors, m) },
        // Its name is on its cover, and Play takes the cover's colour, as every page with a drawn cover (the owner, 10 Nov).
        showTitle = false,
        coverColour = colors.first,
        header = {
            PicksRow(
                listOfNotNull("Your card", c?.detail, content.valueOrNull()?.songs?.let { "${it.size} songs" }).joinToString(" · "),
                // A new set only for cards from the library: a sound search gives the same answer again.
                onNewPicks = if (c?.source == CardSource.LIBRARY) ({ round++ }) else null,
            )
        },
    )
}

/** Songs shown as tiles on a card; the page has them all. */
private const val TILES = 20
/** Songs listed on a card; the page has them all. */
internal const val LIST = 5
