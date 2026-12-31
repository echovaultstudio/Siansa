package app.siansa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.AppGraph
import app.siansa.data.Song
import app.siansa.log.AppLog

/*
 * Several songs at once (issue #2083): hold a song in any list to tick it, tap others or slide on over them to tick them
 * too ([slideToTick]), then do one thing
 * with them all from the bar at the bottom. A song's own menu is behind its ⋮.
 */

/**
 * A list of songs as a page shows it, whose rows can be ticked. [name] tells it from the page's other lists. [all]:
 * whether Select all takes it (not a genre, too long to take whole). [remove] takes the songs at these places out of the
 * list (your own playlist, the queue) and calls `done` once they're gone, not when that failed; null where nothing can be
 * taken out.
 */
@Stable
class TickList(val name: String, val songs: List<Song>, val all: Boolean = true) {
    internal var remove: ((places: List<Int>, done: () -> Unit) -> Unit)? by mutableStateOf(null)

    /** The place on a page this list is shown by, the same as its songs change ([rememberTickList]). */
    internal var shownBy: Any = this

    /** Each row by its song and which copy of it this is, so a tick stays on its song when the rows around it change. */
    internal val ticks: List<Tick> = HashMap<String, Int>().let { seen ->
        songs.map { s -> Tick(name, s.id, seen.merge(s.id, 1, Int::plus)!!) }
    }

    /** [ticks], for looking one up while a finger slides over the rows. */
    internal val tickSet: Set<Tick> = ticks.toHashSet()
}

/**
 * Whether a song at one of [places] is in [songs] more than once. A removal that failed halfway may have taken one copy,
 * and a tick kept by its copy's number would then be on another one.
 */
internal fun anyHasCopies(songs: List<Song>, places: List<Int>): Boolean {
    val picked = places.mapNotNullTo(HashSet()) { songs.getOrNull(it)?.id }
    return songs.filter { it.id in picked }.groupingBy { it.id }.eachCount().any { it.value > 1 }
}

/** One row that can be ticked: the song [song] of the list [list], its [copy]th there. */
internal data class Tick(val list: String, val song: String, val copy: Int)

/** Where a song row is, for ticking it: the row at [place] of [list]. */
@Immutable
data class TickSpot(val list: TickList, val place: Int)

/** The ticked songs of a page, or of the queue. Ticking is [on] while at least one song is ticked. */
@Stable
class SongTicks {
    private val lists = mutableStateMapOf<String, TickList>()
    // The lists' names in the order the page has them.
    private val order = ArrayList<String>()
    // Lists scrolled away while songs are ticked: kept until that's over, as their ticks are.
    private val away = HashSet<String>()
    private var ticked by mutableStateOf(emptySet<Tick>())

    val on: Boolean by derivedStateOf { ticked.isNotEmpty() }

    /** Shows [list] as the page has it now; ticks on songs that are no longer in it go. */
    fun show(list: TickList) {
        away -= list.name
        if (lists[list.name] === list) return
        if (list.name !in order) order += list.name
        lists[list.name] = list
        if (ticked.any { it.list == list.name }) {
            ticked = ticked.filterTo(LinkedHashSet()) { it.list != list.name || it in list.tickSet }
        }
    }

    /**
     * The list [shownBy] showed is no longer on the page, and its ticks go with it. [scrolled]: it may only be scrolled
     * out of sight, so while songs are ticked it stays as it was.
     */
    fun leave(shownBy: Any, scrolled: Boolean = false) {
        val name = lists.entries.firstOrNull { it.value.shownBy === shownBy }?.key ?: return
        if (scrolled && on) away += name else forget(name)
    }

    private fun forget(name: String) {
        lists -= name
        order -= name
        away -= name
        if (ticked.any { it.list == name }) ticked = ticked.filterTo(LinkedHashSet()) { it.list != name }
    }

    fun has(spot: TickSpot): Boolean = spot.list.ticks.getOrNull(spot.place)?.let { it in ticked } == true

