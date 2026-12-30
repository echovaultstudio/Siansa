package app.siansa.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ColorSpace
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The colour behind an artist's picture, its name, the buttons and the first rows: **one** gradient, from the picture's
 * colour into the page's own. The picture lies over it and thins out to nothing before its own foot, so there is no
 * place where one gradient ends and another has to start in the same shade (they were two, darkened in two different
 * ways, and a line showed where they met).
 *
 * Everything is measured down the page from the picture's top and moves with the page, so it holds at every scroll.
 * Colours are mixed here channel by channel, never with Compose's `lerp`, which mixes in another colour space than the
 * screen lays one see-through colour over another.
 */
internal object HeroWash {
    /** The colour starts to give way this far above the picture's foot… */
    const val START_ABOVE = 114f
    /** …and is the page's own this far below it (dp): by the first song. */
    const val END_BELOW = 195f
    /** Without the colour running down the page (Design lab › Artist's colour down the page), it's gone at the picture's foot. */
    const val SHORT_START_ABOVE = 170f

    /** Where the picture starts to thin out and where nothing is left of it, above its foot (dp). */
    const val PICTURE_FROM = 190f
    const val PICTURE_TO = 8f
    /** On a light page the name is dark, so the picture is gone from behind it. */
    const val PICTURE_FROM_LIGHT = 236f
    const val PICTURE_TO_LIGHT = 66f

    /** Shades worked out along a fade; between them the screen's own dithered gradient. */
    const val STEPS = 40

    /** How bright the colour is at least on a dark page ([lightness]), so it's seen behind the buttons. */
    const val DIMMEST = 0.24f
    /** How much light it gives at most: white words on it read (4.6 to 1). */
    const val MOST_LIGHT = 0.175f
    /** The same behind an album's or a playlist's title, whose small grey line has to read too. */
    const val PAGE_MOST_LIGHT = 0.09f
    /** How much a very dark colour is multiplied by at most: beyond it, a trace of red in a black picture would turn bright red. */
    private const val MOST_LIFT = 2.6f
    /** How much of the colour a light page's wash has. */
    private const val LIGHT_SHARE = 0.30f

    /**
     * A page with a cover on it (an album, a playlist, a mix, a book): the colour is whole down to here, half way down
     * the cover (dp from the top)…
     */
    const val PAGE_FROM = 240f
    /** …and is the page's own this far below the page's head and buttons (dp): by the first song or two. */
    const val PAGE_BELOW = 120f
    /** The cover's own colour, as it is, at the top; by the title, one its words read on (dp from the top). */
    const val PAGE_TOP_FROM = 64f
    const val PAGE_TOP_TO = 260f

    /** 0 to 1 with no jolt at either end: the slope and its change are both nothing there, so neither end shows as an edge. */
    fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * it * (it * (6f * it - 15f) + 10f) }

    /** How much of the first of two things is left [y] of the way from [from] to [to]: all before, none after. */
    fun left(y: Float, from: Float, to: Float): Float = 1f - ease((y - from) / (to - from))

    /** [a] with [share] of [b] laid over it, as the screen mixes them. */
    fun mix(a: Color, b: Color, share: Float): Color = Color(
        a.red + (b.red - a.red) * share, a.green + (b.green - a.green) * share, a.blue + (b.blue - a.blue) * share,
    )

    /**
     * The wash's colour for a picture of [color] on a page of [surface]: kept within what the words on it read on. With
     * [lift] (an artist's page), bright enough to be seen on a dark page; without (a page with a cover), as dark as it is.
     */
    fun tone(color: Color, surface: Color, lift: Boolean = true): Color {
        val c = color.copy(alpha = 1f)
        if (surface.luminance() > 0.5f) return mix(surface, c, LIGHT_SHARE)
        val light = lightness(c)
        val lifted = if (!lift || light >= DIMMEST) c else {
            // In its own hue first, as far as that goes, then with white.
            val by = minOf(MOST_LIFT, DIMMEST / light.coerceAtLeast(0.001f), 1f / maxOf(c.red, c.green, c.blue, 0.001f))
            val own = mix(Color.Black, c, by)
            val now = lightness(own)
            if (now >= DIMMEST) own else mix(own, Color.White, (DIMMEST - now) / (1f - now))
        }
        val gives = lifted.luminance()
        val most = if (lift) MOST_LIGHT else PAGE_MOST_LIGHT
        return if (gives <= most) lifted else mix(Color.Black, lifted, (most / gives).pow(1f / 2.2f))
    }
}

/**
 * A fade [height] px tall. Its colours are kept finer than the screen's 256 shades where Android can (10 and later):
 * rounded to whole shades first, the steps between them were uneven, and that showed as faint stripes.
 */
