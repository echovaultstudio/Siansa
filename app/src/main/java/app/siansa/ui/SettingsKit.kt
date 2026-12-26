package app.siansa.ui

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/*
 * The settings pages' controls. Every settings page is built
 * from these and nothing else, so a kind of choice looks the same wherever it is:
 *
 *  1. SwitchRow        on or off (VibesScreens.kt)
 *  2. SliderRow        an amount, its value always shown at the right
 *  3. PickOne          one of a few: a bar of all of them when they fit on a line, …
 *  4.                  … else a row saying what's picked, opening a list from the bottom
 *  5. PickSeveral      any number of them: chips with a tick (chips are used for nothing else)
 *  6. ActionRow        something that happens when pressed: what it does, and a one-word button
 *  7. PageLink         opens another page: an arrow, and what's set now
 *
 * and four kinds of text: a group's heading in the accent colour ([SettingsGroup]), a setting's name ([SettingName]),
 * what it does ([Hint]) and what's set now ([SettingValue]).
 */

/** What's set now, beside a setting's name: a cool blue-grey that reads apart from the name and from its hint. */
@Composable
internal fun settingValueColor(): Color = when (LocalChoice.current.values) {
    ValueColour.FROST -> settingValueColor(MaterialTheme.colorScheme.surface)
    ValueColour.ACCENT -> MaterialTheme.colorScheme.primary
    ValueColour.GREY -> MaterialTheme.colorScheme.onSurfaceVariant
}

internal fun settingValueColor(surface: Color): Color = if (surface.luminance() < 0.5f) Color(0xFFC9D6E8) else Color(0xFF3B5068)

/** A setting's name. */
@Composable
internal fun SettingName(text: String, modifier: Modifier = Modifier) {
    // Siansa Beats' S in amber, as in its logo, wherever a setting names it.
    Text(beatsNamed(text), style = TextStyles.Body, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, modifier = modifier)
}

/** What's set now. */
@Composable
internal fun SettingValue(text: String, modifier: Modifier = Modifier, maxLines: Int = 2, align: TextAlign = TextAlign.End) {
    Text(
        text, style = TextStyles.Detail, fontWeight = FontWeight.SemiBold, color = settingValueColor(),
        textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier,
    )
}

/** A group's tag from its title: "Crossfade & DJ blends" is "crossfade-dj-blends". */
internal fun settingsTag(title: String): String = title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

/**
 * A group of settings on a page (folding sections before, issues #776 and #780): its heading in the
 * accent colour, and its settings in one card, always open. A search result that asks for it ([SettingsFocus]) finds
 * it lit for a moment.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun SettingsGroup(
    title: String,
    tag: String = settingsTag(title),
    // Notes about the group, behind an "i" beside its title, so the rows stay short.
    info: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val asked = remember(tag) { SettingsFocus.take(tag) }
    var lit by remember { mutableStateOf(asked) }
    val glow by androidx.compose.animation.core.animateFloatAsState(
        if (lit) 1f else 0f, label = "lit", animationSpec = if (lit) Motion.held() else Motion.fade(Motion.HIGHLIGHT),
    )
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(asked) {
        if (asked) {
            runCatching { bring.bringIntoView() }
            kotlinx.coroutines.delay(LIT_HOLD_MS)
            lit = false
        }
    }
    Column(
        Modifier.fillMaxWidth().bringIntoViewRequester(bring).testTag("section-$tag"),
        verticalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        if (info == null) {
            HubGroupLabel(title, Modifier.padding(horizontal = Space.Tight).testTag("section-$tag-header"))
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // A long title wraps rather than pushing the "i" off the edge.
                HubGroupLabel(title, Modifier.weight(1f, fill = false).padding(horizontal = Space.Tight).testTag("section-$tag-header"))
                InfoButton(title, info, "section-$tag-info")
            }
        }
        SettingsCard(
            tag = "section-$tag-body",
            modifier = if (glow > 0f) Modifier.border(LIT_BORDER, MaterialTheme.colorScheme.primary.copy(alpha = glow), glassCardShape) else Modifier,
            content = content,
        )
    }
}

private val LIT_BORDER = 2.dp  // spacing: exact
private const val LIT_HOLD_MS = 600L

/**
 * An amount on a slider: its name, its value in words at the right ([label]: "250 ms", "Off", "Slim"), what it does
 * and the slider across the card. Tagged [tag], with "[tag]Slider", "[tag]Value" and "[tag]Label" inside. From [range] in steps of [step]; saved ([onDone]) when the finger lets go.
 */
