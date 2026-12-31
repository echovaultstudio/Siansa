package app.siansa.ui

import app.siansa.offline.keep
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.AppSettings
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.Mix
import app.siansa.data.Song
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.mix.MixGenerator
import app.siansa.mix.MixRules
import app.siansa.net.BeatsMixes
import app.siansa.net.BeatsPortal
import app.siansa.net.BeatsSound
import app.siansa.net.mixSoundReady
import app.siansa.net.soundReady
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The Portal's three parts, side by side: the name of the one shown is its title. */
enum class PortalPanel(val id: String, val label: String) {
    SOUND("sound", "Your Sound"),
    VIBE("vibe", "Create a Vibe"),
    TIME("time", "Time Machine"),
}

/**
 * The Portal's mark in the bottom bar: a ring with a swirl of five arms in it, a way through to your own music. Drawn,
 * as no icon of the set says it.
 */
val PortalSwirl: ImageVector by lazy {
    ImageVector.Builder("PortalSwirl", 24.dp, 24.dp, 24f, 24f).apply {
        val line = SolidColor(Color.Black)
        path(stroke = line, strokeLineWidth = 1.5f) {  // icon: exact
            moveTo(21.25f, 12f)
            arcTo(9.25f, 9.25f, 0f, true, true, 2.75f, 12f)
            arcTo(9.25f, 9.25f, 0f, true, true, 21.25f, 12f)
            close()
        }
        // One arm, turned about the middle; each runs from the middle out to a point.
        repeat(SWIRL_ARMS) { arm ->
            addGroup(rotate = 360f / SWIRL_ARMS * arm, pivotX = 12f, pivotY = 12f)
            path(fill = line) {
                moveTo(13.18f, 11.45f)
                curveTo(13.15f, 11.40f, 13.21f, 11.21f, 13.43f, 11.08f)
                curveTo(13.70f, 10.92f, 14.21f, 10.86f, 14.76f, 11.10f)
                curveTo(15.34f, 11.35f, 15.95f, 11.94f, 16.30f, 12.81f)
                curveTo(16.62f, 13.61f, 16.71f, 14.64f, 16.42f, 15.73f)
                curveTo(16.23f, 16.45f, 15.83f, 17.14f, 15.38f, 17.90f)
                lineTo(15.49f, 18.01f)
                curveTo(16.24f, 17.48f, 16.72f, 16.72f, 17.06f, 15.95f)
                curveTo(17.58f, 14.81f, 17.69f, 13.57f, 17.45f, 12.47f)
                curveTo(17.19f, 11.28f, 16.50f, 10.26f, 15.61f, 9.65f)
                curveTo(14.76f, 9.07f, 13.73f, 8.85f, 12.79f, 9.08f)
                curveTo(12.02f, 9.27f, 11.31f, 9.72f, 10.92f, 10.61f)
                close()
            }
            clearGroup()
        }
        path(fill = line) {
            moveTo(13.75f, 12f)
            arcTo(1.75f, 1.75f, 0f, true, true, 10.25f, 12f)
            arcTo(1.75f, 1.75f, 0f, true, true, 13.75f, 12f)
            close()
        }
    }.build()
}

private const val SWIRL_ARMS = 5

/**
 * The Portal: what's yours to play, in three parts to swipe between, named at its top ([PortalTop]). **Your Sound** is your listening as
 * mixes (your sides, where you're heading, then and now, forgotten favourites, your times, your charts and your daily
 * mixes), On this day and your sonic fingerprint; **Create a Vibe** is the mood pad and the words box; **Time Machine** is any month or year of your listening.
 * The part shown is kept while the app is open.
 */
@Composable
fun PortalScreen(nav: NavController) {
    val pager = rememberPagerState { PortalPanel.entries.size }
    // The keyboard goes with the part it was typing on, and so do ticked songs.
    val focus = LocalFocusManager.current
    val ticks = LocalSongTicks.current
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { focus.clearFocus(); ticks.clear() } }
    PortalPages(pager) { panel, top ->
        when (panel) {
            PortalPanel.SOUND -> YourSoundPanel(nav, top)
            PortalPanel.VIBE -> DscvrScreen(nav, top)
            PortalPanel.TIME -> FreshEachVisit { TimeMachineScreen(nav, top = top) }
        }
    }
}

