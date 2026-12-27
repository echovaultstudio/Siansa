package app.siansa.ui

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.log.AppLog
import app.siansa.situation.SituationOptions
import kotlinx.coroutines.launch

/**
 * "Use the moment" (issue #247), a page of its own under Settings › Mixes (issue #2005): what of the moment mixes may
 * use, each on its own. The mixes made on this phone (Today's mix, a vibe's) take all of them; while Siansa Beats makes Home's mixes its
 * mixes of now take the weather, the movement and the light too (issue #1982), and are asked for again when one of
 * those changes.
 * Weather and movement ask for their Android permission when switched on; if it's refused they stay off. One that's on
 * without it (settings from a backup, a permission taken away) says so and has a way to allow it.
 */
@Composable
fun MomentScreen(nav: androidx.navigation.NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val beatsMakes by app.siansa.net.BeatsSound.mixes.collectAsStateWithLifecycle()
    val beats = beatsMakesHomeMixes(settings, beatsMakes)
    val beatsToday by app.siansa.net.BeatsSound.today.collectAsStateWithLifecycle()
    var note by remember { mutableStateOf<String?>(null) }
    val change = rememberSituationChange { note = it }
    val permissions = rememberMomentPermissions { note = it }
    // Siansa Beats' mixes of now go by the moment as it was when Home last asked: asked again once it's changed here.
    val shown = settings.situation
    val first = remember { shown }
    val byBeats by rememberUpdatedState(beats)
    DisposableEffect(Unit) {
        onDispose {
            val now = graph.settings.current.situation
            if (byBeats && momentForBeats(now) != momentForBeats(first)) {
                AppLog.i("Beats", "The moment's switches changed: asking for the mixes again")
                graph.scope.launch { runCatching { graph.beatsMixes.refresh(force = true) } }
            }
        }
    }
    Screen(title = USE_THE_MOMENT, nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            MomentParts(shown, beats, note, today = beats && beatsToday, missing = permissions.missing(shown), onAllow = permissions.allow, onChange = change)
        }
    }
}

/** What [MomentScreen] shows: what the moment is for, its switches, and who takes them when. */
@Composable
internal fun MomentParts(
    options: SituationOptions,
    beats: Boolean,
    note: String?,
    today: Boolean = false,
    missing: List<MomentPermission> = emptyList(),
    onAllow: (MomentPermission) -> Unit = {},
    onChange: (SituationOptions) -> Unit,
) {
    SettingsGroup("What mixes may use", tag = "moment") {
        Hint(
            "Mixes can suit what's going on around you. Each is read once when a mix is made, never in between, so it " +
                "costs next to no battery. The AI gets the weather and what you're doing, never where you are.",
        )
        // Above the switches: they fill a phone's screen, and what's under them isn't seen.
        for (part in missing) ActionRow(part.title, "Allow", "momentAllow-${part.name}", hint = part.hint) { onAllow(part) }
        // As far apart as a group's rows are (the group spaces what's straight in it; these are in a column of their own).
        SituationSwitches(options, beats, Space.Medium, onChange)
        note?.let { ErrorText(it, Modifier.testTag("momentNote")) }
    }
    MomentWho(beats, today)
}

/** The parts of the moment Android guards with a permission, and what's said while one is on without it. */
internal enum class MomentPermission(val title: String, val hint: String) {
    WEATHER("Location not allowed", "Weather is on, but Android hides your approximate location from Siansa. Mixes go without the weather."),
    MOVEMENT("Activity not allowed", "Movement is on, but Android hides your steps from Siansa. Mixes go without it."),
    ;

    /** Android's name for it; null where this Android asks for none ([sdk]). */
    fun android(sdk: Int = Build.VERSION.SDK_INT): String? = when (this) {
        WEATHER -> Manifest.permission.ACCESS_COARSE_LOCATION
        MOVEMENT -> if (sdk >= 29) Manifest.permission.ACTIVITY_RECOGNITION else null
    }

    private fun on(options: SituationOptions) = if (this == WEATHER) options.weather else options.movement

    companion object {
        /** The ones [options] have on that Android hasn't [granted]. */
        fun missing(options: SituationOptions, sdk: Int = Build.VERSION.SDK_INT, granted: (String) -> Boolean): List<MomentPermission> =
            entries.filter { part -> part.on(options) && part.android(sdk)?.let { !granted(it) } ?: false }
    }
}

/** What Android allows of the moment, and the way to ask for more. */
internal class MomentPermissions(private val granted: Set<String>, val allow: (MomentPermission) -> Unit) {
    fun missing(options: SituationOptions) = MomentPermission.missing(options) { it in granted }
}

/**
 * What Android allows of the moment now, read again on coming back to the page. Allowing asks Android; where it no longer
 * shows its question (refused twice before), the phone's own page for Siansa is opened, and [onNote] says what to tap.
 */
@Composable
private fun rememberMomentPermissions(onNote: (String?) -> Unit): MomentPermissions {
    val context = LocalContext.current
    val activity = remember(context) { generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull() }
    fun read() = MomentPermission.entries.mapNotNull { it.android() }
        .filter { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }.toSet()
    fun explains(permission: String) = activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    var granted by remember { mutableStateOf(read()) }
    var asked by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    // The permission the note sends to the phone's settings for: the note goes once it's allowed there.
    var noted by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(Unit) {
        granted = read()
        if (noted in granted) {
            noted = null
            onNote(null)
        }
        onPauseOrDispose { }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val (permission, explained) = asked ?: return@rememberLauncherForActivityResult
        asked = null
        granted = read()
        if (ok) return@rememberLauncherForActivityResult
        // Refused with no question shown: Android explains neither before nor after it.
        if (explained || explains(permission)) return@rememberLauncherForActivityResult
        noted = permission
        onNote("Android doesn't ask any more. On Siansa's page in the phone's settings, tap Permissions to allow it.")
        runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }.onFailure { AppLog.w("Situation", "The phone's page for Siansa didn't open: ${it.message}") }
    }
    return MomentPermissions(granted) { part ->
        onNote(null)
        part.android()?.let { permission ->
            asked = permission to explains(permission)
            ask.launch(permission)
        }
    }
}

