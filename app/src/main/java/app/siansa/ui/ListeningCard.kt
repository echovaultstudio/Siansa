package app.siansa.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.Song
import app.siansa.mix.CardArtist
import app.siansa.mix.CardGenre
import app.siansa.mix.ListenRange
import app.siansa.mix.RangeData
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.mix.TimeListKind
import kotlinx.coroutines.launch

/** The pages of Your listening's card, in order, each with the name at the card's top. */
enum class ListenPage(val label: String) {
    SONGS("Songs"), ARTISTS("Artists"), GENRES("Genres"), BACK("Look back"),
}

/**
 * The pages [card] has something for, in order. Songs, Artists and Genres are there when any of the card's times has
 * them (a time with none says so on the page, so the time can still be changed there); Look back when it has a list.
 */
internal fun listenPages(card: TimeCard): List<ListenPage> = listOfNotNull(
    ListenPage.SONGS.takeIf { card.ranges.any { it.songs != null } },
    ListenPage.ARTISTS.takeIf { card.ranges.any { it.artists.isNotEmpty() } },
    ListenPage.GENRES.takeIf { card.ranges.any { it.genres.isNotEmpty() } },
    ListenPage.BACK.takeIf { card.lists.isNotEmpty() },
)

/** What the card does when something on it is tapped. */
class ListeningActions(
    /** A list's songs from the library on the phone, in its order. */
    val songsOf: suspend (List<String>) -> List<Song>,
    /** Plays these songs from the one at this place, or shuffled. */
    val play: (List<Song>, Int, Boolean) -> Unit,
    /** Opens one of the card's lists as a page of songs (its kind). */
    val openList: (String) -> Unit,
    val openArtist: (String) -> Unit,
    /** Another time was picked in the drop-down. */
    val setRange: (ListenRange) -> Unit,
)

/**
 * Your listening as cards any card type can draw, for the time picked ([range]): its top songs, which [play] plays, then
 * the artists played most who are in the library. The TV's row has the same.
 */
internal fun listeningItems(card: TimeCard, range: ListenRange, openList: (String) -> Unit, openArtist: (String) -> Unit, play: (TimeCardList) -> Unit): List<HomeItem> {
    val data = card.range(range) ?: return emptyList()
    val songs = data.songs?.takeIf { it.songIds.isNotEmpty() }?.let { list ->
        HomeItem(list.kind, "Your top songs", range.label, list.covers.firstOrNull(), LISTEN_COLOURS, open = { openList(list.kind) }, play = { play(list) },
            meta = songCount(list.songIds.size), songIdList = list.songIds, page = app.siansa.mix.timeListRoute(list.kind))
    }
    val artists = data.artists.mapNotNull { a ->
        a.id?.let { id -> HomeItem("artist-$id", a.name, playCount(a.plays), a.picture, round = true, open = { openArtist(id) }) }
    }
    return listOfNotNull(songs) + artists.distinctBy { it.key }
}

/**
 * Home's Your listening card (issues #1343, #1347, as a drop-down where the card said "Last 30 days"): the hero card's shape in the
 * colour of your top song's cover, and a page each for your songs, artists and genres of the time picked
 * ([range]), and the look back lists. Swipe sideways or tap a name at its top. Nothing on it moves when tapped: a list
 * opens its own page of songs. Nothing when [card] has no page.
 */
