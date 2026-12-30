package app.siansa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.HomeLook

/*
 * The parts of a row's settings sheet (as in the mockup): a few
 * named parts, a switch for what's on or off, and one line for each choice with what's chosen on it, which opens its
 * options under it.
 */

/** A part's heading: SHOW, LOOK, CARDS. */
@Composable
internal fun SheetPart(title: String) {
    Text(
        title.uppercase(),
        Modifier.padding(top = Space.Page, bottom = Space.Tight),
        style = TextStyles.Small.medium.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp)),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A switch on its line: what it is, a few words on it, and the switch. Where the row's card type settles it, [fixed] says
 * how: in place of the note, the line quiet and the switch off, with nothing to press.
 */
@Composable
internal fun SwitchLine(title: String, note: String, checked: Boolean, tag: String, fixed: String? = null, onChange: (Boolean) -> Unit) {
    val works = fixed == null
    Row(
        Modifier.fillMaxWidth().heightIn(min = SHEET_LINE).clickable(enabled = works, role = Role.Switch) { onChange(!checked) }.testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyles.Body, color = lineInk(works))
            val under = fixed ?: note
            if (under.isNotEmpty()) Text(under, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(Space.Medium))
        SiansaSwitch(checked = checked && works, onCheckedChange = onChange, modifier = Modifier.testTag("${tag}Switch"), enabled = works)
    }
}

/** A line's own words: quiet on one that has nothing to choose. */
@Composable
private fun lineInk(works: Boolean): Color = if (works) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = FIXED_INK)

/**
 * A choice on its line: what it is and what's chosen; a tap opens its options under it ([open]), another closes them.
 * Where the row's card type settles it, [fixed] says how in place of the value, the line quiet, with nothing to press.
 */
@Composable
internal fun ValueLine(
    title: String, value: String, open: Boolean, tag: String, swatch: (@Composable () -> Unit)? = null, fixed: String? = null, onClick: () -> Unit,
) {
    val works = fixed == null
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The title whole, up to most of the line, and the value in what's left at the right edge, cut short when it's
        // long (a card's name, its contents): a long value used to take the line, leaving the title and the arrow no
        // room in large text.
        val titleMost = maxWidth * VALUE_LINE_TITLE
        Row(
            Modifier.fillMaxWidth().heightIn(min = SHEET_LINE)
                .clickable(enabled = works, onClickLabel = if (open) "Close $title" else "Choose $title", onClick = onClick)
                .focusRing(MaterialTheme.shapes.small).testTag(tag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.widthIn(max = titleMost), style = TextStyles.Body, color = lineInk(works))
            Spacer(Modifier.width(Space.Medium))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (swatch != null && works) { swatch(); Spacer(Modifier.width(Space.Small)) }
                Text(
                    fixed ?: value,
                    style = TextStyles.Detail,
                    fontWeight = if (open && works) FontWeight.Bold else FontWeight.Normal,
                    color = if (open && works) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(Space.Tight))
            // Its place stays empty on a line with nothing to open, so every value ends at the same place.
            if (works) Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            else Spacer(Modifier.width(IconSize.Normal))
        }
    }
}

/** How much of a [ValueLine] its title may take: the rest is its value's. */
private const val VALUE_LINE_TITLE = 0.6f

/** How strong a line's title is where there's nothing to choose. */
private const val FIXED_INK = 0.55f

/** One of several choices as pills that wrap whole, where they're too many or too long for one bar ([SegmentBar]). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun <T> PillChoice(options: List<T>, chosen: T, label: (T) -> String, tag: (T) -> String, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        for (option in options) SiansaChip(selected = option == chosen, onClick = { onPick(option) }, label = { Text(label(option)) }, modifier = Modifier.testTag(tag(option)))
    }
}

/** The hairline between two lines of a part. */
@Composable
internal fun SheetRule() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/**
 * A few options in one bar, the chosen one filled: On its own, With the next three. The settings' own bar ([PickBar]),
 * so a row's sheet and a settings page pick the same way.
 */
@Composable
internal fun <T> SegmentBar(options: List<T>, chosen: T, label: (T) -> String, tag: (T) -> String, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    PickBar(chosen, options, label, tag, modifier, onPick)
}

