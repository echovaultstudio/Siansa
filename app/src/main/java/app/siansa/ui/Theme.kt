package app.siansa.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Siansa colours, taken from the app icon: a warm sunrise amber for anything you press to play,
 * soft violet as the second colour, and deep plum backgrounds.
 */
object Brand {
    val Amber = Color(0xFFFFB547)
    val AmberDeep = Color(0xFFB86A00)
    val Violet = Color(0xFFB69CFF)
    val VioletDeep = Color(0xFF5B3FD0)
    val Plum = Color(0xFF110D1C)
    val PlumRaised = Color(0xFF1C1630)
    val PlumHigh = Color(0xFF272040)
}

/** Light, dark, or following the phone (issue #148). */
enum class ThemeMode(val label: String) { AUTO("Auto"), LIGHT("Light"), DARK("Dark") }

/**
 * Where the theme's colours come from (issue #148): Siansa's own, the phone's wallpaper (Android 12+), a
 * preset made from one [seed] colour, or [YOURS]: a seed colour the listener picks.
 */
enum class ThemeColours(val label: String, val seed: Long? = null) {
    SIANSA("Siansa"),
    WALLPAPER("Wallpaper"),
    OCEAN("Ocean", 0xFF1F6FD1),
    FOREST("Forest", 0xFF2E7D4F),
    ROSE("Rose", 0xFFC2416E),
    SUNSET("Sunset", 0xFFE8692A),
    MONO("Mono", 0xFF777777),
    YOURS("Your colour");

    companion object {
        /** A fresh install's colours (issue #728). */
        val DEFAULT: ThemeColours get() = parse(app.siansa.data.DEFAULT_THEME_COLOURS)

        fun parse(value: String?): ThemeColours = entries.firstOrNull { it.name == value } ?: MONO

        /** Wallpaper colours exist from Android 12 on. */
        val wallpaperAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        /** What can be picked on this phone. */
        val available: List<ThemeColours> get() = entries.filter { it != WALLPAPER || wallpaperAvailable }
    }
}

/**
 * The accent colour (issues #313, #404): one colour for everything that stands out, whether it's on, chosen or
 * something you press. [THEME] ("Match theme") takes the theme's own; the others are fixed.
 */
enum class SelectionColour(val label: String, val argb: Long? = null) {
    THEME("Match theme"),
    AMBER("Amber", 0xFFFFB547),
    VIOLET("Violet", 0xFF9C7CFF),
    BLUE("Blue", 0xFF4F8EF7),
    TEAL("Teal", 0xFF2BB5A8),
    GREEN("Green", 0xFF4CAF6A),
    PINK("Pink", 0xFFE5508F),
    RED("Red", 0xFFE5534B);

    companion object {
        /** A fresh install's accent (issue #728). */
        val DEFAULT: SelectionColour get() = parse(app.siansa.data.DEFAULT_THEME_SELECTION)

        fun parse(value: String?): SelectionColour = entries.firstOrNull { it.name == value } ?: THEME
    }
}

/**
 * The colour of pages, cards, sheets and menus (issue #761): neutral grey by default instead of the
 * theme's tinted backgrounds (Siansa's were plum). [hue] and [saturation] tint the greys a touch; [THEME] keeps the
 * theme's own.
 */
enum class SurfaceColour(val label: String, val hue: Float = 0f, val saturation: Float = 0f) {
    GREY("Grey"),
    WARM("Warm grey", hue = 30f, saturation = 0.09f),
    COOL("Blue grey", hue = 215f, saturation = 0.12f),
    THEME("Match theme");

    companion object {
        fun parse(value: String?): SurfaceColour = entries.firstOrNull { it.name == value } ?: GREY
    }
}

/**
 * [this] with its pages and cards in [surfaces] greys (issue #761): the background, the containers from lowest to
 * highest, the variant and outlines, and the text on them. [SurfaceColour.THEME] leaves it as it is.
 */
