package app.siansa.ui

import app.siansa.data.OutsideMedia
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AddCircleOutline

import androidx.compose.ui.platform.testTag
import android.os.SystemClock
import app.siansa.log.AppLog
import app.siansa.playback.SeekTracker
import kotlinx.coroutines.delay
import app.siansa.data.cover
import android.os.Build
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.navigation.NavController
import app.siansa.data.Song
import app.siansa.playback.AudioOutput
import app.siansa.playback.Cast
import app.siansa.playback.PlayerState
import kotlin.math.max
import kotlin.math.roundToInt

/** Now playing's colours: white on the cover's colours, with the theme's accent for buttons. */
@Composable
internal fun playerColors() = darkColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    surface = Color.Transparent,
    onSurface = Color.White,
    onSurfaceVariant = Color.White.copy(alpha = 0.7f),
)

/**
 * Now playing: the cover blurred into the background, a large cover that
 * opens its album, title and artist with a heart, the controls, where the music plays (bottom left) and
 * the queue (bottom right). The ⋮ menu has everything else. Scrolling down shows the lyrics, the artist
 * and the song's details on cards; they stay out of sight until then (#294), and the lyrics have their own
 * button, bottom left.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(nav: NavController, onClose: () -> Unit) {
    val graph = LocalGraph.current
    val state by graph.player.state.collectAsStateWithLifecycle()
    // The covers either side, ready before a swipe brings them in.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(state.index, state.queue.size) {
        listOf(state.index + 1, state.index - 1).mapNotNull { state.queue.getOrNull(it) }.forEach { neighbour ->
            runCatching { AnimatedCovers.preload(appContext, graph, neighbour) }
        }
    }
    // Re-read hearts when one changes.
    val heartChanges by graph.favorites.changes.collectAsStateWithLifecycle()
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }
    // The mini player's lyrics button opens now playing with the lyrics showing (issue #346).
    val lyricsWanted by LyricsShortcut.pending.collectAsStateWithLifecycle()
    LaunchedEffect(lyricsWanted) {
        if (lyricsWanted) {
            lyricsOpen = true
            LyricsShortcut.pending.value = false
        }
    }
    val style by graph.settings.state.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    var sleepOpen by rememberSaveable { mutableStateOf(false) }
    val song = state.current
    BackHandler(enabled = queueOpen) { queueOpen = false }
    val scope = rememberCoroutineScope()
    val snack = LocalSnack.current
    // Star ratings (issue #1043): shown when they're on, on a server that keeps them. The rating is asked for as the
    // song comes up; the phone's copy shows until the server answers.
    val rates = ratingShown(style.stars.on, graph.ratings.kept, song?.id)
    val ratings by graph.ratings.stars.collectAsStateWithLifecycle()
    val rating = song?.let { ratings[it.id] } ?: 0
    LaunchedEffect(song?.id, rates) { if (rates) song?.let { graph.ratings.refresh(it.id) } }
    fun rate(stars: Int) { song?.let { graph.ratings.rate(it.id, stars) { message -> scope.launch { snack.showSnackbar(message) } } } }
    val openArtist = rememberArtistOpener(beforeOpen = onClose)
    val scroll = rememberScrollState()
    // A radio station or podcast has nothing to say about an artist or a file: no second page.
    val hasInfo = song != null && !OutsideMedia.isOutside(song.id)
    // The cover and, beside it, the second page (docs/glass/rules.md › Now playing): the artist and the song, in the
    // cover's place. They move with the finger, as Search and Discover do.
    val pages = remember { PlayerPages() }
    // How much of the queue is still below the screen: 1 all of it (closed), 0 none (open). A swipe up moves it with
    // the finger; let go and it carries on up, or goes back down.
    val queueLift = remember { Animatable(if (queueOpen) 0f else 1f) }
    var playerHeightPx by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(queueOpen) { queueLift.animateTo(if (queueOpen) 0f else 1f, Motion.sheet()) }
    val queueShown by remember { derivedStateOf { queueLift.value < 1f } }
    pages.moves = motionOn()
    // How far a page travels: the screen's width, so one leaves at the edge as the other comes in.
    pages.slidePx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    fun showPage(page: Int) {
        scope.launch { pages.show(page) }
    }
    LaunchedEffect(hasInfo) { if (!hasInfo) pages.at.snapTo(0f) }
    BackHandler(enabled = pages.onSecond && !queueOpen && !lyricsOpen) { showPage(0) }
    // The cover's colour, for the page, the cards under the player and the lyrics screen.
    val tint = rememberCoverColor(song?.cover)
    // The seek bar, Play, the liked heart and where it plays take the cover's colour (issues #970, #998).
    val dynamic = rememberDynamicColours(song?.cover, true)
    // The song's lyrics, for the lyrics button and the preview card. Cleared as the song changes, so the
    // button doesn't stay lit for a song without lyrics.
    val lyrics by loadStateFresh("lyrics-${song?.id}") { song?.let { graph.source.lyrics(it) } }
    val songLyrics = lyrics.valueOrNull()
    val close by rememberUpdatedState(onClose)

    fun openAlbum() {
        val albumId = song?.albumId ?: return
        onClose()
        nav.navigate("album/$albumId")
    }

    fun openDetails() {
        val id = song?.id ?: return
        onClose()
        nav.openSongDetails(id)
    }

    fun openSimilarSongs() {
        val id = song?.id ?: return
        onClose()
        nav.openSimilarSongs(id)
    }

    fun openSimilarAlbums() {
        val id = song?.id ?: return
        onClose()
        nav.openSimilarAlbums(id)
    }

    fun openSongPath() {
        val id = song?.id ?: return
        onClose()
        // From now playing, the path is queued straight after this song once it's ready (#212).
        nav.openSongPath(id, fromNowPlaying = true)
    }

    // A slide from the play button (issue #919): a mix from this song, its song path or songs that sound like it.
    fun slide(action: PlaySlide) {
        val from = song ?: return
        AppLog.i("Player", "Slid from the play button: ${action.label} from ${from.id}")
        when (action) {
            PlaySlide.DJ_MIX -> RadioChooser.startNow(graph, from, app.siansa.mix.ContinuousMode.DJ) { message -> scope.launch { snack.showSnackbar(message) } }
            PlaySlide.STEADY -> RadioChooser.startNow(graph, from, app.siansa.mix.ContinuousMode.STEADY) { message -> scope.launch { snack.showSnackbar(message) } }
            PlaySlide.SONG_PATH -> openSongPath()
            PlaySlide.SONIC_MATCH -> openSimilarSongs()
            PlaySlide.START_A_MIX -> RadioChooser.ask(from)
            PlaySlide.NOTHING -> Unit
        }
    }

    // The DJ mix bar (issues #1033, #1035): with no DJ mix playing ([starting]), letting go on a place starts one from this
    // song, in that place's shape; while one plays, it stops it, or gives it that shape as the queue's Shape the mix does
    // (the next songs change).
    fun djBar(place: DjBarSpot, starting: Boolean) {
        val shape = place.shape
        if (starting) {
            val from = song ?: return
            AppLog.i("Player", "DJ mix bar: start a DJ mix${shape?.let { " as ${it.label}" }.orEmpty()} from ${from.id}")
            RadioChooser.startNow(graph, from, app.siansa.mix.ContinuousMode.DJ, shape) { message -> scope.launch { snack.showSnackbar(message) } }
        } else if (shape == null) {
            AppLog.i("Player", "DJ mix bar: stop the mix")
            graph.songRadio.stop()
            app.siansa.mix.AlbumDjMix.stop()
            scope.launch { snack.showSnackbar("Mix off") }
        } else {
            AppLog.i("Player", "DJ mix bar: ${shape.label}")
            graph.settings.setMixShape(shape)
            graph.songRadio.reshape()
        }
    }

    // Dragging down moves the whole player with the finger; let go far or fast enough and it closes. A swipe up,
    // anywhere nothing else takes it, brings the queue over the player.
    // Dragging down moves the whole sheet with the finger (#600): the sheet holds where it is and settles it.
    val dismissSheet = LocalPlayerSheet.current
    fun dismissedPx(): Float = (1f - dismissSheet.progress.value) * dismissSheet.heightPx
    val dismissOnPull = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // The queue, part way up under the finger, goes back down with it before anything else moves.
                if (!queueOpen && queueLift.value < 1f && available.y > 0f && source == NestedScrollSource.UserInput) {
                    up = (up + available.y).coerceAtMost(0f)
                    scope.launch { queueLift.snapTo((queueLift.value + available.y / playerHeightPx).coerceIn(0f, 1f)) }
                    return Offset(0f, available.y)
                }
                val pulled = dismissedPx()
                if (pulled > 0f && available.y < 0f) {
                    val used = max(available.y, -pulled)
                    dismissSheet.dragBy(used)
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            // How far up the finger has gone since it last went down or turned.
            var up = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f) {
                    up = 0f
                    dismissSheet.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                if (available.y < 0f) {
                    up += available.y
                    // The queue comes up with the finger.
                    if (!queueOpen) scope.launch { queueLift.snapTo((queueLift.value + available.y / playerHeightPx).coerceIn(0f, 1f)) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val pulled = -up
                up = 0f
                if (dismissedPx() > 0f) {
                    // A pull that began on the second page while it was read closes by how far it went, not how fast.
                    dismissSheet.settle(if (pages.readingPull && pages.onSecond) 0f else available.y)
                    return available
                }
                if (!queueOpen && queueLift.value < 1f) {
                    if (swipeOpensQueue(pulled, -available.y)) queueOpen = true
                    else scope.launch { queueLift.animateTo(1f, Motion.sheet()) }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    CoverPageTheme(colorScheme = playerColors(), typography = MaterialTheme.typography) {
        GlassType { Box(
            Modifier
                .fillMaxSize()
                // One solid card: everything is clipped to it (the enlarged, blurred cover used to show through).
                .clipToBounds()
                .background(Color.Black)
                .onSizeChanged { playerHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .nestedScroll(dismissOnPull),
        ) {
            // What's behind the player (the Design lab's Background), made of the cover's own colours.
            val look = LocalGlassLook.current
            PlayingBackdrop(song?.cover, tint, look.playingBackground, look.playingShare)
            Box(
                Modifier.fillMaxSize().background(
                    // Nothing over the background but its foot: the cover's colour, deep, down to the cards, so it
                    // is one page from the top to the end. The background sets its own brightness.
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        PLAYER_FOOT_FROM to Color.Transparent,
                        1f to pageBottomColor(tint).copy(alpha = PLAYER_FOOT_MOST - PLAYER_FOOT_EASE * look.playingShare),
                    )
                )
            )

            val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            // A slide from the play button shows its choice in the middle of the cover (issue #933).
            var slideLabel by remember { mutableStateOf<SlideLabel?>(null) }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // The player fills the screen: nothing is under it to scroll to.
                val pageHeight = maxHeight
                val queueButton = @Composable {
                    RoundIcon(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        "Queue",
                        Modifier.pointerInput(Unit) {
                            var pulled = 0f
                            detectVerticalDragGestures(onDragStart = { pulled = 0f }) { change, dy ->
                                change.consume()
                                pulled += dy
                                if (pulled < -QUEUE_PULL_PX) queueOpen = true
                            }
                        },
                    ) { queueOpen = true }
                }
                // The page doesn't scroll: its scrolling only hands the finger's way up and down to the pull above.
                Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    Column(
                        Modifier
                            .height(pageHeight)
                            .statusBarsPadding()
                            .padding(horizontal = Space.Section)
                            .padding(bottom = navBar),
                    ) {
                        val topGap = playerTopGapDp(LocalConfiguration.current.screenHeightDp).dp
                        val topRow = @Composable {
                            // A Flow mix is named at the top, and opens its own page from there; so is any mix, playlist
                            // or radio it was played from, else the song's album.
                            val mix = graph.flow.live(state)
                            val fromState by graph.playingFrom.state.collectAsStateWithLifecycle()
                            val from = if (mix == null) graph.playingFrom.live(state.hasMedia, fromState) else null
                            TopRow(
                                song, from?.kind?.label ?: playingFromLabel(mix?.name), mix?.name ?: from?.title, onClose = onClose,
                                onAlbum = {
                                    when {
                                        mix != null -> { onClose(); nav.navigate("vibe/${mix.vibeId}") }
                                        from != null -> { onClose(); nav.navigate(from.route) }
                                        else -> openAlbum()
                                    }
                                },
                                onMenu = { menuOpen = true }, onSleep = { sleepOpen = true },
                            )
                        }
                        // The top row sits exactly halfway between the status bar and the cover. The cover's place holds
                        // both pages; nothing else on the page moves when they change.
                        PlayerTop(
                            topGap = topGap,
                            row = topRow,
                            cover = {
                                // The lyrics take the cover's place in one fade: as one comes in the other goes out, both
                                // in place, with no gap and nothing growing ([CoverOrLyrics]). Nothing else on the page
                                // moves.
                                CoverOrLyrics(
                                    lyricsOpen,
                                    // Ready behind the cover whenever the song has lyrics, so they show the moment the
                                    // button is tapped, with nothing still loading.
                                    ready = hasLyrics(songLyrics),
                                    lyrics = { shown -> LyricsInPlace(song, onClose = { lyricsOpen = false }, modifier = Modifier.fillMaxSize(), shown = shown, given = lyrics) },
                                ) {
                                    val coverFade = LocalCoverFade.current
                                    if (!hasInfo || song == null) SwipeCover(song, onTap = ::openAlbum, slideLabel = slideLabel, onHold = { menuOpen = true })
                                    else CoverPages(pages, cover = { SwipeCover(song, onTap = ::openAlbum, slideLabel = slideLabel, onHold = { menuOpen = true }) }) {
                                        PlayerInfo(
                                            song,
                                            onPullAtTop = { pages.readingPull = it },
                                            stars = rating.takeIf { rates && style.stars.showsInAbout },
                                            playing = if (style.nowPlayingStreamInfo) rememberPlayingAs(song, state) else null,
                                            onRate = ::rate,
                                            onOpenArtist = { openArtist(song) },
                                            onOpenDetails = ::openDetails,
                                            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = coverFade() },
                                        )
                                    }
                                }
                            },
                            // Siansa Dev: marks the last DJ blend as bad.
                            belowCover = { BadBlendButton() },
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                        // The name, artist and heart stay where they are. A drag left or right on them moves the pages with
                        // the finger. The filled heart takes the cover's colour.
                        WithAccent(dynamic?.controls, dynamic?.onControls) {
                            Box(if (hasInfo) Modifier.pageDrag(pages).testTag("playerTitleSwipe") else Modifier) {
                                TitleRow(
                                    song,
                                    liked = song != null && heartChanges.let { graph.favorites.isLiked(song) },
                                    stars = rating.takeIf { rates && style.stars.showsUnderTitle },
                                    onRate = ::rate,
                                    onArtist = { song?.let(openArtist) },
                                ) {
                                    song?.let { graph.favorites.toggle(it) }
                                }
                            }
                        }
                        // A radio station has no seek bar, only that it's live (issue #353).
                        // While a finger slides from the play button, everything around it dims (issue #963), and going down,
                        // Play on (right under the button) makes way completely.
                        val slideDim by animateFloatAsState(if (slideLabel != null) SLIDING_OTHERS else 1f, Motion.fast(), label = "pageDim")
                        val castAlpha = if (slideLabel?.way == SlideWay.DOWN) 0f else slideDim
                        var trackY by remember { mutableStateOf<Float?>(null) }
                        var trackWidth by remember { mutableStateOf<Int?>(null) }
                        WithAccent(dynamic?.controls, dynamic?.onControls) {
                            if (OutsideMedia.isLive(song?.id)) LiveBar() else {
                                // As a finger heads up from Play, the seek bar's line opens into the DJ mix bar (issues
                                // #1033, #1035), centred on that line, and closes back into it when the finger lets go,
                                // on a quick spring. It stays within the seek bar's room: nothing moves.
                                val bar = slideLabel?.bar
                                var lastBar by remember { mutableStateOf<DjBarView?>(null) }
                                if (bar != null) lastBar = bar
                                val open by animateFloatAsState(
                                    if (bar != null) 1f else 0f,
                                    Motion.sheet(),
                                    label = "djBarOpen",
                                )
                                val shownBar = bar ?: lastBar?.takeIf { open > DJ_BAR_CLOSED }
                                Box {
                                    SeekBar(state, Modifier.alpha(slideDim * (1f - open.coerceIn(0f, 1f))), onTrackWidth = { trackWidth = it }) { trackY = it }
                                    if (shownBar != null) {
                                        val now = style.mixShape.takeIf { !shownBar.starting && shownBar.spots.size > 1 }?.let { DjBarSpot.of(it) }
                                        Box(Modifier.matchParentSize()) {
                                            DjBar(
                                                shownBar.spots, shownBar.chosen, now = now, starting = shownBar.starting, open = open,
                                                modifier = Modifier.padding(top = DJ_BAR_CENTRE - DJ_BAR_HEIGHT / 2),
                                                asks = shownBar.starting && graph.settings.state.collectAsStateWithLifecycle().value.untouchedNow,
                                            )
                                        }
                                    }
                                }
                            }
                            Controls(
                                state, onSlide = ::slide, onSlideLabel = { slideLabel = it }, upTo = trackY,
                                djBarWidthPx = trackWidth.takeIf { !OutsideMedia.isLive(song?.id) }, onDjBar = ::djBar,
                            )
                        }
                        // The lyrics bottom left (greyed out when the song has none), where the music plays in
                        // the middle (with the TV, speaker or headphones' name), and the queue bottom right: tap
                        // it, or swipe up from it (#294).
                        Row(Modifier.fillMaxWidth().padding(top = Space.Medium, bottom = Space.Small), verticalAlignment = Alignment.CenterVertically) {
                            // The device name gets all the room between the two buttons (issue #311).
                            Box(Modifier.width(SIDE_BUTTON_WIDTH).alpha(slideDim), contentAlignment = Alignment.Center) {
                                // Open, it always closes them, also on a song that has none.
                                LyricsButton(enabled = hasLyrics(songLyrics) || lyricsOpen, open = lyricsOpen) { lyricsOpen = !lyricsOpen }
                            }
                            Box(Modifier.weight(1f).alpha(castAlpha), contentAlignment = Alignment.Center) {
                                WithAccent(dynamic?.text, dynamic?.onControls) { CastDeviceButton(tint = Color.White.copy(alpha = 0.8f)) }
                            }
                            Box(Modifier.width(SIDE_BUTTON_WIDTH).alpha(slideDim), contentAlignment = Alignment.Center) {
                                queueButton()
                            }
                        }
                    }
                }
            }

            if (menuOpen && song != null) {
                PlayerMenu(
                    song = song,
                    onDismiss = { menuOpen = false },
                    onOpenAlbum = ::openAlbum,
                    onOpenArtist = { openArtist(song) },
                    onOpenLyrics = { lyricsOpen = true },
                    onOpenDetails = ::openDetails,
                    onOpenAbout = if (hasInfo) { { showPage(1) } } else null,
                    onOpenSongPath = ::openSongPath,
                    onOpenSimilarSongs = ::openSimilarSongs,
                    onOpenSimilarAlbums = ::openSimilarAlbums,
                    onOpenSleepTimer = { sleepOpen = true },
                    notify = { message -> scope.launch { snack.showSnackbar(message) } },
                )
            }
            if (sleepOpen) SleepTimerSheet(hasSong = song != null) { sleepOpen = false }

            // The queue comes up over the player: with the finger on a swipe up, by itself from its button.
            if (queueShown || queueOpen) {
                // Back closes the queue first, also when it was opened over the lyrics.
                BackHandler(enabled = queueOpen) { queueOpen = false }
                // Swipe down anywhere on the queue to close it: the list scrolls back to the top first,
                // then the panel follows the finger down.
                var queueY by remember { mutableFloatStateOf(0f) }
                var panelHeight by remember { mutableFloatStateOf(1f) }
                fun settle(speed: Float) {
                    if (pullCloses(queueY, panelHeight, speed)) {
                        queueOpen = false
                    } else if (queueY > 0f) {
                        val from = queueY
                        scope.launch { animate(from, 0f, animationSpec = Motion.drag()) { v, _ -> queueY = v } }
                    }
                }
                val connection = remember {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (queueY > 0f && available.y < 0f) {
                                val used = max(available.y, -queueY)
                                queueY += used
                                return Offset(0f, used)
                            }
                            return Offset.Zero
                        }

                        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                            if (available.y > 0f && source == NestedScrollSource.UserInput) {
                                queueY += available.y
                                return Offset(0f, available.y)
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            if (queueY > 0f) {
                                settle(available.y)
                                return available
                            }
                            return Velocity.Zero
                        }
                    }
                }
                Column(
                    Modifier
                        .fillMaxSize()
                        .onSizeChanged { panelHeight = it.height.toFloat().coerceAtLeast(1f) }
                        .graphicsLayer { translationY = queueY + queueLift.value * panelHeight }
                        .background(QUEUE_SHEET)
                        .nestedScroll(connection)
                        .pointerInput(Unit) {
                            // Drags on the parts that don't scroll (the handle and the heading).
                            val tracker = VelocityTracker()
                            var total = 0f
                            detectVerticalDragGestures(
                                onDragStart = { total = 0f; tracker.resetTracking() },
                                onDragEnd = { settle(tracker.calculateVelocity().y) },
                                onDragCancel = { settle(0f) },
                            ) { change, dy ->
                                total += dy
                                tracker.addPosition(change.uptimeMillis, Offset(0f, total))
                                queueY = (queueY + dy).coerceAtLeast(0f)
                            }
                        }
                        .systemBarsPadding(),
                ) {
                    LaunchedEffect(Unit) { queueY = 0f }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clickable { queueOpen = false }
                            .padding(vertical = Space.Medium),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(width = 40.dp, height = 4.dp).clip(Corner.Round).background(Color.White.copy(alpha = 0.5f)))
                    }
                    QueueView(state, ::djBar)
                }
            }
        } }
    }
}

/**
 * The big cover. Swipe it left for the next song and right for the previous one: it follows the finger,
 * slides out, and the new cover slides in from the other side. Tap opens the album.
 */
