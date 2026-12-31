package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavController
import app.siansa.data.Song
import app.siansa.log.AppLog
import app.siansa.mix.FingerprintProfile
import app.siansa.offline.keep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The sonic fingerprint on Portal › Your Sound: its numbers as a card that opens its page ([FingerprintScreen]). The last
 * one kept on the phone shows straight away, and today's once it's made. Nothing without a sound service ([ready]) or
 * with nothing known yet; its page says why.
 */
@Composable
internal fun FingerprintPart(nav: NavController, ready: Boolean) {
    val graph = LocalGraph.current
    val only = rememberOnlyShelf()
    val shown by produceState<FingerprintProfile?>(null, ready) {
        if (!ready) { value = null; return@produceState }
        try {
            value = withContext(Dispatchers.IO) { graph.fingerprint.saved() }
            value = withContext(Dispatchers.IO) { graph.fingerprint.today() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Portal", "No sonic fingerprint of today: ${e.message}")
        }
    }
    val profile = shown ?: return
    // Its songs come after it: one that isn't in the phone's copy of the library is asked of the server.
    // Kept with what they were looked up for, so another fingerprint's never play under this one.
    val asked = profile.songIds to only
    val found by produceState<Pair<Any, List<Song>>?>(null, asked) {
        value = asked to withContext(Dispatchers.IO) { only.keep(graph.generator.resolveSongs(profile.songIds)) }
    }
    val songs = found?.takeIf { it.first == asked }?.second.orEmpty()
    if (!fingerprintShows(profile, songs, onlyDownloaded = only != null)) return
    Column(Modifier.fillMaxWidth()) {
        PartTitle(FINGERPRINT_NAME, pin = null)
        FingerprintCard(profile, songs, open = { nav.navigate("fingerprint") }, play = if (songs.isEmpty()) null else ({ graph.player.play(songs.shuffled()) }))
    }
}

/** [p]'s numbers, moods and main genres on a card, in the colour its tile in Your Library has, with Play for its [songs]. */
@Composable
internal fun FingerprintCard(p: FingerprintProfile, songs: List<Song>, open: () -> Unit, play: (() -> Unit)?) {
    val item = HomeItem("sonic-fingerprint", FINGERPRINT_NAME, open = open, play = play, songs = songs).tapped(LocalTapPlays.current)
    val playback = rememberRowPlayback(listOf(item))
    Box(Modifier.fillMaxWidth().padding(horizontal = Space.Page)) {
        MixPane(item, FINGERPRINT_NAME, PaddingValues(Space.Page), Modifier.testTag("portalFingerprint"), own = Brand.VioletDeep) { paint ->
            Column(verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                FingerprintStats(p, fingerprintCardStats(p))
                // The card is as dark on a light page, where the accent is too dark to read on it.
                FingerprintMoods(p, bar = Brand.Amber)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
                    Text(fingerprintLine(p), style = TextStyles.Detail, color = paint.faint, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (play != null) {
                        val playing = playback.playing(item)
                        GlassPlay(playing, if (playing) "Pause your fingerprint" else "Play your fingerprint", Modifier.testTag("portalFingerprintPlay")) { playback.press(item, play) }
                    }
                }
            }
        }
    }
}

/** Whether the card has something to say: the songs' sound is known, and a song of it is there while only downloaded music shows. */
internal fun fingerprintShows(p: FingerprintProfile, songs: List<Song>, onlyDownloaded: Boolean): Boolean =
    p.known && (!onlyDownloaded || songs.isNotEmpty())

/** The line under the numbers: the main genres, or what the songs are when none is known. */
internal fun fingerprintLine(p: FingerprintProfile): String =
    p.genres.take(GENRES_SAID).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "The songs nearest what you play most" }

private const val GENRES_SAID = 3
