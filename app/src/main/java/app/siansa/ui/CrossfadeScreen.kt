package app.siansa.ui

import kotlinx.coroutines.delay
import app.siansa.playback.SongRegistry
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import app.siansa.log.AppLog
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.AppSettings
import app.siansa.data.ReplayGainMode
import app.siansa.playback.CrossfadeMode
import app.siansa.playback.Levelling
import app.siansa.playback.LoudnessSource
import app.siansa.playback.measurer
import app.siansa.playback.measurers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The gap between the pieces of this screen. */
internal val CROSSFADE_GAP = Space.Medium

/**
 * Settings › Sound (the owner, 13 Nov; Playback › Crossfade and levelling before, issues #60, #214): the equaliser's
 * page, where song loudness and fade shapes come from, levelling (Off, Track, Album: ReplayGain tags or the Siansa
 * plugin's measurement, never both) with what levels the song playing now, and crossfades.
 */
@Composable
fun CrossfadeScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var test by remember { mutableStateOf<String?>(null) }
    val eq by graph.equaliser.state.collectAsStateWithLifecycle()
    Screen(title = "Playback", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(CROSSFADE_GAP),
        ) {
            // What the server sends, then how the phone plays it, together (the owner, 22 Nov).
            Heading("Sound quality")
            StreamingQualitySection(settings, graph)
            SwitchRow("Untouched playback", untouchedHint(settings), settings.untouchedPlayback, tag = "untouchedPlayback") { graph.settings.setUntouchedPlayback(it) }
            HorizontalDivider()
            PageLink("Equaliser", equaliserSummary(settings, eq.enabled, eq.preset.label), "soundEqualiser") { nav.navigate("settings/equaliser") }
            HorizontalDivider()
            Heading("Where loudness and fades come from")
            LoudnessSourceRow(settings.loudnessSource, beats = settings.beatsReady) {
                test = null
                graph.settings.setLoudness(source = it)
            }
            Hint(if (settings.loudnessSource == LoudnessSource.PLUGIN && settings.beatsReady) "Measured by Siansa Beats." else settings.loudnessSource.detail + ".")
            if (settings.loudnessSource == LoudnessSource.PLUGIN) {
                if (!settings.audioMuseReady && !settings.beatsReady) {
                    Hint("Set up Siansa Beats or AudioMuse-AI in Settings › Services first. Until then, song tags are used.")
                } else {
                    Row(Modifier.tvFocusGroup(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        OutlinedButton(modifier = Modifier.focusRing(), onClick = {
                            test = "Testing…"
                            scope.launch {
                                val result = graph.profiles.check()
                                test = (if (result.ok) "✓ " else "✗ ") + result.message
                            }
                        }) { Text("Test") }
                        test?.let {
                            Text(
                                it,
                                modifier = Modifier.weight(1f).testTag("plugin-test"),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (it.startsWith("✗")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Hint("Songs ${settings.measurer} hasn't measured yet use their tags.")
                }
            }
            LevellingNow(settings)
            HorizontalDivider()
            // Dolby songs go to the receiver unchanged, so levelling can't reach them (issue #930).
            if (app.siansa.BuildConfig.TV_APP && settings.audioPassthrough != app.siansa.playback.PassthroughMode.OFF) {
                val louder = settings.dolbyLouderDb
                FoldSection("Dolby songs on your receiver", if (louder == 0) "As they are" else "+$louder dB", tag = "dolby-louder") {
                    DolbyLouderRow(louder, graph.settings::setDolbyLouder)
                    Hint(
                        "Dolby Atmos and Dolby Digital Plus songs often play quieter than other music. Raise them until they match: the receiver plays them louder, the sound isn't changed. Not for Dolby TrueHD, DTS or plain Dolby Digital.",
                    )
                }
                HorizontalDivider()
            }
            // The sections below fold (issue #776): their heading and what's set show; tap to open.
            val levellingSummary = if (settings.replayGain == ReplayGainMode.OFF) "Off" else "${settings.replayGain.label} · −${-settings.loudnessTarget} LUFS"
            FoldSection("Levelling", levellingSummary) {
                ReplayGainRow(settings.replayGain) { graph.settings.save(graph.settings.current.copy(replayGain = it)) }
                Hint("Evens out loudness. Track: every song at the same level. Album: an album's loud and quiet songs keep their difference. Off: songs play as they are.")
                // The target applies to ReplayGain tags too (issue #667), so it's there whenever levelling is on.
                if (settings.replayGain != ReplayGainMode.OFF) {
                    LoudnessTargetRow(settings.loudnessTarget) { graph.settings.setLoudness(target = it) }
                    Hint("How loud songs are brought to, by ${settings.measurers} measurement or by ReplayGain tags. −18 is ReplayGain's own level and leaves room for loud songs. −14 is louder, as many streaming services play, but quiet songs can't be raised to it.")
                }
                Hint(levellingHint(settings))
            }
            HorizontalDivider()
            FoldSection("Fades", fadesSummary(settings)) {
                FadesBody(settings) { fadeIn, fadeOut -> graph.settings.save(graph.settings.current.copy(fadeInMs = fadeIn, fadeOutMs = fadeOut)) }
            }
            HorizontalDivider()
            FoldSection("Crossfade & DJ blends", crossfadeFoldSummary(settings)) {
                // Untouched, a song goes straight to the phone's output and isn't blended, but a DJ mix pauses it and
                // blends with these settings, so they can still be set (the owner, 5 Dec).
                untouchedBlendsHint(settings)?.let { Hint(it) }
                CrossfadeModeRow(settings.crossfade) { graph.settings.setCrossfade(mode = it) }
                Hint(crossfadeHint(settings))
                // Smart decides every change; only Fixed has a length and bars to set (the owner, 9 Nov).
                if (settings.crossfade == CrossfadeMode.FIXED) {
                    CrossfadeLengthRow(settings.crossfadeSeconds, smart = false) {
                        graph.settings.setCrossfade(seconds = it)
                    }
                    if (settings.loudnessSource == LoudnessSource.PLUGIN) {
                        FixedBlendBars(settings.blendBars, graph.settings::setBlendBars)
                    }
                }
                // DJ blends on Siansa Beats' beat grids: here with the fades (the owner, 17 Nov), not on Beats' page.
                BeatsUseSwitch(graph, app.siansa.data.BeatsUse.DJ)
                // The AI's pick for close blends (issue #1522): Smart only, with Siansa Beats' AI.
                if (settings.crossfade == CrossfadeMode.SMART) {
                    val aiThere by app.siansa.net.BeatsSound.blendPicks.collectAsStateWithLifecycle()
                    AiBlendPicksRow(settings.aiBlendPicks, aiThere, graph.settings::setAiBlendPicks)
                }
                if (settings.crossfade != CrossfadeMode.OFF) {
                    Hint(
                        // The TV app plays on the TV itself and has no sleep timer (issue #860).
                        if (app.siansa.BuildConfig.TV_APP) "Not used with Repeat one, or for Dolby and DTS songs sent to your receiver."
                        else "Only on this phone: on a TV or speaker, songs play back to back. Not used with Repeat one, or while the sleep timer lets a song finish.",
                    )
                }
            }
            // The book player's skips (the owner, 17 Nov: "move these into playback"; the Audiobooks & podcasts page
            // before). The TV has no books (issue #860).
            if (!app.siansa.BuildConfig.TV_APP) {
                HorizontalDivider()
                FoldSection("Book skips", "Back ${settings.bookSkipBackSec} s · forward ${settings.bookSkipForwardSec} s") {
                    Hint("How far the book player's skip buttons jump.")
                    Text("Back", style = MaterialTheme.typography.bodyMedium)
                    SkipChips(settings.bookSkipBackSec, "bookSkipBack") { graph.settings.save(graph.settings.current.copy(bookSkipBackSec = it)) }
                    Text("Forward", style = MaterialTheme.typography.bodyMedium)
                    SkipChips(settings.bookSkipForwardSec, "bookSkipForward") { graph.settings.save(graph.settings.current.copy(bookSkipForwardSec = it)) }
                }
            }
            HorizontalDivider()
            MixingDocsLink()
        }
    }
}

/**
 * Let AI pick close blends (issue #1522): on only with Siansa Beats' AI there ([available]); without it, says what it
 * needs and can't be switched on.
 */
@Composable
internal fun AiBlendPicksRow(on: Boolean, available: Boolean, onChange: (Boolean) -> Unit) {
    SwitchRow(
        "Let AI pick close blends",
        if (available) AI_BLEND_PICKS_HINT else AI_BLEND_PICKS_NEEDS,
        on && available,
        tag = "aiBlendPicks",
    ) { if (available) onChange(it) }
}

internal const val AI_BLEND_PICKS_HINT = "When two ways to blend fit about as well, the AI set up on Siansa Beats picks the one that sounds most natural. Only numbers about where the songs meet are sent, never their names. Without an answer in time, Smart picks as usual."
internal const val AI_BLEND_PICKS_NEEDS = "Needs an AI service set up on Siansa Beats, on its Setup page."

/** What the Fades section says folded: each fade's length, or that it's off. */
internal fun fadesSummary(s: AppSettings): String = when {
    s.fadeInMs == 0 && s.fadeOutMs == 0 -> "Off"
    else -> "In ${fadeLabel(s.fadeInMs)} · out ${fadeLabel(s.fadeOutMs)}"
}

/** A fade's length as its chip says it: "Off", or its milliseconds. */
internal fun fadeLabel(ms: Int): String = if (ms == 0) "off" else "$ms ms"

/**
 * The Fades section's inside (issue #1368): a length for the fade in and one for the fade out, and what they're for.
 * [save] gets both lengths.
 */
@Composable
internal fun FadesBody(settings: AppSettings, save: (Int, Int) -> Unit) {
    // Both names as wide as the wider one at this text size, so the two sliders start and end together.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    val density = androidx.compose.ui.platform.LocalDensity.current
    val nameWidth = with(density) { listOf("Fade in", "Fade out").maxOf { measurer.measure(it, style).size.width }.toDp() }
    FadeSlider("Fade in", settings.fadeInMs, "fadeIn", nameWidth) { save(it, settings.fadeOutMs) }
    Hint("When you press play, and after you seek or skip.")
    FadeSlider("Fade out", settings.fadeOutMs, "fadeOut", nameWidth) { save(settings.fadeInMs, it) }
    Hint("When you pause or stop, and before you seek or skip.")
    Hint("Only for what you start and stop yourself. Songs that follow on by themselves play as before: gapless albums, crossfades and DJ blends aren't touched.")
    // Untouched (issue #1370): the output's volume moves, the song's sound doesn't, and a skip waits for the fade out.
    if (settings.untouchedPlayback) {
        Hint("With Untouched playback the song itself stays as it is: only the volume moves for that moment. A skip or a seek waits for the fade out first.")
    }
}

/**
 * A fade's length on a slider (the owner, 25 Nov: "a sliding bar instead of the buttons"): Off at the left, up to
 * 600 ms in steps of 25, its length beside it. Saved when the finger lets go.
 */
@Composable
internal fun FadeSlider(name: String, ms: Int, tag: String, nameWidth: androidx.compose.ui.unit.Dp, onDone: (Int) -> Unit) {
    var value by remember(ms) { mutableFloatStateOf(ms.toFloat()) }
    val range = AppSettings.FADE_MS
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("${tag}Row")) {
        // On one line whatever the text size: the slider gives way, not the name.
        Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false,
            modifier = Modifier.width(nameWidth + Space.Small).padding(end = Space.Small).testTag("${tag}Label"))
        Slider(
            value = value,
            onValueChange = { value = app.siansa.data.fadeChoice(it.roundToInt()).toFloat() },
            onValueChangeFinished = { onDone(value.roundToInt()) },
            // Snapped to 25 ms steps as it moves (fadeChoice), without 24 tick marks along the bar.
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier = Modifier.weight(1f).testTag(tag).semantics { stateDescription = fadeLabel(value.roundToInt()) },
        )
        Text(
            fadeLabel(value.roundToInt()).replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, maxLines = 1, softWrap = false,
            modifier = Modifier.widthIn(min = 64.dp).padding(start = Space.Small).testTag("${tag}Value"),
        )
    }
}

private fun levellingHint(s: AppSettings): String = when {
    s.replayGain == ReplayGainMode.OFF -> "Levelling is off: songs play at their own loudness."
    // The owner, 26 Nov: it decides.
    s.replayGain == ReplayGainMode.SMART ->
        "Smart decides: an album playing in order keeps one level, so a DJ mix or live album never jumps between tracks; one album shuffled gets the album's level; songs from different albums each get their own."
    s.loudnessSource == LoudnessSource.PLUGIN && s.replayGain == ReplayGainMode.ALBUM ->
        "Each song is levelled one way only: songs with album tags keep them, the rest by ${s.measurers} measurement."
    s.loudnessSource == LoudnessSource.PLUGIN ->
        "Each song is levelled one way only: by ${s.measurers} measurement, or by its ReplayGain tags until it's measured."
    else -> "Uses the songs' ReplayGain tags (${s.replayGain.label.lowercase()})."
}

/**
 * What the length means with Smart on: a ceiling, not the length of every fade (the owner, 0.52.0-dev: "do we still
 * need the fade length?"). Null when the mode's own hint already says it.
 */
internal fun crossfadeLengthHint(s: AppSettings): String? =
    if (s.crossfade != CrossfadeMode.SMART || s.loudnessSource != LoudnessSource.PLUGIN) null
    else "The longest a fade can be. Most are shorter: the songs decide. The full length is used for songs not measured yet" +
        " and for a quiet intro without a beat in DJ blends."

/** The section's summary: Smart has nothing to set; Fixed says its length and bars. */
/** What Untouched playback does, and what it switches off. */
/** Under the switch: what it does, or that it's set aside while a DJ mix plays (issue #1345). */
internal fun untouchedHint(s: AppSettings): String = if (s.untouchedPlayback && s.untouchedPaused) DjNeedsBlends.PAUSED else UNTOUCHED_HINT

internal const val UNTOUCHED_HINT = "Plays each song at its own sample rate and bit depth, straight to your phone's sound output. " +
    "Crossfades and the equaliser are off while it's on. A DJ mix asks to pause it for the mix, and then blends as set under " +
    "Crossfade & DJ blends. Switching it pauses the song for a moment."

/**
 * At the top of Crossfade & DJ blends while Untouched playback is on: when its settings are used (the owner, 5 Dec: they
 * couldn't be changed, though a DJ mix pauses Untouched playback and blends with them). Null when it's off.
 */
internal fun untouchedBlendsHint(s: AppSettings): String? = when {
    !s.untouchedPlayback -> null
    s.untouchedPaused -> "Untouched playback is paused for the DJ mix that's playing, so these settings are in use now."
    s.crossfade == CrossfadeMode.OFF -> "Untouched playback is on, so songs play back to back. With crossfade Off, DJ mixes aren't blended either: " +
        "pick Smart or Fixed to blend them. Starting a DJ mix asks to pause Untouched playback for the mix."
    else -> "Untouched playback is on, so songs play back to back. These settings are used in DJ mixes: starting one asks to pause " +
        "Untouched playback for the mix, and it comes back on when you play something else."
}

/** The Equaliser's line on the Playback page: it can't work on sound that goes out untouched. */
internal fun equaliserSummary(s: AppSettings, on: Boolean, preset: String): String = when {
    s.untouchedPlayback -> "Off while Untouched playback is on"
    on -> "On · $preset"
    else -> "Off"
}

internal fun crossfadeFoldSummary(s: AppSettings): String = when (s.crossfade) {
    CrossfadeMode.OFF -> "Off"
    CrossfadeMode.SMART -> "Smart"
    CrossfadeMode.FIXED -> "Fixed · ${s.crossfadeSeconds} s" + if (s.loudnessSource == LoudnessSource.PLUGIN) " · ${s.blendBars} bars" else ""
} + if (s.untouchedNow && s.crossfade != CrossfadeMode.OFF) " · DJ mixes only, while Untouched playback is on" else ""

internal fun crossfadeHint(s: AppSettings): String = when (s.crossfade) {
    CrossfadeMode.OFF -> "Songs play back to back, with no gap."
    CrossfadeMode.FIXED -> "Each song fades into the next over the length below. An album playing in order stays gapless." +
        if (s.loudnessSource == LoudnessSource.PLUGIN) " In DJ radio and DJ mixes, songs that keep a beat blend beat on beat over the bars below, the bass swapped halfway." else ""
    CrossfadeMode.SMART -> "The phone decides every change. An album playing in order stays gapless. " + if (s.loudnessSource == LoudnessSource.PLUGIN) {
        "Other fades start where a song goes quiet and last as long as the two songs need. In DJ radio and DJ mixes, " +
            "songs that keep a beat blend beat on beat, phrase on phrase, with the next song a touch faster or slower to match."
    } else {
        "With ${s.measurer.replaceFirstChar { it.uppercase() }}, fades follow how each song ends and starts, and DJ radio blends beat on beat."
    }
}

/** Fixed's blend length in DJ playback (the owner, 9 Nov). */
@Composable
internal fun FixedBlendBars(bars: Int, onBars: (Int) -> Unit) {
    Text("Blend length in DJ radio and DJ mixes", style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        AppSettings.BLEND_BAR_CHOICES.forEach { n ->
            FilterChip(selected = bars == n, onClick = { onBars(n) }, label = { Text("$n bars") })
        }
    }
    Hint("8 bars is about 15 seconds at 128 BPM. A blend never takes more than a third of a song.")
}

/** The choice of where loudness and fades come from. */
@Composable
internal fun LoudnessSourceRow(selected: LoudnessSource, beats: Boolean = false, onPick: (LoudnessSource) -> Unit) {
    Row(Modifier.tvFocusGroup().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        LoudnessSource.entries.forEach { source ->
            FilterChip(selected = selected == source, onClick = { onPick(source) }, label = { Text(if (source == LoudnessSource.PLUGIN && beats) "Siansa Beats" else source.label) })
        }
    }
}

@Composable
private fun LoudnessTargetRow(selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        Levelling.TARGETS.sorted().forEach { target ->
            FilterChip(selected = selected == target, onClick = { onPick(target) }, label = { Text("−${-target} LUFS") })
        }
    }
}

