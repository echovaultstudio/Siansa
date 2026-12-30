package app.siansa.ui

import app.siansa.data.MiniButton
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder

import app.siansa.data.NavTab

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.windowInsetsBottomHeight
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import app.siansa.playback.PlayerState

/** A bottom-bar tab's look; which tabs show, and in what order, is set in Settings › Design lab › Navigation (issue #346). */
internal fun NavTab.icon(): ImageVector = when (this) {
    NavTab.HOME -> Icons.Rounded.Home
    NavTab.SEARCH -> Icons.Rounded.Search
    NavTab.LIBRARY -> Icons.Rounded.LibraryMusic
    // The Portal: Your Sound, Create a Vibe and the Time Machine.
    NavTab.DSCVR -> PortalSwirl
    NavTab.SETTINGS -> Icons.Rounded.Settings
}

/**
 * The colour of the chosen tab's name on the Classic bar, as Navigation's Chosen tab's name says: Material's own for the
 * theme (unspecified, so its bar takes the theme's second colour), the accent, or the colour of the page's words.
 */
@Composable
internal fun tabNameColour(choice: app.siansa.data.TabNameColour): Color = when (choice) {
    app.siansa.data.TabNameColour.THEME -> Color.Unspecified
    app.siansa.data.TabNameColour.ACCENT -> Accent
    app.siansa.data.TabNameColour.PLAIN -> MaterialTheme.colorScheme.onSurface
}

/**
 * The colour of the chosen tab's name on the Floating bar, which draws its own names: the theme's second colour (the one
 * Material's bar takes for [tabNameColour]'s Theme), the accent, or the colour of the page's words.
 */
@Composable
internal fun floatingTabNameColour(choice: app.siansa.data.TabNameColour): Color = when (choice) {
    app.siansa.data.TabNameColour.THEME -> MaterialTheme.colorScheme.secondary
    app.siansa.data.TabNameColour.ACCENT -> Accent
    app.siansa.data.TabNameColour.PLAIN -> MaterialTheme.colorScheme.onSurface
}

/** The tabs along the bottom, [current] lit, its name in [name]; on their own so screenshot tests can draw them (#710). */
@Composable
internal fun BottomTabs(shown: List<NavTab>, current: String, name: app.siansa.data.TabNameColour = app.siansa.data.TabNameColour.THEME, onTab: (NavTab) -> Unit) {
    val colours = androidx.compose.material3.NavigationBarItemDefaults.colors(selectedTextColor = tabNameColour(name))
    NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
        shown.forEach { tab ->
            NavigationBarItem(
                selected = current == tab.route,
                onClick = { onTab(tab) },
                colors = colours,
                icon = { Icon(tab.icon(), null) },
                // One line that gets a little smaller instead of cutting a word: "Your Library" stays whole with a
                // larger font (issue #720).
                label = { WholeWordsText(tab.label, LocalTextStyle.current.copy(fontSize = 11.sp, letterSpacing = (-0.2).sp), maxLines = 1) },  // text: exact
            )
        }
    }
}

/** Every route that's a tab, shown or not, so the bar knows which tab a page belongs to. */
private val allTabRoutes = NavTab.entries.map { it.route }.toSet()

/** Height of the bottom bar (mini player + tabs), which the page runs on under, so scrolling pages can end above it. */
val LocalBottomBarPadding = compositionLocalOf { 0.dp }

/**
 * The classic bottom bar's colours down the fade at its top edge (issue #699), from its top (0) to the fade's end (1):
 * clear, so the page runs out under the bar without a line, to [surface] as solid as [opacity] says (0 clear … 1
 * solid; [classicBarOpacity] of Settings › Navigation's Opacity). [surface] is the theme's, so the tabs' own colours
 * stand out on it in light and dark.
 */
fun bottomBarStops(surface: Color, opacity: Float = CLASSIC_BAR_OPACITY): Array<Pair<Float, Color>> {
    val solid = opacity.coerceIn(0f, 1f)
    return arrayOf(
        0f to surface.copy(alpha = 0f),
        0.5f to surface.copy(alpha = 0.92f * solid),
        1f to surface.copy(alpha = solid),
    )
}