@Composable
private fun SwipeCover(song: Song?, onTap: () -> Unit, slideLabel: SlideLabel? = null, onHold: (() -> Unit)? = null) {
    val fade = LocalCoverFade.current
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val currentId by rememberUpdatedState(song?.id)
    val blur by androidx.compose.animation.core.animateDpAsState(slideBlur(slideLabel), Motion.fast(), label = "coverBlur")
    // The cover's corners follow the look's (the Design lab's Corners), as a card's do.
    val coverShape = glassCardShape
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val width = constraints.maxWidth.toFloat().coerceAtLeast(1f)

        suspend fun change(forward: Boolean) {
            val before = currentId
            offset.animateTo(if (forward) -width * 1.15f else width * 1.15f, Motion.exit())
            if (forward) graph.player.next() else graph.player.previousTrack()
            // Wait for the new song before bringing a cover back in, so the old one doesn't flash.
            withTimeoutOrNull(600) { snapshotFlow { currentId }.first { it != before } }
            offset.snapTo(if (forward) width * 1.15f else -width * 1.15f)
            offset.animateTo(0f, Motion.enter())
        }

        val coverModifier = Modifier
                .fillMaxSize()
                // No shadow under the cover: it lies flat on the background, so when the lyrics take its place
                // ([CoverOrLyrics]) only the picture fades and nothing around it changes.
                .graphicsLayer {
                    translationX = offset.value
                    alpha = (1f - (kotlin.math.abs(offset.value) / width).coerceIn(0f, 1f) * 0.5f) * fade()
                    shape = coverShape
                    clip = true
                }
                .then(if (blur > 0.dp) Modifier.blur(blur, androidx.compose.ui.draw.BlurredEdgeTreatment(coverShape)) else Modifier)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val v = offset.value
                                when {
                                    v < -width * 0.25f && graph.player.hasNext() -> change(forward = true)
                                    v > width * 0.25f -> change(forward = false)
                                    else -> offset.animateTo(0f, Motion.drag())
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f, Motion.drag()) } },
                    ) { change, dx ->
                        change.consume()
                        scope.launch { offset.snapTo(offset.value + dx) }
                    }
                }
                // A tap opens the album; held, the cover opens the song's menu (the ⋮'s).
                .holdClickable(
                    enabled = song != null,
                    onClick = { if (song?.albumId != null) onTap() },
                    onLongClick = onHold,
                    onLongClickLabel = "More for this song",
                )
        BigCover(song?.cover, song?.albumId, coverModifier, coverShape)
        SlideCoverLabel(slideLabel, Modifier.fillMaxSize().clip(coverShape))
    }
}

