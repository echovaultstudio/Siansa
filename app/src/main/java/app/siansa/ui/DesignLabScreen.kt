package app.siansa.ui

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.log.AppLog
import app.siansa.data.GlassLook
import app.siansa.data.cover

/**
 * Settings › Theme › Design lab (docs/glass/rules.md): a card in the glass look and the sliders that shape it. Each
 * slider moves only within what [GlassLook] allows, so the card always stays readable. What's set is kept with the
 * login's settings.
 */
@Composable
fun DesignLabScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val playing by graph.player.state.collectAsStateWithLifecycle()
    val look = settings.glassLook
    fun save(next: GlassLook) {
        AppLog.i("Style", "Design lab: ${next.format()}")
        graph.settings.setGlassLook(next)
    }
    Screen(title = "Design lab", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            CompositionLocalProvider(LocalGlassLook provides look) {
                GlassType { LabCard(playing.current?.cover, playing.current?.title, playing.current?.artist) }
            }
            SettingsGroup("Glass", tag = "lab-glass") {
                Hint("The card above shows the song that's playing, when there is one.")
                SliderRow("Blur", look.blur, 0..100, "labBlur", step = LAB_STEP, hint = "How soft the picture behind a card is.", label = ::percent) { save(look.copy(blur = it)) }
                SliderRow("Glass strength", look.strength, 0..100, "labStrength", step = LAB_STEP, hint = "How much of the picture shows through.", label = ::percent) { save(look.copy(strength = it)) }
                SliderRow("Corners", look.corner, 0..100, "labCorner", step = LAB_STEP, hint = "From nearly square to round.", label = ::percent) { save(look.copy(corner = it)) }
                SliderRow("Edge", look.edge, 0..100, "labEdge", step = LAB_STEP, hint = "The thin line around a card.", label = { if (it == 0) "None" else percent(it) }) { save(look.copy(edge = it)) }
            }
            SettingsGroup("Play button", tag = "lab-play") {
                SliderRow("Size", look.play, 0..100, "labPlay", step = LAB_STEP, hint = "On cards. It's as easy to press at any size.", label = ::percent) { save(look.copy(play = it)) }
            }
            if (look != GlassLook.Default) {
                SettingsGroup("Start again", tag = "lab-reset") {
                    ActionRow("Back to Siansa's look", "Reset", "labReset", hint = "Puts every slider on this page back.") { save(GlassLook.Default) }
                }
            }
        }
    }
}

private const val LAB_STEP = 5
private fun percent(value: Int): String = "$value %"

/** What stands in for a song when nothing is playing. */
private const val LAB_TITLE = "A song's name, however long it turns out to be"
private const val LAB_ARTIST = "Its artist"

/** The lab's card: a cover, a kicker, a name and a line, with the second button and Play under them. */
@Composable
private fun LabCard(coverId: String?, title: String?, artist: String?) {
    GlassCoverPane(coverId, Modifier.fillMaxWidth().testTag("labCard")) {
        Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Page), verticalAlignment = Alignment.Bottom) {
                Cover(coverId, 300, Modifier.size(LAB_COVER), glassPieceShape)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                    Text("NOW PLAYING", style = TextStyles.Small.medium, fontWeight = FontWeight.SemiBold, color = glassSecondLine, maxLines = 1)
                    Text(title ?: LAB_TITLE, style = TextStyles.Title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(artist ?: LAB_ARTIST, style = TextStyles.Detail, color = glassSecondLine, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassButton("Shuffle", Icons.Rounded.Shuffle, Modifier.testTag("labShuffle")) {}
                GlassPlay(playing = false, description = "Play", modifier = Modifier.testTag("labPlay")) {}
            }
        }
    }
}

private val LAB_COVER = IconSize.TapArea * 2
