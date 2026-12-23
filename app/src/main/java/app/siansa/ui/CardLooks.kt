package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import app.siansa.data.CardLook

/*
 * How Home's coloured cards are painted (some were too dominant). Each section of Home provides
 * its [CardLook] here; the cards in it (Today's mix, the book card, the generated tiles) ask [cardPaint] for their
 * fill and text colours, so one choice under Arrange Home repaints them all, and a card's own choice just its own.
 * The shortcut grid never takes part: its tiles are plain already.
 */

/** The look of the cards in the section being drawn; Home's choice where nothing narrower is given. */
val LocalCardLook = compositionLocalOf { CardLook.DEFAULT }

/**
 * The colour of the shortcut tiles in the section being drawn (#1261): null keeps them plain, as they always were; a
 * row's own colour (chosen under its cog) paints them in it.
 */
val LocalShortcutLook = compositionLocalOf<CardLook?> { null }

/** How to fill a card: a solid under a wash (either may be all there is), and what its words are drawn in. */
class CardPaint(
    val base: Color, val wash: Brush?, val text: Color, val faint: Color,
    /** A glow's three lights over [base] ([glowCardPaint]); none for any other paint. */
    val lights: List<Color> = emptyList(),
    /** Whether a large card shows its picture blurred over this ([GlassBackdrop]): not when its row chose its colour. */
    val glass: Boolean = true,
)

/**
 * The paint for a card on Home: glass over the colour of its [picture] (the card's artwork), or over [colors], its own
 * two, when it has none. [colors] are also kept for the shortcut tiles' chosen colours ([shortcutPaint]).
 *
 * A row whose Colour is Mood ([chosenPaint]) or Glow ([glowCardPaint]) fills the card with that; [songIds] are the
 * card's songs, for Mood.
 */
@Composable
fun cardPaint(
    colors: Pair<Color, Color>,
    picture: String? = null,
    label: String = "card",
    songIds: List<String> = emptyList(),
    // False for a shortcut tile, which takes its row's set itself or keeps its own colours ([shortcutPaint]).
    rowSet: Boolean = true,
): CardPaint {
    if (CardTrial.on) return trialPaint(if (picture != null) trialSeed(picture) else colors.first)
    if (rowSet) chosenPaint(label, songIds, colors)?.let { return richCardPaint(it.first, it.second, glass = false) }
    if (LocalPictureColours.current == app.siansa.data.PictureColours.GLOW) return glowCardPaint(colors, picture)
    // A card with no picture is filled with its own two colours; with one, with its picture's colour in their style.
    if (picture == null) return ownCardPaint(colors)
    return richCardPaint(rememberHeaderTint(picture, label))
}

/**
 * The paint of a card that is a pane of glass over its own picture ([GlassBackdrop]): a hero, Shortcuts' wide card. The
 * row's Colour when it has one: Mood from [songIds], Glow from the picture's own ([tones]); else a quiet grey until the
 * [cover] shows, its colour where a phone can't blur it, or the card's own [colors] when it has no cover.
 */
@Composable
internal fun paneCardPaint(colors: Pair<Color, Color>, cover: String?, label: String, songIds: List<String>, tones: String? = cover): CardPaint {
    // In a strength being tried: over the picture it shows, in that picture's colour.
    if (CardTrial.on) return if (cover != null) trialPaint(trialSeed(cover), glass = true) else trialPaint(colors.first)
    val chosen = shortcutColours(label, songIds)
    return when {
        LocalPictureColours.current == app.siansa.data.PictureColours.GLOW -> glowCardPaint(colors, tones)
        chosen != null -> richCardPaint(chosen.first, chosen.second, glass = false)
        cover == null -> ownCardPaint(colors)
        canBlur -> richCardPaint(NO_ARTIST_TINT)
        else -> richCardPaint(rememberHeaderTint(tones, label))
    }
}

/**
 * A card whose row's Colour is Glow: its [picture]'s main colour and two more of its own as soft lights, as now playing's
 * background has them ([playingLights]), or [own]'s two without a picture. As bright as white words read on, whatever
 * the colours are.
 */
@Composable
internal fun glowCardPaint(own: Pair<Color, Color>, picture: String?): CardPaint {
    val read = picture?.let { rememberCoverTones(it) }?.takeIf { it.main != Color.Unspecified }
    val glow = glowCard
    return remember(read, own, glow) {
        val lights = playingLights(read ?: CoverTones(own.first, own.first, listOf(own.second)), own.first, glow)
        CardPaint(glowGround(lights, glow), null, Color.White, Color.White.copy(alpha = 0.85f), lights, glass = false)
    }
}

/** How bright a card's glow is, of now playing's range: white words stand out on it at 4.5 to 1. */
internal const val GLOW_CARD = 0.45f

/**
 * A card filled with its own two colours as they are (docs/glass/rules.md › The card colour): the bright one at the
 * top left running into the deep one at the bottom right, under white words, as a radio or a genre has always been.
 * A pair too pale for white words is brought to the same style first ([richCardPaint]).
 */