/**
 * Now playing's top: the [row] ("Playing from album", the arrow and ⋮) and the [cover]. The cover takes the room that's
 * left under a [topGap], the row and a [Space.Page] gap, down to a [Space.Medium] gap, and is centred in it; the row
 * then sits exactly halfway between the top and the cover's top edge. [belowCover] sits at the bottom of the cover's
 * room, in the middle.
 */
@Composable
internal fun PlayerTop(
    topGap: androidx.compose.ui.unit.Dp,
    row: @Composable () -> Unit,
    cover: @Composable () -> Unit,
    belowCover: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.ui.layout.Layout(
        contents = listOf(row, cover, belowCover),
        modifier = modifier.testTag("playerTop"),
    ) { (rows, covers, belows), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val rowPlaced = rows.map { it.measure(loose) }
        val rowHeight = rowPlaced.maxOfOrNull { it.height } ?: 0
        val gap = topGap.roundToPx()
        val above = Space.Page.roundToPx()
        val under = Space.Medium.roundToPx()
        val room = (height - gap - rowHeight - above - under).coerceAtLeast(0)
        val coverPlaced = covers.map { it.measure(loose.copy(maxHeight = room)) }
        val coverHeight = coverPlaced.maxOfOrNull { it.height } ?: 0
        val coverTop = playerCoverTop(gap, rowHeight, above, room, coverHeight)
        val belowPlaced = belows.map { it.measure(loose) }
        layout(width, height) {
            val rowY = playerTopRowY(coverTop, rowHeight)
            rowPlaced.forEach { it.place(0, rowY) }
            coverPlaced.forEach { it.place((width - it.width) / 2, coverTop) }
            belowPlaced.forEach { it.place((width - it.width) / 2, height - under - it.height) }
        }
    }
}

