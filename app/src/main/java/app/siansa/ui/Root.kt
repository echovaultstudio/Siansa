package app.siansa.ui

import app.siansa.data.MiniButton
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder

import app.siansa.data.NavTab

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.testTag
import app.siansa.data.cover
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import app.siansa.playback.PlayerState

/** A bottom-bar tab's look; which tabs show, and in what order, is set in Settings › Navigation (issue #346). */
internal fun NavTab.icon(): ImageVector = when (this) {
    NavTab.HOME -> Icons.Rounded.Home
    NavTab.SEARCH -> Icons.Rounded.Search
    NavTab.LIBRARY -> Icons.Rounded.LibraryMusic
    // Describe your aura or tune a vibe (issue #339).
    NavTab.DSCVR -> DscvrStars
    NavTab.SETTINGS -> Icons.Rounded.Settings
}

/** The tabs along the bottom, [current] lit; on their own so screenshot tests can draw them (#710). */
@Composable
internal fun BottomTabs(shown: List<NavTab>, current: String, onTab: (NavTab) -> Unit) {
    NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
        shown.forEach { tab ->
            NavigationBarItem(
                selected = current == tab.route,
                onClick = { onTab(tab) },
                icon = { Icon(tab.icon(), null) },
                // One line that gets a little smaller instead of cutting a word: "Your Library" stays whole with a
                // larger font (issue #720).
                label = { WholeWordsText(tab.label, LocalTextStyle.current.copy(fontSize = 11.sp, letterSpacing = (-0.2).sp), maxLines = 1) },
            )
        }
    }
}

/** Every route that's a tab, shown or not, so the bar knows which tab a page belongs to. */
private val allTabRoutes = NavTab.entries.map { it.route }.toSet()

/** Height of the see-through bottom bar (mini player + tabs), so scrolling pages can end above it. */
val LocalBottomBarPadding = compositionLocalOf { 0.dp }

/**
 * The bottom bar's fade (issue #699): clear at the top, where the page shows through, to nearly solid [surface] behind
 * the tabs. [surface] is the theme's, so the tabs' own colours stand out on it in light and dark.
 */
fun bottomBarStops(surface: Color): Array<Pair<Float, Color>> = arrayOf(
    0f to Color.Transparent,
    0.3f to surface.copy(alpha = 0.78f),
    1f to surface.copy(alpha = 0.96f),
)

/** Bottom padding for a scrolling page: clear of the bottom bar, plus [extra]. */
@Composable
fun bottomBarPadding(extra: Dp = Space.Section): Dp = LocalBottomBarPadding.current + extra

/**
 * Ends a page at the top of the keyboard, so a focused text box scrolls up above it.
 *
 * Not imePadding(): the page has already taken off the bottom bar's height (consumeWindowInsets in
 * [SiansaRoot]), so imePadding() leaves out that much, yet the bar sits behind the keyboard too. That left a
 * box near the bottom hidden behind the keyboard (#30 again). WindowInsets.ime itself is the keyboard's
 * full height.
 */
@Composable
fun Modifier.aboveKeyboard(): Modifier = padding(bottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding())

/** True while the on-screen keyboard is showing. */
@Composable
fun keyboardOpen(): Boolean = WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 0.dp

val LocalPlayerSheet = staticCompositionLocalOf { PlayerSheet() }

/** The book player's sheet (issue #542), opened from the book mini player and the book pages. */
val LocalBookSheet = staticCompositionLocalOf { PlayerSheet() }