private fun fade(height: Float, steps: Int = HeroWash.STEPS, colour: (Float) -> Color): LinearGradient {
    val colours = (0..steps).map { colour(it / steps.toFloat()) }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        return LinearGradient(0f, 0f, 0f, height, IntArray(colours.size) { colours[it].toArgb() }, null, Shader.TileMode.CLAMP)
    }
    val fine = ColorSpace.get(ColorSpace.Named.EXTENDED_SRGB)
    val packed = LongArray(colours.size) { i -> colours[i].let { android.graphics.Color.pack(it.red, it.green, it.blue, it.alpha, fine) } }
    return LinearGradient(0f, 0f, 0f, height, packed, null, Shader.TileMode.CLAMP)
}

/** Rows of the small picture a [seeThrough] fade is drawn from: more than the screen has shades. */
private const val FADE_ROWS = 512

/**
 * [colour] from [from] to [to] (px), there as [much] says on the way down (0 to 1, at 0 to 1), and on past both ends as it
 * is at them. It's a picture one pixel wide, stretched, not a gradient: a gradient of many see-through shades over a
 * picture stops the emulator the tests run on, and one of few shades shows a line where two of them meet.
 */
internal fun seeThrough(from: Float, to: Float, colour: Color = Color.Black, much: (Float) -> Float): Shader {
    val last = FADE_ROWS - 1f
    val solid = colour.toArgb() and 0xFFFFFF
    val rows = IntArray(FADE_ROWS) { (much(it / last).coerceIn(0f, 1f) * 255f).roundToInt() shl 24 or solid }
    val row = (to - from) / last
    return BitmapShader(Bitmap.createBitmap(rows, 1, FADE_ROWS, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        .apply { setLocalMatrix(Matrix().apply { setScale(1f, row); postTranslate(0f, from - row / 2f) }) }
}

/** [HeroWash.mix], in half floats: Compose keeps an ordinary colour in whole shades of 256. */
private fun fineMix(a: Color, b: Color, share: Float): Color = Color(
    a.red + (b.red - a.red) * share, a.green + (b.green - a.green) * share, a.blue + (b.blue - a.blue) * share,
    colorSpace = ColorSpaces.ExtendedSrgb,
)

/** [tone] down to [surface], between [from] and [to] (px). */
internal fun Modifier.heroWash(tone: Color, surface: Color, from: Float, to: Float): Modifier = drawWithCache {
    val paint = Paint().apply {
        isDither = true
        shader = fade(to - from) { t -> fineMix(surface, tone, 1f - HeroWash.ease(t)) }
            .apply { setLocalMatrix(Matrix().apply { setTranslate(0f, from) }) }
    }
    onDrawBehind { drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) } }
}

/** What's drawn, all of it down to [from] and nothing from [to] on (px). Needs a layer of its own. */
internal fun Modifier.thinOut(from: Float, to: Float): Modifier = drawWithCache {
    val paint = Paint().apply {
        isDither = true
        isFilterBitmap = true
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        shader = seeThrough(from, to) { t -> 1f - HeroWash.ease(t) }
    }
    onDrawWithContent {
        drawContent()
        drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
    }
}

/**
 * A grain too fine to see over a fade, so a dark one shows no stripes (a screen has few shades of it). It comes in
 * between [from] and [full] and goes again by [to] (px), so it has no edge of its own either.
 */
internal fun Modifier.fadeGrain(from: Float, full: Float, to: Float): Modifier = drawWithCache {
    val paint = grainPaint(from, full, to)
    onDrawBehind { drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) } }
}

