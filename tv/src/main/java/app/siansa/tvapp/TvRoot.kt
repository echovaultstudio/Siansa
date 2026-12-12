package app.siansa.tvapp

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.siansa.log.AppLog
import app.siansa.ui.LocalGraph
import app.siansa.ui.LocalNav
import app.siansa.ui.LocalSnack
import app.siansa.ui.Space
import app.siansa.ui.siansaRoutes
import kotlinx.coroutines.flow.MutableStateFlow

/** The TV app's own pages (issue #860), by route. Album, artist, playlist and mix use the phone's routes, so a phone page
 * that opens one (a mix from Auto Generated Mixes, an album from a radio) opens the TV's. */
object TvRoutes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val NOW_PLAYING = "tv/now-playing"
    const val PASSTHROUGH = app.siansa.ui.TV_PASSTHROUGH
    const val BEATS_PAIR = app.siansa.ui.TV_BEATS_PAIR
    const val SOURCES = "tv/sources"
    const val ALBUM = "album/{id}"
    const val ARTIST = "artist/{id}"
    const val PLAYLIST = "playlist/{id}"
    const val MIX = "mix/{id}"
    const val SIMILAR_SONGS = "similar/songs/{id}"
    const val LIKED = "liked"
    const val LOG = "settings/logs"
    const val ARRANGE = "tv/arrange-home"
    const val BOOK_PLAYER = "tv/book-player"

    /** The phone's pages the TV puts its own in place of. */
    val own = setOf(HOME, LIBRARY, SEARCH, SETTINGS, ALBUM, ARTIST, PLAYLIST, MIX, SIMILAR_SONGS, LIKED, LOG, ARRANGE, BOOK_PLAYER)

    /**
     * The phone's pages the TV leaves out (issue #1670; the owner, 10 Dec: "We only leave the mixes made by beats. No
     * custom mixes daily mixes on tv or flow"): Flow, and Today's mix and vibes with each vibe's page. And Discover with
     * Settings › Discovery (issue #1684: Search is only search), as [app.siansa.ui.OnTv] has them.
     */
    val leftOut = setOf("dscvr", "vibes", "vibe/{id}") + app.siansa.ui.OnTv.leftOutPages

    fun album(id: String) = "album/${Uri.encode(id)}"
    fun artist(id: String) = "artist/${Uri.encode(id)}"
    fun playlist(id: String) = "playlist/${Uri.encode(id)}"
    fun mix(id: String) = "mix/${Uri.encode(id)}"
    fun similarSongs(songId: String) = "similar/songs/${Uri.encode(songId)}"
}

/** The tabs along the top, in order. */
private val TABS = listOf(
    TvRoutes.HOME to "Home", TvRoutes.LIBRARY to "Library", TvRoutes.SEARCH to "Search",
    TvRoutes.SETTINGS to "Settings",
)

/**
 * The TV app's frame: sign-in until a server is set, then the tabs along the top and the page under them. Every page of
 * the phone app is there too (its settings pages, sync, Report a problem…), opened from the TV's own pages. Back goes
 * back a page, then to Home, then leaves the app.
 */