@Composable
internal fun SliderRow(
    name: String,
    value: Int,
    range: IntRange,
    tag: String,
    modifier: Modifier = Modifier,
    step: Int = 1,
    hint: String? = null,
    label: (Int) -> String = { "$it" },
    onDone: (Int) -> Unit,
) {
    fun snapped(v: Float): Int = (range.first + ((v - range.first) / step).roundToInt() * step).coerceIn(range.first, range.last)
    var at by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val places = (range.last - range.first) / step
    Column(modifier.fillMaxWidth().testTag(tag)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            SettingName(name, Modifier.weight(1f).testTag("${tag}Label"))
            SettingValue(label(snapped(at)), Modifier.testTag("${tag}Value"), maxLines = 1)
        }
        if (hint != null) Hint(hint)
        Slider(
            value = at,
            onValueChange = { at = snapped(it).toFloat() },
            onValueChangeFinished = { onDone(snapped(at)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            // A dot for each place only while they're few: more of them fill the bar.
            steps = if (places in 2..SLIDER_MOST_TICKS) places - 1 else 0,
            // What's left of the way is grey, so how far it's set reads at a glance (it was the accent's own tint).
            colors = sliderColours(),
            modifier = Modifier.fillMaxWidth()
                .tvSliderKeys(at, range.first.toFloat()..range.last.toFloat(), step.toFloat(), onStep = { at = snapped(it).toFloat() }, onDone = { onDone(snapped(at)) })
                .testTag("${tag}Slider").semantics { stateDescription = label(snapped(at)) },
        )
    }
}

internal const val SLIDER_MOST_TICKS = 10

/** Whether [names] go side by side on one line of a phone as [PickOne]'s bar: a few, short. */
internal fun fitsOnABar(names: List<String>): Boolean = names.size in 2..PICK_BAR_MOST && names.sumOf { it.length } <= PICK_BAR_LETTERS

private const val PICK_BAR_MOST = 4
private const val PICK_BAR_LETTERS = 26

/**
 * One of a few ([choices]), the same everywhere: when their names fit on a line ([fitsOnABar]) they're all in view as
 * a bar, the picked one filled; when they don't, the row says what's picked and opens the list from the bottom of the
 * screen. [name] (null on a page whose group heading already names it) and [hint] go above. On the TV they're chips,
 * which the remote can walk. Each choice is tagged "[tag]-[optionTag]".
 */
@Composable
internal fun <T> PickOne(
    name: String?,
    value: T,
    choices: List<T>,
    tag: String,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    optionTag: (T) -> String = { settingsTag(label(it)) },
    onPick: (T) -> Unit,
) {
    if (app.siansa.BuildConfig.TV_APP) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
            if (name != null) SettingName(name)
            if (hint != null) Hint(hint)
            Row(Modifier.tvFocusGroup().horizontalScroll(rememberScrollState()).testTag(tag), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                choices.forEach { c -> SiansaChip(selected = value == c, onClick = { if (c != value) onPick(c) }, label = { Text(label(c)) }, modifier = Modifier.testTag("$tag-${optionTag(c)}")) }
            }
        }
        return
    }
    if (fitsOnABar(choices.map(label))) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
            if (name != null || hint != null) Column {
                if (name != null) SettingName(name)
                if (hint != null) Hint(hint)
            }
            PickBar(value, choices, label, { "$tag-${optionTag(it)}" }, Modifier.testTag(tag), onPick)
        }
    } else {
        PickFromList(name ?: "", value, choices, tag, label, modifier, hint, optionTag, onPick)
    }
}

