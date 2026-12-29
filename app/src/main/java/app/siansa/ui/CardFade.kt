package app.siansa.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/*
 * One fade for every card with a picture: the picture goes out into the card's own colour ([CoverPaint.card]) as a hero's
 * does, under the card's words. Also how a cover Siansa Beats drew sits on a card: its pictures, on that same colour.
 */

/** Whether the picture being drawn goes out into the card under its name; not the discs, which stand clear of it. */
private val LocalCardFade = compositionLocalOf { true }

/** The hero's fade: how much of the picture is left, and how dark it is made, [t] of the way down it. */
private fun left(t: Float): Float = shareAt(HERO_FADE_SHARES, t)
private fun shade(t: Float): Float = shareAt(HERO_SHADE_SHARES, t)

/** [colour] as strong as [much] says between [from] and [to] px down. */
private class DownBrush(val from: Float, val to: Float, val much: (Float) -> Float) : ShaderBrush() {
    override fun createShader(size: androidx.compose.ui.geometry.Size) = seeThrough(from, to, Color.Black, much)
}

/**
 * Behind a name at a card's foot, its words [wordsAt] under this one's top: the picture going out into the card's own
 * colour as a hero's does, the words where a hero's are on its fade. The fade is as long as the card is high: [high], or its width on a square.
 * [clear]: where a card has no colour, nothing is painted: as much of the picture as the colour would have covered is cut
 * out, so what's behind the card shows there, a page's top colour too. It is cut out of the layer it's drawn in, so the
 * card or the picture has to be in one of its own ([meltLayer]).
 */
@Composable
internal fun Modifier.cardFoot(first: Color, second: Color, wordsAt: Dp, high: Dp? = null, clear: Boolean = false): Modifier {
    if (!LocalCardFade.current) return this
    val (a, b) = CoverPaint.card(first, second, LocalCardStrength.current)
    return drawWithCache {
        val long = high?.toPx() ?: size.width
        val start = wordsAt.toPx() - WORDS_ON_FADE * long
        val card = Rect(0f, size.height - long, size.width, size.height)
        fun paint(brush: Brush, mode: BlendMode = BlendMode.SrcOver) = Paint().apply { brush.applyTo(card.size, this, 1f); blendMode = mode }
        if (clear) {
            val cut = paint(DownBrush(start, start + long) { 1f - left(it) }, BlendMode.DstOut)
            return@drawWithCache onDrawBehind { drawIntoCanvas { canvas -> canvas.drawRect(card, cut) } }
        }
        val dark = paint(DownBrush(start, start + long, ::shade))
        val ground = paint(Brush.linearGradient(listOf(a, b), start = card.topLeft, end = card.bottomRight))
        val out = paint(DownBrush(start, start + long) { 1f - left(it) }, BlendMode.DstIn)
        val layer = Paint()
        onDrawBehind {
            drawIntoCanvas { canvas ->
                canvas.drawRect(card, dark)
                canvas.saveLayer(card, layer)
                canvas.drawRect(card, ground)
                canvas.drawRect(card, out)
                canvas.restore()
            }
        }
    }
}

/**
 * Behind a name at a card's foot, in the colour of its picture ([cardFoot]); with no colour
 * ([app.siansa.data.PictureColours.NONE]) the picture goes out into what's behind it.
 */
@Composable
internal fun Modifier.nameFoot(paint: PicturePaint, wordsAt: Dp): Modifier =
    cardFoot(paint.first, paint.first, wordsAt, clear = LocalPictureColours.current == app.siansa.data.PictureColours.NONE)

/**
 * A layer of its own for a card, or a picture, that can go out into what's behind it ([cardFoot]'s clear): what's cut
 * out there is cut out of this layer alone, and the page shows through. Without it ([on] false) it's the plain layer
 * a card has anyway, drawn once and kept while its row scrolls.
 */
internal fun Modifier.meltLayer(on: Boolean): Modifier =
    graphicsLayer { compositingStrategy = if (on) CompositingStrategy.Offscreen else CompositingStrategy.Auto }

/** Where a hero's first words are on its fade. */
private const val WORDS_ON_FADE = 0.67f

/** How a Siansa Beats cover is laid out, from its address: a group of artists in discs, or pictures filling it. */
internal fun beatsDiscs(own: String?): Boolean {
    val mix = own?.takeIf { '#' in it }?.substringAfter("cover/", "")?.substringBefore('?') ?: return false
    return mix.isNotEmpty() && FILLED.none { it in mix }
}

