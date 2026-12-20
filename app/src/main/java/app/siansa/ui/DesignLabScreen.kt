package app.siansa.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import app.siansa.data.cover

/**
 * Settings › Design lab: every setting of how Siansa looks, in one place, by where it shows. The whole app first
 * (colours, glass and text), then now playing, then one row for each page with a look of its own. Each row opens its
 * page; nothing is set on this one but Start again.
 */
@Composable
fun DesignLabScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val look = settings.glassLook
    Screen(title = "Design lab", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Whole app", tag = "lab-app") {
                PageLink("Colours", "Light or dark, the colour scheme, the accent, boxes, text, icons and the status bar", "labColours") { nav.navigate("settings/themes") }
                PageLink("Glass and text", "Blur, strength, corners, edge, pills, page tops and the font", "labGlass") { nav.navigate("settings/design-lab/glass") }
            }
            SettingsGroup("Now playing", tag = "lab-playing") {
                PageLink("Now playing", "The background, and the Play button's style and size", "labNowPlaying") { nav.navigate("settings/design-lab/now-playing") }
            }
            SettingsGroup("Pages", tag = "lab-pages") {
                PageLink("Home", "Each row's look, pictures and colours, in Arrange Home", "labHome") { nav.navigate("settings/home/arrange") }
                PageLink("Artist", "The picture's colour down the page", "labArtist") { nav.navigate("settings/design-lab/artist") }
                PageLink("Navigation", "The bottom bar, its tabs and the mini player", "labNavigation") { nav.navigate("settings/bottom-bar") }
            }
            if (look != GlassLook.Default) {
                SettingsGroup("Advanced", tag = "lab-reset") {
                    ActionRow("Back to Siansa's look", "Reset", "labReset", hint = "Puts the glass, the font and the Play button back. Colours are kept.") {
                        AppLog.i("Style", "Design lab: reset")
                        graph.settings.setGlassLook(GlassLook.Default)
                    }
                }
            }
        }
    }
}

/** Design lab › Glass and text: a card in the glass look and the sliders that shape it, and the font. */
@Composable
fun LabGlassScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val playing by graph.player.state.collectAsStateWithLifecycle()
    val look = settings.glassLook
    var picture by rememberSaveable { mutableStateOf(LabPicture.SONG) }
    fun save(next: GlassLook) {
        AppLog.i("Style", "Design lab: ${next.format()}")
        graph.settings.setGlassLook(next)
    }
    Screen(title = "Glass and text", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            // With nothing playing there's no song to see the glass against: the bright picture stands in. A song
            // without a cover is still shown as itself, on a plain pane.
            val song = playing.current
            val shown = if (picture == LabPicture.SONG && song == null) LabPicture.BRIGHT else picture
            CompositionLocalProvider(LocalGlassLook provides look) {
                GlassType { LabCard(shown, song?.cover, song?.title, song?.artist) }
            }
            SettingsGroup("Picture", tag = "lab-picture") {
                PickOne(
                    "Behind the card", picture, LabPicture.entries, "labPicture", { it.label },
                    hint = "What the glass is tried on. This song is what's playing; White and Dark are the hardest covers for words to read on." +
                        if (canBlur) "" else " This phone's Android can't blur, so a card shows its colour only.",
                    optionTag = { it.name },
                ) { picture = it }
            }
            SettingsGroup("Glass", tag = "lab-glass") {
                SliderRow("Blur", look.blur, 0..100, "labBlur", step = LAB_STEP, hint = "How soft the picture behind a card is.", label = ::percent) { save(look.copy(blur = it)) }
                SliderRow("Glass strength", look.strength, 0..100, "labStrength", step = LAB_STEP, hint = "How much of the picture shows through.", label = ::percent) { save(look.copy(strength = it)) }
                SliderRow("Corners", look.corner, 0..100, "labCorner", step = LAB_STEP, hint = "From nearly square to round. Covers follow it too.", label = ::percent) { save(look.copy(corner = it)) }
                SliderRow("Edge", look.edge, 0..100, "labEdge", step = LAB_STEP, hint = "The thin line around a card.", label = { if (it == 0) "None" else percent(it) }) { save(look.copy(edge = it)) }
            }
            SettingsGroup("Pills and chips", tag = "lab-pills") {
                PickOne(
                    "Style", look.pills, app.siansa.data.PillStyle.entries, "labPills", { it.label },
                    hint = "The ones that aren't chosen: Your Library's filters, an artist's release types, Home's notices. Glass is see-through with a thin edge; Solid is the theme's box colour.",
                    optionTag = { it.name },
                ) { save(look.copy(pills = it)) }
            }
            SettingsGroup("Page tops", tag = "lab-page-tops") {
                PickOne(
                    "Colour", look.pageTop, app.siansa.data.PageTop.entries, "labPageTop", { it.label },
                    hint = "A soft colour at the top of Your Library, Search and Settings: from the cover of what's playing, always the theme's, or none.",
                    optionTag = { it.name },
                ) { save(look.copy(pageTop = it)) }
            }
            SettingsGroup("Text", tag = "lab-text") {
                PickOne(
                    "Font", look.font, app.siansa.data.GlassFont.entries, "labFont", { it.label },
                    hint = "The letters of every page in the glass look. Original is the phone's own font. Letters a font doesn't have (Greek in Rubik and Nunito; Greek and Cyrillic in Poppins) show in the phone's own.",
                    optionTag = { it.name },
                ) { save(look.copy(font = it)) }
            }
        }
    }
}

