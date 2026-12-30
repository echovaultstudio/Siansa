package app.siansa.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.HomeLook
import app.siansa.data.LookVariant
import app.siansa.data.Song

/**
 * One thing on a row of Home (an album, a mix, a radio, a book…), in a form every look can draw (issue #655):
 * its title and a line under it, a cover or else a colour gradient, and what a tap opens.
 */
data class HomeItem(
    val key: String,
    val title: String,
    val subtitle: String = "",
    val coverArt: String? = null,
    val colors: Pair<Color, Color> = tileColors(key),
    /** A round cover (an artist). */
    val round: Boolean = false,
    val open: () -> Unit,
    /** Plays this item (an album, a mix): the Play beside it in a hero or a list does it. Without one it has none. */
    val play: (() -> Unit)? = null,
    /** More on its line, after the subtitle, where there's room ("11 songs · 2024"): a hero's and a list's. */
    val meta: String = "",
    /** How far through, 0..1, for a book or an episode: a bar under its words in a hero, along its cover in a list. */
    val progress: Float? = null,
    /** A mix's covers: in a cover grid it shows four of them, two by two, as its own tiles do (#1263). */
    val mosaic: List<String?> = emptyList(),
    /** The cover Siansa Beats drew for it (a mix of its own): the Siansa Beats look shows it. */
    val own: String? = null,
    /** Its songs, when known: a hero's Play and Shuffle play them. */
    val songs: List<Song> = emptyList(),
    /** Its songs' ids, for its colours by mood; its [songs]' when not given. */
    val songIdList: List<String> = emptyList(),
    /** Held: an artist radio opens its artist. */
    val hold: (() -> Unit)? = null,
    /** The page of the album or playlist [play] starts ("album/12"), whose songs aren't known before: [StartedList]. */
    val page: String = "",
    /** Playing now, for something the music player doesn't have (a book); a mix's [songs] say it for themselves. */
    val playing: Boolean = false,
    /** On On this day's cards: what it is in small capitals ("1 YEAR AGO"), its date ("27 NOV"), and new today. */
    val kicker: String = "",
    val tag: String = "",
    val fresh: Boolean = false,
) {
    val songIds: List<String> get() = songIdList.ifEmpty { songs.map { it.id } }
    val artists: String get() = artistLine(songs)

    /**
     * As a tap does it: with [plays] and a way to
     * play it, a tap plays it and holding opens it; otherwise a tap opens it and holding plays it, as Home's album
     * tiles always did (an artist's radio already plays, and held it opens its artist).
     */
    fun tapped(plays: Boolean): HomeItem = when {
        play == null -> this
        plays -> copy(open = play, hold = open)
        hold == null -> copy(hold = play)
        else -> this
    }
}

/** Home's Play on tap (Settings › Home): a tap on a card plays it straight away, held it opens. */
val LocalTapPlays = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Whether a row of [count] things in [look] is drawn as a hero: one thing in a look made for several. Shortcuts' [slim]
 * card is one card whatever's in the row, and a Spotlight or a Wide card alone is as wide as the page.
 */
internal fun standsAlone(look: HomeLook, count: Int, slim: Boolean = false): Boolean =
    count == 1 && !slim && look in setOf(HomeLook.TILES, HomeLook.CAROUSEL, HomeLook.STORIES, HomeLook.COVER_GRID, HomeLook.GRID) + HomeLook.MATERIAL

/** Whether a row in [look] is swiped through, so it can have any number of cards. */
internal fun swiped(look: HomeLook): Boolean = look.now in setOf(HomeLook.TILES, HomeLook.CAROUSEL, HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE, HomeLook.LIST) + HomeLook.MATERIAL

/** How many cards the row being drawn has at most where it's swiped: its cog's How many. Its title still opens all of them. */
val LocalRowMost = androidx.compose.runtime.compositionLocalOf { HomeLook.MOST }

/** The layout the row being drawn has as [look] ([LookVariant.shown]). */
@Composable
internal fun variantOf(look: HomeLook): LookVariant? = LookVariant.shown(look, LocalLookVariant.current)