internal fun ColorScheme.withSurfaces(surfaces: SurfaceColour, dark: Boolean): ColorScheme {
    if (surfaces == SurfaceColour.THEME) return this
    fun tone(lightness: Float) = Color.hsl(surfaces.hue, surfaces.saturation, lightness)
    return if (dark) copy(
        background = tone(0.07f), surface = tone(0.07f), surfaceDim = tone(0.07f),
        surfaceContainerLowest = tone(0.04f), surfaceContainerLow = tone(0.095f), surfaceContainer = tone(0.12f),
        surfaceContainerHigh = tone(0.155f), surfaceContainerHighest = tone(0.2f), surfaceBright = tone(0.2f),
        surfaceVariant = tone(0.155f), onBackground = tone(0.95f), onSurface = tone(0.95f), onSurfaceVariant = tone(0.7f),
        outline = tone(0.45f), outlineVariant = tone(0.24f), inverseSurface = tone(0.92f), inverseOnSurface = tone(0.12f),
        surfaceTint = Color.Transparent,
    ) else copy(
        background = tone(0.99f), surface = tone(0.99f), surfaceBright = tone(0.99f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = tone(0.965f), surfaceContainer = tone(0.945f),
        surfaceContainerHigh = tone(0.925f), surfaceContainerHighest = tone(0.895f), surfaceDim = tone(0.88f),
        surfaceVariant = tone(0.925f), onBackground = tone(0.1f), onSurface = tone(0.1f), onSurfaceVariant = tone(0.36f),
        outline = tone(0.55f), outlineVariant = tone(0.82f), inverseSurface = tone(0.18f), inverseOnSurface = tone(0.94f),
        surfaceTint = Color.Transparent,
    )
}

/**
 * The boxes' colour: cards, sheets, menus and bars. [MATCH] keeps the background's own tint;
 * the greys tint them as [SurfaceColour] tints the pages; [ACCENT] gives them a touch of the accent.
 */
enum class BoxColour(val label: String, val hue: Float = 0f, val saturation: Float = 0f) {
    MATCH("Same as the background"),
    GREY("Grey"),
    WARM("Warm grey", hue = 30f, saturation = 0.09f),
    COOL("Blue grey", hue = 215f, saturation = 0.12f),
    ACCENT("A touch of the accent");

    companion object {
        fun parse(value: String?): BoxColour = entries.firstOrNull { it.name == value } ?: MATCH
    }
}

/** How strong names and hints are against the page. */
enum class TextStrength(val label: String) {
    SOFT("Soft"), NORMAL("Normal"), STRONG("Strong");

    companion object {
        fun parse(value: String?): TextStrength = entries.firstOrNull { it.name == value } ?: NORMAL
    }
}

/** The colour of what's set now, at the right of a setting. */
enum class ValueColour(val label: String) {
    FROST("Frost"), ACCENT("Accent"), GREY("Grey");

    companion object {
        fun parse(value: String?): ValueColour = entries.firstOrNull { it.name == value } ?: FROST
    }
}

/** [c]'s hue (0 to 360), saturation and lightness (0 to 1). */
internal fun hslOf(c: Color): Triple<Float, Float, Float> {
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    val l = (max + min) / 2f
    val d = max - min
    if (d < 0.0001f) return Triple(0f, 0f, l)
    val s = d / (1f - kotlin.math.abs(2f * l - 1f)).coerceAtLeast(0.0001f)
    val h = when (max) {
        c.red -> ((c.green - c.blue) / d).mod(6f)
        c.green -> (c.blue - c.red) / d + 2f
        else -> (c.red - c.green) / d + 4f
    } * 60f
    return Triple(h.mod(360f), s.coerceIn(0f, 1f), l)
}

/** A step of the boxes' brightness, as lightness: lighter boxes on dark pages, darker ones on light pages. */
private const val BOX_STEP_DARK = 0.015f
private const val BOX_STEP_LIGHT = -0.012f
private const val BOX_ACCENT_DARK = 0.22f
private const val BOX_ACCENT_LIGHT = 0.32f

/**
 * [this] with its boxes (the containers, lowest to highest) in [boxes]' tint and [light] steps from the background
 * ([app.siansa.data.SCHEME_BOX_LIGHT] leaves their brightness as the theme has it). On pure black this is what
 * brings the boxes back into view.
 */
internal fun ColorScheme.withBoxes(boxes: BoxColour, light: Int, dark: Boolean, accent: Color): ColorScheme {
    if (boxes == BoxColour.MATCH && light == app.siansa.data.SCHEME_BOX_LIGHT) return this
    val step = (light - app.siansa.data.SCHEME_BOX_LIGHT) * if (dark) BOX_STEP_DARK else BOX_STEP_LIGHT
    fun box(c: Color, by: Float = step): Color {
        val (h, s, l) = hslOf(c)
        val (hue, sat) = when (boxes) {
            BoxColour.MATCH -> h to s
            BoxColour.ACCENT -> hslOf(accent).first to if (dark) BOX_ACCENT_DARK else BOX_ACCENT_LIGHT
            else -> boxes.hue to boxes.saturation
        }
        return Color.hsl(hue, sat, (l + by).coerceIn(0f, 1f))
    }
    return copy(
        surfaceContainerLowest = box(surfaceContainerLowest), surfaceContainerLow = box(surfaceContainerLow), surfaceContainer = box(surfaceContainer),
        surfaceContainerHigh = box(surfaceContainerHigh), surfaceVariant = box(surfaceVariant),
        // What's drawn on a box: a slider's track, a switch that's off, a grey button. On a light page it's never lighter
        // than the scheme has it: a step on, it was the box's own colour, and couldn't be seen.
        surfaceContainerHighest = box(surfaceContainerHighest, if (dark) step else minOf(step, 0f)),
        // The lines follow the boxes, so an outline shows on them however bright they are.
        outlineVariant = box(outlineVariant),
    )
}

/** [this] with names and hints [strength]: softer, or as strong as the page allows. Normal leaves them. */
internal fun ColorScheme.withText(strength: TextStrength, dark: Boolean): ColorScheme {
    if (strength == TextStrength.NORMAL) return this
    fun lit(c: Color, lightness: Float): Color = hslOf(c).let { (h, s, _) -> Color.hsl(h, s, lightness) }
    val (name, hint) = when {
        dark && strength == TextStrength.SOFT -> 0.84f to 0.6f
        dark -> 1f to 0.82f
        strength == TextStrength.SOFT -> 0.24f to 0.42f
        else -> 0f to 0.24f
    }
    return copy(onSurface = lit(onSurface, name), onBackground = lit(onBackground, name), onSurfaceVariant = lit(onSurfaceVariant, hint))
}

/** Whether [c] is (nearly) grey: its channels hardly differ. */
internal fun isGreyish(c: Color): Boolean = maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue) < 0.12f

