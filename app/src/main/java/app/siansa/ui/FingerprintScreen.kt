package app.siansa.ui

import app.siansa.net.SoundBy
import app.siansa.net.soundReady
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.navigation.NavController
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.siansa.log.AppLog
import app.siansa.mix.FingerprintProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How many of the songs' covers blur together behind the header. */
/** What the page is called, wherever it opens from, and its card on the Portal: as the Portal's part it's in. */
internal const val FINGERPRINT_NAME = "Your Sound"

private const val FINGERPRINT_COVERS = 4

/**
 * Your sonic fingerprint (issue #216), a page of its own under Your Library → Your listening (issue #255):
 * what the music you play most sounds like, from AudioMuse. Its six moods as bars, the leading genres, the
 * typical tempo and key, then the songs themselves to play. Made once a day.
 */
@Composable
fun FingerprintScreen(nav: NavController) {
    SiansaDarkTheme { FingerprintPage(nav) }
}

@Composable
private fun FingerprintPage(nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val launch = rememberPlayLauncher()
    // Another try after a failed one. Made again, the page keeps what it shows until the new one is there.
    var tries by remember { mutableIntStateOf(0) }
    var again by remember { mutableStateOf<FingerprintProfile?>(null) }
    var making by remember { mutableStateOf(false) }
    val first by loadStateFresh("fingerprint-$tries") {
        if (!graph.settings.current.soundReady) error("$FINGERPRINT_NAME needs a sound service. ${graph.noSound("/api/sonic_fingerprint/generate")}.")
        graph.fingerprint.today()
    }
    val profile = again?.let { Load.Ok(it) } ?: first
    val p = profile.valueOrNull()
    fun makeAgain() {
        if (p == null) { tries++; return }
        scope.launch {
            making = true
            try {
                val made = withContext(Dispatchers.IO) { graph.fingerprint.today(force = true) }
                again = made
                launch.notify(fingerprintMadeAgain(p, made))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Fingerprint", "Not made again: ${e.message}")
                launch.notify(e.message ?: "Couldn't make it again")
            } finally {
                making = false
            }
        }
    }
    val songs by loadState("fingerprint-songs-${p?.date}-${p?.songIds?.hashCode()}") {
        p?.songIds?.let { graph.generator.resolveSongs(it) }.orEmpty()
    }
    val list = songs.valueOrNull().orEmpty()
    val tickList = rememberTickList("songs", songs.valueOrNull())

    // The header, as the time machine's: the covers of the songs played most, blurred into a mix
    // of their colours. A few small covers the lists already show, read
    // into memory first, so it costs next to nothing and fades in whole; plain dark until then.
    val covers = remember(list) { list.mapNotNull { it.coverArt }.distinct().take(FINGERPRINT_COVERS) }
    val pictures = rememberLoadedPictures(covers, HEADER_SMALL_PICTURE)
    val tint = rememberHeaderTint(pictures.firstOrNull(), "fingerprint-tint")

    val fingerprintState = androidx.compose.foundation.lazy.rememberLazyListState()
    ListScrollBox(fingerprintState, Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(state = fingerprintState, modifier = Modifier.fillMaxSize().testTag("fingerprint"), contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Large))) {
            item {
                PictureHeader(nav, pictures, tint) {
                    HeaderKicker("YOUR LISTENING")
                    Text(
                        FINGERPRINT_NAME,
                        style = TextStyles.Display,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = Space.Page).testTag("fingerprintTitle"),
                    )
                    Text(
                        fingerprintIntro(p?.by),
                        style = TextStyles.Heading,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.padding(horizontal = Space.Page).padding(top = Space.Tight),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Space.Page).padding(top = Space.Page),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (making || profile is Load.Loading) {
                            CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp) // spacing: exact
                        } else {
                            IconButton(onClick = ::makeAgain) { Icon(Icons.Rounded.Refresh, "Make it again", tint = Color.White) }
                        }
                        Spacer(Modifier.weight(1f))
                        val playback = rememberListPlayback(list)
                        RoundPlayButton(
                            playback.playing, if (playback.playing) "Pause your sound" else "Play your sound", 52.dp, 30.dp,
                            enabled = list.isNotEmpty(),
                        ) { playback.press { scope.launch { graph.player.play(list.shuffled()) } } }
                    }
                }
            }
            item {
                when (val load = profile) {
                    is Load.Loading -> Box(Modifier.fillMaxWidth().padding(Space.Large), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                    is Load.Err -> Text(load.message, style = TextStyles.Detail, color = Color.White, modifier = Modifier.padding(Space.Page))
                    is Load.Ok -> Column(Modifier.padding(horizontal = Space.Page).padding(top = Space.Section), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                        FingerprintStats(load.value)
                        FingerprintBody(load.value)
                    }
                }
            }
            if (list.isNotEmpty()) {
                item { SectionTitle("The songs") }
                itemsIndexed(list, key = { i, s -> "$i-${s.id}" }) { i, song ->
                    SongRow(song = song, tick = TickSpot(tickList, i), onClick = { graph.player.play(list, i) }, leading = "${i + 1}")
                }
            }
        }
    }
}

