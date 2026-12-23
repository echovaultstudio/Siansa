package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import app.siansa.data.PictureColours
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Your listening's cog: its Colour, as every row's ([RowColourPicker]). A tap picks it at once; Done closes. */
@Composable
internal fun ListenColourDialog(own: PictureColours?, home: PictureColours, moodKnown: Boolean, onPick: (PictureColours?) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your listening") },
        text = { RowColourPicker(own, home, moodKnown = moodKnown, onPick = onPick) },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("listenColourDone")) { Text("Done") } },
    )
}

/** What On this day's cog chooses besides its style; [moodKnown] says a service can hear the songs' moods. */
data class MemoryChoices(
    val of: MemoryOf = MemoryOf.ALBUMS, val play: Boolean = true,
    /** The row's own colour; null follows Home's. */
    val colour: PictureColours? = null,
    val moodKnown: Boolean = true,
    /** There's a history to look back on ([OnThisDay.hasHistory]): without one the row is hidden, and the cog says why. */
    val history: Boolean = true,
    /** The row's title on Home, "On this day". */
    val title: Boolean = true,
    /** The cards hidden, by kind. */
    val hidden: Set<String> = emptySet(),
)

/**
 * On this day's cog: its three styles, each with a line on what it is; which cards it has and whose pictures; its Colour,
 * as every row's ([home] is Home's); and Wide's Play button.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun MemoryStyleDialog(
    chosen: MemoryStyle,
    onPick: (MemoryStyle) -> Unit,
    look: MemoryChoices = MemoryChoices(),
    onLook: (MemoryChoices) -> Unit = {},
    home: PictureColours = PictureColours.COVERS,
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
                            PickMark(style == chosen)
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
                Text("Colour", style = TextStyles.Body, modifier = Modifier.padding(top = Space.Small))
                RowColourPicker(look.colour, home, moodKnown = look.moodKnown) { onLook(look.copy(colour = it)) }
                // Only Wide has a button.
                if (chosen == MemoryStyle.WIDE) SwitchRow("Play button", "A tap and a hold still open and play", look.play, tag = "memoryPlay", onChange = { onLook(look.copy(play = it)) })
                // As every other row's cog (issue #961): off leaves only the gap above the row.
                SwitchRow("Title", "The heading above it", look.title, tag = "memoryTitle", onChange = { onLook(look.copy(title = it)) })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("memoryStyleDone")) { Text("Done") } },
    )
}
