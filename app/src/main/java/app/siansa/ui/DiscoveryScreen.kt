package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.data.BeatsUse
import app.siansa.mix.ConcertRules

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
                SwitchRow("Discover", if (settings.beatsReady) "On Search, beside the search box. Siansa Beats finds it each night" else "On Search, beside the search box. Needs Siansa Beats", settings.discoverOn, tag = "discoverOn") { graph.settings.save(settings.copy(discoverOn = it)) }
                if (settings.discoverOn) {
                    SwitchRow("Artists like yours", "Artists you don't have, like the ones you play most this month", settings.discoverArtists, tag = "discoverArtists") {
                        graph.settings.save(settings.copy(discoverArtists = it))
                    }
                    SwitchRow("New releases", "New music from the artists you play", settings.discoverReleases, tag = "discoverReleases") {
                        graph.settings.save(settings.copy(discoverReleases = it))
                    }
                    SwitchRow("Missing albums", "The albums you don't have by the artists you play", settings.discoverMissing, tag = "discoverMissing") {
                        graph.settings.save(settings.copy(discoverMissing = it))
                    }
                    SwitchRow("Previews", "30 seconds of a song from Deezer, played in the app", settings.discoverPreviews, tag = "discoverPreviews") {
                        graph.settings.save(settings.copy(discoverPreviews = it))
                    }
                    SwitchRow("Concerts", if (settings.beatsReady) "Concerts near your town by the artists you play. From Siansa Beats once its town and key are set (Listening › Settings › Concerts), else Ticketmaster with a key of your own"
                        else "Concerts near your town by the artists you play. Asks Ticketmaster once a day, with a free key of your own", settings.discoverConcerts, tag = "discoverConcerts") {
                        graph.settings.save(settings.copy(discoverConcerts = it))
                    }
                    if (settings.discoverConcerts) ConcertSettings(graph, settings)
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

/**
 * What Concerts needs (issue #1607): the town to look around, typed, so no position is read from the phone; the
 * listener's own free Ticketmaster key; and how far to look.
 */
@Composable
private fun ConcertSettings(graph: AppGraph, settings: AppSettings) {
    // Typed here and saved as it's typed: the boxes keep their own text, so the cursor stays where it is.
    var town by remember { mutableStateOf(settings.concertTown) }
    var key by remember { mutableStateOf(settings.concertKey) }
    Field("Town", town, placeholder = "Dublin", keyboard = KeyboardType.Text) {
        town = it
        graph.settings.save(graph.settings.current.copy(concertTown = it))
    }
    Box(Modifier.testTag("concertKey")) {
        SecretField("Ticketmaster key", key) {
            key = it
            graph.settings.save(graph.settings.current.copy(concertKey = it))
        }
    }
    Hint("The key is free: make an account at developer.ticketmaster.com and copy its Consumer Key. It stays on this phone.")
    PickOne("Within", ConcertRules.km(settings.concertKm), ConcertRules.DISTANCES, tag = "concertKm", label = { "$it km" }) {
        graph.settings.save(graph.settings.current.copy(concertKm = it))
    }
}
