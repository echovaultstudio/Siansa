package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.BeatsUse

/**
 * Settings › Discovery (the owner, 17 Nov; they were only switches on Siansa Beats' card before): how genres are told,
 * where similar music and the search by words come from, and Flow's moods. Each is Siansa Beats' when it's set up; the
 * Siansa Beats page lists them and links here.
 */
@Composable
fun DiscoveryScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    Screen(title = "Discovery", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.Page).testTag("discovery"),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            // The Discover page (issue #1600; the owner, 8 Dec: "a toggleable feature on / off… also individually").
            SettingsGroup("Discover page", tag = "discover-page") {
                SwitchRow("Discover", "Its own page, from Your Library and Search", settings.discoverOn, tag = "discoverOn") { graph.settings.save(settings.copy(discoverOn = it)) }
                if (settings.discoverOn) {
                    SwitchRow("Artists like yours", "Artists you don't have, like the ones you play. Asks your server and Deezer once a day", settings.discoverArtists, tag = "discoverArtists") {
                        graph.settings.save(settings.copy(discoverArtists = it))
                    }
                    SwitchRow("New releases", "New music from the artists you play. Asks Deezer once a day", settings.discoverReleases, tag = "discoverReleases") {
                        graph.settings.save(settings.copy(discoverReleases = it))
                    }
                    SwitchRow("Missing albums", "The albums you don't have by an artist you play. Asks Deezer when you pick one", settings.discoverMissing, tag = "discoverMissing") {
                        graph.settings.save(settings.copy(discoverMissing = it))
                    }
                    SwitchRow("Previews", "30 seconds of a song from Deezer, played in the app", settings.discoverPreviews, tag = "discoverPreviews") {
                        graph.settings.save(settings.copy(discoverPreviews = it))
                    }
                }
            }
            if (!settings.beatsReady) {
                SettingsGroup("Siansa Beats", tag = "discovery-needs") {
                Hint(
                    if (settings.audioMuseReady) "Similar music and the search by words come from AudioMuse-AI. With Siansa Beats set up (Settings › Services), genres by sound and Flow's moods come too."
                    else "With Siansa Beats set up (Settings › Services): genres heard in the music, similar music and the search by words, and Flow's moods. Without it, genres come from your songs' tags.",
                )
                PageLink("Services", "Set up Siansa Beats", "discoveryServices") { nav.navigate("settings/services") }
                }
            } else {
                SettingsGroup("Genres") { BeatsUseSwitch(graph, BeatsUse.GENRES) }
                SettingsGroup("Finding music", tag = "similar-music-search-by-words") { BeatsUseSwitch(graph, BeatsUse.SOUND) }
                SettingsGroup("Flow", tag = "moods-in-flow") { BeatsUseSwitch(graph, BeatsUse.MOODS) }
            }
        }
    }
}