/** Counts the times the Portal is come to from another tab ([switchTab]). Going back to it from a page it opened isn't one. */
internal object PortalVisits {
    var count = 0
        private set

    /** [route] is the tab being opened. */
    fun opening(route: String) {
        if (route == "dscvr") count++
    }
}

/**
 * [content] starts over each time the Portal is come to from another tab, though the tab keeps its state: the Time Machine
 * opens at the current month, not at the last one picked. A page opened from it and back again keeps what was picked.
 */
@Composable
internal fun FreshEachVisit(content: @Composable () -> Unit) {
    // What's saved under one visit's key isn't found under the next one's.
    key(PortalVisits.count) { content() }
}

/**
 * The Portal's title over its [pager], whose pages follow the finger. Each page fills the screen, its colour or picture
 * behind the title too, and is told how high that is, to begin its content under it.
 *
 * Once the first page has come in, the others are made one after the other and kept while the Portal is open, so a swipe
 * brings in a page that is all there (the Time Machine's picture came a moment after it).
 */
@Composable
internal fun PortalPages(pager: PagerState, page: @Composable (PortalPanel, Dp) -> Unit) {
    val scope = rememberCoroutineScope()
    val header = rememberHeaderTuck()
    // Another part comes with its name.
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.drop(1).collect { header.show() } }
    var ready by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        repeat(PortalPanel.entries.size - 1) {
            delay((Motion.PAGE_OUT + Motion.PAGE_IN).toLong())
            ready++
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { PortalTop(pager, header) { panel -> scope.launch { pager.animateScrollToPage(panel.ordinal, animationSpec = Motion.drag()) } } },
    ) { padding ->
        HorizontalPager(pager, Modifier.fillMaxSize().testTag("portalPager"), beyondViewportPageCount = ready, key = { PortalPanel.entries[it].id }) { at ->
            CompositionLocalProvider(LocalPageInView provides remember(pager, at) { { pager.currentPage == at } }, LocalHeaderTuck provides header) {
                Box(Modifier.fillMaxSize().keepsRowSwipes(remember { RowSwipes() })) { page(PortalPanel.entries[at], padding.calculateTopPadding()) }
            }
        }
    }
}

/** The colour of a side on the map and of its card, by its place: far enough apart to tell in light and dark. */
internal val PORTAL_SIDE_COLOURS = listOf(Color(0xFF3987E5), Color(0xFF199E70), Color(0xFFD55181), Color(0xFFC98500), Color(0xFF9085E9))

internal fun portalSideColour(side: Int): Color? = if (side < 0) null else PORTAL_SIDE_COLOURS[side % PORTAL_SIDE_COLOURS.size]

/** What Your Sound has to say of Siansa Beats when there's no Portal to show. */
internal enum class PortalLack { NO_BEATS, OLD_BEATS, ASKING, UNREACHED, NOTHING_HEARD, TOO_FEW }

/** Why there's no Portal: [on] when Siansa Beats makes one, [mixes] when it makes mixes at all, [asked] once it was asked for [portal]. */
internal fun portalLack(on: Boolean, mixes: Boolean, asked: Boolean, portal: BeatsPortal.Portal?): PortalLack = when {
    !on -> if (mixes) PortalLack.OLD_BEATS else PortalLack.NO_BEATS
    portal == null -> if (asked) PortalLack.UNREACHED else PortalLack.ASKING
    portal.listens == 0 -> PortalLack.NOTHING_HEARD
    else -> PortalLack.TOO_FEW
}

/** What Your Sound says when Siansa Beats has nothing to show, by why. */
internal fun yourSoundNote(lack: PortalLack): String = when (lack) {
    PortalLack.NO_BEATS -> "These mixes are made on this phone. Connect Siansa Beats and switch its mixes on (Settings › Services) for your sides, your sound map, where you're heading and more."
    PortalLack.OLD_BEATS -> "Update Siansa Beats to 1.3 for your sides, your sound map, where you're heading and more."
    PortalLack.ASKING -> "Reading your listening…"
    PortalLack.UNREACHED -> "Siansa Beats couldn't be reached. This page tries again by itself."
    PortalLack.NOTHING_HEARD -> "Nothing here yet. Turn on Scrobble to Siansa Beats (Settings › Scrobbling) and play some music."
    PortalLack.TOO_FEW -> "Not enough was played in this stretch yet. Try a longer one."
}

