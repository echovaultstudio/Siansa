package app.siansa.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** A quick pick: ten fit across a phone. */
private val QUICK_SIZE = 30.dp

/** The even gap between the parts of the "Your colour" picker. */
internal val PICKER_GAP = Space.Page

/**
 * Quick picks under the hue slider: red, orange, yellow, green, teal, indigo, purple and pink, then white and black, whose buttons stay as near white or black as can still be seen on each page.
 */
internal val QUICK_COLOURS = listOf(
    0xFFE53935, 0xFFF4511E, 0xFFF6BF26, 0xFF33B679, 0xFF0E9AA7, 0xFF3F51B5, 0xFF8E24AA, 0xFFD81B60, 0xFFFFFFFF, 0xFF000000,
).map { it.toInt() }

/**
 * "Your colour" (issue #148, step 2): pick one colour with the hue slider, a quick pick or a hex code, and
 * Siansa builds the light and dark theme from it, previewed side by side before it's used.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YourColourSheet(start: Int, onDismiss: () -> Unit, onUse: (Int) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        YourColourPicker(start, onCancel = onDismiss, onUse = onUse, modifier = Modifier.padding(horizontal = Space.Page).padding(bottom = Space.Section))
    }
}

/**
 * The accent the app will have with [seed] as "Your colour" ([selection] being the accent picked under Theme), on
 * [page]: the same the previews show. The picker's own buttons, code box and slider take it as the colour changes, so
 * it can be seen on the page before it's used (issue #1796).
 */
internal fun pickedAccent(selection: SelectionColour, seed: Int, page: Color, dark: Boolean): Color {
    val grey = ThemeTones.isGrey(seed)
    val themeColour = ThemeTones.scheme(seed, dark, mono = grey, ink = grey).toScheme(dark).primary
    return previewAccent(selection, themeColour, page, dark)
}

/** The picker itself (also used on its own by the spacing test). */
@Composable
internal fun YourColourPicker(start: Int, onCancel: () -> Unit, onUse: (Int) -> Unit, modifier: Modifier = Modifier) {
    var seed by remember { mutableIntStateOf(start) }
    var hex by remember { mutableStateOf(ThemeTones.toHex(start)) }
    // A new colour keeps the opacity already chosen (issue #181).
    fun pick(c: Int) {
        seed = ThemeTones.withOpacity(c, ThemeTones.opacityOf(seed))
        hex = ThemeTones.toHex(c)
    }
    val choice = LocalChoice.current
    val page = MaterialTheme.colorScheme.surface
    val dark = isDark(choice)
    val accent = remember(seed, choice.selection, page, dark) { pickedAccent(choice.selection, seed, page, dark) }
    val onAccent = remember(accent) { onSelectionColourOf(accent) }
    WithAccent(accent, onAccent) {
        // The selected colour too (the slider's marks on its filled part), as the app sets it from the same colour.
        MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = accent, onPrimary = onAccent, secondaryContainer = accent, onSecondaryContainer = onAccent)) {
            PickerParts(seed, hex, onHex = { hex = it }, onSeed = { seed = it }, pick = ::pick, onCancel, onUse, modifier)
        }
    }
}

/** The picker's parts, in the colour being picked ([YourColourPicker]). */
@Composable
private fun PickerParts(
    seed: Int,
    hex: String,
    onHex: (String) -> Unit,
    onSeed: (Int) -> Unit,
    pick: (Int) -> Unit,
    onCancel: () -> Unit,
    onUse: (Int) -> Unit,
    modifier: Modifier,
) {
    Column(modifier.testTag("picker"), verticalArrangement = Arrangement.spacedBy(PICKER_GAP)) {
        Column {
            Text("Your colour", style = TextStyles.Title, fontWeight = FontWeight.Bold)
            Text(
                "Pick one colour. Siansa makes the rest of the theme from it, in light and dark.",
                style = TextStyles.Detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Space.Tight),
            )
        }

        HueSlider(ThemeTones.hueOf(seed), onHue = { pick(ThemeTones.fromHue(it)) }, Modifier.testTag("hue"))

        Row(Modifier.fillMaxWidth().testTag("quick"), horizontalArrangement = Arrangement.SpaceBetween) {
            QUICK_COLOURS.forEach { c ->
                val selected = (c and 0xFFFFFF) == (seed and 0xFFFFFF)
                Box(
                    Modifier
                        .size(QUICK_SIZE)
                        .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape).padding(3.dp) else Modifier)  // spacing: exact (the ring around the chosen colour)
                        .clip(CircleShape)
                        .background(Color(c))
                        // White and black have an edge, so each shows on the page that's its own colour.
                        .then(if (ThemeTones.isGrey(c)) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape) else Modifier)
                        .selectable(selected, role = Role.RadioButton) { pick(c) }
                        .semantics { contentDescription = ThemeTones.toHex(c) },
                )
            }
        }

        OutlinedTextField(
            value = hex,
            onValueChange = { text ->
                onHex(text.take(7))
                ThemeTones.parseHex(text)?.let { onSeed(ThemeTones.withOpacity(it, ThemeTones.opacityOf(seed))) }
            },
            singleLine = true,
            isError = ThemeTones.parseHex(hex) == null,
            label = { Text("Colour code") },
            leadingIcon = { Box(Modifier.size(20.dp).clip(RoundedCornerShape(Corner.Piece)).background(Color(seed))) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth().testTag("hex"),
            shape = FieldShape.Line,
        )

        OpacitySlider(seed, onChange = { onSeed(ThemeTones.withOpacity(seed, it)) }, Modifier.testTag("opacity"))

        Row(Modifier.fillMaxWidth().testTag("previews"), horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            ColourPreview(seed, dark = false, Modifier.weight(1f))
            ColourPreview(seed, dark = true, Modifier.weight(1f))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(Modifier.width(Space.Small))
            Button(
                onClick = { onUse(seed) },
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                modifier = Modifier.testTag("useColour"),
            ) { Text("Use this colour") }
        }
    }
}

