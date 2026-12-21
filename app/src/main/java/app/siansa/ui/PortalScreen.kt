package app.siansa.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.Song
import app.siansa.net.BeatsMixes
import app.siansa.net.BeatsPortal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The Portal's three parts, picked from the bar under its title. */
enum class PortalPanel(val id: String, val label: String) {
    SOUND("sound", "Your Sound"),
    VIBE("vibe", "Create a Vibe"),
    TIME("time", "Time Machine"),
}

/**
 * The Portal's mark in the bottom bar: a ring with a tilted orbit through it and a dot at its middle, a way through to
 * your own music. Drawn, as no icon of the set says it.
 */
val PortalRing: ImageVector by lazy {
    ImageVector.Builder("PortalRing", 24.dp, 24.dp, 24f, 24f).apply {
        val line = SolidColor(Color.Black)
        path(stroke = line, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {  // icon: exact
            moveTo(21f, 12f)
            arcTo(9f, 9f, 0f, true, true, 3f, 12f)
            arcTo(9f, 9f, 0f, true, true, 21f, 12f)
        }
        path(stroke = line, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {  // icon: exact
            moveTo(17.16f, 4.63f)
            arcTo(5f, 9f, 35f, true, true, 6.84f, 19.37f)
            arcTo(5f, 9f, 35f, true, true, 17.16f, 4.63f)
        }
        path(fill = line) {
            moveTo(13.6f, 12f)
            arcTo(1.6f, 1.6f, 0f, true, true, 10.4f, 12f)
            arcTo(1.6f, 1.6f, 0f, true, true, 13.6f, 12f)
            close()
        }
    }.build()
}

/**
 * The Portal: what's yours to play, in three parts picked from the bar at its top. **Your Sound** is your listening as
 * mixes (your sides, where you're heading, then and now, forgotten favourites, your times, your charts and your daily
 * mixes); **Create a Vibe** is the mood pad and the words box; **Time Machine** is any month or year of your listening.
 * The part shown is kept while the app is open.
 */
@Composable
fun PortalScreen(nav: NavController) {
    var panel by rememberSaveable { mutableStateOf(PortalPanel.SOUND) }
    val top: @Composable () -> Unit = { PortalTop(panel) { panel = it } }
    when (panel) {
        PortalPanel.SOUND -> YourSoundPanel(nav, top)
        PortalPanel.VIBE -> DscvrScreen(nav, top)
        PortalPanel.TIME -> TimeMachineScreen(nav, top = top)
    }
}

/** The Portal's title and the bar its parts are picked from: the first thing on each part's page, scrolling with it. */
@Composable
internal fun PortalTop(panel: PortalPanel, onPanel: (PortalPanel) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.Page).testTag("portalTop"), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
        Text("Portal", style = TextStyles.Headline, fontWeight = FontWeight.Black, modifier = Modifier.testTag("portalTitle"))
        GlassPickBar(panel, PortalPanel.entries, { it.label }, Modifier.testTag("portalPanels"), { "portalPanel-${it.id}" }, onPanel)
    }
}

/** The colour of a side on the map and its mark, by its place: far enough apart to tell in light and dark. */
internal val PORTAL_SIDE_COLOURS = listOf(Color(0xFF3987E5), Color(0xFF199E70), Color(0xFFD55181), Color(0xFFC98500), Color(0xFF9085E9))

internal fun portalSideColour(side: Int): Color? = if (side < 0) null else PORTAL_SIDE_COLOURS[side % PORTAL_SIDE_COLOURS.size]

/** What Your Sound says when it has nothing to show, by why. */
internal fun yourSoundNote(beatsOn: Boolean, asked: Boolean, listens: Int): String = when {
    !beatsOn -> "Connect Siansa Beats and switch its mixes on (Settings › Services) for your sides, your sound map, where you're heading and more."
    !asked -> "Reading your listening…"
    listens == 0 -> "Nothing here yet. Turn on Scrobble to Siansa Beats (Settings › Scrobbling) and play some music."
    else -> "Not enough was played in this stretch yet. Try a longer one."
}

/**
 * Portal › Your Sound: Siansa Beats' reading of a stretch of your listening, each part a row of mixes that open as any
 * mix does (so each can be pinned to Home, downloaded or queued from its page). Your daily mixes come first; without
 * Siansa Beats they're all there is to show, with a line on what it would add.
 */
