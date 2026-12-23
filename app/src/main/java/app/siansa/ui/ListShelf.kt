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
 * A row as a list ([HomeLook.LIST]): read before you choose. A pane of [CoverRows.PER_COLUMN] lines, each a small
 * picture, its name and its line in full, and a quiet Play; with more than one pane the next one shows its edge, to
 * swipe to. The [title] opens the whole row ([open]).
 */
@Composable
internal fun ListShelf(title: String, actions: List<CoverRowAction>, open: () -> Unit) {
    val panes = actions.chunked(CoverRows.PER_COLUMN)
    if (panes.isEmpty()) return
    Column(Modifier.testTag("homeLookList")) {
        if (LocalSectionTitleShown.current) SectionTitle(title, Modifier.clickable(onClickLabel = "Show all", onClick = open)) else SectionTitle(title)
        val state = rememberLazyListState()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = if (panes.size > 1) maxWidth - PANE_PEEK else maxWidth - Space.Page * 2
            // A last pane with fewer lines is as tall as the others, so the next one's edge matches.
            val tall = if (panes.size > 1) listLineHeight() * CoverRows.PER_COLUMN + LINE_RULE * (CoverRows.PER_COLUMN - 1) + Space.Tight * 2 else 0.dp
            LazyRow(
                state = state,
                contentPadding = PaddingValues(horizontal = Space.Page),
                horizontalArrangement = Arrangement.spacedBy(Space.Small),
                flingBehavior = rememberSnapFlingBehavior(state),
            ) {
                items(panes.size) { i ->
                    // A pane is in its first picture's colour, as every card is in its own.
                    val lead = panes[i].first()
                    val paint = cardPaint(lead.row.colors?.let { Color(it.first) to Color(it.second) } ?: tileColors(lead.row.title), lead.seen, lead.songIds)
                    CompositionLocalProvider(LocalContentColor provides paint.text) {
                        Column(
                            Modifier.width(wide).heightIn(min = tall).clip(glassCardShape).cardFill(paint, glassCardShape)
                                .testTag("listPane").padding(horizontal = Space.Medium, vertical = Space.Tight),
                        ) {
                            panes[i].forEachIndexed { at, action ->
                                if (at > 0) HorizontalDivider(thickness = LINE_RULE, color = paint.text.copy(alpha = 0.14f))
                                ListLine(action, paint)
                            }
                        }
                    }
                }
            }
        }
    }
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
        Box(Modifier.size(LINE_COVER)) {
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
/** What a pane leaves of the page: its margin, a gap, and the next pane's pictures. */
private val PANE_PEEK = 56.dp // spacing: exact