/**
 * How solid the classic bar is with its Opacity kept as [glass] (how see-through, 0 to 100): solid at 0, and at 100
 * still the thin tint the floating bar keeps at its clearest ([glassSurfaceAlpha]), so the tabs read on any page.
 */
fun classicBarOpacity(glass: Int): Float = glassSurfaceAlpha(glass / 100f)

/** How solid the classic bar is at first. */
val CLASSIC_BAR_OPACITY = classicBarOpacity(app.siansa.data.CLASSIC_GLASS_DEFAULT)

/**
 * How tall that fade is: it ends where a tab's icon begins (12 dp down Material's navigation bar), however tall the bar
 * is with the mini player and the phone's own buttons under it. Below it the bar is one even shade to its foot, so
 * the icons and their names sit on the same ground everywhere.
 */
internal val BAR_FADE = 12.dp // spacing: exact (a fade's height, not a gap)

/** What the classic bar is filled with: [bottomBarStops] down its first [BAR_FADE], then [surface] at [opacity] to its foot. */
@Composable
fun bottomBarFill(surface: Color, opacity: Float = CLASSIC_BAR_OPACITY): Brush =
    Brush.verticalGradient(*bottomBarStops(surface, opacity), endY = with(LocalDensity.current) { BAR_FADE.toPx() })

/** Bottom padding for a scrolling page: clear of the bottom bar, plus [extra]. */
@Composable
fun bottomBarPadding(extra: Dp = Space.Section): Dp = LocalBottomBarPadding.current + extra

/**
 * The end of a page's scroll (issue #1674): padded
 * by the bars' height, so the page runs on to the screen's bottom edge behind the mini player and the tabs, and its last
 * row still scrolls up clear of them. On the scrolling column, after verticalScroll.
 */
@Composable
fun Modifier.endBehindBars(): Modifier = padding(bottom = LocalBottomBarPadding.current)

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

/**
 * The phone's frame: every page, the players over them and the bar below. Until there's a server to play from
 * ([app.siansa.data.AppSettings.hasServer]) only the setup's pages show, with no bar, no Home behind them and nothing
 * else to open. [restored]: started again after a restore.
 */