/**
 * The mixes of a part of Your Sound that can be a row of Home ([HomeSection.portal]), each with the line under it, in
 * the Portal's order. The Portal's own rows and Home's pinned ones are made from this, so they show the same.
 */
internal fun portalPart(portal: BeatsPortal.Portal, section: HomeSection, own: Boolean = true): List<Pair<BeatsMixes.BeatsMix, String>> = when (section) {
    // As a row rather than its own card: the mix one step further with the move in a sentence, and the sides on the map.
    HomeSection.PORTAL_HEADING -> listOfNotNull(portal.heading?.let { it.mix to BeatsPortal.headingLine(it.said, own) })
    HomeSection.PORTAL_SIDES, HomeSection.PORTAL_MAP -> portal.sides.map { it.mix to BeatsPortal.sideLine(it, own) }
    HomeSection.PORTAL_THEN -> portal.thenNow.map { m -> m.mix to listOfNotNull(m.tempo?.let { "${Math.round(it)} BPM" }, m.mix.genres.firstOrNull()).joinToString(" · ") }
    HomeSection.PORTAL_TIMES -> listOfNotNull(portal.forgotten?.let { it to "Played a lot, then left alone" }) +
        portal.times.map { t -> t.mix to listOf(t.hours, BeatsPortal.ofPlays(t.share, own)).filter { it.isNotBlank() }.joinToString(" · ") }
    HomeSection.PORTAL_CHARTS -> portal.charts.map { it.mix to BeatsPortal.ofPlays(it.share, own) }
    else -> emptyList()
}

/** The row of Home a pin on the Portal shows or hides, for whose Portal it is: yours, or the shown users' row of the same part. */
internal fun pinRow(section: HomeSection, own: Boolean): HomeSection = when {
    own -> section
    section == HomeSection.MADE_FOR_YOU -> HomeSection.SHOWN_MADE
    else -> HomeSection.SHOWN_PORTAL[section] ?: section
}

/** A part of Your Sound by whose it is: "Your sides", or [who]'s ("Kids' sides", [several] of them: "Max and Anna's sides"). */
internal fun portalTitle(part: HomeSection, who: String?, several: Boolean = false): String {
    if (who == null) return part.label
    val whose = if (who.endsWith("s", ignoreCase = true)) "$who'" else "$who's"
    return when (part) {
        HomeSection.PORTAL_HEADING -> "Where $who ${if (several) "are" else "is"} heading"
        HomeSection.PORTAL_SIDES -> "$whose sides"
        HomeSection.PORTAL_MAP -> "$whose sound map"
        HomeSection.PORTAL_THEN -> "$whose then and now"
        HomeSection.PORTAL_TIMES -> "$whose forgotten favourites"
        HomeSection.PORTAL_CHARTS -> "From $whose charts"
        else -> part.label
    }
}

/** What a part's pin shows and does: whether the part is on Home, and a tap that puts it there or takes it off. */
internal class PartPin(val pinned: Boolean, val tag: String, val onPin: () -> Unit)

/** The pin of the row of Home a part is ([row]): a tap puts that row on Home or takes it off, as its × under Arrange Home does, and says so. */
@Composable
private fun partPin(title: String, row: HomeSection): PartPin {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val pinned = row !in settings.homeHidden
    return PartPin(pinned, row.id) {
        if (pinned) graph.settings.takeOffHome(row) else graph.settings.setHomeHidden(graph.settings.current.homeHidden - row)
        AppLog.i("Portal", "${row.id}: ${if (pinned) "taken off Home" else "pinned to Home"}")
        launch.notify(if (pinned) "Taken off Home: $title" else "Pinned to Home: $title")
    }
}

/** A part's pin: filled and in the accent while the part is on Home, outlined and in [off] while it isn't. */
@Composable
internal fun PinButton(title: String, pin: PartPin, off: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    IconButton(onClick = pin.onPin, modifier = Modifier.testTag("portalPin-${pin.tag}")) {
        Icon(if (pin.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, if (pin.pinned) "Take $title off Home" else "Pin $title to Home",
            tint = if (pin.pinned) Accent else off)
    }
}

/**
 * A part's title on the Portal with its [pin]; none for a part that can't be a row of Home. As far from what's over and
 * under it as a row's title on Home ([SectionTitle]): the pin's touch area is taller than the words, and takes no room for it.
 */
@Composable
internal fun PartTitle(title: String, pin: PartPin?) {
    Row(Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Tight, top = LocalSectionGap.current, bottom = Space.Medium), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = TextStyles.Title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).testTag("partTitle"))
        if (pin != null) Box(Modifier.layout { measurable, constraints ->
            val button = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            layout(button.width, 0) { button.place(0, -button.height / 2) }
        }) { PinButton(title, pin) }
    }
}

