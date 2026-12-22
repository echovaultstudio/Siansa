package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.Album
import app.siansa.data.AlbumCategory
import app.siansa.data.category
import app.siansa.log.AppLog

/**
 * The release types an artist has (Albums, EPs, Singles, DJ-mixes…), in display order, for the releases heading on
 * their page. Empty when there's only one type, since a filter would change nothing.
 */
fun releaseTypeChoices(albums: List<Album>): List<AlbumCategory> {
    val types = albums.map { it.category }.distinct().sortedBy { it.ordinal }
    return if (types.size < 2) emptyList() else types
}

/** The chosen type, saved by name; nothing when it's unknown or the artist no longer has that type. */
fun chosenReleaseType(saved: String?, choices: List<AlbumCategory>): AlbumCategory? =
    choices.firstOrNull { it.name == saved }

/** The discography groups to show: all of them, or only the chosen type's. */
fun <T> onlyReleaseType(groups: List<Pair<AlbumCategory, T>>, type: AlbumCategory?): List<Pair<AlbumCategory, T>> =
    if (type == null) groups else groups.filter { it.first == type }

/** The chosen release type's name, kept while the page is open (also across rotation), never saved for good. */
@Composable
fun rememberReleaseTypeFilter(): MutableState<String?> = rememberSaveable { mutableStateOf<String?>(null) }

/** What the releases heading says for [type]: "All releases", or the type's name (Albums, EPs…). */
fun releaseTypeLabel(type: AlbumCategory?): String = type?.plural ?: "All releases"

/** How many releases [albums] has of each type, for the pick list. */
fun releaseTypeCounts(albums: List<Album>): Map<AlbumCategory, Int> = albums.groupingBy { it.category }.eachCount()

/**
 * The artist's releases heading (issue #1029): what shows ("All releases", or one type such as EPs) with a ▾. Tapped, a
 * list of the types comes up from the bottom, each with how many there are, the shown one marked; picking one shows
 * only those releases. [trailing] sits at the row's end (the grid / list switch). Under the title bar once scrolled to,
 * in [ink] white on its wash.
 */
@Composable
fun ReleaseTypeHeading(
    choices: List<AlbumCategory>,
    selected: AlbumCategory?,
    counts: Map<AlbumCategory, Int>,
    modifier: Modifier = Modifier,
    ink: Color = MaterialTheme.colorScheme.onSurface,
    trailing: @Composable () -> Unit = {},
    onSelect: (AlbumCategory?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().padding(start = Space.Small, end = Space.Tight).testTag("releaseTypeHeading"),
        // The words take what room the switch leaves, and are cut with "…" only past that.
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f, fill = false)
                .clip(MaterialTheme.shapes.small)
                .clickable(onClickLabel = "Change which releases show", role = Role.DropdownList) { open = true }
                .padding(horizontal = Space.Small, vertical = Space.Tight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                releaseTypeLabel(selected),
                style = TextStyles.Title,
                fontWeight = FontWeight.Bold,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).testTag("releaseTypeShown"),
            )
            Spacer(Modifier.width(Space.Tight))
            Icon(Icons.Rounded.ExpandMore, null, tint = ink, modifier = Modifier.size(IconSize.Normal))
        }
        trailing()
    }
    if (open) {
        ReleaseTypeSheet(choices, selected, counts, onDismiss = { open = false }) { type ->
            open = false
            AppLog.d("Artist", "Release type: ${type?.name ?: "all"}")
            onSelect(type)
        }
    }
}

/** The pick list of [ReleaseTypeHeading]: All releases, then each type with its count, the shown one marked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReleaseTypeSheet(
    choices: List<AlbumCategory>,
    selected: AlbumCategory?,
    counts: Map<AlbumCategory, Int>,
    onDismiss: () -> Unit,
    onPick: (AlbumCategory?) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.Page).padding(bottom = Space.Page).testTag("releaseTypeSheet")) {
            HubGroupLabel("Show", Modifier.padding(horizontal = Space.Small).padding(bottom = Space.Small))
            Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup(), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                (listOf<AlbumCategory?>(null) + choices).forEach { type ->
                    val on = type == selected
                    val count = if (type == null) counts.values.sum() else counts[type] ?: 0
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = TYPE_ROW).clip(MaterialTheme.shapes.medium)
                            .background(if (on) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                            .selectable(selected = on, role = Role.RadioButton) { if (on) onDismiss() else onPick(type) }
                            .padding(horizontal = Space.Medium)
                            .testTag("releaseType-${type?.name ?: "all"}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
                    ) {
                        PickMark(on)
                        Text(releaseTypeLabel(type), style = TextStyles.Body, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        Text("$count", style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** A row of the pick list: as tall as the settings' pick lists. */
private val TYPE_ROW = 52.dp  // spacing: exact
