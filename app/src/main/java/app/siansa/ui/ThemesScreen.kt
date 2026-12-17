package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.HorizontalDivider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.log.AppLog

/** The gap between the rows of colour swatches, and around them. */
internal val SWATCH_GAP = Space.Page

/**
 * Settings → Themes (issue #148): light, dark or following the phone; pure black; and where the colours
 * come from (Siansa, the wallpaper on Android 12+, or a preset). A preview at the top shows the choice at
 * once. Album, artist and now playing pages keep their colours from the cover.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemesScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val choice = themeChoiceOf(settings)
    val dark = isDark(choice)

    var picking by rememberSaveable { mutableStateOf(false) }

    fun save(mode: ThemeMode = choice.mode, colours: ThemeColours = choice.colours, pureBlack: Boolean = choice.pureBlack, seed: Int = choice.seed) {
        val yours = if (colours == ThemeColours.YOURS) " ${ThemeTones.toHex(seed)}" else ""
        AppLog.i("Themes", "Theme: ${colours.label}$yours, ${mode.label}${if (pureBlack) ", pure black" else ""}")
        graph.settings.setTheme(mode.name, colours.name, pureBlack, seed)
    }

    if (picking) {
        YourColourSheet(
            start = choice.seed,
            onDismiss = { picking = false },
            onUse = { seed ->
                picking = false
                save(colours = ThemeColours.YOURS, seed = seed)
            },
        )
    }

    Screen(title = "Theme", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            ThemePreview(Modifier)

            SettingsGroup("Light or dark") {
                PickOne(
                    "Mode", choice.mode, ThemeMode.entries, "themeMode", { it.label },
                    hint = "Auto follows your phone, including its dark-mode schedule.", optionTag = { it.name },
                ) { save(mode = it) }
            }

            // One scheme, in parts (the owner, 6 Dec: "a standardised and global theming scheme"): the colour scheme
            // sets them all; then the background, the boxes, the accent and the text can each be changed, and every
            // page follows.
            SettingsGroup("Colour scheme", tag = "colours") {
                Hint("Sets every part below at once. Then change any part you like. Album, artist and now playing pages keep their colours from the cover.")
                SwatchGrid(
                    ThemeColours.available,
                    selected = choice.colours,
                    dark = dark,
                    // "Your colour" opens the picker; the colour is used once it's confirmed there.
                    onPick = { if (it == ThemeColours.YOURS) picking = true else save(colours = it) },
                )
                if (partsChanged(settings)) {
                    ActionRow("Back to the scheme's own", "Reset", "themePartsReset", hint = "The boxes, the text and what's set now, as the scheme has them.") {
                        AppLog.i("Themes", "Theme parts: reset")
                        graph.settings.setThemeParts("MATCH", app.siansa.data.DEFAULT_BOX_LIGHT, false, "NORMAL", "FROST")
                    }
                }
            }

            SettingsGroup("Background") {
                // Grey by default instead of the theme's tint (issue #761).
                SwatchName("Colour", "The page behind everything. Match theme tints it with the scheme's colour.")
                SurfaceSwatches(choice.surfaces, themeOwn = themeScheme(choice.colours, dark, choice.pureBlack, choice.seed, SurfaceColour.THEME), dark = dark, onPick = { pick ->
                    AppLog.i("Themes", "Background: ${pick.label}")
                    graph.settings.setSurfaceColour(pick.name)
                })
                SwitchRow(
                    "Pure black", "Black background when dark. Saves battery on OLED screens. Boxes get dark too: make them stand out under Boxes.", choice.pureBlack,
                    modifier = Modifier.alpha(if (dark) 1f else 0.6f), tag = "pureBlack",
                ) { save(pureBlack = it) }
            }

            SettingsGroup("Boxes") {
                PickOne(
                    "Colour", choice.boxes, BoxColour.entries, "boxColour", { it.label },
                    hint = "Cards, sheets, menus and the bars.", optionTag = { it.name },
                ) {
                    AppLog.i("Themes", "Boxes: ${it.label}")
                    graph.settings.setThemeParts(boxColour = it.name)
                }
                SliderRow(
                    "Brightness", choice.boxLight, app.siansa.data.BOX_LIGHT, "boxLight",
                    hint = "How far the boxes stand out from the background.", label = ::boxLightLabel,
                ) {
                    AppLog.i("Themes", "Boxes' brightness: $it")
                    graph.settings.setThemeParts(boxLight = it)
                }
                SwitchRow("Outline", "A thin line around the boxes on the settings pages.", choice.outline, tag = "boxOutline") {
                    AppLog.i("Themes", "Boxes' outline: ${if (it) "on" else "off"}")
                    graph.settings.setThemeParts(boxOutline = it)
                }
            }

            SettingsGroup("Accent") {
                // One accent colour for everything that stands out (issues #313, #404).
                SwatchName("Colour", "Buttons, switches, headings, the playing song, and anything that's on. It gets darker or lighter where it needs to stand out.")
                SelectionSwatches(choice.selection, onPick = { pick ->
                    AppLog.i("Themes", "Accent colour: ${pick.label}")
                    graph.settings.setSelectionColour(pick.name)
                })
                SwitchRow(
                    "Dynamic colours",
                    "Now playing and the album, artist and playlist pages take a soft colour from the cover, or from the artist's picture, always easy to see. On an artist's page, only Play.",
                    settings.dynamicColours, tag = "dynamicColours",
                ) { on ->
                    AppLog.i("Style", "Dynamic colours ${if (on) "on" else "off"}")
                    graph.settings.setDynamicColours(on)
                }
            }

            SettingsGroup("Text") {
                PickOne("Strength", choice.text, TextStrength.entries, "textStrength", { it.label }, hint = "How bright names and hints are.", optionTag = { it.name }) {
                    AppLog.i("Themes", "Text: ${it.label}")
                    graph.settings.setThemeParts(textStrength = it.name)
                }
                PickOne("What's set now", choice.values, ValueColour.entries, "valueColour", { it.label }, hint = "The colour of values at the right of a setting.", optionTag = { it.name }) {
                    AppLog.i("Themes", "What's set now: ${it.label}")
                    graph.settings.setThemeParts(valueColour = it.name)
                }
            }

            // One colour for the icons that aren't on and don't mark something (issue #1729).
            SettingsGroup("Icons") {
                PickOne("Colour", choice.icons, IconShade.entries, "iconShade", { it.label }, hint = "Search, back, the three dots and other plain icons. Hearts stay red, stars gold, and icons that are on take the accent.", optionTag = { it.name }) {
                    AppLog.i("Themes", "Icons: ${it.label}")
                    graph.settings.setThemeParts(iconShade = it.name)
                }
            }

            // How pages of songs (albums, playlists, genres, mixes) list them: everything, or only the names (issue #1771).
            if (!app.siansa.BuildConfig.TV_APP) SettingsGroup("Song lists", tag = "song-lists") {
                PickOne(
                    "Songs on a page", settings.cleanSongLists, listOf(false, true), "songListStyle", { if (it) "Clean" else "Full" },
                    hint = if (settings.cleanSongLists) "Albums, playlists, genres and mixes show only each song's name and ⋮. Hold a song for its options." else "Albums, playlists, genres and mixes show each song's number, length and ⋮. Hold a song for its options too.",
                    optionTag = { if (it) "clean" else "full" },
                ) {
                    AppLog.i("Themes", "Song lists: ${if (it) "clean" else "full"}")
                    graph.settings.setCleanSongLists(it)
                }
            }

            // What the app says about itself, in four kinds with a colour each (issue #1731). "Status colours", not
            // "Notices": those are Home's chips, whose icons are coloured under Settings › Home (issue #1733).
            SettingsGroup("Status colours", tag = "status-colours") {
                Hint("For what Siansa says about itself: a service's dot, a line that says something worked or went wrong. A notice on Home can wear one too: Settings › Home.")
                NoticeTone.entries.forEach { tone ->
                    NoticeColourRow(tone, choice.notices.of(tone)) { pick ->
                        AppLog.i("Themes", "Notice colour, ${tone.label}: ${pick.label}")
                        graph.settings.setNoticeColours(choice.notices.with(tone, pick).format())
                    }
                }
                if (choice.notices != NoticeColours()) {
                    ActionRow("Back to their own colours", "Reset", "noticeColoursReset", hint = "Blue, green, orange and red.") {
                        AppLog.i("Themes", "Notice colours: reset")
                        graph.settings.setNoticeColours("")
                    }
                }
            }
            // The TV has no status bar and never plays animated covers, to save what it has (issue #860; the owner, 14 Nov).
            if (!app.siansa.BuildConfig.TV_APP) {
                SettingsGroup("Screen", tag = "status-bar") {
                    TopBarChoice(settings.topBar) {
                        AppLog.i("Style", "Status bar: ${it.name.lowercase()}")
                        graph.settings.setTopBar(it)
                    }
                }
                SettingsGroup("Covers", tag = "animated-covers") {
                    SwitchRow(
                        "Animated covers",
                        "An animated cover (cover.gif or cover.webp in the album's folder) moves on the album page and in now playing; lists show its first frame. It's downloaded once in full and kept on the phone.",  // server-name: ok (an example of a server that can't)
                        settings.animatedCovers, tag = "animatedCovers",
                    ) { on -> graph.settings.setAnimatedCovers(on) }
                }
            }
        }
    }
}

/** "Barely", "30 %", "Bright": how far the boxes stand out, in words at the slider's ends. */
internal fun boxLightLabel(light: Int): String = when {
    light <= app.siansa.data.BOX_LIGHT.first -> "Barely"
    light >= app.siansa.data.BOX_LIGHT.last -> "Bright"
    else -> "${light * 10} %"
}