/** [content] with its cards and the gap over each part as Home has them: Home's Colour, its Intensity and its Spacing. */
@Composable
internal fun AsHomeIs(settings: AppSettings, content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalSectionGap provides homeGap(settings.homeGap), LocalPictureColours provides settings.homeColour.now,
    LocalCardStrength provides CardStrength.of(settings.homeIntensity), content = content,
)

/** A part of the Portal: its title with its pin, and its mixes as a row of tiles to swipe through ([MixTiles]). Nothing without mixes. */
@Composable
private fun PartRow(title: String, row: HomeSection, mixes: List<CrateRecord>) {
    if (mixes.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        PartTitle(title, partPin(title, row))
        MixTiles(mixes)
    }
}

/** Mixes Siansa Beats made as tiles with the covers it drew, from the page's edge and as far apart as a row of Home's ([Shelf]), the row as tall as its tallest tile from the start. */
@Composable
internal fun MixTiles(given: List<CrateRecord>) = BeatsPictures(given) {
    val mixes = notedMixes(given)
    SteadyTiles(mixes.map(::homeItemOf), tileWidth(LocalCrateSize.current)) {
        LazyRow(contentPadding = PaddingValues(horizontal = Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium),
            modifier = Modifier.keepTallest(mixes.size).testTag("portalRow")) {
            items(mixes, key = { it.key }) { CompositionLocalProvider(LocalTileInset provides 0.dp) { MixMosaicTile(it) } }
        }
    }
}

/**
 * The mixes this phone makes from your listening (Your sound, On repeat, Discover for you, Smooth run), as Home has
 * them without Siansa Beats: a tile each, today's when it's made, made on a tap when it isn't.
 */
@Composable
private fun PhoneMixes(nav: NavController) {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val kinds = MixGenerator.Personal.entries.filter { MixRules.showsPersonal(it, settings.mixSoundReady, settings.phoneSmoothRun) }
    var busy by remember { mutableStateOf<String?>(null) }
    var made by remember { mutableStateOf(0) }
    val today = remember { java.time.LocalDate.now().toString() }
    val only = rememberOnlyShelf()
    val kept by produceState(emptyMap<String, Mix>(), kinds, made) {
        value = withContext(Dispatchers.IO) { kinds.mapNotNull { kind -> graph.mixes.get("$today-${kind.id}")?.let { kind.id to it } }.toMap() }
    }
    val mixes = remember(kept, only) { kept.mapNotNull { (kind, mix) -> only.keep(mix)?.let { kind to it } }.toMap() }
    // One not made yet, or with none of its songs on the phone, isn't offered while only downloaded music shows.
    val shown = kinds.filter { only == null || it.id in mixes }
    if (shown.isEmpty()) return
    Column(Modifier.fillMaxWidth().testTag("portalPhoneMixes")) {
        PartTitle("Made on this phone", pin = null)
        LazyRow(contentPadding = PaddingValues(horizontal = Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium), modifier = Modifier.keepTallest(shown.size)) {
            items(shown, key = { it.id }) { kind ->
                val mix = mixes[kind.id]
                GradientTile(
                    title = kind.title, colors = tileColors(kind.id), coverArt = mix?.songs?.firstOrNull()?.coverArt,
                    caption = madeForYouCaption(mix?.songs?.size, false, "Tap to make it"), busy = busy == kind.id, songIds = mix?.songs?.map { it.id }.orEmpty(),
                    onClick = {
                        if (mix != null) nav.navigate("mix/${mix.id}")
                        // In the app's own scope, so leaving the page doesn't cancel a mix half-way.
                        else if (busy == null) graph.scope.launch(Dispatchers.Main) {
                            busy = kind.id
                            try {
                                nav.navigate("mix/${graph.generator.ensurePersonal(kind).id}")
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                AppLog.w("Portal", "${kind.title} failed: ${e.message}")
                                launch.notify(e.message ?: "Couldn't make ${kind.title}")
                            } finally {
                                busy = null
                                made++
                            }
                        }
                    },
                )
            }
        }
    }
}

