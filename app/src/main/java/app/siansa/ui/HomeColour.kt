package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag as semanticsTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.data.AppSettings
import app.siansa.data.PictureColours

/*
 * The colour of Home's cards, chosen once for all of Home in Arrange Home (with how strong it is), and for one row under
 * its cog: the same choices and the same swatches in both.
 */

/** A row's Colour, as its cog offers it: Home's ([HOME], as every row comes), or one of its own ([own]). */
internal enum class RowColour(val id: String, val label: String, val own: PictureColours?) {
    HOME("home", "As Home", null),
    COVER("cover", PictureColours.COVERS.label, PictureColours.COVERS),
    GLOW("glow", PictureColours.GLOW.label, PictureColours.GLOW),
    MOOD("mood", PictureColours.MOOD.label, PictureColours.MOOD);

    companion object {
        /** What a row has: its [own] colour, or Home's with none. */
        fun of(own: PictureColours?): RowColour = entries.first { it.own == own?.now }
    }
}

/** What Mood needs, said where it's chosen and there's nothing to read a song's mood from. */
internal const val MOOD_NEEDS = "Needs Siansa Beats or AudioMuse-AI. Until then cards keep their cover's colour."

/** The swatches of a row's Colour: As Home (drawn as [home] is) and the three of its own. [onPick] gets null for As Home. */
@Composable
internal fun RowColourPicker(own: PictureColours?, home: PictureColours, modifier: Modifier = Modifier, moodKnown: Boolean = true, onPick: (PictureColours?) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        ColourSwatches(RowColour.entries, RowColour.of(own), { it.own ?: home }, { it.label }, { "rowColour-${it.id}" }, Modifier.testTag("rowColours")) { onPick(it.own) }
        MoodNeeds(own ?: home, moodKnown)
    }
}

