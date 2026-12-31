package app.siansa.ui

import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.sp
import app.siansa.data.picture
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.log.AppLog
import app.siansa.mix.RankedTrack
import app.siansa.mix.TIME_MACHINE_FIRST_YEAR
import app.siansa.mix.TimeMachine
import app.siansa.mix.memoryName
import app.siansa.mix.monthsAvailable
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** The even gap between the time machine's year, months and buttons. */
internal val TIME_MACHINE_GAP: Dp = Space.Medium

/**
 * The time machine (issue #186), under Your listening: pick a year and a month (or the whole year) and see
 * the songs you played most then, from Siansa Beats and Koito. Songs play, have the ⋮ menu and swipe to the queue
 * like everywhere else. Ones not in your library are greyed out, and a switch hides them (issue #234).
 * "Create memory" makes the library ones a playlist with a picture.
 */
@Composable
fun TimeMachineScreen(nav: NavController, year: Int? = null, month: Int? = null, top: Dp? = null) {
    SiansaDarkTheme { TimeMachinePage(nav, year, month, top) }
}

/**
 * [top]: as the Portal's Time Machine it begins under the Portal's title, that high, which is its own and stays there: the
 * picture stays behind it, and the page scrolls over it.
 */
@Composable
private fun TimeMachinePage(nav: NavController, startYear: Int? = null, startMonth: Int? = null, top: Dp? = null) {
    val graph = LocalGraph.current
    val today = remember { LocalDate.now() }
    // This month by default, or where it was asked to open (Home's Time Machine card, issue #1341): a month, or month 0 for the whole year.
    val start = remember { timeMachineStart(startYear, startMonth, today) }
    var year by rememberSaveable { mutableIntStateOf(start.first) }
    var month by rememberSaveable { mutableStateOf(start.second) }
    // A new year or month shows the spinner straight away, not the last list (issue #189). Then what's already
    // there shows, and each service's plays are added as they arrive (issue #319).
    val result by produceState<Load<TimeMachine>>(Load.Loading, year, month) {
        value = Load.Loading
        try {
            graph.insights.timeMachineUpdates(year, month).collect { value = Load.Ok(it) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (value !is Load.Ok) value = Load.Err(e.message ?: "Couldn't look back in time")
        }
    }
    var creating by rememberSaveable { mutableStateOf(false) }
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val showMissing = settings.timeMachineMissing

    // The month or year's report, as on Your month (#578): the big numbers, top artists, top albums, the listening
    // clock and how the taste moved, with the time machine's songs in the middle. It can't hold the songs back:
    // when it fails (Koito out of reach) the songs show on their own.
    // A finished month or year shows at once from the phone; the current one shows what the phone kept, then the
    // fresh report when it arrives (#592).
    val report by produceState<Load<app.siansa.mix.ListeningReport?>>(Load.Loading, year, month) {
        value = Load.Loading
        try {
            graph.insights.reportUpdates(app.siansa.mix.timeMachineReportWindow(year, month, today), "time-machine")
                .collect { value = Load.Ok(it) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("TimeMachine", "Report not made: ${e.message}")
            if (value !is Load.Ok) value = Load.Ok(null)
        }
    }
    // Going to another month keeps the last one on the page, dimmed, until the new one is there: no spinner in
    // between and nothing jumping. The spinner only shows the first time.
    val shownResult = rememberSettled(result)
    val shownReport = rememberSettled(report)
    val waiting = (result is Load.Loading && shownResult !is Load.Loading) || (report is Load.Loading && shownReport !is Load.Loading)
    // Also once the new month is there: the last one's songs can be ticked until then.
    EndTicksOnChange(year, month, waiting)
    val bodyAlpha by animateFloatAsState(if (waiting) WAITING_ALPHA else 1f, Motion.fast(), label = "time-machine-body")
    val songs: @Composable () -> Unit = {
        LoadBox(shownResult) { tm ->
            Column {
                TimeMachineSongs(tm, showMissing, onShowMissing = graph.settings::setTimeMachineMissing, onCreate = { creating = true })
                TimeMachineSongRows(tm, showMissing)
            }
        }
    }

    // The top artist of the month or year, behind the header. Nothing waits for it: the page shows at once, and the
    // picture fades in when the report (kept on the phone for a finished month) and the picture (kept on the phone
    // once seen) are there. The last one stays while the next month loads.
    val shown = shownReport.valueOrNull()
    val picture = rememberHeaderPicture(shown?.topArtists?.firstOrNull()?.artist?.picture, report is Load.Loading)
    val tint = rememberHeaderTint(picture, "time-machine-tint")
    val n = remember { java.text.NumberFormat.getIntegerInstance() }
    val summary = shown?.takeIf { it.plays > 0 }?.let { "${n.format(it.plays)} plays · ${n.format(it.minutes / 60)} hours" }
        ?: "How you listened, any month or year."
    val mostPlayed = shown?.topArtists?.firstOrNull()?.let { "Most played: ${it.name}" }.orEmpty()

    val timeMachineState = androidx.compose.foundation.lazy.rememberLazyListState()
    if (top != null) OnTabTappedAgain("dscvr") { timeMachineState.animateScrollToItem(0) }  // a part of the Portal
    val pictures = listOfNotNull(picture)
    ListScrollBox(timeMachineState, Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), top = top) {
        if (top != null) HeaderPictures(pictures, tint, Modifier.fillMaxWidth().height(PORTAL_PICTURE).clipToBounds())
        LazyColumn(state = timeMachineState, modifier = Modifier.fillMaxSize().belowHeader(top ?: 0.dp).underHeader(timeMachineState), contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Large))) {
            item {
                val head: @Composable ColumnScope.() -> Unit = {
                    if (top == null) TimeMachineName()
                    TimePicker(
                        under = { TimeMachineWords(summary, mostPlayed) },
                        year = year,
                        month = month,
                        today = today,
                        onYear = { y ->
                            year = y
                            // A month that hasn't happened yet in the new year becomes the whole year.
                            if (month != null && month!! !in monthsAvailable(y, today)) month = null
                        },
                        onMonth = { month = it },
                    )
                }
                if (top != null) Column(Modifier.fillMaxWidth().padding(vertical = Space.Medium), content = head) else PictureHeader(nav, pictures, tint, head)
            }
            item(key = "report") {
                LoadBox(shownReport) { r ->
                    Column(Modifier.padding(top = Space.Medium).alpha(bodyAlpha)) {
                        if (r == null) songs() else ReportBody(r, nav, songs = songs)
                    }
                }
            }
        }
    }
    result.valueOrNull()?.let { tm ->
        if (creating) CreateMemory(tm, nav) { creating = false }
    }
}