/** Every look as a small card with a picture of it, three across; the chosen one ringed. */
@Composable
internal fun LookCards(chosen: HomeLook, modifier: Modifier = Modifier, onPick: (HomeLook) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        for (row in HomeLook.OFFERED.chunked(LOOKS_ACROSS)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                for (look in row) {
                    val on = look == chosen
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(Corner.Piece)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .border(BorderStroke(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent), RoundedCornerShape(Corner.Piece))
                            .clickable(role = Role.RadioButton, onClickLabel = look.hint) { onPick(look) }
                            .semantics { selected = on }.padding(Space.Small).testTag("homeLook-${look.id}"),
                        verticalArrangement = Arrangement.spacedBy(Space.Tight),
                    ) {
                        LookPicture(look, Modifier.fillMaxWidth().height(LOOK_PICTURE))
                        Text(look.label, style = TextStyles.Small.medium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
                repeat(LOOKS_ACROSS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A look in a few blocks, so its card says what it is before its name does. */
@Composable
private fun LookPicture(look: HomeLook, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val soft = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val block = RoundedCornerShape(Corner.Piece)
    Box(modifier.clip(RoundedCornerShape(Corner.Piece)).background(Brush.linearGradient(listOf(soft, Color.Transparent))).padding(Space.Tight), contentAlignment = Alignment.Center) {
        when (look) {
            // One big card with the next things' lines under it.
            HomeLook.BANNER -> Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Box(Modifier.fillMaxWidth().height(LOOK_BLOCK).clip(block).background(ink))
                Box(Modifier.fillMaxWidth().height(LOOK_LINE).clip(block).background(soft))
            }
            HomeLook.TILES -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                repeat(3) { Box(Modifier.weight(1f).height(LOOK_BLOCK).clip(block).background(ink)) }
            }
            HomeLook.CAROUSEL -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(LOOK_BLOCK_SMALL).clip(block).background(soft))
                Box(Modifier.weight(1.6f).height(LOOK_BLOCK_BIG).clip(block).background(ink))
                Box(Modifier.weight(1f).height(LOOK_BLOCK_SMALL).clip(block).background(soft))
            }
            // Tall cards, and the next one past the edge.
            HomeLook.STORIES -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                repeat(3) { Box(Modifier.width(LOOK_STORY).height(LOOK_TALL).clip(block).background(if (it < 2) ink else soft)) }
            }
            // One big card, and the next one peeking in.
            HomeLook.SPOTLIGHT -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Box(Modifier.width(LOOK_TALL).height(LOOK_TALL).clip(block).background(ink))
                Box(Modifier.width(LOOK_STORY).height(LOOK_TALL).clip(block).background(soft))
            }
            HomeLook.WIDE -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Box(Modifier.weight(3f).height(LOOK_BLOCK).clip(block).background(ink))
                Box(Modifier.weight(1f).height(LOOK_BLOCK).clip(block).background(soft))
            }
            HomeLook.COVER_GRID -> Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                repeat(2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                        repeat(3) { Box(Modifier.weight(1f).height(LOOK_BLOCK_SMALL).clip(block).background(ink)) }
                    }
                }
            }
            HomeLook.LIST -> Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                repeat(3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(LOOK_ROW).height(LOOK_ROW).clip(block).background(ink))
                        Box(Modifier.weight(1f).height(LOOK_LINE).clip(block).background(soft))
                    }
                }
            }
            // Material's multi-browse carousel: a large one, a medium one and a small one.
            HomeLook.BROWSE -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Box(Modifier.weight(3f).height(LOOK_BLOCK_BIG).clip(block).background(ink))
                Box(Modifier.weight(1.5f).height(LOOK_BLOCK_BIG).clip(block).background(ink))
                Box(Modifier.weight(0.6f).height(LOOK_BLOCK_BIG).clip(block).background(soft))
            }
            // Its uncontained one: squares of one size, the last one cut at the edge.
            HomeLook.STRIP -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                repeat(2) { Box(Modifier.weight(1f).height(LOOK_BLOCK).clip(block).background(ink)) }
                Box(Modifier.weight(0.5f).height(LOOK_BLOCK).clip(block).background(soft))
            }
            // Its centred one, as a row comes: one large one, and slivers of the ones beside it.
            HomeLook.CENTRE -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Box(Modifier.weight(3f).height(LOOK_BLOCK_BIG).clip(block).background(ink))
                repeat(2) { Box(Modifier.weight(0.4f).height(LOOK_BLOCK_BIG).clip(block).background(soft)) }
            }
            // Its start-aligned one: one large one from the edge, and a sliver of the next.
            HomeLook.LEAD -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Box(Modifier.weight(3.4f).height(LOOK_BLOCK_BIG).clip(block).background(ink))
                Box(Modifier.weight(0.4f).height(LOOK_BLOCK_BIG).clip(block).background(soft))
            }
            // Its card: a picture with its words under it, on a card of its own.
            HomeLook.PLAIN -> Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                repeat(2) {
                    Column(Modifier.weight(1f).clip(block).background(soft)) {
                        Box(Modifier.fillMaxWidth().height(LOOK_BLOCK).background(ink))
                        Box(Modifier.fillMaxWidth().height(LOOK_ROW))
                    }
                }
            }
            // Small tiles two a row, each with its picture at its start.
            else -> Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                repeat(2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                        repeat(2) {
                            Row(Modifier.weight(1f).height(LOOK_BLOCK_SMALL).clip(block).background(soft)) { Box(Modifier.width(LOOK_BLOCK_SMALL).height(LOOK_BLOCK_SMALL).background(ink)) }
                        }
                    }
                }
            }
        }
    }
}

