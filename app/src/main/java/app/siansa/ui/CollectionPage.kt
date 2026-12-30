package app.siansa.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.rounded.Radio
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.rememberCoroutineScope
import app.siansa.data.cover
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import app.siansa.data.normalizeKey
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import app.siansa.log.AppLog
import app.siansa.mix.GenreRadio
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.Song
import app.siansa.data.discHeaders
import app.siansa.offline.OfflineItem
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Size

/**
 * The page used for albums, playlists, mixes and radios: the cover's colour runs down from the top
 * into the page, the title pushes the cover up as you scroll while it shrinks and fades ([ScrollingCover]), and the title bar takes on the
 * cover's colour once the cover is gone. With [coverId], its buttons take that cover's colour while
 * Style's Dynamic colours on pages is on (issue #1028).
 */
@Composable
fun CollectionPage(
    nav: NavController,
    title: String,
    color: Color,
    songs: List<Song>?,
    // The cover whose colour the page's buttons take, with Dynamic colours on pages (issue #1028).
    coverId: String? = null,
    error: String? = null,
    cover: @Composable (Modifier) -> Unit,
    header: @Composable ColumnScope.() -> Unit,
    numbered: Boolean = false,
    discTitles: Map<Int, String> = emptyMap(),
    showCovers: Boolean = true,
    // The line under each song's title; by default its artist and album.
    subtitleOf: ((Song) -> String?)? = null,
    // What the download button keeps on the phone; null shows no button (mixes, radios).
    offline: OfflineItem? = null,
    // Signs at the right of the title bar (a playlist being checked).
    actions: @Composable () -> Unit = {},
    // "Find similar albums" beside Shuffle (album pages, issue #228); null shows no button.
    onSimilar: (() -> Unit)? = null,
    // Every list Siansa put together (a mix, a radio, a vibe, a song path): its + saves it as a playlist, named [title].
    saveAsPlaylist: Boolean = false,
    // Every song of it, where [songs] are only the downloaded ones: what its download keeps, and Save as playlist saves.
    wholeSongs: List<Song>? = null,
    // Extra items in a song's ⋮ menu, by its position in [songs].
    songMenu: (@Composable (index: Int, song: Song, close: () -> Unit) -> Unit)? = null,
    // Takes the songs at these positions in [songs] out of the list (your own playlist), false when it can't
    // just now; null where they can't be.
    onRemoveSongs: ((places: List<Int>, done: () -> Unit) -> Unit)? = null,
    // The song heard last on an album you stopped part way (issue #367), by position, with its note.
    lastPlayed: Pair<Int, String>? = null,
    /** The album's + (issue #1331): opens its own sheet. Without it the + opens the page's ([PageActionsSheet]). */
    onAlbumPlus: (() -> Unit)? = null,
    // Where Play continues an album you stopped part way (issue #965, was "Continue from" #367): Play shows it.
    resume: PlayResume? = null,
    // What the quick-scroll handle says for a song (a letter, a month); by default where it is in the list.
    scrollLabel: ((index: Int, song: Song) -> String?)? = null,
    footer: LazyListScope.() -> Unit = {},
    // What belongs to the list and sits over it, under the dock: a list's sort.
    aboveList: @Composable ColumnScope.() -> Unit = {},
    // False for a page whose cover Siansa draws (a radio): Home's shortcut shows that, not its first song's cover.
    shortcutCover: Boolean = true,
    // What the + sheet pins to Home: this page, or a mix by its kind
    // ([app.siansa.data.shortcutRoute]); "" for no pin.
    pinRoute: String? = null,
    // A list too long to queue whole (a genre): Play calls this with no song (the list from its top), a song with that
    // song (the list from it), and there's no Add all to queue or DJ mix.
    playAs: ((first: Song?) -> Unit)? = null,
    // With [playAs]: Shuffle, a line of its + sheet.
    shuffleAs: (() -> Unit)? = null,
    // With [playAs]: Play's colour (a genre's own).
    playColour: Color? = null,
    // The page's own lines at the end of its + sheet (a playlist's Rename and picture); each closes the sheet.
    sheetExtras: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
    // The title under the cover: it rides up with the page and glides into the title bar (as an artist's name). False: no title under the cover (a genre's is on its cover), and the bar shows it as before.
    showTitle: Boolean = true,
    // A page whose cover Siansa draws (a radio, a mix): the cover's own colour, which Play takes with Dynamic colours
    //. Without it, or a [coverId], the page's [color] does.
    coverColour: Color? = null,
    // The heart beside Play on the dock (an album's, a radio's, a genre's); null for none.
    rowExtras: (@Composable () -> Unit)? = null,
    // A new set of songs (a radio, a card): right of Play on the dock, facing the heart; without one ([rowExtras]) in the +.
    onNewPicks: (() -> Unit)? = null,
    // A page's own Home pin (a vibe's), in the card's place in the + sheet.
    homePin: PinToggle? = null,
    // The colours of a page without a [coverId], for its background on Aura: its drawn cover's two, or a mix's covers'.
    tones: CoverTones? = null,
) {
    val graph = LocalGraph.current
    val player by graph.player.state.collectAsStateWithLifecycle()
    // This page as Home's shortcuts open it again (issue #271): its route with the ids filled in.
    val route = remember(nav.currentBackStackEntry) { nav.currentBackStackEntry?.let { routeOf(it.destination.route, it.arguments) } }
    fun notePlayed() {
        val r = route ?: return
        val cover = if (shortcutCover) songs?.firstOrNull()?.cover else null
        graph.playingFrom.note(r, title)
        graph.scope.launch { graph.recentPlays.note(r, title, cover) }
    }
    val listState = rememberLazyListState()
    // Its songs can be ticked (issue #2083); a list too long to take whole has no Select all.
    val tickList = rememberTickList("songs", songs, all = playAs == null, remove = onRemoveSongs)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val coverSize = pageCoverSize()
    val coverPx = with(density) { coverSize.toPx() }
    val scrolled by remember {
        derivedStateOf { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 100_000f }
    }
    // Room after a short page's last row (issue #723), so every page can scroll its cover away: a single's title comes
    // up under the title bar like a long album's, instead of the cover fading and leaving its space empty (#682). It's
    // worked out once the last row is in view, from the rows alone, so it never changes because of itself.
    var roomPx by remember { mutableFloatStateOf(0f) }
    val loaded = songs != null
    // On a short page, room enough past the cover to bring the title under the bar.
    val glideRoomPx = with(density) { GlassBar.TITLE_ROOM.toPx() }
    LaunchedEffect(listState, coverPx, loaded) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastRow = info.visibleItemsInfo.firstOrNull { it.index == info.totalItemsCount - 2 }
            if (!loaded || listState.firstVisibleItemIndex != 0 || lastRow == null) null
            else roomBelow(
                maxScrollPx = rowsPastScreen(
                    scrolledPx = listState.firstVisibleItemScrollOffset.toFloat(),
                    lastBottomPx = (lastRow.offset + lastRow.size).toFloat(),
                    viewportEndPx = info.viewportEndOffset.toFloat(),
                    afterPaddingPx = info.afterContentPadding.toFloat(),
                ),
                // Enough to scroll the cover away, and the title all the way into the bar.
                coverPx = maxOf(coverPx, (coverPx + glideRoomPx) / FULL_FADE),
            )
        }.filterNotNull().collect { roomPx = it }
    }
    val progress = (scrolled / coverPx).coerceIn(0f, 1f)
    // The glass bar (GlassBar): it comes in as the page's title goes under it, in one step.
    val statusPx = WindowInsets.statusBars.getTop(density).toFloat()
    val barPx = with(density) { GlassBar.HEIGHT.toPx() }
    val measurer = rememberTextMeasurer()
    // Measured here, above the page's own type ([GlassType] below): in the look's font, as it is drawn.
    val baseTitleStyle = TextStyles.Headline.copy(fontWeight = FontWeight.ExtraBold, fontFamily = LocalGlassLook.current.font.family())
    val titleWidthPx = with(density) { (LocalConfiguration.current.screenWidthDp.dp - Space.Page * 2).toPx() }
    val titleStyle = remember(title, baseTitleStyle, titleWidthPx) { fitOneLine(measurer, title, baseTitleStyle, titleWidthPx) }
    var pageTop by remember { mutableFloatStateOf(0f) }
    // Where the page's own title is on the screen (its top, from the page's top) and how tall, as it scrolls.
    var titleTop by remember { mutableStateOf<Float?>(null) }
    var titleHeight by remember { mutableIntStateOf(0) }
    val headerInView = listState.firstVisibleItemIndex == 0
    val barStep = when {
        !headerInView -> 1f
        // A page without a title of its own under the cover: as the cover scrolls away.
        !showTitle -> ((scrolled - coverPx * 0.8f) / (coverPx * 0.3f)).coerceIn(0f, 1f)
        else -> titleTop?.let { GlassBar.step(it, titleHeight.toFloat(), statusPx + barPx, with(density) { GlassBar.LEAD.toPx() }) } ?: 0f
    }
    val washPx = statusPx + barPx + with(density) { GlassBar.TAIL.toPx() }
    val surface = MaterialTheme.colorScheme.surface
    // The page's colour, on under the first rows: it goes as the cover does. Made once, not on every scrolled pixel.
    val aura = if (LocalGlassLook.current.pageBackground == app.siansa.data.PageBackground.AURA) rememberPageAura(coverId, tones, color) else null
    @Suppress("NAME_SHADOWING")
    val color = aura?.first() ?: color
    val wash = remember(color, aura, surface, coverPx) {
        val there = { 1f - smooth((scrolled / coverPx).coerceIn(0f, 1f)) }
        if (aura != null) Modifier.pageAura(aura, surface, there) else Modifier.pageWash(color, surface, there)
    }
    val arrow = pageArrow(surface, MaterialTheme.colorScheme.onSurface, 1f - smooth(progress), statusPx + barPx / 2f, scrolled, density.density, barStep)
    // Albums with several discs get a heading above each disc (its title, or "Disc 2").
    val discs = remember(songs, numbered, discTitles) { if (numbered && songs != null) discHeaders(songs, discTitles) else emptyMap() }
    val positions = remember(songs, discs) { FastScroll.positions(songs?.size ?: 0, headers = 1, headed = discs.keys) }

    // Dynamic colours: the cover's colour for Play only (BigPlayButton reads it). A page without a picture (a radio, a
    // mix, a card) takes its own cover's colour, so every Play button follows the switch.
    val backdrop = pageBackdrop(surface, color)
    val fromCover = rememberPageColours(coverId, backdrop, where = "Page \"$title\"", tint = color)
    val pageSettings by graph.settings.state.collectAsStateWithLifecycle()
    val dynamicOn = pageSettings.dynamicColours
    val ownColours = remember(coverId, coverColour, color, backdrop, dynamicOn) {
        if (dynamicOn && coverId == null) CoverPaint.play(coverColour ?: color, backdrop) else null
    }
    val playColours = fromCover ?: ownColours
    CompositionLocalProvider(LocalPlayColours provides playColours) {
    GlassType {
    // The page's scroll bar (issue #1780): by the edge anywhere, smooth from top to bottom; a sorted list's letter or
    // month in the bubble, nothing for the page's own order.
    ListScrollBox(
        listState,
        Modifier.fillMaxSize().background(surface).onGloballyPositioned { pageTop = it.positionInRoot().y },
        labelAt = { i -> songs?.let { list -> FastScroll.itemAt(positions, i).let { k -> list.getOrNull(k)?.let { song -> scrollLabel?.invoke(k, song) } } } },
        // The cover, title and Play: no bar over them (issue #1790).
        headerItems = 1,
    ) {
        if (showCovers && songs != null) {
            val covers = remember(songs) { songs.map { it.cover } }
            PrefetchCovers(listState.firstVisibleItemIndex, listState.layoutInfo.visibleItemsInfo.size, covers, 150)
        }
        // The page's colour behind what scrolls, which dissolves into it under the bar.
        GlassBarFill(color, with(density) { washPx.toDp() }, amount = { barStep })
        val firstCover = if (shortcutCover) songs?.firstOrNull()?.cover else null
        val pageButtons: @Composable () -> Unit = {
            ActionRow(
                songs.orEmpty(), offline, onSimilar,
                title = title,
                sheetCover = coverId ?: firstCover,
                // Not before the page has its name.
                pin = (pinRoute ?: route)?.takeIf { it.isNotBlank() && title.isNotBlank() }?.let { PagePin(it, title, firstCover) },
                wholeSongs = wholeSongs ?: songs.orEmpty(),
                onPlayed = ::notePlayed, saveAs = title.takeIf { saveAsPlaylist && playAs == null },
                playAs = playAs,
                shuffleAs = shuffleAs,
                playColour = playColour,
                sheetExtras = sheetExtras,
                // Shuffle is a plain shuffle: a DJ mix starts only from now playing.
                resume = resume,
                rowExtras = rowExtras, onAlbumPlus = onAlbumPlus, onNewPicks = onNewPicks, homePin = homePin,
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().cutUnderBar({ washPx }, { barStep }),
            contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Large)),
        ) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .then(wash)
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = Space.Page, end = Space.Page),  // spacing: exact (below the top bar)
                ) {
                    // The title pushes the cover up as it shrinks and fades, a page's gap between them all the way.
                    ScrollingCover({ scrolled }) {
                        // The page's picture has a card's corner, from the look.
                        Box(Modifier.size(coverSize).shadow(18.dp, glassCardShape).clip(glassCardShape).testTag("collectionCover")) {
                            cover(Modifier.size(coverSize))
                        }
                    }
                    // The title and details under the picture, then the dock (style kit › Page buttons), then what
                    // belongs to the list (its sort). A genre's dock stays under its details.
                    // The head (title, details) is centred on the dock under it.
                    val centred = true
                    CompositionLocalProvider(LocalHeadCentred provides centred) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start) {
                        if (showTitle) {
                            // It scrolls with the page, and fades out as it goes under the bar, whose own comes in.
                            Text(
                                title,
                                style = titleStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = headAlign(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = GlassBar.pageTitle(barStep) }
                                    .onGloballyPositioned { titleTop = it.positionInRoot().y - pageTop; titleHeight = it.size.height }
                                    .testTag("collectionTitle"),
                            )
                            Spacer(Modifier.height(Space.Small))
                        }
                        header()
                    }
                    }
                    Spacer(Modifier.height(Space.Page))
                    ScrollingButtons({ pageTop + statusPx + barPx }, { scrolled }) { pageButtons() }
                    Column(Modifier.fillMaxWidth()) { aboveList() }
                }
            }
            when {
                songs == null && error == null -> item { LateSpinner(color = Accent) }
                error != null -> item { ErrorText(error) }
                songs != null -> {
                    // The song playing now is always marked, even when the page lists another copy of it (issue #228).
                    val playing = playingIndex(songs, player.current)
                    songs.forEachIndexed { index, song ->
                        discs[index]?.let { header ->
                            item(key = "disc-$index-${header.disc}", contentType = "disc") { DiscHeading(header.label, color) }
                        }
                        item(key = "$index-${song.id}", contentType = "song") {
                            val now = index == playing
                            val last = lastPlayed?.takeIf { it.first == index }?.second
                            val subtitle = last ?: if (subtitleOf != null) subtitleOf(song) else artistAndAlbum(song)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .then(if (last != null) Modifier.lastPlayedLine(Accent) else Modifier)
                                    .testTag(if (now) "collectionNowPlaying" else if (last != null) "collectionLastPlayed" else "collectionRow"),
                            ) {
                                SongRow(
                                    song = song,
                                    tick = TickSpot(tickList, index),
                                    onClick = { if (playAs != null) playAs(song) else graph.player.play(songs, index); notePlayed() },
                                    leading = if (numbered) song.track?.toString() ?: "${index + 1}" else null,
                                    highlighted = now,
                                    showCover = showCovers,
                                    subtitle = subtitle,
                                    nowPlaying = now,
                                    extraMenu = { close -> songMenu?.invoke(index, song, close) },
                                    subtitleAccent = last != null,
                                )
                            }
                        }
                    }
                }
            }
            footer()
            // Last: the room a short page needs to scroll its cover away (above). Nothing is drawn in it.
            item(key = "room", contentType = "room") {
                Spacer(Modifier.fillMaxWidth().height(with(density) { roomPx.toDp() }).testTag("collectionRoom"))
            }
        }

        // Shown once the cover has scrolled away, so it never covers the page's buttons. The top of the list is
        // its first song, which keeps the handle in view while you drag.
        // No Play and no heart up here: only what a page gives it.
        GlassTitleBar(title, onBack = { nav.back() }, titleAmount = { GlassBar.barTitle(barStep) }, tag = "fadingTitleBar", arrow = arrow, actions = {
            actions()
        })
    }
    }
    }
}