    fun toggle(spot: TickSpot) {
        val tick = spot.list.ticks.getOrNull(spot.place) ?: return
        show(spot.list)
        ticked = if (tick in ticked) ticked - tick else ticked + tick
    }

    /** A hold that slides on: from which row, whether it ticks or unticks, and what was ticked before it. */
    private class Slide(val by: TickRow, val from: Tick, val ticks: Boolean, val before: Set<Tick>, var to: Int)

    private var slide: Slide? = null

    /** The rows on the screen, where a slide looks for the one under the finger. */
    internal val rows = HashSet<TickRow>()

    /** Whether the finger on [row] is the one that slides. */
    internal fun slidesFrom(row: TickRow): Boolean = slide?.by === row

    /**
     * Held: ticks the row at [spot], or unticks it, and the rows the finger on [row] slides on to become the same
     * ([slideTo]). Nothing while another finger is sliding.
     */
    internal fun startSlide(spot: TickSpot, row: TickRow) {
        if (slide?.by?.let { it !== row && it.touched } == true) return
        val from = spot.list.ticks.getOrNull(spot.place) ?: return
        val before = ticked
        toggle(spot)
        slide = Slide(row, from, ticks = from in ticked, before = before, to = spot.place)
    }

    /**
     * The finger is over the row at [place] of the held row's list: all from the held row to there are as that one is
     * now, and those it came past and left again are as they were. True when that's another row than before.
     */
    fun slideTo(place: Int): Boolean {
        val now = slide ?: return false
        if (place == now.to) return false
        val list = lists[now.from.list] ?: return false
        val start = list.ticks.indexOf(now.from)
        if (start < 0 || place !in list.ticks.indices) return false
        now.to = place
        val range = list.ticks.subList(minOf(start, place), maxOf(start, place) + 1)
        // Songs that left the page meanwhile took their ticks with them.
        val still = now.before.filterTo(LinkedHashSet()) { it in ticked || it.list == list.name && it in list.tickSet }
        ticked = if (now.ticks) still + range else still - range.toSet()
        return true
    }

    /** The finger on [row] is up or came down anew: the slide it began is over, and one that no finger is on. */
    internal fun endSlide(row: TickRow) {
        if (slide?.by?.let { it === row || !it.touched } == true) slide = null
    }

    /** The rows of the held row's list that are in sight, between [top] and [bottom] of the window. */
    internal fun rowsOfSlide(top: Float, bottom: Float): List<TickRowAt> {
        val name = slide?.from?.list ?: return emptyList()
        return rows.mapNotNull { row ->
            val spot = row.spot?.takeIf { it.list.name == name } ?: return@mapNotNull null
            val at = row.at?.takeIf { it.isAttached } ?: return@mapNotNull null
            val y = at.positionInWindow().y
            TickRowAt(spot.place, y, y + at.size.height).takeIf { it.bottom > top && it.top < bottom }
        }
    }

    fun clear() {
        slide = null
        ticked = emptySet()
        away.toList().forEach(::forget)
    }

    /** Unticks [gone], leaving what was ticked since. */
    internal fun untick(gone: Collection<Tick>) {
        ticked = ticked - gone.toSet()
        if (!on) clear()
    }

    private fun shown(): List<TickList> = order.mapNotNull { lists[it] }

    /** How many songs are ticked: as many as [songs] has. */
    val count: Int by derivedStateOf { songs().size }

    /** Whether Select all is offered: every list can be taken whole, and some of it isn't ticked yet. */
    val moreToTick: Boolean get() = shown().let { all -> all.all { it.all } && all.sumOf { it.songs.size } > ticked.size }

    fun tickAll() {
        ticked = shown().flatMapTo(LinkedHashSet()) { it.ticks }
    }

    /** The ticked songs in the page's order; a song ticked in two lists of the page comes once. */
    fun songs(): List<Song> {
        val before = HashSet<String>()
        return shown().flatMap { list ->
            val here = list.songs.filterIndexed { i, s -> list.ticks[i] in ticked && s.id !in before }
            before += here.map { it.id }
            here
        }
    }