/** How far down the page the time machine's picture goes in the Portal, as the other parts' colour does. */
private val PORTAL_PICTURE = 360.dp

/** How soft a picture is behind a listening page's header. */
private val HEADER_BLUR = 48.dp

/** How much of a bright picture shows behind the header: the rest is the page, so white words stay easy to read. */
private const val HEADER_PICTURE_ALPHA = 0.7f

/** A header's colour (before Android 12, which can't blur) while there's no picture to take one from: a quiet grey, never the app's own colours. */
internal val NO_ARTIST_TINT = Color(0xFF7A7A80)

/** How faint the last month is while the next one loads. */
internal const val WAITING_ALPHA = 0.4f

/**
 * [load], or while it's loading, what it was before: a page keeps showing the last thing it had instead of a spinner.
 * Loading only shows through when there was nothing before.
 */
@Composable
internal fun <T> rememberSettled(load: Load<T>): Load<T> {
    val last = remember { arrayOfNulls<Any>(1) }
    val settled = settledLoad(load, @Suppress("UNCHECKED_CAST") (last[0] as Load<T>?))
    last[0] = settled
    return settled
}

/** What [rememberSettled] shows: [load] itself, unless it's loading and there's a [last] one to keep. */
internal fun <T> settledLoad(load: Load<T>, last: Load<T>?): Load<T> = if (load is Load.Loading && last != null) last else load

/**
 * A listening page's header (the time machine, the sonic fingerprint): [pictures] side by side, soft and dark,
 * fading into the page, with [content] on it under a way back. One picture fills it; several (a few covers) blur into a mix
 * of their colours. Without any (nothing played, still loading) the header is the plain dark page, so no other
 * colours show before the pictures do. Before Android 12, which can't blur, a wash of [tint].
 *
 * Give it pictures that are already in memory ([rememberLoadedPictures]): one put here before it's loaded shows an
 * empty box, then pops in.
 */
@Composable
internal fun PictureHeader(nav: NavController, pictures: List<String>, tint: Color, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        HeaderPictures(pictures, tint, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(bottom = Space.Page)) {
            BackButton(onClick = { nav.back() }, tint = Color.White)
            content()
        }
    }
}