@Composable
private fun TopRow(song: Song?, label: String, mix: String?, onClose: () -> Unit, onAlbum: () -> Unit, onMenu: () -> Unit, onSleep: () -> Unit) {
    val timerRunning = LocalGraph.current.sleepTimer.state.collectAsStateWithLifecycle().value != null
    Row(Modifier.fillMaxWidth().testTag("playerTopRow"), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Close", Modifier.size(IconSize.Big)) }
        if (timerRunning) Spacer(Modifier.size(48.dp))  // spacing: exact (the width of the button it balances)
        Column(Modifier.weight(1f).clickable(enabled = mix != null || song?.albumId != null, onClick = onAlbum), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = TextStyles.Small.medium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.testTag("playingFrom"))
            Text(
                mix ?: song?.album.orEmpty(),
                style = TextStyles.Detail.medium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SleepIndicator(onClick = onSleep)
        IconButton(onClick = onMenu, enabled = song != null) { Icon(Icons.Rounded.MoreVert, "Song options") }
    }
}

/**
 * While a sleep timer runs, the moon with the time left shows in the top row; it opens the
 * timer. Otherwise the timer is only in the ⋮ menu, so the player stays uncluttered.
 */
@Composable
private fun SleepIndicator(onClick: () -> Unit) {
    val graph = LocalGraph.current
    val timer by graph.sleepTimer.state.collectAsStateWithLifecycle()
    if (timer != null) SleepTimerButton(onClick = onClick)
}

@Composable
internal fun TitleRow(song: Song?, liked: Boolean, stars: Int? = null, onRate: (Int) -> Unit = {}, onArtist: () -> Unit, onHeart: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        TitleAndHeart(song, liked, onArtist, onHeart)
        // The stars, when they're shown under the title (issue #1043), on a line of their own so the heart stays where
        // it is: the first star's left edge under the text's.
        if (stars != null) {
            StarRow(stars, Modifier.padding(top = Space.Tight).offset(x = -(STAR_TOUCH - STAR_SIZE) / 2), tag = "titleStars", onRate = onRate) // spacing: exact
        }
    }
}