@Composable
fun ListeningCard(card: TimeCard, range: ListenRange, actions: ListeningActions) {
    val pages = listenPages(card)
    if (pages.isEmpty()) return
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val data = card.range(range) ?: RangeData(range.id)
    // In its top song's colour, as every card is in its picture's.
    val paint = cardPaint(LISTEN_COLOURS, data.songs?.covers?.firstOrNull(), data.songs?.songIds.orEmpty(), plainable = false)
    Column(
        Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = bareGap())
            .clip(RoundedCornerShape(LISTEN_CORNER))
            .cardFill(paint, RoundedCornerShape(LISTEN_CORNER))
            .padding(top = Space.Section, bottom = Space.Section)
            .testTag("listeningCard"),
    ) {
        if (LocalSectionTitleShown.current) Text("YOUR LISTENING", Modifier.padding(horizontal = Space.Page),
            style = TextStyles.Small.medium.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(1.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
            fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.8f))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = Space.Page, end = Space.Page, top = Space.Medium).testTag("listeningTabs"),
            horizontalArrangement = Arrangement.spacedBy(Space.Page),
        ) {
            pages.forEachIndexed { i, page ->
                val chosen = pager.currentPage == i
                Column(
                    Modifier.clickable(role = Role.Tab, onClickLabel = "Show ${page.label}") { scope.launch { pager.animateScrollToPage(i) } }
                        .semantics { selected = chosen }.testTag("listeningTab-${page.name}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(page.label, Modifier.padding(vertical = Space.Small), style = TextStyles.Detail.medium, fontWeight = FontWeight.Bold,
                        color = if (chosen) LISTEN_WORDS else Color.White.copy(alpha = 0.6f), maxLines = 1)
                    Box(Modifier.width(LISTEN_MARK).height(2.dp).background(if (chosen) LISTEN_ACCENT else Color.Transparent))
                }
            }
        }
        // Every page is laid out, so the card is as tall as its tallest and doesn't change height on a swipe.
        HorizontalPager(pager, Modifier.fillMaxWidth().padding(top = Space.Page).testTag("listeningPages"), beyondViewportPageCount = pages.size,
            verticalAlignment = Alignment.Top) { i ->
            Column(Modifier.fillMaxWidth().padding(horizontal = Space.Page).testTag("listeningPage-${pages[i].name}")) {
                when (pages[i]) {
                    ListenPage.SONGS -> SongsPage(range, data.songs, actions)
                    ListenPage.ARTISTS -> ArtistsPage(range, data.artists, actions)
                    ListenPage.GENRES -> GenresPage(range, data.genres, actions)
                    ListenPage.BACK -> BackPage(card.lists, actions)
                }
            }
        }
    }
}

/**
 * A page's first line: the time it shows as a drop-down (the line
 * that said "Last 30 days"), and where the rest is ("See all") at its right.
 */
@Composable
private fun RangeLine(range: ListenRange, actions: ListeningActions, more: (() -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(bottom = Space.Medium), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Row(
                Modifier.clip(Corner.Round).background(Color.White.copy(alpha = 0.10f))
                    .clickable(role = Role.DropdownList, onClickLabel = "Choose the time") { open = true }
                    .padding(start = Space.Medium, end = Space.Tight, top = Space.Tight, bottom = Space.Tight).testTag("listeningRange"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(range.label, style = TextStyles.Detail.medium, fontWeight = FontWeight.Bold, color = LISTEN_WORDS, maxLines = 1)
                Icon(Icons.Rounded.ArrowDropDown, null, tint = LISTEN_WORDS)
            }
            DropdownMenu(open, onDismissRequest = { open = false }) {
                ListenRange.entries.forEach { r ->
                    DropdownMenuItem(
                        text = { Text(r.label, fontWeight = if (r == range) FontWeight.Bold else FontWeight.Normal) },
                        onClick = { open = false; if (r != range) actions.setRange(r) },
                        trailingIcon = { if (r == range) Icon(Icons.Rounded.Check, "Chosen") },
                        modifier = Modifier.testTag("listeningRange-${r.id}"),
                    )
                }
            }
        }
        Box(Modifier.weight(1f))
        if (more != null) Text("See all", Modifier.clip(Corner.Round).clickable(onClick = more).padding(horizontal = Space.Small, vertical = Space.Tight).testTag("listeningMore"),
            style = TextStyles.Detail.medium, fontWeight = FontWeight.Bold, color = LISTEN_WORDS, maxLines = 1)
    }
}

/** What a page says when its time has nothing. */
@Composable
private fun Nothing(what: String, range: ListenRange) {
    Text("No $what ${range.said}.", Modifier.padding(vertical = Space.Section), style = TextStyles.Detail, color = Color.White.copy(alpha = 0.6f))
}

