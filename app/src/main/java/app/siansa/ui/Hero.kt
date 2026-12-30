package app.siansa.ui

import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * A page whose picture fills the top of the screen, up behind the status bar (an artist's page). Scrolling
 * moves the page up over the picture, which stays almost still, zooms gently and fades out. Behind it all is one
 * gradient from the picture's colour into the page's ([HeroWash]); the picture thins out over it, so there is no line
 * between the two at any scroll.
 * [title] sits large at the foot of the picture and rides up with the page. As it goes under the title bar it fades
 * out and the bar comes in, in one step ([GlassBar]): a wash of [color] that the page dissolves
 * into, with the name small in the middle. [pinned] (the release-type tabs) sits under the bar, on the same wash, once
 * the page has scrolled past them.
 *
 * [scrolledPx] is how far the first item has scrolled; the list or grid must start with [HeroSpacer]
 * and use the given modifier, which cuts its items off under the title bar.
 */
@Composable
fun HeroPage(
    title: String,
    heroHeight: Dp,
    scrolledPx: Float,
    onBack: () -> Unit,
    color: Color,
    image: @Composable BoxScope.(Modifier) -> Unit,
    // No picture at all, only [color] in its place: no shade behind the name, which would show as a band on a plain colour.
    plain: Boolean = false,
    // Kept under the title bar while it's given (the artist's release-type tabs once scrolled to, issue #1029).
    pinned: (@Composable () -> Unit)? = null,
    // A line under the name (the artist's releases and songs), "" while it isn't known. It rides up with the name and fades out with it (it stayed on the picture and went behind the page as that slid up).
    about: String = "",
    content: @Composable (pageModifier: Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val heroPx = with(density) { heroHeight.toPx() }
    val progress = (scrolledPx / heroPx).coerceIn(0f, 1f)
    val surface = MaterialTheme.colorScheme.surface
    val light = surface.luminance() > 0.5f
    // The picture's colour runs on down the page under it (the buttons, Popular's heading) and into the page's own by the
    // first song; it goes as the picture does, so the page is its own colour once the picture has scrolled away.
    // Off in the Design lab (Pages › Artist's colour down the page), the page is its own colour from the picture's foot.
    val carries = LocalGlassLook.current.artistCarry
    val tone = remember(color, surface) { HeroWash.tone(color, surface) }
    val dp = density.density
    val washFrom = heroPx - (if (carries) HeroWash.START_ABOVE else HeroWash.SHORT_START_ABOVE) * dp
    val washTo = heroPx + (if (carries) HeroWash.END_BELOW * dp else 0f)
    // A picture cut lower for a low screen thins out over as much less, so its top is still there.
    val low = heroFadeShare(heroHeight.value)
    val pictureFrom = heroPx - (if (light) HeroWash.PICTURE_FROM_LIGHT else HeroWash.PICTURE_FROM) * dp * low
    val pictureTo = heroPx - (if (light) HeroWash.PICTURE_TO_LIGHT else HeroWash.PICTURE_TO) * dp * low
    // Made once, not on every scrolled pixel: scrolling only moves the layers they're drawn in.
    val wash = remember(tone, surface, washFrom, washTo) { Modifier.heroWash(tone, surface, washFrom, washTo) }
    val thinning = remember(pictureFrom, pictureTo) { Modifier.thinOut(pictureFrom, pictureTo) }
    val grain = remember(pictureFrom, heroPx, washTo) { Modifier.fadeGrain(pictureFrom, heroPx - (heroPx - pictureFrom) / 2f, washTo) }
    val shade = remember(light, plain, pictureFrom, heroPx) { heroShade(!light && !plain, pictureFrom / heroPx) }
    // Eased: holds while you start scrolling, then melts away.
    val there = 1f - smooth(progress)

    Box(Modifier.fillMaxSize().background(surface)) {
        // The colour, moving with the page.
        val washHeight = with(density) { washTo.toDp() }
        Box(
            Modifier.fillMaxWidth().requiredHeightFromTop(washHeight)
                .graphicsLayer { translationY = -min(scrolledPx, heroPx); alpha = there }
                .then(wash).testTag("heroWash"),
        )
        // The picture's room moves with the page too, and what the picture thins out by; the picture in it is moved back
        // down again, so it drifts up slowly while the page goes over it, as if it stayed put.
        Box(
            Modifier
                .fillMaxWidth()
                // Its whole height on a screen shorter than it too (split screen): cut short, it would end in a line.
                .requiredHeightFromTop(heroHeight)
                .graphicsLayer {
                    translationY = -min(scrolledPx, heroPx)
                    alpha = there
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .then(thinning),
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    translationY = min(scrolledPx, heroPx) * (1f - HERO_DRIFT)
                    val scale = 1f + progress * 0.06f
                    scaleX = scale
                    scaleY = scale
                },
            ) {
                // The page's colour until the picture is there, and in its place when there is none.
                Box(Modifier.fillMaxSize().background(color))
                image(Modifier.fillMaxSize())
            }
            Box(Modifier.fillMaxSize().background(shade))
        }
        Box(
            Modifier.fillMaxWidth().requiredHeightFromTop(washHeight)
                .graphicsLayer { translationY = -min(scrolledPx, heroPx); alpha = there }
                .then(grain),
        )

        // The name's way: it rides up with the page, and the bar comes in as it goes under it.
        val statusPx = WindowInsets.statusBars.getTop(density).toFloat()
        val barPx = with(density) { GlassBar.HEIGHT.toPx() }
        var nameHeight by remember { mutableIntStateOf(0) }
        var pinnedPx by remember { mutableIntStateOf(0) }
        // The name and the line under it, as one block, rest this far above the picture's foot.
        var wordsHeight by remember { mutableIntStateOf(0) }
        val restsAt = heroPx - with(density) { Space.Medium.toPx() } - scrolledPx
        val nameTop = restsAt - wordsHeight
        val barStep = if (nameHeight == 0) 0f else GlassBar.step(nameTop, nameHeight.toFloat(), statusPx + barPx, with(density) { GlassBar.LEAD.toPx() })
        // The wash runs out below the tabs when they're pinned under the bar.
        val washPx = statusPx + barPx + (if (pinned != null) pinnedPx else 0) + with(density) { GlassBar.TAIL.toPx() }
        GlassBarFill(color, with(density) { washPx.toDp() }, amount = { barStep })

        val pageModifier = Modifier.cutUnderBar({ washPx }, { barStep })
        content(pageModifier)

        // White on a dark page's colour; the page's own dark words on a light page, where the picture is gone from behind
        // them and the colour is a pale one.
        val ink = if (light) MaterialTheme.colorScheme.onSurface else Color.White
        val halo = if (light) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.45f)
        val bigStyle = TextStyles.Display.copy(fontWeight = FontWeight.Black, shadow = Shadow(halo, Offset(0f, 2f), 14f))
        // On one line: a long name is set a little smaller to fit it, down to [MIN_NAME_FIT], and cut off with "…"
        // beyond that.
        val measurer = rememberTextMeasurer()
        val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
        val nameWidthPx = screenWidthPx - 2 * with(density) { Space.Page.toPx() }
        val nameStyle = remember(title, bigStyle, nameWidthPx) { fitOneLine(measurer, title, bigStyle, nameWidthPx) }
        Column(Modifier.fillMaxWidth()) {
            // On a light page the arrow turns dark once the picture is gone from behind it, and white again on the bar.
            val behindArrow = there * HeroWash.left(statusPx + barPx / 2f + scrolledPx, pictureFrom, pictureTo)
            val dark = if (light) darkArrow(behindArrow, barStep) else 0f
            val arrow = HeroWash.mix(Color.White, MaterialTheme.colorScheme.onSurface, dark)
            GlassTitleBar(title, onBack, titleAmount = { GlassBar.barTitle(barStep) }, tag = "heroTitleBar", arrow = arrow)
            if (pinned != null) {
                // On the bar's wash, as one with it, its words white as the title's.
                Box(Modifier.fillMaxWidth().onSizeChanged { pinnedPx = it.height }.testTag("heroPinned")) { pinned() }
            }
        }

        // The name and its line, over the page: they ride up with it and fade out as the name goes under the bar.
        // Centred, over the dock under the picture (style kit › Page buttons).
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = Space.Page, end = Space.Page)
                .onSizeChanged { wordsHeight = it.height }
                .graphicsLayer {
                    // By its height in this very frame: by the height it had in the last one, the name was too low for a
                    // frame when it came, and jumped.
                    translationY = restsAt - size.height
                    alpha = if (nameHeight == 0) 0f else GlassBar.pageTitle(barStep)
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                style = nameStyle,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.onSizeChanged { nameHeight = it.height }.testTag("heroName"),
            )
            // The line has its room before there's something to say, so the name stays where it is when it comes.
            Spacer(Modifier.height(Space.Tight))
            Text(
                about,
                style = TextStyles.Detail.copy(shadow = Shadow(halo, Offset(0f, 1f), 8f)),
                color = ink.copy(alpha = 0.85f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (about.isEmpty()) Modifier.clearAndSetSemantics { } else Modifier.testTag("artistAbout"),
            )
        }
    }
}