private val SHEET_LINE = 52.dp
private const val LOOKS_ACROSS = 3
private val LOOK_PICTURE = 44.dp
private val LOOK_BLOCK = 24.dp
private val LOOK_BLOCK_BIG = 30.dp
private val LOOK_BLOCK_SMALL = 14.dp
/** Stories' and Spotlight's cards. */
private val LOOK_TALL = 36.dp
private val LOOK_STORY = 20.dp
private val LOOK_ROW = 8.dp
private val LOOK_LINE = 4.dp

/**
 * One of a few choices on a slider: a stop for each of [options], and under the slider each
 * one's [label], centred on its own stop (the first and last kept inside the edges), the chosen one in the accent
 * colour. A tap on a label picks it too. [onPick] is told as the thumb comes to a stop.
 *
 * With [onlyChosen], only the chosen one's name is shown, under its own stop: for choices with names longer than a number,
 * which don't fit beside each other.
 */
@Composable
internal fun <T> StopSlider(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    tag: (T) -> String,
    modifier: Modifier = Modifier,
    sliderTag: String = "stopSlider",
    onlyChosen: Boolean = false,
    onPick: (T) -> Unit,
) {
    if (options.size < 2) return
    val at = options.indexOf(selected).coerceAtLeast(0)
    Column(modifier.fillMaxWidth()) {
        androidx.compose.material3.Slider(
            value = at.toFloat(),
            onValueChange = { v -> stopFor(v, options.size).takeIf { it != at }?.let { onPick(options[it]) } },
            valueRange = 0f..(options.size - 1).toFloat(),
            steps = options.size - 2,
            // The part past the thumb is quiet, so where the thumb stands shows at a glance (the theme's own made the
            // whole track one colour).
            colors = sliderColours(),
            modifier = Modifier.fillMaxWidth().testTag(sliderTag),
        )
        androidx.compose.ui.layout.Layout(
            content = {
                (if (onlyChosen) listOf(options[at]) else options).forEach { option ->
                    val chosen = option == selected
                    Text(
                        label(option),
                        style = TextStyles.Detail.medium,
                        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                        color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = if (onlyChosen) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(STOP_LABEL_CORNER))
                            .selectable(selected = chosen, role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(option) }
                            .padding(horizontal = Space.Tight, vertical = Space.Tight)
                            .testTag(tag(option)),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("stopLabels"),
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            // Each label may be as wide as the gap between two stops, so a short one stays on one line at large text
            // too; only a longer one breaks on to two lines, centred.
            val each = androidx.compose.ui.unit.Constraints(maxWidth = if (onlyChosen) width else (width / (measurables.size - 1)).coerceAtLeast(1))
            val placed = measurables.map { it.measure(each) }
            val height = placed.maxOf { it.height }
            layout(width, height) {
                placed.forEachIndexed { i, p ->
                    // The one name shown stands under the chosen stop, as each of them does when all are shown.
                    p.placeRelative(stopLabelLeft(if (onlyChosen) at else i, options.size, width, p.width), 0)
                }
            }
        }
    }
}

/** The stop nearest [value] on a slider of [count] stops. */
internal fun stopFor(value: Float, count: Int): Int = kotlin.math.round(value).toInt().coerceIn(0, count - 1)

/**
 * Where the label of stop [index] of [count] starts in a row [width] wide, itself [own] wide: centred on its stop
 * (stops are evenly spread from edge to edge), and never past an edge.
 */
internal fun stopLabelLeft(index: Int, count: Int, width: Int, own: Int): Int {
    val centre = if (count <= 1) width / 2f else width * index / (count - 1).toFloat()
    return (centre - own / 2f).toInt().coerceIn(0, (width - own).coerceAtLeast(0))
}

private val STOP_LABEL_CORNER: androidx.compose.ui.unit.Dp @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = Corner.Piece