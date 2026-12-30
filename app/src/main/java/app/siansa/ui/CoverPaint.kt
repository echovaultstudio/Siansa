package app.siansa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.contrast.Contrast
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.score.Score

/**
 * How strong a card is painted: how much colour it has ([chroma]) and how bright it is at its [top] left and its [foot]
 * (tones, 0 black to 100 white). [FULL] is the strongest white words still read on (4.5 to 1), and what every card
 * outside Home and the Portal's Your Sound has; Home's Intensity takes its cards down from it ([of]).
 */
@androidx.compose.runtime.Immutable
data class CardStrength(val chroma: Double, val top: Double, val foot: Double) {
    companion object {
        val FULL = CardStrength(chroma = 52.0, top = 48.0, foot = 24.0)
        val LEAST = CardStrength(chroma = 16.0, top = 24.0, foot = 8.0)

        /** Home's Intensity, 0 (dark, with a touch of colour) to 100 ([FULL]). */
        fun of(intensity: Int): CardStrength {
            val share = intensity.coerceIn(0, 100) / 100.0
            fun between(least: Double, most: Double) = least + (most - least) * share
            return CardStrength(between(LEAST.chroma, FULL.chroma), between(LEAST.top, FULL.top), between(LEAST.foot, FULL.foot))
        }
    }
}

/**
 * The one place a picture's colour is found and made into paint, for every screen: Home's cards, a page's top, the
 * mini player, now playing, the lyrics and the Play button. It works with Google's colour tools (Material Color
 * Utilities), as Android's own dynamic colours do:
 *
 * 1. [read] finds the picture's colours: its pixels sorted into groups, the groups ranked by how much of the picture
 *    they are and how lively.
 * 2. Everything painted keeps that colour's hue and takes its brightness (tone, 0 black to 100 white) and how much
 *    colour it has (chroma) from here. Tone is even to the eye, unlike the lightness of HSL, where a blue and a yellow
 *    of one lightness are far apart: two cards of one tone are as bright as each other, and words read the same on both.
 *
 * No screen mixes a cover's colour with black or white itself (`CoverPaintPolicyTest`).
 */
object CoverPaint {
    /** Contrast asked of the seek bar and Play, and of words in the cover's colour. */
    const val CONTROLS_CONTRAST = 3.0
    const val TEXT_CONTRAST = 4.5

    // ---- a picture's colours ----

    /**
     * The colours of a picture's [pixels] (ARGB): its own ([CoverTones.seed]) and up to two more unlike it. Parts nearly
     * black, white or grey don't count, as their tint can't be seen. A picture with hardly any colour (a black and white
     * photo, a face on a grey one) is grey, as bright as it is on average; a small lively title on black still counts.
     * A dull colour seen most is still the picture's own where a lively one beside it shows it isn't a grey picture (a
     * dark teal cover with bright yellow); one too faint to see leaves it to the lively one.
     */
    fun read(pixels: IntArray): CoverTones {
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        val solid = IntArray(pixels.size)
        for (p in pixels) {
            if ((p ushr 24) < 0x80) continue
            r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
            solid[n++] = p or (0xFF shl 24)
        }
        if (n == 0) return CoverTones.UNREADABLE
        val average = Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
        val groups = groupsOf(solid.copyOf(n))
        val seen = HashMap<Int, Hct>()
        for (argb in groups.keys) Hct.fromInt(argb).let { if (it.chroma >= SEEN_CHROMA && it.tone in SEEN_DARKEST..SEEN_LIGHTEST) seen[argb] = it }
        val grey = CoverTones(grey(toneOf(average)), average)
        if (seen.isEmpty()) return grey
        val ranked = Score.score(groups.filterKeys { it in seen }, RANKED, GREY_ARGB, true).filter { it in seen }
        val most = ranked.firstOrNull() ?: return grey
        // How much of the picture a colour is, its near shades with it, and that with the lively ones counting for more.
        fun near(argb: Int): Map<Int, Hct> = seen.getValue(argb).hue.let { hue -> seen.filterValues { hueApart(it.hue, hue) <= SAME_HUE } }
        fun share(shades: Map<Int, Hct>): Double = shades.keys.sumOf { groups.getValue(it) }.toDouble() / n
        fun amount(shades: Map<Int, Hct>): Double =
            shades.entries.sumOf { (argb, h) -> groups.getValue(argb).toDouble() / n * (h.chroma / LIVELY).let { it * it * it } }
        val shades = near(most)
        val main = if (amount(shades) >= ENOUGH || share(shades) >= ALL_OVER) most else {
            val lively = ranked.drop(1).firstOrNull { c -> near(c).let { share(it) >= LIVELY_SHARE && amount(it) >= ENOUGH } } ?: return grey
            if (seen.getValue(most).chroma >= FAINT) most else lively
        }
        val others = ranked.filter { it != main }.filter { share(near(it)) >= OTHER_SHARE }.take(CoverTones.OTHERS)
        return CoverTones(Color(main), average, others.map { Color(it) })
    }