@Composable
private fun TitleAndHeart(song: Song?, liked: Boolean, onArtist: () -> Unit, onHeart: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                song?.title ?: "Nothing playing",
                style = TextStyles.Headline,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.basicMarquee(),
            )
            Text(
                song?.artist.orEmpty(),
                style = TextStyles.Body,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(enabled = song?.artistId != null || song?.artists?.isNotEmpty() == true, onClick = onArtist),
            )
        }
        // A radio station or podcast episode isn't on the music server, so it can't be liked (issue #353).
        if (song != null && OutsideMedia.isOutside(song.id)) return@Row
        IconButton(onClick = onHeart, enabled = song != null) {
            Icon(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (liked) "Remove from liked songs" else "Like",
                tint = if (liked) HeartRed else Color.White,
                modifier = Modifier.size(IconSize.Big),
            )
        }
    }
}

/**
 * A thin line with a small round thumb: amber for what's played, faint for the rest. The thumb grows
 * while you drag, and the time shown follows your finger.
 */
@Composable
private fun SeekBar(state: PlayerState, modifier: Modifier = Modifier, onTrackWidth: (Int) -> Unit = {}, onTrackCentre: (Float) -> Unit = {}) {
    val graph = LocalGraph.current
    val tracker = remember { SeekTracker() }
    var shown by remember { mutableStateOf(graph.player.progress().let { SeekTracker.Shown(it.positionMs, it.durationMs) }) }
    // Read the player every frame (its position is estimated locally, so this is cheap) for smooth movement.
    LaunchedEffect(tracker) {
        var lastTrack: String? = null
        while (true) {
            val p = graph.player.progress()
            shown = tracker.update(p.mediaId, p.positionMs, p.durationMs, p.playing, SystemClock.elapsedRealtime())
            if (p.mediaId != lastTrack) {
                AppLog.d("Player", "Seek bar: new song, starts at ${p.positionMs} ms of ${p.durationMs} ms")
                lastTrack = p.mediaId
            }
            // Five times a second is smooth for a thin bar (a 4-minute song moves it about a pixel each time),
            // and between updates the screen is idle: no redrawing every frame (battery, and the emulator
            // tests that wait for the screen to settle, issue #162).
            delay(if (p.playing) 200 else 400)
        }
    }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = shown.durationMs.coerceAtLeast(1L)
    val fraction = dragging ?: shown.fraction
    fun seek(to: Float) {
        val ms = (to * duration).toLong()
        tracker.seekTo(ms, SystemClock.elapsedRealtime())
        shown = SeekTracker.Shown(ms, shown.durationMs)
        AppLog.d("Player", "Seek to $ms ms of $duration ms")
        graph.player.seekTo(ms)
    }
    val thumb by animateDpAsState(if (dragging != null) 16.dp else 11.dp, Motion.fast(), label = "thumb")
    Column(modifier.padding(top = Space.Medium)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(SEEK_TRACK_HEIGHT)
                // Where its line is, for the slide's up choice to sit on (issue #963), and how wide, for the DJ mix
                // bar's places (issue #1033).
                .onGloballyPositioned {
                    onTrackCentre(it.positionInRoot().y + it.size.height / 2f)
                    onTrackWidth(it.size.width)
                }
                .pointerInput(duration) {
                    detectTapGestures { offset -> seek((offset.x / size.width).coerceIn(0f, 1f)) }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> dragging = (offset.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragging?.let { seek(it) }
                            dragging = null
                        },
                        onDragCancel = { dragging = null },
                    ) { change, _ -> dragging = (change.position.x / size.width).coerceIn(0f, 1f) }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val width = maxWidth
            Box(Modifier.fillMaxWidth().height(3.dp).clip(Corner.Round).background(Color.White.copy(alpha = 0.22f)))
            Box(Modifier.width(width * fraction).height(3.dp).clip(Corner.Round).background(Accent))
            Box(
                Modifier
                    .offset(x = (width * fraction - thumb / 2).coerceIn(0.dp, width - thumb))
                    .size(thumb)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatDuration(((fraction * duration) / 1000).toLong()),
                style = TextStyles.Small.medium,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.weight(1f),
            )
            Text(
                "-" + formatDuration(((duration - fraction * duration) / 1000).toLong()),
                style = TextStyles.Small.medium,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Repeat, previous, play, next and add to playlist. [onSlide]: what a slide from the play button runs (issue #919),
 * null for none; [onSlideLabel] gets what the slide shows, for the cover (issue #933).
 */
@Composable
internal fun Controls(
    state: PlayerState,
    onSlide: ((PlaySlide) -> Unit)? = null,
    onSlideLabel: (SlideLabel?) -> Unit = {},
    upTo: Float? = null,
    // The seek bar's width, where the DJ mix bar comes in (issue #1033); null: no bar here (the lyrics screen).
    djBarWidthPx: Int? = null,
    onDjBar: (DjBarSpot, starting: Boolean) -> Unit = { _, _ -> },
) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val radioSeed by graph.songRadio.seed.collectAsStateWithLifecycle()
    // An album's DJ mix (issue #965) gives the play button its grooves too.
    val albumDj by app.siansa.mix.AlbumDjMix.playing.collectAsStateWithLifecycle()
    // While a finger slides from the play button, the other controls make way: dimmed, and the one on the slide's
    // side out of the way.
    var sliding by remember { mutableStateOf<SlideWay?>(null) }
    val others by animateFloatAsState(if (sliding != null) SLIDING_OTHERS else 1f, Motion.fast(), label = "controlsDim")
    fun alphaOf(side: SlideWay?) = if (sliding != null && sliding == side) 0f else others
    // A short buzz for repeat and add to playlist (issue #771), as for the mini player's swipe (#763); the phone's
    // touch-feedback setting decides whether it's felt.
    val buzz = rememberBuzz()
    Row(
        Modifier.fillMaxWidth().zIndex(if (sliding != null) 1f else 0f).padding(vertical = Space.Small),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Repeat on the left, add to playlist on the right (issue #370); shuffle is in the ⋮ menu.
        Box(Modifier.alpha(others)) { StateButton(
            icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            label = repeatLabel(state.repeatMode),
            on = state.repeatMode != Player.REPEAT_MODE_OFF,
            tag = "repeatButton",
        ) {
            buzz.hold()
            graph.player.cycleRepeat()
            AppLog.i("Player", "Repeat: " + repeatLabel(nextRepeat(state.repeatMode)).lowercase())
        } }
        IconButton(onClick = { graph.player.previous() }, modifier = Modifier.size(56.dp).alpha(alphaOf(SlideWay.LEFT))) {
            Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(IconSize.Big))
        }
        // Tap to play or pause; press and hold to stop and clear the queue; slide for a mix (issue #919). A radio
        // station or podcast has nothing to mix from.
        val song = state.current
        val slides = settings.playSlides.let { if (onSlide == null || song == null || OutsideMedia.isOutside(song.id)) it.copy(on = false) else it }
        // The up choice sits on the seek bar's line when there is one (issue #963).
        var playCentre by remember { mutableStateOf<Float?>(null) }
        // Up is the DJ mix bar (issues #1033, #1035): while a DJ mix plays, a radio's shapes and Stop, a list's own mix only
        // Stop; with none playing, the shapes and Start, when up starts a DJ mix and one can start (else up is as set).
        val djRadio = radioSeed != null && graph.songRadio.mode == app.siansa.mix.ContinuousMode.DJ
        val listMix = song != null && song.id in albumDj
        val djBeats by graph.djReady.beats.collectAsStateWithLifecycle()
        val connection by graph.connection.state.collectAsStateWithLifecycle()
        val djProblem = app.siansa.mix.DjReady.problem(settings, connection, djBeats)
        val canStart = slides.on && slides.up == PlaySlide.DJ_MIX && djProblem == null
        val barPlaces = djBarPlaces(settings.djBarOrder, djRadio, listMix, canStart).takeIf { djBarWidthPx != null }
        PlayButton(
            modifier = Modifier.onGloballyPositioned { playCentre = it.positionInRoot().y + it.size.height / 2f },
            upReachPx = upReach(playCentre, upTo),
            playing = state.isPlaying,
            slides = slides,
            djMix = djRadio || listMix,
            djBar = barPlaces?.spots,
            djBarWidthPx = djBarWidthPx,
            onDjBar = { place -> barPlaces?.let { onDjBar(place, it.starting) } },
            onToggle = { graph.player.togglePlay() },
            onStop = { graph.player.stop() },
            onSlide = { onSlide?.invoke(it) },
            unavailable = { slideUnavailable(it, settings, graph.connection.current.soundProblem(settings), djProblem) },
            onSliding = { shown ->
                sliding = shown?.way
                onSlideLabel(shown?.let {
                    val places = barPlaces
                    if (it.bar && places != null) {
                        SlideLabel(PlaySlide.DJ_MIX, it.way, it.armed, bar = DjBarView(places.spots, it.spot, places.starting, it.rise))
                    } else {
                        val slide = slides.of(it.way)
                        SlideLabel(slide, it.way, it.armed, slideUnavailable(slide, settings, graph.connection.current.soundProblem(settings), djProblem))
                    }
                })
            },
        )
        IconButton(onClick = { graph.player.next() }, modifier = Modifier.size(56.dp).alpha(alphaOf(SlideWay.RIGHT))) {
            Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(IconSize.Big))
        }
        var picking by remember { mutableStateOf(false) }
        // A Flow mix is saved whole, under its own name; any other music adds the song.
        val mix = graph.flow.live(state)
        Box(Modifier.alpha(others)) { StateButton(icon = Icons.Rounded.AddCircleOutline, label = if (mix != null) "Save this mix as a playlist" else "Add to playlist", on = false, tag = "addToPlaylistButton") {
            buzz.hold()
            if (state.current != null) picking = true
        } }
        if (picking && mix != null) {
            SaveAsPlaylistDialog(mix.name, state.queue) { picking = false }
        } else if (picking) {
            val launch = rememberPlayLauncher()
            state.current?.let { song ->
                AddToPlaylistDialog(listOf(song)) { message ->
                    picking = false
                    message?.let { launch.notify(it) }
                }
            } ?: run { picking = false }
        }
    }
}

/**
 * A button beside the play controls (issue #370): white, or the accent with a dot under it while [on], so the
 * change shows on any theme, also where the accent is pale. One tap does it: the whole 48 dp square answers.
 */
@Composable
internal fun StateButton(icon: ImageVector, label: String, on: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (on) Accent else Color.White)
        if (on) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = Space.Tight)
                    .size(4.dp) // spacing: exact (a dot)
                    .clip(CircleShape)
                    .background(Accent)
                    .testTag("$tag-on"),
            )
        }
    }
}

