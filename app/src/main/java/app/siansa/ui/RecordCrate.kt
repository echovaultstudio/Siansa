package app.siansa.ui

import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/**
 * One record in a [RecordCrate]: its sleeve shows up to four of its songs' covers, and its [name] and [caption] show
 * under the crate while it's the one in front.
 */
@Immutable
data class CrateRecord(
    val key: String,
    val name: String,
    val caption: String,
    val covers: List<String?>,
    val songs: List<app.siansa.data.Song>,
    val onOpen: () -> Unit,
    /** The sleeve's colours where there's no cover; the key's own when not given. */
    val colors: Pair<Color, Color>? = null,
    /** An artist: its photo is round on the sleeve (issue #1355). */
    val round: Boolean = false,
    /** The cover Siansa Beats drew for it (a mix of its own, 0.85): the Siansa Beats look shows it. */
    val own: String? = null,
    /** Plays it straight away, when it can be (a mix): a tap does it with Play on tap on. */
    val onPlay: (() -> Unit)? = null,
    /** Held: with Play on tap on, what a tap would otherwise do, open it. */
    val onHold: (() -> Unit)? = null,
) {
    /** As a tap does it: played straight away when [plays] and it can be, held it opens; else as it is. */
    fun tapped(plays: Boolean): CrateRecord = if (plays && onPlay != null) copy(onOpen = onPlay, onHold = onOpen) else this
}

/**
 * Mixes as sleeves to flick through (then no record peeking out and smooth swiping; then, from a video of it: the ones not in
 * front more blurred, no dots, and no sleeves sliding over each other as they pass). A flat row with a gap between
 * the sleeves, so none ever overlaps another: the one in front is sharp and full size; the ones beside it are a little
 * smaller, blurred and dimmed, all three following the finger on one eased curve. A flick passes a few sleeves at most
 * and settles on a soft spring without bouncing. Tap the front one to open it.
 *
 * Its name and a short line on what's in it show in one place, never twice (a choice under the
 * row's cog): under the row, fading out as a sleeve leaves the front and in as the next arrives, or [namesOnCover]
 * on each sleeve, over a soft fade at its foot, so the neighbours carry theirs too. Long names keep whole words, a
 * size smaller before a word would be cut; a line that still doesn't fit ends with "…".
 */
@Composable
fun RecordCrate(
    records: List<CrateRecord>,
    modifier: Modifier = Modifier,
    // Where it opens: the second, so there's one on each side, unless there are only two.
    startAt: Int = if (records.size >= 3) 1 else 0,
    namesOnCover: Boolean = LocalCrateNamesOnCover.current,
) {
    // Without their lines when the row hides them.
    // Play on tap: a tap plays a mix, held it opens.
    val lines = LocalCardLines.current
    val tapPlays = LocalTapPlays.current
    @Suppress("NAME_SHADOWING")
    val records = remember(records, lines, tapPlays) {
        records.map { it.tapped(tapPlays).let { r -> if (lines) r else r.copy(caption = "") } }
    }
    if (records.isEmpty()) return
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Endless:
    // past the last sleeve comes the first again, either way.
    val pager = rememberPagerState(initialPage = crateStart(records.size, startAt.coerceIn(0, records.lastIndex))) { cratePages(records.size) }
    Column(modifier.fillMaxWidth().testTag("recordCrate"), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // A sleeve a little over half the width, so the neighbours show on both sides; never huge on a tablet.
            val sleeve = min(maxWidth.value * SLEEVE, SLEEVE_MOST).dp
            val side = ((maxWidth - sleeve) / 2).coerceAtLeast(0.dp)
            HorizontalPager(
                state = pager,
                pageSize = PageSize.Fixed(sleeve),
                pageSpacing = Space.Medium,
                contentPadding = PaddingValues(horizontal = side), // spacing: exact (the front sleeve in the middle)
                beyondViewportPageCount = 2,
                // A flick passes a few sleeves at most and settles softly, never with a jolt or a bounce.
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pager,
                    pagerSnapDistance = PagerSnapDistance.atMost(3),
                    snapAnimationSpec = Motion.drag(),
                ),
                modifier = Modifier.fillMaxWidth().height(sleeve),
            ) { page ->
                val record = records[crateRecord(page, records.size)]
                Sleeve(
                    record,
                    namesOnCover,
                    Modifier
                        .size(sleeve)
                        .graphicsLayer {
                            // How far this sleeve is from the front, eased: 0 in front, 1 beside it and beyond.
                            val off = abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceAtMost(1f)
                            val away = Motion.Standard.transform(off)
                            val shrink = 1f - AWAY_SHRINK * away
                            scaleX = shrink
                            scaleY = shrink
                            alpha = 1f - AWAY_DIM * away
                            // Blurred beside the front (Android 12 and later; before that they're only dimmed).
                            val blur = AWAY_BLUR.toPx() * away
                            renderEffect = if (blur >= 0.5f) BlurEffect(blur, blur, TileMode.Decal) else null
                        }
                        .holdClickable(onClickLabel = "Open ${record.name}", onLongClick = record.onHold) { if (page == pager.currentPage) record.onOpen() else scope.launch { pager.animateScrollToPage(page) } }
                        .semantics { contentDescription = record.name },
                )
            }
        }
        // The front sleeve's name and line: gone halfway between two sleeves, back as the next settles in front.
        // A cover with its name written on it by Siansa Beats has only its line here.
        val record = records[crateRecord(pager.currentPage, records.size)]
        val written = namesOnCover && beatsNames(record.own)
        if (!namesOnCover || (written && record.caption.isNotBlank())) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = (1f - 2f * abs(pager.currentPageOffsetFraction)).coerceIn(0f, 1f) }
                    .holdClickable(onLongClick = record.onHold, onClick = record.onOpen)
                    .padding(horizontal = Space.Page),
                verticalArrangement = Arrangement.spacedBy(Space.Tight),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // In the middle, under the sleeve they belong to.
                if (!written) WholeWordsText(record.name, TextStyles.Title.copy(fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center),
                    Modifier.testTag("crateName"), maxLines = 2)
                if (record.caption.isNotBlank()) {
                    Text(record.caption, style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("crateCaption"))
                }
            }
        }
    }
}

