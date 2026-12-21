package app.siansa.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import app.siansa.data.CardLook
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Your listening's colour (issue #1347): each as a round swatch of the card's own fade, the chosen one ringed and
 * named in bold. A tap picks it at once; Done closes.
 */
@Composable
internal fun ListenColourDialog(chosen: app.siansa.data.ListenColour, onPick: (app.siansa.data.ListenColour) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your listening") },
        text = { ListenColourSwatches(chosen, onPick) },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("listenColourDone")) { Text("Done") } },
    )
}

/** What On this day's cog chooses besides its style; [moodKnown] says a service can hear the songs' moods. */
data class MemoryChoices(
    val of: MemoryOf = MemoryOf.ALBUMS, val picture: MemoryPicture = MemoryPicture.PHOTO, val mood: Boolean = false, val play: Boolean = true,
    val moodKnown: Boolean = true,
    /** There's a history to look back on ([OnThisDay.hasHistory]): without one the row is hidden, and the cog says why. */
    val history: Boolean = true,
    /** The row's title on Home, "On this day". */
    val title: Boolean = true,
    /** The cards hidden, by kind. */
    val hidden: Set<String> = emptySet(),
)

/**
 * On this day's cog: its three styles, each with a line on what it is; its pictures, a
 * photo or a collage, of its albums, its artists or both; its colour by mood; and Wide's Play button.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun MemoryStyleDialog(
    chosen: MemoryStyle,
    onPick: (MemoryStyle) -> Unit,
    look: MemoryChoices = MemoryChoices(),
    onLook: (MemoryChoices) -> Unit = {},
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("On this day") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!look.history) {
                    Text(OnThisDay.NEEDS, style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = Space.Small).testTag("memoryNeeds"))
                }
                Column(Modifier.selectableGroup().testTag("memoryStyles")) {
                    MemoryStyle.entries.forEach { style ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .selectable(style == chosen, role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(style) }
                                .testTag("memoryStyle-${style.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = style == chosen, onClick = null)
                            Column(Modifier.padding(start = Space.Medium)) {
                                Text(style.label, style = TextStyles.Body, fontWeight = if (style == chosen) FontWeight.Bold else FontWeight.Normal)
                                Text(style.blurb, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                // Which cards it has: each on or off; the last one on stays.
                Text("Cards", style = TextStyles.Body, modifier = Modifier.padding(top = Space.Small))
                androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = Space.Small).testTag("memoryCards"), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                    OnThisDay.KINDS.forEach { kind ->
                        val shown = kind.id !in look.hidden
                        SiansaChip(selected = shown, onClick = { onLook(look.copy(hidden = OnThisDay.withShown(look.hidden, kind, !shown))) },
                            label = { Text(OnThisDay.label(kind)) }, modifier = Modifier.testTag("memoryCard-${kind.id}"))
                    }
                }
                Text("Shows", style = TextStyles.Body, modifier = Modifier.padding(top = Space.Small))
                androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = Space.Small).testTag("memoryOf"), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                    MemoryOf.entries.forEach { o ->
                        SiansaChip(selected = o == look.of, onClick = { onLook(look.copy(of = o)) }, label = { Text(o.label) }, modifier = Modifier.testTag("memoryOf-${o.id}"))
                    }
                }
                // A card of colour alone has no pictures to lay out.
                if (look.of != MemoryOf.COLOUR) {
                    Text("Pictures", style = TextStyles.Body, modifier = Modifier.padding(top = Space.Small))
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = Space.Small).testTag("memoryPictures"), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                        MemoryPicture.entries.forEach { p ->
                            SiansaChip(selected = p == look.picture, onClick = { onLook(look.copy(picture = p)) }, label = { Text(p.label) }, modifier = Modifier.testTag("memoryPicture-${p.id}"))
                        }
                    }
                }
                SwitchRow(
                    "Colour by mood",
                    if (look.moodKnown) "Each card in the colour of how it sounded" else "Needs Siansa Beats or AudioMuse-AI",
                    look.mood, tag = "memoryMood", onChange = { onLook(look.copy(mood = it)) },
                )
                // Only Wide has a button.
                if (chosen == MemoryStyle.WIDE) SwitchRow("Play button", "A tap and a hold still open and play", look.play, tag = "memoryPlay", onChange = { onLook(look.copy(play = it)) })
                // As every other row's cog (issue #961): off leaves only the gap above the row.
                SwitchRow("Title", "The heading above it", look.title, tag = "memoryTitle", onChange = { onLook(look.copy(title = it)) })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("memoryStyleDone")) { Text("Done") } },
    )
}

/** The swatches, three to a row, evenly spread. */
@Composable
internal fun ListenColourSwatches(chosen: app.siansa.data.ListenColour, onPick: (app.siansa.data.ListenColour) -> Unit) {
    ColourSwatches(
        app.siansa.data.ListenColour.entries, chosen, { androidx.compose.ui.graphics.Color(it.top) to androidx.compose.ui.graphics.Color(it.foot) },
        { it.label }, { "listenColour-${it.id}" }, Modifier.testTag("listenColours"), title = "Colour", onPick = onPick,
    )
}

/**
 * Colours to pick by eye (issue #1347; every card's colours as Your listening's): each a round swatch
 * of its [fade], top to foot, named under it; [chosen] ringed and named in bold. Three to a row, evenly spread; a row
 * that isn't full keeps the others' widths. [title] above them, when given.
 */
@Composable
internal fun <T> ColourSwatches(
    options: List<T>,
    chosen: T,
    fade: (T) -> Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>,
    label: (T) -> String,
    tag: (T) -> String,
    modifier: Modifier = Modifier,
    title: String? = null,
    onPick: (T) -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
        if (title != null) Text(title, style = TextStyles.Detail.medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        options.chunked(SWATCHES_A_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                row.forEach { c ->
                    val on = c == chosen
                    val (top, foot) = fade(c)
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(LISTEN_SWATCH_CORNER))
                            .selectable(selected = on, role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(c) }
                            .padding(vertical = Space.Small).testTag(tag(c)),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Small),
                    ) {
                        Box(
                            Modifier.size(LISTEN_SWATCH)
                                .border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .padding(Space.Tight).clip(CircleShape)
                                .background(Brush.verticalGradient(listOf(top, foot))),
                        )
                        Text(label(c), style = TextStyles.Small.medium, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
                    }
                }
                repeat(SWATCHES_A_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private const val SWATCHES_A_ROW = 3

/** A card colour's fade for its swatch: As Home shows Home's own. */
internal fun cardSwatchFade(look: CardLook, home: CardLook): Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> {
    val c = (if (look == CardLook.AS_HOME) home else look).resolved.colour ?: return VIVID_SAMPLE
    return androidx.compose.ui.graphics.Color(c.top) to androidx.compose.ui.graphics.Color(c.foot)
}

private val LISTEN_SWATCH = 52.dp
private val LISTEN_SWATCH_CORNER = Corner.Card