@Composable
fun SiansaRoot(restored: Boolean = false) {
    val graph = LocalGraph.current
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    // Messages from the player, e.g. a song that can't play while offline.
    LaunchedEffect(Unit) { graph.player.notices.collect { snack.showSnackbar(it) } }
    val sheetScope = rememberCoroutineScope()
    val sheet = remember { PlayerSheet(sheetScope) }
    val bookSheet = remember { PlayerSheet(sheetScope) }
    val player by graph.player.state.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // The tab the user is "in", which stays lit while they browse deeper (album, artist…).
    var currentTab by rememberSaveable { mutableStateOf("home") }
    val appSettings by graph.settings.state.collectAsStateWithLifecycle()
    // Once Siansa Beats makes the Portal, its daily mixes are there and not on Home, until pinned.
    val beatsPortal by app.siansa.net.BeatsSound.portal.collectAsStateWithLifecycle()
    LaunchedEffect(beatsPortal, appSettings.beatsReady, appSettings.beatsOff) { if (appSettings.beatsReady && graph.beatsPortal.on) graph.settings.dailyMixesToPortal() }

    LaunchedEffect(route) {
        if (route != null) {
            AppLog.i("Nav", route)
            AppLog.screen = route
        }
        if (route != null && route in allTabRoutes) currentTab = route
    }
    // A new setup starts by picking where the music is (issue #113), as the first page: nothing is behind it, so Back
    // leaves the app, and Home isn't seen for a moment before it.
    val settingUp = !appSettings.hasServer
    val firstPage = rememberSaveable { if (settingUp) SETUP else "home" }
    KeepToSetup(nav, settingUp)
    LaunchedEffect(Unit) {
        // Back from a backup with no library here yet (a new phone): its first sync shows, as after a first setup.
        if (!restored || settingUp) return@LaunchedEffect
        nav.currentBackStackEntryFlow.first()
        graph.library.loaded.first { it }
        if (!graph.library.isSynced) withContext(Dispatchers.Main) { nav.navigate("sync") }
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

    // Asked once there's a server, not over the setup's first page before Siansa has said anything.
    if (!settingUp) AskForNotifications()

    // The floating bar (Settings › Design lab › Navigation): folded into the mini player while a page scrolls
    // down, back as it scrolls up; the mini player held shows Up next.
    val floating = appSettings.navBarStyle == app.siansa.data.NavBarStyle.FLOATING
    var folded by remember { mutableStateOf(false) }
    // The page's ticked songs (issue #2083): their buttons stand in the tabs' place. A new page starts with none.
    val ticks = remember { SongTicks() }
    LaunchedEffect(entry?.id) { ticks.clear() }
    // The keyboard (Search) would stand over their buttons.
    val focus = LocalFocusManager.current
    LaunchedEffect(ticks.on) { if (ticks.on) focus.clearFocus() }
    var upNextOpen by remember { mutableStateOf(false) }
    var barPadding by remember { mutableStateOf(0.dp) }
    // The floating bar's frosted glass: the page behind it, blurred.
    val glass = if (floating) appSettings.floatingGlass / 100f else 0f
    val miniGlass = if (floating) appSettings.floatingMiniGlass / 100f else 0f
    val pageLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val glassLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val backdrop = remember(pageLayer, glassLayer) { Backdrop(pageLayer, glassLayer) }
    val blurPx = with(LocalDensity.current) { GLASS_BLUR.toPx() }
    val density = LocalDensity.current
    val foldPx = with(density) { FOLD_AFTER.toPx() }
    val unfoldPx = with(density) { UNFOLD_AFTER.toPx() }
    val canFold by rememberUpdatedState(floating && appSettings.floatingFold && player.hasMedia && !sheet.isOpen && !ticks.on)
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

    CompositionLocalProvider(LocalNav provides nav, LocalSnack provides snack, LocalPlayerSheet provides sheet, LocalBookSheet provides bookSheet, LocalSongTicks provides ticks) {
      val tickActions = rememberTickActions(ticks)
      // The sheets need the screen's height before they're drawn, for a drag on the mini player (#600).
      Box(Modifier.fillMaxSize().onSizeChanged { val h = it.height.toFloat().coerceAtLeast(1f); sheet.heightPx = h; bookSheet.heightPx = h }) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            // An open player covers the whole page: its messages show over it, below.
            snackbarHost = { if (!sheet.covers && !bookSheet.covers) SnackbarHost(snack) },
            bottomBar = {
                if (settingUp || isSetupPage(route)) {
                    // Nothing to go to yet: only the room of the phone's own bar, so the setup's pages end clear of it.
                    Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
                } else if (floating) {
                    val bookState by graph.bookPlayer.state.collectAsStateWithLifecycle()
                    val active by graph.activePlayer.state.collectAsStateWithLifecycle()
                    val previewing = rememberLastPreview()
                    val slot = app.siansa.playback.miniSlot(app.siansa.playback.miniShown(active, player.hasMedia, bookState.book != null), previewing.now != null)
                    FloatingBottomBar(
                        glass = glass,
                        backdrop = backdrop.takeIf { glass > 0f && canBlur },
                        tabs = appSettings.navTabs,
                        current = currentTab,
                        labels = appSettings.floatingLabels,
                        name = appSettings.floatingTabName,
                        ticks = ticks,
                        tickButtons = { tickActions.buttons(inQueue = false) },
                        folded = folded && !ticks.on && (slot == app.siansa.playback.MiniSlot.MUSIC || slot == app.siansa.playback.MiniSlot.PREVIEW),
                        onTop = { backdrop.barTop = it },
                        onTab = { tab ->
                            if (tabTapClearsSearch(currentTab, tab.route)) SearchReset.request()
                            if (tab.route == "search") SearchReset.open()
                            if (tabTapScrollsHomeToTop(route, tab.route)) HomeScrollToTop.request()
                            if (tabTapScrollsToTop(route, tab.route)) TabScrollToTop.request(tab.route)
                            if (currentTab == tab.route) nav.backToTabTop(tab.route) else nav.switchTab(tab.route)
                            currentTab = tab.route
                        },
                        slot = slot,
                        mini = { kind, m ->
                          when (kind) {
                            app.siansa.playback.MiniSlot.PREVIEW -> previewing.last?.let { p ->
                                Box(m) {
                                    PreviewMini(p, FloatingMini(
                                        swipe = false, onHold = {}, leading = {},
                                        size = appSettings.floatingMiniSize / 100f,
                                    )) { graph.previews.stop() }
                                }
                            }
                            app.siansa.playback.MiniSlot.MUSIC -> {
                                Box(m.sheetDragUp(sheet)) {
                                    MiniLift(sheet) { MiniPlayer(player, onOpen = { upNextOpen = false; sheet.open() }, floating = FloatingMini(
                                        swipe = appSettings.floatingSwipe,
                                        size = appSettings.floatingMiniSize / 100f,
                                        glass = miniGlass,
                                        backdrop = backdrop.takeIf { miniGlass > 0f && canBlur },
                                        onHold = { upNextOpen = !upNextOpen },
                                        // The mini player looks the same folded or not: only the tabs hide.
                                        leading = {},
                                    )) }
                                }
                            }
                            app.siansa.playback.MiniSlot.BOOK -> {
                                Box(m.sheetDragUp(bookSheet)) {
                                    MiniLift(bookSheet) { BookMiniPlayer(
                                        bookState,
                                        floating = FloatingMini(
                                            swipe = false, onHold = {}, leading = {},
                                            size = appSettings.floatingMiniSize / 100f,
                                            glass = miniGlass,
                                            backdrop = backdrop.takeIf { miniGlass > 0f && canBlur },
                                        ),
                                    ) { bookSheet.open() } }
                                }
                            }
                            app.siansa.playback.MiniSlot.NONE -> Unit
                          }
                        },
                    )
                } else run {
                    // The page fades out under the bar's top edge; behind the mini player and the tabs the bar is the
                    // theme's own colour, so the tabs stand out in light mode too (issue #699), as solid as
                    // Navigation's Opacity says.
                    Column(Modifier.background(bottomBarFill(MaterialTheme.colorScheme.surface, classicBarOpacity(appSettings.classicGlass)))) {
                        // One mini player: the player started last (beta #45). Pausing keeps it; stopping it leaves
                        // none, so the other never shows from behind. The choice is the app's, not this screen's.
                        val bookState by graph.bookPlayer.state.collectAsStateWithLifecycle()
                        val active by graph.activePlayer.state.collectAsStateWithLifecycle()
                        // A Discover preview takes the mini player's place while it plays.
                        val previewing = rememberLastPreview()
                        MiniSlotBox(app.siansa.playback.miniSlot(app.siansa.playback.miniShown(active, player.hasMedia, bookState.book != null), previewing.now != null)) { kind ->
                            when (kind) {
                                app.siansa.playback.MiniSlot.MUSIC -> Box(Modifier.sheetDragUp(sheet).cutBelow()) { MiniLift(sheet) { MiniPlayer(player, onOpen = { sheet.open() }) } }
                                app.siansa.playback.MiniSlot.BOOK -> Box(Modifier.sheetDragUp(bookSheet).cutBelow()) { MiniLift(bookSheet) { BookMiniPlayer(bookState) { bookSheet.open() } } }
                                app.siansa.playback.MiniSlot.PREVIEW -> previewing.last?.let { p -> PreviewMini(p) { graph.previews.stop() } }
                                app.siansa.playback.MiniSlot.NONE -> Unit
                            }
                        }
                        TabsOrTicks(ticks.on, { m ->
                            // As tall as the tabs, down to the phone's own bar, so the page doesn't move.
                            TickButtons(tickActions.buttons(inQueue = false), m.navigationBarsPadding().height(CLASSIC_TABS_HEIGHT))
                        }) { BottomTabs(appSettings.navTabs, currentTab, appSettings.classicTabName) { tab ->
                            if (tabTapClearsSearch(currentTab, tab.route)) SearchReset.request()
                            if (tab.route == "search") SearchReset.open()
                            if (tabTapScrollsHomeToTop(route, tab.route)) HomeScrollToTop.request()
                            if (tabTapScrollsToTop(route, tab.route)) TabScrollToTop.request(tab.route)
                            if (currentTab == tab.route) nav.backToTabTop(tab.route) else nav.switchTab(tab.route)
                            currentTab = tab.route
                        } }
                    }
                }
            },
        ) { padding ->
          val bottomPadding = padding.calculateBottomPadding()
          androidx.compose.runtime.SideEffect { barPadding = bottomPadding }
          CompositionLocalProvider(LocalBottomBarPadding provides bottomPadding) {
            NavHost(
                navController = nav,
                startDestination = firstPage,
                // The page runs on under the bottom bar; scrolling pages pad their end with
                // LocalBottomBarPadding so nothing is stuck behind it.
                modifier = Modifier.consumeWindowInsets(padding).nestedScroll(foldOnScroll).then(
                    if ((glass > 0f || miniGlass > 0f) && canBlur) Modifier.pageBehindGlass(backdrop, { barPadding.toPx() }, blurPx) else Modifier,
                ),
                // Pages fade through: the old one out quickly, then the new one in (docs/motion.md, Page).
                enterTransition = { Motion.pageIn() },
                exitTransition = { Motion.pageOut() },
                popEnterTransition = { Motion.pageIn() },
                popExitTransition = { Motion.pageOut() },
            ) {
                siansaRoutes(nav)
            }
          }
        }

        // Songs ticked on the page: how many, over its title bar, and what the bar at the bottom opens.
        TickTopBar(ticks, Modifier.align(Alignment.TopCenter))
        tickActions.Sheets(inQueue = false)
        TicksBack(ticks)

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
        // The book player slides up like now playing (issue #542); without a book loaded it closes itself.
        val bookLoaded by graph.bookPlayer.state.collectAsStateWithLifecycle()
        LaunchedEffect(bookLoaded.book) { if (bookLoaded.book == null) bookSheet.close() }
        // Each player is one card that comes from, and goes to, the bottom of the screen (chose
        // this from two video mockups): its top edge follows the finger, its top corners round while it's on its way,
        // and it fades from see-through to solid over the first 60 % of the way, so it fades in over the mini player
        // and the bar as it passes them. The page behind dims. The bar stays where it is; the mini player goes and comes
        // back with its player (MiniLift).
        val cornerMaxPx = with(LocalDensity.current) { SHEET_CORNER.toPx() }
        fun Modifier.playerCard(progress: () -> Float): Modifier = graphicsLayer {
            sheetCard(progress(), cornerMaxPx)
        }
        if (bookSheet.isVisible) {
            SheetBack(bookSheet)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = sheetDimAlpha(bookSheet.progress.value) }.background(Color.Black))
            Box(Modifier.fillMaxSize().playerCard { bookSheet.progress.value }.testTag("bookSheet")) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    BookPlayerScreen(nav, onClose = { bookSheet.close() })
                }
            }
        }
        if (sheet.isVisible) {
            SheetBack(sheet)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = sheetDimAlpha(sheet.progress.value) }.background(Color.Black))
            Box(Modifier.fillMaxSize().playerCard { sheet.progress.value }.testTag("playerSheet")) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    PlayerScreen(nav, onClose = { sheet.close() })
                }
            }
        }
        if (sheet.covers || bookSheet.covers) MessagesOverPlayer(snack)
      }
    }
}

