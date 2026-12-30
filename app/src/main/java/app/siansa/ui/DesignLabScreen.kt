package app.siansa.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.log.AppLog
import app.siansa.data.GlassLook
import app.siansa.data.came
import app.siansa.data.cover

/**
 * Settings › Design lab: every setting of how Siansa looks, in one place, by what it changes. The whole app first
 * (colours, text and icons, shapes and surfaces, the Play button), then what belongs to one kind of page. A row with
 * much to set opens a page of its own; one with a single choice is set right here.
 */
@Composable
fun DesignLabScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    LabPage("Design Lab", nav) { look, save ->
        SettingsGroup("Whole app", tag = "lab-app") {
            PageLink("Colours", "Light or dark, the colour scheme, the background, boxes and the accent", "labColours") { nav.navigate("settings/themes") }
            PageLink("Text and icons", "The font, how strong text is, icons and status colours", "labText") { nav.navigate("settings/design-lab/text") }
            PageLink("Shapes and surfaces", "Glass or solid, corners and the edge", "labShapes") { nav.navigate("settings/design-lab/shapes") }
            PageLink("Play button", "Its style on every page, and its size on cards", "labPlayButton") { nav.navigate("settings/design-lab/play") }
        }
        SettingsGroup("Pages", tag = "lab-pages") {
            PageLink("Now playing", "The background behind the player", "labNowPlaying") { nav.navigate("settings/design-lab/now-playing") }
            PageLink("Home", "Each row's look, pictures and colours, in Arrange Home", "labHome") { nav.navigate("settings/home/arrange") }
            SwitchRow(
                "Artist's colour down the page",
                "An artist's picture carries its colour on under the buttons and the first rows, then into the page, and it goes as the picture scrolls away.",
                look.artistCarry, tag = "labArtistCarry",
            ) { on ->
                AppLog.i("Style", "Design Lab: artist's colour down the page ${if (on) "on" else "off"}")
                save(look.copy(artistCarry = on))
            }
            PickOne(
                "Page tops", look.pageTop, app.siansa.data.PageTop.entries, "labPageTop", { it.label },
                hint = "A soft colour at the top of Home, Your Library, Search and Settings: from the cover of what's playing, always the theme's, or none.",
                optionTag = { it.name },
            ) { save(look.copy(pageTop = it)) }
            PickOne(
                "Album and playlist pages", look.pageBackground, app.siansa.data.PageBackground.entries, "labPageBackground", { it.label },
                hint = "Behind the cover and the first songs, on mix and radio pages too. Colour is the cover's main colour; Aura adds more of its colours as soft lights.",
                optionTag = { it.name },
            ) { save(look.copy(pageBackground = it)) }
            // The TV has no status bar.
            if (!app.siansa.BuildConfig.TV_APP) {
                TopBarChoice(settings.topBar) {
                    AppLog.i("Style", "Status bar: ${it.name.lowercase()}")
                    graph.settings.setTopBar(it)
                }
            }
        }
        if (look != settings.came.glassLook) {
            SettingsGroup("Advanced", tag = "lab-reset") {
                ActionRow("Back to Siansa's look", "Reset", "labReset", hint = "Puts the font, shapes and surfaces, the Play button, now playing's background, the artist's colour, Page tops and the album and playlist pages back. Colours, text strength, icons and the status bar are kept.") {
                    AppLog.i("Style", "Design Lab: reset")
                    save(settings.came.glassLook)
                }
            }
        }
    }
}

/** The lab's card, as the look given draws it now: what's playing on it, or a stand-in with nothing playing. */
@Composable
private fun LabPreview(look: GlassLook) {
    val playing by LocalGraph.current.player.state.collectAsStateWithLifecycle()
    val song = playing.current
    CompositionLocalProvider(LocalGlassLook provides look) {
        GlassType { LabCard(song?.cover, song?.title, song?.artist, sample = song == null) }
    }
}