/** In the address of a cover its pictures fill: a For now, a daily mix, one of On this day's lists. */
private val FILLED = listOf("now-", "daily-", "memory-")

private class Disc(val x: Float, val y: Float, val wide: Float)

/** Where the discs are on a cover without its name, and where they go on one with its name under them. */
private val DISCS = listOf(Disc(0.5f, 0.5f, 0.60f), Disc(0.095f, 0.215f, 0.40f), Disc(0.905f, 0.215f, 0.40f), Disc(0.095f, 0.80f, 0.40f), Disc(0.905f, 0.80f, 0.40f))
private val DISCS_NAMED = listOf(Disc(0.5f, 0.345f, 0.56f), Disc(0.085f, 0.345f, 0.40f), Disc(0.915f, 0.345f, 0.40f))
/** The one in the middle alone, where the picture is small. */
private val DISC_ALONE = listOf(Disc(0.5f, 0.5f, 0.76f))
private const val DISC_RING = 0.014f
private const val DISC_INSIDE = 0.985f

/**
 * The artists' discs of the cover Siansa Beats drew ([drawn], without its name), taken out of it and set on the card's
 * own [paint], or on what's there already without one: over a name when it's [named], the one in the middle alone when
 * the picture is small. On a picture that isn't square they're where they'd be on a cover that fills it.
 */
@Composable
internal fun BeatsDiscs(drawn: String, paint: CardPaint?, named: Boolean, px: Int, modifier: Modifier, small: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val draw = LocalCoverDraw.current
    BoxWithConstraints(if (paint != null) modifier.cardColour(paint, RectangleShape) else modifier) {
        val side = maxOf(maxWidth, maxHeight)
        val left = (maxWidth - side) / 2
        val top = (maxHeight - side) / 2
        val places = if (small) DISC_ALONE else if (named) DISCS_NAMED else DISCS
        // A layer of their own: the thin ring round each is a cut in the disc behind it, so the card shows there.
        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { for (i in places.indices.reversed()) {
            val from = DISCS[i]
            val to = places[i]
            Box(Modifier.fillMaxSize().drawBehind {
                drawCircle(Color.Black, side.toPx() * (to.wide / 2 + DISC_RING), Offset((left + side * to.x).toPx(), (top + side * to.y).toPx()), blendMode = BlendMode.Clear)
            })
            val wide = side * to.wide * DISC_INSIDE
            val whole = side * (to.wide / from.wide)
            Box(Modifier.offset(left + side * to.x - wide / 2, top + side * to.y - wide / 2).size(wide).clip(CircleShape)) {  // spacing: exact (a disc's place)
                draw(drawn, px, Modifier.wholeAt(wide / 2 - whole * from.x, wide / 2 - whole * from.y, whole), RectangleShape, null)
            }
        } }
        androidx.compose.runtime.CompositionLocalProvider(LocalCardFade provides false) { content() }
    }
}

/** A mix's name on its cover as Siansa Beats writes it: large, in extra bold, on the card's fade. */
@Composable
internal fun BoxScope.BeatsName(name: String, paint: PicturePaint) {
    BoxWithConstraints(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
        val wide = maxWidth
        val letters = with(LocalDensity.current) { (wide * NAME_LETTERS).toSp() }
        val edge = wide * NAME_EDGE
        Box(Modifier.fillMaxWidth().nameFoot(paint, edge).padding(edge)) {  // spacing: exact (part of the picture)
            WholeWordsText(name, TextStyles.Headline.copy(fontSize = letters, lineHeight = letters * 1.05f, fontWeight = FontWeight.ExtraBold), color = nameInk(), maxLines = 3)
        }
    }
}

private const val NAME_LETTERS = 0.13f
private const val NAME_EDGE = 0.066f

/** [side] square with its top left at [x], [y] of what it's in, however much larger it is. */
private fun Modifier.wholeAt(x: Dp, y: Dp, side: Dp): Modifier = layout { measurable, constraints ->
    val px = side.roundToPx()
    val placed = measurable.measure(Constraints.fixed(px, px))
    layout(constraints.maxWidth, constraints.maxHeight) { placed.place(x.roundToPx(), y.roundToPx()) }
}