/**
 * The app's messages while a player is open, at the bottom as on every page: over the player, which covers the page's
 * own. Clear of the phone's bar, they lie on the row under the controls for as long as they show, so Play and the seek bar stay in reach.
 */
@Composable
internal fun BoxScope.MessagesOverPlayer(snack: SnackbarHostState) {
    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).testTag("playerMessages"))
}

/**
 * Back closes [sheet]. It goes with the sheet, just before what's in it, and only while the sheet is showing: the last
 * one added gets Back first, and added with the screen instead, the pages' own came after it, so Back changed the page
 * behind the open player. What's open inside the player (its queue, the lyrics) comes after this, and closes first.
 */
@Composable
internal fun SheetBack(sheet: PlayerSheet) = BackHandler(enabled = sheet.isOpen) { sheet.close() }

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

/** The setup's first page ([SourcePickerScreen]). */
internal const val SETUP = "welcome"

/** Opens [route] as the only page: Back leaves the app from it. */
internal fun NavController.startAt(route: String) = navigate(route) { popUpTo(graph.id) { inclusive = true } }

/**
 * Only the setup's pages while [settingUp], and Home at the bottom once it's over, also when that changes while the app
 * is open: the last server cleared, or one set some other way than the setup's Save.
 */
@Composable
internal fun KeepToSetup(nav: NavController, settingUp: Boolean) {
    LaunchedEffect(settingUp) {
        nav.currentBackStackEntryFlow.first()  // the first page is open
        val home = runCatching { nav.getBackStackEntry("home") }.isSuccess
        if (settingUp == home) nav.startAt(if (settingUp) SETUP else "home")
    }
}