/** Design lab › Text and icons: the font, how strong text is, the plain icons' colour and the status colours. */
@Composable
fun LabTextScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val choice = themeChoiceOf(settings)
    LabPage("Text and icons", nav) { look, save ->
        SettingsGroup("Text", tag = "lab-text") {
            PickOne(
                "Font", look.font, app.siansa.data.GlassFont.entries, "labFont", { it.label },
                hint = "The letters of every page. Original is the phone's own font. Letters a font doesn't have (Greek in Rubik and Nunito; Greek and Cyrillic in Poppins) show in the phone's own.",
                optionTag = { it.name },
            ) { save(look.copy(font = it)) }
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
        SettingsGroup("Icons", tag = "icons") {
            PickOne("Colour", choice.icons, IconShade.entries, "iconShade", { it.label }, hint = "Search, back, the three dots and other plain icons. Hearts stay red, stars gold, and icons that are on take the accent.", optionTag = { it.name }) {
                AppLog.i("Themes", "Icons: ${it.label}")
                graph.settings.setThemeParts(iconShade = it.name)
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
    }
}

/** Design lab › Shapes and surfaces: a card as Siansa draws them, glass or solid, and the sliders for its corners and edge. */
@Composable
fun LabShapesScreen(nav: NavController) {
    LabPage("Shapes and surfaces", nav) { look, save ->
        LabPreview(look)
        SettingsGroup("Surfaces", tag = "lab-surfaces") {
            PickOne(
                "Style", look.pills, app.siansa.data.PillStyle.entries, "labSurfaces", { it.label },
                hint = "Every box, tile, pill and chip, on every page. Glass is see-through with a thin edge; Solid is the theme's own box colours.",
                optionTag = { it.name },
            ) { save(look.copy(pills = it)) }
        }
        SettingsGroup("Shape", tag = "lab-glass") {
            SliderRow("Corners", look.corner, 0..100, "labCorner", step = LAB_STEP, hint = "From nearly square to round, for every card, cover and box.", label = ::percent) { save(look.copy(corner = it)) }
            SliderRow("Edge", look.edge, 0..100, "labEdge", step = LAB_STEP, hint = "The thin line around a card.", label = { if (it == 0) "None" else percent(it) }) { save(look.copy(edge = it)) }
        }
    }
}

/** Design lab › Play button: its style and its size on cards, tried on a card. */
@Composable
fun LabPlayScreen(nav: NavController) {
    LabPage("Play button", nav) { look, save ->
        LabPreview(look)
        SettingsGroup("Play button", tag = "lab-play") {
            PickOne("Style", look.playStyle, app.siansa.data.PlayStyle.entries, "labPlayStyle", { it.label }, hint = "On now playing, album and artist pages, and cards.", optionTag = { it.name }) { save(look.copy(playStyle = it)) }
            SliderRow("Size", look.play, 0..100, "labPlaySize", step = LAB_STEP, hint = "On cards. It's as easy to press at any size.", label = ::percent) { save(look.copy(play = it)) }
        }
    }
}

/** Design lab › Now playing: what's behind the player. What now playing shows is under Settings › Player. */
@Composable
fun LabNowPlayingScreen(nav: NavController) {
    LabPage("Now playing", nav) { look, save ->
        SettingsGroup("Background", tag = "lab-background") {
            PickOne(
                "Style", look.playingBackground, app.siansa.data.PlayingBackground.offered, "labBackground", { it.label },
                hint = "Behind now playing. Glow is the cover's colours as lights that drift; Aura is the same but calmer, with the main colour leading; Blur is the cover, enlarged and soft; Gradient is its colours at the top, running down into black." +
                    if (canBlur) "" else " This phone's Android can't blur, so Blur shows the cover dimmed.",
                optionTag = { it.name },
            ) { save(look.copy(playingBackground = it)) }
            SliderRow("Intensity", look.playingAmount, 0..100, "labBackgroundAmount", step = LAB_STEP, hint = "How bright and strong it is. At 100 it shines; words are easiest to read up to 50.", label = ::percent) { save(look.copy(playingAmount = it)) }
        }
        SettingsGroup("Related") {
            RelatedLink("What now playing shows", "Player", "relatedPlayerShows", nav, "settings/now-playing")
        }
    }
}

/** A page of the Design lab: its title bar, and its groups down a scrolling column. */
@Composable
private fun LabPage(
    title: String,
    nav: NavController,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.(look: GlassLook, save: (GlassLook) -> Unit) -> Unit,
) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val look = settings.glassLook
    val save: (GlassLook) -> Unit = { next ->
        AppLog.i("Style", "Design Lab: ${next.format()}")
        graph.settings.setGlassLook(next)
    }
    Screen(title = title, nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) { content(look, save) }
    }
}

private const val LAB_STEP = 5
private fun percent(value: Int): String = "$value %"

/** What stands in for a song when nothing is playing. */
private const val LAB_TITLE = "A song's name, however long it turns out to be"
private const val LAB_ARTIST = "Its artist"

/** A stand-in cover (a sky, a ground and a sun), for the lab's card while nothing is playing. */
@Composable
private fun LabSample(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(LAB_SKY)
        drawRect(LAB_GROUND, topLeft = Offset(0f, size.height * LAB_HORIZON), size = Size(size.width, size.height * (1f - LAB_HORIZON)))
        drawCircle(LAB_SUN_COLOUR, radius = size.minDimension * LAB_SUN, center = Offset(size.width * LAB_SUN_X, size.height * LAB_SUN_Y))
    }
}

private val LAB_SKY = Color(0xFF1F8F8A)
private val LAB_GROUND = Color(0xFFD0562E)
private val LAB_SUN_COLOUR = Color(0xFFF7B955)
private const val LAB_HORIZON = 0.62f
private const val LAB_SUN = 0.26f
private const val LAB_SUN_X = 0.68f
private const val LAB_SUN_Y = 0.34f

/**
 * The lab's card, in its cover's colour as every card is: a cover, a kicker, a name and a line, with the second button
 * and Play under them. A [sample] has the stand-in cover and words; a song without a cover is still shown as itself.
 */
@Composable
private fun LabCard(coverId: String?, title: String?, artist: String?, sample: Boolean) {
    val paint = cardPaint(LAB_SKY to LAB_SKY, coverId.takeUnless { sample })
    Box(Modifier.fillMaxWidth().clip(glassCardShape).cardFill(paint, glassCardShape).testTag("labCard")) { CompositionLocalProvider(LocalContentColor provides paint.text) {
        Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Page), verticalAlignment = Alignment.Bottom) {
                if (sample) LabSample(Modifier.size(LAB_COVER).clip(glassPieceShape)) else Cover(coverId, 300, Modifier.size(LAB_COVER), glassPieceShape)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                    Text(if (sample) "A SAMPLE" else "NOW PLAYING", style = TextStyles.Small.medium, fontWeight = FontWeight.SemiBold, color = glassSecondLine, maxLines = 1)
                    Text(title?.takeUnless { sample } ?: LAB_TITLE, style = TextStyles.Title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(artist?.takeUnless { sample } ?: LAB_ARTIST, style = TextStyles.Detail, color = glassSecondLine, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassButton("Shuffle", Icons.Rounded.Shuffle, Modifier.testTag("labShuffle")) {}
                GlassPlay(playing = false, description = "Play", modifier = Modifier.testTag("labPlay")) {}
            }
        }
    } }
}

private val LAB_COVER = IconSize.TapArea * 2