/** What the repeat button is set to, for screen readers and the log (issue #370). */
internal fun repeatLabel(mode: Int): String = when (mode) {
    Player.REPEAT_MODE_ALL -> "Repeat all"
    Player.REPEAT_MODE_ONE -> "Repeat this song"
    else -> "Repeat off"
}

/** The repeat mode one tap moves to: off → all → this song → off. */
internal fun nextRepeat(mode: Int): Int = when (mode) {
    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
    else -> Player.REPEAT_MODE_OFF
}

/** The queue sheet's near-black, a little see-through. */
private val QUEUE_SHEET = Color(0xF2121212)

/** What a queued song swiped away covers the red strip with: the sheet's colour, solid, as its surface is see-through. */
internal val QUEUE_ROW = Color(0xFF121212)

@Composable
private fun QueueView(state: PlayerState, onDjBar: (DjBarSpot, Boolean) -> Unit) {
    val graph = LocalGraph.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = max(0, state.index - 1))
    if (state.queue.isEmpty()) {
        Text("The queue is empty", color = Color.White.copy(alpha = 0.7f))
        return
    }
    var saving by remember { mutableStateOf(false) }
    // A Flow mix is named here too, and saved under its name.
    val flowMix = graph.flow.live(state)
    if (saving) SaveAsPlaylistDialog(flowMix?.name ?: "Queue · ${java.time.LocalDate.now()}", state.queue) { saving = false }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = Space.Page), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = Space.Page)) {
                Text(
                    "Up next · ${state.queue.size - state.index - 1} of ${state.queue.size}",
                    style = TextStyles.Detail.medium,
                    fontWeight = FontWeight.Bold,
                )
                if (flowMix != null) {
                    Text("From ${flowMix.name}", style = TextStyles.Small, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("queueFrom"))
                }
            }
            // The whole queue as a playlist (beta #19); a filled circle, unlike a song's "Add to playlist".
            IconButton(onClick = { saving = true }, modifier = Modifier.testTag("saveQueueAsPlaylist")) {
                Icon(Icons.Rounded.AddCircle, "Save queue as playlist", tint = Color.White)
            }
        }
        // Shape your mix (issue #649): the glide bar of now playing, folded under its heading, with
        // the Surprises bar under it while a DJ radio plays. Its places as the glide bar's: a radio's shapes and Stop,
        // a list's own mix only Stop, or the shapes and Start when a DJ mix can start from this song.
        val radioSeed by graph.songRadio.seed.collectAsStateWithLifecycle()
        val albumDj by app.siansa.mix.AlbumDjMix.playing.collectAsStateWithLifecycle()
        val settings by graph.settings.state.collectAsStateWithLifecycle()
        val song = state.current
        val djRadio = radioSeed != null && graph.songRadio.mode == app.siansa.mix.ContinuousMode.DJ
        val listMix = song != null && song.id in albumDj
        val djBeats by graph.djReady.beats.collectAsStateWithLifecycle()
        val connection by graph.connection.state.collectAsStateWithLifecycle()
        val canStart = song != null && !OutsideMedia.isOutside(song.id) &&
            app.siansa.mix.DjReady.problem(settings, connection, djBeats) == null
        // Not for a Flow mix, which is shaped on the Flow page, unless a DJ mix runs in it.
        djBarPlaces(settings.djBarOrder, djRadio, listMix, canStart)?.takeIf { shapeYourMixShown(flowMix != null, djRadio, listMix) }?.let { places ->
            var open by rememberSaveable { mutableStateOf(false) }
            MixShapePanel(
                places = places,
                shape = settings.mixShape.takeIf { djRadio },
                surprise = settings.mixSurprise.takeIf { djRadio },
                open = open,
                onOpen = { open = it },
                onPlace = { onDjBar(it, places.starting) },
                onSurprise = { level ->
                    graph.settings.setMixShape(settings.mixShape, level.value)
                    graph.songRadio.reshape()
                },
            )
        }
        Spacer(Modifier.height(Space.Tight))
        ListScrollBox(listState, Modifier.fillMaxSize(), top = 0.dp) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(state.queue, key = { i, s -> "$i-${s.id}" }) { index, song ->
                    // The song playing now: the playing bars over its cover, which pause and play (#345), and its title in
                    // the accent; no band behind it, as on album pages.
                    val playing = index == state.index
                    Box(Modifier.fillMaxWidth().testTag(if (playing) "queueNowPlaying" else "queueRow")) {
                        SongRow(
                            song = song,
                            onClick = { graph.player.skipTo(index) },
                            highlighted = playing,
                            swipeToQueue = false,
                            // Right to left, the way a song is swiped into the queue: a red strip takes it out; left to
                            // right: an amber one moves it to play next, unless it's playing or next already (issue #915).
                            swipeToRemove = { graph.player.removeFromQueue(index) },
                            swipeToPlayNext = if (index == state.index || index == state.index + 1) null else ({ graph.player.moveToPlayNext(index) }),
                            swipeRowColour = QUEUE_ROW,
                            subtitle = artistAndAlbum(song),
                            nowPlaying = playing,
                            autoAdded = index in state.auto,
                            extraMenu = { close ->
                                SongCardLine(Icons.Rounded.RemoveCircleOutline, "Remove from queue", "queueRemove", close) { graph.player.removeFromQueue(index) }
                                if (index != state.index && index != state.index + 1) {
                                    SongCardLine(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", "queuePlayNext", close) { graph.player.moveToPlayNext(index) }
                                }
                                if (index > 0) {
                                    SongCardLine(Icons.Rounded.DeleteSweep, "Remove songs up to here", "queueRemoveUpTo", close) { graph.player.removeQueueUpTo(index) }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}


/**
 * Shape your mix (issue #649), in the queue: a heading that folds open on the glide bar of now
 * playing, tapped instead of slid to ([places]: start, stop or shape the mix), and, while a DJ radio plays ([surprise]
 * not null), the Surprises bar in the same design: how far the mix may stray. Folded, the heading says what's set.
 * [shape]: the mix's shape now (a DJ radio's), ringed on the bar.
 */
@Composable
internal fun MixShapePanel(
    places: DjBarPlaces,
    shape: app.siansa.mix.MixShape?,
    surprise: Int?,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    onPlace: (DjBarSpot) -> Unit,
    onSurprise: (SurpriseLevel) -> Unit,
) {
    val level = surprise?.let { SurpriseLevel.of(it) }
    Column(Modifier.fillMaxWidth().testTag("mixShape")) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (open) "Fold" else "Unfold") { onOpen(!open) }
                .padding(horizontal = Space.Page, vertical = Space.Medium)
                .testTag("mixShapeHeading"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Shape your mix", style = TextStyles.Detail.medium, fontWeight = FontWeight.Bold)
                Text(
                    mixShapeSummary(places, shape, level),
                    style = TextStyles.Small,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("mixShapeSummary"),
                )
            }
            val turn by animateFloatAsState(if (open) 180f else 0f, Motion.medium(), label = "mixShapeChevron")
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.rotate(turn))
        }
        AnimatedVisibility(open, enter = Motion.expandIn(), exit = Motion.expandOut()) {
            Column(Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, bottom = Space.Medium)) {
                val now = shape?.let { DjBarSpot.of(it) }
                DjBar(places.spots, chosen = now?.let { places.spots.indexOf(it) }?.takeIf { it >= 0 }, now = now,
                    starting = places.starting, open = 1f, onTap = onPlace)
                Text(
                    (now ?: places.spots.singleOrNull() ?: DjBarSpot.MIX).hint(places.starting),
                    style = TextStyles.Small,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = Space.Small).testTag("mixShapeHint"),
                )
                if (level != null) {
                    Text("Surprises", style = TextStyles.Detail.medium, color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = Space.Page, bottom = Space.Small).testTag("mixSurpriseLabel"))
                    GlidePill(1f, Modifier.testTag("mixSurprise")) {
                        SurpriseLevel.entries.forEach { l ->
                            GlidePlace(l.icon, "Surprises: ${l.label}", chosen = l == level, now = false, tag = "surprise",
                                onTap = { if (l != level) onSurprise(l) }, modifier = Modifier.weight(1f))
                        }
                    }
                    Text("${level.label}: ${level.hint}", style = TextStyles.Small, color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = Space.Small).testTag("mixSurpriseHint"))
                }
            }
        }
    }
}