internal fun ownCardPaint(colors: Pair<Color, Color>): CardPaint =
    if (CardTrial.on) trialPaint(colors.first)
    else if (wordsDarkOn(colors)) richCardPaint(colors.first, colors.second)
    else CardPaint(colors.first, Brush.linearGradient(listOf(colors.first, colors.second)), Color.White, Color.White.copy(alpha = 0.85f))

/**
 * The paint of a card whose colour comes from a picture or a mood: [top]'s hue made as rich as a card's own colours
 * are ([richCardColour]), running into the deep end of [foot]'s hue (of its own, a little round the colour wheel, when
 * there is one colour only), under white words. The same on a light page as on a dark one.
 */
internal fun richCardPaint(top: Color, foot: Color = top, glass: Boolean = true): CardPaint {
    if (CardTrial.on) return trialPaint(top, foot, glass)
    val a = richCardColour(top)
    val b = richCardColour(foot, deep = true, turn = if (foot == top) RICH_TURN else 0f)
    return CardPaint(a, Brush.linearGradient(listOf(a, b)), Color.White, Color.White.copy(alpha = 0.85f), glass = glass)
}

/**
 * [tint] as a card's colour, in the style of the colours cards are given ([tileColors]): its own hue, strong and of a
 * middling brightness, so a row of cards reads as one family whatever their covers. The brightness comes down, hue by
 * hue, until white words read on it ([RICH_CONTRAST] to 1): a yellow ends deeper than a blue. A colour with next to
 * no colour in it (a grey cover) stays grey. [deep]: the far end of the card's fade, much darker, [turn] degrees round
 * the colour wheel from [tint].
 */
internal fun richCardColour(tint: Color, deep: Boolean = false, turn: Float = 0f): Color {
    val r = tint.red
    val g = tint.green
    val b = tint.blue
    val most = maxOf(r, g, b)
    val least = minOf(r, g, b)
    val spread = most - least
    val light = (most + least) / 2f
    val saturation = if (spread == 0f) 0f else spread / (1f - kotlin.math.abs(2f * light - 1f)).coerceAtLeast(0.0001f)
    val own = when {
        spread == 0f -> 0f
        most == r -> 60f * (((g - b) / spread).mod(6f))
        most == g -> 60f * ((b - r) / spread + 2f)
        else -> 60f * ((r - g) / spread + 4f)
    }
    val grey = saturation < RICH_GREY_BELOW
    if (deep) return Color.hsl((own + turn).mod(360f), if (grey) saturation else RICH_DEEP_SATURATION, RICH_DEEP_LIGHTNESS)
    val strength = if (grey) saturation else RICH_SATURATION
    return Color.hsl(own, strength, readableLightness(own, strength, RICH_LIGHTNESS))
}

/** [from], or the nearest brightness under it at which white words read on [hue] at [saturation]. */
private fun readableLightness(hue: Float, saturation: Float, from: Float): Float {
    var lightness = from
    while (lightness > RICH_DEEP_LIGHTNESS && whiteContrast(Color.hsl(hue, saturation, lightness)) < RICH_CONTRAST) lightness -= 0.01f
    return lightness
}

/** How white words stand out on [fill] (WCAG's ratio, 1 to 21). */
internal fun whiteContrast(fill: Color): Float = 1.05f / (fill.luminance() + 0.05f)

/** A card's bright end: how much colour and how bright, as the colours cards are given. */
internal const val RICH_SATURATION = 0.60f
internal const val RICH_LIGHTNESS = 0.46f
/** Its deep end. */
internal const val RICH_DEEP_SATURATION = 0.62f
internal const val RICH_DEEP_LIGHTNESS = 0.20f
/** How far round the colour wheel a card of one colour fades, in degrees. */
internal const val RICH_TURN = 14f
/** Below this much colour a cover counts as grey, and its card is grey too. */
internal const val RICH_GREY_BELOW = 0.12f
/** White words on a card's bright end stand out at least this much; a card's name is large and bold. */
internal const val RICH_CONTRAST = 3f

/** Vivid's swatch and stand-in fade: a full pink to purple, as its sample card. */
internal val VIVID_SAMPLE = Color(0xFFD6338A) to Color(0xFF4A1470)

/**
 * The colour a row's shortcut tiles take: the row's own Card colour when it has one; else Vivid once its
 * Colours are a choice that isn't the covers' own (Glow, Mood), so that choice shows; else none, and the
 * tiles stay plain as they came (#1261).
 */
internal fun shortcutLookOf(cardColour: CardLook?, colours: app.siansa.data.PictureColours?): CardLook? =
    cardColour ?: CardLook.AS_HOME.takeIf { colours != null && colours != app.siansa.data.PictureColours.COVERS }

/**
 * The two colours a shortcut tile's row gives it ([LocalPictureColours]: its songs' moods for a mix, [songIds], or a
 * set), or null when it keeps its own (the covers' colours, or Mood for something that isn't a mix).
 */