/** Mono's accent (issue #404): near black on light pages, near white on dark ones, so it stands out. */
internal val MonoOnLight = Color(0xFF1C1C1C)
internal val MonoOnDark = Color(0xFFEDEDED)

/**
 * The accent as picked: [choice]'s own, or the theme's [accent]. A grey theme (Mono) gets black or white
 * by the page ([dark]), not a mid grey that is hard to see on white (issue #404).
 */
internal fun selectionColourOf(choice: SelectionColour, accent: Color, dark: Boolean): Color =
    choice.argb?.let { Color(it) } ?: if (isGreyish(accent)) (if (dark) MonoOnDark else MonoOnLight) else accent

/** Relative luminance (WCAG). */
internal fun luminanceOf(c: Color): Float {
    fun ch(v: Float) = if (v <= 0.03928f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    return 0.2126f * ch(c.red) + 0.7152f * ch(c.green) + 0.0722f * ch(c.blue)
}

/** The contrast between two colours, 1 to 21 (WCAG). */
internal fun contrastOf(a: Color, b: Color): Float {
    val la = luminanceOf(a); val lb = luminanceOf(b)
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

/** Icons and controls need this much contrast with the page to be seen (WCAG non-text contrast). */
internal const val ACCENT_MIN_CONTRAST = 3f

/**
 * [colour], made darker on a light [page] or lighter on a dark one until it can be seen there (issue #404):
 * the same colour, just a shade that stands out. Kept as it is when it already does.
 */
internal fun readableOn(colour: Color, page: Color, min: Float = ACCENT_MIN_CONTRAST): Color {
    if (contrastOf(colour, page) >= min) return colour
    val toward = if (luminanceOf(page) > 0.18f) Color.Black else Color.White
    var step = 1
    while (step <= 20) {
        val c = androidx.compose.ui.graphics.lerp(colour, toward, step / 20f)
        if (contrastOf(c, page) >= min) return c
        step++
    }
    return toward
}

/** The accent a theme whose own colour is [themeColour] would have on [page], for a preview of that theme. */
internal fun previewAccent(selection: SelectionColour, themeColour: Color, page: Color, dark: Boolean): Color =
    accentFor(selectionColourOf(selection, themeColour, dark), page)

/** The accent for this page: the picked one ([fill]), in a shade that can be seen on [page]. */
internal fun accentFor(fill: Color, page: Color): Color = shadeOn(fill, page, ACCENT_WORDS_CONTRAST)

/** [colour] in the shade that has [min] contrast on [page]: deeper on a light page, lighter on a dark one. */
internal fun shadeOn(colour: Color, page: Color, min: Float): Color {
    if (contrastOf(colour, page) >= min) return colour
    // Deeper or lighter with its hue and strength kept: mixed with black, amber came out a dull brown.
    val (h, sat, l) = hslOf(colour)
    val lighter = luminanceOf(page) <= 0.18f
    for (step in 1..ACCENT_SHADES) {
        val t = step / ACCENT_SHADES.toFloat()
        val c = Color.hsl(h, sat, if (lighter) l + (1f - l) * t else l * (1f - t))
        if (contrastOf(c, page) >= min) return c
    }
    return if (lighter) Color.White else Color.Black
}
private const val ACCENT_SHADES = 40

/**
 * The accent is words too (group headings, text buttons, a text box's label), so it gets the contrast words need,
 * not the 3 to 1 of an icon: on a light page amber was a pale tan at 3 to 1 once every control took it (#1727).
 */
internal const val ACCENT_WORDS_CONTRAST = 4.5f

/** Text and icons on [selected]: near black or white, whichever stands out more. */
internal fun onSelectionColourOf(selected: Color): Color {
    // Whichever reads better: Pink and Red got white at 3.6 to 1 where near black is 5 to 1, and buttons' words
    // are on the accent now (#1727).
    val ink = Color(0xFF1A1400)
    return if (contrastOf(ink, selected) >= contrastOf(Color.White, selected)) ink else Color.White
}

/** [this] with selected items in [selected]: Material's chips, tab bar and segmented buttons use the secondary container. */
private fun ColorScheme.withSelection(selected: Color): ColorScheme =
    copy(secondaryContainer = selected, onSecondaryContainer = onSelectionColourOf(selected))

/**
 * [this] with everything Material draws as on, focused or pressable in [accent] (issue #1727). A text field's line and cursor, a
 * switch, a slider, a tick box, a loading ring and a text button all take the scheme's `primary`, which was the
 * theme's colour: with the Ocean theme and the Amber accent a page showed blue and amber as "on". The theme now only
 * tints pages and boxes; the theme's own colour is still [ThemeAccent].
 */
internal fun ColorScheme.withAccent(accent: Color): ColorScheme =
    copy(primary = accent, onPrimary = onSelectionColourOf(accent))

/**
 * [this] with what went wrong in the Problem colour that's set (issue #1731): Material's own error red is what a
 * failed line, a wrong text box and a "Remove" in words are drawn in, so setting it here reaches them all.
 */
internal fun ColorScheme.withProblem(problem: NoticeColour): ColorScheme =
    problem.on(surface).let { copy(error = it, onError = onSelectionColourOf(it)) }

/**
 * A slider whose way still to go is grey, so how far it's set reads at a glance: Material draws that part in the
 * chosen items' fill, which is the accent too, and the whole track came out one colour (#1727).
 */
@Composable
fun sliderColours(): androidx.compose.material3.SliderColors = androidx.compose.material3.SliderDefaults.colors(
    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** The part of a progress bar not reached yet: grey, for the same reason as [sliderColours]. */
val ProgressTrack: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHighest

/** The chosen theme; with nothing chosen, Siansa's own scheme as it is. What an install starts with is in its settings ([themeChoiceOf]). */
data class ThemeChoice(
    val mode: ThemeMode = ThemeMode.AUTO,
    val colours: ThemeColours = ThemeColours.DEFAULT,
    val pureBlack: Boolean = false,
    /** The seed for [ThemeColours.YOURS], as ARGB. */
    val seed: Int = app.siansa.data.DEFAULT_THEME_SEED,
    /** The accent colour (issues #313, #404). */
    val selection: SelectionColour = SelectionColour.DEFAULT,
    /** The background, and the boxes while they match it (issue #761). */
    val surfaces: SurfaceColour = SurfaceColour.GREY,
    /** The boxes' colour, how far they stand out (0 to 10) and whether each has a thin outline. */
    val boxes: BoxColour = BoxColour.MATCH,
    val boxLight: Int = app.siansa.data.SCHEME_BOX_LIGHT,
    val outline: Boolean = false,
    val text: TextStrength = TextStrength.NORMAL,
    val values: ValueColour = ValueColour.FROST,
    /** The colour of normal icons (issue #1729). */
    val icons: IconShade = IconShade.SOFT,
    /** The colour of each kind of notice (issue #1731). */
    val notices: NoticeColours = NoticeColours(),
)

/** [this] with [choice]'s boxes and text: the parts of the theme set apart from its colour scheme. */
internal fun ColorScheme.withParts(choice: ThemeChoice, dark: Boolean, accent: Color): ColorScheme =
    withBoxes(choice.boxes, choice.boxLight, dark, accent).withText(choice.text, dark)

/** A thin line around a box, when the theme's Outline is on (Settings › Design lab › Colours › Boxes). */
@Composable
fun Modifier.boxOutline(shape: androidx.compose.ui.graphics.Shape): Modifier =
    if (LocalChoice.current.outline) border(BOX_OUTLINE, MaterialTheme.colorScheme.outline.copy(alpha = BOX_OUTLINE_ALPHA), shape) else this

private val BOX_OUTLINE = 1.dp  // spacing: exact
private const val BOX_OUTLINE_ALPHA = 0.55f

/** Filled selected items (chips, the current tab): the accent colour exactly as picked in Themes (issue #404). */
val Selected: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondaryContainer

/** Text and icons on [Selected]. */
val OnSelected: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSecondaryContainer

/**
 * The accent colour (issue #404): play buttons, active controls, hearts and the playing song. The same colour
 * as [Selected], in a shade that can be seen on the page.
 */
val Accent: Color
    @Composable @ReadOnlyComposable get() = LocalAccent.current

/** A favourite artist's filled heart: red in every theme and with Dynamic colours, as a heart is expected to be. */
val FavouriteRed = Color(0xFFE5534B)

/** Text and icons on [Accent]. */
val OnAccent: Color
    @Composable @ReadOnlyComposable get() = LocalOnAccent.current

/** The theme's dark colours, for parts that are always dark (the bar behind the tabs, cover pages). */
val DarkColours: ColorScheme
    @Composable @ReadOnlyComposable get() = LocalDarkColours.current

/** The theme's own accent, before any picked colour (the "Match theme" swatch in Themes). */
val ThemeAccent: Color
    @Composable @ReadOnlyComposable get() = LocalThemeAccent.current

private val LocalAccent = staticCompositionLocalOf { Brand.Amber }

/**
 * [content] in its own accent, [accent] with [onAccent] on it, when given (now playing's colours from the cover, issue
 * #970); otherwise the theme's.
 */
@Composable
fun WithAccent(accent: Color?, onAccent: Color?, content: @Composable () -> Unit) {
    if (accent == null || onAccent == null) content()
    else CompositionLocalProvider(LocalAccent provides accent, LocalOnAccent provides onAccent, content = content)
}
private val LocalThemeAccent = staticCompositionLocalOf { Brand.Amber }
private val LocalOnAccent = staticCompositionLocalOf { Color(0xFF2A1700) }
private val LocalDarkColours = staticCompositionLocalOf { SiansaDark }
internal val LocalChoice = staticCompositionLocalOf { ThemeChoice() }

private val SiansaDark = darkColorScheme(
    primary = Brand.Amber,
    onPrimary = Color(0xFF2A1700),
    primaryContainer = Color(0xFF3D2A55),
    onPrimaryContainer = Color(0xFFF1E8FF),
    secondary = Brand.Violet,
    onSecondary = Color(0xFF1E1240),
    secondaryContainer = Color(0xFF2E2450),
    onSecondaryContainer = Color(0xFFE6DDFF),
    tertiary = Color(0xFFFF8A7A),
    background = Brand.Plum,
    onBackground = Color(0xFFEDE7F6),
    surface = Brand.Plum,
    onSurface = Color(0xFFEDE7F6),
    surfaceVariant = Brand.PlumHigh,
    onSurfaceVariant = Color(0xFFB9B0CC),
    surfaceContainerLowest = Color(0xFF0B0814),
    surfaceContainerLow = Color(0xFF161124),
    surfaceContainer = Brand.PlumRaised,
    surfaceContainerHigh = Brand.PlumHigh,
    surfaceContainerHighest = Color(0xFF322A4D),
    outline = Color(0xFF6E6585),
    outlineVariant = Color(0xFF3A3250),
)

private val SiansaLight = lightColorScheme(
    primary = Brand.AmberDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE4FF),
    onPrimaryContainer = Color(0xFF22164A),
    secondary = Brand.VioletDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E0FF),
    background = Color(0xFFFBF8FF),
    surface = Color(0xFFFBF8FF),
    surfaceVariant = Color(0xFFEAE4F3),
    surfaceContainer = Color(0xFFF2EDF9),
    surfaceContainerHigh = Color(0xFFECE6F5),
)

/** Dark colours on a pure black background (OLED screens). */
private fun ColorScheme.onBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = lerp(surfaceContainerLow, 0.45f),
    surfaceContainer = lerp(surfaceContainer, 0.55f),
    surfaceContainerHigh = lerp(surfaceContainerHigh, 0.65f),
    surfaceContainerHighest = lerp(surfaceContainerHighest, 0.75f),
)