/** The [pictures] of a [PictureHeader] by themselves: side by side, soft and dark, fading into the page at their foot. */
@Composable
private fun HeaderPictures(pictures: List<String>, tint: Color, modifier: Modifier) {
    val page = MaterialTheme.colorScheme.background
    Crossfade(pictures, modifier, animationSpec = Motion.medium(), label = "header-pictures") { ids ->
        if (ids.isNotEmpty()) {
            Box(Modifier.fillMaxSize()) {
                if (Build.VERSION.SDK_INT >= 31) {
                    Box(Modifier.fillMaxSize().background(page))
                    Row(Modifier.fillMaxSize().alpha(HEADER_PICTURE_ALPHA).blur(HEADER_BLUR)) {
                        ids.forEach { Cover(it, if (ids.size == 1) HEADER_PICTURE else HEADER_SMALL_PICTURE, Modifier.weight(1f).fillMaxHeight(), RectangleShape) }
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(page).background(Brush.verticalGradient(listOf(tint, page))))
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to page.copy(alpha = 0.35f), 0.45f to page.copy(alpha = 0.55f), 0.8f to page.copy(alpha = 0.9f), 1f to page)))
            }
        }
    }
}

/** The size a cover is asked for when several share a header: the one lists already show, so it's on the phone. */
internal const val HEADER_SMALL_PICTURE = 150

/**
 * [wanted] once every one of them is in memory at [size] (the ones that can't be loaded are left out); until then
 * what it gave last. So a header's pictures fade in whole and never show an empty box first.
 */
@Composable
internal fun rememberLoadedPictures(wanted: List<String>, size: Int): List<String> {
    val graph = LocalGraph.current
    val context = LocalContext.current
    var ready by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(wanted, size) {
        ready = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            wanted.filter { id ->
                runCatching { coil3.SingletonImageLoader.get(context).execute(coverRequest(context, graph, id, size)) is coil3.request.SuccessResult }.getOrDefault(false)
            }
        }
    }
    return ready
}

/** A page's name, small and in the accent, above its title: "TIME MACHINE". */
@Composable
internal fun HeaderKicker(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = TextStyles.Small.medium,
        fontWeight = FontWeight.Bold,
        color = Accent,
        letterSpacing = 2.sp,
        modifier = modifier.padding(horizontal = Space.Page),
    )
}

/** The time machine's name, small, above what it shows. */
@Composable
internal fun TimeMachineName() = HeaderKicker("TIME MACHINE", Modifier.testTag("timeMachineName"))