@Composable
fun SiansaRoot() {
    val graph = LocalGraph.current
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    // Messages from the player, e.g. a song that can't play while offline.
    LaunchedEffect(Unit) { graph.player.notices.collect { snack.showSnackbar(it) } }
    val sheetScope = rememberCoroutineScope()
    val sheet = remember { PlayerSheet(sheetScope) }
    val bookSheet = remember { PlayerSheet(sheetScope) }
    // The cover that glides between the mini player and now playing (the owner, 4 Dec), following this sheet.
    val flight = remember { CoverFlight() }
    flight.progress = { sheet.progress.value }
    flight.heightPx = { sheet.heightPx }
    // The player's panel opens with the sheet itself, in one motion with the cover (the owner, 4 Dec: a panel
    // following a moment behind left the page showing and then splashed open).
    val panel = sheet.progress
    flight.panel = { sheet.progress.value }
    val player by graph.player.state.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // The tab the user is "in", which stays lit while they browse deeper (album, artist…).
    var currentTab by rememberSaveable { mutableStateOf("home") }
    val appSettings by graph.settings.state.collectAsStateWithLifecycle()

    LaunchedEffect(route) {
        if (route != null) {
            AppLog.i("Nav", route)
            AppLog.screen = route
        }
        if (route != null && route in allTabRoutes) currentTab = route
    }
    LaunchedEffect(Unit) {
        // A new setup starts by picking where the music is (issue #113).
        if (!graph.settings.current.navidromeReady) nav.navigate("welcome")
    }
    LaunchedEffect(sheet.isOpen) {
        val screen = if (sheet.isOpen) "player" else route
        if (screen != null) {
            if (sheet.isOpen) AppLog.i("Nav", "player")
            AppLog.screen = screen
        }
    }
    // Nothing left to show (playback stopped): close now playing.
    LaunchedEffect(player.hasMedia) { if (!player.hasMedia) sheet.close() }
    // Get the playing song's big cover ready as soon as it starts, so opening now playing shows it at once.
    val appContext = LocalContext.current.applicationContext
    LaunchedEffect(player.current?.id) {
        val song = player.current ?: return@LaunchedEffect
        try {
            AnimatedCovers.preload(appContext, graph, song)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Cover", "Preloading the playing song's cover failed: ${e.message}")
        }
    }

    AskForNotifications()

    // The floating bar (Settings › Navigation; the owner, 4 Dec): folded into the mini player while a page scrolls
    // down, back as it scrolls up; the mini player held shows Up next.
    val floating = appSettings.navBarStyle == app.siansa.data.NavBarStyle.FLOATING
    // The floating book or podcast mini player's place, for its player to grow out of (the owner, 5 Dec); none with
    // the classic bar, where it comes up from the bottom.
    val bookCard = remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    LaunchedEffect(floating) { if (!floating) bookCard.value = null }
    var folded by remember { mutableStateOf(false) }
    var upNextOpen by remember { mutableStateOf(false) }
    var barPadding by remember { mutableStateOf(0.dp) }
    // The floating bar's frosted glass (the owner, 4 Dec): the page behind it, blurred.
    val glass = if (floating) appSettings.floatingGlass / 100f else 0f
    val miniGlass = if (floating) appSettings.floatingMiniGlass / 100f else 0f
    val pageLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val glassLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val backdrop = remember(pageLayer, glassLayer) { Backdrop(pageLayer, glassLayer) }
    val blurPx = with(LocalDensity.current) { GLASS_BLUR.toPx() }
    val density = LocalDensity.current
    val foldPx = with(density) { FOLD_AFTER.toPx() }
    val unfoldPx = with(density) { UNFOLD_AFTER.toPx() }
    val canFold by rememberUpdatedState(floating && appSettings.floatingFold && player.hasMedia && !sheet.isOpen)
    val foldOnScroll = remember {
        object : NestedScrollConnection {
            var run = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!canFold) {
                    run = 0f
                    if (folded) folded = false
                    return Offset.Zero
                }
                val (now, left) = foldAfter(folded, run, consumed.y, foldPx, unfoldPx)
                run = left
                if (now != folded) folded = now
                return Offset.Zero
            }
        }
    }
    // A new page, or the setting off, shows the tabs again.
    LaunchedEffect(route, canFold) { if (!canFold || route != null) folded = false }
    LaunchedEffect(sheet.isOpen, player.hasMedia) { if (sheet.isOpen || !player.hasMedia) upNextOpen = false }

    CompositionLocalProvider(LocalNav provides nav, LocalSnack provides snack, LocalPlayerSheet provides sheet, LocalBookSheet provides bookSheet, LocalCoverFlight provides flight) {
      // The sheets need the screen's height before they're drawn, for a drag on the mini player (#600).
      Box(Modifier.fillMaxSize().onGloballyPositioned { flight.root = it }.onSizeChanged { val h = it.height.toFloat().coerceAtLeast(1f); sheet.heightPx = h; bookSheet.heightPx = h }) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                if (floating) {
                    val bookState by graph.bookPlayer.state.collectAsStateWithLifecycle()
                    val active by graph.activePlayer.state.collectAsStateWithLifecycle()
                    val shown = app.siansa.playback.miniShown(active, player.hasMedia, bookState.book != null)
                    FloatingBottomBar(
                        glass = glass,
                        backdrop = backdrop.takeIf { glass > 0f && canBlur },
                        tabs = appSettings.navTabs,
                        current = currentTab,
                        labels = appSettings.floatingLabels,
                        folded = folded && shown == app.siansa.playback.MiniFor.MUSIC,
                        sheetProgress = { maxOf(panel.value, bookSheet.progress.value) },
                        onTab = { tab ->
                            if (tabTapClearsSearch(currentTab, tab.route)) SearchReset.request()
                            if (tabTapScrollsHomeToTop(route, tab.route)) HomeScrollToTop.request()
                            if (currentTab == tab.route) nav.backToTabTop(tab.route) else nav.switchTab(tab.route)
                            currentTab = tab.route
                        },
                        mini = when (shown) {
                            app.siansa.playback.MiniFor.MUSIC -> { m ->
                                Box(m.sheetDragUp(sheet)) {
                                    MiniPlayer(player, onOpen = { upNextOpen = false; sheet.open() }, floating = FloatingMini(
                                        swipe = appSettings.floatingSwipe,
                                        size = appSettings.floatingMiniSize / 100f,
                                        glass = miniGlass,
                                        backdrop = backdrop.takeIf { miniGlass > 0f && canBlur },
                                        onHold = { upNextOpen = !upNextOpen },
                                        leading = {
                                            if (folded) {
                                                FoldedTab(NavTab.entries.firstOrNull { it.route == currentTab }) { folded = false }
                                                Spacer(Modifier.width(Space.Small))
                                            }
                                        },
                                    ))
                                }
                            }
                            app.siansa.playback.MiniFor.BOOK -> { m ->
                                Box(m.sheetDragUp(bookSheet)) {
                                    BookMiniPlayer(
                                        bookState,
                                        floating = FloatingMini(
                                            swipe = false, onHold = {}, leading = {},
                                            size = appSettings.floatingMiniSize / 100f,
                                            glass = miniGlass,
                                            backdrop = backdrop.takeIf { miniGlass > 0f && canBlur },
                                        ),
                                        onPlaced = { c ->
                                            val root = flight.root
                                            if (root != null && root.isAttached && c.isAttached && bookSheet.progress.value == 0f) bookCard.value = root.localBoundingBoxOf(c)
                                        },
                                    ) { bookSheet.open() }
                                }
                            }
                            app.siansa.playback.MiniFor.NONE -> null
                        },
                    )
                } else run {
                    // See-through: the page shows through the top of the bar and fades out behind the tabs, in the
                    // theme's own colour, so the tabs stand out in light mode too (issue #699).
                    Column(Modifier.background(Brush.verticalGradient(*bottomBarStops(MaterialTheme.colorScheme.surface)))) {
                        // One mini player: the player started last (beta #45). Pausing keeps it; stopping it leaves
                        // none, so the other never shows from behind. The choice is the app's, not this screen's.
                        val bookState by graph.bookPlayer.state.collectAsStateWithLifecycle()
                        val active by graph.activePlayer.state.collectAsStateWithLifecycle()
                        Box(
                            Modifier.graphicsLayer {
                                // Fades and recedes as the player's panel opens out of it (#600; the owner, 4 Dec), so the two become one.
                                val p = maxOf(panel.value, bookSheet.progress.value)
                                alpha = miniAlpha(p)
                                val s = miniScale(p)
                                scaleX = s; scaleY = s
                                transformOrigin = TransformOrigin(0.5f, 1f)
                            },
                        ) {
                            when (app.siansa.playback.miniShown(active, player.hasMedia, bookState.book != null)) {
                                app.siansa.playback.MiniFor.MUSIC -> Box(Modifier.sheetDragUp(sheet)) { MiniPlayer(player, onOpen = { sheet.open() }) }
                                app.siansa.playback.MiniFor.BOOK -> Box(Modifier.sheetDragUp(bookSheet)) { BookMiniPlayer(bookState) { bookSheet.open() } }
                                app.siansa.playback.MiniFor.NONE -> Unit
                            }
                        }
                        BottomTabs(appSettings.navTabs, currentTab) { tab ->
                            if (tabTapClearsSearch(currentTab, tab.route)) SearchReset.request()
                            if (tabTapScrollsHomeToTop(route, tab.route)) HomeScrollToTop.request()
                            if (currentTab == tab.route) nav.backToTabTop(tab.route) else nav.switchTab(tab.route)
                            currentTab = tab.route
                        }
                    }
                }
            },
        ) { padding ->
          val bottomPadding = padding.calculateBottomPadding()
          androidx.compose.runtime.SideEffect { barPadding = bottomPadding }
          CompositionLocalProvider(LocalBottomBarPadding provides bottomPadding) {
            NavHost(
                navController = nav,
                startDestination = "home",
                // The page runs on under the see-through bottom bar; scrolling pages pad their end with
                // LocalBottomBarPadding so nothing is stuck behind it.
                modifier = Modifier.consumeWindowInsets(padding).nestedScroll(foldOnScroll).then(
                    if ((glass > 0f || miniGlass > 0f) && canBlur) Modifier.pageBehindGlass(backdrop, { barPadding.toPx() }, blurPx) else Modifier,
                ),
                // Quick cross-fades between pages instead of the default slow ones.
                enterTransition = { fadeIn(tween(140)) },
                exitTransition = { fadeOut(tween(90)) },
                popEnterTransition = { fadeIn(tween(140)) },
                popExitTransition = { fadeOut(tween(90)) },
            ) {
                siansaRoutes(nav)
            }
          }
        }

        // Up next, from the floating mini player held: above it, closed by a tap outside or Back.
        if (upNextOpen && floating && player.hasMedia) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { upNextOpen = false } }.testTag("miniUpNextScrim"))
            MiniUpNext(
                player,
                onPick = { index -> graph.player.skipTo(index); upNextOpen = false },
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = Space.Medium, end = Space.Medium, bottom = barPadding + Space.Small),
            )
            BackHandler { upNextOpen = false }
        }
        // "Start song radio" from any menu asks Steady or DJ here (issue #337).
        RadioChooserHost()
        DjNeedsBlendsHost()
        BackHandler(enabled = sheet.isOpen) { sheet.close() }
        // The book player slides up like now playing (issue #542); without a book loaded it closes itself.
        val bookLoaded by graph.bookPlayer.state.collectAsStateWithLifecycle()
        LaunchedEffect(bookLoaded.book) { if (bookLoaded.book == null) bookSheet.close() }
        BackHandler(enabled = bookSheet.isOpen) { bookSheet.close() }
        // Each sheet is one card moved by its progress (#600): below the screen at 0, filling it at 1, its top
        // corners rounding as it leaves the top and its content fading in over the first part of the way.
        val cornerMaxPx = with(LocalDensity.current) { 28.dp.toPx() }
        val morphShadowPx = with(LocalDensity.current) { MORPH_SHADOW.toPx() }
        if (bookSheet.isVisible) {
            // Books and podcasts grow out of the floating mini player too (the owner, 5 Dec).
            val from = bookCard.value
            val morph = from != null && !from.isEmpty
            val veil = androidx.compose.ui.graphics.lerp(rememberCoverColor(bookLoaded.book?.cover), Color.Black, 0.45f)
            if (morph) Box(Modifier.fillMaxSize().graphicsLayer { alpha = morphDimAlpha(bookSheet.progress.value) }.background(Color.Black))
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (morph) Modifier.morphFrom({ bookSheet.progress.value }, { bookCard.value ?: from!! }, { (bookCard.value ?: from!!).height / 2f }, morphShadowPx)
                        else Modifier.graphicsLayer {
                            val p = bookSheet.progress.value
                            translationY = (1f - p) * size.height
                            alpha = sheetAlpha(p)
                            val corner = sheetCornerPx(p, size.height, cornerMaxPx)
                            shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                            clip = true
                        },
                    ),
            ) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    BookPlayerScreen(nav, onClose = { bookSheet.close() })
                }
                if (morph) Box(Modifier.fillMaxSize().graphicsLayer { alpha = morphVeilAlpha(bookSheet.progress.value) }.background(veil))
            }
        }
        if (sheet.isVisible) {
            // The mini player grows into now playing and shrinks back into it (the owner, 5 Dec: idea B, the morph;
            // see PlayerMorph.kt). Opened with no mini player to grow from, it comes up from the bottom as before.
            val from = flight.miniCard
            val morph = from != null && !from.isEmpty
            val veil = miniBackground(rememberCoverColor(player.current?.cover))
            if (morph) Box(Modifier.fillMaxSize().graphicsLayer { alpha = morphDimAlpha(panel.value) }.background(Color.Black))
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (morph) Modifier.morphFrom({ panel.value }, { flight.miniCard ?: from!! }, { flight.miniCardCorner }, morphShadowPx)
                        else Modifier.graphicsLayer {
                            val p = panel.value
                            translationY = sheetSlidePx(p, size.height)
                            val corner = sheetCornerPx(p, size.height, cornerMaxPx)
                            shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                            alpha = if (sheet.closing) 1f else sheetAlpha(p)
                            clip = true
                        },
                    ),
            ) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    Box(Modifier.fillMaxSize().onGloballyPositioned { flight.sheet = it }) {
                        PlayerScreen(nav, onClose = { sheet.close() })
                    }
                }
                // The mini player's colour over now playing at first, clearing as it grows, so one becomes the other.
                if (morph) Box(Modifier.fillMaxSize().graphicsLayer { alpha = morphVeilAlpha(panel.value) }.background(veil))
            }
            // The playing song's cover on its way between the mini player and now playing (the owner, 4 Dec).
            val flies by remember(flight) { androidx.compose.runtime.derivedStateOf { flight.flying } }
            if (flies) {
                val miniCorner = with(density) { MINI_COVER_CORNER.toPx() }
                val bigCorner = with(density) { BIG_COVER_CORNER.toPx() }
                androidx.compose.foundation.Canvas(
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = flightAlpha(sheet.progress.value)
                    }.testTag("coverFlight"),
                ) {
                    val mini = flight.mini
                    val big = flight.big
                    val layer = flight.layer
                    if (mini != null && big != null && layer != null) {
                        val p = sheet.progress.value
                        val from = flight.miniCard
                        // Growing out of the mini player, the cover's place grows with the shape; coming up from the
                        // bottom, it's moved down with now playing.
                        val to = if (from != null && !from.isEmpty) {
                            bigInCard(big, panelRect(from, androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), panel.value), size.width)
                        } else big.translate(0f, sheetSlidePx(panel.value, size.height))
                        drawFlight(layer, big, flightRect(mini, to, p, 0f), miniCorner + (bigCorner - miniCorner) * coverEase(p))
                    }
                }
            }
        }
      }
    }
}

