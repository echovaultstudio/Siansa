package app.siansa.ui

import app.siansa.data.StarRatings
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.MiniButton
import androidx.compose.material.icons.rounded.Reorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Casino
import app.siansa.data.HomeMenuItem
import app.siansa.data.NavTab
import app.siansa.data.moved
import app.siansa.log.AppLog
import kotlin.math.roundToInt
import app.siansa.data.shownInOrder
import app.siansa.data.arrangeOrder
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectDragGestures

/** The phone's top bar (issue #681): see-through, black, or hidden for full screen. */
@Composable
internal fun TopBarChoice(selected: app.siansa.data.TopBarStyle, onPick: (app.siansa.data.TopBarStyle) -> Unit) {
    PickOne(
        "Status bar", selected, app.siansa.data.TopBarStyle.entries, "topBar", { it.label }, Modifier.testTag("topBarChoice"),
        hint = "The clock and battery at the top of the screen. " + selected.hint, optionTag = { it.name }, onPick = onPick,
    )
}

/**
 * Settings › Player (Now Playing Style, DJ Mix Bar and Mini Player before, issue #346): the
 * buttons under the controls, the play button's slides and grooves, the order of the DJ mix bar's places, what About
 * this song shows, and star ratings. The mini player's buttons are under Navigation since 6 Dec.
 */
@Composable
fun NowPlayingStyleScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    Screen(title = "Player", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Play button") {
                PlaySlidesSettings(settings.playSlides) { slides ->
                    AppLog.i("Style", "Play button slides: ${slides.format()}")
                    graph.settings.setPlaySlides(slides)
                }
            }
            SettingsGroup("DJ mix bar") {
                Hint("Slide up from the play button and the seek bar opens into this bar: let go on a place to start a DJ mix, stop the one playing, or give it that shape. Hold a row and drag it: top to bottom is left to right on the bar.")
                ArrangeList(
                    order = settings.djBarOrder,
                    shown = settings.djBarOrder.toSet(),
                    label = { it.arrangeLabel },
                    icon = { it.icon(starting = true) },
                    key = { it.id },
                    canHide = { false },
                    canShowMore = false,
                    onChange = { places, _ ->
                        AppLog.i("Style", "DJ mix bar: ${DjBarSpot.format(places)}")
                        graph.settings.setDjBarOrder(places)
                    },
                    eyes = false,
                    edge = 0.dp,  // spacing: exact
                )
                if (settings.djBarOrder != DjBarSpot.default) ActionRow("Reset the order", "Reset", "djBarReset") { graph.settings.setDjBarOrder(DjBarSpot.default) }
            }
            SettingsGroup("About this song") {
                SwitchRow(
                    "How the song is playing",
                    "The file and what plays, side by side: the original, converted to Opus, downloaded, or from the song cache",
                    settings.nowPlayingStreamInfo,
                    tag = "streamInfoSwitch",
                ) {
                    AppLog.i("Style", "Now playing: stream info ${if (it) "on" else "off"}")
                    graph.settings.setNowPlayingStreamInfo(it)
                }
            }
            // Star ratings (issue #1043): only where the server keeps them (Emby and Jellyfin have no five-star rating).
            if (graph.ratings.kept) {
                SettingsGroup("Star ratings") {
                    StarRatingSettings(settings.stars) { stars ->
                        AppLog.i("Style", "Star ratings: ${stars.summary}")
                        graph.settings.setStars(stars)
                    }
                }
            }
            // The TV never plays animated covers, to save what it has (issue #860).
            if (!app.siansa.BuildConfig.TV_APP) {
                SettingsGroup("Covers", tag = "animated-covers") {
                    SwitchRow(
                        "Animated covers",
                        "An animated cover (cover.gif or cover.webp in the album's folder) moves on the album page and in now playing; lists show its first frame. It's downloaded once in full and kept on the phone.",  // server-name: ok (an example of a server that can't)
                        settings.animatedCovers, tag = "animatedCovers",
                    ) { on -> graph.settings.setAnimatedCovers(on) }
                }
            }
            SettingsGroup("Related") {
                RelatedLink("Mini player", "Navigation", "relatedMiniPlayer", nav, "settings/bottom-bar", "mini-player")
                RelatedLink("Bad blend button", "Playback", "relatedBadBlendPlayer", nav, "settings/sound", "crossfade-dj-blends")
            }
        }
    }
}

