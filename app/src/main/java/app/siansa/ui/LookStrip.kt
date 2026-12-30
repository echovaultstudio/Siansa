package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import app.siansa.data.HomeLook

/**
 * The card types of [looks] as small grey examples, to swipe through sideways, the [chosen] one ringed: in a row's cog and on
 * a card's own page. It opens at the chosen one, and runs to both edges of a page whose own margin is [margin].
 */
@Composable
internal fun LookStrip(chosen: HomeLook, margin: Dp, modifier: Modifier = Modifier, looks: List<HomeLook> = HomeLook.OFFERED, onPick: (HomeLook) -> Unit) {
    val state = rememberLazyListState(looks.indexOf(chosen).coerceAtLeast(0))
    // One chosen elsewhere (Reset, a page picked to pin), or at the edge, comes into sight.
    LaunchedEffect(chosen) {
        val at = looks.indexOf(chosen)
        val seen = state.layoutInfo
        val whole = seen.visibleItemsInfo.any { it.index == at && it.offset >= seen.viewportStartOffset && it.offset + it.size <= seen.viewportEndOffset }
        if (at >= 0 && !whole && seen.visibleItemsInfo.isNotEmpty()) state.animateScrollToItem(at)
    }
    LazyRow(
        modifier.pastMargins(margin).tvFocusGroup().selectableGroup(), state,
        contentPadding = PaddingValues(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        items(looks, key = { it.id }) { look -> LookExample(look, look == chosen) { onPick(look) } }
    }
}

/** As wide as its page, whose margin ([margin]) it's in: what's swiped leaves at the edge, not a step before it. */
private fun Modifier.pastMargins(margin: Dp): Modifier = layout { measurable, constraints ->
    val past = margin.roundToPx()
    val wide = constraints.maxWidth + 2 * past
    val placed = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
    layout(constraints.maxWidth, constraints.constrainHeight(placed.height)) { placed.place(-past, 0) }
}

@Composable
private fun LookExample(look: HomeLook, on: Boolean, onPick: () -> Unit) {
    val shape = RoundedCornerShape(Corner.Card)
    Column(
        Modifier.width(EXAMPLE_WIDTH).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .selectable(selected = on, role = Role.RadioButton, onClick = onPick).focusRing(shape)
            .padding(Space.Small).testTag("homeLook-${look.id}"),
        verticalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        // Only to look at: TalkBack reads its name and what it is.
        Box(Modifier.fillMaxWidth().height(EXAMPLE_HEIGHT).clearAndSetSemantics {}, contentAlignment = Alignment.Center) { Example(look) }
        Text(look.label, Modifier.semantics { contentDescription = "${look.label}. ${look.hint}" }, style = TextStyles.Small.medium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

/** A few of the row's cards as [look] lays them out. */
@Composable
private fun Example(look: HomeLook) {
    when (look) {
        // One big card with the next things' lines under it.
        HomeLook.BANNER -> Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Picture(Modifier.fillMaxWidth().weight(1f))
            repeat(2) { ExampleLine() }
        }
        HomeLook.TILES -> Beside {
            for (at in 0..2) Column(Modifier.weight(if (at < 2) 1f else 0.4f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Picture(Modifier.fillMaxWidth().height(TILE))
                Words()
            }
        }
        HomeLook.CAROUSEL -> Beside {
            Picture(Modifier.weight(1f).fillMaxHeight(0.6f))
            Picture(Modifier.weight(2.6f).fillMaxHeight(0.95f))
            Picture(Modifier.weight(1f).fillMaxHeight(0.6f))
        }
        // Tall cards, and the next one past the edge.
        HomeLook.STORIES -> Beside {
            Picture(Modifier.weight(1f).fillMaxHeight())
            Picture(Modifier.weight(1f).fillMaxHeight())
            Picture(Modifier.weight(0.35f).fillMaxHeight())
        }
        // One big card with its words on its own colour, and the next one peeking in.
        HomeLook.SPOTLIGHT -> Beside {
            Boxed(Modifier.weight(5f).fillMaxHeight()) {
                Picture(Modifier.fillMaxWidth().weight(1f))
                Words(Modifier.padding(Space.Small))
            }
            Picture(Modifier.weight(0.6f).fillMaxHeight())
        }
        // A picture with its words beside it.
        HomeLook.WIDE -> Beside {
            Row(Modifier.weight(6f).height(TILE).clip(RoundedCornerShape(Corner.Piece)).background(boxInk()), verticalAlignment = Alignment.CenterVertically) {
                Picture(Modifier.fillMaxHeight().aspectRatio(1f))
                Words(Modifier.padding(Space.Small))
            }
            Picture(Modifier.weight(0.5f).height(TILE))
        }
        HomeLook.COVER_GRID -> Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            repeat(2) { Beside(Modifier.weight(1f)) { repeat(3) { Picture(Modifier.weight(1f).fillMaxHeight()) } } }
        }
        HomeLook.LIST -> Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) { repeat(4) { ExampleLine() } }
        // Material's multi-browse carousel: a large one, a medium one and a small one.
        HomeLook.BROWSE -> Beside {
            Picture(Modifier.weight(3f).fillMaxHeight(0.9f))
            Picture(Modifier.weight(1.5f).fillMaxHeight(0.9f))
            Picture(Modifier.weight(0.6f).fillMaxHeight(0.9f))
        }
        // Its uncontained one: squares of one size, the last one cut at the edge.
        HomeLook.STRIP -> Beside {
            Picture(Modifier.weight(1f).height(TILE))
            Picture(Modifier.weight(1f).height(TILE))
            Picture(Modifier.weight(0.4f).height(TILE))
        }
        // Its centred one: a large one, and slivers of the ones beside it.
        HomeLook.CENTRE -> Beside {
            Picture(Modifier.weight(0.4f).fillMaxHeight(0.9f))
            Picture(Modifier.weight(3f).fillMaxHeight(0.9f))
            Picture(Modifier.weight(0.4f).fillMaxHeight(0.9f))
        }
        // Its start-aligned one: one large one from the edge, and a sliver of the next.
        HomeLook.LEAD -> Beside {
            Picture(Modifier.weight(3.4f).fillMaxHeight(0.9f))
            Picture(Modifier.weight(0.4f).fillMaxHeight(0.9f))
        }
        // Its card: a picture with its words under it, on a card of its own.
        HomeLook.PLAIN -> Beside {
            repeat(2) { Boxed(Modifier.weight(1f)) {
                Picture(Modifier.fillMaxWidth().height(TILE))
                Words(Modifier.padding(Space.Tight))
            } }
        }
        // Small tiles two a row, each with its picture at its start.
        else -> Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            repeat(3) { Beside {
                repeat(2) { Row(Modifier.weight(1f).height(SMALL_TILE).clip(RoundedCornerShape(Corner.Piece)).background(boxInk()), verticalAlignment = Alignment.CenterVertically) {
                    Picture(Modifier.fillMaxHeight().aspectRatio(1f))
                    Bar(1f, Modifier.padding(horizontal = Space.Tight))
                } }
            } }
        }
    }
}

@Composable
private fun Beside(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Tight), verticalAlignment = Alignment.CenterVertically, content = content)