@Composable
fun TvRoot(searches: MutableStateFlow<String?>) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    // Siansa Beats' number full screen, first thing, while the phone's setup adds the TV there (issue #1710): over the
    // sign-in screen or whichever page opens after it.
    TvBeatsNumber()
    if (!settings.navidromeReady || signingIn) {
        TvSignIn()
        return
    }
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    val player by graph.player.state.collectAsStateWithLifecycle()
    val search by searches.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    var tab by rememberSaveable { mutableStateOf(TvRoutes.HOME) }

    // Messages from the player (a song that can't play, say), as on the phone.
    LaunchedEffect(Unit) { graph.player.notices.collect { snack.showSnackbar(it) } }
    LaunchedEffect(route) {
        if (route != null) {
            AppLog.i("Nav", "tv: $route")
            AppLog.screen = "tv:$route"
            app.siansa.log.SpeedLog.screen("tv:$route")
            if (TABS.any { it.first == route }) tab = route
        }
    }
    // Starting something to play (a song, an album, a radio, here or on a phone page) opens Now playing, unless that's
    // switched off under Settings: on a TV the player is what's watched.
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(nav) {
        graph.player.newQueues.collect {
            if (TvPrefs.opensPlayer(context) && nav.currentDestination?.route != TvRoutes.NOW_PLAYING) {
                nav.navigate(TvRoutes.NOW_PLAYING) { launchSingleTop = true }
            }
        }
    }
    // A book or an episode starting opens the book player, as a song opens Now playing (issue #895).
    // Only for a book that starts, not each time one carries on after a pause.
    val book by graph.bookPlayer.state.collectAsStateWithLifecycle()
    var bookOpened by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(book.book?.id, book.playing) {
        val id = book.book?.id
        if (id != null && book.playing && id != bookOpened) {
            bookOpened = id
            if (TvPrefs.opensPlayer(context) && nav.currentDestination?.route != TvRoutes.BOOK_PLAYER) nav.navigate(TvRoutes.BOOK_PLAYER) { launchSingleTop = true }
        }
    }
    // A search from Google TV opens the Search page with it.
    LaunchedEffect(search) { if (search != null) nav.switchTab(TvRoutes.SEARCH) }

    // A link on a phone page (What's new, a service's sign-up) usually has no browser to open in on a TV: say where to go.
    val system = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val links = remember(system) {
        object : UriHandler {
            override fun openUri(uri: String) {
                runCatching { system.openUri(uri) }.onFailure {
                    AppLog.w("Tv", "No browser for $uri: ${it.message}")
                    scope.launch { snack.showSnackbar("Open this on your phone or computer: $uri") }
                }
            }
        }
    }

    // The cover size picked in Settings › Look (issue #1687), for every page's rows and grids.
    val coverSize by remember { TvPrefs.coverSize(context) }.collectAsStateWithLifecycle()
    CompositionLocalProvider(LocalNav provides nav, LocalSnack provides snack, LocalUriHandler provides links, LocalCoverSize provides coverSize) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (route != TvRoutes.NOW_PLAYING && route != TvRoutes.BOOK_PLAYER) {
                    TopBar(
                        current = tab,
                        playing = player.hasMedia || book.book != null,
                        moving = player.isPlaying || book.playing,
                        onTab = { nav.switchTab(it) },
                        // The book player while a book plays, or one is loaded and no music is (issue #895).
                        onNowPlaying = { nav.navigate(if (opensBookPlayer(book.book != null, book.playing, player.isPlaying)) TvRoutes.BOOK_PLAYER else TvRoutes.NOW_PLAYING) { launchSingleTop = true } },
                    )
                }
                NavHost(
                    navController = nav,
                    startDestination = TvRoutes.HOME,
                    modifier = Modifier.fillMaxSize(),
                    // Pages switch at once (issue #947): a fade drew both pages together for a while, which a TV
                    // feels as lag.
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None },
                ) {
                    composable(TvRoutes.HOME) { TvPage { TvHome() } }
                    composable(TvRoutes.LIBRARY) { TvPage { TvLibrary() } }
                    composable(TvRoutes.SEARCH) { TvPage { TvSearch(search, onDone = { searches.value = null }) } }
                    composable(TvRoutes.SETTINGS) { TvPage { TvSettingsHub() } }
                    composable(TvRoutes.PASSTHROUGH) { TvPage { TvPassthrough() } }
                    composable(TvRoutes.BEATS_PAIR) { TvPage { TvBeatsPair() } }
                    composable(TvRoutes.SOURCES) { TvPage { TvSources() } }
                    composable(TvRoutes.NOW_PLAYING) { TvPage { TvNowPlaying() } }
                    composable(TvRoutes.ALBUM) { TvPage { TvAlbum(it.arguments?.getString("id").orEmpty()) } }
                    composable(TvRoutes.ARTIST) { TvPage { TvArtist(it.arguments?.getString("id").orEmpty()) } }
                    composable(TvRoutes.PLAYLIST) { TvPage { TvPlaylist(it.arguments?.getString("id").orEmpty()) } }
                    composable(TvRoutes.MIX) { TvPage { TvMix(it.arguments?.getString("id").orEmpty()) } }
                    composable(TvRoutes.LIKED) { TvPage { TvLiked() } }
                    composable(TvRoutes.LOG) { TvPage { TvLog() } }
                    composable(TvRoutes.ARRANGE) { TvPage { TvArrangeHome() } }
                    composable(TvRoutes.BOOK_PLAYER) { TvPage { TvBookPlayer() } }
                    composable(TvRoutes.SIMILAR_SONGS) { TvPage { TvSimilarSongs(it.arguments?.getString("id").orEmpty()) } }
                    // The rest of the app's pages, the phone's own, for what the TV doesn't redo (settings, sync…).
                    siansaRoutes(nav, except = TvRoutes.own + TvRoutes.leftOut)
                }
            }
            SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(Space.Large))
            // "Start song radio" from a song's actions, here or on a phone page, asks Steady or DJ.
            app.siansa.ui.RadioChooserHost()
            // A DJ mix with Untouched playback on asks to pause it for the mix, as on the phone (issue #1705: without
            // this the TV's DJ start waited for a question never shown, so no DJ mix began and Untouched stayed on).
            app.siansa.ui.DjNeedsBlendsHost()
        }
    }
}