/** How much louder Dolby songs play on the receiver (issue #930). */
@Composable
private fun DolbyLouderRow(selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        app.siansa.playback.DolbyLevel.CHOICES.forEach { db ->
            FilterChip(selected = selected == db, onClick = { onPick(db) }, label = { Text(if (db == 0) "Off" else "+$db dB") })
        }
    }
}

/** Off, Fixed or Smart. */
@Composable
internal fun CrossfadeModeRow(selected: CrossfadeMode, onPick: (CrossfadeMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        CrossfadeMode.entries.forEach { mode ->
            FilterChip(selected = selected == mode, onClick = { onPick(mode) }, label = { Text(mode.label) })
        }
    }
}

@Composable
private fun CrossfadeLengthRow(seconds: Int, smart: Boolean, onDone: (Int) -> Unit) {
    var value by remember(seconds) { mutableFloatStateOf(seconds.toFloat()) }
    val range = AppSettings.CROSSFADE_SECONDS
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (smart) "Up to" else "Length", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(56.dp))
        Slider(
            value = value,
            onValueChange = { value = it.roundToInt().toFloat() },
            onValueChangeFinished = { onDone(value.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
            modifier = Modifier.weight(1f).testTag("crossfade-length"),
        )
        Text("${value.roundToInt()} s", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
    }
}

/** Off, Track or Album: whether and how songs are levelled (moved here from the equaliser, issue #214). */
@Composable
internal fun ReplayGainRow(selected: ReplayGainMode, onPick: (ReplayGainMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        listOf(ReplayGainMode.OFF, ReplayGainMode.SMART, ReplayGainMode.TRACK, ReplayGainMode.ALBUM).forEach { mode ->
            FilterChip(selected = selected == mode, onClick = { onPick(mode) }, label = { Text(mode.label) })
        }
    }
}

/**
 * What levels the song playing now (issue #214): the Siansa plugin's measurement, its ReplayGain tags, or
 * nothing, and by how much. Looks again every few seconds, since the plugin's measurement can arrive after
 * the song starts.
 */
@Composable
internal fun LevellingNow(settings: AppSettings) {
    val graph = LocalGraph.current
    val player by graph.player.state.collectAsStateWithLifecycle()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(LEVELLING_REFRESH_MS)
            tick++
        }
    }
    val song = player.current?.let { SongRegistry.get(it.id) ?: it }
    // What the player set, when it's this song's: Smart looks at the songs around it, which only the player knows.
    val decision = remember(song, settings, tick) { Levelling.latest?.takeIf { it.first == song?.id }?.second ?: Levelling.decide(song, settings, song?.let { graph.profiles.cached(it.id) }) }
    val (icon, text) = levellingNowText(song?.title, decision, settings.measurer)
    Row(
        Modifier.fillMaxWidth().testTag("levelling-now"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        Icon(
            icon,
            null,
            tint = if (decision.source == Levelling.Source.PLUGIN) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The line [LevellingNow] shows, and its icon: a tick when the Siansa plugin levels the song. */
internal fun levellingNowText(title: String?, d: Levelling.Decision, by: String = "the Siansa plugin"): Pair<androidx.compose.ui.graphics.vector.ImageVector, String> {
    if (title == null) return Icons.Rounded.MusicOff to "Nothing playing right now."
    val db = "%+.1f dB".format(d.gainDb)
    return when (d.source) {
        Levelling.Source.PLUGIN -> Icons.Rounded.CheckCircle to "Now playing \"$title\": levelled by $by, $db."
        Levelling.Source.REPLAYGAIN -> Icons.Rounded.Info to "Now playing \"$title\": levelled by its ReplayGain tags, $db, not by $by (${d.why})."
        Levelling.Source.NONE -> Icons.Rounded.Info to "Now playing \"$title\": not levelled (${d.why})."
    }
}

private const val LEVELLING_REFRESH_MS = 3_000L

/** How mixing works, in the docs (issue #916): crossfades, smart crossfade and beat-matched blends, opened in the browser. */
@Composable
internal fun MixingDocsLink() {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { runCatching { uri.openUri(AboutLinks.MIXING) }.onFailure { AppLog.w("Settings", "Couldn't open the mixing docs: ${it.message}") } }
            .padding(vertical = Space.Tight)
            .testTag("mixingDocs"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        Column(Modifier.weight(1f)) {
            Heading("How mixing works")
            Hint("Crossfades, smart crossfade and DJ blends, in the docs")
        }
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Opens in the browser", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