@Composable
private fun Rule() = Box(Modifier.fillMaxWidth().padding(vertical = Space.Page).height(1.dp).background(Color.White.copy(alpha = 0.10f)))

/**
 * Songs: the most played song of the time picked, big, with Play and Shuffle for its list; under it the next
 * [LISTEN_SONGS] with a bar each for their plays against the first's. A tap on a song plays the list from it; the big
 * one and See all open the list.
 */
@Composable
private fun SongsPage(range: ListenRange, list: TimeCardList?, actions: ListeningActions) {
    RangeLine(range, actions, list?.let { { actions.openList(it.kind) } })
    if (list == null) return Nothing("songs played", range)
    val songs by produceState(emptyList<Song>(), list.kind, list.songIds, actions) { value = actions.songsOf(list.songIds) }
    val plays = remember(list) { list.songIds.zip(list.plays).toMap() }
    val scope = rememberCoroutineScope()
    val draw = LocalCoverDraw.current
    fun play(shuffle: Boolean) {
        if (songs.isNotEmpty()) actions.play(songs, 0, shuffle)
        else scope.launch { actions.songsOf(list.songIds).takeIf { it.isNotEmpty() }?.let { actions.play(it, 0, shuffle) } }
    }
    val first = songs.firstOrNull()
    val most = (first?.let { plays[it.id] } ?: list.plays.firstOrNull() ?: 1).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Piece)).clickable(onClickLabel = "Open your top songs") { actions.openList(list.kind) },
        horizontalArrangement = Arrangement.spacedBy(Space.Page), verticalAlignment = Alignment.Bottom) {
        Box {
            draw(first?.coverArt ?: list.covers.firstOrNull(), 300, Modifier.size(LISTEN_COVER), RoundedCornerShape(Corner.Piece), null)
            Text("#1", Modifier.padding(Space.Small).clip(Corner.Round).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = Space.Small, vertical = Space.Tight),
                style = TextStyles.Small.medium, fontWeight = FontWeight.ExtraBold, color = LISTEN_ACCENT)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            WholeWordsText(first?.title.orEmpty(), TextStyles.Title.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, maxLines = 2)
            Text(first?.artist.orEmpty(), style = TextStyles.Detail, color = Color.White.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(playCount(most), style = TextStyles.Small, fontWeight = FontWeight.Bold, color = LISTEN_WORDS, maxLines = 1)
        }
    }
    Row(Modifier.padding(top = Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
        // The card's Play and second button, as every card has them, on the card's white words.
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            GlassPlay(playing = false, description = "Play your most played songs", modifier = Modifier.testTag("listeningPlay")) { play(false) }
            GlassButton("Shuffle", Icons.Rounded.Shuffle, Modifier.testTag("listeningShuffle")) { play(true) }
        }
        Text("Your ${list.songIds.size} most played", style = TextStyles.Small, color = Color.White.copy(alpha = 0.6f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    val next = songs.drop(1).take(LISTEN_SONGS)
    if (next.isEmpty()) return
    Rule()
    Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
        next.forEachIndexed { i, song ->
            val n = plays[song.id] ?: 0
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Piece)).clickable(onClickLabel = "Play ${song.title}") { actions.play(songs, i + 1, false) }.testTag("listeningSong"),
                horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 2}", Modifier.width(LISTEN_RANK), style = TextStyles.Detail, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center)
                draw(song.coverArt, 150, Modifier.size(LISTEN_SMALL_COVER), RoundedCornerShape(Corner.Piece), null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                        Text(song.title, Modifier.weight(1f), style = TextStyles.Detail, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$n", style = TextStyles.Small, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.82f), maxLines = 1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalAlignment = Alignment.CenterVertically) {
                        Text(song.artist, Modifier.weight(1f), style = TextStyles.Small, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.weight(1f).height(LISTEN_SONG_BAR).clip(Corner.Round).background(Color.White.copy(alpha = 0.10f))) {
                            Box(Modifier.fillMaxWidth(shareBar(n, most)).height(LISTEN_SONG_BAR).clip(Corner.Round).background(LISTEN_ACCENT.copy(alpha = 0.85f)))
                        }
                    }
                }
            }
        }
    }
}