/**
 * Star ratings (issue #1043): whether songs can be rated, and where the stars show on Now Playing: under the title, in
 * About this song (the lower part), or both. One place always stays on.
 */
@Composable
internal fun StarRatingSettings(stars: StarRatings, onChange: (StarRatings) -> Unit) {
    StyleSwitchRow("Star ratings", "Rate songs from one to five stars. Kept on your server.", stars.on, "starsSwitch") { onChange(stars.copy(on = it)) }
    if (stars.on) {
        StyleSwitchRow("Stars under the title", "Small stars under the artist, always in view", stars.underTitle, "starsUnderTitleSwitch") { onChange(stars.withUnderTitle(it)) }
        StyleSwitchRow("Stars in About this song", "In the lower part of Now Playing", stars.inAbout, "starsInAboutSwitch") { onChange(stars.withInAbout(it)) }
    }
}

/**
 * Play button slides (issue #919): whether a slide from now playing's play button does anything, what each way does,
 * and whether the button gets record grooves while a DJ mix plays.
 */
@Composable
internal fun PlaySlidesSettings(slides: PlaySlides, onChange: (PlaySlides) -> Unit) {
    StyleSwitchRow("Slide from the play button", "Up, down, left or right starts a mix or finds songs. A tap still plays and pauses, and pressing and holding still stops.", slides.on, "playSlidesSwitch") {
        onChange(slides.copy(on = it))
    }
    if (slides.on) {
        SlideWay.entries.forEach { way ->
            PickOne("Slide ${way.label}", slides.of(way), PlaySlide.entries, "slideWay-${way.name.lowercase()}", { it.label }, optionTag = { it.name.lowercase() }) { onChange(slides.with(way, it)) }
        }
    }
    StyleSwitchRow("Record grooves", "The play button looks like a record while a DJ mix plays", slides.grooves, "playGroovesSwitch") {
        onChange(slides.copy(grooves = it))
    }
}

@Composable
private fun StyleSwitchRow(title: String, hint: String, on: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    SwitchRow(title, hint, on, tag = tag, onChange = onChange)
}

/**
 * Settings › Design lab › Navigation (issue #346, #372; regrouped 6 Dec): the bar's style, its tabs in their order (hold a row or
 * grab its 6-dot handle to move it; the eye shows or hides it, up to [NavTab.MAX]; Settings always stays, so these
 * choices can be found), and the mini player: its buttons, and with the floating bar its size, opacity and swipes.
 */
