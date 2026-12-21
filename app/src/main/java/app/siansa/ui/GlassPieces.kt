package app.siansa.ui

import androidx.compose.ui.semantics.role
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * The glass look's pieces that pages are put together from (docs/glass/rules.md): the bar at a page's top, the search
 * box, a chip, a row, a sheet, a dialog, a message, an empty page and the shapes shown while something loads. Each is
 * a [GlassPane] or sits on one, so they share its edge, its corners and the Design lab's sliders.
 */

private val BAR_HEIGHT = 56.dp
private val SEARCH_HEIGHT = 52.dp
private val CHIP_HEIGHT = 36.dp
private val ROW_HEIGHT = 56.dp
private val HAIRLINE = 1.dp
private val FOCUS_RING = 2.dp
private val SKELETON_COVER = IconSize.TapArea
private val SKELETON_LINE = Space.Medium
private const val SKELETON_FIRST = 0.14f
private const val SKELETON_SECOND = 0.08f

/** The bar at the top of a page: back, the page's name in the middle, and what the page adds at the right. */
@Composable
fun GlassTopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    GlassPane(modifier.fillMaxWidth().height(BAR_HEIGHT), shape = Corner.Round) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).padding(start = Space.Tight)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = LocalContentColor.current)
        }
        Text(
            beatsNamed(title), style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = IconSize.TapArea + Space.Page).semantics { heading() },
        )
        Row(Modifier.align(Alignment.CenterEnd).padding(end = Space.Tight), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** The search box, the same on every page that has one: a glass pill, its edge and cursor in the accent while typed in. */
@Composable
fun GlassSearchField(query: String, onQuery: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    GlassPane(
        modifier.fillMaxWidth().height(SEARCH_HEIGHT)
            .then(if (focused) Modifier.border(BorderStroke(FOCUS_RING, Accent), Corner.Round) else Modifier),
        shape = Corner.Round,
    ) {
        val ink = LocalContentColor.current
        Row(
            Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(horizontal = Space.Page),
            horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = glassSecondLine)
            BasicTextField(
                query, onQuery, Modifier.weight(1f), singleLine = true, interactionSource = interaction,
                textStyle = TextStyles.Body.copy(color = ink), cursorBrush = SolidColor(Accent),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(placeholder, style = TextStyles.Body, color = glassSecondLine, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                },
            )
        }
    }
}

/** A chip: on, it is filled with the accent; off, it is glass. For picking several, or filtering a list. */
@Composable
fun GlassChip(text: String, on: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val ink = if (on) OnAccent else LocalContentColor.current
    Row(
        modifier
            .minimumInteractiveComponentSize()
            .clip(Corner.Round)
            .background(if (on) Accent else LocalContentColor.current.copy(alpha = GLASS_CHIP_FILL))
            .then(if (on) Modifier else Modifier.border(BorderStroke(HAIRLINE, LocalContentColor.current.copy(alpha = GLASS_CHIP_EDGE)), Corner.Round))
            .toggleable(value = on, role = Role.Checkbox, onValueChange = { onClick() })
            .focusRing(Corner.Round)
            .defaultMinSize(minHeight = CHIP_HEIGHT)
            .padding(horizontal = Space.Page),
        horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(IconSize.Small), tint = ink)
        Text(text, style = TextStyles.Detail.medium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = ink, maxLines = 1)
    }
}

private const val GLASS_CHIP_FILL = 0.10f
private const val GLASS_CHIP_EDGE = 0.22f

/**
 * A pill that isn't chosen, wherever one is (an artist's release types, Your Library's filters, Home's notices and
 * source chips): glass in [ink], the colour of the words on it, with a thin edge; or the theme's solid box colour, as
 * the Design lab's Surfaces says. The chosen one is filled instead.
 */
@Composable
@ReadOnlyComposable
internal fun glassPillFill(ink: Color): Color =
    if (surfacesSolid) MaterialTheme.colorScheme.surfaceContainerHigh else ink.copy(alpha = GLASS_CHIP_FILL)

/** The thin edge of a glass pill ([glassPillFill]); none on a solid one (the Design lab's Surfaces). */
@Composable
@ReadOnlyComposable
internal fun glassPillEdge(ink: Color): BorderStroke? =
    if (surfacesSolid) null else BorderStroke(GLASS_PILL_EDGE, ink.copy(alpha = GLASS_CHIP_EDGE))

private val GLASS_PILL_EDGE = 1.dp

/**
 * The bar to pick one of a few from: every choice in view on a pane of glass, the picked one on a pill in the accent
 * that glides to a new choice, front edge first ([Motion]). Every choice is as tall as the tallest. [cellTag] tags each
 * choice; the bar's own tag comes in [modifier].
 */