/** Artists: the most played big, with a ring in the accent, and the next ones listed with their plays. A tap opens the artist. */
@Composable
private fun ArtistsPage(range: ListenRange, artists: List<CardArtist>, actions: ListeningActions) {
    RangeLine(range, actions)
    val first = artists.firstOrNull() ?: return Nothing("artists played", range)
    val draw = LocalCoverDraw.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Piece)).clickable(enabled = first.id != null, onClickLabel = "Open ${first.name}") { first.id?.let(actions.openArtist) }.testTag("listeningArtist"),
        horizontalArrangement = Arrangement.spacedBy(Space.Page), verticalAlignment = Alignment.CenterVertically) {
        draw(first.picture, 300, Modifier.size(LISTEN_TOP_ARTIST).border(3.dp, LISTEN_ACCENT, CircleShape).padding(Space.Tight), CircleShape, null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text("#1 ARTIST", style = TextStyles.Small.medium, fontWeight = FontWeight.ExtraBold, color = LISTEN_WORDS, maxLines = 1)
            WholeWordsText(first.name, TextStyles.Headline.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, maxLines = 2)
            Text(playCount(first.plays), style = TextStyles.Detail, color = Color.White.copy(alpha = 0.82f), maxLines = 1)
        }
    }
    if (artists.size < 2) return
    Rule()
    Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
        artists.drop(1).forEachIndexed { i, a ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Piece)).clickable(enabled = a.id != null, onClickLabel = "Open ${a.name}") { a.id?.let(actions.openArtist) }.testTag("listeningArtist"),
                horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 2}", Modifier.width(LISTEN_RANK), style = TextStyles.Detail, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center)
                draw(a.picture, 150, Modifier.size(LISTEN_SMALL_COVER), CircleShape, null)
                Text(a.name, Modifier.weight(1f), style = TextStyles.Detail, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(playCount(a.plays), style = TextStyles.Small, color = Color.White.copy(alpha = 0.82f), maxLines = 1)
            }
        }
    }
}

/** Genres: a ring with each genre's share of the plays, the most played's in its middle in its own colour, and each named beside it. */
@Composable
private fun GenresPage(range: ListenRange, genres: List<CardGenre>, actions: ListeningActions) {
    RangeLine(range, actions)
    val first = genres.firstOrNull() ?: return Nothing("genres played", range)
    Row(Modifier.fillMaxWidth().padding(top = Space.Small), horizontalArrangement = Arrangement.spacedBy(Space.Page), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(LISTEN_RING).testTag("listeningRing"), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(LISTEN_RING)) {
                val stroke = LISTEN_RING_WIDTH.toPx()
                val inset = stroke / 2
                val box = Size(size.width - stroke, size.height - stroke)
                drawArc(Color.White.copy(alpha = 0.12f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(stroke))
                var from = -90f
                genres.forEachIndexed { i, g ->
                    val sweep = 360f * g.share / 100f
                    drawArc(LISTEN_BARS[i % LISTEN_BARS.size], from, sweep, false, Offset(inset, inset), box, style = Stroke(stroke, cap = StrokeCap.Butt))
                    from += sweep
                }
            }
            // The most played genre's share alone, in that genre's colour: a second line under it ran over the ring at
            // large text.
            Text("${first.share}%", style = TextStyles.Heading, fontWeight = FontWeight.ExtraBold, color = LISTEN_BARS.first(), maxLines = 1)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
            genres.forEachIndexed { i, g ->
                Row(Modifier.testTag("listeningGenre"), horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(LISTEN_DOT).clip(CircleShape).background(LISTEN_BARS[i % LISTEN_BARS.size]))
                    // Two lines for a long name ("Progressive metal" was cut short beside the ring).
                    Text(g.name, Modifier.weight(1f), style = TextStyles.Detail, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${g.share} %", style = TextStyles.Small, color = Color.White.copy(alpha = 0.82f), maxLines = 1)
                }
            }
        }
    }
}

/** A look back list's square at its widest on a wide screen; on a phone the lists share its width. */
private val BACK_WIDEST = 160.dp