@Composable
fun NavBarStyleScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val shown = settings.navTabs
    fun save(tabs: List<NavTab>) {
        AppLog.i("Style", "Nav bar: ${NavTab.format(tabs)}")
        graph.settings.setNavTabs(tabs)
    }
    val floating = settings.navBarStyle == app.siansa.data.NavBarStyle.FLOATING
    Screen(title = "Navigation", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Bar") {
                NavBarRows(
                    settings.navBarStyle, settings.floatingLabels, settings.floatingFold, settings.floatingGlass, canBlur,
                    onStyle = { style ->
                        AppLog.i("Style", "Bottom bar: ${style.id}")
                        graph.settings.setNavBarStyle(style)
                    },
                    onLabels = { graph.settings.setFloatingLabels(it) },
                    onFold = { graph.settings.setFloatingFold(it) },
                    onGlass = { graph.settings.setFloatingGlass(it) },
                    classicGlass = settings.classicGlass,
                    onClassicGlass = { graph.settings.setClassicGlass(it) },
                    tabName = if (floating) settings.floatingTabName else settings.classicTabName,
                    onTabName = { colour ->
                        AppLog.i("Style", "${settings.navBarStyle.label} bar, the chosen tab's name: ${colour.id}")
                        if (floating) graph.settings.setFloatingTabName(colour) else graph.settings.setClassicTabName(colour)
                    },
                )
            }
            SettingsGroup("Tabs") {
                Hint("Hold a row and drag it, left to right on the bar. Tap the eye to show or hide it. Settings always stays.")
                ArrangeList(
                    order = arrangeOrder(shown, NavTab.entries),
                    shown = shown.toSet(),
                    label = { it.label },
                    icon = { it.icon() },
                    key = { it.route },
                    canHide = { it !in NavTab.required },
                    canShowMore = shown.size < NavTab.MAX,
                    onChange = { order, on -> save(shownInOrder(order, on)) },
                    edge = 0.dp,  // spacing: exact
                )
                if (shown != NavTab.default) ActionRow("Reset the tabs", "Reset", "navTabsReset") { save(NavTab.default) }
            }
            // The mini player's buttons were under Player until 6 Dec: everything about the mini player is here now.
            SettingsGroup("Mini player") {
                Hint("Its buttons: hold a row and drag it, left to right on the bar. Tap the eye to show or hide it. Up to ${MiniButton.MAX} buttons.")
                ArrangeList(
                    order = arrangeOrder(settings.miniButtons, MiniButton.entries),
                    shown = settings.miniButtons.toSet(),
                    label = { it.label },
                    icon = { it.icon() },
                    key = { it.id },
                    canHide = { true },
                    canShowMore = settings.miniButtons.size < MiniButton.MAX,
                    onChange = { order, on ->
                        val buttons = shownInOrder(order, on)
                        AppLog.i("Style", "Mini player buttons: ${MiniButton.format(buttons).ifEmpty { "none" }}")
                        graph.settings.setMiniButtons(buttons)
                    },
                    edge = 0.dp,  // spacing: exact
                )
                if (settings.miniButtons != MiniButton.default) ActionRow("Reset the buttons", "Reset", "miniButtonsReset") { graph.settings.setMiniButtons(MiniButton.default) }
                if (floating) {
                    FloatingMiniRows(
                        settings.floatingSwipe, settings.floatingMiniSize, settings.floatingMiniGlass, canBlur,
                        onSwipe = { graph.settings.setFloatingSwipe(it) },
                        onMiniSize = { graph.settings.setFloatingMiniSize(it) },
                        onMiniGlass = { graph.settings.setFloatingMiniGlass(it) },
                    )
                } else {
                    Hint("With the Floating bar, the mini player also has a size, an opacity and swipes for songs.")
                }
            }
            // How a tap and a hold move you about: here with the rest of getting around the app.
            SettingsGroup("Taps and holds", tag = "taps-and-holds") {
                // One setting for every card on Home: play at once, or open first.
                SwitchRow(
                    "Play on tap",
                    if (settings.homeTapPlays) "A tap on a card on Home plays it. Hold it to open it." else "A tap on a card on Home opens it. Hold it to play it.",
                    settings.homeTapPlays,
                    tag = "homeTapPlays",
                ) { on ->
                    AppLog.i("Settings", "Home cards play on tap: $on")
                    graph.settings.save(graph.settings.current.copy(homeTapPlays = on))
                }
                Hint("Wherever you press and hold, a short buzz tells you it took. On now playing, swipe up for the queue, and hold the cover for the song's menu.")
            }
        }
    }
}

/**
 * The bottom bar's look: Classic, fixed along the bottom, or Floating, a rounded bar over the page
 * with the mini player above it; the floating bar's own settings show under it.
 */
@Composable
internal fun NavBarRows(
    selected: app.siansa.data.NavBarStyle,
    labels: Boolean,
    fold: Boolean,
    /** How see-through the floating bar is, 0 to 100. */
    glass: Int,
    /** Whether the phone blurs behind the glass (Android 12 and newer); without, it's only see-through. */
    blurs: Boolean,
    onStyle: (app.siansa.data.NavBarStyle) -> Unit,
    onLabels: (Boolean) -> Unit,
    onFold: (Boolean) -> Unit,
    onGlass: (Int) -> Unit,
    /** How see-through the classic bar is, 0 to 100. */
    classicGlass: Int,
    onClassicGlass: (Int) -> Unit,
    /** The colour of the chosen tab's name on the bar that's chosen: each bar keeps its own. */
    tabName: app.siansa.data.TabNameColour,
    onTabName: (app.siansa.data.TabNameColour) -> Unit,
) {
    PickOne("Style", selected, app.siansa.data.NavBarStyle.entries, "navBar", { it.label }, hint = selected.hint + ".", optionTag = { it.name }, onPick = onStyle)
    if (selected == app.siansa.data.NavBarStyle.FLOATING) {
        SwitchRow("Names under the icons", "Off: icons only", labels, tag = "floatingLabels", onChange = onLabels)
        // With icons only there's no name to colour.
        if (labels) TabNamePick(tabName, "floatingTabName", onTabName)
        SwitchRow("Shrink while scrolling", "Scrolling down hides the tabs and leaves the mini player; scrolling up brings them back", fold, tag = "floatingFold", onChange = onFold)
        GlassRow(glass, blurs, onGlass)
    } else {
        ClassicGlassRow(classicGlass, onClassicGlass)
        TabNamePick(tabName, "classicTabName", onTabName)
    }
}