/** The TV app's own settings, kept on the TV (not in the phone's settings the two share). */
object TvPrefs {
    private const val FILE = "tv"
    private const val OPENS_PLAYER = "opens_player"
    private const val COVER_SIZE = "cover_size"
    private var coverSizeNow: kotlinx.coroutines.flow.MutableStateFlow<CoverSize>? = null

    private fun prefs(context: android.content.Context) = context.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE)

    /** Whether starting something to play opens Now playing. On until switched off. */
    fun opensPlayer(context: android.content.Context): Boolean = prefs(context).getBoolean(OPENS_PLAYER, true)

    fun setOpensPlayer(context: android.content.Context, on: Boolean) = prefs(context).edit().putBoolean(OPENS_PLAYER, on).apply()

    /** How big covers are in rows and grids (issue #1687): Medium until another is picked, on this TV for every user. */
    fun coverSize(context: android.content.Context): kotlinx.coroutines.flow.StateFlow<CoverSize> = coverSizeFlow(context)

    fun setCoverSize(context: android.content.Context, size: CoverSize) {
        prefs(context).edit().putString(COVER_SIZE, size.name).apply()
        coverSizeFlow(context).value = size
    }

    private fun coverSizeFlow(context: android.content.Context) = coverSizeNow
        ?: kotlinx.coroutines.flow.MutableStateFlow(CoverSize.of(prefs(context).getString(COVER_SIZE, null))).also { coverSizeNow = it }
}

/**
 * Opens a tab's own page from wherever the remote is: Library from an album opened in it goes back to the Library, not
 * to the album. Back from a tab goes Home.
 */
fun NavController.switchTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id)
    launchSingleTop = true
}

@Composable
private fun TopBar(current: String, playing: Boolean, onTab: (String) -> Unit, onNowPlaying: () -> Unit, moving: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = TV_EDGE, vertical = Space.Page),
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Siansa's name as in its logo: the S in the accent, the rest white.
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) { append("S") }
                append("iansa")
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(end = Space.Section),
        )
        for ((tab, label) in TABS) {
            val selected = tab == current
            val shape = RoundedCornerShape(percent = 50)
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                    .tvFocus(shape, onClick = { onTab(tab) })
                    .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background, shape)
                    .padding(horizontal = Space.Page, vertical = Space.Small),
            )
        }
        if (playing) {
            Box(Modifier.weight(1f))
            Row(
                Modifier
                    .tvFocus(RoundedCornerShape(percent = 50), onClick = onNowPlaying)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(percent = 50))
                    .padding(horizontal = Space.Page, vertical = Space.Small),
                horizontalArrangement = Arrangement.spacedBy(Space.Small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NowPlayingWave(moving, MaterialTheme.colorScheme.primary)
                Text("Now playing", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/**
 * The Now playing chip's wave (issue #974): five bars that rise and fall lightly while the music plays, still while
 * it's paused. Only drawn again as they move, never composed again, so it costs the TV next to nothing.
 */
@Composable
internal fun NowPlayingWave(moving: Boolean, color: androidx.compose.ui.graphics.Color) {
    val phase = if (moving) {
        val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "wave")
        transition.animateFloat(
            0f, (2 * Math.PI).toFloat(),
            androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(WAVE_MS, easing = androidx.compose.animation.core.LinearEasing)),
            label = "wavePhase",
        )
    } else null
    androidx.compose.foundation.Canvas(Modifier.size(WAVE_SIZE).testTag(if (moving) "nowPlayingWaveMoving" else "nowPlayingWave")) {
        val bars = WAVE_BARS.size
        val gap = size.width / (bars * 2 - 1)
        val t = phase?.value ?: 0f
        WAVE_BARS.forEachIndexed { i, rest ->
            // Each bar its own step behind the last, a gentle swing around its height at rest.
            val swing = if (phase != null) WAVE_SWING * kotlin.math.sin(t + i * WAVE_STEP) else 0f
            val h = size.height * (rest + swing).coerceIn(0.2f, 1f)
            drawRoundRect(
                color,
                topLeft = androidx.compose.ui.geometry.Offset(i * gap * 2, (size.height - h) / 2),
                size = androidx.compose.ui.geometry.Size(gap, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(gap / 2, gap / 2),
            )
        }
    }
}

/** The wave's bars at rest, as Material's GraphicEq. */
private val WAVE_BARS = listOf(0.45f, 0.8f, 1f, 0.7f, 0.4f)
private const val WAVE_SWING = 0.18f
private const val WAVE_STEP = 1.1f
private const val WAVE_MS = 1_600
private val WAVE_SIZE = 24.dp

/** Whether the Now playing chip opens the book player: a book playing, or one loaded while no music plays. */
internal fun opensBookPlayer(bookLoaded: Boolean, bookPlaying: Boolean, musicPlaying: Boolean): Boolean =
    bookLoaded && (bookPlaying || !musicPlaying)