/** Design lab › Pages › Artist: whether the picture's colour runs on down the page. */
@Composable
fun LabArtistScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val look = settings.glassLook
    Screen(title = "Artist", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Picture", tag = "lab-artist-picture") {
                SwitchRow(
                    "Colour down the page",
                    "The picture's colour runs on under the buttons and the first rows, then into the page, and goes as the picture scrolls away.",
                    look.artistCarry, tag = "labArtistCarry",
                ) { on ->
                    AppLog.i("Style", "Design lab: artist's colour down the page ${if (on) "on" else "off"}")
                    graph.settings.setGlassLook(look.copy(artistCarry = on))
                }
            }
        }
    }
}

/** Design lab › Now playing: its background, and the Play button's style and size. What now playing shows is under Settings › Player. */
@Composable
fun LabNowPlayingScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val look = settings.glassLook
    fun save(next: GlassLook) {
        AppLog.i("Style", "Design lab: ${next.format()}")
        graph.settings.setGlassLook(next)
    }
    Screen(title = "Now playing", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Background", tag = "lab-background") {
                PickOne(
                    "Style", look.playingBackground, app.siansa.data.PlayingBackground.entries, "labBackground", { it.label },
                    hint = "Behind now playing. Blur is the cover, enlarged and soft; Gradient is two of its colours; Animated glow is its colours as lights that drift; Reflection is the cover over its mirror image." +
                        if (canBlur) "" else " This phone's Android can't blur, so Blur shows the cover dimmed.",
                    optionTag = { it.name },
                ) { save(look.copy(playingBackground = it)) }
                SliderRow("Intensity", look.playingAmount, 0..100, "labBackgroundAmount", step = LAB_STEP, hint = "How much of it there is. 50 is how now playing always looked.", label = ::percent) { save(look.copy(playingAmount = it)) }
            }
            SettingsGroup("Play button", tag = "lab-play") {
                PickOne("Style", look.playStyle, app.siansa.data.PlayStyle.entries, "labPlayStyle", { it.label }, hint = "On now playing, album and artist pages, and cards.", optionTag = { it.name }) { save(look.copy(playStyle = it)) }
                SliderRow("Size", look.play, 0..100, "labPlaySize", step = LAB_STEP, hint = "On cards. It's as easy to press at any size.", label = ::percent) { save(look.copy(play = it)) }
            }
            SettingsGroup("Related") {
                RelatedLink("What now playing shows", "Player", "relatedPlayerShows", nav, "settings/now-playing")
            }
        }
    }
}

private const val LAB_STEP = 5
private fun percent(value: Int): String = "$value %"

/** What stands in for a song when nothing is playing. */
private const val LAB_TITLE = "A song's name, however long it turns out to be"
private const val LAB_ARTIST = "Its artist"

/** What the lab's card is drawn over: the playing song's cover, or one of three pictures drawn here. */
private enum class LabPicture(val label: String) { SONG("This song"), BRIGHT("Bright"), WHITE("White"), DARK("Dark") }

/**
 * A stand-in cover with hard edges (a sky, a ground and a sun), so the blur has something to soften: in full colour,
 * nearly white, or nearly black.
 */
@Composable
private fun LabSample(picture: LabPicture, modifier: Modifier = Modifier) {
    val (sky, ground, sun) = when (picture) {
        LabPicture.WHITE -> Triple(Color.White, Color(0xFFECECEC), Color(0xFFFFF6D8))
        LabPicture.DARK -> Triple(Color(0xFF0B0A10), Color(0xFF17131F), Color(0xFF2A2440))
        else -> Triple(Color(0xFF1F8F8A), Color(0xFFD0562E), Color(0xFFF7B955))
    }
    Canvas(modifier) {
        drawRect(sky)
        drawRect(ground, topLeft = Offset(0f, size.height * LAB_HORIZON), size = Size(size.width, size.height * (1f - LAB_HORIZON)))
        drawCircle(sun, radius = size.minDimension * LAB_SUN, center = Offset(size.width * LAB_SUN_X, size.height * LAB_SUN_Y))
    }
}

private const val LAB_HORIZON = 0.62f
private const val LAB_SUN = 0.26f
private const val LAB_SUN_X = 0.68f
private const val LAB_SUN_Y = 0.34f

/** The lab's card: a cover, a kicker, a name and a line, with the second button and Play under them. */
@Composable
private fun LabCard(picture: LabPicture, coverId: String?, title: String?, artist: String?) {
    val sample = picture != LabPicture.SONG
    GlassPane(
        Modifier.fillMaxWidth().testTag("labCard"),
        behind = { if (sample) LabSample(picture, Modifier.matchParentSize()) else Cover(coverId, LAB_BEHIND_PX, Modifier.matchParentSize(), androidx.compose.ui.graphics.RectangleShape) },
    ) {
        Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Page), verticalAlignment = Alignment.Bottom) {
                if (sample) LabSample(picture, Modifier.size(LAB_COVER).clip(glassPieceShape)) else Cover(coverId, 300, Modifier.size(LAB_COVER), glassPieceShape)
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
    }
}

/** The song's cover behind the card is asked for small: it's only seen blurred. */
private const val LAB_BEHIND_PX = 64

private val LAB_COVER = IconSize.TapArea * 2