/**
 * Dragging up on a mini player pulls its sheet up with the finger (#600); let go and it opens or springs back,
 * taking the finger's speed. Sideways swipes (next and previous) are left to the mini player itself.
 */
private fun Modifier.sheetDragUp(sheet: PlayerSheet): Modifier = pointerInput(sheet) {
    val tracker = VelocityTracker()
    detectVerticalDragGestures(
        onDragStart = { tracker.resetTracking() },
        onDragEnd = { sheet.settle(tracker.calculateVelocity().y) },
        onDragCancel = { sheet.settle(0f) },
    ) { change, dy ->
        change.consume()
        tracker.addPosition(change.uptimeMillis, change.position)
        sheet.dragBy(dy)
    }
}

/** Opens another tab where it was left, keeping each tab's own history. */
fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo("home") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Tapping the tab you're already in goes back to that tab's first screen. */
fun NavHostController.backToTabTop(route: String) {
    if (!popBackStack(route, inclusive = false)) switchTab(route)
}

/**
 * The floating bar's bottom (the owner, 4 Dec): the [mini] player floating above the rounded [tabs], over a soft fade
 * of the page. [folded], the tabs fade away and the mini player slides down into their place; the bar keeps its
 * height, so pages don't move.
 */
@Composable
private fun FloatingBottomBar(
    glass: Float,
    backdrop: Backdrop?,
    tabs: List<NavTab>,
    current: String,
    labels: Boolean,
    folded: Boolean,
    sheetProgress: () -> Float,
    onTab: (NavTab) -> Unit,
    mini: (@Composable (Modifier) -> Unit)?,
) {
    val fold by androidx.compose.animation.core.animateFloatAsState(if (folded) 1f else 0f, tween(FOLD_MS), label = "fold")
    val shiftPx = with(LocalDensity.current) { (FLOATING_BAR_HEIGHT + Space.Small).toPx() }
    Column(
        Modifier
            // No fade band behind it (the owner, 5 Dec): the page runs on behind and below the floating bar and its
            // mini player, which carry their own surfaces.
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = Space.Medium, end = Space.Medium, top = Space.Small, bottom = Space.Small)
            .testTag("floatingBar"),
    ) {
        if (mini != null) {
            mini(
                Modifier
                    .zIndex(1f)
                    .offset { androidx.compose.ui.unit.IntOffset(0, (shiftPx * fold).roundToInt()) }
                    .graphicsLayer {
                        // Fades and recedes as a sheet comes up over it (#600), as the classic one does.
                        val p = sheetProgress()
                        alpha = miniAlpha(p)
                        val s = miniScale(p)
                        scaleX = s; scaleY = s
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    },
            )
            Spacer(Modifier.height(Space.Small))
        }
        FloatingTabs(
            tabs, current, labels,
            glass = glass,
            backdrop = backdrop,
            onTab = { if (!folded) onTab(it) },
            // As now playing grows out of the mini player, the tabs sink and fade away beneath it (the owner, 5 Dec).
            modifier = Modifier.graphicsLayer {
                val p = sheetProgress()
                alpha = (1f - fold) * tabsAwayAlpha(p)
                translationY = shiftPx * (fold * FOLD_SINK + tabsSink(p))
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniPlayer(state: PlayerState, onOpen: () -> Unit, floating: FloatingMini? = null) {
    val graph = LocalGraph.current
    val haptics = LocalHapticFeedback.current
    val flight = LocalCoverFlight.current
    // Gone, its cover has no place for the gliding cover to land.
    androidx.compose.runtime.DisposableEffect(flight) { onDispose { flight.mini = null } }
    val song = state.current ?: return
    // Tinted with the cover's colour, like now playing, and darkened so white text stays readable.
    val tone = rememberCoverColor(song.cover)
    val background = miniBackground(tone)
    val shape = if (floating != null) FloatingShape else RoundedCornerShape(MINI_CARD_CORNER)
    Box(if (floating != null) Modifier else Modifier.padding(horizontal = Space.Small, vertical = Space.Tight)) {
      CompositionLocalProvider(LocalContentColor provides Color.White) {
        val cardCorner = if (floating != null) -1f else with(LocalDensity.current) { MINI_CARD_CORNER.toPx() }
        // The floating bar's mini player is one line, from slim up to the classic one's height (Settings › Navigation ›
        // Mini player size; the owner, 4 Dec), its buttons without the extra touch margin, and the progress line inside
        // it along its bottom. It can be see-through, over the page blurred like the bar's glass.
        val slim = floating != null
        val dims = miniSize(floating?.size ?: 1f)
        val tint = background.copy(alpha = miniGlassAlpha(floating?.glass ?: 0f))
        val at = remember { floatArrayOf(0f, 0f) }
        Box(
            Modifier
                .onGloballyPositioned { flight.miniCardAt(it, cardCorner); val p = it.positionInRoot(); at[0] = p.x; at[1] = p.y }
                .clip(shape)
                .drawBehind {
                    if ((floating?.glass ?: 0f) > 0f) floating?.backdrop?.drawBehindAt(this, at[0], at[1])
                    drawRect(tint)
                    if (floating != null) drawGlassSheen(floating.glass, 1.dp.toPx())
                },
        ) {
          CompositionLocalProvider(
              androidx.compose.material3.LocalMinimumInteractiveComponentSize provides
                  if (slim) dims.button else androidx.compose.material3.LocalMinimumInteractiveComponentSize.current,
          ) {
          Column {
            // Swipe the song left for the next one, right for the one before (issue #310): it follows the finger,
            // and springs back when let go short of a quarter of the bar.
            val scope = rememberCoroutineScope()
            val drag = remember(song.id) { Animatable(0f) }
            var barWidth by remember { mutableIntStateOf(1) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .testTag("miniPlayer")
                    .onSizeChanged { barWidth = it.width.coerceAtLeast(1) }
                    .pointerInput(song.id, floating?.swipe) {
                        // The floating bar's swipes can be switched off (Settings › Navigation).
                        if (floating != null && !floating.swipe) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val moved = drag.value
                                scope.launch {
                                    val swipe = miniSwipe(moved, barWidth, graph.player.hasNext(), graph.player.hasPrevious())
                                    if (swipe == MiniSwipe.NONE && moved < -barWidth * 0.25f) {
                                        AppLog.i("Player", "Mini player swiped for the next song, but there's none after this one")
                                    }
                                    // A short buzz as the song changes (issue #763); the phone's touch-feedback setting decides
                                    // whether it's felt.
                                    if (swipe != MiniSwipe.NONE) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    when (swipe) {
                                        MiniSwipe.NEXT -> { drag.animateTo(-barWidth.toFloat()); graph.player.next() }
                                        MiniSwipe.PREVIOUS -> { drag.animateTo(barWidth.toFloat()); graph.player.previousTrack() }
                                        // The same song from its start: the bar comes back, as the song doesn't change.
                                        MiniSwipe.RESTART -> { graph.player.previousTrack(); drag.animateTo(0f) }
                                        MiniSwipe.NONE -> drag.animateTo(0f)
                                    }
                                }
                            },
                            onDragCancel = { scope.launch { drag.animateTo(0f) } },
                        ) { change, dx ->
                            change.consume()
                            scope.launch { drag.snapTo(drag.value + dx) }
                        }
                    }
                    .then(
                        if (floating != null) {
                            Modifier.combinedClickable(onClick = onOpen, onLongClickLabel = "Up next", onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                floating.onHold()
                            })
                        } else Modifier.clickable(onClick = onOpen),
                    )
                    .then(
                        // The cover sits further in from the pill's round end, with room around it (the owner, 4 Dec).
                        if (slim) Modifier.heightIn(min = dims.height).padding(start = if (dims.big) Space.Page else Space.Medium, end = Space.Small)
                        else Modifier.padding(Space.Small),
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                floating?.leading?.invoke()
                MiniSong(
                    song.title, song.artist, dragged = { drag.value }, barWidth = barWidth, modifier = Modifier.weight(1f),
                    coverSize = if (slim) dims.cover else MINI_COVER, slim = slim && !dims.big,
                    cover = {
                        Cover(
                            song.cover, 150,
                            // Where the gliding cover lands; it steps aside while that one is on its way.
                            it.onGloballyPositioned { c -> flight.miniAt(c) }
                                .graphicsLayer { alpha = miniCoverAlpha(maxOf(flight.progress(), flight.panel()), flight.flying) },
                            RoundedCornerShape(MINI_COVER_CORNER),
                        )
                    },
                )
                // The buttons and their order are set in Settings › Player › Mini player (issue #346).
                val settings by graph.settings.state.collectAsStateWithLifecycle()
                settings.miniButtons.forEach { button ->
                    MiniPlayerButton(button, state, song, onOpen, size = if (slim) dims.button else MINI_BUTTON, onStop = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        graph.player.stop()
                    })
                }
            }
            if (!slim) MiniProgress(state.durationMs, Space.Small)
          }
          // Slim: the progress line along the pill's bottom, inside it, adding nothing to its height.
          if (slim) Box(Modifier.align(Alignment.BottomCenter)) { MiniProgress(state.durationMs, Space.Section) }
          }
        }
      }
    }
}

