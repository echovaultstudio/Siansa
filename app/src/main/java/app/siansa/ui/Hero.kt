package app.siansa.ui

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * A page whose picture fills the top of the screen, up behind the status bar (an artist's page). Scrolling
 * slides the page up over the picture, which stays almost still, zooms gently and fades out into [color];
 * the page comes up with a soft edge, so the picture fades into it rather than being cut off (issue #1029).
 * [title] sits large at the foot of the picture and rides up with the page. As it goes under the title bar it fades
 * out and the bar comes in, in one step ([GlassBar]): a wash of [color] that the page dissolves
 * into, with the name small in the middle. [pinned] (the release-type tabs) sits under the bar, on the same wash, once
 * the page has scrolled past them.
 *
 * [scrolledPx] is how far the first item has scrolled; the list or grid must start with [HeroSpacer]
 * and use the given modifier, which paints the page behind its items.
 */
@Composable
fun HeroPage(
    title: String,
    heroHeight: Dp,
    scrolledPx: Float,
    onBack: () -> Unit,
    color: Color,
    image: @Composable BoxScope.(Modifier) -> Unit,
    overlay: @Composable BoxScope.() -> Unit = {},
    // How dark [overlay] makes the picture's foot, 0 to 1 (the band the name sits on): the page under the picture
    // starts as dark, so the colour runs on with no line where the picture ends.
    footShade: Float = 0f,
    // Kept under the title bar while it's given (the artist's release-type tabs once scrolled to, issue #1029).
    pinned: (@Composable () -> Unit)? = null,
    // A line under the name (the artist's releases and songs). It rides up with the name and fades out with it (it stayed on the picture and went behind the page as that slid up).
    about: String = "",
    content: @Composable (pageModifier: Modifier) -> Unit,
) {
    val density = LocalDensity.current
    val heroPx = with(density) { heroHeight.toPx() }
    val softPx = with(density) { SOFT_EDGE.toPx() }
    val progress = (scrolledPx / heroPx).coerceIn(0f, 1f)
    val surface = MaterialTheme.colorScheme.surface
    // The picture's colour carries on down the page under it (the buttons, the release types, the first rows) and runs
    // out into the page; it goes as the picture does, so the page is its own colour once the picture has scrolled away.
    // Off in the Design lab (Pages › Artist), the page is its own colour from the picture's foot, as it was.
    val carries = LocalGlassLook.current.artistCarry
    val foot = remember(color, surface, carries) { if (carries) heroFoot(color, surface) else surface }
    // The same colour as it shows at the picture's foot, under the caller's dark band.
    val shown = remember(foot, footShade, carries) { if (carries) lerp(foot, Color.Black, footShade.coerceIn(0f, 1f)) else foot }
    val carryPx = with(density) { HERO_CARRY.toPx() }

    Box(Modifier.fillMaxSize().background(surface)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .background(color)
                .graphicsLayer {
                    // Drifts up slowly while the page slides over it, as if it stayed put.
                    translationY = -min(scrolledPx, heroPx) * HERO_DRIFT
                    // Eased fade: holds while you start scrolling, then melts away.
                    alpha = 1f - progress * progress * (3f - 2f * progress)
                    val scale = 1f + progress * 0.06f
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            image(Modifier.fillMaxSize())
            // A long, soft fade from the picture into the page colour.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.25f),
                        0.35f to Color.Transparent,
                        0.65f to color.copy(alpha = 0.35f),
                        1f to foot,
                    )
                )
            )
            Box(Modifier.align(Alignment.BottomStart)) { overlay() }
        }

        // Paints the page behind the scrolling content, starting where the picture ends, with a soft edge above it
        // (issue #1029): the picture fades into the page as it slides up, instead of the page's hard top edge cutting
        // across it. At rest the picture's own fade is there, and the name on it stays clear, so the edge grows in as
        // the page starts to move.
        // The name's way: it rides up with the page, and the bar comes in as it goes under it.
        val statusPx = WindowInsets.statusBars.getTop(density).toFloat()
        val barPx = with(density) { GlassBar.HEIGHT.toPx() }
        var nameHeight by remember { mutableIntStateOf(0) }
        var pinnedPx by remember { mutableIntStateOf(0) }
        // The name and the line under it, as one block, rest this far above the picture's foot.
        var wordsHeight by remember { mutableIntStateOf(0) }
        val nameTop = heroPx - wordsHeight - with(density) { Space.Medium.toPx() } - scrolledPx
        val barStep = if (nameHeight == 0) 0f else GlassBar.step(nameTop, nameHeight.toFloat(), statusPx + barPx, with(density) { GlassBar.LEAD.toPx() })
        // The wash runs out below the tabs when they're pinned under the bar.
        val washPx = statusPx + barPx + (if (pinned != null) pinnedPx else 0) + with(density) { GlassBar.TAIL.toPx() }
        GlassBarFill(color, with(density) { washPx.toDp() }, amount = { barStep })

        val pageModifier = Modifier.cutUnderBar({ washPx }, { barStep }).drawBehind {
            val top = (heroPx - scrolledPx).coerceAtLeast(0f)
            val soft = (scrolledPx / softPx).coerceIn(0f, 1f)
            // How much of the colour is left: all at rest, none once the picture is gone, as the picture fades.
            val head = lerp(surface, shown, 1f - smooth(progress))
            if (soft > 0f && top > 0f) {
                drawRect(
                    Brush.verticalGradient(
                        0f to head.copy(alpha = 0f),
                        0.6f to head.copy(alpha = 0.55f * soft),
                        1f to head.copy(alpha = soft),
                        startY = top - softPx,
                        endY = top,
                    ),
                    topLeft = Offset(0f, top - softPx),
                    size = Size(size.width, softPx),
                )
            }
            drawRect(surface, topLeft = Offset(0f, top), size = Size(size.width, size.height - top))
            // Three colours only, each solid: the colour, a third of it half way, the page.
            val room = minOf(carryPx, size.height - top)
            if (carries && progress < 1f && room > 0f) {
                drawRect(
                    Brush.verticalGradient(0f to head, 0.5f to lerp(surface, head, CARRY_HALF), 1f to surface, startY = top, endY = top + carryPx),
                    topLeft = Offset(0f, top), size = Size(size.width, room),
                )
            }
        }
        content(pageModifier)

        val bigStyle = TextStyles.Display.copy(
            fontWeight = FontWeight.Black,
            // Reads on any photo, and on the page as the photo fades.
            shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 14f),
        )
        // On one line: a long name is set a little smaller to fit it, down to [MIN_NAME_FIT], and cut off with "…"
        // beyond that.
        val measurer = rememberTextMeasurer()
        val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
        val nameWidthPx = screenWidthPx - 2 * with(density) { Space.Page.toPx() }
        val nameStyle = remember(title, bigStyle, nameWidthPx) { fitOneLine(measurer, title, bigStyle, nameWidthPx) }
        Column(Modifier.fillMaxWidth()) {
            GlassTitleBar(title, onBack, titleAmount = { GlassBar.barTitle(barStep) }, tag = "heroTitleBar")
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
                    translationY = nameTop
                    alpha = if (nameHeight == 0) 0f else GlassBar.pageTitle(barStep)
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                style = nameStyle,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.onSizeChanged { nameHeight = it.height }.testTag("heroName"),
            )
            if (about.isNotEmpty()) {
                Spacer(Modifier.height(Space.Tight))
                Text(
                    about,
                    style = TextStyles.Detail.copy(shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 8f)),
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("artistAbout"),
                )
            }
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

/** How far down the page the picture's colour runs before it is the page's own. */
private val HERO_CARRY = 420.dp

/** How much of the colour is left half way down its run. */
private const val CARRY_HALF = 0.38f

/** How much of the picture's colour the page under it starts with: less on a light page, where the words are dark. */
private const val CARRY_DARK = 0.8f
private const val CARRY_LIGHT = 0.22f

/** The colour the picture ends in and the page under it starts with: [color] laid part way over the page's own. */
internal fun heroFoot(color: Color, surface: Color): Color =
    lerp(surface, color.copy(alpha = 1f), if (surface.luminance() > 0.5f) CARRY_LIGHT else CARRY_DARK)

/** How tall the soft edge at the top of the page is, where the picture fades into it. */
private val SOFT_EDGE = 140.dp

/** The title bar's height under the status bar: an icon button and the bar's padding. */
val HERO_TITLE_BAR = 56.dp

/** The spacer every hero page's list or grid starts with. */
@Composable
fun HeroSpacer(heroHeight: Dp) {
    Spacer(Modifier.fillMaxWidth().height(heroHeight))
}