/** The colour of the chosen tab's name, the same three on either bar. */
@Composable
private fun TabNamePick(chosen: app.siansa.data.TabNameColour, tag: String, onPick: (app.siansa.data.TabNameColour) -> Unit) {
    PickOne(
        "Chosen tab's name", chosen, app.siansa.data.TabNameColour.entries, tag, { it.label },
        hint = "A colour of the theme, your accent, or plain like the page's words",
        optionTag = { it.name }, onPick = onPick,
    )
}

/** The floating bar's mini player: its size (0 slim … 100 as tall as the classic one), how see-through it is, and its swipes. */
@Composable
internal fun FloatingMiniRows(swipe: Boolean, miniSize: Int, miniGlass: Int, blurs: Boolean, onSwipe: (Boolean) -> Unit, onMiniSize: (Int) -> Unit, onMiniGlass: (Int) -> Unit) {
    PercentRow("Size", "From slim to as tall as the classic one", miniSize, tag = "floatingMiniSize", label = { when (it) { 0 -> "Slim"; 100 -> "Full"; else -> "$it %" } }, onDone = onMiniSize)
    OpacityRow(
        "Opacity",
        if (blurs) "How solid the mini player is. Lower, and the page shows through it, blurred like frosted glass"
        else "How solid the mini player is. Lower, and the page shows through it",
        miniGlass, tag = "floatingMiniGlass", onDone = onMiniGlass,
    )
    SwitchRow("Swipe for songs", "Left for the next song, right for the one before", swipe, tag = "floatingSwipe", onChange = onSwipe)
}

/** The bar's rows and, with Floating, the mini player's, as the Navigation page shows them: for the tests' scenes. */
@Composable
internal fun NavBarChoice(
    selected: app.siansa.data.NavBarStyle,
    labels: Boolean,
    fold: Boolean,
    swipe: Boolean,
    glass: Int = 0,
    onStyle: (app.siansa.data.NavBarStyle) -> Unit,
    onLabels: (Boolean) -> Unit,
    onFold: (Boolean) -> Unit,
    onSwipe: (Boolean) -> Unit,
    onGlass: (Int) -> Unit = {},
    miniSize: Int = app.siansa.data.FLOATING_MINI_SIZE_DEFAULT,
    onMiniSize: (Int) -> Unit = {},
    miniGlass: Int = 0,
    onMiniGlass: (Int) -> Unit = {},
    blurs: Boolean = true,
    classicGlass: Int = app.siansa.data.CLASSIC_GLASS_DEFAULT,
    onClassicGlass: (Int) -> Unit = {},
    // As the bar chosen comes: the Floating bar's is the accent, the Classic bar's the theme's.
    tabName: app.siansa.data.TabNameColour = if (selected == app.siansa.data.NavBarStyle.FLOATING) app.siansa.data.TabNameColour.ACCENT else app.siansa.data.TabNameColour.THEME,
    onTabName: (app.siansa.data.TabNameColour) -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().testTag("navBarChoice"), verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP)) {
        SettingsGroup("Bar") { NavBarRows(selected, labels, fold, glass, blurs, onStyle, onLabels, onFold, onGlass, classicGlass, onClassicGlass, tabName, onTabName) }
        if (selected == app.siansa.data.NavBarStyle.FLOATING) {
            SettingsGroup("Mini player") { FloatingMiniRows(swipe, miniSize, miniGlass, blurs, onSwipe, onMiniSize, onMiniGlass) }
        }
    }
}

/**
 * The floating bar's opacity (named Opacity, not Glass): from 100 %, solid black, down to the
 * clearest glass, the page behind it blurred. Kept as how see-through it is ([glass], 0 solid … 100 clearest), shown
 * the other way round. Saved when the slider is let go.
 */