/** A row's title over its cards: tapped, it opens the whole row ([openAll]), where there's more to open. */
@Composable
internal fun RowTitle(title: String, openAll: (() -> Unit)?, top: androidx.compose.ui.unit.Dp = LocalSectionGap.current) =
    SectionTitle(title, if (openAll != null && LocalSectionTitleShown.current) Modifier.clickable(onClickLabel = "Show all", onClick = openAll) else Modifier, top)

/**
 * A row of Home in one of its card types (issue #655, [HomeLook]): a hero, a carousel, tiles, stories, spotlight,
 * wide cards, a grid, a list or shortcuts, or one of Material's own (Browse, Strip, Centre, Lead, Plain). [play] plays the row's music; [songs] (when known) lets Play show ⏸ while they play. The row's title opens
 * its own page ([openAll]), else a list of what's in it; with neither, the first item stands in for the row. [extra] is
 * one more button on a hero, beside Play.
 */
@Composable
fun HomeLookRow(
    look: HomeLook,
    id: String,
    title: String,
    items: List<HomeItem>,
    openAll: (() -> Unit)? = null,
    play: (() -> Unit)? = null,
    songs: List<Song> = emptyList(),
    // With [HomeLook.GRID]: how many tiles (2 to 8, Arrange Home's choice for the row).
    gridSize: Int = LocalGridSize.current,
    extra: (@Composable () -> Unit)? = null,
) {
    // The row's title opens a list of what's in it: the row's own page where it has one ([openAll]), else every item listed. It
    // used to open the row's first item. A row of one thing (Today's mix) opens that: it is the list.
    val openRow = LocalOpenRow.current
    // Each thing once: a card is told apart by its key, and two with one key on the screen stop Home as it draws them.
    val given = androidx.compose.runtime.remember(items) { items.distinctBy { it.key } }
    val all: (() -> Unit)? = openAll ?: openRow?.takeIf { given.size > 1 }?.let { show -> { show(title, given) } }
    // Play on tap: each card as a tap does it.
    val tapPlays = LocalTapPlays.current
    // Without their lines when the row hides them, whichever look draws them.
    val lines = LocalCardLines.current
    val most = LocalRowMost.current
    @Suppress("NAME_SHADOWING")
    val items = androidx.compose.runtime.remember(given, tapPlays, lines, most, look) {
        // A type with a number of its own (a hero, a grid, shortcuts) takes what it shows from all of them.
        (if (swiped(look)) given.take(most) else given).map { it.tapped(tapPlays).let { item -> if (lines) item else item.copy(subtitle = "", meta = "") } }
    }
    if (items.isEmpty()) return
    val open = all ?: items.first().open
    val variant = variantOf(look)
    val slim = variant == LookVariant.WIDE
    // A row of one thing: one tile at the left of an empty row, or a carousel of one, looked unfinished. It's the hero.
    if (look.now == HomeLook.BANNER || standsAlone(look, items.size, slim)) {
        // The row's next three on the card, when it's a hero with them.
        val under = items.drop(1).take(variant?.rowsUnder ?: 0)
        val first = items.first().let { if (it.songs.isEmpty() && it.play == null) it.copy(songs = songs) else it }
        val playback = rememberRowPlayback(listOf(first) + under)
        HomeHero(title, first, playStart(first, play)?.let { start -> { playback.press(first, start) } }, playback.playing(first), under, playback, all, extra)
        return
    }
    when (look.now) {
        HomeLook.TILES -> { val tile = tileWidth(LocalCrateSize.current); SteadyTiles(items, tile) { Shelf(title, items, key = { it.key }, onOpenAll = all) { item -> HomeItemTile(item, tile) } } }
        HomeLook.LIST -> HomeList(title, items, open)
        HomeLook.CAROUSEL -> HomeCarouselLook(title, items, all)
        HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE -> PictureCards(look, title, items, all)
        HomeLook.BROWSE -> BrowseCarousel(title, items, all)
        HomeLook.STRIP -> StripCarousel(title, items, all)
        HomeLook.CENTRE -> CentreCarousel(title, items, all)
        HomeLook.LEAD -> LeadCarousel(title, items, all)
        HomeLook.PLAIN -> PlainCards(title, items, all)
        HomeLook.COVER_GRID -> if (variant == LookVariant.FEATURED) HomeFeaturedGrid(title, items, all)
            else HomeCoverGrid(title, items, LocalCoverGridSize.current, all)
        else -> if (slim) HomeSlim(id, title, items, open, play, songs)
            else TileGrid(title, items.map { GridTile(it.key, it.title, it.coverArt, it.colors, onClick = it.open, songIds = it.songIds, covers = it.mosaic, own = it.own) }, gridSize, all)
    }
}