/**
 * Portal › Your Sound: Siansa Beats' reading of a stretch of your listening, each part a row of mixes that open as any
 * mix does (so each can be pinned to Home, downloaded or queued from its page), with a pin on the part to have it as
 * a row of Home, whose Colour and Spacing it has ([AsHomeIs]). Your daily mixes come first, then On this day and your sonic fingerprint. With other users shown, a bar picks whose it is. Without
 * Siansa Beats the mixes this phone makes are all there is, with a line on what Siansa Beats would add. The page begins under the
 * Portal's title, [top] high.
 */
@Composable
private fun YourSoundPanel(nav: NavController, top: Dp) {
    val graph = LocalGraph.current
    // Whose Portal: the user in use's, or a user shown with them.
    val shownUsers by graph.guests.shown.collectAsStateWithLifecycle()
    val users = remember(shownUsers) { listOf(Users.active) + (shownUsers - Users.active).sorted() }
    var picked by rememberSaveable { mutableStateOf(Users.active) }
    val user = picked.takeIf { it in users } ?: Users.active
    val own = user == Users.active
    val source = remember(user) { graph.beatsPortalOf(user) }
    // Siansa Beats' answers about what it makes, and its switches, turn this page by themselves.
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val beatsMixes by BeatsSound.mixes.collectAsStateWithLifecycle()
    val beatsPortal by BeatsSound.portal.collectAsStateWithLifecycle()
    val mixesOn = beatsMakesHomeMixes(settings, beatsMixes)
    val on = mixesOn && beatsPortal
    val stretch by graph.beatsPortal.picked.collectAsStateWithLifecycle()
    val portals by source.state.collectAsStateWithLifecycle()
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(source, stretch, on) {
        asked = false
        source.stayFresh(stretch) { asked = true }
    }
    val portal = portals[stretch]?.takeIf { on }
    // Their daily mixes: Siansa Beats' Made for you, asked for as Home asks.
    val mixesOf = remember(user) { graph.beatsMixesOf(user) }
    val shelves by mixesOf.state.collectAsStateWithLifecycle()
    LaunchedEffect(mixesOf, mixesOn) {
        while (true) {
            runCatching { mixesOf.refresh() }
            delay(60_000)
        }
    }
    val daily = shelves?.shelves?.firstOrNull { it.key == "daily" }?.mixes.orEmpty().takeIf { mixesOn }.orEmpty()
    val keepDays = shelves?.keepDays ?: 0
    val wanted = remember(portal, daily) { portal?.mixes.orEmpty() + daily }
    // Each mix's songs from the phone's copy of the library (the ids are the music server's own), and each side's most
    // played ones. Null until they're read: the page shows then, whole, instead of filling in part by part.
    val only = rememberOnlyShelf()
    val read by produceState<PortalSongs?>(null, wanted, portal, only) {
        value = withContext(Dispatchers.IO) { PortalSongs(wanted.associate { it.id to graph.library.songs(it.songIds) }, portal?.let { sideSongs(it) { ids -> only.keep(graph.library.songs(ids)) } }.orEmpty()) }
    }
    val songs = read?.mixes.orEmpty()
    val sideSongs = read?.sides.orEmpty()
    fun record(mix: BeatsMixes.BeatsMix, line: String? = null): CrateRecord? =
        homeMix(mix, songs[mix.id].orEmpty(), keepDays, nav, graph, source.whose, only)?.let { if (line.isNullOrBlank()) it else it.copy(caption = line) }
    fun part(section: HomeSection): List<CrateRecord> = portal?.let { p -> portalPart(p, section, own).mapNotNull { (mix, line) -> record(mix, line) } }.orEmpty()
    // On this day is the user in use's alone, as its row of Home is.
    val memories = if (own) portalMemories(nav) else emptyList()

    // Each part named by whose it is: "Your sides", "Kids' sides".
    fun name(part: HomeSection): String = portalTitle(part, source.whose)

    val state = rememberLazyListState()
    OnTabTappedAgain("dscvr") { state.animateScrollToItem(0) }
    ListScrollBox(state, Modifier.fillMaxSize().testTag("portalSound"), top = top) {
        PageTopWash()
        AsHomeIs(settings) { LazyColumn(state = state, modifier = Modifier.fillMaxSize().belowHeader(top).underHeader(state), contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Section))) {
            if (users.size > 1) {
                item(key = "users") {
                    GlassPickBar(
                        user, users, { id -> if (id == Users.active) BeatsMixes.whoseName(graph.settings.current.navidromeUser) else graph.beatsPortalOf(id).whose.orEmpty() },
                        Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Medium).testTag("portalUsers"), { "portalUser-$it" },
                    ) { picked = it }
                }
            }
            if (on) {
                item(key = "stretch") {
                    GlassPickBar(
                        stretch, BeatsPortal.Stretch.entries, { it.label },
                        Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Medium).testTag("portalStretch"), { "portalStretch-${it.key}" },
                    ) { graph.beatsPortal.pick(it) }
                }
            }
            item(key = "daily") { PartRow("Daily mixes", pinRow(HomeSection.MADE_FOR_YOU, own), daily.mapNotNull { record(it) }) }
            item(key = "onThisDay") { PartRow(HomeSection.ON_THIS_DAY.label, HomeSection.ON_THIS_DAY, memories) }
            // The user in use's alone too: it's made of what they play most.
            if (own) item(key = "fingerprint") { FingerprintPart(nav, settings.soundReady) }
            if (!on && own) item(key = "phone") { PhoneMixes(nav) }
            if (portal == null || portal.empty) {
                item(key = "note") {
                    Text(
                        yourSoundNote(portalLack(on, mixesOn, asked, portal)), style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = Space.Section).testTag("portalNote"),
                    )
                }
            }
            if (portal != null && !portal.empty && read != null) {
                val sides = portal.sides.map { record(it.mix) }
                // While only downloaded music shows, a part with nothing of it isn't there.
                portal.heading?.takeIf { only == null || record(it.mix) != null }?.let { heading ->
                    item(key = "heading") {
                        val title = name(HomeSection.PORTAL_HEADING)
                        HeadingCard(title, heading, record(heading.mix), partPin(title, pinRow(HomeSection.PORTAL_HEADING, own)), own)
                    }
                }
                if (sides.any { it != null }) item(key = "sides") {
                    val title = name(HomeSection.PORTAL_SIDES)
                    Column(Modifier.fillMaxWidth()) {
                        PartTitle(title, partPin(title, pinRow(HomeSection.PORTAL_SIDES, own)))
                        SideCards(portal.sides, sides, own)
                    }
                }
                if (portal.mapped && (only == null || sides.any { it != null })) item(key = "map") {
                    val title = name(HomeSection.PORTAL_MAP)
                    SoundMap(title, portal, partPin(title, pinRow(HomeSection.PORTAL_MAP, own)), sides, sideSongs, own) { graph.player.play(it) }
                }
                item(key = "thenNow") { PartRow(name(HomeSection.PORTAL_THEN), pinRow(HomeSection.PORTAL_THEN, own), part(HomeSection.PORTAL_THEN)) }
                item(key = "more") { PartRow(name(HomeSection.PORTAL_TIMES), pinRow(HomeSection.PORTAL_TIMES, own), part(HomeSection.PORTAL_TIMES)) }
                val charts = portal.charts.filter { only == null || record(it.mix) != null }
                if (charts.isNotEmpty()) {
                    item(key = "chartsTitle") {
                        val title = if (own) "Play from your charts" else name(HomeSection.PORTAL_CHARTS)
                        PartTitle(title, partPin(title, pinRow(HomeSection.PORTAL_CHARTS, own)))
                    }
                    items(charts.size, key = { "chart-" + charts[it].mix.id }) { i ->
                        val chart = charts[i]
                        ChartRow(chart, portal.charts.maxOf { it.share }, portalSideColour(portal.charts.indexOf(chart)) ?: Accent, record(chart.mix))
                    }
                }
            }
        } }
    }
}

