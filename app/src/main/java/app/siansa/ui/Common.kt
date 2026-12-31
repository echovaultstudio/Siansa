package app.siansa.ui

import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import app.siansa.data.cover
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.ui.draw.alpha
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.data.Song
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("AppGraph not provided") }
val LocalNav = staticCompositionLocalOf<NavController> { error("NavController not provided") }
/**
 * Back to the page before this one, for a page's own arrow, Done or Save. The first page is never taken away: a second
 * quick tap, on a page already leaving, would otherwise leave an empty screen.
 */
internal fun NavController.back() {
    if (previousBackStackEntry != null) popBackStack()
}

/** Opens [url] in the browser; a phone without one stays where it is. */
internal fun openInBrowser(context: android.content.Context, url: String) {
    val open = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(open)
    } catch (e: android.content.ActivityNotFoundException) {
        AppLog.w("Links", "No app to open $url: ${e.message}")
    }
}

val LocalSnack = staticCompositionLocalOf<SnackbarHostState> { error("Snackbar not provided") }

/**
 * Player position, polled twice a second while [polling]. Read once at the start whatever [polling] is, and again
 * when [polling] turns on (that read lands a frame later: a part that must be right in its first frame, as the
 * lyrics opening, reads the player's position itself then).
 */
@Composable
fun rememberPosition(polling: Boolean = true): State<Long> {
    val graph = LocalGraph.current
    return produceState(graph.player.positionMs(), polling) {
        value = graph.player.positionMs()
        while (polling) {
            delay(500)
            value = graph.player.positionMs()
        }
    }
}

/**
 * Starts playback of a list that takes a moment to build (a radio), with a short note while it loads
 * and a readable message if it fails. [PlayLauncher.progressive] starts at once with a quick list
 * and adds the rest to the queue when it arrives.
 */
class PlayLauncher(
    private val graph: AppGraph,
    private val snack: SnackbarHostState,
    private val scope: CoroutineScope,
) {
    // Songs added after the start keep coming even if you leave the screen, so this part runs app-wide.
    private val appScope: CoroutineScope get() = graph.scope
    fun notify(message: String) {
        scope.launch { snack.showSnackbar(message) }
    }

    operator fun invoke(label: String, build: suspend () -> List<Song>) {
        scope.launch {
            val note = launch { snack.showSnackbar("Starting $label…") }
            try {
                val songs = build()
                note.cancel()
                graph.player.play(songs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                note.cancel()
                AppLog.w("Radio", "$label failed: ${e.message}")
                snack.showSnackbar(e.message ?: "Couldn't start $label")
            }
        }
    }

    fun progressive(label: String, first: suspend () -> List<Song>, more: suspend (List<Song>) -> List<Song>) =
        progressivePicks(label, first) { app.siansa.mix.RadioSongs(more(it)) }

    /** As [progressive], with the songs AudioMuse picked among the later ones marked in the queue. */
    fun progressivePicks(label: String, first: suspend () -> List<Song>, more: suspend (List<Song>) -> app.siansa.mix.RadioSongs) {
        scope.launch {
            val started = System.currentTimeMillis()
            val firstSongs = try {
                first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snack.showSnackbar(e.message ?: "Couldn't start $label")
                return@launch
            }
            if (firstSongs.isNotEmpty()) graph.player.play(firstSongs)
            // The list this radio started; if another starts or playback is stopped meanwhile, its later songs are dropped.
            val generation = graph.player.queueGeneration
            AppLog.i("Radio", "$label started with ${firstSongs.size} songs in ${System.currentTimeMillis() - started}ms")
            appScope.launch {
                val batch = runCatching { more(firstSongs) }
                    .onFailure { AppLog.w("Radio", "$label: more songs failed: ${it.message}") }
                    .getOrDefault(app.siansa.mix.RadioSongs(emptyList()))
                val rest = batch.songs
                AppLog.i("Radio", "$label added ${rest.size} more after ${System.currentTimeMillis() - started}ms")
                withContext(Dispatchers.Main) {
                    when (radioMore(firstSongs.isEmpty(), rest.isEmpty(), generation, graph.player.queueGeneration)) {
                        RadioMore.PLAY -> graph.player.play(rest, picked = batch.picked)
                        RadioMore.ADD -> graph.player.addAll(rest, batch.picked)
                        RadioMore.DROP -> AppLog.i("Radio", "$label: ${rest.size} more songs dropped, something else plays now (or playback was stopped)")
                        RadioMore.NOTHING -> Unit
                    }
                }
            }
        }
    }
}

@Composable
fun rememberPlayLauncher(): PlayLauncher {
    val graph = LocalGraph.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    return remember(graph, snack, scope) { PlayLauncher(graph, snack, scope) }
}

/**
 * A screen with a top bar, optional back arrow and actions. Every page runs on behind and below the bottom bar, its
 * scrolling content ending with [endBehindBars] or [bottomBarPadding] itself (Search stopped in a black
 * box above the floating bar; 10 Dec, issue #1674: Settings did too). ScreensEndBehindBarsTest checks each page does.
 *
 * As the page scrolls the title bar tucks away and what scrolls fades out under it ([HeaderTuck]): each page's scroll says so with
 * [pageScroll] or [underHeader] (HeaderTuckPolicyTest). With [titleStays] the bar stays, on a page whose Save is in it.
 */
@Composable
fun Screen(
    title: String,
    nav: NavController?,
    actions: @Composable () -> Unit = {},
    titleStays: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    val header = rememberHeaderTuck(tucks = !titleStays)
    // The page's own colour, the wash at its top (the Design lab's Page tops), then the bar and the page on those.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    PageTopWash()
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                modifier = Modifier.tucksAway(header),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                title = { Text(beatsNamed(title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (nav != null) {
                        BackButton(onClick = { nav.back() })
                    }
                },
                actions = { actions() },
            )
        },
    ) { padding ->
        // Every page runs on to the screen's edge behind the mini player and the tabs (issue #1674): its scroll ends
        // with the bars' height ([endBehindBars], [bottomBarPadding]) so its last row scrolls clear of them. It ended
        // above them before, in a straight line with the screen's colour below it.
        CompositionLocalProvider(LocalHeaderTuck provides header) { Box(Modifier.risesWith(header)) { content(padding) } }
    }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, top: Dp = LocalSectionGap.current) {
    // A section of Home set to show no title (issue #961) keeps only the gap above it.
    if (!LocalSectionTitleShown.current) {
        Spacer(modifier.height(top + headingAir()))
        return
    }
    Text(
        text,
        style = TextStyles.Title,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = Space.Page, end = Space.Page, top = top, bottom = Space.Medium).testTag("sectionTitle"),
    )
}

