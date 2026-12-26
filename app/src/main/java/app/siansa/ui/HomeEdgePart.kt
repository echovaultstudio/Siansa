package app.siansa.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.siansa.data.HomeEdge

/** A row's Edge under its cog: As Home, or one of its [own]. */
internal enum class RowEdge(val id: String, val label: String, val own: HomeEdge?) {
    HOME("home", "As Home", null),
    IN_LINE(HomeEdge.IN_LINE.id, HomeEdge.IN_LINE.label, HomeEdge.IN_LINE),
    EDGE(HomeEdge.EDGE.id, HomeEdge.EDGE.label, HomeEdge.EDGE);

    companion object {
        /** What a row has: its [own] edge, or Home's with none. */
        fun of(own: HomeEdge?): RowEdge = entries.first { it.own == own }
    }
}

/**
 * Home's own Edge, in Arrange Home under its Colour: one line with what's chosen, opened by a tap to the two to pick from
 * and what they do. [apart] rows have an edge of their own, set under their cogs.
 */
@Composable
internal fun HomeEdgePart(edge: HomeEdge, onEdge: (HomeEdge) -> Unit, modifier: Modifier = Modifier, apart: Int = 0, opened: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(opened) }
    Column(modifier.fillMaxWidth().testTag("homeEdge")) {
        // A line between it and Colour above, as between the lines of a row's cog.
        SheetRule()
        ValueLine("Edge", edge.label, open, "homeEdgeLine") { open = !open }
        if (!open) return@Column
        SegmentBar(HomeEdge.entries, edge, { it.label }, { "homeEdge-${it.id}" }, Modifier.padding(bottom = Space.Small), onPick = onEdge)
        Text(
            homeEdgeWords(apart), Modifier.padding(bottom = Space.Small).testTag("homeEdgeWords"),
            style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What Home's Edge does, and how many rows don't follow it. */
internal fun homeEdgeWords(apart: Int): String =
    "Where the rows you swipe through start: in line with their titles, or at the very edge of the screen." + when (apart) {
        0 -> " A row can have its own, under its cog."
        1 -> " 1 row has its own."
        else -> " $apart rows have their own."
    }
