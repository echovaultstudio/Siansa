package app.siansa.ui

import app.siansa.data.OutsideMedia
import androidx.compose.ui.platform.testTag
import app.siansa.log.AppLog
import app.siansa.data.cover
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.navigation.NavController
import kotlin.math.max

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
    val pages = remember { PlayerPages(scope) }
    // How much of the queue is still below the screen: 1 all of it (closed), 0 none (open). A swipe up moves it with
    // the finger; let go and it carries on up, or goes back down.
    val queueLift = remember { Animatable(if (queueOpen) 0f else 1f) }
    var playerHeightPx by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(queueOpen) { queueLift.animateTo(if (queueOpen) 0f else 1f, Motion.sheet()) }
    val queueShown by remember { derivedStateOf { queueLift.value < 1f } }
    pages.moves = motionOn()
    LaunchedEffect(hasInfo) { if (!hasInfo) pages.reset() }
    BackHandler(enabled = pages.onSecond && !queueOpen && !lyricsOpen) { pages.show(0) }
    // The cover's colour, for the page, the cards under the player and the lyrics screen.
    val tint = rememberCoverColor(song?.cover)
    // The seek bar, Play, the liked heart and where it plays take the cover's colour (issues #970, #998).
    val dynamic = rememberDynamicColours(song?.cover, true)
    // The song's lyrics, for the lyrics button and the preview card.
    val lyrics by rememberLyrics(song)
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
                val beside = playerSideBySide(maxWidth.value.toInt(), maxHeight.value.toInt())
                // How far a page travels: the screen's width, so one leaves at the edge as the other comes in. Beside the
                // buttons the cover has half the screen, and its two pages move that far.
                pages.slidePx = if (beside) constraints.maxWidth / 2f else constraints.maxWidth.toFloat()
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
                    // On a screen on its side the cover stands beside the buttons; upright, the page is as wide as a phone's.
                    PlayerPage(
                        beside = beside,
                        topGap = topGap,
                        topRow = topRow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pageHeight)
                            .statusBarsPadding()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(horizontal = Space.Section)
                            .padding(bottom = navBar),
                        cover = { place, row ->
                            // The top row sits exactly halfway between the status bar and the cover. The cover's place holds
                            // both pages; nothing else on the page moves when they change.
                            PlayerTop(
                                topGap = if (row != null) topGap else 0.dp,  // spacing: exact (the row over the cover has it)
                                row = row ?: {},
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
                                        if (!hasInfo || song == null) SwipeCover(song, onTap = ::openAlbum, slideLabel = slideLabel, onHold = { menuOpen = true }, roomPx = pages.slidePx)
                                        else CoverPages(pages, cover = { SwipeCover(song, onTap = ::openAlbum, slideLabel = slideLabel, onHold = { menuOpen = true }, roomPx = pages.slidePx) }) {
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
                                modifier = place,
                            )
                        },
                    ) {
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
                    onOpenAbout = if (hasInfo) { { pages.show(1) } } else null,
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
internal const val SLIDING_OTHERS = 0.3f

/**
 * How far above the play button's centre its up choice goes (issue #963): to the seek bar's line ([trackY]) when that's
 * where it would land anyway, so the choice sits centred on it; null (its usual reach) when either isn't known or the
 * bar is too close or too far. Both are places on the screen; the answer is in the button's own pixels, drawn [scale] times
 * their size.
 */
internal fun upReach(playCentreY: Float?, trackY: Float?, scale: Float = 1f): Int? {
    if (playCentreY == null || trackY == null) return null
    val reach = (playCentreY - trackY) / scale
    return reach.takeIf { it in UP_REACH_PX_MIN..UP_REACH_PX_MAX }?.toInt()
}

/** The seek bar is used as the up choice's place only between these distances from the button's centre (px). */
private const val UP_REACH_PX_MIN = 80f
private const val UP_REACH_PX_MAX = 600f

/** Where now playing's deep foot starts, and how strong it is: less as the background's Intensity rises. */
private const val PLAYER_FOOT_FROM = 0.6f
private const val PLAYER_FOOT_MOST = 0.85f
private const val PLAYER_FOOT_EASE = 0.35f
