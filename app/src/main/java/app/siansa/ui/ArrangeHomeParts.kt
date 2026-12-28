package app.siansa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import app.siansa.data.AppSettings
import kotlin.math.roundToInt

/** A grid's columns and rows (#1263), each with − and +: two or three columns, which leave room for the names, and one to six rows. */
@Composable
internal fun CoverGridSteppers(size: app.siansa.data.CoverGridSize, modifier: Modifier = Modifier, onChange: (app.siansa.data.CoverGridSize) -> Unit) {
    Column(modifier.testTag("coverGridSize")) {
        GridStepper("Columns", size.columns, app.siansa.data.CoverGridSize.PHONE_COLUMNS, "coverGridColumns") { onChange(size.copy(columns = it)) }
        GridStepper("Rows", size.rows, app.siansa.data.CoverGridSize.ROWS, "coverGridRows") { onChange(size.copy(rows = it)) }
        Text("${size.count} covers.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GridStepper(label: String, value: Int, range: IntRange, tag: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = TextStyles.Body, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange(value - 1) }, enabled = value > range.first, modifier = Modifier.testTag("$tag-less")) {
            Icon(Icons.Rounded.Remove, contentDescription = "Fewer ${label.lowercase()}")
        }
        Text("$value", style = TextStyles.Heading, modifier = Modifier.testTag(tag))
        IconButton(onClick = { onChange(value + 1) }, enabled = value < range.last, modifier = Modifier.testTag("$tag-more")) {
            Icon(Icons.Rounded.Add, contentDescription = "More ${label.lowercase()}")
        }
    }
}

/**
 * The cards Arrange Home's Create a card makes; [id] is what the card editor starts from. A
 * Shortcuts card of your own (a second grid of pins) was one of them and is left out for the time being.
 */
enum class NewCard(val id: String, val label: String, val hint: String) {
    SONGS("new", "Songs or albums", "By rules like a genre, years or a record label, by a sound, or from a favourite radio"),
    BEATS("beats", "Siansa Beats mixes", "The mixes you pick, new as Siansa Beats makes them"),
    LIBRARY("library", "Something from your library", "A playlist, an album, an artist or your favourites");

    /** Where it's made: a page to pick from for what's in your library, else the card's own page. */
    val route: String get() = if (this == LIBRARY) PICK_ROUTE else "settings/cards/edit/$id"

    companion object {
        const val PICK_ROUTE = "settings/cards/pick"
    }
}

/** Which card to create: each kind with a line on what it is. A new card gets a row of its own on Home. */
@Composable
internal fun CreateCardDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create a card") },
        text = {
            Column(Modifier.testTag("createCardKinds")) {
                NewCard.entries.forEach { kind ->
                    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Create a ${kind.label} card") { onPick(kind.id) }.padding(vertical = Space.Small).testTag("createCard-${kind.id}")) {
                        Text(kind.label, style = TextStyles.Body, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text(kind.hint, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("It gets a row of its own on Home.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Space.Small))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** What a row taken off Home is, and what's said about it before it goes ([words], with its name). */
internal enum class TakeOff(val words: (String) -> String) {
    /** The card of a pinned page. */
    PAGE({ "Only the card of \"$it\" goes, with its look. It stays in your library, and you can pin it again." }),

    /** A card made here: by rules, by a sound, of Siansa Beats' mixes. */
    CARD({ "\"$it\" is your own card: it's deleted, with its rules and its look. Your music stays as it is." }),

    /** A part of the Portal, pinned there. */
    PORTAL({ "\"$it\" stays on the Portal. Tap its pin there to put it back." }),
}

/** Asks before the row called [name] goes off Home. */
@Composable
internal fun TakeOffHomeDialog(name: String, what: TakeOff, onDismiss: () -> Unit, onTakeOff: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Take it off Home?") },
        text = { Text(what.words(name)) },
        confirmButton = { TextButton(onClick = { onDismiss(); onTakeOff() }, modifier = Modifier.testTag("takeOffHome")) { Text("Take off") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep") } },
    )
}

/** A small capital label over a part of the sheet ("CARDS"), with a quiet note after it when given. */
@Composable
internal fun SheetLabel(text: String, note: String? = null) {
    Row(Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Page, bottom = Space.Small), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = TextStyles.Small.medium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em))
        if (note != null) Text(" · $note", style = TextStyles.Small.medium, color = MaterialTheme.colorScheme.outline)
    }
}

/** A hairline along the top of a row in a grouped list. */
@Composable
internal fun Modifier.hairlineAbove(): Modifier {
    val colour = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    return drawBehind { drawLine(colour, Offset.Zero, Offset(size.width, 0f), 1f) }  // spacing: exact (a hairline)
}

/**
 * One slider for the gaps between Home's sections (#554): five steps of the spacing scale, from tight to airy, so
 * every gap on Home grows or shrinks together.
 */
@Composable
internal fun SpacingRow(gap: Int, onChange: (Int) -> Unit) =
    SheetSlider("Spacing", gap, 0..AppSettings.HOME_GAP_MAX, "homeSpacing", HOME_GAP_LABELS, ::homeGapLabel, Modifier.padding(horizontal = Space.Page), onChange = onChange)

/**
 * A slider on one line of a sheet: its [name], the slider in steps of [step], and where it's at in words ([label]). The
 * words have the room of the longest of [longest] at the phone's font size, on one line (issue #694), so the slider
 * keeps its length as they change. Tagged [tag], with "[tag]Slider" and "[tag]Label" inside. [onChange] as it moves,
 * [onDone] when the finger lets go.
 */
@Composable
internal fun SheetSlider(
    name: String, value: Int, range: IntRange, tag: String, longest: List<String>, label: (Int) -> String, modifier: Modifier = Modifier,
    step: Int = 1, onDone: () -> Unit = {}, onChange: (Int) -> Unit,
) {
    val style = TextStyles.Detail
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val labelWidth = androidx.compose.runtime.remember(style, density, longest) {
        with(density) { longest.maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp() }
    }
    val places = (range.last - range.first) / step
    fun place(at: Float): Int = range.first + ((at - range.first) / step).roundToInt() * step
    Row(modifier.fillMaxWidth().testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = TextStyles.Body)
        Spacer(Modifier.width(Space.Page))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(place(it)) },
            onValueChangeFinished = onDone,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            // A dot for each place only while they're few.
            steps = if (places <= SLIDER_MOST_TICKS) places - 1 else 0,
            colors = sliderColours(),
            modifier = Modifier.weight(1f).focusRing(MaterialTheme.shapes.small)
                .tvSliderKeys(value.toFloat(), range.first.toFloat()..range.last.toFloat(), step.toFloat(), onStep = { onChange(place(it)) }, onDone = onDone)
                .testTag("${tag}Slider").semantics { contentDescription = name; stateDescription = label(value) },
        )
        Spacer(Modifier.width(Space.Page))
        Text(
            label(value),
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(labelWidth).testTag("${tag}Label"),
        )
    }
}