    /** The one list all the ticked songs are in, when songs can be taken out of it. */
    internal val removable: TickList? get() = ticked.mapTo(HashSet()) { it.list }.singleOrNull()?.let { lists[it] }?.takeIf { it.remove != null }

    internal fun places(list: TickList): List<Int> = list.ticks.indices.filter { list.ticks[it] in ticked }
}

/** The ticks of the page a row is on; the queue has its own. */
val LocalSongTicks = staticCompositionLocalOf { SongTicks() }

/**
 * A page's list of [songs], for its rows to be ticked ([TickSpot]). Null [songs] are still loading. See [TickList] for
 * [name], [all] and [remove]. [scrolls]: it's inside a row of the page's own list, which goes when it's scrolled out of
 * sight; its ticks stay then, so the page ends them itself when it shows other songs ([EndTicksOnChange]).
 */
@Composable
fun rememberTickList(name: String, songs: List<Song>?, all: Boolean = true, scrolls: Boolean = false, remove: ((places: List<Int>, done: () -> Unit) -> Unit)? = null): TickList {
    val ticks = LocalSongTicks.current
    val shownBy = remember { Any() }
    val list = remember(name, songs, all) { TickList(name, songs.orEmpty(), all).also { it.shownBy = shownBy } }
    SideEffect {
        list.remove = remove
        // Loading again, or it couldn't be loaded: the songs it had are off the page.
        if (songs != null) ticks.show(list) else ticks.leave(shownBy)
    }
    DisposableEffect(ticks) { onDispose { ticks.leave(shownBy, scrolled = scrolls) } }
    return list
}

/** Ends ticking when the page shows something else ([what]: another month, say), for its lists that scroll out of sight. */
@Composable
internal fun EndTicksOnChange(vararg what: Any?) {
    val ticks = LocalSongTicks.current
    LaunchedEffect(*what) { ticks.clear() }
}

/** The mark of a row that can be ticked. The row itself is what's tapped. [overCover]: on a dimmed cover. */
@Composable
internal fun TickMark(on: Boolean, overCover: Boolean, modifier: Modifier = Modifier) {
    val colours = if (!overCover) CheckboxDefaults.colors()
    else CheckboxDefaults.colors(checkedColor = barsOnCover(MaterialTheme.colorScheme.primary), checkmarkColor = Color.Black, uncheckedColor = Color.White)
    Checkbox(checked = on, onCheckedChange = null, modifier = modifier.testTag("songTick"), colors = colours)
}

/** One button of the bar. */
internal class TickButton(val icon: ImageVector, val label: String, val tag: String, val tint: Color? = null, val onClick: () -> Unit)

/** Which sheet or picker of the bar is open. */
private enum class TickSheet { MORE, PLAYLIST }

/** What the bar does with the ticked songs. After an action the ticks go; [say] tells what happened. */
@Stable
internal class TickActions(private val graph: AppGraph, private val ticks: SongTicks, private val say: (String) -> Unit) {
    private var sheet: TickSheet? by mutableStateOf(null)

    private fun act(what: String, todo: (List<Song>) -> Unit) {
        val songs = ticks.songs()
        sheet = null
        if (songs.isEmpty()) return
        AppLog.i("Ticks", "$what: ${songs.size} songs")
        todo(songs)
        ticks.clear()
    }

    private fun like(liked: Boolean) = act(if (liked) "Like" else "Unlike") { songs ->
        graph.favorites.set(songs, liked) { failed -> say(likeFailedWords(failed, liked)) }
        say(likedWords(songs.size, liked))
    }

    private fun queue() = act("Queue") { say(queuedWords(graph.player.addToQueue(it))) }

    private fun playNow() = act("Play now") { graph.player.play(it) }

    private fun playNext() = act("Play next") { say(playNextWords(graph.player.playNext(it))) }