    /**
     * [pixels] in groups of like colours, with how many are in each. A picture of few colours (a flat cover) is counted as
     * it is: there is nothing to group, and grouping can run two of its colours into one (red and blue into a purple).
     */
    private fun groupsOf(pixels: IntArray): Map<Int, Int> {
        val counts = HashMap<Int, Int>()
        for (p in pixels) {
            counts[p] = (counts[p] ?: 0) + 1
            if (counts.size > GROUPS) return QuantizerCelebi.quantize(pixels, GROUPS)
        }
        return counts
    }

    private const val GROUPS = 128
    private const val RANKED = 4
    private const val GREY_ARGB = 0xFF808080.toInt()
    /** A part with less colour than this, or darker or lighter, isn't seen as a colour. */
    private const val SEEN_CHROMA = 8.0
    private const val SEEN_DARKEST = 9.0
    private const val SEEN_LIGHTEST = 97.0
    private const val SAME_HUE = 20.0
    /** A colour of this chroma counts for exactly its share of the picture; a livelier one for more. */
    private const val LIVELY = 48.0
    /** The least a picture needs to have a colour of its own, or a pale one all over it. */
    private const val ENOUGH = 0.036
    private const val ALL_OVER = 0.6
    private const val OTHER_SHARE = 0.03
    /** How much of a dull picture a lively colour needs to be for the picture not to be a grey one: more than a logo. */
    private const val LIVELY_SHARE = 0.05
    /** Below this chroma a dull colour looks like a grey beside a lively one. */
    private const val FAINT = 12.0

    // ---- paint ----

    /** [colour]'s hue at [tone] with [chroma]; a grey stays a grey. */
    fun at(colour: Color, tone: Double, chroma: Double): Color =
        hct(colour).let { if (it.chroma < GREY) grey(tone) else of(it.hue, chroma, tone) }

    /** How bright [colour] is to the eye, 0 black to 100 white. */
    fun toneOf(colour: Color): Double = hct(colour).tone

    /** Whether [colour] has too little colour to have a hue. */
    fun isGrey(colour: Color): Boolean = hct(colour).chroma < GREY

    /** [colour]'s hue, 0 to 360. */
    fun hueOf(colour: Color): Double = hct(colour).hue

    /** How far apart two hues are, 0 to 180. */
    fun hueApart(a: Double, b: Double): Double = kotlin.math.abs(a - b).mod(360.0).let { minOf(it, 360.0 - it) }

    /** A card as [strength] has it, from its bright end (top left) to its deep one, in [foot]'s hue where it has a second colour. */
    fun card(top: Color, foot: Color = top, strength: CardStrength = CardStrength.FULL): Pair<Color, Color> =
        strong(top, strength.top, strength.chroma) to
            // A grey's deep end is as much deeper than its bright one as a colour's.
            if (isGrey(foot)) grey(minOf(strength.top, GREY_BRIGHTEST) * strength.foot / strength.top) else at(foot, strength.foot, strength.chroma)

    /** One of the soft lights of a glowing card, [share] as bright as the card's bright end. */
    fun cardLight(colour: Color, strength: CardStrength, share: Double = 1.0): Color =
        if (isGrey(colour)) grey(minOf(strength.top, GREY_BRIGHTEST) * share) else at(colour, strength.top * share, strength.chroma)