/** A rainbow bar to drag or tap along; the thumb shows the hue of the current colour. */
@Composable
private fun HueSlider(hue: Double, onHue: (Double) -> Unit, modifier: Modifier = Modifier) {
    val rainbow = remember { (0..12).map { Color(ThemeTones.fromHue(it * 30.0)) } }
    BoxWithConstraints(modifier.fillMaxWidth().height(36.dp)) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        fun at(x: Float) = onHue((x / widthPx).coerceIn(0f, 1f) * 360.0)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .pointerInput(widthPx) { detectTapGestures { at(it.x) } }
                .pointerInput(widthPx) { detectDragGestures { change, _ -> at(change.position.x) } }
                .semantics { contentDescription = "Hue" },
        ) {
            drawRoundRect(Brush.horizontalGradient(rainbow), cornerRadius = CornerRadius(size.height / 2))
        }
        val thumb = 30.dp
        Box(
            Modifier
                .offset { IntOffset(((hue / 360.0) * widthPx).roundToInt() - (thumb.toPx() / 2).roundToInt(), (3.dp).roundToPx()) }
                .size(thumb)
                .clip(CircleShape)
                .background(Color.White)
                .padding(3.dp)  // spacing: exact (the hue thumb's white ring)
                .clip(CircleShape)
                .background(Color(ThemeTones.fromHue(hue))),
        )
    }
}

/** A small mini player and two chips in [seed]'s light or dark theme. */
@Composable
private fun ColourPreview(seed: Int, dark: Boolean, modifier: Modifier) {
    val scheme = themeScheme(ThemeColours.YOURS, dark, seed = seed)
    // The play button as the app would draw it with this colour: the accent that's picked, or this colour itself with
    // "Match theme", in the shade for this preview's page (not the page behind it; Gitar's review of #1728).
    val accent = previewAccent(LocalChoice.current.selection, scheme.primary, scheme.surface, dark)
    Surface(
        shape = RoundedCornerShape(Corner.Card),
        color = scheme.surface,
        modifier = modifier.border(1.dp, scheme.outlineVariant, RoundedCornerShape(Corner.Card)),
    ) {
        // A miniature of the app, so the small steps: with the full-size ones its song name didn't fit.
        Column(Modifier.padding(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
            Text(if (dark) "Dark" else "Light", style = TextStyles.Small.medium, color = scheme.onSurfaceVariant)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Piece)).background(scheme.surfaceContainerHighest).padding(Space.Tight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(Corner.Piece)).background(Brush.linearGradient(listOf(Color(0xFF6B4FA8), Color(0xFF2B6AA8)))))
                Text("Midnight City", style = TextStyles.Small.medium, color = scheme.onSurface, maxLines = 1,
                    modifier = Modifier.weight(1f).padding(horizontal = Space.Tight))
                Box(Modifier.size(26.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(IconSize.Small), tint = onSelectionColourOf(accent))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                listOf("Chill", "Focus").forEach {
                    Text(
                        it,
                        style = TextStyles.Small.medium,
                        color = scheme.onSecondaryContainer,
                        modifier = Modifier.clip(CircleShape).background(scheme.secondaryContainer).padding(horizontal = Space.Medium, vertical = Space.Tight),
                    )
                }
            }
        }
    }
}

/**
 * How strongly the colour shows in the theme (issue #181): 100 % is the colour as picked, lower lays it more
 * thinly, towards grey. Text stays as readable at every opacity.
 */
@Composable
private fun OpacitySlider(seed: Int, onChange: (Double) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Opacity", style = TextStyles.Detail.medium, modifier = Modifier.weight(1f))
            Text(ThemeTones.opacityLabel(seed), style = TextStyles.Detail.medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            colors = sliderColours(),
            value = ThemeTones.opacityOf(seed).toFloat(),
            onValueChange = { onChange(it.toDouble()) },
            valueRange = ThemeTones.MIN_OPACITY.toFloat()..1f,
            // Steps of 5 %: 20, 25 … 100.
            steps = ((1.0 - ThemeTones.MIN_OPACITY) * 20).roundToInt() - 1,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Opacity" },
        )
        Text(
            "How strongly your colour shows. Lower is softer, closer to grey.",
            style = TextStyles.Small,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