@Composable
internal fun shortcutColours(title: String, songIds: List<String> = emptyList()): Pair<Color, Color>? {
    // With songs, their moods or nothing (its own colours until they're read); a set always.
    val palette = rowColours()
    val mood = if (palette == app.siansa.data.PictureColours.MOOD) rememberMoodPaint(songIds) else null
    return (mood ?: setPaint(palette, title))?.let { it.first to it.second }
}

/**
 * A shortcut tile's paint in [look]: in its row's [chosen] colours when it has them ([shortcutColours]), whatever its
 * picture's are, with words that can be read on them; else its picture's or its [own] as before.
 */
@Composable
internal fun shortcutPaint(own: Pair<Color, Color>, chosen: Pair<Color, Color>?, picture: String?, title: String, look: CardLook): CardPaint {
    // A row's own Card colour paints its tiles in it; without one or in Vivid, they take its chosen colours themselves.
    if (chosen == null || (look != CardLook.AS_HOME && look != CardLook.VIVID)) return cardPaint(own, picture, title, rowSet = false)
    return richCardPaint(chosen.first, chosen.second)
}

/** Whether words on a fill of [colours] should be dark: the fill is light where the words begin. */
internal fun wordsDarkOn(colours: Pair<Color, Color>): Boolean =
    (colours.first.luminance() * 2f + colours.second.luminance()) / 3f > 0.42f


/** Where a card's glow stands: it doesn't drift as now playing's does. */
internal const val GLOW_STILL = 0.3f

/** Fills a card with [paint] in [shape] as a pane of glass: the solid, the wash over it, then the edge and top light. */
@Composable
fun Modifier.cardFill(paint: CardPaint, shape: Shape): Modifier {
    // The wash on a fresh Modifier: on `this` it would carry the chain before it (the card's padding) a second time,
    // and paint the wash a padding's width inside the solid.
    val wash = paint.wash?.let { Modifier.background(it, shape) } ?: Modifier
    // Glass: the pane's edge and top light over the fill.
    val glow = if (paint.lights.isEmpty()) Modifier else Modifier.clip(shape).drawBehind { drawGlow(paint.lights, GLOW_STILL, glowCard) }
    return background(paint.base, shape).then(wash).then(glow).glassEdge(shape)
}

/** The sample card's own colours. */
private val SAMPLE_COLOURS = Color(0xFFD6338A) to Color(0xFF4A1470)

/**
 * A small card in [look], for choosing one by eye: an artwork square, two lines and the play
 * circle, as Today's mix. [big] is the one card shown in a cog's dialog; the small ones stand in a row of four.
 */
@Composable
fun CardLookSample(look: CardLook, modifier: Modifier = Modifier, big: Boolean = false, chosen: Boolean = false) {
    val shape = RoundedCornerShape(if (big) Corner.Card else Corner.Piece)
    CompositionLocalProvider(LocalCardLook provides look) {
        val paint = cardPaint(SAMPLE_COLOURS, null)
        Box(
            modifier
                .then(if (chosen) Modifier.border(2.dp, Accent, shape) else Modifier)
                .clip(shape)
                .cardFill(paint, shape)
                .padding(if (big) Space.Medium else Space.Small),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(if (big) 48.dp else 22.dp).clip(RoundedCornerShape(Corner.Piece))
                        .background(Brush.linearGradient(listOf(Color(0xFFE0B030), Color(0xFFC8322A)))),
                )
                Spacer(Modifier.width(if (big) Space.Medium else Space.Small))
                Column(Modifier.weight(1f)) {
                    if (big) {
                        Text("Today's mix", style = TextStyles.Small.medium, color = paint.faint)
                        Text("Sunlight on the windowsill", style = TextStyles.Heading, fontWeight = FontWeight.ExtraBold, color = paint.text, maxLines = 1)
                        Text("40 tracks", style = TextStyles.Small, color = paint.faint)
                    } else {
                        Line(paint.text, 0.8f, 6.dp)
                        Spacer(Modifier.height(Space.Tight))
                        Line(paint.faint, 0.55f, 4.dp)
                    }
                }
                if (big) Spacer(Modifier.width(Space.Small))
                Box(Modifier.size(if (big) 36.dp else 14.dp).clip(CircleShape).background(Accent))
            }
        }
    }
}

/** A line of words, as a bar: [fraction] of the width, [height] tall. */
@Composable
private fun Line(colour: Color, fraction: Float, height: Dp) {
    Box(
        Modifier.fillMaxWidth(fraction).height(height)
            .clip(CircleShape).background(colour),
    )
}

/** Home's card colours to pick from: Your listening's swatches, [chosen] ringed and in bold. */
@Composable
fun CardLookChooser(chosen: CardLook, options: List<CardLook>, modifier: Modifier = Modifier, onPick: (CardLook) -> Unit) {
    ColourSwatches(options, chosen, { cardSwatchFade(it, chosen) }, { it.label }, { "cardLook-${it.id}" }, modifier.testTag("homeCardColours"), onPick = onPick)
}
