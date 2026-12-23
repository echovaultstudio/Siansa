package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.data.HomeLook
import app.siansa.mix.CoverRow
import app.siansa.mix.CoverRows

/**
 * A row as a list ([HomeLook.LIST]): read before you choose. A pane of up to [CoverRows.PER_COLUMN] lines, each a
 * small picture, its name and its line in full, and a quiet Play; with more than one pane the next one shows its edge, to
 * swipe to. The [title] opens the whole row ([open]).
 */
@Composable
internal fun ListShelf(title: String, actions: List<CoverRowAction>, open: () -> Unit) {
    val panes = CoverRows.panes(actions)
    if (panes.isEmpty()) return
    Column(Modifier.testTag("homeLookList")) {
        if (LocalSectionTitleShown.current) SectionTitle(title, Modifier.clickable(onClickLabel = "Show all", onClick = open)) else SectionTitle(title)
        val state = rememberLazyListState()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = if (panes.size > 1) maxWidth - PANE_PEEK else maxWidth - Space.Page * 2
            val most = panes.first().size
            LazyRow(
                state = state,
                contentPadding = PaddingValues(horizontal = Space.Page),
                horizontalArrangement = Arrangement.spacedBy(Space.Small),
                flingBehavior = rememberSnapFlingBehavior(state),
            ) {
                items(panes.size) { i ->
                    ListPane(panes[i], actions, most, Modifier.width(wide))
                }
            }
        }
    }
}

/** One pane of a [ListShelf]: [lines] of the list's [all], as tall as a pane of [most]. */
@Composable
internal fun ListPane(lines: List<CoverRowAction>, all: List<CoverRowAction>, most: Int, modifier: Modifier) {
    val lead = paneLead(lines, all)
    val paint = cardPaint(lead.row.colors?.let { Color(it.first) to Color(it.second) } ?: tileColors(lead.row.title), lead.seen, lead.songIds)
    // A pane with a line fewer is as tall as the others, so the next one's edge matches.
    val tall = listLineHeight() * most + LINE_RULE * (most - 1) + Space.Tight * 2
    CompositionLocalProvider(LocalContentColor provides paint.text) {
        Column(
            modifier.heightIn(min = tall).clip(glassCardShape).cardFill(paint, glassCardShape)
                .testTag("listPane").padding(horizontal = Space.Medium, vertical = Space.Tight),
        ) {
            lines.forEachIndexed { at, action ->
                if (at > 0) HorizontalDivider(thickness = LINE_RULE, color = paint.text.copy(alpha = PANE_RULE))
                ListLine(action, paint)
            }
            // Its last line is closed too where the pane goes on under it.
            if (lines.size < most) HorizontalDivider(thickness = LINE_RULE, color = paint.text.copy(alpha = PANE_RULE))
        }
    }
}

/**
 * The line whose colour a [pane] is in: its first one with a colour. A black and white cover has none to give, and a whole
 * pane in its grey looks switched off beside the others, so the next line's is taken; with none in the pane, the first
 * near the top of the list ([all], as many as [LOOKED_THROUGH]). It's grey when all of those are.
 */
@Composable
internal fun paneLead(pane: List<CoverRowAction>, all: List<CoverRowAction>): CoverRowAction =
    firstInColour(pane.asSequence() + all.asSequence().take(LOOKED_THROUGH)) { line -> key(line.row.key) { hasColour(line) } } ?: pane.first()

/** The first of [lines] that is [coloured]; null when none is, or when one before it isn't known yet, so a pane changes colour once at most. */
internal inline fun <T> firstInColour(lines: Sequence<T>, coloured: (T) -> Boolean?): T? {
    for (line in lines) when (coloured(line)) {
        true -> return line
        null -> return null
        false -> Unit
    }
    return null
}

