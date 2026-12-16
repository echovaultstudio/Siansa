package app.siansa.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.roundToInt
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.rounded.Close
import app.siansa.data.HomeMenuItem
import app.siansa.log.AppLog
import kotlinx.coroutines.flow.first
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.material.icons.rounded.Casino
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.playback.Cast
import app.siansa.playback.dlna.Dlna

/*
 * Home's menu (the round button at the end of the notices, at the top of Home): Roll the dice, Play on…, Sources and
 * Arrange Home ([HomeMenuItem], in the order set in Settings › Home › Home menu). It opens in the top row itself (the
 * owner, 12 Nov): the notice chips fade and blur away as one pill of glass takes their place, the chips' exact height,
 * with the four as circles along it, as the DJ mix bar's places; nothing on the page is covered. A tap opens it;
 * pressing the button and sliding along the pill picks a place as the finger lets go (a glide), with a light tick as
 * the finger passes from one to the next.
 */

/** A row's place on the screen, in the root's pixels. */
data class MenuBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
}

/** The row under the finger at ([x], [y]) during a glide, or null between rows and outside the menu. */
internal fun <K> menuRowAt(x: Float, y: Float, rows: Map<K, MenuBounds>): K? =
    rows.entries.firstOrNull { it.value.contains(x, y) }?.key

/** Whether a press has moved far enough ([slop]) from where it went down to count as a glide, not a tap. */
internal fun glideMoved(dx: Float, dy: Float, slop: Float): Boolean = dx * dx + dy * dy > slop * slop

/** What letting go of the menu button does. */
internal enum class GlideEnd { STAY_OPEN, PICK, CLOSE }

/**
 * Letting go: a plain tap ([moved] false) leaves the menu open for its rows to be tapped; after a glide, the row under
 * the finger ([row]) opens, and anywhere else closes the menu.
 */
internal fun glideEnd(moved: Boolean, row: Any?): GlideEnd = when {
    !moved -> GlideEnd.STAY_OPEN
    row != null -> GlideEnd.PICK
    else -> GlideEnd.CLOSE
}

/** What the menu button's ring says about syncing: nothing (the source filter's ring, if any), spinning, or red. */
enum class MenuSyncRing { NONE, SYNCING, FAILED }

/** The ring for a sync: spinning while anything syncs ([running]); red after the double tap's run failed ([failed]). */
internal fun menuSyncRing(running: Boolean, failed: Boolean): MenuSyncRing = when {
    running -> MenuSyncRing.SYNCING
    failed -> MenuSyncRing.FAILED
    else -> MenuSyncRing.NONE
}

/**
 * Whether the run a double tap started failed, once it's over: the music's own sync ([musicFailed]), any of the
 * users it synced ([guestErrors]) or the audiobooks ([bookError]).
 */
internal fun runFailed(musicFailed: Boolean, guestErrors: List<String?>, bookError: String?): Boolean =
    musicFailed || guestErrors.any { it != null } || bookError != null

/** No quick tap has opened the menu yet. */
internal const val NO_TAP = -1L

/** Whether a press at [now] is the second tap of a double tap whose first opened the menu at [openedAt]. */
internal fun tapSecond(openedAt: Long, now: Long, timeout: Long): Boolean =
    openedAt != NO_TAP && now >= openedAt && now - openedAt <= timeout

/** How the first press of a possible double tap went: let go of (a tap), slid past the slop, or taken away. */
internal enum class FirstPress { TAP, SLID, GONE }

/** Waits for the press [down] to be let go of or slide past [slop]; held still, it waits on (its caller times it out). */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.firstPress(
    down: androidx.compose.ui.input.pointer.PointerInputChange, slop: Float,
): FirstPress {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return FirstPress.GONE
        change.consume()
        if (!change.pressed) return FirstPress.TAP
        val d = change.position - down.position
        if (glideMoved(d.x, d.y, slop)) return FirstPress.SLID
    }
}

/** Play on…'s row: what it says, whether it's lit (something cast or connecting) and whether it offers Stop. */
data class PlayOnLine(val title: String, val subtitle: String, val active: Boolean)

/** Play on…'s row for the TV or speaker in use (Chromecast or DLNA), if any. */
internal fun playOnLine(castDevice: String?, castConnecting: Boolean, dlnaName: String?, dlnaConnecting: Boolean): PlayOnLine = when {
    dlnaName != null -> PlayOnLine("Playing on $dlnaName", if (dlnaConnecting) "Connecting…" else "DLNA", true)
    dlnaConnecting -> PlayOnLine("Connecting…", "DLNA", true)
    castDevice != null -> PlayOnLine("Playing on $castDevice", if (castConnecting) "Connecting…" else "Chromecast", true)
    castConnecting -> PlayOnLine("Connecting…", "Chromecast", true)
    else -> PlayOnLine("Play on…", "TV or speaker", false)
}