/**
 * Whether a section's title shows (issue #961): Home sets it per section from Arrange Home; everywhere else it's shown.
 * Without it, a section keeps the gap above where its title was.
 */
val LocalSectionTitleShown = androidx.compose.runtime.compositionLocalOf { true }

/** In place of a hidden title: the gap that was above it, to where its letters were ([bareGap]). */
@Composable
fun HiddenTitleGap() {
    Spacer(Modifier.height(bareGap()))
}

/**
 * The air above a section title's letters, inside its own line: measured from the title's type, so it grows with the
 * font size. A title's gap ([LocalSectionGap]) is to its line, and the eye measures to its letters.
 */
@Composable
fun headingAir(): Dp {
    val style = TextStyles.Title.copy(fontWeight = FontWeight.Bold)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    return remember(style, density) {
        val line = measurer.measure("H", style)
        val paint = android.graphics.Paint().apply {
            textSize = with(density) { style.fontSize.toPx() }
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val letter = android.graphics.Rect().also { paint.getTextBounds("H", 0, 1, it) }
        with(density) { (line.firstBaseline + letter.top).coerceAtLeast(0f).toDp() }
    }
}

/**
 * The gap above a row with no title over it (a card like Your listening, a row with its title hidden): Home's gap and
 * the air a title has above its letters, so it looks the same as the gap above a title.
 */
@Composable
fun bareGap(): Dp = LocalSectionGap.current + headingAir()

/** The space above a section's heading: between one section's last row and the next heading. */
val SECTION_GAP = Space.Section

/**
 * The gap above a section's title. Home sets it from Arrange Home's spacing slider (#554); the Portal's
 * Your Sound has the same ([AsHomeIs]); everywhere else it's [SECTION_GAP].
 */
val LocalSectionGap = compositionLocalOf { SECTION_GAP }

/** Home's section gap for a step of the slider (0 tight … 4 airy): the spacing scale's steps, [Space.Page] by default. */
fun homeGap(step: Int): Dp = when (step.coerceIn(0, app.siansa.data.AppSettings.HOME_GAP_MAX)) {
    0 -> Space.Small
    1 -> Space.Medium
    2 -> Space.Page
    3 -> Space.Section
    else -> Space.Large
}

/**
 * The space an [AlbumTile] keeps around itself: a small gap in grids, where it makes the gutters, and none in Home's
 * rows (#560), so an album's cover lines up with the page's edge and the row's gaps as a genre or radio tile does.
 */
val LocalTileInset = compositionLocalOf { Space.Small }

/**
 * Whether the music player's queue is [songs] (#562): the same songs, in any order (shuffled counts), leaving out the
 * ones keep playing or a radio added by itself ([auto]). How a card on Home knows its mix is the one playing.
 */
internal fun queueIsList(queue: List<app.siansa.data.Song>, auto: Set<Int>, songs: List<app.siansa.data.Song>): Boolean {
    if (songs.isEmpty() || queue.isEmpty()) return false
    val own = queue.filterIndexed { i, _ -> i !in auto }
    if (own.size != songs.size) return false
    val ids = own.mapTo(HashSet()) { it.id }
    return songs.all { it.id in ids }
}

/** What the slider's step is called. */
fun homeGapLabel(step: Int): String = HOME_GAP_LABELS[step.coerceIn(0, app.siansa.data.AppSettings.HOME_GAP_MAX)]

/** The spacing steps' names, tight to airy. */
val HOME_GAP_LABELS = listOf("Tight", "Compact", "Normal", "Roomy", "Airy")

/**
 * Shown instead of an AI tool (mixes, mood playlists, sound search) while AudioMuse can't be used: a sad
 * face, "AI backend is currently not available :(" and why ("You're offline."). Null [problem] shows nothing.
 */
@Composable
fun AiUnavailable(problem: String?, modifier: Modifier = Modifier, onDark: Boolean = false) {
    if (problem == null) return
    val text = if (onDark) Color.White else MaterialTheme.colorScheme.onSurface
    val subtle = if (onDark) Color.White.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth().padding(vertical = Space.Small), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.SentimentDissatisfied, null, tint = subtle, modifier = Modifier.size(IconSize.Big))
        Spacer(Modifier.width(Space.Medium))
        Column {
            Text("AI backend is currently not available :(", style = TextStyles.Body, fontWeight = FontWeight.SemiBold, color = text)
            Text(problem, style = TextStyles.Small, color = subtle)
        }
    }
}