/**
 * How far a page's rows (and the end padding) let it scroll, once its last row is in view: below zero when they don't
 * fill the screen. A single on a tall phone doesn't: its room must fill the screen first, then add the cover's scroll
 * (issue #738; with only the cover's scroll it still couldn't scroll at all).
 */
internal fun rowsPastScreen(scrolledPx: Float, lastBottomPx: Float, viewportEndPx: Float, afterPaddingPx: Float): Float =
    scrolledPx + lastBottomPx + afterPaddingPx - viewportEndPx

/** How far the cover fades out entirely: the title bar is solid once the page has scrolled this far. */
internal const val FULL_FADE = 1.1f

/**
 * The room to add after a page's last row (issue #723) so it can scroll [FULL_FADE] covers: the cover then fades
 * out as the title comes up under the title bar, as on a long album. [maxScrollPx] is how far its rows alone let it
 * scroll ([rowsPastScreen], below zero when they don't fill the screen); a page that scrolls far enough gets none.
 */
internal fun roomBelow(maxScrollPx: Float, coverPx: Float): Float = (coverPx * FULL_FADE - maxScrollPx).coerceAtLeast(0f)

/** The colours of a disc heading's band: [start] on the left, fading out to the right, with [text] on it. */
internal data class DiscBand(val start: Color, val text: Color)