/** The songs a Portal shows, read from the phone's copy of the library: each mix's by its id, and each side's most played ones in the sides' order. */
private class PortalSongs(val mixes: Map<String, List<Song>>, val sides: List<List<Song>>)

/** The few songs played most in each of [portal]'s sides that are on this phone, as [songsOf] finds them there. */
internal suspend fun sideSongs(portal: BeatsPortal.Portal, songsOf: suspend (List<String>) -> List<Song>): List<List<Song>> =
    portal.sides.indices.map { side -> songsOf(portal.songsOf(side).take(SIDE_SONGS_ASKED)).take(SIDE_SONGS) }

/** Whether there's a sound map to show: sides, made from enough songs. */
internal val BeatsPortal.Portal.mapped: Boolean get() = sides.isNotEmpty() && dots.size >= MAP_FEWEST

/**
 * [section]'s part of Portal › Your Sound on Home, for whose it is: yours, or each of the shown users' ([others]) in
 * turn. Each is given its Portal, of the stretch picked on the Portal, once there is one; nothing until then.
 */
@Composable
private fun PortalsOnHome(section: HomeSection, others: List<Int>, content: @Composable (Int, BeatsPortal, BeatsPortal.Portal) -> Unit) {
    val graph = LocalGraph.current
    val users = if (section.shown) others else listOf(Users.active)
    val stretch by graph.beatsPortal.picked.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth()) {
        users.forEach { user ->
            key(user) {
                val source = remember(user) { graph.beatsPortalOf(user) }
                val portals by source.state.collectAsStateWithLifecycle()
                val on = BeatsSound.portal.collectAsStateWithLifecycle().value && source.on
                LaunchedEffect(stretch, on) { source.stayFresh(stretch) }
                if (on) portals[stretch]?.let { content(user, source, it) }
            }
        }
    }
}