/**
 * The mini player's song: its cover, and beside it the title and artist. Swiped for the next or the last song
 * ([dragged] px of a bar [barWidth] px wide), the cover stays where it is and only the words follow the finger, fading
 * as they go and never over the cover; the cover changes when the song does (the owner, 14 Nov: the whole line slid
 * away and the bar looked empty).
 */
@Composable
internal fun MiniSong(
    title: String,
    artist: String,
    dragged: () -> Float,
    barWidth: Int,
    modifier: Modifier = Modifier,
    coverSize: Dp = MINI_COVER,
    /** The slim mini player's smaller title, so title and artist fit its one line. */
    slim: Boolean = false,
    cover: @Composable (Modifier) -> Unit,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        cover(Modifier.size(coverSize).testTag("miniCover"))
        Spacer(Modifier.width(if (slim) Space.Small else Space.Medium))
        // Clipped to their own place: the words slide out under the cover's edge and the buttons', not across them.
        Box(Modifier.weight(1f).clipToBounds()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationX = dragged()
                        alpha = 1f - (kotlin.math.abs(dragged()) / barWidth).coerceIn(0f, 0.7f)
                    }
                    .testTag("miniWords"),
            ) {
                Text(title, style = if (slim) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One of the mini player's buttons (issue #346); each sits in a [size] slot (48 dp, 40 in the slim one), so they stay evenly spaced. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniPlayerButton(button: MiniButton, state: PlayerState, song: app.siansa.data.Song, onOpen: () -> Unit, size: Dp = MINI_BUTTON, onStop: () -> Unit) {
    val graph = LocalGraph.current
    when (button) {
        // Tap to play or pause; press and hold to stop and clear the queue.
        MiniButton.PLAY -> Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .combinedClickable(onClick = { graph.player.togglePlay() }, onLongClick = onStop),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause")
        }
        MiniButton.CAST -> CastButton()
        MiniButton.NEXT -> IconButton(onClick = { graph.player.next() }) { Icon(Icons.Rounded.SkipNext, "Next") }
        // Opens now playing with the lyrics showing.
        MiniButton.LYRICS -> IconButton(onClick = { LyricsShortcut.open(); onOpen() }) {
            Icon(Icons.Rounded.ChatBubble, "Lyrics")
        }
        MiniButton.ADD -> {
            val launch = rememberPlayLauncher()
            var picking by remember { mutableStateOf(false) }
            // A Flow mix is saved whole, under its own name (the owner, 15 Nov); any other music adds the song.
            val mix = graph.flow.live(state)
            IconButton(onClick = { picking = true }) { Icon(Icons.Rounded.AddCircleOutline, if (mix != null) "Save this mix as a playlist" else "Add to playlist") }
            if (picking && mix != null) {
                SaveAsPlaylistDialog(mix.name, state.queue) { picking = false }
            } else if (picking) {
                AddToPlaylistDialog(listOf(song)) { message ->
                    picking = false
                    message?.let { launch.notify(it) }
                }
            }
        }
        MiniButton.LIKE -> {
            val changes by graph.favorites.changes.collectAsStateWithLifecycle()
            val liked = changes.let { graph.favorites.isLiked(song) }
            IconButton(onClick = { graph.favorites.toggle(song) }) {
                Icon(
                    if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    if (liked) "Remove from liked songs" else "Like",
                    tint = if (liked) Accent else LocalContentColor.current,
                )
            }
        }
    }
}