/** [c] darkened towards black: [keep] of its brightness stays. */
private fun lerp(c: Color, keep: Float) = Color(c.red * keep, c.green * keep, c.blue * keep, c.alpha)

internal fun ThemeTones.Roles.toScheme(dark: Boolean): ColorScheme {
    fun c(v: Int) = Color(v)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
        inversePrimary = c(inversePrimary),
        secondary = c(secondary), onSecondary = c(onSecondary), secondaryContainer = c(secondaryContainer), onSecondaryContainer = c(onSecondaryContainer),
        tertiary = c(tertiary), onTertiary = c(onTertiary), tertiaryContainer = c(tertiaryContainer), onTertiaryContainer = c(onTertiaryContainer),
        background = c(surface), onBackground = c(onSurface), surface = c(surface), onSurface = c(onSurface),
        surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant), surfaceTint = c(primary),
        inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface),
        outline = c(outline), outlineVariant = c(outlineVariant),
        surfaceBright = c(containerHighest), surfaceDim = c(surface),
        surfaceContainerLowest = c(containerLowest), surfaceContainerLow = c(containerLow), surfaceContainer = c(container),
        surfaceContainerHigh = c(containerHigh), surfaceContainerHighest = c(containerHighest),
    )
}

/** The colours for [colours] in light or [dark]; pure black only applies to dark. [seed] is used for "Your colour". */
@Composable
fun themeScheme(
    colours: ThemeColours,
    dark: Boolean,
    pureBlack: Boolean = false,
    seed: Int = LocalChoice.current.seed,
    surfaces: SurfaceColour = LocalChoice.current.surfaces,
): ColorScheme {
    val context = LocalContext.current
    val base = when {
        colours == ThemeColours.YOURS -> remember(seed, dark) { ThemeTones.scheme(seed, dark, mono = ThemeTones.isGrey(seed), ink = ThemeTones.isGrey(seed)).toScheme(dark) }
        colours == ThemeColours.SIANSA -> if (dark) SiansaDark else SiansaLight
        colours == ThemeColours.WALLPAPER && ThemeColours.wallpaperAvailable ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        colours.seed != null -> remember(colours, dark) {
            ThemeTones.scheme((colours.seed ?: 0L).toInt(), dark, mono = colours == ThemeColours.MONO).toScheme(dark)
        }
        else -> if (dark) SiansaDark else SiansaLight
    }
    val toned = base.withSurfaces(surfaces, dark)
    return if (dark && pureBlack) toned.onBlack() else toned
}