/**
 * A first server is set: Home, with the library's first sync over it, or the setup's question about crashes first
 * ([askCrashes]). Nothing of the setup is left to go back to.
 */
internal fun NavController.homeAfterSetup(askCrashes: Boolean) {
    startAt("home")
    navigate(if (askCrashes) SETUP_CRASHES else "sync")
}

/** A first server is set in a smart setup: Home, with Siansa Beats' page of the setup over it. */
internal fun NavController.homeThenSetupBeats() {
    startAt("home")
    navigate(SETUP_BEATS)
}

/** Opens another tab where it was left, keeping each tab's own history. */
fun NavHostController.switchTab(route: String) {
    PortalVisits.opening(route)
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
 * The floating bar's bottom: the [mini] player floating above the rounded [tabs], over a soft fade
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
    /** The colour of the open tab's name. */
    name: app.siansa.data.TabNameColour,
    folded: Boolean,
    /** Where the bar's top is on the screen, for the glass to blur all of the page behind it. */
    onTop: (Float) -> Unit = {},
    onTab: (NavTab) -> Unit,
    /** The page's ticked songs, whose [tickButtons] take the tabs' place. */
    ticks: SongTicks,
    tickButtons: @Composable () -> List<TickButton>,
    slot: app.siansa.playback.MiniSlot,
    mini: @Composable (app.siansa.playback.MiniSlot, Modifier) -> Unit,
) {
    val fold by androidx.compose.animation.core.animateFloatAsState(if (folded) 1f else 0f, Motion.medium(), label = "fold")
    // Over the tabs only while it's folded into their place: coming back from a closed player, it rises from behind them.
    val overTabs by remember { androidx.compose.runtime.derivedStateOf { fold > 0f } }
    val shiftPx = with(LocalDensity.current) { (FLOATING_BAR_HEIGHT + Space.Small).toPx() }
    Column(
        Modifier
            // No fade band behind it: the page runs on behind and below the floating bar and its
            // mini player, which carry their own surfaces.
            .onGloballyPositioned { onTop(it.positionInRoot().y) }
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = Space.Medium, end = Space.Medium, top = Space.Small, bottom = Space.Small)
            .testTag("floatingBar"),
    ) {
        // One player in the mini player's place, swapped with a short slide; its gap goes with it.
        MiniSlotBox(slot, Modifier.zIndex(if (overTabs) 1f else 0f).offset { androidx.compose.ui.unit.IntOffset(0, (shiftPx * fold).roundToInt()) }) { kind ->
            Column {
                mini(kind, Modifier)
                Spacer(Modifier.height(Space.Small))
            }
        }
        TabsOrTicks(ticks.on, { m ->
            TickButtons(tickButtons(), m.floatingBarSurface(glass, backdrop).padding(horizontal = Space.Tight))
        }) { FloatingTabs(
            tabs, current, labels,
            glass = glass,
            backdrop = backdrop,
            name = name,
            onTab = { if (!folded) onTab(it) },
            modifier = Modifier.graphicsLayer { alpha = 1f - fold; translationY = shiftPx * fold * FOLD_SINK },
        ) }
    }
}