/**
 * Sources' line in the menu: what the source filter shows ("All libraries", "Downloaded only", "2 of 3 libraries",
 * "2 users"). [shownUsers] counts the user in use too; [chosenLibraries] empty means every library.
 */
internal fun sourcesSummary(downloadedOnly: Boolean, shownUsers: Int, chosenLibraries: Set<String>, allLibraries: Set<String>): String {
    val chosen = chosenLibraries.intersect(allLibraries)
    val parts = listOfNotNull(
        "Downloaded only".takeIf { downloadedOnly },
        "$shownUsers users".takeIf { shownUsers > 1 },
        "${chosen.size} of ${allLibraries.size} libraries".takeIf { allLibraries.size > 1 && chosen.isNotEmpty() && chosen.size < allLibraries.size },
    )
    return parts.joinToString(" · ").ifEmpty { "All libraries" }
}

/** Where Home's menu is: open or not, gliding, the place lit under the finger, and where the button and places are. */
@Stable
class HomeMenuState {
    var open by mutableStateOf(false)
    /** A finger is on the button and sliding: places light up under it, and letting go picks one. */
    var gliding by mutableStateOf(false)
    var highlighted by mutableStateOf<HomeMenuItem?>(null)
    /** The button's place in the root. */
    var anchor by mutableStateOf<Rect?>(null)
    internal val rows = mutableStateMapOf<HomeMenuItem, MenuBounds>()
    /** When a quick tap last opened the menu (the press's time), so a second tap soon after is a double tap. */
    internal var tappedOpenAt = NO_TAP

    fun show(glide: Boolean) {
        if (!open) rows.clear()  // open already: the places are where they are
        highlighted = null
        gliding = glide
        open = true
    }

    fun close() {
        tappedOpenAt = NO_TAP
        open = false
        gliding = false
        highlighted = null
    }
}

@Composable
fun rememberHomeMenuState() = remember { HomeMenuState() }

/** What Home's menu shows: Play on…'s line, Sources' line and whether the source filter hides something. */
data class HomeMenuInfo(val playOn: PlayOnLine, val sources: String, val filterActive: Boolean)

/** [HomeMenuInfo] from the cast and source filter as they are now. */
@Composable
fun rememberHomeMenuInfo(): HomeMenuInfo {
    val graph = LocalGraph.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { Cast.whenReady(context) { } }
    val status by Cast.status.collectAsStateWithLifecycle()
    val dlna by Dlna.selected.collectAsStateWithLifecycle()
    val dlnaConnecting by Dlna.connecting.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val shown by graph.guests.shown.collectAsStateWithLifecycle()
    val version by graph.library.version.collectAsStateWithLifecycle()
    val libraries by produceState(emptySet<String>(), version) { value = graph.library.folderNames().keys }
    return HomeMenuInfo(
        playOn = playOnLine(status.device, status.connecting, dlna?.name, dlnaConnecting),
        sources = sourcesSummary(settings.downloadedOnly, shown.size, settings.syncFolders, libraries),
        filterActive = sourceFilterActive(settings.downloadedOnly, shown.size),
    )
}

/**
 * Home's menu button: a circle the notice chips' height ([size]), so it sits in line with them, its three lines always
 * in the accent colour. It has a thin ring in the accent colour while the source filter hides something, a small dot while
 * something is cast, and shows the dice tumbling while a roll finds a song. A tap opens the menu; a press slid down
 * glides through it ([HomeMenuState]). Once a press starts here, the slide belongs to the menu, so Home doesn't scroll.
 * With [onDoubleTap] (Sync all), a quick tap opens the menu at once, and a second tap soon after closes it again and
 * syncs; a press held or slid opens it to glide as soon as that's clear. While music syncs the ring
 * spins ([sync]), and turns red when the sync a double tap started failed.
 */