/** Asks for the Portal of [stretch] and, while the page is open, again once it's old ([BeatsPortal.EVERY_MS]); [onAsked] after each try. */
private suspend fun BeatsPortal.stayFresh(stretch: BeatsPortal.Stretch, onAsked: () -> Unit = {}) {
    while (true) {
        withContext(Dispatchers.IO) { refresh(stretch) }
        onAsked()
        delay(60_000)
    }
}

/** [mixes] of [user] as cards that open and play, once their songs are found in the phone's copy of the library. */
@Composable
private fun portalRecords(nav: NavController, user: Int, source: BeatsPortal, mixes: List<BeatsMixes.BeatsMix>): Map<String, CrateRecord> {
    val graph = LocalGraph.current
    // Kept for as long as that user's mixes are.
    val keepDays = remember(user) { graph.beatsMixesOf(user) }.state.collectAsStateWithLifecycle().value?.keepDays ?: 0
    val songs by produceState(emptyMap<String, List<Song>>(), mixes) {
        value = withContext(Dispatchers.IO) { mixes.associate { it.id to graph.library.songs(it.songIds) } }
    }
    val only = rememberOnlyShelf()
    return mixes.mapNotNull { mix -> homeMix(mix, songs[mix.id].orEmpty(), keepDays, nav, graph, source.whose, only)?.let { mix.id to it } }.toMap()
}

/**
 * A part of Portal › Your Sound as a row of Home ([HomeSection.portal]), once pinned there: the same mixes, from the
 * stretch the Portal has picked, in the row's look. A shown users' row has each of theirs ([others]), named as theirs.
 */
@Composable
fun PortalHomeRow(nav: NavController, section: HomeSection, look: HomeLook, others: List<Int> = emptyList()) {
    PortalsOnHome(section, others) { user, source, portal ->
        val part = remember(portal, section) { portalPart(portal, section.part, own = !section.shown) }
        val records = portalRecords(nav, user, source, remember(part) { part.map { it.first } })
        val mixes = part.mapNotNull { (mix, line) -> records[mix.id]?.let { if (line.isBlank()) it else it.copy(caption = line) } }
        if (mixes.isNotEmpty()) BeatsMixesRow("portal-${section.id}" + source.whose.orEmpty(), portalTitle(section.part, source.whose), mixes, look)
    }
}

/**
 * Where you're heading or the sound map as the card it is on the Portal, once pinned from there, without its pin: how its
 * row comes ([HomeSection.ownCard]). A shown users' has each of theirs ([others]).
 */