@Composable
private fun YourSoundPanel(nav: NavController, top: @Composable () -> Unit) {
    val graph = LocalGraph.current
    var stretch by rememberSaveable { mutableStateOf(BeatsPortal.Stretch.DAYS_90) }
    val portals by graph.beatsPortal.state.collectAsStateWithLifecycle()
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(stretch) {
        asked = false
        withContext(Dispatchers.IO) { runCatching { graph.beatsPortal.refresh(stretch) } }
        asked = true
    }
    val portal = portals[stretch]
    // Your daily mixes: Siansa Beats' Made for you, asked for as Home asks.
    val shelves by graph.beatsMixes.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { graph.beatsMixes.refresh() }
            delay(60_000)
        }
    }
    val daily = shelves?.shelves?.firstOrNull { it.key == "daily" }?.mixes.orEmpty()
    val keepDays = shelves?.keepDays ?: 0
    val wanted = remember(portal, daily) { portal?.mixes.orEmpty() + daily }
    // Each mix's songs from the phone's copy of the library (the ids are the music server's own).
    val songs by produceState(emptyMap<String, List<Song>>(), wanted) {
        value = withContext(Dispatchers.IO) { wanted.associate { it.id to graph.library.songs(it.songIds) } }
    }
    fun record(mix: BeatsMixes.BeatsMix, line: String? = null): CrateRecord? =
        homeMix(mix, songs[mix.id].orEmpty(), keepDays, nav, graph)?.let { if (line == null) it else it.copy(caption = line) }

    val state = rememberLazyListState()
    OnTabTappedAgain("dscvr") { state.animateScrollToItem(0) }
    ListScrollBox(state, Modifier.fillMaxSize().testTag("portalSound")) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(top = Space.Page, bottom = bottomBarPadding(Space.Section))) {
            item(key = "top") { top() }
            item(key = "daily") { Shelf("Daily mixes", daily.mapNotNull { record(it) }, key = { it.key }) { MixMosaicTile(it) } }
            if (portal == null || portal.empty) {
                item(key = "note") {
                    Text(
                        yourSoundNote(graph.beatsPortal.on, asked, portal?.listens ?: 0), style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = Space.Section).testTag("portalNote"),
                    )
                }
            }
            if (graph.beatsPortal.on) {
                item(key = "stretch") {
                    GlassPickBar(
                        stretch, BeatsPortal.Stretch.entries, { it.label },
                        Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Section).testTag("portalStretch"), { "portalStretch-${it.key}" },
                    ) { stretch = it }
                }
            }
            if (portal != null && !portal.empty) {
                portal.heading?.let { heading ->
                    item(key = "heading") { HeadingCard(heading, record(heading.mix)) }
                }
                item(key = "sides") {
                    Shelf("Your sides", portal.sides.mapNotNull { record(it.mix, BeatsPortal.sideLine(it)) }, key = { it.key }) { MixMosaicTile(it) }
                }
                if (portal.dots.size >= MAP_FEWEST) item(key = "map") { SoundMap(portal) { side -> record(portal.sides[side].mix)?.onOpen?.invoke() } }
                item(key = "thenNow") {
                    Shelf("Then and now", portal.thenNow.mapNotNull { m -> record(m.mix, listOfNotNull(m.tempo?.let { "${Math.round(it)} BPM" }, m.mix.genres.firstOrNull()).joinToString(" · ")) },
                        key = { it.key }) { MixMosaicTile(it) }
                }
                item(key = "more") {
                    val more = listOfNotNull(portal.forgotten?.let { record(it, "Played a lot, then left alone") }) +
                        portal.times.mapNotNull { t -> record(t.mix, listOf(t.hours, BeatsPortal.percent(t.share) + " of your plays").filter { it.isNotBlank() }.joinToString(" · ")) }
                    Shelf("Forgotten favourites and your times", more, key = { it.key }) { MixMosaicTile(it) }
                }
                if (portal.charts.isNotEmpty()) {
                    item(key = "chartsTitle") { SectionTitle("Play from your charts") }
                    items(portal.charts.size, key = { "chart-" + portal.charts[it].mix.id }) { i ->
                        val chart = portal.charts[i]
                        ChartRow(chart, portal.charts.maxOf { it.share }, portalSideColour(i) ?: Accent, record(chart.mix))
                    }
                }
            }
        }
    }
}

/**
 * Your Sound's own parts with [portal] in them and nothing to open (the Portal's top, where you're heading, the sound
 * map and the charts), for the screenshot tests: the rows of mixes are Home's own tiles, drawn there.
 */