/**
 * A band in the album's own colour behind each disc heading, so it stands out in a long track list:
 * the cover colour darkened in dark mode, a soft tint of it in light mode. The text is white or near
 * black, whichever reads better on the band.
 */
internal fun discBand(cover: Color, dark: Boolean): DiscBand {
    val start = CoverPaint.band(cover, dark)
    val text = if (start.luminance() > 0.3f) Color(0xFF1A1A1A) else Color.White
    return DiscBand(start.copy(alpha = 1f), text)
}

/** The heading above each disc of a multi-disc album. */
@Composable
private fun DiscHeading(label: String, cover: Color) {
    val band = discBand(cover, dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Space.Small, end = Space.Small, top = Space.Page, bottom = Space.Tight)
            .clip(RoundedCornerShape(Corner.Piece))
            .background(Brush.horizontalGradient(0f to band.start, 0.6f to band.start.copy(alpha = 0.75f), 1f to band.start.copy(alpha = 0f)))
            .padding(horizontal = Space.Medium, vertical = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Album, null, tint = band.text.copy(alpha = 0.85f), modifier = Modifier.size(IconSize.Normal))
        Spacer(Modifier.width(Space.Medium))
        Text(
            label,
            style = TextStyles.Detail.medium,
            fontWeight = FontWeight.Bold,
            color = band.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The page's buttons (style kit › Page buttons): the [PlayDock], whose + opens the page's sheet ([PageActionsSheet], or
 * an album's own [onAlbumPlus]). A genre (a list too long to play whole, [playAs]) has its Shuffle in the sheet.
 */
@Composable
private fun ActionRow(
    songs: List<Song>,
    offline: OfflineItem?,
    onSimilar: (() -> Unit)?,
    title: String,
    sheetCover: String?,
    pin: PagePin?,
    wholeSongs: List<Song>,
    onPlayed: () -> Unit = {},
    saveAs: String? = null,
    resume: PlayResume? = null,
    playAs: ((first: Song?) -> Unit)? = null,
    shuffleAs: (() -> Unit)? = null,
    playColour: Color? = null,
    sheetExtras: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
    rowExtras: (@Composable () -> Unit)? = null,
    onAlbumPlus: (() -> Unit)? = null,
    onNewPicks: (() -> Unit)? = null,
    homePin: PinToggle? = null,
) {
    val graph = LocalGraph.current
    // A list too long to play whole (a genre): the same dock, Play in the middle in the genre's colour; its + has
    // the two pins and Shuffle, as the list is too long to queue, download or add whole.
    if (playAs != null) {
        var pinSheet by remember { mutableStateOf(false) }
        if (pinSheet) PageActionsSheet(
            // No songs: only the pins show, and a genre's whole list needs no download state worked out.
            title = title, details = songsWord(songs.size), cover = sheetCover, pin = pin, offline = null, songs = emptyList(),
            onDismiss = { pinSheet = false }, wholeList = false, logTag = "Genre",
        ) { close ->
            if (shuffleAs != null && songs.isNotEmpty()) GenreShuffleLine { close(); shuffleAs(); onPlayed() }
            sheetExtras?.invoke(this, close)
        }
        PlayDock(
            onPlus = { pinSheet = true },
            heart = rowExtras,
            play = { GenrePlayButton(playColour ?: Accent, enabled = songs.isNotEmpty()) { playAs(null); onPlayed() } },
        )
        return
    }
    // On the bar opposite the heart; without one it would face an empty place, so it's in the + there.
    val picksInSheet = onNewPicks?.takeIf { rowExtras == null }
    var saving by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    // ⏸ while this page's songs play; it pauses them rather than starting over (issue #644).
    val playback = rememberListPlayback(songs)
    if (saving && saveAs != null) SaveAsPlaylistDialog(saveAs, wholeSongs) { saving = false }
    if (sheet) PageActionsSheet(
        title = title,
        details = songsWord(songs.size),
        cover = sheetCover,
        pin = pin,
        offline = offline,
        songs = songs,
        wholeSongs = wholeSongs,
        onDismiss = { sheet = false },
        // Nothing to queue or add from an empty playlist; its own lines stay.
        wholeList = songs.isNotEmpty(),
        homePin = homePin,
    ) { close ->
        if (picksInSheet != null) NewPicksLine { close(); picksInSheet() }
        if (saveAs != null && wholeSongs.isNotEmpty()) SaveAsPlaylistLine { close(); saving = true }
        sheetExtras?.invoke(this, close)
    }
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    ActionButtons(
        enabled = songs.isNotEmpty(),
        // An empty playlist's options are in its +, and what's done with the whole list while none of it is downloaded.
        plusEnabled = songs.isNotEmpty() || wholeSongs.isNotEmpty() || sheetExtras != null || picksInSheet != null,
        onPlus = onAlbumPlus ?: { sheet = true },
        onSimilar = onSimilar,
        onNewPicks = onNewPicks,
        // In their place where a page has neither (no sound service to find similar albums with): the sheet's Add to
        // queue, one tap away.
        onQueue = {
            val n = graph.player.addToQueue(songs)
            AppLog.i("Page", "$title: $n songs added to the queue from its buttons")
            scope.launch { snack.showSnackbar(queuedWords(n)) }
        },
        heart = rowExtras,
        onShuffle = { graph.player.play(songs, shuffle = true); onPlayed() },
        // Play continues where you stopped, when you did (issue #965); held, it starts from the top.
        onPlay = {
            playback.press {
                val at = resume?.index?.takeIf { it in songs.indices } ?: 0
                if (at > 0) AppLog.i("Album", "Continue from ${at + 1} of ${songs.size}")
                graph.player.play(songs, at)
                onPlayed()
            }
        },
        onPlayFromStart = if (resume != null) ({ AppLog.i("Album", "Play from the start"); graph.player.play(songs); onPlayed() }) else null,
        playing = playback.playing,
        resume = resume?.takeIf { !playback.loaded && it.index in songs.indices }?.let { it to songs.size },
    )
}

/** The buttons of [ActionRow] as a [PlayDock], without the player, so their layout can be checked on its own (SpacingTest). */
@Composable
internal fun ActionButtons(
    enabled: Boolean,
    onPlus: () -> Unit,
    onShuffle: () -> Unit,
    onPlay: () -> Unit,
    // All its songs to the end of the queue: the bar's button on a page with a heart and neither of the two below.
    // Without it Play had an empty place beside it there, facing the heart.
    onQueue: () -> Unit,
    plusEnabled: Boolean = enabled,
    // The button facing the heart, so only on a page with one.
    onSimilar: (() -> Unit)? = null,
    // In Similar's place, with none: a new set of songs (a radio). A page with no heart (a card) has it in its +.
    onNewPicks: (() -> Unit)? = null,
    // The heart beside Play on the left (an album's); null for none (a playlist, a mix).
    heart: (@Composable () -> Unit)? = null,
    playing: Boolean = false,
    dim: Float = 1f,
    // Where Play continues, with the album's length: Play shows a ring for how far you got.
    resume: Pair<PlayResume, Int>? = null,
    onPlayFromStart: (() -> Unit)? = null,
) {
    PlayDock(
        onPlus = onPlus,
        enabled = enabled,
        plusEnabled = plusEnabled,
        dim = dim,
        heart = heart,
        // The waveform with an "A", as "Similar albums" in the now playing menu (issue #239).
        similar = when {
            heart == null -> null
            onSimilar != null -> ({ DockButton(rememberSimilarAlbumsIcon(), "Find similar albums", "findSimilarAlbums", onClick = onSimilar) })
            onNewPicks != null -> ({ DockButton(rememberVectorPainter(Icons.Rounded.Refresh), "New picks", "newPicks", onClick = onNewPicks) })
            else -> ({ DockButton(rememberVectorPainter(Icons.AutoMirrored.Rounded.QueueMusic), "Add to queue", "dockQueue", enabled = enabled, onClick = onQueue) })
        },
        onShuffle = onShuffle,
        play = {
            BigPlayButton(
                enabled, playing = playing,
                progress = resume?.let { (at, of) -> if (of > 0) at.index.toFloat() / of else 0f },
                onLongPlay = onPlayFromStart,
                onPlay = onPlay,
            )
        },
    )
}

/**
 * A row of buttons ending in the big round Play button, with [Space.BelowPlayButton] under it (the spacing
 * policy), so the first song below, marked when it's playing, never touches the button.
 */
@Composable
fun PlayButtonRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    // The room under the row: the artist page's pills follow closer.
    below: Dp = Space.BelowPlayButton,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().padding(bottom = below),
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = verticalAlignment,
        content = content,
    )
}

/**
 * A genre page's Play, in the dock's middle: round, with the genre's [colour] for its own, in the look's Play style as
 * every big Play is (solid in that colour, or glass with it for its ring and mark).
 */
@Composable
fun GenrePlayButton(colour: Color, enabled: Boolean, onClick: () -> Unit) {
    WithAccent(colour, Color.White) {
        Box(
            Modifier
                .size(BIG_PLAY_SIZE)
                .clip(CircleShape)
                .alpha(if (enabled) 1f else 0.4f)
                .playDisc()
                .clickable(enabled = enabled, onClick = onClick)
                .testTag("genrePlayButton"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, "Play from the top", tint = playDiscMark, modifier = Modifier.size(IconSize.Big))
        }
    }
}

/** A genre's Shuffle, in its + sheet. */
@Composable
internal fun GenreShuffleLine(onClick: () -> Unit) =
    ActionLine(Icons.Rounded.Shuffle, "Shuffle", "${GenreRadio.PICKS} songs at random, more as they play", tag = "genreShuffle", onClick = onClick)

/** The big round Play button of album, playlist, mix and artist pages. Only ever inside a [PlayButtonRow]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BigPlayButton(
    enabled: Boolean,
    playing: Boolean = false,
    grooves: Boolean = false,
    turning: Boolean = false,
    // How far into an album you stopped, 0..1 (issue #965): a ring round the button shows it.
    progress: Float? = null,
    // Held: the album from the top, when Play would continue it.
    onLongPlay: (() -> Unit)? = null,
    onPlay: () -> Unit,
) {
    // With Dynamic colours, only Play takes the cover's colour on a page: Shuffle and the rest keep
    // the theme's, so the row doesn't shout.
    val own = LocalPlayColours.current
    WithAccent(own?.controls, own?.onControls) { BigPlayButtonDrawn(enabled, playing, grooves, turning, progress, onLongPlay, onPlay) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BigPlayButtonDrawn(
    enabled: Boolean,
    playing: Boolean,
    grooves: Boolean,
    turning: Boolean,
    progress: Float?,
    onLongPlay: (() -> Unit)?,
    onPlay: () -> Unit,
) {
    val ring = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
    val accent = Accent
    // With a ring (an album you stopped part way), the button shrinks inside the same square, so Play stays the size of
    // the mix pages' and the row doesn't grow.
    Box(
        Modifier
            .size(BIG_PLAY_SIZE)
            .then(
                if (progress == null) Modifier
                else Modifier.drawBehind {
                    // The whole track faint, how far you got in the accent, inside the square.
                    val stroke = BIG_PLAY_RING.toPx()
                    val arc = Size(size.width - stroke, size.height - stroke)
                    val at = Offset(stroke / 2, stroke / 2)
                    drawArc(ring, 0f, 360f, false, at, arc, style = Stroke(stroke))
                    drawArc(accent, -90f, 360f * progress.coerceIn(0f, 1f), false, at, arc, style = Stroke(stroke, cap = StrokeCap.Round))
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
    Box(
        Modifier
            .size(if (progress == null) BIG_PLAY_SIZE else BIG_PLAY_SIZE - (BIG_PLAY_RING + BIG_PLAY_RING_OUTSET) * 2)
            .clip(CircleShape)
            // In the look's Play style, as now playing's.
            .alpha(if (enabled) 1f else 0.4f)
            .playDisc()
            .holdClickable(
                enabled = enabled,
                onClick = onPlay,
                onLongClick = onLongPlay,
                onLongClickLabel = onLongPlay?.let { "Play from the start" },
            )
            .testTag("bigPlay"),
        contentAlignment = Alignment.Center,
    ) {
        // Record grooves for an album's DJ mix (issue #965), as now playing's play button has.
        if (grooves) Grooves(playing = turning, Modifier.fillMaxSize().testTag("bigPlayGrooves"))
        // ⏸ while what the page shows is playing (a book's page, issue #626): the same button pauses it.
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            when { playing -> "Pause"; progress != null -> "Continue"; else -> "Play" },
            tint = playDiscMark,
            modifier = Modifier.size(IconSize.Big),
        )
    }
    }
}

/**
 * Which of [songs] is playing now, or null. By id, or else the same title, album and disc and track: an album
 * that lives in several libraries lists one copy, which may not be the copy that plays (issue #228).
 */
internal fun playingIndex(songs: List<Song>, current: Song?): Int? {
    if (current == null) return null
    songs.indexOfFirst { it.id == current.id }.takeIf { it >= 0 }?.let { return it }
    val key = listOf(normalizeKey(current.title), normalizeKey(current.album), (current.disc ?: 1).toString(), current.track?.toString())
    return songs.indexOfFirst {
        listOf(normalizeKey(it.title), normalizeKey(it.album), (it.disc ?: 1).toString(), it.track?.toString()) == key
    }.takeIf { it >= 0 }
}

/**
 * True inside the head of a page with the dock (style kit › Page buttons): its words are centred on the dock. Lists,
 * sort pickers and rows of pills that scroll stay at the left edge.
 */
val LocalHeadCentred = androidx.compose.runtime.staticCompositionLocalOf { false }

/** How a head's words line up: centred under the dock, else at the left. */
@Composable
fun headAlign(): TextAlign = if (LocalHeadCentred.current) TextAlign.Center else TextAlign.Start

/** A small "meta" line under the title: artist avatar and name, then details. */
@Composable
fun CollectionByline(name: String?, avatarCover: String?, onClick: (() -> Unit)?, details: String, note: String? = null) {
    val centred = LocalHeadCentred.current
    Column(
        verticalArrangement = Arrangement.spacedBy(Space.Small),
        horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        if (!name.isNullOrBlank()) {
            Row(
                Modifier.clickable(enabled = onClick != null) { onClick?.invoke() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (avatarCover != null) {
                    Cover(avatarCover, 80, Modifier.size(BYLINE_AVATAR), CircleShape)
                    Spacer(Modifier.width(Space.Small))
                }
                Text(name, style = TextStyles.Detail.medium, fontWeight = FontWeight.Bold)
            }
        }
        // [note] after the details in the accent: "Continue from 8" on an album you stopped part way.
        val accent = Accent
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append(details)
                if (note != null) {
                    append(" · ")
                    withStyle(androidx.compose.ui.text.SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(note) }
                }
            },
            style = TextStyles.Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = headAlign(),
            modifier = Modifier.testTag("collectionDetails"),
        )
    }
}