@Composable
fun HomeMenuButton(
    state: HomeMenuState,
    casting: Boolean,
    filterActive: Boolean,
    onPick: (HomeMenuItem) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = MENU_CIRCLE,
    rolling: Boolean = false,
    rolls: Int = 0,
    sync: MenuSyncRing = MenuSyncRing.NONE,
    onDoubleTap: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val pick by rememberUpdatedState(onPick)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val description = when {
        rolling -> "Rolling the dice…"
        else -> "Home menu: roll the dice, play on a TV or speaker, sources, arrange Home" +
            (if (casting) ". Something is playing on a TV or speaker" else "") +
            (if (filterActive) ". The source filter hides some music" else "") +
            when (sync) {
                MenuSyncRing.SYNCING -> ". Syncing"
                MenuSyncRing.FAILED -> ". The last sync failed"
                MenuSyncRing.NONE -> ""
            }
    }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (state.open) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHigh)
            // A ring, not a fill: the lines stay the accent colour and must show on it. A sync's ring takes its place.
            .then(if (filterActive && sync == MenuSyncRing.NONE) Modifier.border(1.5.dp, Accent, CircleShape) else Modifier)
            .onGloballyPositioned { coords = it; state.anchor = it.boundsInRoot() }
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick { if (state.open) state.close() else state.show(glide = false); true }
                // A double tap can't be found by ear: Sync all is offered as an action of the button instead.
                doubleTap?.let { action -> customActions = listOf(CustomAccessibilityAction("Sync all") { action(); true }) }
            }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    // Open already (the cross): a tap closes it; a glide from the cross still picks a place.
                    val wasOpen = state.open
                    val slop = viewConfiguration.touchSlop
                    var moved = false
                    val second = doubleTap
                    val timeout = viewConfiguration.doubleTapTimeoutMillis
                    if (second != null && wasOpen && tapSecond(state.tappedOpenAt, down.uptimeMillis, timeout)) {
                        // The second tap of a double tap: the first opened the menu at once, this one closes it and
                        // starts Sync all (issue #1746). Waiting for it before opening made every tap slow.
                        state.close()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                        }
                        second()
                        return@awaitEachGesture
                    }
                    if (second != null && !wasOpen) {
                        // Held or slid, the menu opens to glide; let go quickly, it opens straight away, and a second
                        // tap soon after is Sync all.
                        val first = withTimeoutOrNull(timeout) { firstPress(down, slop) }
                        if (first == FirstPress.TAP) {
                            state.show(glide = false)
                            // Timed from letting go, as Android times a double tap.
                            state.tappedOpenAt = currentEvent.changes.firstOrNull()?.uptimeMillis ?: down.uptimeMillis
                            return@awaitEachGesture
                        }
                        if (first == FirstPress.GONE) return@awaitEachGesture
                        moved = first == FirstPress.SLID
                    }
                    state.show(glide = true)
                    var row: HomeMenuItem? = null
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            val d = change.position - down.position
                            if (!moved && glideMoved(d.x, d.y, slop)) moved = true
                            if (!moved) continue
                            val at = coords?.takeIf { it.isAttached }?.localToRoot(change.position) ?: continue
                            val now = menuRowAt(at.x, at.y, state.rows)
                            if (now != row) {
                                row = now
                                state.highlighted = now
                                if (now != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    } finally {
                        state.gliding = false
                        state.highlighted = null
                    }
                    when (glideEnd(moved, row)) {
                        GlideEnd.STAY_OPEN -> if (wasOpen && !moved) state.close()
                        GlideEnd.CLOSE -> state.close()
                        GlideEnd.PICK -> {
                            state.close()
                            row?.let(pick)
                        }
                    }
                }
            }
            .testTag("homeMenu"),
        contentAlignment = Alignment.Center,
    ) {
        if (sync != MenuSyncRing.NONE) SyncRing(sync, Modifier.matchParentSize())
        if (rolling) RollingDie(rolls, true, Accent, Modifier.size(MENU_ICON))
        // Open, the lines become a cross: the same button closes the menu.
        else Icon(if (state.open) Icons.Rounded.Close else Icons.Rounded.FilterList, null, Modifier.size(MENU_ICON), tint = Accent)
        if (casting) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-6).dp, y = 6.dp) // spacing: exact (the dot on the circle's corner)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Accent)
                    .testTag("homeMenuCastDot"),
            )
        }
    }
}

/**
 * The menu button's ring during a sync: a quarter-open ring in the accent colour turning once a second while it
 * runs (still, with the phone's animations off), or a whole ring in the problem colour once it failed.
 */
@Composable
private fun SyncRing(sync: MenuSyncRing, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val still = remember { animationsOff(android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)) }
    // Read while drawing, so a turn redraws the ring and nothing else.
    val turn = if (sync == MenuSyncRing.SYNCING && !still) {
        rememberInfiniteTransition(label = "homeMenuSync")
            .animateFloat(0f, 360f, infiniteRepeatable(tween(SYNC_TURN_MS, easing = LinearEasing)), label = "homeMenuSyncTurn")
    } else null
    val colour = if (sync == MenuSyncRing.FAILED) MaterialTheme.colorScheme.error else Accent
    Canvas(modifier.testTag(if (sync == MenuSyncRing.FAILED) "homeMenuSyncFailed" else "homeMenuSyncing")) {
        val width = SYNC_RING.toPx()
        val inset = width / 2
        val box = androidx.compose.ui.geometry.Size(size.width - width, size.height - width)
        if (sync == MenuSyncRing.FAILED) {
            drawArc(colour, 0f, 360f, false, Offset(inset, inset), box, style = Stroke(width))
        } else {
            drawArc(colour, (turn?.value ?: 0f) - 90f, SYNC_SWEEP, false, Offset(inset, inset), box, style = Stroke(width, cap = StrokeCap.Round))
        }
    }
}