/** Who takes the moment and when, in a group of its own under the switches. */
@Composable
internal fun MomentWho(beats: Boolean, today: Boolean = false) {
    SettingsGroup("Who uses it", tag = "momentWho") {
        Hint(momentWhoWords(beats, today))
    }
}

/** Who takes the moment, and when: the mixes made on this phone (Today's mix, a vibe's) either way; Siansa Beats' mixes of now while it makes Home's mixes, and Today's mix where it makes that ([today], issue #2025). */
internal fun momentWhoWords(beats: Boolean, today: Boolean = false): String = if (beats && today) {
    "Siansa Beats takes the weather, the movement and the light, never where you are. Its mixes of now are asked for again " +
        "as you leave this page when you change one of those three, and a pull down on Home asks at any time. Today's mix " +
        "takes them when it's made: ↻ on it makes a new one."
} else "Today's mix and your vibes' mixes, made on this phone, take all that's switched on when they're made." + if (beats) {
        " Siansa Beats' mixes of now take the weather, the movement and the light, never where you are: change one of " +
            "those three and they're asked for again as you leave this page, and a pull down on Home asks at any time."
    } else {
        " With Siansa Beats making Home's mixes, its mixes of now take the weather, the movement and the light too."
    }

/** The part of the moment Siansa Beats is told: a change to it is a reason to ask for its mixes again. */
internal fun momentForBeats(options: SituationOptions): List<Boolean> = listOf(options.weather, options.movement, options.light)

/**
 * The moment's switches, without permissions, so their layout can be checked on its own (SpacingHomeTest). [beats]: Siansa
 * Beats makes Home's mixes, so each says what it does with it too, or that it's for the phone's own mixes alone. [gap]
 * between them: a settings group's own gap between its rows, where they're in one.
 */
@Composable
internal fun SituationSwitches(options: SituationOptions, beats: Boolean = false, gap: androidx.compose.ui.unit.Dp = NO_GAP, onChange: (SituationOptions) -> Unit) {
    Column(Modifier.fillMaxWidth().testTag("situationSwitches"), verticalArrangement = Arrangement.spacedBy(gap)) {
        SituationRow("Weather", "Rain, sun, cold, sunset. Uses your approximate location, rounded to about 10 km, only to ask Open-Meteo." + beatsWords(beats, "Siansa Beats gets one word of it, like rain or clear."), options.weather) {
            onChange(options.copy(weather = it))
        }
        SituationRow("Movement", "Sitting, walking or running, from the step counter." + beatsWords(beats, "On a run, Siansa Beats' livelier mixes come first."), options.movement) {
            onChange(options.copy(movement = it))
        }
        SituationRow("Light", "A dark room or daylight, from the light sensor." + beatsWords(beats, "In a dark room, Siansa Beats' calmer mixes come first."), options.light) {
            onChange(options.copy(light = it))
        }
        SituationRow("Charging", "Whether the phone is charging, or its battery is low." + beatsWords(beats, TODAYS_ALONE), options.charging) {
            onChange(options.copy(charging = it))
        }
        SituationRow("Listening device", "Phone speaker, headphones or Bluetooth (a car suggests driving)." + beatsWords(beats, TODAYS_ALONE), options.device) {
            onChange(options.copy(device = it))
        }
    }
}

/** The switches one straight under the other, as the setup's step has them. */
private val NO_GAP = androidx.compose.ui.unit.Dp(0f)

/** A switch whose part of the moment Siansa Beats isn't told. */
private const val TODAYS_ALONE = "Only for mixes made on this phone."

/** [words] after a switch's own, while Siansa Beats makes Home's mixes. */
private fun beatsWords(beats: Boolean, words: String): String = if (beats) " $words" else ""

@Composable
private fun SituationRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SwitchRow(title, detail, checked, tag = "situation-$title", onChange = onChange)
}

/**
 * Keeps a change to the moment's switches, asking first for the Android permission that weather and movement need;
 * refused, the switch stays off and [onNote] says why (null: nothing to say). For the panel and the setup's step.
 */
@Composable
internal fun rememberSituationChange(onNote: (String?) -> Unit): (SituationOptions) -> Unit {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val options = graph.settings.state.collectAsStateWithLifecycle().value.situation
    var pending by remember { mutableStateOf<SituationOptions?>(null) }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val wanted = pending
        pending = null
        if (wanted == null) return@rememberLauncherForActivityResult
        if (ok) graph.settings.setSituation(wanted)
        else onNote("Android didn't allow it, so it stays off. You can allow it in the phone's settings for Siansa.")
    }

    fun has(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    return { next ->
        onNote(null)
        val permission = when {
            next.weather && !options.weather -> Manifest.permission.ACCESS_COARSE_LOCATION
            next.movement && !options.movement && Build.VERSION.SDK_INT >= 29 -> Manifest.permission.ACTIVITY_RECOGNITION
            else -> null
        }
        if (permission != null && !has(permission)) {
            pending = next
            ask.launch(permission)
        } else {
            graph.settings.setSituation(next)
        }
    }
}