/**
 * The one bar to pick from, the same on every page and sheet: every choice in view, the picked one
 * filled, on the darkest surface with a hairline round it, both fully round as every pill is. Every choice is as tall as the tallest, so a name on two
 * lines never leaves the picked one shorter than its neighbours, and a bar with long names is simply taller. A name
 * that wraps breaks into lines of even length ([PickWords]). A press shows nothing of its own on a choice: the pill
 * gliding there is the answer, in one colour from edge to edge. [cellTag] tags each choice; the bar's own tag comes
 * in [modifier], first, so it names the whole bar.
 */
@Composable
internal fun <T> PickBar(value: T, choices: List<T>, label: (T) -> String, cellTag: (T) -> String, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    // The chosen pill glides to a new choice, front edge first (Motion.kt).
    val glide = rememberPillGlide(choices.indexOf(value))
    Row(
        modifier.fillMaxWidth().clip(Corner.Round).background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(PICK_BORDER, MaterialTheme.colorScheme.outlineVariant, Corner.Round).padding(Space.Tight)
            .drawPill(glide, choices.size, Space.Tight, MaterialTheme.colorScheme.primary)
            .height(IntrinsicSize.Min).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Space.Tight),
    ) {
        choices.forEach { c ->
            val on = c == value
            val words by androidx.compose.animation.animateColorAsState(
                if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, Motion.fast(), label = "pickWords",
            )
            Box(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = PICK_HEIGHT)
                    // Not cut to the pill's shape: nothing shows on a press, and a long name keeps its corners' letters.
                    .selectable(selected = on, interactionSource = null, indication = null, role = Role.RadioButton) { if (!on) onPick(c) }
                    .focusRing(Corner.Round)
                    .padding(horizontal = Space.Tight, vertical = Space.Tight)
                    .testTag(cellTag(c)),
                contentAlignment = Alignment.Center,
            ) {
                PickWords(label(c), words, if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

/**
 * The mark of a row in a list to pick one from: a ring, filled in the middle on the picked row. Every such list uses
 * it (never Material's radio button: `ControlsPolicyTest`); the row itself is what's pressed. [roomy]: in a tap
 * area's room, where the mark stood in a radio button's place.
 */
@Composable
internal fun PickMark(on: Boolean, modifier: Modifier = Modifier, roomy: Boolean = false) {
    Box(if (roomy) modifier.size(IconSize.TapArea) else modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(PICK_RING).border(PICK_BORDER * 2, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (on) Box(Modifier.size(PICK_RING / 2).background(MaterialTheme.colorScheme.primary, CircleShape)) }
    }
}

/**
 * A choice's name on a choice bar: in the middle, and when it takes two lines, broken so the lines are of even length
 * (never one long line and a word left over). The bar grows to fit it.
 */
@Composable
internal fun PickWords(text: String, colour: Color, weight: FontWeight) {
    Text(
        text,
        style = TextStyles.Detail.medium.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading, hyphens = androidx.compose.ui.text.style.Hyphens.None),
        fontWeight = weight, color = colour, textAlign = TextAlign.Center, maxLines = PICK_LINES, overflow = TextOverflow.Ellipsis,
    )
}

/** How many lines a choice's name may take. */
private const val PICK_LINES = 3

/** [PickOne] as a row saying what's picked; tapped, the choices come up from the bottom, the picked one marked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> PickFromList(
    name: String, value: T, choices: List<T>, tag: String, label: (T) -> String, modifier: Modifier, hint: String?,
    optionTag: (T) -> String, onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().heightIn(min = PICK_HEIGHT).clip(rowCut(MaterialTheme.shapes.small))
            .clickable(onClickLabel = "Change $name", role = Role.DropdownList) { open = true }.testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        Column(Modifier.weight(1f)) {
            SettingName(name)
            if (hint != null) Hint(hint)
        }
        SettingValue(label(value), Modifier.widthIn(max = PICK_VALUE_MOST).testTag("$tag-value"))
        Icon(Icons.Rounded.UnfoldMore, null, tint = settingValueColor(), modifier = Modifier.size(PICK_ICON))
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.Page).padding(bottom = Space.Page).testTag("$tag-list")) {
                HubGroupLabel(name, Modifier.padding(horizontal = Space.Small).padding(bottom = Space.Small))
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup(), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                    choices.forEach { c ->
                        val on = c == value
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = PICK_LIST_ROW).clip(MaterialTheme.shapes.medium)
                                .background(if (on) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                                .selectable(selected = on, role = Role.RadioButton) { open = false; if (!on) onPick(c) }
                                .padding(horizontal = Space.Medium)
                                .testTag("$tag-${optionTag(c)}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.Medium),
                        ) {
                            PickMark(on)
                            Text(label(c), style = TextStyles.Body, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

private val PICK_HEIGHT = 44.dp  // spacing: exact
private val PICK_LIST_ROW = 52.dp  // spacing: exact
private val PICK_BORDER = 1.dp  // spacing: exact
private val PICK_RING = 20.dp  // spacing: exact
private val PICK_ICON = IconSize.Normal
private val PICK_VALUE_MOST = 160.dp  // spacing: exact

/**
 * Any number of [choices]: chips, each with a tick when it's on. Chips are for this alone on a settings page, so a
 * chip always means "several of these". Each is tagged "[tag]-[optionTag]".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> PickSeveral(
    name: String?,
    on: Set<T>,
    choices: List<T>,
    tag: String,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    optionTag: (T) -> String = { settingsTag(label(it)) },
    onToggle: (T, Boolean) -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        if (name != null || hint != null) Column {
            if (name != null) SettingName(name)
            if (hint != null) Hint(hint)
        }
        FlowRow(Modifier.tvFocusGroup().testTag(tag), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            choices.forEach { c ->
                val picked = c in on
                SiansaChip(
                    selected = picked,
                    onClick = { onToggle(c, !picked) },
                    label = { Text(label(c)) },
                    leadingIcon = if (picked) ({ Icon(Icons.Rounded.Check, null, Modifier.size(PICK_ICON)) }) else null,
                    modifier = Modifier.testTag("$tag-${optionTag(c)}"),
                )
            }
        }
    }
}

/** How an [ActionRow]'s button looks: one that saves is filled, one that removes is red, any other is quiet. */
internal enum class ActionKind { PLAIN, SAVES, REMOVES }

/**
 * Something that happens when it's pressed: what it does ([name], and [hint]: how much it clears, what follows) and a
 * button of one word ([button]). [result] is what came of it ("✓ Connected", "✗ No answer"), under the name.
 */
@Composable
internal fun ActionRow(
    name: String,
    button: String,
    tag: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
    kind: ActionKind = ActionKind.PLAIN,
    enabled: Boolean = true,
    result: String? = null,
    onClick: () -> Unit,
) {
    TvActionRow(onClick = onClick, modifier = modifier.fillMaxWidth()) { ring ->
        Column(Modifier.weight(1f)) {
            SettingName(name)
            if (hint != null) Hint(hint)
            if (result != null) Text(
                result, style = TextStyles.Small,
                color = if (result.startsWith("✗")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("$tag-result"),
            )
        }
        val shown = ring.focusRing().testTag(tag)
        when (kind) {
            ActionKind.SAVES -> Button(onClick = onClick, enabled = enabled, modifier = shown) { Text(button) }
            ActionKind.REMOVES -> OutlinedButton(
                onClick = onClick, enabled = enabled, modifier = shown,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = androidx.compose.foundation.BorderStroke(PICK_BORDER, MaterialTheme.colorScheme.error.copy(alpha = if (enabled) 0.6f else 0.2f)),
            ) { Text(button) }
            // Quiet: grey with the accent's letters, so only a button that saves is filled with the accent.
            ActionKind.PLAIN -> FilledTonalButton(
                onClick = onClick, enabled = enabled, modifier = shown,
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.primary),
            ) { Text(button) }
        }
    }
}

/**
 * A row that opens another page or panel: its name, a line about it, what's set now ([value]) and an arrow; an arrow
 * out of the box when it [leaves] the app for the browser.
 */
@Composable
internal fun PageLink(title: String, line: String?, tag: String, value: String? = null, leaves: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = PICK_HEIGHT).clip(rowCut(MaterialTheme.shapes.small))
            .clickable(onClickLabel = "Open $title", onClick = onClick).focusRing(MaterialTheme.shapes.small).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        // A long value ("Off while Untouched playback is on") goes under the name: beside it, it squeezed the name.
        val beside = !value.isNullOrBlank() && value.length <= VALUE_BESIDE_MOST
        Column(Modifier.weight(1f)) {
            SettingName(title)
            if (!line.isNullOrBlank()) Hint(line)
            if (!value.isNullOrBlank() && !beside) SettingValue(value, Modifier.testTag("$tag-value"), maxLines = 3, align = TextAlign.Start)
        }
        if (beside) SettingValue(value.orEmpty(), Modifier.widthIn(max = PICK_VALUE_MOST).testTag("$tag-value"))
        Icon(
            if (leaves) Icons.AutoMirrored.Rounded.OpenInNew else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            if (leaves) "Opens in the browser" else null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** How far past a row's sides its words may show ([rowCut]). */
internal val ROW_CUT_ROOM = Space.Tight

/**
 * What a settings row that is tapped is cut to: its [shape], for the tap's highlight, with room at each side between
 * its corners. A row's words begin right at its edge, and cut to the shape alone a line's first letter (an I, an A)
 * lost a sliver there. The highlight is the row's own place, so it keeps the shape's round corners.
 */
@Composable
internal fun rowCut(shape: Shape): Shape = remember(shape) { RowCut(shape) }

internal class RowCut(private val shape: Shape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val row = Path().apply { addOutline(shape.createOutline(size, layoutDirection, density)) }
        val room = with(density) { ROW_CUT_ROOM.toPx() }
        // Between the corners, by the roundest of them: a round corner stays as it is.
        val corner = ((shape as? CornerBasedShape)?.let { listOf(it.topStart, it.topEnd, it.bottomStart, it.bottomEnd).maxOf { c -> c.toPx(size, density) } } ?: 0f)
            .coerceAtMost(size.height / 2f)
        val sides = Path().apply { addRect(Rect(-room, corner, size.width + room, size.height - corner)) }
        return Outline.Generic(Path.combine(PathOperation.Union, row, sides))
    }

    override fun equals(other: Any?) = other is RowCut && other.shape == shape
    override fun hashCode() = shape.hashCode()
}

/** An "i" that shows [text], notes about [title], in a dialog. */
@Composable
internal fun InfoButton(title: String, text: String, tag: String) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.material3.IconButton(onClick = { open = true }, modifier = Modifier.testTag(tag)) {
        Icon(Icons.Outlined.Info, "About $title", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(beatsNamed(title)) },
            text = { Text(text, modifier = Modifier.testTag("$tag-text")) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text("OK") } },
        )
    }
}

/** The most letters of a value that go beside a [PageLink]'s name; longer, it goes under it. */
private const val VALUE_BESIDE_MOST = 18

/** The gap between a settings page's groups. */
internal val SETTINGS_GROUP_GAP = Space.Section

/** One action of a [MoreMenu]: its words, icon and test tag; [danger] for Remove and the like (in [RemoveRed]). */
internal class MenuAction(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tag: String,
    val danger: Boolean = false,
    val onClick: () -> Unit,
)

/** A ⋮ button with a card's or row's own actions, the same everywhere in Settings (a server's Remove). */
@Composable
internal fun MoreMenu(description: String, tag: String, actions: List<MenuAction>) {
    var open by remember { mutableStateOf(false) }
    Box {
        MoreButton(description, { open = true }, Modifier.focusRing().testTag(tag), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.forEach { action ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(action.label, color = if (action.danger) RemoveRed else MaterialTheme.colorScheme.onSurface) },
                    leadingIcon = { Icon(action.icon, null, tint = if (action.danger) RemoveRed else MaterialTheme.colorScheme.onSurfaceVariant) },
                    onClick = { open = false; action.onClick() },
                    modifier = Modifier.testTag(action.tag),
                )
            }
        }
    }
}