@Composable
internal fun YourSoundSample(portal: BeatsPortal.Portal) {
    Column(Modifier.fillMaxWidth().padding(vertical = Space.Page)) {
        PortalTop(PortalPanel.SOUND) {}
        GlassPickBar(portal.stretch, BeatsPortal.Stretch.entries, { it.label }, Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Section)) {}
        portal.heading?.let { HeadingCard(it, null) }
        SoundMap(portal) {}
        SectionTitle("Play from your charts")
        portal.charts.forEachIndexed { i, chart -> ChartRow(chart, portal.charts.maxOf { it.share }, portalSideColour(i) ?: Accent, null) }
    }
}

/** Where you're heading: the move in a sentence, each of its numbers, and the mix one step further. */
@Composable
private fun HeadingCard(heading: BeatsPortal.Heading, mix: CrateRecord?) {
    val shape = RoundedCornerShape(Corner.Card)
    Column(
        Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = Space.Section).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer).border(HEADING_EDGE, Accent.copy(alpha = HEADING_EDGE_ALPHA), shape)
            .then(if (mix != null) Modifier.clickable(onClickLabel = "Open Next steps", onClick = mix.onOpen) else Modifier)
            .padding(Space.Page).testTag("portalHeading"),
        verticalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        Text("WHERE YOU'RE HEADING", style = TextStyles.Small, fontWeight = FontWeight.Bold, color = Accent)
        Text(BeatsPortal.headingLine(heading.said), style = TextStyles.Heading, fontWeight = FontWeight.Bold)
        listOf("Tempo" to BeatsPortal.moveLine(heading.tempo, bpm = true), "Energy" to BeatsPortal.moveLine(heading.energy, bpm = false),
            "Mood" to BeatsPortal.moveLine(heading.mood, bpm = false)).forEach { (name, said) ->
            if (said != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(name, style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(said, style = TextStyles.Detail)
                }
            }
        }
        if (mix != null) {
            Text("Next steps: ${mix.caption.ifBlank { "one step further, mostly new to you" }}", style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Your sound map: your most played songs as dots, each in its side's colour, songs that sound alike together; a ring
 * where all the stretch's listening sits, a filled dot where the last 30 days' do, and a dashed line between them.
 * Under it each side by name: tapped, it opens that side's mix.
 */
@Composable
private fun SoundMap(portal: BeatsPortal.Portal, onSide: (Int) -> Unit) {
    val plain = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = Accent
    Column(Modifier.fillMaxWidth().testTag("portalMap")) {
        SectionTitle("Your sound map")
        Canvas(
            Modifier.fillMaxWidth().padding(horizontal = Space.Page).aspectRatio(MAP_SHAPE).clip(RoundedCornerShape(Corner.Card))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .semantics { contentDescription = "Your most played songs as dots, in ${portal.sides.size} groups" },
        ) {
            val inset = MAP_INSET.toPx()
            fun at(x: Float, y: Float) = Offset(inset + x * (size.width - 2 * inset), inset + (1f - y) * (size.height - 2 * inset))
            portal.dots.forEach { dot -> drawCircle(portalSideColour(dot.side) ?: plain, MAP_DOT.toPx(), at(dot.x, dot.y)) }
            val all = portal.all
            val lately = portal.lately
            if (all != null && lately != null) {
                val from = at(all.first, all.second)
                val to = at(lately.first, lately.second)
                drawLine(accent, from, to, MAP_LINE.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(MAP_DASH.toPx(), MAP_DASH.toPx())))
                drawCircle(plain, MAP_MARK.toPx(), from, style = Stroke(MAP_LINE.toPx()))
                drawCircle(accent, MAP_MARK.toPx(), to)
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = Space.Small)) {
            portal.sides.forEachIndexed { i, side ->
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${side.mix.name}") { onSide(i) }.heightIn(min = IconSize.TapArea).padding(horizontal = Space.Page),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium),
                ) {
                    Box(Modifier.size(MAP_KEY).clip(Corner.Round).background(portalSideColour(i) ?: plain))
                    Text(side.mix.name, style = TextStyles.Detail, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(BeatsPortal.percent(side.share), style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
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
private const val MAP_SHAPE = 16f / 10f
private const val HEADING_EDGE_ALPHA = 0.45f
private const val BAR_LEAST = 0.02f
private val HEADING_EDGE = 1.dp
private val MAP_INSET = 12.dp
private val MAP_DOT = 3.dp
private val MAP_MARK = 6.dp
private val MAP_LINE = 2.dp
private val MAP_DASH = 6.dp
private val MAP_KEY = 12.dp
private val BAR = 8.dp