/** A long title set smaller to fit one line [widthPx] wide, down to [MIN_NAME_FIT] of [style], then cut off with "…". */
fun fitOneLine(measurer: androidx.compose.ui.text.TextMeasurer, title: String, style: androidx.compose.ui.text.TextStyle, widthPx: Float): androidx.compose.ui.text.TextStyle {
    val full = measurer.measure(title, style, maxLines = 1, softWrap = false).size.width
    val fit = if (full <= 0) 1f else (widthPx / full).coerceIn(MIN_NAME_FIT, 1f)
    return style.copy(fontSize = style.fontSize * fit, lineHeight = style.lineHeight * fit)
}

internal fun smooth(t: Float): Float = t * t * (3f - 2f * t)

/** The back arrow's button, before the bar's title. */
internal val BACK_BUTTON = 48.dp


/** How much smaller a long artist name may be set to fit one line before it's cut off with "…". */
private const val MIN_NAME_FIT = 0.6f

/** How fast the picture drifts up as the page slides over it: slowly, so it seems to stay put. */
private const val HERO_DRIFT = 0.3f

/**
 * Shade on the picture itself: a little at the top, for the clock and the back arrow, and some behind the name
 * ([behindName]) below [from] (a share of its height). It thins out with the picture, so it can't leave an edge.
 */
private fun heroShade(behindName: Boolean, from: Float): Brush = object : ShaderBrush() {
    override fun createShader(size: Size): Shader = seeThrough(0f, size.height) { y ->
        if (y < from) 0.25f * (1f - HeroWash.ease(y / from))
        else if (behindName) 0.6f * HeroWash.ease((y - from) / (1f - from)) else 0f
    }
}

/** [height] tall from the top of the page, taller than the screen's room for it or not. */
private fun Modifier.requiredHeightFromTop(height: Dp): Modifier =
    wrapContentHeight(Alignment.Top, unbounded = true).height(height)

/** The title bar's height under the status bar: an icon button and the bar's padding. */
val HERO_TITLE_BAR = 56.dp

/** The spacer every hero page's list or grid starts with. */
@Composable
fun HeroSpacer(heroHeight: Dp) {
    Spacer(Modifier.fillMaxWidth().height(heroHeight))
}