/** Under the time machine's title: what was played, and by whom most. */
@Composable
internal fun TimeMachineWords(summary: String, mostPlayed: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.Page).testTag("timeMachineWords"), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
        Text(summary, style = TextStyles.Heading, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Always a line, also while it's empty, so the months don't jump when the name arrives.
        Text(mostPlayed, style = TextStyles.Detail, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A year in the list of years, and how tall the list may be before it scrolls (five and a half years: more show there are more). */
private val YEAR_ROW = 48.dp
private val YEARS_HEIGHT = 280.dp

/** The years the time machine can show, newest first. */
internal fun timeMachineYears(thisYear: Int): List<Int> = (thisYear downTo TIME_MACHINE_FIRST_YEAR).toList()

/** What the time machine shows, as its title: "2025", or "Oct 2025". */
internal fun timeMachineTitle(year: Int, month: Int?, locale: Locale = Locale.getDefault()): String =
    if (month == null) "$year" else "${Month.of(month).getDisplayName(TextStyle.SHORT, locale).trimEnd('.')} $year"

/**
 * Where to scroll a row of chips so the chip at [left] (from the row's start, padding included) and [width] sits in
 * the middle of a [viewport]-wide window, within 0..[max] (issue #496).
 */
internal fun chipScrollTarget(left: Int, width: Int, viewport: Int, max: Int): Int =
    (left + width / 2 - viewport / 2).coerceIn(0, max.coerceAtLeast(0))

/**
 * What's shown, big ("Oct 2025"): tap it for the list of years, then
 * [under] (the time machine's words) and the months (the whole year first), one even gap apart. */
@Composable
internal fun TimePicker(year: Int, month: Int?, today: LocalDate, onYear: (Int) -> Unit, onMonth: (Int?) -> Unit, under: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().testTag("timePicker"), verticalArrangement = Arrangement.spacedBy(TIME_MACHINE_GAP)) {
        // The title opens the years (no arrows). The list scrolls, newest first, and opens at the
        // year that's showing.
        var years by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxWidth().padding(horizontal = Space.Page).testTag("year")) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(Corner.Card))
                    .clickable(onClickLabel = "Pick a year", role = Role.Button) { years = true }
                    .testTag("timeMachineTitle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.Tight),
            ) {
                Text(
                    timeMachineTitle(year, month),
                    style = TextStyles.Display,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(IconSize.Big))
            }
            val all = remember(today) { timeMachineYears(today.year) }
            val rowPx = with(LocalDensity.current) { YEAR_ROW.roundToPx() }
            // Opens with the chosen year a row from the top, so the year after it shows too.
            val menuScroll = remember(years) { androidx.compose.foundation.ScrollState(((all.indexOf(year) - 1).coerceAtLeast(0)) * rowPx) }
            DropdownMenu(
                expanded = years,
                onDismissRequest = { years = false },
                scrollState = menuScroll,
                modifier = Modifier.heightIn(max = YEARS_HEIGHT).testTag("years"),
            ) {
                for (y in all) {
                    val chosen = y == year
                    DropdownMenuItem(
                        text = { Text("$y", style = TextStyles.Heading, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium, color = if (chosen) Accent else Color.Unspecified) },
                        trailingIcon = if (chosen) ({ Icon(Icons.Rounded.Check, null, tint = Accent) }) else null,
                        onClick = { years = false; if (!chosen) onYear(y) },
                        modifier = Modifier.height(YEAR_ROW).testTag("year-$y"),
                    )
                }
            }
        }
        under()
        val available = monthsAvailable(year, today)
        // The chosen month's chip is scrolled into view, centred (issue #496): October sat far off to the right.
        val scroll = rememberScrollState()
        val chips = remember { mutableStateMapOf<Int, Pair<Int, Int>>() } // month (0 = whole year) → left, width
        val pad = with(LocalDensity.current) { Space.Page.roundToPx() }
        var shown by remember { mutableStateOf(false) }
        val key = month ?: 0
        LaunchedEffect(year, key, chips[key], scroll.viewportSize) {
            val (left, width) = chips[key] ?: return@LaunchedEffect
            if (scroll.viewportSize <= 0) return@LaunchedEffect
            val to = chipScrollTarget(left + pad, width, scroll.viewportSize, scroll.maxValue)
            // Straight there when the page opens; a short glide when you pick one.
            if (shown) scroll.animateScrollTo(to, Motion.medium()) else scroll.scrollTo(to)
            shown = true
        }
        Row(
            Modifier.horizontalScroll(scroll).padding(horizontal = Space.Page).testTag("months"),
            horizontalArrangement = Arrangement.spacedBy(Space.Small),
        ) {
            SiansaChip(
                selected = month == null,
                onClick = { onMonth(null) },
                label = { Text("Whole year") },
                modifier = Modifier.onPlaced { chips[0] = it.positionInParent().x.toInt() to it.size.width }.testTag("month-0"),
            )
            for (m in available) {
                val name = Month.of(m).getDisplayName(TextStyle.SHORT, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]).trimEnd('.')
                SiansaChip(
                    selected = month == m,
                    onClick = { onMonth(m) },
                    label = { Text(name) },
                    modifier = Modifier.onPlaced { chips[m] = it.positionInParent().x.toInt() to it.size.width }.testTag("month-$m"),
                )
            }
        }
    }
}