/** Kept separate so the twice-a-second position update only redraws the thin progress line. */
@Composable
private fun MiniProgress(durationMs: Long, edge: Dp = Space.Small) {
    val position by rememberPosition()
    val fraction = if (durationMs > 0) (position.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(horizontal = edge).height(2.dp).clip(RoundedCornerShape(1.dp)).background(Color.White.copy(alpha = 0.2f))) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(Color.White))
    }
}

@Composable
private fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < 33) return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

/**
 * Keeps the page as it's drawn for the floating bar's glass (the owner, 4 Dec): the whole page into [Backdrop.page],
 * and the strip at its bottom the bar floats over ([stripPx] tall) into [Backdrop.glass], blurred by [blurPx] on the
 * graphics chip. The page itself is drawn as always.
 */
private fun Modifier.pageBehindGlass(backdrop: Backdrop, stripPx: androidx.compose.ui.unit.Density.() -> Float, blurPx: Float): Modifier =
    onGloballyPositioned { val p = it.positionInRoot(); backdrop.pageX = p.x; backdrop.pageY = p.y }
        .drawWithContent {
            backdrop.page.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.page)
            val strip = stripPx().coerceIn(1f, size.height)
            val top = size.height - strip
            backdrop.stripTop = top
            backdrop.glass.renderEffect = androidx.compose.ui.graphics.BlurEffect(blurPx, blurPx, androidx.compose.ui.graphics.TileMode.Clamp)
            backdrop.glass.record(size = androidx.compose.ui.unit.IntSize(size.width.toInt(), strip.toInt())) {
                translate(0f, -top) { drawLayer(backdrop.page) }
            }
            backdrop.ready = true
        }