/** The tabs, or, while songs are ticked, the buttons for them in the same place; one fades into the other. */
@Composable
private fun TabsOrTicks(ticking: Boolean, buttons: @Composable (Modifier) -> Unit, tabs: @Composable () -> Unit) {
    androidx.compose.animation.Crossfade(ticking, animationSpec = Motion.fast(), label = "tabsOrTicks") { on ->
        if (on) buttons(Modifier) else tabs()
    }
}

/** The classic tabs' height, Material's own for its navigation bar. */
private val CLASSIC_TABS_HEIGHT = 80.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniPlayer(state: PlayerState, onOpen: () -> Unit, floating: FloatingMini? = null) {
    val graph = LocalGraph.current
    val buzz = rememberBuzz()
    val song = state.current ?: return
    // Tinted with the cover's colour, like now playing, and darkened so white text stays readable.
    val tone = rememberCoverColor(song.cover)
    val background = miniBackground(tone)
    val shape = if (floating != null) FloatingShape else RoundedCornerShape(MINI_CARD_CORNER)
    Box(if (floating != null) Modifier else Modifier.padding(horizontal = Space.Small, vertical = Space.Tight)) {
      CompositionLocalProvider(LocalContentColor provides Color.White) {
        // The floating bar's mini player is one line, from slim up to the classic one's height (Settings › Design lab › Navigation ›
        // Mini player size), its buttons without the extra touch margin, and the progress line inside
        // it along its bottom. It can be see-through, over the page blurred like the bar's glass.
        val slim = floating != null
        val dims = miniSize(floating?.size ?: 1f)
        val tint = background.copy(alpha = miniGlassAlpha(floating?.glass ?: 0f))
        // A state, so the blurred page behind it is drawn again from its new place as it moves ([MiniLift]).
        var at by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        Box(
            Modifier
                .onGloballyPositioned { at = it.positionInRoot() }
                .clip(shape)
                .drawBehind {
                    if ((floating?.glass ?: 0f) > 0f) floating?.backdrop?.drawBehindAt(this, at.x, at.y)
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
                        // The floating bar's swipes can be switched off (Settings › Design lab › Navigation).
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
                                    if (swipe != MiniSwipe.NONE) buzz.confirm()
                                    when (swipe) {
                                        MiniSwipe.NEXT -> { drag.animateTo(-barWidth.toFloat(), Motion.exit()); graph.player.next() }
                                        MiniSwipe.PREVIOUS -> { drag.animateTo(barWidth.toFloat(), Motion.exit()); graph.player.previousTrack() }
                                        // The same song from its start: the bar comes back, as the song doesn't change.
                                        MiniSwipe.RESTART -> { graph.player.previousTrack(); drag.animateTo(0f, Motion.drag()) }
                                        MiniSwipe.NONE -> drag.animateTo(0f, Motion.drag())
                                    }
                                }
                            },
                            onDragCancel = { scope.launch { drag.animateTo(0f, Motion.drag()) } },
                        ) { change, dx ->
                            change.consume()
                            scope.launch { drag.snapTo(drag.value + dx) }
                        }
                    }
                    .then(
                        if (floating != null) {
                            Modifier.holdClickable(onClick = onOpen, onLongClickLabel = "Up next", onLongClick = {
                                floating.onHold()
                            })
                        } else Modifier.clickable(onClick = onOpen),
                    )
                    .then(
                        // The cover sits further in from the pill's round end, with room around it.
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
                            song.cover, 150, it, RoundedCornerShape(MINI_COVER_CORNER),
                        )
                    },
                )
                // The buttons and their order are set in Settings › Design lab › Navigation › Mini player (issue #346).
                val settings by graph.settings.state.collectAsStateWithLifecycle()
                settings.miniButtons.forEach { button ->
                    MiniPlayerButton(button, state, song, onOpen, size = if (slim) dims.button else MINI_BUTTON, onStop = {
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
 * as they go and never over the cover; the cover changes when the song does (the whole line slid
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
                Text(title, style = if (slim) TextStyles.Detail else TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    artist,
                    style = TextStyles.Small,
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
                .holdClickable(onClick = { graph.player.togglePlay() }, onLongClick = onStop),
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
            // A Flow mix is saved whole, under its own name; any other music adds the song.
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
                    tint = if (liked) HeartRed else iconColour(),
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
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(horizontal = edge).height(2.dp).clip(Corner.Round).background(Color.White.copy(alpha = 0.2f))) {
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
 * Keeps the page as it's drawn for the floating bar's glass: the whole page into [Backdrop.page],
 * and the strip at its bottom the bar floats over ([stripPx] tall) into [Backdrop.glass], blurred by [blurPx] on the
 * graphics chip. The page itself is drawn as always.
 */
private fun Modifier.pageBehindGlass(backdrop: Backdrop, stripPx: androidx.compose.ui.unit.Density.() -> Float, blurPx: Float): Modifier =
    onGloballyPositioned { val p = it.positionInRoot(); backdrop.pageX = p.x; backdrop.pageY = p.y }
        .drawWithContent {
            backdrop.page.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.page)
            // The strip runs from just above the bar's top (where it was measured; the blur's reach above it, so its
            // top edge is blurred too) to the page's bottom: every page, whatever its bar or mini player's size, has
            // the whole bar over blurred page (the glass wasn't the same on every page).
            val measured = if (backdrop.barTop.isNaN()) Float.NaN else size.height - (backdrop.barTop - backdrop.pageY) + blurPx * 2f
            val strip = (if (measured.isNaN()) stripPx() else maxOf(measured, stripPx())).coerceIn(1f, size.height)
            val top = size.height - strip
            backdrop.stripTop = top
            backdrop.glass.renderEffect = androidx.compose.ui.graphics.BlurEffect(blurPx, blurPx, androidx.compose.ui.graphics.TileMode.Clamp)
            // Drawn straight from the page's content, not through its layer, so pages with their own blurs (Home's
            // frosted cards) are blurred behind the bar as well.
            backdrop.glass.record(size = androidx.compose.ui.unit.IntSize(size.width.toInt(), strip.toInt())) {
                translate(0f, -top) { this@drawWithContent.drawContent() }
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

/** The classic mini player's corners. */
private val MINI_CARD_CORNER: androidx.compose.ui.unit.Dp @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = Corner.Piece
/** How far the tabs sink as they fade, as a share of the mini player's slide. */
private const val FOLD_SINK = 0.4f

/** What a swipe on the mini player does (issue #310). */
enum class MiniSwipe { NEXT, PREVIOUS, RESTART, NONE }

/**
 * A swipe of [moved] px on a bar [width] px wide: past a quarter left is the next song, right the one before. With no
 * song after this one ([hasNext]), a swipe left springs back, as Now playing's cover does: rolled the
 * dice (one song), swiped, and the music stopped with the bar left empty. With none before ([hasPrevious]), a swipe
 * right starts this song again and springs back.
 */
fun miniSwipe(moved: Float, width: Int, hasNext: Boolean = true, hasPrevious: Boolean = true): MiniSwipe = when {
    moved < -width * 0.25f -> if (hasNext) MiniSwipe.NEXT else MiniSwipe.NONE
    moved > width * 0.25f -> if (hasPrevious) MiniSwipe.PREVIOUS else MiniSwipe.RESTART
    else -> MiniSwipe.NONE
}