/** The accent of [colours]: Siansa keeps its bright amber in light and dark, the others use their main colour. */
private fun accentOf(colours: ThemeColours, scheme: ColorScheme): Color =
    if (colours == ThemeColours.SIANSA) Brand.Amber else scheme.primary


/** Whether [choice] is dark right now (Auto follows the phone, including its dark-mode schedule). */
@Composable
fun isDark(choice: ThemeChoice): Boolean = when (choice.mode) {
    ThemeMode.AUTO -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** The app's theme: [choice]'s colours, light or dark. */
@Composable
fun SiansaTheme(choice: ThemeChoice = ThemeChoice(), content: @Composable () -> Unit) {
    val dark = isDark(choice)
    val plain = themeScheme(choice.colours, dark, choice.pureBlack, choice.seed, choice.surfaces)
    val fill = selectionColourOf(choice.selection, accentOf(choice.colours, plain), dark)
    val accent = accentFor(fill, plain.surface)
    val scheme = plain.withSelection(fill).withParts(choice, dark, fill).withAccent(accent).withProblem(choice.notices.problem)
    val darkPlain = if (dark) plain else themeScheme(choice.colours, true, choice.pureBlack, choice.seed, choice.surfaces)
    val darkFill = selectionColourOf(choice.selection, accentOf(choice.colours, darkPlain), true)
    val darkScheme = darkPlain.withSelection(darkFill).withParts(choice, true, darkFill).withAccent(accentFor(darkFill, darkPlain.surface)).withProblem(choice.notices.problem)
    CompositionLocalProvider(
        LocalChoice provides choice,
        LocalAccent provides accent,
        LocalOnAccent provides onSelectionColourOf(accent),
        LocalThemeAccent provides selectionColourOf(SelectionColour.THEME, accentOf(choice.colours, plain), dark),
        LocalDarkColours provides darkScheme,
        LocalIconColours provides iconColoursOf(choice.icons, scheme.onSurface, scheme.onSurfaceVariant, accent),
    ) {
        MaterialTheme(colorScheme = scheme, shapes = lookShapes(), content = content)
    }
}

/**
 * Material's own shapes from the look's corners, so what Material draws by itself (a menu, a card, a box to type in)
 * follows the Design lab's Corners as Siansa's own pieces do: its small is a piece's corner ([Corner.Piece]), its large
 * a card's ([Corner.Card]), the step between them and the one under them in proportion. As the look comes these are
 * Material's own 4, 8, 12 and 16 dp. Its largest stays as it is: sheets and dialogs keep their shape.
 */
@Composable
internal fun lookShapes(): androidx.compose.material3.Shapes {
    val piece = Corner.Piece
    val card = Corner.Card
    return androidx.compose.runtime.remember(piece, card) {
        androidx.compose.material3.Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(piece / 2), small = androidx.compose.foundation.shape.RoundedCornerShape(piece),
            medium = androidx.compose.foundation.shape.RoundedCornerShape((piece + card) / 2), large = androidx.compose.foundation.shape.RoundedCornerShape(card),
        )
    }
}