private fun grainPaint(from: Float, full: Float, to: Float): Paint {
    val grain = BitmapShader(SoftFade.grain.asAndroidBitmap(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    val much = LinearGradient(
        0f, from, 0f, to,
        intArrayOf(0x00000000, 0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000),
        floatArrayOf(0f, (full - from) / (to - from), (full - from) / (to - from) * 0.4f + 0.6f, 1f), Shader.TileMode.CLAMP,
    )
    return Paint().apply { shader = ComposeShader(grain, much, PorterDuff.Mode.DST_IN) }
}

/**
 * The colour behind a page's cover, title and buttons and on under its first rows: one gradient, drawn by the page's
 * head (a list's first item) past its own foot, so the rows after it lie on it and nothing ends where the head does.
 * [there]: how much of it is left, 1 at rest, none once the cover has scrolled away.
 */
internal fun Modifier.pageWash(color: Color, surface: Color, there: () -> Float): Modifier = drawWithCache {
    val end = size.height + HeroWash.PAGE_BELOW * density
    val paint = Paint().apply {
        isDither = true
        shader = pageFade(color, surface, end, density)
    }
    val grain = grainPaint(-1f, 0f, end)
    onDrawBehind {
        val alpha = (there().coerceIn(0f, 1f) * 255f).roundToInt()
        if (alpha == 0) return@onDrawBehind
        paint.alpha = alpha
        grain.alpha = alpha
        drawIntoCanvas {
            it.nativeCanvas.drawRect(0f, 0f, size.width, end, paint)
            it.nativeCanvas.drawRect(0f, 0f, size.width, end, grain)
        }
    }
}

/** [color] from a page's top down to [surface] at [end] (px). */
private fun pageFade(color: Color, surface: Color, end: Float, density: Float): Shader {
    val from = HeroWash.PAGE_FROM * density
    val tone = HeroWash.tone(color, surface, lift = false)
    return fade(end, PAGE_STEPS) { t ->
        val y = t * end
        val under = fineMix(surface, tone, HeroWash.left(y, from, end))
        fineMix(under, color.copy(alpha = 1f), HeroWash.left(y, HeroWash.PAGE_TOP_FROM * density, HeroWash.PAGE_TOP_TO * density))
    }
}

/**
 * [pageWash] in the three [lights] of Aura: the first is the page's colour, and the other two lie on it as soft lights,
 * one at the right beside the title and one at the left by the first rows. Each is the same wash in its own colour, seen through a
 * soft round hole, so words read on it as they do on the page's one colour, and it runs out into the page where that does.
 */
internal fun Modifier.pageAura(lights: List<Color>, surface: Color, there: () -> Float): Modifier = pageWash(lights[0], surface, there).drawWithCache {
    val end = size.height + HeroWash.PAGE_BELOW * density
    val paints = PAGE_LIGHTS.mapIndexed { i, at ->
        val colour = lights[i + 1]
        val hole = at.hole(size.width * at.x, end * at.y, maxOf(size.width, end) * at.reach)
        Paint().apply {
            isDither = true
            isFilterBitmap = true
            shader = ComposeShader(pageFade(colour, surface, end, density), hole, PorterDuff.Mode.DST_IN)
        }
    }
    onDrawBehind {
        val alpha = (there().coerceIn(0f, 1f) * 255f).roundToInt()
        if (alpha == 0) return@onDrawBehind
        drawIntoCanvas { canvas -> paints.forEach { it.alpha = alpha; canvas.nativeCanvas.drawRect(0f, 0f, size.width, end, it) } }
    }
}

/**
 * A page's light: where its middle is and how far it goes, as shares of the wash, and how [much] of it covers the page's
 * colour there. It closes softly to nothing at its edge: a small picture, stretched, not a gradient, as Android 8 can't
 * draw one gradient seen through another. The picture is made once, not for every step of a change of colour.
 */
private class PageLight(val x: Float, val y: Float, val reach: Float, private val much: Float) {
    private val middle = (PIXELS - 1) / 2f
    private val picture by lazy {
        val pixels = IntArray(PIXELS * PIXELS) { i ->
            val away = kotlin.math.hypot(i % PIXELS - middle, i / PIXELS - middle) / middle
            ((1f - HeroWash.ease(away)) * much * 255f).roundToInt() shl 24
        }
        Bitmap.createBitmap(pixels, PIXELS, PIXELS, Bitmap.Config.ARGB_8888)
    }

    /** Its shape with its middle at [x], [y] and its edge [reach] from there (px). */
    fun hole(x: Float, y: Float, reach: Float): Shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        val scale = reach / middle
        setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate(x - scale * PIXELS / 2f, y - scale * PIXELS / 2f) })
    }

    private companion object { const val PIXELS = 128 }
}
private val PAGE_LIGHTS = listOf(PageLight(1f, 0.42f, 0.52f, 0.8f), PageLight(0f, 0.74f, 0.36f, 0.6f))

/** Shades along a whole page's fade: about one every 7 dp, so the straight pieces between them can't be told apart. */
private const val PAGE_STEPS = 96

/**
 * How dark the back arrow is on a light page: none of it (white) over the picture or its colour ([behind], how much of
 * that is left where the arrow is) and on the title bar, all of it on the pale colour between.
 */
internal fun darkArrow(behind: Float, barStep: Float): Float =
    smooth(((0.75f - behind) / 0.3f).coerceIn(0f, 1f)) * (1f - GlassBar.surface(barStep))

/** The arrow's colour on a page with [pageWash], scrolled by [scrolled] px, its middle [arrowY] px from the top. */
internal fun pageArrow(surface: Color, ink: Color, there: Float, arrowY: Float, scrolled: Float, density: Float, barStep: Float): Color {
    if (surface.luminance() <= 0.5f) return Color.White
    val behind = there * HeroWash.left(arrowY + scrolled, HeroWash.PAGE_TOP_FROM * density, HeroWash.PAGE_TOP_TO * density)
    return HeroWash.mix(Color.White, ink, darkArrow(behind, barStep))
}