/** The look back lists side by side: its date on a square in its own colour, its name and how many songs. A tap opens it. */
@Composable
private fun BackPage(lists: List<TimeCardList>, actions: ListeningActions) {
    Text("From your Time Machine", Modifier.padding(top = Space.Tight, bottom = Space.Page), style = TextStyles.Small, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
    val widest = if (LocalConfiguration.current.screenWidthDp < WIDE_SCREEN) Dp.Unspecified else BACK_WIDEST
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        lists.forEach { list ->
            val colours = timeListColours(list.kind)
            Column(Modifier.weight(1f, fill = false).widthIn(max = widest).clip(RoundedCornerShape(Corner.Piece)).clickable(onClickLabel = "Open ${list.title}") { actions.openList(list.kind) }.testTag("listeningBack"),
                verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(Corner.Piece)).background(Brush.linearGradient(listOf(colours.first, colours.second))),
                    contentAlignment = Alignment.Center) {
                    // "NOV 2025" over two lines, so it fits a small square at large text too.
                    Text(list.tag.replace(' ', '\n'), style = TextStyles.Detail.medium, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center, maxLines = 2)
                }
                // Up to three lines, so "This time last year" is whole at large text too.
                WholeWordsText(list.title, TextStyles.Small.copy(fontWeight = FontWeight.SemiBold), Modifier.padding(top = Space.Tight), color = Color.White, maxLines = 3)
                Text(songCount(list.songIds.size), style = TextStyles.Small.medium, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
            }
        }
    }
}

internal fun songCount(n: Int): String = if (n == 1) "1 song" else "$n songs"

internal fun playCount(n: Int): String = if (n == 1) "1 play" else "${java.text.NumberFormat.getIntegerInstance().format(n)} plays"

/** How much of its track a bar fills: the most played fills it, the others their share of that; never nothing. */
internal fun shareBar(n: Int, most: Int): Float = (n.toFloat() / most.coerceAtLeast(1)).coerceIn(0.04f, 1f)

/** The accent on the card: the dark theme's amber in both themes, as the card is dark in both. */
private val LISTEN_ACCENT = Color(0xFFFFB547)
/** Its colours before there's a top song: Siansa's teal. */
private val LISTEN_COLOURS = Color(0xFF3FA39A) to Color(0xFF1C3A40)
/** What's picked or counted on the card, in words: white, as amber words are hard to read on a coloured card. */
private val LISTEN_WORDS = Color.White
private val LISTEN_BARS = listOf(Color(0xFFB05AA8), Color(0xFF4F8FD0), Color(0xFFD89A3C), Color(0xFF3FA39A), Color(0xFFC8605A))
private val LISTEN_CORNER: androidx.compose.ui.unit.Dp @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = Corner.Card
private val LISTEN_COVER = 120.dp
private val LISTEN_SMALL_COVER = 40.dp
private val LISTEN_TOP_ARTIST = 104.dp
private val LISTEN_SONG_BAR = 3.dp
private val LISTEN_RANK = 16.dp
private val LISTEN_MARK = 24.dp
private val LISTEN_RING = 104.dp
private val LISTEN_RING_WIDTH = 18.dp
private val LISTEN_DOT = 10.dp
// The top song big and four under it: five in all.
private const val LISTEN_SONGS = 4

/** A colour for each kind of list, the same every day. */
internal fun timeListColours(kind: String): Pair<Color, Color> = when (kind) {
    TimeListKind.DAY.id -> Color(0xFFD89A3C) to Color(0xFF7A3A1E)
    TimeListKind.LAST_MONTH.id -> Color(0xFF4F8FD0) to Color(0xFF3A4E8A)
    TimeListKind.LAST_YEAR.id -> Color(0xFFB05AA8) to Color(0xFF5A2E7A)
    TimeListKind.TWO_YEARS.id -> Color(0xFF5FA86A) to Color(0xFF2E5A4A)
    TimeListKind.FIVE_YEARS.id -> Color(0xFFC8605A) to Color(0xFF6A2A3A)
    else -> Color(0xFF3FA39A) to Color(0xFF1C4A50)
}