/**
 * An endless carousel is its sleeves many times over, opened in the middle: flicking either way, the first follows
 * the last. With fewer than three there's nothing to come round to (the same sleeve would show on both sides).
 */
internal const val CRATE_ROUNDS = 400

/** How many pages a carousel of [count] sleeves has. */
internal fun cratePages(count: Int): Int = if (count >= 3) count * CRATE_ROUNDS else count

/** The page it opens on, to show sleeve [startAt]: in the middle round, so there's as far to go either way. */
internal fun crateStart(count: Int, startAt: Int): Int = if (count >= 3) count * (CRATE_ROUNDS / 2) + startAt else startAt

/** Which sleeve page [page] shows. */
internal fun crateRecord(page: Int, count: Int): Int = if (count <= 0) 0 else page.mod(count)

/** The size of the tiles of the row being drawn (Arrange Home). */
val LocalCrateSize = androidx.compose.runtime.compositionLocalOf { app.siansa.data.CrateSize.BIG }

/** The front sleeve's part of the width and the most it takes, and how its neighbours step back. */
private const val SLEEVE = 0.62f
private const val SLEEVE_MOST = 280f
private const val AWAY_SHRINK = 0.12f
private const val AWAY_DIM = 0.3f
private val AWAY_BLUR = 3.dp

/** Whether the carousel of the row being drawn puts each name on its cover (Arrange Home). */
val LocalCrateNamesOnCover = androidx.compose.runtime.compositionLocalOf { false }

/**
 * A sleeve: four covers in a square (one when there's one), the mix's colours behind (none where the row has no
 * colour). With [nameOnIt], its name and
 * line over a fade at its foot: clear for most of the cover, deepening smoothly to near black under the words, so
 * they read on any cover and the fade never shows a hard edge.
 */
@Composable
private fun Sleeve(record: CrateRecord, nameOnIt: Boolean, modifier: Modifier) {
    val colors = remember(record.key, record.colors) { record.colors ?: tileColors(record.key) }
    val shape = RoundedCornerShape(CRATE_CORNER)
    // With no colour there's none behind the covers either: a name on them has the page under it, not the sleeve's.
    val plain = LocalPictureColours.current == app.siansa.data.PictureColours.NONE
    Box(
        modifier
            .clip(shape)
            .then(if (plain) Modifier else Modifier.background(Brush.linearGradient(listOf(colors.first, colors.second))))
            .testTag("crateSleeve"),
    ) {
        val ids = remember(record.songs) { record.songs.map { it.id } }
        CardPicture(record.covers, null, colors, record.name, Modifier.fillMaxSize(), RectangleShape, 600, nameOver = nameOnIt, songIds = ids,
            // Names under the row: none on the sleeve then.
            names = if (nameOnIt) null else false,
            artists = remember(record.songs) { artistLine(record.songs) }, round = record.round, own = record.own) { paint ->
            if (!nameOnIt) return@CardPicture
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    // Its own deep shade, easing in (not a grey-black fade with a line).
                    .nameFoot(paint, Space.Large)
                    .padding(start = Space.Medium, end = Space.Medium, top = Space.Large, bottom = Space.Medium)
                    .testTag("crateOnCover"),
                verticalArrangement = Arrangement.spacedBy(Space.Tight),
            ) {
                // White words have a shadow; where the cover goes out into the page they're in the theme's ink, without one.
                val ink = nameInk()
                val shadow = CRATE_SHADOW.takeIf { ink == Color.White }
                WholeWordsText(record.name, TextStyles.Heading.copy(fontWeight = FontWeight.ExtraBold, shadow = shadow),
                    color = ink, maxLines = 2)
                if (record.caption.isNotBlank()) {
                    Text(record.caption, style = TextStyles.Small.copy(shadow = shadow), color = ink.copy(alpha = 0.82f),
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// A soft shadow under the words on a cover, for the odd light cover the fade doesn't darken enough.
private val CRATE_SHADOW = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f)

private val CRATE_CORNER: androidx.compose.ui.unit.Dp @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = Corner.Piece