    private fun download() = act("Download") { songs ->
        graph.downloads.chooseEach(songs)
        say("Downloading ${songsWord(songs.size)}")
    }

    private fun remove() {
        val list = ticks.removable ?: return
        val places = ticks.places(list)
        sheet = null
        AppLog.i("Ticks", "Remove from \"${list.name}\": ${places.size} songs")
        // Not until they're gone: when that fails they stay ticked, to try again.
        val gone = places.map { list.ticks[it] }
        list.remove?.invoke(places) { ticks.untick(gone) }
    }

    private fun moveNext() {
        val list = ticks.removable ?: return
        val places = ticks.places(list)
        AppLog.i("Ticks", "Queue, play next: ${places.size} songs")
        graph.player.moveToPlayNext(places) { say(movedNextWords(it)) }
        ticks.clear()
    }

    /** The bar's buttons: Like, Queue, Playlist and More; the [inQueue] ones, as its songs are queued already. */
    @Composable
    fun buttons(inQueue: Boolean): List<TickButton> {
        val changes by graph.favorites.changes.collectAsStateWithLifecycle()
        val songs = ticks.songs()
        val liked = songs.isNotEmpty() && songs.all { changes[it.id] ?: it.starred }
        val like = TickButton(
            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (liked) "Unlike" else "Like", "tickLike",
            tint = if (liked) HeartRed else null,
        ) { like(!liked) }
        val more = TickButton(Icons.Rounded.MoreHoriz, "More", "tickMore") { if (ticks.on) sheet = TickSheet.MORE }
        return if (inQueue) listOf(
            TickButton(Icons.Rounded.RemoveCircleOutline, "Remove", "tickRemove", onClick = ::remove),
            TickButton(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", "tickNext", onClick = ::moveNext),
            like, more,
        ) else listOf(
            like,
            TickButton(Icons.AutoMirrored.Rounded.QueueMusic, "Queue", "tickQueue", onClick = ::queue),
            TickButton(Icons.AutoMirrored.Rounded.PlaylistAdd, "Playlist", "tickPlaylist") { if (ticks.on) sheet = TickSheet.PLAYLIST },
            more,
        )
    }

    /** The bar's More sheet and playlist picker, over the page while they're open. */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun Sheets(inQueue: Boolean) {
        // Nothing ticked any more (the page changed under it): nothing to do anything with.
        if (!ticks.on) {
            SideEffect { sheet = null }
            return
        }
        val songs = ticks.songs()
        when (sheet) {
            TickSheet.PLAYLIST -> AddToPlaylistDialog(songs, onAdded = ticks::clear) { message ->
                // Closed without adding, or it failed: the songs stay ticked.
                sheet = null
                message?.let(say)
            }
            TickSheet.MORE -> SiansaSheet(onDismiss = { sheet = null }) {
                val ids by graph.downloads.ids.collectAsStateWithLifecycle()
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TickMore(
                        songs,
                        onPlay = if (inQueue) null else ::playNow,
                        onPlayNext = if (inQueue) null else ::playNext,
                        onPlaylist = if (inQueue) ({ sheet = TickSheet.PLAYLIST }) else null,
                        // All on the phone already, or on their way: nothing left to download.
                        onDownload = if (songs.all { it.id in ids.done || it.id in ids.waiting }) null else ::download,
                        onRemove = if (!inQueue && ticks.removable != null) ::remove else null,
                    )
                }
            }
            null -> Unit
        }
    }
}

@Composable
internal fun rememberTickActions(ticks: SongTicks): TickActions {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    return remember(graph, ticks, launcher) { TickActions(graph, ticks, launcher::notify) }
}

internal fun likedWords(n: Int, liked: Boolean) = if (liked) "${songsWord(n)} liked" else "${songsWord(n)} removed from liked songs"

internal fun likeFailedWords(n: Int, liked: Boolean) = if (liked) "Couldn't like ${songsWord(n)}" else "Couldn't remove ${songsWord(n)} from liked songs"

