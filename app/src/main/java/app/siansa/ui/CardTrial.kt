package app.siansa.ui

import android.content.Context
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.log.AppLog

/*
 * A try-out, only ever on its own branch: Home's cards in three strengths of colour, switched on Home itself. In each,
 * every card takes its colour ([trialPaint]) and its picture's fade ([trialFoot], the hero's) from here, so all of
 * them are as strong as each other. Now leaves the cards as they are.
 */

/** How strong the cards' colour is: how much colour and how bright at the top left, and at the bottom right. */
enum class CardTrial(val label: String, val saturation: Float, val lightness: Float, val deepSaturation: Float, val deepLightness: Float, val glow: Float) {
    NOW("Now", 0f, 0f, 0f, 0f, GLOW_CARD),
    /** Dark, large cards over their own picture, blurred. */
    GLASSY("A", 0.36f, 0.23f, 0.40f, 0.08f, 0.10f),
    BETWEEN("B", 0.50f, 0.36f, 0.56f, 0.14f, 0.28f),
    RICH("C", RICH_SATURATION, RICH_LIGHTNESS, RICH_DEEP_SATURATION, RICH_DEEP_LIGHTNESS, GLOW_CARD);

    companion object {
        /** The one shown now. */
        var shown by mutableStateOf(NOW)
            internal set

        /** Whether one of the three is shown. */
        val on: Boolean get() = shown != NOW

        private const val FILE = "card_trial"
        private const val KEY = "shown"
        private var read = false

        /** The one picked last, once a run. */
        fun load(context: Context) {
            if (read) return
            read = true
            val saved = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)
            shown = entries.firstOrNull { it.name == saved } ?: NOW
        }

        fun pick(context: Context, which: CardTrial) {
            shown = which
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, which.name).apply()
            AppLog.i("Home", "Card colours tried: ${which.label} (${which.name.lowercase()})")
        }
    }
}

/** How bright a card's glow is, in the strength shown. */
internal val glowCard: Float get() = CardTrial.shown.glow

/**
 * A card's fill in [look]: [top]'s hue at the look's strength, running into its deep end in [foot]'s hue (a little
 * round the colour wheel when there's one colour only). White words, the small ones too, read on all of it.
 */
internal fun trialColours(top: Color, foot: Color = top, look: CardTrial = CardTrial.shown): Pair<Color, Color> {
    val (hue, own) = hsl(top)
    val (footHue, footOwn) = hsl(foot)
    val saturation = if (own < RICH_GREY_BELOW) TRIAL_GREY else look.saturation
    var lightness = look.lightness
    while (lightness > look.deepLightness && whiteContrast(Color.hsl(hue.mod(360f), saturation, lightness)) < TRIAL_CONTRAST) lightness -= 0.01f
    val turn = if (foot == top) RICH_TURN else 0f
    val deep = Color.hsl((footHue + turn).mod(360f), if (footOwn < RICH_GREY_BELOW) TRIAL_GREY else look.deepSaturation, look.deepLightness)
    return Color.hsl(hue.mod(360f), saturation, lightness) to deep
}

/** The paint of a card in the strength shown ([trialColours]); [glass]: over its own picture where the look has it. */
internal fun trialPaint(top: Color, foot: Color = top, glass: Boolean = false): CardPaint {
    val (a, b) = trialColours(top, foot)
    return CardPaint(a, Brush.linearGradient(listOf(a, b)), Color.White, Color.White.copy(alpha = 0.85f), glass = glass && CardTrial.shown == CardTrial.GLASSY)
}

private const val TRIAL_GREY = 0.03f
private const val TRIAL_CONTRAST = 4.5f

/** Whether the picture being drawn goes out into the card under its name; not the discs, which stand clear of it. */
private val LocalTrialFade = compositionLocalOf { true }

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
 */