    /** A page's top and what's behind its title: as a card at its strongest. */
    fun page(colour: Color): Color = strong(colour, CardStrength.FULL.top)

    /** The mini player, the music one and the book one. */
    fun bar(colour: Color): Color = strong(colour, BAR)

    /** The lyrics screen, top to foot: dark enough for the lines already sung, which are dimmed. */
    fun lyrics(colour: Color): List<Color> = listOf(strong(colour, LYRICS_TOP), strong(colour, LYRICS_FOOT))

    /** Now playing's foot, nearly black. */
    fun playerFoot(colour: Color): Color = at(colour, PLAYER_FOOT, PLAYER_FOOT_CHROMA)

    /** The band behind a disc's heading on a [dark] or a light page. */
    fun band(colour: Color, dark: Boolean): Color = if (dark) at(colour, BAND_DARK, BAND_CHROMA) else at(colour, BAND_LIGHT, BAND_CHROMA)

    /** A light of now playing's background, as bright as [brightness] says (0 to 1, [brightnessOf]). */
    fun light(colour: Color, brightness: Float, chroma: Double): Color = at(colour, toneFor(brightness), chroma)

    /**
     * The three lights of Aura: [main], which leads, and the picture's own [others], none brighter than [brightness]
     * nor fuller of colour than [chroma]. A quiet colour stays quiet: it gets hardly more colour than it has on the
     * picture, and a dark one stays the darker. No colour is made up: those a picture lacks are deeper shades of [main].
     */
    fun aura(main: Color, others: List<Color>, brightness: Float, chroma: Double): List<Color> {
        fun quiet(colour: Color, share: Float): Color {
            val h = hct(colour)
            val dark = AURA_DARKEST + (1f - AURA_DARKEST) * ((h.tone - AURA_DARK) / (AURA_LIT - AURA_DARK)).coerceIn(0.0, 1.0).toFloat()
            return light(colour, brightness * share * dark, minOf(chroma, h.chroma * AURA_MORE + AURA_TOUCH))
        }
        // A grey picture's lights differ in brightness alone, so its second is the lightest.
        val shares = if (isGrey(main)) AURA_GREY else AURA_SHADES
        return listOf(quiet(main, shares[0]), others.getOrNull(0)?.let { quiet(it, 1f) } ?: quiet(main, shares[1]), others.getOrNull(1)?.let { quiet(it, 1f) } ?: quiet(main, shares[2]))
    }

    /** [aura] as bright and as full of colour as a card in [strength] at the most. */
    fun cardAura(main: Color, others: List<Color>, strength: CardStrength): List<Color> =
        aura(main, others, brightnessOf(strong(main, strength.top, strength.chroma)), strength.chroma)

    /** [colour] as bright as [brightness], with as much colour as it has. */
    fun asBrightAs(colour: Color, brightness: Float): Color = hct(colour).let { of(it.hue, it.chroma, toneFor(brightness)) }

    /** [colour] with its hue turned [by] degrees round the colour wheel. */
    fun turned(colour: Color, by: Double): Color = hct(colour).let { of((it.hue + by).mod(360.0), it.chroma, it.tone) }

    /** A second, deeper shade of [colour] beside it. */
    fun deeper(colour: Color): Color = hct(colour).let { of(it.hue, it.chroma, it.tone * DEEPER) }

    /** A bright shade of [colour] for a drawn picture's light, and a very deep one for its ground. A grey turns silver. */
    fun bright(colour: Color): Color = if (isGrey(colour)) of(SILVER_HUE, SILVER_CHROMA, SILVER) else at(colour, BRIGHT, BRIGHT_CHROMA)
    fun ground(colour: Color): Color = at(colour, GROUND, GROUND_CHROMA)