/** Why the AI tools can't be used right now, or null when they can; follows the connection as it changes. */
@Composable
fun rememberAiProblem(): String? {
    val graph = LocalGraph.current
    val connection by graph.connection.state.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    return connection.aiProblem(settings)
}

/** What a radio does with the songs that arrive after it started (beta report 95a30366). */
internal enum class RadioMore { PLAY, ADD, DROP, NOTHING }

/**
 * A radio's later songs: played when it had none to start with, added when its list is still the one playing,
 * and dropped when another list started or playback was stopped meanwhile ([startedAt] vs [now] generations).
 */
internal fun radioMore(startedEmpty: Boolean, restEmpty: Boolean, startedAt: Long, now: Long): RadioMore = when {
    restEmpty -> RadioMore.NOTHING
    startedAt != now -> RadioMore.DROP
    startedEmpty -> RadioMore.PLAY
    else -> RadioMore.ADD
}

/**
 * How a list is sorted, as one control everywhere (playlists had chips, Your Library the arrows):
 * the up-and-down arrows with the order's name, opening a "Sort by" menu with the chosen one ticked.
 */
@Composable
internal fun <T> SortPicker(label: String, options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.clip(RoundedCornerShape(Corner.Piece)).clickable(onClickLabel = "Sort by") { open = true }.padding(Space.Small).testTag("sortPicker"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SwapVert, null, Modifier.size(IconSize.Normal).testTag("sortArrows"))
            Spacer(Modifier.width(Space.Small))
            Text(label, style = TextStyles.Detail.medium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                "Sort by",
                style = TextStyles.Detail.medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Small),
            )
            options.forEach { (option, name) ->
                DropdownMenuItem(
                    text = { Text(name, color = if (option == selected) Accent else MaterialTheme.colorScheme.onSurface) },
                    trailingIcon = { if (option == selected) Icon(Icons.Rounded.Check, null, tint = Accent) },
                    onClick = { open = false; onPick(option) },
                    modifier = Modifier.testTag("sort-$option"),
                )
            }
        }
    }
}

/**
 * The round Play button in the accent colour, a pause sign while [playing]: the one way it's built (Home's hero and
 * carousel, a book's cover and the sonic fingerprint each wrote their own). [size] is the button's, [icon] the sign's.
 */
@Composable
fun RoundPlayButton(
    playing: Boolean,
    description: String,
    size: androidx.compose.ui.unit.Dp,
    icon: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    androidx.compose.material3.FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(size),
        colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = Accent, contentColor = OnAccent),
    ) {
        androidx.compose.material3.Icon(
            if (playing) androidx.compose.material.icons.Icons.Rounded.Pause else androidx.compose.material.icons.Icons.Rounded.PlayArrow,
            description,
            Modifier.size(icon),
        )
    }
}

/**
 * The back arrow, the same on every page: the size of a bar's icon, in the Icon colour (the app's [Icon]; [tint] only
 * for an arrow on a picture, glass or a colour of the page's own). No page draws its own (`PageButtonsPolicyTest`).
 */
@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    IconButton(onClick = onClick, modifier = modifier) {
        if (tint.isSpecified) Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = tint) else Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
    }
}

/**
 * The three dots that open a row's or a page's menu, the same everywhere: [says] is what it's read out as ("More",
 * "Song options"), in the Icon colour. [tint] only on a picture or a colour of the page's own. No page draws its own
 * (`PageButtonsPolicyTest`).
 */
@Composable
fun MoreButton(says: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = Color.Unspecified) {
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        if (tint.isSpecified) Icon(Icons.Rounded.MoreVert, says, tint = tint) else Icon(Icons.Rounded.MoreVert, says)
    }
}