@Composable
fun <T> GlassPickBar(value: T, choices: List<T>, label: (T) -> String, modifier: Modifier = Modifier, cellTag: (T) -> String = { "" }, onPick: (T) -> Unit) {
    val glide = rememberPillGlide(choices.indexOf(value))
    val ink = LocalContentColor.current
    Row(
        modifier.fillMaxWidth().clip(Corner.Round).background(ink.copy(alpha = GLASS_CHIP_FILL))
            .border(BorderStroke(HAIRLINE, ink.copy(alpha = GLASS_CHIP_EDGE)), Corner.Round).padding(Space.Tight)
            .drawPill(glide, choices.size, Space.Tight, Accent)
            .height(IntrinsicSize.Min).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Space.Tight),
    ) {
        choices.forEach { c ->
            val on = c == value
            val words by animateColorAsState(if (on) OnAccent else ink, Motion.fast(), label = "glassPickWords")
            Box(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = CHIP_HEIGHT).clip(Corner.Round)
                    .selectable(selected = on, interactionSource = null, indication = null, role = Role.RadioButton) { if (!on) onPick(c) }
                    .focusRing(Corner.Round)
                    .padding(horizontal = Space.Small, vertical = Space.Tight)
                    .then(cellTag(c).let { if (it.isEmpty()) Modifier else Modifier.testTag(it) }),
                contentAlignment = Alignment.Center,
            ) {
                PickWords(label(c), words, if (on) FontWeight.SemiBold else FontWeight.Medium)
            }
        }
    }
}

/**
 * A row of a list: what leads it (a cover, a number), its name and the line under it, and what ends it (a time, the
 * three dots). The name of what's playing is in the accent.
 */
@Composable
fun GlassRow(
    title: String,
    line: String?,
    modifier: Modifier = Modifier,
    playing: Boolean = false,
    onClick: (() -> Unit)? = null,
    lead: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically,
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyles.Detail.medium, fontWeight = FontWeight.SemiBold, color = if (playing) Accent else LocalContentColor.current, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!line.isNullOrBlank()) Text(line, style = TextStyles.Small, color = glassSecondLine, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** A sheet that rises from the bottom: the theme's box colour, the sheet's corner at its top, the page behind dimmed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = Corner.Sheet, topEnd = Corner.Sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = Space.Small), content = content)
    }
}

/** A dialog: its question, a line or two, and its buttons at the right, the one that acts last. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, removes: Boolean = false, cancel: String = "Cancel") {
    BasicAlertDialog(onDismissRequest = onDismiss) { GlassDialogBody(title, text, confirm, onConfirm, onDismiss, removes, cancel) }
}

/** What a [GlassDialog] shows, apart from its window. */
@Composable
internal fun GlassDialogBody(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, removes: Boolean = false, cancel: String = "Cancel") {
    GlassPane(shape = RoundedCornerShape(Corner.Sheet)) {
        Column(Modifier.padding(Space.Section), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Text(title, style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            Text(text, style = TextStyles.Detail, color = glassSecondLine)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Small, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text(cancel, style = TextStyles.Detail.medium, color = Accent) }
                GlassButton(confirm, null, ink = if (removes) noticeColour(NoticeTone.PROBLEM) else LocalContentColor.current, onClick = onConfirm)
            }
        }
    }
}

/** A message at the foot of a page: an icon in its status colour, a line, and at most one thing to press. */
@Composable
fun GlassMessage(text: String, tone: NoticeTone, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    GlassPane(modifier.fillMaxWidth()) {
        Row(
            Modifier.heightIn(min = SEARCH_HEIGHT).padding(start = Space.Page, end = Space.Small),
            horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(tone.icon, null, tint = noticeColour(tone))
            Text(text, style = TextStyles.Detail.medium, modifier = Modifier.weight(1f))
            if (action != null) TextButton(onClick = onAction) { Text(action, style = TextStyles.Detail.medium, color = Accent) }
        }
    }
}

/** A page with nothing on it yet: an icon, what's missing, a line about it, and at most one thing to do. */
@Composable
fun GlassEmpty(icon: ImageVector, title: String, line: String, modifier: Modifier = Modifier, button: String? = null, onButton: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(Space.Large), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        Icon(icon, null, Modifier.size(IconSize.TapArea), tint = glassSecondLine)
        Text(title, style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(line, style = TextStyles.Detail, color = glassSecondLine, textAlign = TextAlign.Center)
        if (button != null) {
            Spacer(Modifier.height(Space.Small))
            GlassButton(button, null, onClick = onButton)
        }
    }
}

/** While a list loads: the shapes of its rows, a cover and two lines each. */
@Composable
fun GlassLoadingRows(count: Int, modifier: Modifier = Modifier) {
    val ink = LocalContentColor.current
    Column(modifier.fillMaxWidth()) {
        repeat(count) { row ->
            Row(Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT), horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(SKELETON_COVER).clip(glassPieceShape).background(ink.copy(alpha = SKELETON_SECOND)))
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    Box(Modifier.width(SKELETON_WIDTHS[row % SKELETON_WIDTHS.size]).height(SKELETON_LINE).clip(Corner.Round).background(ink.copy(alpha = SKELETON_FIRST)))
                    Box(Modifier.width(SKELETON_WIDTHS[(row + 1) % SKELETON_WIDTHS.size] / 2).height(SKELETON_LINE).clip(Corner.Round).background(ink.copy(alpha = SKELETON_SECOND)))
                }
            }
        }
    }
}