/** What the time machine found: Play, Create memory and the switch for songs not in your library, or why there's nothing. */
@Composable
internal fun TimeMachineSongs(tm: TimeMachine, showMissing: Boolean, onShowMissing: (Boolean) -> Unit, onCreate: () -> Unit) {
    val graph = LocalGraph.current
    if (tm.tracks.isEmpty()) {
        Column(Modifier.padding(horizontal = Space.Page, vertical = Space.Large), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
            Text("Nothing was played in ${tm.label}.", style = TextStyles.Body)
            Text(tm.source, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    if (tm.songs.isEmpty()) {
        Column(Modifier.padding(horizontal = Space.Page, vertical = Space.Large), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
            Text("None of the songs you played in ${tm.label} are in your library.", style = TextStyles.Body)
            MissingSwitch(tm.missing, showMissing, onShowMissing)
        }
        return
    }
    Column {
        // A section of the report like Top artists and Top albums (#578), with the same gap above.
        SectionTitle("Top songs")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.Page).padding(bottom = TIME_MACHINE_GAP).testTag("memoryButtons"),
            horizontalArrangement = Arrangement.spacedBy(TIME_MACHINE_GAP),
        ) {
            val playback = rememberListPlayback(tm.songs)
            Button(
                onClick = { playback.press { graph.player.play(tm.songs) } },
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
            ) {
                PlayPauseLabel(playback.playing)
            }
            OutlinedButton(onClick = onCreate) {
                Icon(Icons.Rounded.AutoAwesome, null)
                Spacer(Modifier.width(Space.Small))
                Text("Create memory")
            }
        }
        if (tm.missing > 0) {
            Box(Modifier.padding(horizontal = Space.Page).padding(bottom = Space.Small)) { MissingSwitch(tm.missing, showMissing, onShowMissing) }
        }
    }
}

/** The time machine's songs, numbered as shown (with or without the ones not in the library), and where they came from. */
@Composable
internal fun TimeMachineSongRows(tm: TimeMachine, showMissing: Boolean) {
    val graph = LocalGraph.current
    if (tm.tracks.isEmpty() || tm.songs.isEmpty()) return
    val songs = tm.songs
    val tracks = tm.tracks.filter { showMissing || it.song != null }
    val here = remember(tm) { tm.tracks.mapNotNull { it.song } }
    val tickList = rememberTickList("songs", here, scrolls = true)
    // Where each song is among those in the library: the missing ones can't be ticked.
    var at = 0
    tracks.forEachIndexed { place, t ->
        val song = t.song
        if (song == null) MissingSongRow(t, leading = "${place + 1}")
        else SongRow(song = song, tick = TickSpot(tickList, at++), onClick = { graph.player.play(songs, songs.indexOf(song)) }, leading = "${place + 1}")
    }
    Text(
        tm.source,
        style = TextStyles.Small,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Medium),
    )
}

/** Shows or hides the songs that aren't in your library (issue #234); remembered for next time. */
@Composable
private fun MissingSwitch(count: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Box(Modifier.testTag("missingSwitch")) { SwitchRow("Songs not in your library ($count)", checked, onChange = onChange) }
}

/**
 * A song you played that isn't in your library: greyed out with an empty cover, "Not in your library" under
 * the artist, and nothing to play. Lines up with [SongRow].
 */
@Composable
private fun MissingSongRow(track: RankedTrack, leading: String) {
    val launch = rememberPlayLauncher()
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(0.5f)
            .clickable { launch.notify("${track.title} isn't in your library") }
            .padding(horizontal = Space.Page, vertical = Space.Small)
            .testTag("missingSong"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            leading,
            style = TextStyles.Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(32.dp),
        )
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(Corner.Piece)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(Space.Medium))
        Column(Modifier.weight(1f)) {
            Text(track.title, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${track.artist} · Not in your library",
                style = TextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * "Create memory": asks where to keep it and what to call it ("Time Machine - March 2019"), then makes the
 * playlist with all the songs and gives it a picture of that time's top albums.
 */
@Composable
internal fun CreateMemory(tm: TimeMachine, nav: NavController, onDone: () -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launch = rememberPlayLauncher()
    MemoryDialog(initial = memoryName(tm.label), onDismiss = onDone) { name, onPhone ->
        onDone()
        val songs = tm.songs
        scope.launch {
            val made = graph.playlists.create(name, songs, onPhone)
            val playlist = made.getOrNull()
            if (made.isFailure) {
                launch.notify("Couldn't create the memory: ${made.exceptionOrNull()?.message}")
                return@launch
            }
            if (playlist != null) {
                MemoryCover.make(context.applicationContext, graph, songs, tm.label)?.let { bytes ->
                    graph.playlists.setPicture(playlist.id, bytes, "image/jpeg")
                        .onFailure { AppLog.w("TimeMachine", "Memory made without its picture: ${it.message}") }
                }
                AppLog.i("TimeMachine", "Memory \"$name\": ${songs.size} songs, ${if (onPhone) "on the phone" else "on Navidrome"}")
                launch.notify("Memory created")
                nav.navigate("playlist/${playlist.id}")
            } else {
                launch.notify("Memory created")
            }
        }
    }
}

/**
 * The year and month (null: the whole year) the Time Machine opens at: [year] and [month] when asked for and not in
 * the future (month 0 is the whole year), else the current month.
 */
internal fun timeMachineStart(year: Int?, month: Int?, today: LocalDate): Pair<Int, Int?> {
    if (year == null || year !in TIME_MACHINE_FIRST_YEAR..today.year) return today.year to today.monthValue
    return year to month?.takeIf { it in monthsAvailable(year, today) }
}