internal fun playNextWords(n: Int) = when (n) {
    0 -> "Nothing to play next: none of these songs are downloaded"
    1 -> "1 song plays next"
    else -> "$n songs play next"
}

/** After Play next in the queue, where [n] songs come after the one playing. */
internal fun movedNextWords(n: Int) = if (n == 0) "This song is playing already" else playNextWords(n)

/** The bar's More sheet: the rest of what can be done with [songs]. A null action has no line. */
@Composable
internal fun TickMore(
    songs: List<Song>,
    onPlay: (() -> Unit)?,
    onPlayNext: (() -> Unit)?,
    onPlaylist: (() -> Unit)?,
    onDownload: (() -> Unit)?,
    onRemove: (() -> Unit)?,
) {
    Column(Modifier.navigationBarsPadding().padding(bottom = Space.Small).testTag("tickMoreSheet")) {
        Column(Modifier.padding(horizontal = Space.Section)) {
            Text(songsWord(songs.size), style = TextStyles.Heading, fontWeight = FontWeight.Bold)
            Text(
                formatDuration(songs.sumOf { it.durationSec.toLong() }),
                style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(Space.Medium))
        HorizontalDivider()
        onPlay?.let { ActionLine(Icons.Rounded.PlayArrow, "Play now", "Only these songs", tag = "tickPlayNow", onClick = it) }
        onPlayNext?.let { ActionLine(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", tag = "tickPlayNext", onClick = it) }
        onPlaylist?.let { ActionLine(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist", tag = "tickAddToPlaylist", more = true, onClick = it) }
        onDownload?.let { ActionLine(Icons.Outlined.ArrowCircleDown, "Download", "For listening without a connection", tag = "tickDownload", onClick = it) }
        onRemove?.let { ActionLine(Icons.Rounded.RemoveCircleOutline, "Remove from this playlist", tag = "tickRemoveFromList", onClick = it) }
    }
}

/** How many are ticked, with ✕ to stop and Select all, in place of a page's title bar or the queue's heading. */
@Composable
internal fun TickHeading(count: Int, onStop: () -> Unit, onAll: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = GlassBar.HEIGHT).padding(horizontal = Space.Tight).testTag("tickHeading"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onStop, modifier = Modifier.testTag("tickStop")) { Icon(Icons.Rounded.Close, "Stop selecting") }
        Text(
            "$count selected",
            style = TextStyles.Heading,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = Space.Small).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (onAll != null) TextButton(onClick = onAll, modifier = Modifier.testTag("tickAll")) { Text("Select all", color = Accent) }
    }
}

/** [TickHeading] over a page's title bar, on the page's own ground. */
@Composable
internal fun TickTopBar(ticks: SongTicks, modifier: Modifier = Modifier) {
    // Kept while it fades, rather than counting down to 0.
    var shown by remember { mutableStateOf(0) }
    if (ticks.on) SideEffect { shown = ticks.count }
    AnimatedVisibility(ticks.on, modifier, enter = Motion.showIn(), exit = Motion.showOut()) {
        // Taps between its buttons are its own, not the page's under it.
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).clickable(interactionSource = null, indication = null) {}.statusBarsPadding()) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                TickHeading(if (ticks.on) ticks.count else shown, onStop = ticks::clear, onAll = if (ticks.moreToTick) ticks::tickAll else null)
            }
        }
    }
}

/** The bar's [buttons] side by side, in the place of the tabs and as wide each. */
@Composable
internal fun TickButtons(buttons: List<TickButton>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().testTag("tickBar"), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        buttons.forEach { b ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = b.onClick).testTag(b.tag),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(b.icon, null, tint = b.tint ?: MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(Space.Tight))
                WholeWordsText(
                    b.label,
                    TextStyles.Small.medium.copy(fontSize = 11.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold),  // text: exact
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Back stops ticking. After the page, so it comes before the page's own Back. */
@Composable
internal fun TicksBack(ticks: SongTicks) {
    if (ticks.on) BackHandler { ticks.clear() }
}