@Composable
fun PortalHomeCard(nav: NavController, section: HomeSection, others: List<Int> = emptyList()) {
    PortalsOnHome(section, others) { user, source, portal ->
        val title = portalTitle(section.part, source.whose)
        // While only downloaded music shows, a card with nothing of it isn't there.
        val only = rememberOnlyShelf()
        if (section.part == HomeSection.PORTAL_HEADING) {
            portal.heading?.let { heading ->
                val record = portalRecords(nav, user, source, remember(heading) { listOf(heading.mix) })[heading.mix.id]
                if (only == null || record != null) HeadingCard(title, heading, record, pin = null, own = !section.shown)
            }
        } else if (portal.mapped) {
            val graph = LocalGraph.current
            val records = portalRecords(nav, user, source, remember(portal) { portal.sides.map { it.mix } })
            val songs by produceState(emptyList<List<Song>>(), portal, only) { value = withContext(Dispatchers.IO) { sideSongs(portal) { ids -> only.keep(graph.library.songs(ids)) } } }
            if (only == null || records.isNotEmpty()) SoundMap(title, portal, pin = null, portal.sides.map { records[it.mix.id] }, songs, own = !section.shown) { graph.player.play(it) }
        }
    }
}

/** [mix] as a card with nothing to open and the picture [cover], for the screenshot tests. */
private fun sampleRecord(mix: BeatsMixes.BeatsMix, cover: String) = CrateRecord(mix.id, mix.name, mix.caption, listOf(cover), emptyList(), onOpen = {}, onPlay = {})

/** Your Sound's top with [portal] in it, for the screenshot tests: the Portal's title, where you're heading and your sides, each with a picture of [covers]. */
@Composable
internal fun YourSoundSample(portal: BeatsPortal.Portal, covers: List<String>) {
    Box(Modifier.fillMaxWidth()) {
        PageTopWash()
        Column(Modifier.fillMaxWidth().padding(bottom = Space.Page)) {
            PortalTop(rememberPagerState { PortalPanel.entries.size }) {}
            GlassPickBar(portal.stretch, BeatsPortal.Stretch.entries, { it.label }, Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Medium)) {}
            portal.heading?.let { HeadingCard("Where you're heading", it, sampleRecord(it.mix, covers.first()), PartPin(false, "sample") {}) }
            PartTitle("Your sides", PartPin(true, "sample") {})
            SideCards(portal.sides, portal.sides.mapIndexed { i, side -> sampleRecord(side.mix, covers[i % covers.size]) })
        }
    }
}

/** The sound map of [portal] with [songs] under it, and its charts, for the screenshot tests. */
@Composable
internal fun SoundMapSample(portal: BeatsPortal.Portal, songs: List<Song>, covers: List<String>) {
    Column(Modifier.fillMaxWidth().padding(bottom = Space.Page)) {
        SoundMap("Your sound map", portal, PartPin(false, "sample") {}, portal.sides.mapIndexed { i, side -> sampleRecord(side.mix, covers[i % covers.size]) }, portal.sides.map { songs }) {}
        PartTitle("Play from your charts", PartPin(true, "sample") {})
        portal.charts.forEachIndexed { i, chart -> ChartRow(chart, portal.charts.maxOf { it.share }, portalSideColour(i) ?: Accent, null) }
    }
}

/** One of your charts' genres: its name, its share of your plays as a bar, and a tap opens its mix. */
@Composable
private fun ChartRow(chart: BeatsPortal.Chart, most: Double, colour: Color, mix: CrateRecord?) {
    Column(
        Modifier.fillMaxWidth().then(if (mix != null) Modifier.clickable(onClickLabel = "Open ${chart.mix.name}", onClick = mix.onOpen) else Modifier)
            .heightIn(min = IconSize.TapArea).padding(horizontal = Space.Page, vertical = Space.Small).testTag("portalChart"),
        verticalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Text(chart.genre, style = TextStyles.Detail, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(BeatsPortal.percent(chart.share), style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth().clip(Corner.Round).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Box(Modifier.fillMaxWidth((chart.share / most).toFloat().coerceIn(BAR_LEAST, 1f)).size(BAR).clip(Corner.Round).background(colour))
        }
    }
}

private const val MAP_FEWEST = 3

/** The songs shown for a side of the sound map, and how many are looked for: some may not be on this phone. */
private const val SIDE_SONGS = 3
private const val SIDE_SONGS_ASKED = 12
private const val BAR_LEAST = 0.02f
private val BAR = 8.dp