@Composable
private fun Boxed(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.clip(RoundedCornerShape(Corner.Piece)).background(boxInk()), content = content)

@Composable
private fun boxInk(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

/** A thing in a list: its picture, and its name and its line beside it. */
@Composable
private fun ExampleLine() = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalAlignment = Alignment.CenterVertically) {
    Picture(Modifier.height(LINE).aspectRatio(1f))
    Words()
}

/** A name and the line under it, as two bars. */
@Composable
private fun Words(modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
    Bar(0.8f)
    Bar(0.5f, faint = true)
}

@Composable
private fun Bar(share: Float, modifier: Modifier = Modifier, faint: Boolean = false) =
    Box(modifier.fillMaxWidth(share).height(BAR).clip(Corner.Round).background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (faint) 0.25f else 0.55f)))

/** A picture's place, in grey: no cover is read for an example. */
@Composable
private fun Picture(modifier: Modifier) = Box(modifier.clip(RoundedCornerShape(Corner.Piece)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = PICTURE_INK)))

private const val PICTURE_INK = 0.38f
private val EXAMPLE_WIDTH = 148.dp
private val EXAMPLE_HEIGHT = 100.dp
private val TILE = 60.dp
private val SMALL_TILE = 28.dp
private val LINE = 22.dp
private val BAR = 4.dp