/** Whether a line has a colour to give its pane: its songs' mood, its cover's or its own two; null while its cover is being read. */
@Composable
private fun hasColour(action: CoverRowAction): Boolean? {
    val own = action.row.colors?.let { Color(it.first) to Color(it.second) }
    val seen = action.seen
    if (chosenMood(action.songIds, own ?: tileColors(action.row.title), pictured = seen != null) != null) return true
    if (seen == null) return own != null && !CoverPaint.isGrey(own.first)
    val main = rememberCardTones(seen)?.main ?: return null
    return main != Color.Unspecified && !CoverPaint.isGrey(main)
}

/** One line of a [ListShelf]: a tap opens it, held it does its other thing or shows its menu, ▶ plays it. */
@Composable
private fun ListLine(action: CoverRowAction, paint: CardPaint) {
    var menu by remember { mutableStateOf(false) }
    val row = action.row
    val held = action.hold ?: if (action.menu.isNotEmpty()) ({ menu = true }) else null
    Row(
        Modifier.fillMaxWidth().height(listLineHeight())
            .holdClickable(onClickLabel = "Open ${row.title}", onLongClickLabel = if (action.hold == null && held != null) "More" else null, onLongClick = held, onClick = action.open)
            .testTag("listLine"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // How far along it is runs on the cover's foot, inside its rounded corners.
        Box(Modifier.size(LINE_COVER).then(if (row.progress != null) Modifier.clip(RoundedCornerShape(Corner.Piece)) else Modifier)) {
            val art = action.art
            if (art != null) art(Modifier.fillMaxSize()) else LineCover(row)
            row.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth(), track = Color.Black.copy(alpha = 0.45f)) }
        }
        // Up to Play, whose touch area is the gap between them.
        Column(Modifier.weight(1f).padding(start = Space.Medium)) {
            Text(row.title, style = lineName(), color = paint.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = listOf(row.small, row.meta).filter { it.isNotBlank() }.joinToString(" · ")
            if (line.isNotBlank() && LocalCardLines.current) {
                Text(keepParts(line), style = TextStyles.Small, color = paint.faint, maxLines = LINE_WORDS, overflow = TextOverflow.Ellipsis)
            }
        }
        action.play?.let { play -> QuietPlay(action.playing, row.title, Modifier.testTag("listLinePlay"), onClick = play) }
        if (action.menu.isNotEmpty()) DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            action.menu.forEach { (label, run) -> DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; run() }) }
        }
    }
}

/** A line's cover; where there's none, its colours (a radio, a genre) or the theme's grey. */
@Composable
private fun LineCover(row: CoverRow) {
    val shape = if (row.round) CircleShape else RoundedCornerShape(Corner.Piece)
    val colors = row.colors
    when {
        row.cover != null -> LocalCoverDraw.current(row.cover, TINY_PICTURE, Modifier.fillMaxSize(), shape, null)
        colors != null -> Box(Modifier.fillMaxSize().clip(shape).background(Brush.linearGradient(listOf(Color(colors.first), Color(colors.second)))))
        else -> Box(Modifier.fillMaxSize().clip(shape).background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

@Composable
private fun lineName(): TextStyle = TextStyles.Detail.copy(fontWeight = FontWeight.SemiBold)

/** Every line as tall as the longest can be at the phone's font size, so all the panes are one height. */
@Composable
private fun listLineHeight(): Dp {
    val name = lineName()
    val line = TextStyles.Small
    return with(LocalDensity.current) { maxOf(LINE_COVER, name.lineHeight.toDp() + line.lineHeight.toDp() * LINE_WORDS) + Space.Small * 2 }
}

private val LINE_COVER = 48.dp
private const val LINE_WORDS = 2
private val LINE_RULE = 1.dp
private const val PANE_RULE = 0.14f
/** How many covers at the top of a list may give a grey pane its colour: a long list isn't read through for it. */
private const val LOOKED_THROUGH = 8
/** What a pane leaves of the page: its margin, a gap, and the next pane's pictures. */
private val PANE_PEEK = 56.dp // spacing: exact