private val SKELETON_WIDTHS = listOf(IconSize.TapArea * 4, IconSize.TapArea * 3, IconSize.TapArea * 5)


/**
 * The pill: Siansa's one small rounded control with a word on it, the same size and shape on every page (Home's
 * notices, Your Library's filters, an artist's release types, an album's genres, every chip in Settings). One line of
 * [TextStyles.Detail] in the middle weight, [Space.Page] at its sides and [Space.Small] above and below, fully round.
 * Not chosen, it is filled and edged as the Design lab's Surfaces says; chosen, with [chosenFill].
 *
 * `ControlsPolicyTest` fails on a pill or chip built any other way.
 *
 * [selected] null: a pill that is only pressed (a notice, a tag that opens a page); otherwise TalkBack reads it as
 * [role], a checkbox unless the row is tabs. [outlined]: the edge alone, a step below the filled ones. [ink]: the
 * colour of its word, for a pill on a picture; [fill], its own fill where the Surfaces' one would not read (on a
 * cover).
 */
@Composable
fun SiansaPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    ink: Color = MaterialTheme.colorScheme.onSurface,
    chosenFill: Color = Selected,
    onChosenFill: Color = OnSelected,
    outlined: Boolean = false,
    enabled: Boolean = true,
    fill: Color? = null,
    role: Role = Role.Checkbox,
) {
    PillBody(onClick, modifier, selected, ink, chosenFill, onChosenFill, outlined, enabled, fill, role) {
        if (icon != null) Icon(icon, null, Modifier.size(IconSize.Small), tint = if (iconTint == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else iconTint)
        Text(
            text,
            style = TextStyles.Detail.medium,
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/**
 * The pill with what a caller puts in it: a chip to pick with, which may carry an icon before or after its word. The
 * same body, size and shape as [SiansaPill].
 */
@Composable
fun SiansaChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    PillBody(onClick, modifier, selected, MaterialTheme.colorScheme.onSurface, Selected, OnSelected, outlined = false, enabled = enabled, ownFill = null, role = Role.Checkbox) {
        leadingIcon?.let { Box(Modifier.size(IconSize.Small), contentAlignment = Alignment.Center) { it() } }
        androidx.compose.material3.ProvideTextStyle(TextStyles.Detail.medium, label)
        trailingIcon?.let { Box(Modifier.size(IconSize.Small), contentAlignment = Alignment.Center) { it() } }
    }
}

/** What's inside every pill: its content in a row, with the pill's own padding. Also measured for a row's height. */
@Composable
internal fun PillContent(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.padding(horizontal = Space.Page, vertical = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
        content = content,
    )
}

@Composable
private fun PillBody(
    onClick: () -> Unit,
    modifier: Modifier,
    selected: Boolean?,
    ink: Color,
    chosenFill: Color,
    onChosenFill: Color,
    outlined: Boolean,
    enabled: Boolean,
    ownFill: Color?,
    role: Role,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val chosen = selected == true
    val fill = if (chosen) chosenFill else if (outlined) Color.Transparent else ownFill ?: glassPillFill(ink)
    val words = (if (chosen) onChosenFill else ink).let { if (enabled) it else it.copy(alpha = PILL_OFF) }
    // With solid pills an outlined one still has its line: it is all it has.
    val edge = if (chosen) null else glassPillEdge(ink)
        ?: if (outlined) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null
    if (selected == null) {
        androidx.compose.material3.Surface(onClick = onClick, modifier = modifier, enabled = enabled, shape = CircleShape, color = fill, contentColor = words, border = edge) { PillContent(content) }
    } else {
        androidx.compose.material3.Surface(
            selected = selected, onClick = onClick, modifier = modifier.semantics { this.role = role }, enabled = enabled,
            shape = CircleShape, color = fill, contentColor = words, border = edge,
        ) { PillContent(content) }
    }
}

private const val PILL_OFF = 0.38f

/**
 * The end of a row that goes on off the right edge: its last [width] fades out, the row itself and not a colour laid
 * over it, so it is right on any page behind (a picture, the page top's colour, glass). Before the row's scroll.
 */
fun Modifier.fadesOutAtEnd(on: Boolean, width: androidx.compose.ui.unit.Dp = ROW_END_FADE): Modifier =
    if (!on) this
    else graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val w = width.toPx()
            drawRect(
                androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = size.width - w, endX = size.width),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
        }

/** How wide the fade at the end of a row of pills is. */
val ROW_END_FADE = 64.dp