/** How long the sync ring takes to turn once, how much of it shows, and how thick it is. */
private const val SYNC_TURN_MS = 1000
private const val SYNC_SWEEP = 270f
private val SYNC_RING = 2.dp

/**
 * How far open the menu is, 0 to 1 (a touch past 1 on the way, and back): one soft spring that the top row's every
 * part rides (the chips shrinking and fading, each pill growing in), so it's one motion.
 */
@Composable
fun rememberHomeMenuOpen(state: HomeMenuState): Float {
    val open by animateFloatAsState(if (state.open) 1f else 0f, spring(dampingRatio = MENU_SPRING_DAMPING, stiffness = MENU_SPRING_STIFFNESS), label = "homeMenuOpen")
    return open
}

/**
 * Over Home while the menu is open: a clear layer that closes it on a tap (nothing dims or blurs the page), and Back
 * closes it too. The layer starts under the top row, where the menu itself is ([HomeMenuBar]), so the row's pills
 * and button stay tappable.
 */
@Composable
fun HomeMenuOverlay(state: HomeMenuState) {
    androidx.activity.compose.BackHandler(enabled = state.open) { state.close() }
    if (state.open) {
        var top by remember { mutableStateOf(0f) }
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { top = it.positionInRoot().y }
                .offset { IntOffset(0, ((state.anchor?.bottom ?: 0f) - top).roundToInt().coerceAtLeast(0)) }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close the menu") { state.close() }
                .testTag("homeMenuClose"),
        )
    }
}

/** The button's size when nothing measured it: the notice chips' height at the normal text size. */
internal val MENU_CIRCLE = 36.dp

/** The icon in the button. */
private val MENU_ICON = IconSize.Normal

/**
 * The menu in the top row (the owner, 13 Nov: a pill each): the places in [order] as four pills of the notice chips'
 * own shape and colour, the chips' height, equal widths a small step apart, filling the chips' room. [open] (0 to 1,
 * [rememberHomeMenuOpen]) brings them in: each grows in a little after the one before, while the chips shrink away
 * ([HomeTopBar]). A pill lit under a gliding finger, Play on…'s while something is cast, and Sources' while the source
 * filter hides something, fill with the accent colour. Icons only, so the row never grows taller than the chips; the
 * names are read out.
 */
@Composable
fun HomeMenuBar(
    state: HomeMenuState,
    info: HomeMenuInfo,
    order: List<HomeMenuItem>,
    open: Float,
    onPick: (HomeMenuItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxSize()
            // Taps between the pills stay here: the chips underneath aren't pressed through the row.
            .then(if (state.open) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {} else Modifier)
            .testTag("homeMenuPanel"),
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        order.forEachIndexed { index, item ->
            val (icon, spoken, lit) = when (item) {
                HomeMenuItem.DICE -> Triple(Icons.Rounded.Casino, "Roll the dice: play a song you've never played", false)
                HomeMenuItem.PLAY_ON -> Triple(
                    if (info.playOn.active) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    "Play on… " + (if (info.playOn.active) info.playOn.title else "TV or speaker"), info.playOn.active,
                )
                // The circle of arrows Sync all uses (the owner, 13 Nov): Sources is where the servers are synced from.
                HomeMenuItem.SOURCES -> Triple(Icons.Rounded.Sync, "Sources: ${info.sources}", info.filterActive)
                HomeMenuItem.ARRANGE -> Triple(Icons.Rounded.Reorder, "Arrange Home", false)
            }
            MenuPill(
                icon, spoken, chosen = state.highlighted == item, lit = lit,
                onTap = { state.close(); onPick(item) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onGloballyPositioned { c -> c.boundsInRoot().let { state.rows[item] = MenuBounds(it.left, it.top, it.right, it.bottom) } }
                    .graphicsLayer {
                        alpha = placeIn(open, index)
                        val scale = placeScale(open, index)
                        scaleX = scale
                        scaleY = scale
                    }
                    .testTag("homeMenu-${item.id}"),
            )
        }
    }
}

/**
 * One of the menu's pills: a notice chip's shape and colour with the place's icon in it. [lit] (something cast, the
 * filter on) fills it with the accent; [chosen] (under a gliding finger) fills it too and grows it a touch. The tag
 * goes on the pill ("homeMenu-<id>", the node a tap and TalkBack see); its drawing is "homeMenuCircle",
 * "homeMenuChosenCircle" chosen.
 */
@Composable
private fun MenuPill(
    icon: ImageVector,
    description: String,
    chosen: Boolean,
    lit: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Accent
    val fill by animateColorAsState(if (chosen || lit) accent else MaterialTheme.colorScheme.surfaceContainerHigh, label = "menuPillFill")
    val ink by animateColorAsState(if (chosen || lit) OnAccent else MaterialTheme.colorScheme.onSurface, label = "menuPillInk")
    val grow by animateFloatAsState(if (chosen) MENU_PILL_CHOSEN_GROW else 1f, label = "menuPillGrow")
    Box(
        modifier
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .clip(CircleShape)
            .background(fill)
            .clickable(onClickLabel = description, onClick = onTap)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().testTag(if (chosen) "homeMenuChosenCircle" else "homeMenuCircle"), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(MENU_ICON))
        }
    }
}