/** Whether a part of the theme was changed from what its colour scheme gives. */
internal fun partsChanged(s: app.siansa.data.AppSettings): Boolean =
    s.boxColour != "MATCH" || s.boxLight != app.siansa.data.DEFAULT_BOX_LIGHT || s.boxOutline || s.textStrength != "NORMAL" || s.valueColour != "FROST"

/** A swatch row's name and what it colours, over the swatches. */
@Composable
private fun SwatchName(name: String, hint: String) {
    Column {
        SettingName(name)
        Hint(hint)
    }
}

/** The colour choices, four to a row, each a circle of its main, second and third colours. */
@Composable
internal fun SwatchGrid(
    options: List<ThemeColours>,
    selected: ThemeColours,
    dark: Boolean,
    onPick: (ThemeColours) -> Unit,
    modifier: Modifier = Modifier,
    gap: Dp = SWATCH_GAP,
) {
    Column(modifier.testTag("swatches"), verticalArrangement = Arrangement.spacedBy(gap)) {
        options.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { option ->
                    Swatch(option, option == selected, dark, Modifier.weight(1f)) { onPick(option) }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Swatch(option: ThemeColours, selected: Boolean, dark: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = themeScheme(option, dark)
    val main = if (option == ThemeColours.SIANSA) Brand.Amber else scheme.primary
    Column(
        modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(58.dp)
                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape).padding(5.dp) else Modifier)  // spacing: exact (the ring around the chosen theme)
                .clip(CircleShape),
        ) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().background(main))
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Box(Modifier.weight(1f).fillMaxSize().background(scheme.secondary))
                    Box(Modifier.weight(1f).fillMaxSize().background(scheme.tertiary))
                }
            }
            if (selected) Icon(Icons.Rounded.Check, null, Modifier.align(Alignment.Center), tint = Color.White)
            else if (option == ThemeColours.YOURS) Icon(Icons.Rounded.Add, "Pick your colour", Modifier.align(Alignment.Center), tint = Color.White)
        }
        Text(
            option.label,
            style = TextStyles.Small.medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Space.Small),
        )
        if (option == ThemeColours.YOURS && selected) {
            Text("Tap to change", style = TextStyles.Small.medium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (option == ThemeColours.WALLPAPER) {
            Text("From your wallpaper", style = TextStyles.Small.medium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** A small Home in the current theme: the greeting, a chip, two tiles and the mini player. */
@Composable
private fun ThemePreview(modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(Corner.Card),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(Corner.Card)),
    ) {
        Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Good evening", style = TextStyles.Title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.FilterList, null, tint = Accent)
            }
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text("Only downloaded", style = TextStyles.Small.medium, color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = Space.Medium, vertical = Space.Small))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                PreviewTile("Liked songs", Modifier.weight(1f), Brush.linearGradient(listOf(LikedGradient.first, LikedGradient.second)), heart = true)
                PreviewTile("Today's mix", Modifier.weight(1f), Brush.linearGradient(listOf(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.secondary)))
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Card)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(Space.Small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(Corner.Piece)).background(Brush.linearGradient(listOf(Color(0xFF6B4FA8), Color(0xFF2B6AA8)))))
                Column(Modifier.weight(1f).padding(start = Space.Medium)) {
                    Text("Midnight City", style = TextStyles.Detail.medium)
                    Text("M83", style = TextStyles.Small.medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.size(38.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Pause, null, tint = OnAccent)
                }
            }
        }
    }
}