/** What Play on [item] starts: the item's own, else its songs, else the row's ([play]); null when nothing here plays. */
@Composable
internal fun playStart(item: HomeItem, play: (() -> Unit)?): (() -> Unit)? {
    item.play?.let { return it }
    if (play != null || item.songs.isEmpty()) return play
    val graph = LocalGraph.current
    return { graph.player.play(item.songs) }
}

/** The columns and rows of the row being drawn as a cover grid (#1263): Arrange Home's choice for it. */
val LocalCoverGridSize = androidx.compose.runtime.compositionLocalOf { app.siansa.data.CoverGridSize.DEFAULT }

/**
 * Any row as a grid (#1263): its first cards in [size]'s columns and rows across the screen, as many as a phone has room
 * for with their names ([CoverGridSize.onPhone]) and more on a tablet ([coverGridColumns]), each a square as wide as a column, with its own picture: an album its
 * cover, a mix its own or four of its covers, an artist its round photo, one without a cover its colours. Each name is
 * under its picture, or on it as the row's Names says; a picture with its name on it says it too ([contentDescription]).
 */
@Composable
fun HomeCoverGrid(title: String, items: List<HomeItem>, size: app.siansa.data.CoverGridSize, onOpenAll: (() -> Unit)? = null) {
    val wide = LocalConfiguration.current.screenWidthDp
    val columns = coverGridColumns(size.onPhone.columns, wide, items.size)
    // A tablet's more columns are whole lines, never one card alone on the next.
    val shown = items.take(columns * size.onPhone.rows).let { if (columns > size.onPhone.columns) it.take(it.size / columns * columns) else it }
    if (shown.isEmpty()) return
    // A round photo has its name under it wherever the row's names go, so a row of them is spaced as one with names under.
    val named = LocalCardNames.current != app.siansa.data.CardNames.ON || shown.all { it.round }
    Column(Modifier.testTag("homeCoverGrid")) {
        RowTitle(title, onOpenAll)
        // Pictures with their names on them stand one gap apart both ways; a name under one needs more room below it.
        Column(Modifier.padding(horizontal = Space.Page), verticalArrangement = Arrangement.spacedBy(if (named) Space.Medium else Space.Small)) {
            shown.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                    row.forEach { item -> CoverGridCell(item, named, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * A cover grid with one featured: the row's first card two by two, its name and line on it over a
 * soft fade, and the next five small around it (two beside it, three under), each named on its cover. On a tablet they're
 * all beside it, in two lines.
 */
@Composable
fun HomeFeaturedGrid(title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)? = null) {
    if (items.isEmpty()) return
    val first = items.first()
    val across = columnsFor(LocalConfiguration.current.screenWidthDp)
    val wide = across > GRID_COLUMNS
    // Beside the featured one on a tablet: two lines of as many as there's room for, or as there are.
    val beside = if (wide) ((items.size - 1) / 2).coerceIn(1, across - 2) else 1
    val rest = items.drop(1).take(if (wide) beside * 2 else FEATURED_AROUND)
    Column(Modifier.testTag("homeFeaturedGrid")) {
        RowTitle(title, onOpenAll)
        // Every gap the same: the squares are sized from the three-column cell, the featured one two
        // cells and a gap, so it's as tall as the two beside it and their gap. Shared by weight (2 to 1) it came out
        // shorter, and the gap under it wider than the others.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Space.Page)) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            // The grids' one gap: as an even cover grid's.
            val gapPx = with(density) { Space.Small.roundToPx() }
            val (cellPx, bigPx) = featuredSquares(constraints.maxWidth, gapPx, across)
            val cell = with(density) { cellPx.toDp() }
            val big = with(density) { bigPx.toDp() }
            Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                    NamedSquare(first, featured = true, Modifier.size(big))
                    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                        rest.take(beside * 2).chunked(beside).forEach { line ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                                line.forEach { NamedSquare(it, featured = false, Modifier.size(cell)) }
                            }
                        }
                    }
                }
                if (rest.size > beside * 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                        rest.drop(beside * 2).forEach { NamedSquare(it, featured = false, Modifier.size(cell)) }
                    }
                }
            }
        }
    }
}