@Composable
internal fun GlassRow(glass: Int, blurs: Boolean, onDone: (Int) -> Unit) = OpacityRow(
    "Opacity",
    if (blurs) "How solid the bar is. Lower, and the page shows through it, blurred like frosted glass"
    else "How solid the bar is. Lower, and the page shows through it (this phone doesn't blur it: Android 12 or newer does)",
    glass,
    tag = "floatingGlass",
    onDone = onDone,
)

/** The classic bar's Opacity: the floating bar's slider, for a bar the page shows through as it is, not blurred. */
@Composable
internal fun ClassicGlassRow(glass: Int, onDone: (Int) -> Unit) = OpacityRow(
    "Opacity",
    "How solid the bar is. Lower, and the page shows through it",
    glass,
    tag = "classicGlass",
    onDone = onDone,
)

/** An opacity slider over a value kept as how see-through it is ([glass], 0 … 100): 100 % is solid. */
@Composable
internal fun OpacityRow(title: String, hint: String, glass: Int, tag: String, onDone: (Int) -> Unit) = PercentRow(
    title, hint, opacityOf(glass), tag = tag,
    label = { if (it == 100) "Solid" else "$it %" },
    onDone = { onDone(opacityOf(it)) },
)

/** Opacity from how see-through a thing is, and back: the same sum both ways. */
internal fun opacityOf(percent: Int): Int = 100 - percent.coerceIn(0, 100)

/** A slider from 0 to 100 % in steps of ten, its value [label]led beside it; saved when let go. */
@Composable
internal fun PercentRow(title: String, hint: String, percent: Int, tag: String, label: (Int) -> String, onDone: (Int) -> Unit) {
    SliderRow(title, percent, 0..100, tag, step = GLASS_STEP, hint = hint, label = label, onDone = onDone)
}

/** The glass slider's step, in percent. */
private const val GLASS_STEP = 10

/** How many shortcuts Home shows, 2 to 8, two to a row (issue #934). */
@Composable
internal fun ShortcutCountRow(count: Int, onDone: (Int) -> Unit) {
    SliderRow("Shortcuts", count, QUICK_MIN..QUICK_COUNT, "homeShortcuts", hint = "What you played last, newest first, at the top of Home.", onDone = onDone)
}

internal fun HomeMenuItem.icon(): ImageVector = when (this) {
    HomeMenuItem.DICE -> Icons.Rounded.Casino
    HomeMenuItem.PLAY_ON -> Icons.Rounded.Cast
    HomeMenuItem.SOURCES -> Icons.Rounded.Sync
    HomeMenuItem.ARRANGE -> Icons.Rounded.Reorder
}

/**
 * A short list to put in order and show or hide, as Home's Arrange does (issue #372): hold a row, or grab its 6-dot
 * handle, and move it; the others make room. Hidden rows stay, dimmed, below the shown ones. [onChange] gets the
 * whole order and the shown set when a row is let go or its eye is tapped.
 */
