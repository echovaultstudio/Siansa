package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import app.siansa.data.PictureColours

/*
 * How Home's cards are painted. One way for all of them ([cardPaint]): a hero, a tile, a shortcut, a line of a list, Your
 * listening and On this day. Where their colour comes from is Home's Colour, or the row's own ([LocalPictureColours]),
 * and how strong it is Home's Intensity ([LocalCardStrength]).
 */

/** How strong the cards being drawn are: Home's Intensity on Home and the Portal's Your Sound, [CardStrength.FULL] everywhere else. */
val LocalCardStrength = compositionLocalOf { CardStrength.FULL }

/** How to fill a card: a solid under a wash (either may be all there is), and what its words are drawn in. */
class CardPaint(
    val base: Color, val wash: Brush?, val text: Color, val faint: Color,
    /** The three lights over [base] of a card on Glow or Aura ([glowCardPaint]); none for any other paint. */
    val lights: List<Color> = emptyList(),
    /** Without a colour ([PictureColours.NONE]): a box as the page's other boxes are, its words in the theme's inks. */
    val plain: Boolean = false,
    /** Without a box as well: nothing is filled, and the picture on it goes out into whatever is behind the card. */
    val open: Boolean = false,
    /** Whether [lights] are Aura's, not a glow's. */
    val aura: Boolean = false,
)

/**
 * The paint of a card on Home: the colour of the [picture] on it, or its [own] two with none (a radio, a genre). Its
 * Colour ([LocalPictureColours]) may say otherwise: Glow or Aura, its picture's colours as soft lights, or None, no colour
 * ([plainCardPaint]; [melts]: its words stand on its picture's fade). A card drawn for white words all over (Your
 * listening) isn't [plainable]: with None it keeps its cover's colour. [songIds] aren't read: a card's
 * colour is its picture's alone.
 */
@Composable
fun cardPaint(own: Pair<Color, Color>, picture: String? = null, songIds: List<String> = emptyList(), melts: Boolean = false, plainable: Boolean = true): CardPaint {
    if (LocalPictureColours.current == PictureColours.NONE && plainable) return plainCardPaint(open = melts && picture != null)
    if (LocalPictureColours.current.lights) return glowCardPaint(own, picture)
    return coverCardPaint(if (picture != null) coverSeed(picture) else own.first, strength = LocalCardStrength.current)
}

/**
 * A card without a colour: a box as every other box on the page is, glass or solid as the Design lab's Surfaces says
 * ([glassBoxFill], edged by [cardFill]), its words in the theme's inks. [open]: its words stand on its picture's fade,
 * so there's no box and nothing is filled: the picture goes out into the page behind it, whatever colour that is there.
 */
@Composable
internal fun plainCardPaint(open: Boolean): CardPaint {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val box = glassBoxFill
    return remember(scheme, box, open) {
        if (open) CardPaint(Color.Transparent, null, scheme.onBackground, scheme.onSurfaceVariant, plain = true, open = true)
        else CardPaint(box, null, scheme.onSurface, scheme.onSurfaceVariant, plain = true)
    }
}

/** Whether the picture going out into this card is made a little darker first, for white words: not under dark words. */
internal fun CardPaint.shadesPicture(): Boolean = !plain || text.luminance() > 0.5f

/** The ink of a name on a picture: white on the picture's own colour, the theme's where the picture goes out into the page. */
@Composable
internal fun nameInk(): Color = if (LocalPictureColours.current == PictureColours.NONE) androidx.compose.material3.MaterialTheme.colorScheme.onBackground else Color.White

/**
 * A card whose Colour is Glow or Aura: its [picture]'s main colour and two more of its own as soft lights, as now playing's
 * background has them, or its [own] two without a picture. As bright and as full of colour as every other card
 * ([cardLights]). With Aura those lights are calmer ([CoverPaint.cardAura]).
 */
@Composable
internal fun glowCardPaint(own: Pair<Color, Color>, picture: String?): CardPaint {
    // A picture not read yet is a quiet grey, as on every card ([coverSeed]).
    val main = if (picture != null) coverSeed(picture) else own.first
    val others = if (picture != null) rememberCardTones(picture)?.others.orEmpty() else listOf(own.second)
    val strength = LocalCardStrength.current
    val aura = LocalPictureColours.current == PictureColours.AURA
    return remember(main, others, strength, aura) {
        val lights = if (aura) CoverPaint.cardAura(main, others, strength) else cardLights(main, others, strength)
        CardPaint(if (aura) auraGround(lights) else cardGround(lights, strength), null, Color.White, Color.White.copy(alpha = CARD_SECOND_LINE), lights, aura = aura)
    }
}

/**
 * The paint of every card with a colour, whether a picture's, a mood's or its own (a radio, a genre): [top]'s hue,
 * running from the top left into the deep end of [foot]'s, under white words ([CoverPaint.card]). All of them are as
 * bright and as strong as each other, on a light page as on a dark one.
 */
internal fun coverCardPaint(top: Color, foot: Color = top, strength: CardStrength = CardStrength.FULL): CardPaint {
    val (a, b) = CoverPaint.card(top, foot, strength)
    return CardPaint(a, Brush.linearGradient(listOf(a, b)), Color.White, Color.White.copy(alpha = CARD_SECOND_LINE))
}

private const val CARD_SECOND_LINE = 0.85f

/** How white words stand out on [fill] (WCAG's ratio, 1 to 21). */
internal fun whiteContrast(fill: Color): Float = 1.05f / (fill.luminance() + 0.05f)

/** Where a card's glow stands: it doesn't drift as now playing's does. */
internal const val GLOW_STILL = 0.3f

/**
 * Fills a card with [paint] in [shape] as a pane of glass: the solid, the wash over it, then the edge and top light.
 * One without a colour is a box of the page's, with a box's own edge ([glassBoxEdge]); one without a box isn't filled.
 */
@Composable
fun Modifier.cardFill(paint: CardPaint, shape: Shape): Modifier = when {
    paint.open -> this
    paint.plain -> background(paint.base, shape).glassBoxEdge(shape)
    else -> cardColour(paint, shape).glassEdge(shape)
}

/** [paint] alone in [shape], without the pane's edge: for a picture on a card. */
internal fun Modifier.cardColour(paint: CardPaint, shape: Shape): Modifier {
    // The wash on a fresh Modifier: on `this` it would carry the chain before it (the card's padding) a second time,
    // and paint the wash a padding's width inside the solid.
    val wash = paint.wash?.let { Modifier.background(it, shape) } ?: Modifier
    val glow = if (paint.lights.isEmpty()) Modifier else Modifier.clip(shape).drawBehind { drawLights(paint.lights, GLOW_STILL, CARD_GLOW, paint.aura) }
    return background(paint.base, shape).then(wash).then(glow)
}