/** The theme's dark colours whatever the setting, for pages with their own dark background (cover pages). */
@Composable
fun SiansaDarkTheme(content: @Composable () -> Unit) {
    val choice = LocalChoice.current
    val plain = themeScheme(choice.colours, true, seed = choice.seed, surfaces = choice.surfaces)
    val fill = selectionColourOf(choice.selection, accentOf(choice.colours, plain), true)
    val accent = accentFor(fill, plain.surface)
    val scheme = plain.withSelection(fill).withParts(choice, true, fill).withAccent(accent).withProblem(choice.notices.problem)
    CompositionLocalProvider(
        LocalAccent provides accent,
        LocalOnAccent provides onSelectionColourOf(accent),
        LocalThemeAccent provides selectionColourOf(SelectionColour.THEME, accentOf(choice.colours, plain), true),
        // Text on these pages is light, also when the phone is in light mode: before, text without a colour
        // of its own took the light theme's dark one and all but vanished ("Top artists" on Your month).
        androidx.compose.material3.LocalContentColor provides scheme.onSurface,
        // Over a cover, icons keep the colour around them (#1729).
        LocalIconColours provides null,
    ) {
        MaterialTheme(colorScheme = scheme, shapes = lookShapes(), content = content)
    }
}

/**
 * Liked songs' picture behind its white heart (issue #1742): a deep red to a warm coral, the hearts' red family, the
 * same in every theme and wherever it's drawn (its page, Your Library, Home, Downloads, the theme preview).
 */
