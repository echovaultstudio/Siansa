package app.siansa.tvapp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.ui.Accent
import app.siansa.ui.Corner
import app.siansa.ui.GlassPane
import app.siansa.ui.Icon
import app.siansa.ui.OnAccent
import app.siansa.ui.Space
import app.siansa.ui.TextStyles
import app.siansa.ui.glassCardShape
import app.siansa.ui.glassSecondLine

/*
 * The glass look's pieces for a TV (docs/glass/rules.md): the phone's pane and colours, sized to be read from the sofa
 * and reached with the remote. What the remote is on grows and gets the accent's ring ([tvFocus]), as everything on the
 * TV does. No TV page uses them yet.
 */

/** A pill of glass to press: an icon and a word. [strong]: filled with the accent, for the one main thing on a page. */
@Composable
fun TvGlassButton(text: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false) {
    val ink = LocalContentColor.current
    val fore = if (strong) OnAccent else ink
    Row(
        modifier.tvFocus(Corner.Round, onClick, grow = TV_GLASS_BUTTON_GROW)
            .background(if (strong) Accent else ink.copy(alpha = TV_GLASS_FILL), Corner.Round)
            .then(if (strong) Modifier else Modifier.border(BorderStroke(TV_GLASS_EDGE_WIDTH, ink.copy(alpha = TV_GLASS_EDGE)), Corner.Round))
            .padding(horizontal = Space.Section, vertical = Space.Medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        if (icon != null) Icon(icon, null, tint = fore)
        Text(text, color = fore, style = TextStyles.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A row on a pane of glass: what it is, a line under it, and what ends it. OK presses the whole row. */
@Composable
fun TvGlassRow(
    title: String,
    detail: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = glassCardShape
    GlassPane(modifier.fillMaxWidth().tvFocus(shape, onClick, grow = TV_GLASS_ROW_GROW), shape) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.Section, vertical = Space.Page),
            horizontalArrangement = Arrangement.spacedBy(Space.Page),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, null, tint = Accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Text(title, style = TextStyles.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!detail.isNullOrBlank()) Text(detail, style = TextStyles.Detail, color = glassSecondLine, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            trailing?.invoke()
        }
    }
}

private const val TV_GLASS_FILL = 0.10f
private const val TV_GLASS_EDGE = 0.22f
private val TV_GLASS_EDGE_WIDTH = 1.dp
private const val TV_GLASS_BUTTON_GROW = 1.04f
private const val TV_GLASS_ROW_GROW = 1.02f