/** The fingerprint in numbers: tempo, key, strongest mood and songs, as tiles. */
@Composable
internal fun FingerprintStats(p: FingerprintProfile, tiles: List<Pair<String, String>> = fingerprintStats(p)) {
    if (tiles.isEmpty()) return
    // The listening pages' one faint tile, as the time machine's numbers.
    val shape = RoundedCornerShape(Corner.Card)
    // The same height side by side, whatever their words (issue #325).
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        tiles.forEach { (value, label) ->
            Column(
                // A mood is a long word ("Aggressive"), the rest a number or a short one.
                Modifier.weight(if (label == TOP_MOOD) 1.5f else 1f).fillMaxHeight().testTag("fingerprint-stat").listeningTile(shape).padding(Space.Medium),
            ) {
                FitText(value, TextStyles.Title.copy(fontWeight = FontWeight.ExtraBold, color = Color.White))
                FitText(label, TextStyles.Small.copy(color = Color.White.copy(alpha = 0.8f)))
            }
        }
    }
}

/** One line of [text] that shrinks until it fits its width (issue #307: "Danceable" and "Aggressive" were cut off, and with large text "Songs" broke in two). */
@Composable
private fun FitText(text: String, style: TextStyle) {
    var size by remember(text, style) { mutableStateOf(style.fontSize) }
    var fits by remember(text, style) { mutableStateOf(false) }
    Text(
        text,
        style = style.copy(fontSize = size),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.drawWithContent { if (fits) drawContent() },
        onTextLayout = { layout ->
            if (layout.hasVisualOverflow && size.value > MinFitSize) size *= 0.9f else fits = true
        },
    )
}

private const val MinFitSize = 12f

@Composable
private fun FingerprintBody(p: FingerprintProfile) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        FingerprintMoods(p)
        if (p.genres.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                p.genres.forEach { genre ->
                    Text(
                        genre,
                        style = TextStyles.Detail.medium,
                        color = Color.White,
                        modifier = Modifier.clip(Corner.Round).background(Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = Space.Medium, vertical = Space.Tight),
                    )
                }
            }
        }
        fingerprintFacts(p)?.let { Text(it, style = TextStyles.Detail, color = Color.White.copy(alpha = 0.9f)) }
    }
}

/** The fingerprint's moods, a bar each under one another; nothing when none is known. */
@Composable
internal fun FingerprintMoods(p: FingerprintProfile, bar: Color = Accent) {
    if (p.moods.none { it.second > 0 }) return
    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) { p.moods.forEach { (mood, value) -> MoodBar(mood, value, bar) } }
}

/** One mood as a labelled bar, 0..1. */
@Composable
private fun MoodBar(mood: String, value: Double, bar: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(mood.replaceFirstChar { it.uppercase() }, style = TextStyles.Small, color = Color.White, modifier = Modifier.width(88.dp))
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(Corner.Piece)).background(Color.White.copy(alpha = 0.18f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(value.toFloat().coerceIn(0f, 1f)).clip(RoundedCornerShape(Corner.Piece)).background(bar))
        }
        Text("${(value * 100).toInt()}%", style = TextStyles.Small, color = Color.White, textAlign = TextAlign.End, modifier = Modifier.width(44.dp).padding(start = Space.Small))
    }
}

private const val TOP_MOOD = "Top mood"

/** The numbers on a card with the moods' bars under them, which say the strongest one themselves. */
internal fun fingerprintCardStats(p: FingerprintProfile): List<Pair<String, String>> = fingerprintStats(p).filter { it.second != TOP_MOOD }

/** The stat tiles: value and what it is ("122" BPM, "Minor" key, "Happy" mood, "50" songs). */
internal fun fingerprintStats(p: FingerprintProfile): List<Pair<String, String>> = listOfNotNull(
    p.bpm?.let { "$it" to "BPM" },
    p.scale?.let { it.replaceFirstChar { c -> c.uppercase() } to "Key" },
    p.moods.maxByOrNull { it.second }?.takeIf { it.second > 0 }?.let { it.first.replaceFirstChar { c -> c.uppercase() } to TOP_MOOD },
    p.songIds.size.takeIf { it > 0 }?.let { "$it" to "Songs" },
)

/** The line under the page's title. AudioMuse-AI's is named as it calls it there, so it's known for the same thing. */
internal fun fingerprintIntro(by: SoundBy?): String =
    "What the music you play most sounds like. Made once a day" + if (by == SoundBy.AUDIOMUSE) ", from AudioMuse-AI's sonic fingerprint." else "."

/** What Refresh says once [now] is made: it goes by your most played songs, so it's often as it was. */
internal fun fingerprintMadeAgain(before: FingerprintProfile, now: FingerprintProfile): String =
    if (now.copy(date = before.date, by = before.by) == before) "Up to date. It changes as your most played songs do." else "Made again from what you play most now"

/** "Around 122 BPM · mostly minor keys · 50 songs". */
internal fun fingerprintFacts(p: FingerprintProfile): String? = listOfNotNull(
    p.bpm?.let { "Around $it BPM" },
    p.scale?.let { "mostly $it keys" },
    p.songIds.size.takeIf { it > 0 }?.let { "$it songs" },
).joinToString(" · ").ifEmpty { null }