/** How far a page scrolls down before the floating bar folds, and up before it comes back. */
private val FOLD_AFTER = 48.dp
private val UNFOLD_AFTER = 24.dp

/** The floating mini player's slimmest height (a third less than the classic one's), its cover and its buttons. */
internal val MINI_SLIM_HEIGHT = 44.dp

/** The floating mini player at its fullest: as tall as the classic one. */
internal val MINI_FULL_HEIGHT = 64.dp
internal val MINI_SLIM_COVER = 32.dp
internal val MINI_SLIM_BUTTON = 40.dp

/** The classic mini player's cover and buttons. */
internal val MINI_COVER = 44.dp
internal val MINI_BUTTON = 48.dp

/** The classic mini player's corners, which the player's panel grows from. */
private val MINI_CARD_CORNER = 10.dp

/** How long the floating bar takes to fold or unfold. */
private const val FOLD_MS = 220

/** How far the tabs sink as they fade, as a share of the mini player's slide. */
private const val FOLD_SINK = 0.4f

/** What a swipe on the mini player does (issue #310). */
enum class MiniSwipe { NEXT, PREVIOUS, RESTART, NONE }

/**
 * A swipe of [moved] px on a bar [width] px wide: past a quarter left is the next song, right the one before. With no
 * song after this one ([hasNext]), a swipe left springs back, as Now playing's cover does: the owner, 11 Nov, rolled the
 * dice (one song), swiped, and the music stopped with the bar left empty. With none before ([hasPrevious]), a swipe
 * right starts this song again and springs back.
 */
fun miniSwipe(moved: Float, width: Int, hasNext: Boolean = true, hasPrevious: Boolean = true): MiniSwipe = when {
    moved < -width * 0.25f -> if (hasNext) MiniSwipe.NEXT else MiniSwipe.NONE
    moved > width * 0.25f -> if (hasPrevious) MiniSwipe.PREVIOUS else MiniSwipe.RESTART
    else -> MiniSwipe.NONE
}