/**
 * The sides of a featured cover grid's squares, in px, for a row [width] wide with [gap] between squares: a cell of the
 * [columns] (three on a phone), and the featured one, two cells and the gap between them.
 */
internal fun featuredSquares(width: Int, gap: Int, columns: Int = GRID_COLUMNS): Pair<Int, Int> {
    val cell = ((width - (columns - 1) * gap) / columns).coerceAtLeast(0)
    return cell to 2 * cell + gap
}

/** How many small cards are round the featured one: two beside it, three under. */
private const val FEATURED_AROUND = 5

/** A square of a featured cover grid: its picture, its name (and on the featured one its line) over a soft fade. */
@Composable
private fun NamedSquare(item: HomeItem, featured: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(Corner.Piece)
    Box(
        modifier
            .aspectRatio(1f)
            .clip(shape)
            .clickable(onClickLabel = "Open ${item.title}", onClick = item.open)
            .semantics(mergeDescendants = true) {}
            .testTag(if (featured) "homeFeatured" else "homeCoverGridCell"),
    ) {
        CardPicture(item.mosaic, item.coverArt, item.colors, item.title, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(0.dp), if (featured) 600 else 300, own = item.own,
            nameOver = true, songIds = item.songIds, artists = item.artists, round = item.round) { paint ->
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    // Its own deep shade, easing in.
                    .nameFoot(paint, if (featured) Space.Large else Space.Section)
                    .padding(start = Space.Small, end = Space.Small, top = if (featured) Space.Large else Space.Section, bottom = Space.Small),
                verticalArrangement = Arrangement.spacedBy(Space.Tight),
            ) {
                WholeWordsText(item.title, (if (featured) TextStyles.Heading else TextStyles.Detail.medium).copy(fontWeight = FontWeight.ExtraBold),
                    color = nameInk(), maxLines = if (featured) 2 else 3)
                val line = item.subtitle.ifBlank { item.meta }
                // No line on Siansa Beats' covers: the ones with their name written on them have no room for it.
                if (featured && line.isNotBlank() && !beatsDraws(item.own)) {
                    Text(line, style = TextStyles.Small, color = nameInk().copy(alpha = 0.82f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun CoverGridCell(item: HomeItem, named: Boolean, modifier: Modifier) {
    val shape = if (item.round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(Corner.Piece)
    // A round photo has no name on it: an artist's is under it wherever the row's names go.
    @Suppress("NAME_SHADOWING")
    val named = named || item.round
    Column(
        modifier
            .holdClickable(onClickLabel = "Open ${item.title}", onClick = item.open, onLongClick = item.hold)
            .semantics(mergeDescendants = true) { if (!named) contentDescription = item.title }
            .testTag("homeCoverGridCell"),
    ) {
        val square = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)
        when {
            // An artist keeps its round photo whatever the row's pictures.
            item.round && item.coverArt != null -> LocalCoverDraw.current(item.coverArt, 300, square, shape, null)
            item.round -> Box(square.background(Brush.linearGradient(listOf(item.colors.first, item.colors.second))))
            else -> CardPicture(item.mosaic, item.coverArt, item.colors, item.title, square, shape, 300, showName = !named, songIds = item.songIds, artists = item.artists, own = item.own,
                // Under it, it's not on it as well.
                names = if (named) false else namesOnPicture(), line = item.subtitle)
        }
        if (named) {
            Text(item.title, style = TextStyles.Detail, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = if (item.round) androidx.compose.ui.text.style.TextAlign.Center else null,
                modifier = Modifier.fillMaxWidth().padding(top = Space.Tight))
        }
    }
}

/**
 * Any row as a carousel: its items as big covers to flick through, the one in the middle in focus,
 * its name and what it is under the row ([RecordCrate], as Siansa Beats' mixes are).
 */
@Composable
private fun HomeCarouselLook(title: String, items: List<HomeItem>, openAll: (() -> Unit)? = null) {
    RowTitle(title, openAll)
    RecordCrate(items.map(::crateRecordOf), Modifier.testTag("homeLookCarousel"))
}

/** A Home item as a carousel's sleeve: a mix's covers or its one cover, else its colours; under it the small line, else the third. */
internal fun crateRecordOf(item: HomeItem): CrateRecord = CrateRecord(
    key = item.key,
    name = item.title,
    caption = item.subtitle.ifBlank { item.meta },
    // All of a mix's covers, so that the row's Pictures can show four of them, as its tiles do.
    covers = item.mosaic.ifEmpty { listOf(item.coverArt) },
    songs = emptyList(),
    onOpen = item.open,
    colors = item.colors,
    round = item.round,
    onHold = item.hold,
    own = item.own,
)

/** A row of Home as a list ([ListShelf]): all of its things, however many. */
@Composable
private fun HomeList(title: String, items: List<HomeItem>, open: () -> Unit) {
    val playback = rememberRowPlayback(items)
    ListShelf(title, items.map { item ->
        CoverRowAction(coverRowOf(item), playback.playing(item), item.open, item.play?.let { { playback.press(item) } }, emptyList(), item.hold,
            seen = beatsCover(item.own, tiny = true) ?: topCover(item.mosaic, item.coverArt), songIds = item.songIds) { m -> ItemArt(item, m) }
    }, open)
}

/** A Home item as a line of a list: its title, then its subtitle and what more there is; colours where there's no cover. */
internal fun coverRowOf(item: HomeItem, cover: String? = item.coverArt): app.siansa.mix.CoverRow = app.siansa.mix.CoverRow(
    key = item.key,
    kind = app.siansa.mix.CoverRow.Kind.OTHER,
    cover = cover,
    small = item.subtitle,
    title = item.title,
    meta = item.meta,
    progress = item.progress,
    colors = if (cover == null) argb(item.colors.first) to argb(item.colors.second) else null,
    round = item.round,
)

private fun argb(c: Color): Long = c.toArgb().toLong() and 0xFFFFFFFFL

@Composable
internal fun HomeItemTile(item: HomeItem, tile: androidx.compose.ui.unit.Dp = TILE) {
    val names = LocalCardNames.current
    if (!item.round && (item.mosaic.isNotEmpty() || names == app.siansa.data.CardNames.ON)) {
        // A mix (or, with names on the picture, any cover): its picture in the row's style, its name and line under it
        // or on it, as the row's Names choice says.
        val on = names == app.siansa.data.CardNames.ON
        Column(Modifier.width(tile).clickable(onClickLabel = "Open ${item.title}", onClick = item.open).testTag("homeLookTile")) {
            // Siansa Beats writes the name on its own cover: only the line goes under it then.
            val written = on && beatsNames(item.own)
            CardPicture(item.mosaic, item.coverArt, item.colors, item.title, Modifier.fillMaxWidth().aspectRatio(1f), songIds = item.songIds, artists = item.artists, own = item.own,
                names = namesOnPicture(), line = item.subtitle)
            // On Auto, a picture with its name on it has just its line under it.
            val style = LocalPictureStyle.current
            val namesItself = androidx.compose.runtime.remember(style, item.mosaic, item.coverArt) { pictureNamesItself(style, item.mosaic, item.coverArt) }
            val named = names == app.siansa.data.CardNames.AUTO && namesItself
            if (!on || written) TileNames(item.title, item.subtitle, showTitle = !named && !written)
        }
    } else if (item.coverArt != null) {
        AlbumTile(item.title, item.subtitle, item.coverArt, item.open, Modifier.width(tile).testTag("homeLookTile"), round = item.round, onLongClick = item.hold)
    } else {
        GradientTile(title = item.title, colors = item.colors, onClick = item.open, size = tile, modifier = Modifier.testTag("homeLookTile"), songIds = item.songIds)
    }
}

/**
 * A tile's name and line under its picture: two lines each, so a long one (its genres) isn't cut
 * off after a few words.
 */
@Composable
internal fun TileNames(title: String, line: String, showTitle: Boolean = true) {
    @Suppress("NAME_SHADOWING")
    val line = if (LocalCardLines.current) line else ""
    if (!showTitle && line.isBlank()) return
    Spacer(Modifier.height(Space.Small))
    // As tall as the row's tallest words: a long name swiped in doesn't push the page down.
    Column(Modifier.heightIn(min = LocalTileWordsMin.current)) {
        val look = tileNamesWords()
        if (showTitle) Text(title, style = look.name, maxLines = look.nameLines, overflow = TextOverflow.Ellipsis)
        if (line.isNotBlank()) Text(line, style = look.line, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = look.lineLines, overflow = TextOverflow.Ellipsis)
    }
}

/** How [TileNames] sets a tile's name and line: two lines each. */
@Composable
internal fun tileNamesWords(): TileWordsLook = TileWordsLook(
    TextStyles.Detail.copy(fontWeight = FontWeight.Medium), 2, TextStyles.Small, 2)

/**
 * A row of [HomeItemTile]s or [MixMosaicTile]s, each [tile] wide, as tall as its tallest tile from the start: the words under every
 * picture keep the room the longest of them takes, so swiping a long name in moves nothing.
 */
@Composable
internal fun SteadyTiles(items: List<HomeItem>, tile: androidx.compose.ui.unit.Dp, row: @Composable () -> Unit) {
    val names = LocalCardNames.current
    val lines = LocalCardLines.current
    val style = LocalPictureStyle.current
    // What each tile says under its picture, as HomeItemTile decides it.
    val round = items.filter { it.round }.map { TileWords(it.title, if (lines) it.subtitle else "") }
    val pictured = if (names == app.siansa.data.CardNames.ON) items.filter { beatsNames(it.own) }.map { TileWords("", if (lines) it.subtitle else "") } else items.filter { !it.round && it.mosaic.isNotEmpty() }.map {
        val named = names == app.siansa.data.CardNames.AUTO && pictureNamesItself(style, it.mosaic, it.coverArt)
        TileWords(if (named) "" else it.title, if (lines) it.subtitle else "")
    }
    val tallest = maxOf(tileWordsHeight(round, tile, albumTileWords(round = true)), tileWordsHeight(pictured, tile, tileNamesWords()))
    CompositionLocalProvider(LocalTileWordsMin provides tallest, content = row)
}

/**
 * The row's Pictures for a picture seen small, or filling a hero: one cover where Auto would put it on its own light, or
 * where Siansa Beats' cover is asked for and [own] is none.
 */
@Composable
internal fun plainStyle(own: String?): app.siansa.data.PictureStyle = LocalPictureStyle.current.let {
    if (it == app.siansa.data.PictureStyle.AUTO || (it == app.siansa.data.PictureStyle.BEATS && own == null)) app.siansa.data.PictureStyle.COVER else it
}

/** An item's picture where it's seen small and its name stands beside it: a colour block for one without a cover. [onCard]: on a card in its colour. */
@Composable
internal fun ItemArt(item: HomeItem, modifier: Modifier, onCard: Boolean = false) {
    val shape = if (item.round) CircleShape else RoundedCornerShape(Corner.Piece)
    if (!item.round) CardPicture(item.mosaic, item.coverArt, item.colors, item.title, modifier, shape, if (beatsDraws(item.own)) TINY_PICTURE else 300, names = false, style = plainStyle(item.own), songIds = item.songIds, artists = item.artists, own = item.own, onCard = onCard)
    else if (item.coverArt != null) LocalCoverDraw.current(item.coverArt, 300, modifier, shape, null)
    else Box(modifier.clip(shape).background(Brush.linearGradient(listOf(item.colors.first, item.colors.second))))
}

/** One item as a line: its picture, its name and its small line. A tap opens it (or plays it, with Play on tap); held, the other. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun HomeListRow(item: HomeItem) {
    Row(
        Modifier.fillMaxWidth().holdClickable(onClick = item.open, onLongClick = item.hold).padding(horizontal = Space.Page, vertical = Space.Small).testTag("homeLookListRow"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemArt(item, Modifier.size(48.dp))
        Spacer(Modifier.width(Space.Medium))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.subtitle.isNotBlank()) {
                Text(item.subtitle, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Opens the list of a row's items (its title and the items): what a row's title does when the row has no page of its
 * own. Home gives it ([HomeRowList]); without one (a picture, a test) the title opens the first item, as before.
 */
val LocalOpenRow = androidx.compose.runtime.staticCompositionLocalOf<((String, List<HomeItem>) -> Unit)?> { null }

/**
 * The row whose list is open: kept while the app runs, as its items carry what a tap on each does. After the app was
 * closed in the background there's none, and the page goes back to Home.
 */
object HomeRowList {
    @Volatile var shown: Pair<String, List<HomeItem>>? = null
    const val ROUTE = "row-list"
}

/** Every item of a Home row, listed ([HomeRowList]): a mix, an album, an artist or a shortcut a line, opened by a tap. */
@Composable
fun HomeRowListScreen(nav: androidx.navigation.NavController) {
    val row = HomeRowList.shown
    if (row == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { nav.back() }
        return
    }
    val (title, items) = row
    Screen(title, nav) { padding ->
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxWidth().testTag("homeRowList"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = Space.Small, bottom = bottomBarPadding(Space.Section)),
        ) {
            items(items.size, key = { items[it].key }) { i -> HomeListRow(items[i]) }
        }
    }
}

/**
 * A row as one slim card ([LookVariant.WIDE]): the mix it's about to play, or for a row of albums the row itself, with
 * the first of them named. The card has no title over it, so a tap on it opens the whole row; only its ▶ plays (issue #730).
 */
@Composable
private fun HomeSlim(id: String, title: String, items: List<HomeItem>, open: () -> Unit, play: (() -> Unit)?, songs: List<Song>) {
    val first = items.first()
    val mix = first.own != null || first.mosaic.isNotEmpty()
    val shown = if (mix) first.copy(open = open) else HomeItem(id, title, items.take(3).joinToString(" · ") { it.title }.takeIf { LocalCardLines.current }.orEmpty(),
        first.coverArt, first.colors, first.round, open, songs = songs)
    val start = if (mix) first.play ?: play else play
    val playback = rememberRowPlayback(listOf(shown))
    SlimCard(shown, Modifier.padding(start = Space.Page, end = Space.Page, top = bareGap()), start?.let { { playback.press(shown, it) } }, playback.playing(shown), opens = title)
}

/**
 * One slim card as wide as the page: [item]'s small picture, its name and line, and ▶ ([onPlay]) at its end; without
 * one, only a tap, which opens it. In its picture's colour, as a hero is.
 */
@Composable
internal fun SlimCard(
    item: HomeItem, modifier: Modifier = Modifier, onPlay: (() -> Unit)? = null, playing: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null, opens: String = item.title,
) {
    val cover = beatsCover(item.own, tiny = true) ?: topCover(item.mosaic, item.coverArt)
    val paint = cardPaint(item.colors, cover, item.songIds)
    Box(
        modifier.fillMaxWidth().clip(glassPieceShape).cardFill(paint, glassPieceShape)
            .holdClickable(onClickLabel = "Open $opens", onLongClick = item.hold, onClick = item.open).testTag("slimCard"),
    ) {
        CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides paint.text) {
            // Large text makes the card taller than its square: without a cover the square's colour goes all the way down.
            val tall = if (cover == null) Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min) else Modifier
            Row(tall.heightIn(min = QUICK_TILE_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                if (cover != null) ItemArt(item, Modifier.size(QUICK_TILE_HEIGHT), onCard = true)
                else NoCoverSquare(item.colors, paint, icon, Modifier.fillMaxHeight())
                Column(Modifier.weight(1f).padding(horizontal = Space.Medium, vertical = Space.Small)) {
                    Text(item.title, style = TextStyles.Detail.copy(fontWeight = FontWeight.SemiBold), color = paint.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.subtitle.isNotBlank()) Text(item.subtitle, style = TextStyles.Small, color = paint.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (onPlay != null) Box(Modifier.padding(end = Space.Tight)) { GlassPlay(playing, if (playing) "Pause ${item.title}" else "Play ${item.title}", Modifier.testTag("slimCardPlay"), SLIM_PLAY, onPlay) }
            }
        }
    }
}

private val SLIM_PLAY = 32.dp

private val TILE = HOME_TILE
private val TILE_SMALL = 100.dp

/** A tile's width for the row's Size: Big as Home's tiles have always been, Small narrower. */
internal fun tileWidth(size: app.siansa.data.CrateSize): androidx.compose.ui.unit.Dp =
    if (size.now == app.siansa.data.CrateSize.SMALL) TILE_SMALL else TILE

/** One tile of a [TileGrid]: as a shortcut, its cover (or its colours and an icon) and its name. */
data class GridTile(
    val key: String,
    val title: String,
    val coverArt: String?,
    val colors: Pair<Color, Color>? = null,
    val icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    val onClick: () -> Unit,
    /** What it is ("Mix", "Album"…), under its name on a slim card. */
    val subtitle: String = "",
    /** A mix's songs and their covers, for its row's Colours (Mood) and Pictures. */
    val songIds: List<String> = emptyList(),
    val covers: List<String?> = emptyList(),
    /** The cover Siansa Beats drew for it, for that choice of Pictures. */
    val own: String? = null,
    /** Plays it straight away, from a slim card's ▶; without one it only opens. */
    val play: (() -> Unit)? = null,
    /** Its songs, when known, or the page of the album or playlist it starts: while it plays, a slim card's ▶ is ⏸. */
    val songs: List<Song> = emptyList(),
    val page: String = "",
)

/** The layout chosen for the row being drawn ([app.siansa.data.LookVariant], Arrange Home): null as before. */
val LocalLookVariant = androidx.compose.runtime.compositionLocalOf<app.siansa.data.LookVariant?> { null }

/** A slim card for each of [items], one under the other: its ▶ is ⏸ while its songs play, and then pauses them. */
@Composable
internal fun SlimShortcuts(items: List<HomeItem>, icons: List<androidx.compose.ui.graphics.vector.ImageVector?>, playback: RowPlayback) {
    items.forEachIndexed { i, item ->
        SlimCard(item, onPlay = item.play?.let { { playback.press(item) } }, playing = playback.playing(item), icon = icons[i])
    }
}

/** A shortcut as a thing any card type can draw. */
internal fun GridTile.asItem(): HomeItem = HomeItem(key, title, subtitle, coverArt, colors ?: tileColors(title), open = onClick, play = play,
    mosaic = covers, own = own, songs = songs, songIdList = songIds, page = page)

/** Shortcuts in the row's layout: small tiles two a row (their pictures filling their end, or small on it), or a slim card for each with its Play. */
@Composable
fun ShortcutTiles(tiles: List<GridTile>, variant: LookVariant?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        if (LookVariant.shown(HomeLook.GRID, variant) == LookVariant.WIDE) {
            val lines = LocalCardLines.current
            val items = tiles.map { t -> t.asItem().let { if (lines) it else it.copy(subtitle = "") } }
            SlimShortcuts(items, tiles.map { it.icon }, rememberRowPlayback(items))
            return@Column
        }
        val inset = LookVariant.shown(HomeLook.GRID, variant) == LookVariant.INSET
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                row.forEach { t ->
                    QuickTile(t.title, t.coverArt, t.colors, t.onClick, Modifier.weight(1f).testTag("tileGridTile"), icon = t.icon,
                        songIds = t.songIds, covers = t.covers, own = t.own, inset = inset)
                }
                repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * The Shortcuts card's look for any card or row of Home: its title (tapped, [onOpenAll]), then
 * small tiles two to a row, at most [most] ([GRID_LOOK_MOST], four rows).
 */
@Composable
fun TileGrid(title: String, tiles: List<GridTile>, most: Int, onOpenAll: (() -> Unit)? = null) {
    val shown = tiles.take(most.coerceIn(2, GRID_LOOK_MOST))
    if (shown.isEmpty()) return
    Column(Modifier.testTag("tileGrid")) {
        RowTitle(title, onOpenAll)
        ShortcutTiles(shown, LocalLookVariant.current, Modifier.padding(horizontal = Space.Page))
    }
}

/** The most small tiles a row as Shortcuts shows: four rows of two. */
const val GRID_LOOK_MOST = app.siansa.data.HomeLook.GRID_MOST

/** How many small tiles a Home row as Shortcuts shows (Arrange Home): [titledItem] sets it per row. */
val LocalGridSize = androidx.compose.runtime.compositionLocalOf { GRID_LOOK_MOST }