@Composable
private fun MoodNeeds(colour: PictureColours, known: Boolean) {
    if (colour == PictureColours.MOOD && !known) {
        Text(MOOD_NEEDS, Modifier.padding(top = Space.Small).testTag("moodNeeds"), style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Home's own Colour, in Arrange Home: one line with what's chosen, opened by a tap to three cards as Home draws them now
 * ([samples]), the swatches and the Intensity slider. The cards change while the slider moves, as Home itself is behind
 * this page; what it's set to is kept when the finger lets go. [apart] rows have a colour of their own, and [onAllAsHome] gives
 * them Home's.
 */
@Composable
internal fun HomeColourPart(
    colour: PictureColours,
    intensity: Int,
    onColour: (PictureColours) -> Unit,
    onIntensity: (Int) -> Unit,
    modifier: Modifier = Modifier,
    samples: List<ColourSample> = emptyList(),
    apart: Int = 0,
    onAllAsHome: () -> Unit = {},
    moodKnown: Boolean = true,
    opened: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(opened) }
    var at by remember(intensity) { mutableIntStateOf(intensity) }
    Column(modifier.fillMaxWidth().testTag("homeColour")) {
        ValueLine("Colour", colour.label, open, "homeColourLine", swatch = { ColourDot(colour) }) { open = !open }
        if (!open) return@Column
        ColourSamples(samples, colour, CardStrength.of(at), Modifier.padding(bottom = Space.Small))
        ColourSwatches(PictureColours.OFFERED, colour, { it }, { it.label }, { "homeColour-${it.id}" }, Modifier.testTag("homeColours"), onPick = onColour)
        MoodNeeds(colour, moodKnown)
        SheetSlider("Intensity", at, 0..AppSettings.HOME_INTENSITY_MAX, "homeIntensity", listOf("${AppSettings.HOME_INTENSITY_MAX}"), { "$it" },
            Modifier.padding(vertical = Space.Small), step = INTENSITY_STEP, onDone = { onIntensity(at) }) { at = it }
        if (apart > 0) Row(Modifier.tvFocusGroup(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Text(if (apart == 1) "1 row has its own colour" else "$apart rows have their own colour", Modifier.weight(1f).testTag("homeColoursApart"),
                style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onAllAsHome, modifier = Modifier.focusRing().testTag("homeColoursAll")) { Text("All as Home") }
        }
    }
}

private const val INTENSITY_STEP = 5

/** Something of yours to try a colour on: its name and its cover. */
data class ColourSample(val title: String, val cover: String?)

/** What a sample is when there's nothing of yours yet, and with Mood, whose colour isn't its cover's: the colours it has. */
private class SampleLook(val title: String, val own: Pair<Color, Color>, val mood: Color)

private val SAMPLES = listOf(
    SampleLook("Chill", Color(0xFF2E8B9A) to Color(0xFF143A52), MOODS.first { it.label == "Relaxed" }.colour),
    SampleLook("Party", Color(0xFFD6338A) to Color(0xFF4A1470), MOODS.first { it.label == "Party" }.colour),
    SampleLook("Morning", Color(0xFFF2B33D) to Color(0xFFD9542B), MOODS.first { it.label == "Happy" }.colour),
)

/** Three small cards side by side, painted as Home's are in [colour] and [strength]: a picture going out into the card, and a name on it. */
@Composable
internal fun ColourSamples(samples: List<ColourSample>, colour: PictureColours, strength: CardStrength, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalPictureColours provides colour, LocalCardStrength provides strength) {
        // Only to look at: TalkBack reads the choices themselves.
        Row(modifier.fillMaxWidth().clearAndSetSemantics { semanticsTag = "homeColourSamples" }, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            SAMPLES.forEachIndexed { i, look -> SampleCard(samples.getOrNull(i) ?: ColourSample(look.title, null), look, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SampleCard(sample: ColourSample, look: SampleLook, modifier: Modifier) {
    val shape = glassPieceShape
    val paint = if (LocalPictureColours.current == PictureColours.MOOD) coverCardPaint(look.mood, strength = LocalCardStrength.current) else cardPaint(look.own, sample.cover)
    Box(modifier.height(SAMPLE_HEIGHT).clip(shape).cardFill(paint, shape)) {
        val picture = Modifier.fillMaxWidth().height(SAMPLE_PICTURE).heroFade()
        if (sample.cover != null) LocalCoverDraw.current(sample.cover, 300, picture, RectangleShape, null)
        else Box(picture.background(Brush.linearGradient(listOf(look.own.first, look.own.second))))
        Text(sample.title, Modifier.align(Alignment.BottomStart).padding(Space.Small), style = TextStyles.Small.medium, fontWeight = FontWeight.ExtraBold,
            color = paint.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val SAMPLE_HEIGHT = 104.dp
private val SAMPLE_PICTURE = 88.dp

/** One small card in [colour], beside a row's name at the top of its cog. */
@Composable
internal fun RowColourSample(colour: PictureColours, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(Corner.Piece)) {
    CompositionLocalProvider(LocalPictureColours provides colour) {
        val look = SAMPLES[1]
        val paint = if (colour == PictureColours.MOOD) coverCardPaint(look.mood, strength = LocalCardStrength.current) else cardPaint(look.own)
        Box(modifier.clip(shape).cardFill(paint, shape).testTag("rowColourSample"), contentAlignment = Alignment.BottomStart) {
            Column(Modifier.padding(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Box(Modifier.fillMaxWidth(0.8f).height(6.dp).clip(CircleShape).background(paint.text))
                Box(Modifier.fillMaxWidth(0.55f).height(4.dp).clip(CircleShape).background(paint.faint))
            }
        }
    }
}

/** The small round swatch on a Colour line: a wheel of the colour's own. */
@Composable
internal fun ColourDot(colour: PictureColours, size: Dp = DOT) {
    Box(Modifier.size(size).clip(CircleShape).background(swatchBrush(colour)))
}

private val DOT = 18.dp

/** [colour]'s swatch as a fill: one colour running into its deep end, or a wheel of several. */
@Composable
private fun swatchBrush(colour: PictureColours): Brush = remember(colour) {
    swatchOf(colour).let { if (it.size > 2) Brush.sweepGradient(it + it.first()) else Brush.verticalGradient(it) }
}

/**
 * Colours to pick by eye (issue #1347): each a round swatch named under it; [chosen] ringed and named in bold. Evenly
 * spread, three or four to a row.
 */
@Composable
internal fun <T> ColourSwatches(
    options: List<T>,
    chosen: T,
    colour: (T) -> PictureColours,
    label: (T) -> String,
    tag: (T) -> String,
    modifier: Modifier = Modifier,
    onPick: (T) -> Unit,
) {
    Row(modifier.fillMaxWidth().tvFocusGroup().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        options.forEach { c ->
            val on = c == chosen
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(SWATCH_CORNER))
                    .selectable(selected = on, role = Role.RadioButton) { onPick(c) }
                    .focusRing(RoundedCornerShape(SWATCH_CORNER))
                    .padding(vertical = Space.Small).testTag(tag(c)),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Small),
            ) {
                Box(
                    Modifier.size(SWATCH)
                        .border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .padding(Space.Tight).clip(CircleShape)
                        .background(swatchBrush(colour(c))),
                )
                Text(label(c), style = TextStyles.Small.medium, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private val SWATCH = 52.dp
private val SWATCH_CORNER = Corner.Card