/** What Shape your mix says folded: the shape and surprises a DJ radio has, or what its bar does. */
internal fun mixShapeSummary(places: DjBarPlaces, shape: app.siansa.mix.MixShape?, level: SurpriseLevel?): String = when {
    shape != null -> shape.label + (level?.let { " · " + if (it == SurpriseLevel.NONE) "no surprises" else "${it.label.lowercase()} surprises" }.orEmpty())
    places.starting -> "Start a DJ mix from this song"
    else -> "A DJ mix of this list"
}

/** What a surprise setting means, in a word. */
internal fun surpriseLabel(surprise: Int): String = when {
    surprise < 15 -> "None"
    surprise < 40 -> "A few"
    surprise < 70 -> "Some"
    else -> "Lots"
}


/**
 * Whether the queue, brought up with the finger, opens when it's let go: the finger has gone a little way up ([upPx])
 * and didn't leave going quickly down ([speed] px a second, up above zero). So a short swipe up is enough: the queue
 * never slides back for not being pulled far.
 */
internal fun swipeOpensQueue(upPx: Float, speed: Float): Boolean = upPx > QUEUE_PULL_PX && speed > -QUEUE_FLICK

/** How fast downward the finger has to leave for a queue brought part way up to go back down (px a second). */
private const val QUEUE_FLICK = 1200f

/** How the queue carries on up, or goes back down, once let go: quick, with no bounce. */

/**
 * Which of now playing's two pages a drag ends on: where it was let go ([position], 0 the cover to 1 the second page)
 * unless it was flicked ([velocity] px a second, to the left below zero), which goes that way from anywhere.
 */
internal fun pageAfterDrag(position: Float, velocity: Float): Int = when {
    velocity < -PAGE_FLICK -> 1
    velocity > PAGE_FLICK -> 0
    else -> if (position >= 0.5f) 1 else 0
}

private const val PAGE_FLICK = 600f

/** How a page comes to rest once let go: quick, with no bounce past its place. */

/**
 * Where now playing's two pages are: [at] runs from 0, the cover, to 1, the second page, and follows a finger between
 * them. They are moved by hand and not by a pager, which cuts what it holds at its own edges: the cover's shadow, cut
 * there, showed as a dark frame round it.
 */
internal class PlayerPages {
    /** The second page is being pulled down from its top: the player gives way slowly, and closes only by distance. */
    var readingPull = false
    val at = Animatable(0f)
    var moves = true
    var slidePx = 1f

