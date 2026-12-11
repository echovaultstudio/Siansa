package app.siansa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.siansa.net.SourceKind

/**
 * Each kind of music server in its own colour (issue #1678; the owner, 10 Dec: "OpenSubsonic - the yellow from
 * subsonic, Emby - embys green, Jellyfin - jellyfin purple"): its name in Settings › Your server, when a server is
 * added and at setup. Colours only, no logos (the owner's choice: Jellyfin's logo needs its team's permission, Emby's
 * is theirs). On a light page each is a deeper shade of itself, so the words stay readable; [ServerColoursTest] checks
 * each against the page it's on. Null for a kind with no server (files on this phone).
 */
internal fun serverColour(kind: SourceKind, dark: Boolean): Color? = when (kind) {
    SourceKind.OPENSUBSONIC -> if (dark) Color(0xFFFFC820) else Color(0xFF7A5800)
    SourceKind.EMBY -> if (dark) Color(0xFF52B54B) else Color(0xFF24692A)
    SourceKind.JELLYFIN -> if (dark) Color(0xFFC38AD9) else Color(0xFF7B3F99)
    SourceKind.LOCAL -> null
}

/**
 * [kind]'s colour on [card], what it's drawn on: light or dark by the page, then a shade deeper or lighter where the
 * theme's own card needs it to be read (at least [SERVER_TEXT_CONTRAST], Gitar's review of #1679), whatever the theme.
 */
@Composable
@ReadOnlyComposable
internal fun serverColour(kind: SourceKind, card: Color = MaterialTheme.colorScheme.surfaceContainerLow): Color? =
    serverColourOn(kind, card)

/** [kind]'s colour on [card]: its own, light or dark by [card], made readable there. */
internal fun serverColourOn(kind: SourceKind, card: Color): Color? =
    serverColour(kind, card.luminance() < 0.5f)?.let { readableOn(it, card, SERVER_TEXT_CONTRAST) }

/** Words need this much contrast with what they're on (WCAG AA for text). */
internal const val SERVER_TEXT_CONTRAST = 4.5f

/**
 * The new server's type (issue #828, #1678): a row for each kind Siansa can play from, its name in its colour and what
 * it covers under it, the picked one ticked and outlined in its colour. Rows rather than a bar of three, where
 * "OpenSubsonic" broke over two lines. Tagged "serverKind", each row "serverKind-[SourceKind.name]".
 */
@Composable
internal fun ServerKindChips(kind: SourceKind, onKind: (SourceKind) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        SettingName("Server type")
        Column(Modifier.fillMaxWidth().selectableGroup().testTag("serverKind"), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
            SourceKind.entries.filter { it.ready }.forEach { k -> ServerKindRow(k, picked = k == kind) { if (k != kind) onKind(k) } }
        }
    }
}

@Composable
private fun ServerKindRow(kind: SourceKind, picked: Boolean, onPick: () -> Unit) {
    val colour = serverColour(kind, MaterialTheme.colorScheme.surfaceContainerLowest) ?: MaterialTheme.colorScheme.primary
    Surface(
        selected = picked,
        onClick = onPick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(if (picked) 2.dp else 1.dp, if (picked) colour else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().focusRing().testTag("serverKind-${kind.name}"),
    ) {
        Row(Modifier.padding(horizontal = Space.Page, vertical = Space.Medium), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Text(kind.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = colour)
                Text(kind.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (picked) Icon(Icons.Rounded.CheckCircle, "Picked", Modifier.padding(start = Space.Medium).size(24.dp), tint = colour)
        }
    }
}
