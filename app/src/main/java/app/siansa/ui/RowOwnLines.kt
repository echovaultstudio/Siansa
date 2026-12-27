package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import app.siansa.data.HomeSection
import app.siansa.data.RecentPlay
import app.siansa.data.ShortcutFill
import app.siansa.mix.ArtistsFrom
import app.siansa.mix.ListenRange

/*
 * What only one row of Home has under its cog: the last part of the sheet, This row ([RowSheet]). A row without anything
 * of its own has no such part.
 */

/** What the rows with something of their own are set to, and what a change to it does. */
class RowOwn(
    /** What's pinned to Shortcuts, in its order, and what fills the rest. */
    val pinned: List<RecentPlay> = emptyList(),
    val onMovePin: (String, Int) -> Unit = { _, _ -> },
    val onUnpin: (String) -> Unit = {},
    val fill: ShortcutFill = ShortcutFill.RECENT,
    val onFill: (ShortcutFill) -> Unit = {},
    /** Whose artists Artist radios are; null: not a choice here. */
    val artistsFrom: ArtistsFrom? = null,
    val onArtistsFrom: (ArtistsFrom) -> Unit = {},
    /** On this day's cards that are hidden, by kind, and whether there's a history to look back on. */
    val hiddenMemories: Set<String> = emptySet(),
    val onHiddenMemories: (Set<String>) -> Unit = {},
    val history: Boolean = true,
    /** The time Your listening is of. */
    val range: ListenRange = ListenRange.default,
    val onRange: (ListenRange) -> Unit = {},
) {
    /** [section]'s own lines; null for a row without any. */
    internal fun linesOf(section: HomeSection): RowOwnLines? = when (section) {
        HomeSection.QUICK -> { open, toggle -> ShortcutLines(open, toggle) }
        HomeSection.ON_THIS_DAY -> { open, toggle -> MemoryLine("memories" in open) { toggle("memories") } }
        HomeSection.TIME_MACHINE -> { open, toggle -> RangeLine("range" in open) { toggle("range") } }
        HomeSection.ARTIST_RADIOS -> artistsFrom?.let { from -> { open, toggle -> ArtistsLine(from, "from" in open) { toggle("from") } } }
        else -> null
    }

    /** What [section]'s row can't do without, while that's missing. */
    internal fun needsOf(section: HomeSection): String? = OnThisDay.NEEDS.takeIf { section == HomeSection.ON_THIS_DAY && !history }

    @Composable
    private fun ShortcutLines(open: Set<String>, toggle: (String) -> Unit) {
        ValueLine("Pinned", if (pinned.isEmpty()) "None" else "${pinned.size}", "pinned" in open, "rowPinned") { toggle("pinned") }
        if ("pinned" in open) PinnedShortcutList(pinned, onMovePin, onUnpin, Modifier.padding(bottom = Space.Medium))
        SheetRule()
        var chosen by remember(fill) { mutableStateOf(fill) }
        ValueLine("Filled with", chosen.label, "fill" in open, "rowFill") { toggle("fill") }
        if ("fill" in open) PillChoice(ShortcutFill.entries, chosen, { it.short }, { "shortcutFill-${it.id}" }, Modifier.padding(bottom = Space.Medium).testTag("shortcutFills")) { chosen = it; onFill(it) }
    }

    /** On this day's cards, each on or off; the last one on stays (the row itself is hidden with On Home). */
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun MemoryLine(open: Boolean, onToggle: () -> Unit) {
        var hidden by remember(hiddenMemories) { mutableStateOf(hiddenMemories) }
        val all = OnThisDay.KINDS.size
        ValueLine("Which cards", if (hidden.isEmpty()) "All $all" else "${all - hidden.size} of $all", open, "rowMemories", onClick = onToggle)
        if (open) FlowRow(Modifier.padding(bottom = Space.Medium).testTag("memoryCards"), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            OnThisDay.KINDS.forEach { kind ->
                val shown = kind.id !in hidden
                SiansaChip(selected = shown, onClick = { hidden = OnThisDay.withShown(hidden, kind, !shown); onHiddenMemories(hidden) },
                    label = { Text(OnThisDay.label(kind)) }, modifier = Modifier.testTag("memoryCard-${kind.id}"))
            }
        }
    }

    /** The time Your listening is of: the same as the drop-down on its card. */
    @Composable
    private fun RangeLine(open: Boolean, onToggle: () -> Unit) {
        var chosen by remember(range) { mutableStateOf(range) }
        ValueLine("Time", chosen.label, open, "rowRange", onClick = onToggle)
        if (open) PillChoice(ListenRange.entries, chosen, { it.label }, { "listenRange-${it.id}" }, Modifier.padding(bottom = Space.Medium)) { chosen = it; onRange(it) }
    }

    @Composable
    private fun ArtistsLine(from: ArtistsFrom, open: Boolean, onToggle: () -> Unit) {
        var chosen by remember(from) { mutableStateOf(from) }
        ValueLine("Artists from", chosen.label, open, "rowArtistsFrom", onClick = onToggle)
        if (open) SegmentBar(ArtistsFrom.entries, chosen, { it.label }, { "artistsFrom-${it.id}" }, Modifier.padding(bottom = Space.Medium)) { chosen = it; onArtistsFrom(it) }
    }
}

/**
 * One of your cards' own lines: its name, kept when its line is closed ([onNamed], as the sheet does when it is), and its
 * contents, which open the card's page; and taking it off Home, for a pinned page's ([onRemove]).
 */
@Composable
internal fun CardLines(name: String, onName: (String) -> Unit, title: String, contents: String, open: Boolean, onToggle: () -> Unit, onNamed: () -> Unit, onContents: () -> Unit, onRemove: (() -> Unit)? = null) {
    ValueLine("Name", title, open, "cardName") { if (open) onNamed(); onToggle() }
    if (open) {
        OutlinedTextField(name, onName, singleLine = true, label = { Text("Name on Home") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onNamed(); onToggle() }),
            modifier = Modifier.fillMaxWidth().padding(bottom = Space.Medium).testTag("cardNameField"), shape = FieldShape.Line)
    }
    SheetRule()
    // What it shows and where from: on the card's own page.
    ValueLine("Contents", contents, false, "cardContents") { onNamed(); onContents() }
    if (onRemove != null) {
        SheetRule()
        ValueLine("Take off Home", "Remove", false, "cardRemove", onClick = onRemove)
    }
}