val LikedGradient: Pair<Color, Color> = Color(0xFF7A1426) to Color(0xFFFF6B5E)

/** Two colours for gradient tiles (the library's avatar): Siansa's amber and violet, or the theme's main and third colours. */
val BrandGradient: List<Color>
    @Composable @ReadOnlyComposable get() =
        if (LocalChoice.current.colours == ThemeColours.SIANSA) listOf(Brand.Amber, Brand.VioletDeep)
        else listOf(ThemeAccent, MaterialTheme.colorScheme.tertiary)  // the theme's own: the scheme's primary is the accent (#1727)

/** The theme saved in [settings]. */
fun themeChoiceOf(settings: app.siansa.data.AppSettings): ThemeChoice = ThemeChoice(
    mode = ThemeMode.entries.firstOrNull { it.name == settings.themeMode } ?: ThemeMode.AUTO,
    colours = ThemeColours.parse(settings.themeColours).let { if (it == ThemeColours.WALLPAPER && !ThemeColours.wallpaperAvailable) ThemeColours.DEFAULT else it },
    pureBlack = settings.pureBlack,
    seed = settings.themeSeed,
    selection = SelectionColour.parse(settings.themeSelection),
    surfaces = SurfaceColour.parse(settings.surfaceColour),
    boxes = BoxColour.parse(settings.boxColour),
    boxLight = settings.boxLight,
    outline = settings.boxOutline,
    text = TextStrength.parse(settings.textStrength),
    values = ValueColour.parse(settings.valueColour),
    icons = IconShade.parse(settings.iconShade),
    notices = NoticeColours.parse(settings.noticeColours),
)