@Composable
internal fun <T> ArrangeList(
    order: List<T>,
    shown: Set<T>,
    label: (T) -> String,
    icon: (T) -> ImageVector,
    key: (T) -> String,
    canHide: (T) -> Boolean,
    canShowMore: Boolean,
    onChange: (order: List<T>, shown: Set<T>) -> Unit,
    /** Whether rows have the eye at all: Home's menu only puts its options in order (issue #872). */
    eyes: Boolean = true,
    /** The rows' distance from the page's edges: the page margin on a page of its own, none inside a padded section. */
    edge: androidx.compose.ui.unit.Dp = Space.Page,
) {
    val buzz = rememberBuzz()
    val pitchPx = with(LocalDensity.current) { ARRANGE_PITCH.toPx() }
    val saved by rememberUpdatedState(order)
    val on by rememberUpdatedState(shown)
    val change by rememberUpdatedState(onChange)
    // One state for the list's whole life (issue #701). Each row's drag handler is set up once and keeps reading this
    // state; a state made again for each saved order left later drags moving an old copy, so rows stopped making room.
    var items by remember { mutableStateOf(order) }
    var dragging by remember { mutableStateOf<T?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    // The saved order (after a drop, an eye or Reset) shows once no row is held.
    LaunchedEffect(order, dragging) { if (dragging == null && items != order) items = order }

    fun start(item: T) {
        dragging = item
        offset = 0f
        buzz.hold()
    }

    fun dragBy(dy: Float) {
        val item = dragging ?: return
        offset += dy
        val from = items.indexOf(item)
        val to = dragTarget(from, offset, pitchPx, items.size)
        if (to != from) {
            items = items.moved(from, to)
            offset -= (to - from) * pitchPx
            buzz.tick()
        }
    }

    fun end() {
        if (dragging == null) return
        dragging = null
        offset = 0f
        if (items != saved) change(items, on)
    }

    Column(Modifier.fillMaxWidth().testTag("arrangeList")) {
        items.forEach { item ->
          // Each row keeps its identity as it moves, so its drag isn't cancelled when it passes another row and
          // the row underneath takes its place (beta report 9b2142f0: rows got stuck half-way).
          androidx.compose.runtime.key(key(item)) {
            val lifted = item == dragging
            val isShown = item in shown
            val toggleable = if (isShown) canHide(item) else canShowMore
            // A row pushed aside by the one being moved glides to its new place instead of jumping.
            val index = items.indexOf(item)
            var lastIndex by remember { mutableIntStateOf(index) }
            val glide = remember { Animatable(0f) }
            LaunchedEffect(index) {
                val moved = lastIndex - index
                lastIndex = index
                if (moved != 0 && !lifted) {
                    glide.snapTo(moved * pitchPx)
                    glide.animateTo(0f, Motion.drag())
                }
            }
            Surface(
                color = if (lifted) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(Corner.Card),
                modifier = Modifier
                    .zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer { translationY = if (lifted) offset else glide.value }
                    .padding(horizontal = edge, vertical = Space.Tight)
                    .then(if (lifted) Modifier.shadow(6.dp, RoundedCornerShape(Corner.Card)) else Modifier)
                    .fillMaxWidth()
                    .pointerInput(item) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { start(item) },
                            onDrag = { c, amount -> c.consume(); dragBy(amount.y) },
                            onDragEnd = { end() },
                            onDragCancel = { end() },
                        )
                    }
                    .testTag("arrangeRow"),
            ) {
                Row(Modifier.height(ARRANGE_ROW).padding(start = Space.Page), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon(item), null, tint = if (isShown) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    Text(
                        label(item),
                        style = TextStyles.Body,
                        color = if (isShown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(start = Space.Page).alpha(if (isShown) 1f else 0.6f),
                    )
                    if (eyes) IconButton(
                        enabled = toggleable,
                        onClick = { change(items, if (isShown) on - item else on + item) },
                    ) {
                        Icon(
                            if (isShown) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = if (isShown) "Hide ${label(item)}" else "Show ${label(item)}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (toggleable) 1f else 0.3f),
                        )
                    }
                    // The handle moves straight away, without the hold.
                    Icon(
                        Icons.Rounded.DragIndicator,
                        contentDescription = "Move ${label(item)}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .pointerInput(item) {
                                detectDragGestures(
                                    onDragStart = { start(item) },
                                    onDrag = { c, amount -> c.consume(); dragBy(amount.y) },
                                    onDragEnd = { end() },
                                    onDragCancel = { end() },
                                )
                            }
                            .padding(Space.Page)
                            .size(IconSize.Normal),
                    )
                }
            }
          }
        }
    }
}

/** An arrange row's height, and the distance from one row to the next (the row plus its gaps above and below). */
private val ARRANGE_ROW = 52.dp
private val ARRANGE_PITCH = ARRANGE_ROW + Space.Tight * 2

/** Where an item dragged [offset] px from slot [from] lands: the slot it's over by more than half, in range. */
internal fun dragTarget(from: Int, offset: Float, slotPx: Float, count: Int): Int {
    if (from < 0 || slotPx <= 0f || count <= 0) return from
    return (from + (offset / slotPx).roundToInt()).coerceIn(0, count - 1)
}

internal fun MiniButton.icon(): ImageVector = when (this) {
    MiniButton.PLAY -> Icons.Rounded.PlayArrow
    MiniButton.CAST -> Icons.Rounded.Cast
    MiniButton.NEXT -> Icons.Rounded.SkipNext
    MiniButton.LYRICS -> Icons.Rounded.ChatBubble
    MiniButton.ADD -> Icons.Rounded.AddCircleOutline
    MiniButton.LIKE -> Icons.Rounded.FavoriteBorder
}