/** How much a pill grows under a gliding finger. */
private const val MENU_PILL_CHOSEN_GROW = 1.08f

/** The menu button's sync ring ([MenuSyncRing]) and what its double tap does ([syncAll]). */
class MenuSync(val ring: MenuSyncRing, val syncAll: () -> Unit)

/**
 * [MenuSync] for Home's menu button: the ring spins for every sync (the user in use, users shown with them, the
 * audiobooks), and turns red only when the run a double tap started failed, watched from start to end. The next sync
 * that starts takes the red away. A double tap while something syncs does nothing more than the ring already says.
 */
@Composable
fun rememberMenuSync(): MenuSync {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val progress by graph.sync.progress.collectAsStateWithLifecycle()
    val guestStates by graph.guests.state.collectAsStateWithLifecycle()
    val books by graph.books.sync.collectAsStateWithLifecycle()
    var failed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // The run a double tap started, kept through a turn of the screen: a number for each (0: none watched) and what it
    // synced, so the watch picks up where it was.
    var runId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    var runMusic by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var runGuests by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<List<Int>>(ArrayList()) }
    var runBooks by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val running = progress.running || guestStates.values.any { it.running } || books.running
    LaunchedEffect(running) { if (running) failed = false }
    LaunchedEffect(runId) {
        if (runId == 0) return@LaunchedEffect
        val plan = SyncAllPlan(runMusic, runGuests, runBooks)
        // Straight from the sources, not from what was drawn, so a quick start and end aren't missed between frames.
        val anyRunning = kotlinx.coroutines.flow.combine(graph.sync.progress, graph.guests.state, graph.books.sync) { p, g, b ->
            p.running || g.values.any { it.running } || b.running
        }
        if (kotlinx.coroutines.withTimeoutOrNull(RUN_START_MS) { anyRunning.first { it } } == null) {
            AppLog.w("Home", "Sync all from the menu button: nothing started within ${RUN_START_MS / 1000} s")
            runId = 0
            return@LaunchedEffect
        }
        anyRunning.first { !it }
        val guestsNow = graph.guests.state.value
        failed = runFailed(
            musicFailed = plan.inUse && graph.sync.progress.value.phase == app.siansa.data.SyncPhase.FAILED,
            guestErrors = plan.guests.map { guestsNow[it]?.error },
            bookError = graph.books.sync.value.error.takeIf { plan.books },
        )
        AppLog.i("Home", "Sync all from the menu button: " + if (failed) "failed" else "done")
        runId = 0
    }
    val latestRunning by rememberUpdatedState(running)
    return MenuSync(menuSyncRing(running, failed)) {
        if (latestRunning) {
            AppLog.i("Home", "Double tap on the menu button: a sync is already running")
            return@MenuSync
        }
        failed = false
        val plan = graph.syncAllSources(app.siansa.data.Users.all(context), "Sync all (double tap on Home's menu button)")
        if (plan.inUse || plan.guests.isNotEmpty() || plan.books) {
            runMusic = plan.inUse
            runGuests = ArrayList(plan.guests)
            runBooks = plan.books
            runId = (runId % RUN_IDS) + 1
        }
    }
}

/** How long a double tap's run has to start before it isn't watched for its end. */
private const val RUN_START_MS = 15_000L

/** Run numbers go round at this, so one is always new to the watch and never 0. */
private const val RUN_IDS = 1_000_000