@Composable
internal fun Modifier.trialFoot(first: Color, second: Color, wordsAt: Dp, high: Dp? = null): Modifier {
    if (!LocalTrialFade.current) return this
    val (a, b) = trialColours(first, second)
    return drawWithCache {
        val long = high?.toPx() ?: size.width
        val start = wordsAt.toPx() - WORDS_ON_FADE * long
        val card = Rect(0f, size.height - long, size.width, size.height)
        fun paint(brush: Brush, mode: BlendMode = BlendMode.SrcOver) = Paint().apply { brush.applyTo(card.size, this, 1f); blendMode = mode }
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

/** Behind a name at a card's foot: the fade the card has now in its [deep] shade, or the one being tried. */
@Composable
internal fun Modifier.nameFoot(paint: PicturePaint, wordsAt: Dp): Modifier =
    if (CardTrial.on) trialFoot(paint.first, paint.first, wordsAt) else background(nameFade(paint.deep))

/** Where a hero's first words are on its fade. */
private const val WORDS_ON_FADE = 0.67f

/** How a Siansa Beats cover is laid out, from its address: a group of artists in discs, or pictures filling it. */
internal fun beatsDiscs(own: String?): Boolean {
    val mix = own?.takeIf { '#' in it }?.substringAfter("cover/", "")?.substringBefore('?') ?: return false
    return mix.isNotEmpty() && "now-" !in mix && "daily-" !in mix
}

private class Disc(val x: Float, val y: Float, val wide: Float)

/** Where the discs are on a cover without its name, and where they go on one with its name under them. */
private val DISCS = listOf(Disc(0.5f, 0.5f, 0.60f), Disc(0.095f, 0.215f, 0.40f), Disc(0.905f, 0.215f, 0.40f), Disc(0.095f, 0.80f, 0.40f), Disc(0.905f, 0.80f, 0.40f))
private val DISCS_NAMED = listOf(Disc(0.5f, 0.345f, 0.56f), Disc(0.085f, 0.345f, 0.40f), Disc(0.915f, 0.345f, 0.40f))
private const val DISC_RING = 0.014f
private const val DISC_INSIDE = 0.985f

/**
 * The artists' discs of the cover Siansa Beats drew ([drawn], without its name), taken out of it and set on the card's
 * own colour in the strength shown: over a name when it's [named].
 */
@Composable
internal fun TrialDiscs(drawn: String, tone: Color, named: Boolean, px: Int, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val (a, b) = trialColours(tone)
    val draw = LocalCoverDraw.current
    BoxWithConstraints(modifier.background(Brush.linearGradient(listOf(a, b)))) {
        val side = maxWidth
        val places = if (named) DISCS_NAMED else DISCS
        for (i in places.indices.reversed()) {
            val from = DISCS[i]
            val to = places[i]
            // A thin ring of the card itself round it, over the disc behind.
            Box(Modifier.fillMaxSize().drawBehind {
                drawCircle(Brush.linearGradient(listOf(a, b), Offset.Zero, Offset(size.width, size.height)), size.width * (to.wide / 2 + DISC_RING), Offset(size.width * to.x, size.width * to.y))
            })
            val wide = side * to.wide * DISC_INSIDE
            val whole = side * (to.wide / from.wide)
            Box(Modifier.offset(side * to.x - wide / 2, side * to.y - wide / 2).size(wide).clip(CircleShape)) {  // spacing: exact (a disc's place)
                draw(drawn, px, Modifier.wholeAt(wide / 2 - whole * from.x, wide / 2 - whole * from.y, whole), RectangleShape, null)
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalTrialFade provides false) { content() }
    }
}

/** A mix's name on its cover as Siansa Beats writes it: large, in extra bold, on the card's fade. */
@Composable
internal fun BoxScope.TrialName(name: String, paint: PicturePaint) {
    BoxWithConstraints(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
        val wide = maxWidth
        val letters = with(LocalDensity.current) { (wide * NAME_LETTERS).toSp() }
        val edge = wide * NAME_EDGE
        Box(Modifier.fillMaxWidth().nameFoot(paint, edge).padding(edge)) {  // spacing: exact (part of the picture)
            WholeWordsText(name, TextStyles.Headline.copy(fontSize = letters, lineHeight = letters * 1.05f, fontWeight = FontWeight.ExtraBold), color = Color.White, maxLines = 3)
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

/** The switch, over Home's foot: the cards as they are now, or in one of the three strengths. */
@Composable
internal fun CardTrialBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    PickBar(CardTrial.shown, CardTrial.entries, { it.label }, { "cardTrial-${it.name.lowercase()}" }, modifier.width(TRIAL_BAR).testTag("cardTrial")) { CardTrial.pick(context, it) }
}

private val TRIAL_BAR = 248.dp