/** The artist's photo before their name in [CollectionByline]. */
private val BYLINE_AVATAR = 26.dp

/** The room a [CollectionByline] with an artist and a line of details takes, while what it says isn't known. */
@Composable
internal fun CollectionBylineRoom() {
    Column(Modifier.clearAndSetSemantics { }, verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        Spacer(Modifier.height(BYLINE_AVATAR))
        Text("", style = TextStyles.Detail)
    }
}

/** A gradient square with a title, for generated lists that have no cover of their own. */
@Composable
fun GeneratedCover(title: String, colors: Pair<Color, Color>, modifier: Modifier) {
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(Corner.Piece))
            .background(Brush.linearGradient(listOf(colors.first, colors.second))),
    ) {
        Text(
            title,
            style = TextStyles.Headline,
            fontWeight = FontWeight.Black,
            color = Color.White,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(Space.Page),
        )
    }
}

/** "album/{id}" with its arguments → "album/42" (issue #271); null when an argument is missing. */
@Suppress("DEPRECATION")
internal fun routeOf(pattern: String?, args: android.os.Bundle?): String? =
    fillRoute(pattern) { name -> args?.get(name)?.toString() }

/** [pattern] with each "{name}" replaced by [value] (encoded for a route), or null when one has no value. */
internal fun fillRoute(pattern: String?, value: (String) -> String?): String? {
    pattern ?: return null
    var missing = false
    val filled = Regex("\\{([^}]+)\\}").replace(pattern) { m ->
        val v = value(m.groupValues[1])
        if (v == null) { missing = true; "" } else java.net.URLEncoder.encode(v, "UTF-8").replace("+", "%20")
    }
    return filled.takeUnless { missing }
}

/** The accent line down the left of the song heard last (issue #367). */
fun Modifier.lastPlayedLine(color: Color): Modifier = drawBehind {
    drawRect(color, size = Size(LAST_PLAYED_LINE.toPx(), size.height))
}

private val LAST_PLAYED_LINE = 3.dp


/** The page around an album's shuffle while it slides onto Play (issue #965): dimmed like now playing's controls. */

/** Where Play continues an album you stopped part way (issue #965): the song's position and its label ("10", "2-3"). */
data class PlayResume(val index: Int, val label: String)

internal val BIG_PLAY_SIZE = 56.dp
private val BIG_PLAY_RING = 2.5.dp
private val BIG_PLAY_RING_OUTSET = 1.5.dp