@Composable
private fun PreviewTile(name: String, modifier: Modifier, art: Brush, heart: Boolean = false) {
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(Corner.Piece)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(art), contentAlignment = Alignment.Center) {
            if (heart) Icon(Icons.Rounded.Favorite, null, Modifier.size(IconSize.Small), tint = Color.White)
        }
        Text(name, style = TextStyles.Detail.medium, modifier = Modifier.padding(horizontal = Space.Small))
    }
}

/** The swatch grid for the spacing check: two rows (Siansa to Rose, Sunset and Mono). */
@Composable
internal fun SwatchGridForTest() {
    SwatchGrid(
        listOf(ThemeColours.SIANSA, ThemeColours.OCEAN, ThemeColours.FOREST, ThemeColours.ROSE, ThemeColours.SUNSET, ThemeColours.MONO),
        selected = ThemeColours.SIANSA,
        dark = false,
        onPick = {},
    )
}

/** The accent colours, as circles four to a row (issues #313, #404); "Match theme" shows the theme's own. */
@Composable
internal fun SelectionSwatches(selected: SelectionColour, onPick: (SelectionColour) -> Unit, modifier: Modifier = Modifier) {
    val themeColour = ThemeAccent
    Column(modifier.testTag("selectionSwatches"), verticalArrangement = Arrangement.spacedBy(SWATCH_GAP)) {
        SelectionColour.entries.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { option ->
                    val colour = option.argb?.let { Color(it) } ?: themeColour
                    Column(
                        Modifier.weight(1f).selectable(option == selected, role = Role.RadioButton) { onPick(option) }.testTag("selection-${option.name}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .then(if (option == selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape).padding(4.dp) else Modifier) // spacing: exact (the ring around the chosen colour)
                                .clip(CircleShape)
                                .background(colour),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (option == selected) Icon(Icons.Rounded.Check, null, tint = onSelectionColourOf(colour))
                        }
                        Text(
                            option.label,
                            style = TextStyles.Small.medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = Space.Small),
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * The colours for pages and cards (issue #761), as circles four to a row: each shows its card colour on its page
 * colour, in light or [dark] as the app is now. "Match theme" shows the theme's own ([themeOwn]).
 */
@Composable
internal fun SurfaceSwatches(selected: SurfaceColour, themeOwn: ColorScheme, dark: Boolean, onPick: (SurfaceColour) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().testTag("surfaceSwatches")) {
        SurfaceColour.entries.forEach { option ->
            val scheme = if (option == SurfaceColour.THEME) themeOwn else themeOwn.withSurfaces(option, dark)
            Column(
                Modifier.weight(1f).selectable(option == selected, role = Role.RadioButton) { onPick(option) }.testTag("surface-${option.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .then(if (option == selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape).padding(4.dp) else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)) // spacing: exact (the ring around the chosen colour)
                        .clip(CircleShape)
                        .background(scheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    // The card colour as a smaller circle on the page colour.
                    Box(Modifier.size(24.dp).clip(CircleShape).background(scheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        if (option == selected) Icon(Icons.Rounded.Check, null, tint = scheme.onSurface, modifier = Modifier.size(IconSize.Small))
                    }
                }
                Text(
                    option.label,
                    style = TextStyles.Small.medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = Space.Small),
                )
            }
        }
    }
}