    /** Whether the second page is the one shown, or the nearer. */
    val onSecond: Boolean get() = at.targetValue >= 0.5f

    suspend fun dragBy(dx: Float) = at.snapTo((at.value - dx / slidePx).coerceIn(0f, 1f))

    /** Lets go onto [page], carrying the finger's [velocity] (px a second) into the glide. */
    suspend fun show(page: Int, velocity: Float = 0f) {
        if (moves) at.animateTo(page.toFloat(), Motion.drag(), initialVelocity = -velocity / slidePx) else at.snapTo(page.toFloat())
    }
}

/**
 * A drag here moves now playing's two pages with the finger, and lets go onto the nearer one ([pageAfterDrag]): on the
 * name, and on the second page itself. A screen reader gets the same as an action.
 */
@Composable
private fun Modifier.pageDrag(pages: PlayerPages): Modifier {
    val scope = rememberCoroutineScope()
    val drag = rememberDraggableState { dx -> scope.launch { pages.dragBy(dx) } }
    return this
        .draggable(drag, Orientation.Horizontal, onDragStopped = { velocity -> pages.show(pageAfterDrag(pages.at.value, velocity), velocity) })
        .semantics {
            customActions = listOf(
                CustomAccessibilityAction(if (pages.onSecond) "Show the cover" else "About the artist and this song") {
                    scope.launch { pages.show(if (pages.onSecond) 0 else 1) }
                    true
                },
            )
        }
}

/**
 * The cover's place on now playing, holding the [cover] and the second page ([info]) side by side, a screen's width
 * apart. On the cover a sideways swipe changes the song, so the pages only move from the name; on the second page a
 * drag on it moves them too.
 */
@Composable
private fun CoverPages(pages: PlayerPages, cover: @Composable () -> Unit, info: @Composable () -> Unit) {
    // The second page is only there once it starts to come in.
    val infoShown by remember { derivedStateOf { pages.at.value > 0f } }
    Box(Modifier.fillMaxWidth().aspectRatio(1f).testTag("playerPages")) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = -pages.at.value * pages.slidePx }) { cover() }
        if (infoShown) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = (1f - pages.at.value) * pages.slidePx }.pageDrag(pages)) { info() }
        }
    }
}


/**
 * Whether a panel over the player (the queue, the lyrics) closes when it's let go, pulled down [pulledPx] of its
 * [heightPx] at [speed] px a second: a fifth of the way, or a quick flick.
 */
internal fun pullCloses(pulledPx: Float, heightPx: Float, speed: Float): Boolean =
    pulledPx > heightPx * 0.2f || (pulledPx > 30f && speed > 1200f)

/** The mini player's lyrics button asks now playing to open with the lyrics showing (issue #346). */
object LyricsShortcut {
    val pending = kotlinx.coroutines.flow.MutableStateFlow(false)
    fun open() { pending.value = true }
}

/**
 * The DJ mix bar opens and closes on the kit's sheet spring ([Motion.sheet], issue #1035); below [DJ_BAR_CLOSED]
 * open it's gone.
 */
private const val DJ_BAR_CLOSED = 0.01f

/** How faint the other controls go while a finger slides from the play button (issue #919). */
private const val SLIDING_OTHERS = 0.3f

/**
 * How far above the play button's centre its up choice goes (issue #963): to the seek bar's line ([trackY]) when that's
 * where it would land anyway, so the choice sits centred on it; null (its usual reach) when either isn't known or the
 * bar is too close or too far.
 */
internal fun upReach(playCentreY: Float?, trackY: Float?): Int? {
    if (playCentreY == null || trackY == null) return null
    val reach = playCentreY - trackY
    return reach.takeIf { it in UP_REACH_PX_MIN..UP_REACH_PX_MAX }?.toInt()
}

/** The seek bar is used as the up choice's place only between these distances from the button's centre (px). */
private const val UP_REACH_PX_MIN = 80f
private const val UP_REACH_PX_MAX = 600f

/** How far up the queue button has to be pulled to open the queue. */
private const val QUEUE_PULL_PX = 40f

/** The lyrics and queue buttons' width under the controls; the device name gets the rest (issue #311). */
private val SIDE_BUTTON_WIDTH = 72.dp


/** Over the name at the top of now playing: a Flow mix is named ([mix]), anything else is its album. */
internal fun playingFromLabel(mix: String?): String = if (mix != null) "NOW PLAYING FROM" else "PLAYING FROM ALBUM"

/**
 * Whether the queue shows Shape your mix: not while a Flow mix plays ([flow]), which is shaped on the Flow page, unless
 * a DJ mix runs in it (a DJ radio, or a list's own mix).
 */
internal fun shapeYourMixShown(flow: Boolean, djRadio: Boolean, listMix: Boolean): Boolean = !flow || djRadio || listMix

/** Where now playing's deep foot starts, and how strong it is: less as the background's Intensity rises. */
private const val PLAYER_FOOT_FROM = 0.6f
private const val PLAYER_FOOT_MOST = 0.85f
private const val PLAYER_FOOT_EASE = 0.35f

/**
 * How much of the cover's side of [CoverOrLyrics] shows, 1 to 0, read while drawing. The cover ([SwipeCover]) and
 * the About page take it as their alpha.
 */
internal val LocalCoverFade = androidx.compose.runtime.staticCompositionLocalOf<() -> Float> { { 1f } }

/**
 * The cover's place on now playing: the [cover] or the [lyrics], changing in one fade. Both stay where they are and
 * cross at Fast: the one comes in as the other goes, with no moment where neither shows. The lyrics are made [ready]
 * behind the cover before they are asked for, so they open with their lines already there. The cover is always there and keeps
 * the slot its own size (a square, centred as before); the lyrics lie over it at that size. The cover has no shadow
 * and fades itself through [LocalCoverFade], so nothing around it changes while it goes. Whichever side is more than half shown lies on top and takes every touch; the other is
 * hidden from TalkBack.
 */
@Composable
internal fun CoverOrLyrics(open: Boolean, ready: Boolean, lyrics: @Composable (shown: Boolean) -> Unit, cover: @Composable () -> Unit) {
    val shown = androidx.compose.animation.core.animateFloatAsState(if (open) 1f else 0f, Motion.fast(), label = "coverOrLyrics")
    val lyricsLead = shown.value >= 0.5f
    val coverShown = remember(shown) { { 1f - shown.value } }
    Box {
        Box(
            Modifier
                .zIndex(if (lyricsLead) 0f else 1f)
                .then(if (lyricsLead) Modifier.clearAndSetSemantics { } else Modifier),
        ) { androidx.compose.runtime.CompositionLocalProvider(LocalCoverFade provides coverShown) { cover() } }
        if (ready || open || shown.value > 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    .zIndex(if (lyricsLead) 1f else 0f)
                    .graphicsLayer { alpha = shown.value }
                    // On top, it takes every touch in its square, so none reaches the cover under it.
                    .then(if (lyricsLead) Modifier.pointerInput(Unit) { } else Modifier.clearAndSetSemantics { })
                    .testTag("coverOrLyricsLyrics"),
            ) { lyrics(open) }
        }
    }
}