    /**
     * Play, the seek bar and the words in the cover's colour, on a page of [backdrop]: a light shade on a dark page and
     * a deep one on a light page, as Material has them, further still where [backdrop] asks for it.
     */
    fun play(colour: Color, backdrop: Color): DynamicColours {
        val page = toneOf(backdrop)
        return if (page > LIGHT_PAGE) DynamicColours(
            controls = at(colour, minOf(PLAY_ON_LIGHT, Contrast.darker(page, CONTROLS_CONTRAST) ?: 0.0), PLAY_CHROMA),
            text = at(colour, minOf(PLAY_ON_LIGHT, Contrast.darker(page, TEXT_CONTRAST) ?: 0.0), PLAY_CHROMA),
            onControls = Color.White,
        ) else DynamicColours(
            controls = at(colour, maxOf(PLAY_ON_DARK, Contrast.lighter(page, CONTROLS_CONTRAST) ?: 100.0), PLAY_CHROMA),
            text = at(colour, maxOf(PLAY_ON_DARK, Contrast.lighter(page, TEXT_CONTRAST) ?: 100.0), PLAY_CHROMA),
            onControls = at(colour, PLAY_MARK, PLAY_CHROMA),
        )
    }

    /** WCAG's contrast between two colours, 1 to 21. */
    fun contrast(a: Color, b: Color): Double = Contrast.ratioOfTones(toneOf(a), toneOf(b))

    /** [colour] as strong as everything else that carries white words; a grey never brighter than looks like a shade of the page. */
    private fun strong(colour: Color, tone: Double, chroma: Double = CardStrength.FULL.chroma): Color =
        if (isGrey(colour)) grey(minOf(tone, GREY_BRIGHTEST)) else at(colour, tone, chroma)

    private fun hct(colour: Color): Hct = Hct.fromInt(colour.copy(alpha = 1f).toArgb())
    private fun of(hue: Double, chroma: Double, tone: Double): Color = Color(Hct.from(hue, chroma, tone.coerceIn(0.0, 100.0)).toInt())
    private fun grey(tone: Double): Color = of(0.0, 0.0, tone)

    /** The tone of a [brightness] as the screen gives it out (0 to 1). */
    private fun toneFor(brightness: Float): Double {
        val y = brightness.toDouble().coerceIn(0.0, 1.0)
        return if (y > 216.0 / 24389.0) 116.0 * Math.cbrt(y) - 16.0 else y * 24389.0 / 27.0
    }

    /** Below this chroma a colour is a grey: its hue means nothing. */
    private const val GREY = 6.0
    private const val GREY_BRIGHTEST = 34.0
    private const val BAR = 34.0
    /** From here a page is a light one. */
    private const val LIGHT_PAGE = 50.0
    private const val PLAY_ON_DARK = 80.0
    private const val PLAY_ON_LIGHT = 40.0
    private const val PLAY_MARK = 20.0
    private const val PLAY_CHROMA = 40.0
    private const val LYRICS_TOP = 28.0
    private const val LYRICS_FOOT = 14.0
    private const val PLAYER_FOOT = 8.0
    private const val PLAYER_FOOT_CHROMA = 16.0
    private const val BAND_DARK = 24.0
    private const val BAND_LIGHT = 90.0
    private const val BAND_CHROMA = 20.0
    private const val DEEPER = 0.6
    private val AURA_SHADES = listOf(1f, 0.7f, 0.5f)
    private val AURA_GREY = listOf(0.75f, 1f, 0.5f)
    /** Colours this dark on the picture and darker get this share of the light; those this light and lighter all of it. */
    private const val AURA_DARK = 15.0
    private const val AURA_LIT = 50.0
    private const val AURA_DARKEST = 0.45f
    /** How much fuller than on the picture a colour may be, and the touch of colour every one but a grey gets. */
    private const val AURA_MORE = 1.35
    private const val AURA_TOUCH = 4.0
    private const val BRIGHT = 65.0
    private const val BRIGHT_CHROMA = 48.0
    private const val GROUND = 10.0
    private const val GROUND_CHROMA = 24.0
    private const val SILVER = 76.0
    private const val SILVER_HUE = 265.0
    /** A touch of cool, and still a grey ([GREY]): a card made from it stays grey. */
    private const val SILVER_CHROMA = 5.0
}
