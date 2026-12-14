package app.siansa.ui

import app.siansa.net.beatsPlansReady
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.data.Service
import app.siansa.log.AppLog
import app.siansa.net.AudiobookshelfApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.launch

/** What a check of a service found: [ok] null while it hasn't been checked, and a line to show. */
data class ServiceCheck(val ok: Boolean?, val words: String, val at: Long = System.currentTimeMillis())

/**
 * The health of the music server and each service (the owner, 13 Nov): the dots on Settings and on Services. Checked
 * when either opens, at most once a minute, with the same calls as Connections' Test buttons; a service that's off or
 * not set up isn't asked. Kept in memory for the session.
 */
object ServiceHealth {
    const val SERVER = "server"
    private const val FRESH_MS = 60_000L
    private val _state = MutableStateFlow<Map<String, ServiceCheck>>(emptyMap())
    val state: StateFlow<Map<String, ServiceCheck>> = _state.asStateFlow()
    private val lock = Mutex()
    private var checkedAt = 0L

    /** Puts a result in (tests, and a fix made on the page). */
    fun set(id: String, check: ServiceCheck) { _state.value = _state.value + (id to check) }

    /**
     * Checks in the app's own scope, so leaving the page doesn't cut a check short (the owner, 13 Nov: a page left
     * while Beats was answering showed it red, "The coroutine scope left the composition", until the next minute).
     */
    fun refreshInBackground(graph: AppGraph, force: Boolean = false) {
        graph.scope.launch(CoroutineName("service-health")) { refresh(graph, force) }
    }

    suspend fun refresh(graph: AppGraph, force: Boolean = false) {
        lock.withLock {
            if (!force && System.currentTimeMillis() - checkedAt < FRESH_MS) return
            checkedAt = System.currentTimeMillis()
            val s = graph.settings.current
            check(SERVER) { testServer(graph, s, s.sourceKind) }
            for (service in Service.entries) {
                if (!Service.on(s, service) || !Service.setUp(s, service)) { _state.value = _state.value - service.id; continue }
                when (service) {
                    Service.BEATS -> check(service.id) { testBeats(graph, s) }
                    Service.AUDIOMUSE -> check(service.id) { testAudioMuse(graph, s) }
                    Service.BOOKS -> check(service.id) { "Connected to " + AudiobookshelfApi(graph.http) { s }.ping() }
                    // No request: whether the sign-in is there, and what's waiting to be sent.
                    Service.LASTFM -> set(service.id, lastFmCheck(s, graph.scrobbler.pendingCount()))
                    Service.LISTENBRAINZ -> set(service.id, ServiceCheck(true, "Set up" + waiting(graph.scrobbler.pendingCount())))
                    Service.AI -> set(service.id, ServiceCheck(true, "Set up · ${s.aiProvider.label}"))
                }
            }
        }
    }

    internal suspend fun check(id: String, block: suspend () -> String) {
        val result = try {
            ServiceCheck(true, withTimeout(8_000) { block() })
        } catch (e: CancellationException) {
            throw e  // the check was called off, not failed: nothing to show
        } catch (e: Exception) {
            AppLog.w("Services", "$id doesn't answer: ${e.message}")
            ServiceCheck(false, e.message?.takeIf { it.isNotBlank() } ?: "Doesn't answer")
        }
        set(id, result)
    }

    internal fun lastFmCheck(s: AppSettings, pending: Int): ServiceCheck =
        if (s.lastFmReady) ServiceCheck(true, "Signed in as ${s.lastFmUser}" + waiting(pending))
        else ServiceCheck(false, "Not signed in" + waiting(pending))

    private fun waiting(pending: Int) = if (pending > 0) " · $pending ${if (pending == 1) "listen" else "listens"} waiting" else ""
}

/** A line of "For the best Siansa": its mark (ok, warn, bad, off, dash), the words, and a service the line offers to switch off. */
data class BestLine(val mark: String, val words: String, val turnOff: Service? = null)

/**
 * What to look at for the best Siansa (Settings › Services): the server, each service with what it gives, what's not
 * needed (AudioMuse with Siansa Beats on) and what's broken. [health] is what [ServiceHealth] found.
 */
internal fun bestLines(s: AppSettings, health: Map<String, ServiceCheck>): List<BestLine> {
    val out = mutableListOf<BestLine>()
    val server = health[ServiceHealth.SERVER]
    out += BestLine(if (server?.ok == false) "bad" else "ok", "Music server · " + (server?.words ?: "${s.sourceKind.label} at ${AppLog.redact(s.navidromeUrl)}"))
    fun line(service: Service, whenOn: String): BestLine {
        val h = health[service.id]
        return when {
            !Service.on(s, service) -> BestLine("off", "${service.label} · off")
            !Service.setUp(s, service) -> BestLine("off", "${service.label} · not set up")
            h?.ok == false -> BestLine("bad", "${service.label} · ${h.words}")
            else -> BestLine("ok", "${service.label} · $whenOn")
        }
    }
    out += line(Service.BEATS, "beats, loudness, keys, genres, similar music and your listening, all from one place")
    val beatsOn = Service.on(s, Service.BEATS) && Service.setUp(s, Service.BEATS)
    val audioMuseOn = Service.on(s, Service.AUDIOMUSE) && Service.setUp(s, Service.AUDIOMUSE)
    out += when {
        beatsOn && audioMuseOn -> BestLine("warn", "AudioMuse-AI · not needed: Siansa Beats covers everything it did. You can turn it off.", Service.AUDIOMUSE)
        beatsOn -> BestLine("dash", "AudioMuse-AI · not needed: Siansa Beats covers everything it did")
        audioMuseOn -> line(Service.AUDIOMUSE, "the sound of each song, similar music and the search by words")
        else -> BestLine("bad", "Neither Siansa Beats nor AudioMuse-AI is on: no DJ blends, similar music or search by words")
    }
    out += line(Service.BOOKS, "audiobooks and podcasts")
    out += line(Service.LASTFM, "scrobbling")
    out += line(Service.LISTENBRAINZ, "sending listens")
    val aiOn = Service.on(s, Service.AI) && Service.setUp(s, Service.AI)
    out += when {
        s.beatsPlansReady && aiOn -> BestLine("warn", "AI · not needed: Siansa Beats' AI plans the playlists, so this one isn't used. You can turn it off.", Service.AI)
        s.beatsPlansReady -> BestLine("dash", "AI · not needed: Siansa Beats' AI plans the playlists")
        else -> line(Service.AI, "mix titles and sound searches in your own words")
    }
    return out
}

/**
 * The green of "working", in a shade that can be seen on [background]: the light green of the dark themes is
 * 1.7 to 1 on a light page, so a light page gets a dark green (5 to 1).
 */
internal fun okGreen(background: Color): Color =
    if (background.luminance() > 0.5f) Color(0xFF1E7A46) else Color(0xFF7FD1A0)

/** The orange of "look at this", kept apart from the accent, which can be red or green (#1727). */
internal fun warnOrange(background: Color): Color =
    if (background.luminance() > 0.5f) Color(0xFFB4500A) else Color(0xFFFF9A5C)

/** A dot: green when a check passed, red when it failed, grey while unchecked or off. */
@Composable
internal fun ServiceDot(ok: Boolean?, modifier: Modifier = Modifier) {
    val colour = when (ok) { true -> okGreen(MaterialTheme.colorScheme.background); false -> MaterialTheme.colorScheme.error; null -> MaterialTheme.colorScheme.outline }
    Box(modifier.size(8.dp).background(colour, CircleShape))  // spacing: exact
}

/** AudioMuse-AI isn't listed while Siansa Beats is on and set up: Beats does everything it did (the owner, 17 Nov). */
internal fun hiddenByBeats(s: AppSettings, service: Service): Boolean = when (service) {
    Service.AUDIOMUSE -> s.beatsReady && Service.on(s, Service.BEATS)
    // The phone's AI, while Siansa Beats' plans the playlists (0.57, the owner, 18 Nov): it's off by itself then.
    Service.AI -> s.beatsPlansReady
    else -> false
}

/**
 * Settings › Services (the owner, 13 Nov; one list, one page per service, the owner, 17 Nov): every service with its dot
 * and what it's doing, each opening its own page (Last.fm and ListenBrainz: Listening, where they're set). AudioMuse-AI
 * is left out while Siansa Beats is on; "For the best Siansa" says what's not needed and what's broken.
 */
@Composable
fun ServicesScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val health by ServiceHealth.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { ServiceHealth.refreshInBackground(graph) }
    Screen(title = "Services", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            Hint("What Siansa talks to besides your music server. Each opens its own page.")
            SettingsCard(tag = "servicesList") {
                servicesListed(settings).forEach { service ->
                    ServiceRow(settings, service, health[service.id]) { nav.navigate(service.settingsRoute) }
                }
            }
            if (settings.beatsReady && Service.on(settings, Service.BEATS)) {
                SettingsCard(tag = "doneByBeats") {
                    HubGroupLabel("DONE BY SIANSA BEATS")
                    Hint("AudioMuse-AI isn't listed while Siansa Beats is on: Beats does all it did. Switch Siansa Beats off and it comes back here.")
                    if (settings.beatsPlansReady) Hint("AI isn't listed either: Siansa Beats' AI names Today's mix, the vibes, Flow's words and the mood radios, so the phone's AI is off. Turn AI off on Siansa Beats and the phone's comes back.")
                }
            }
            SettingsCard(tag = "bestSiansa") {
                HubGroupLabel("FOR THE BEST SIANSA")
                bestLines(settings, health).forEach { line ->
                    Row(Modifier.fillMaxWidth().testTag("best-${line.mark}"), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                        Box(Modifier.width(Space.Section), contentAlignment = Alignment.Center) {
                            Text(
                                when (line.mark) { "ok" -> "✓"; "bad" -> "✕"; "warn" -> "!"; "dash" -> "–"; else -> "○" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = when (line.mark) { "ok" -> okGreen(MaterialTheme.colorScheme.background); "bad" -> MaterialTheme.colorScheme.error; "warn" -> warnOrange(MaterialTheme.colorScheme.background); else -> MaterialTheme.colorScheme.onSurfaceVariant },
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(line.words, style = MaterialTheme.typography.bodyMedium)
                            if (line.turnOff != null) {
                                TextButton(onClick = {
                                    AppLog.i("Settings", "Services: ${line.turnOff.label} switched off from For the best Siansa")
                                    graph.settings.setServiceOn(line.turnOff, false)
                                }, modifier = Modifier.testTag("turnOff-${line.turnOff.id}")) { Text("Turn ${line.turnOff.label} off") }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A service in the list: its name, its dot and what it's doing (off, not set up, its check), the whole row the tap. */
@Composable
private fun ServiceRow(s: AppSettings, service: Service, check: ServiceCheck?, onClick: () -> Unit) {
    val on = Service.on(s, service)
    val setUp = Service.setUp(s, service)
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${service.label}", onClick = onClick).padding(vertical = Space.Small).testTag("service-${service.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text(beatsNamed(service.label), style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                ServiceDot(if (!on || !setUp) null else check?.ok)
                Text(
                    when {
                        !on -> "Off"
                        !setUp -> "Not set up"
                        check == null -> "Checking…"
                        else -> check.words
                    } + if (service == Service.LASTFM || service == Service.LISTENBRAINZ) " · set on Listening" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (on && setUp && check?.ok == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("serviceStatus-${service.id}"),
                )
            }
        }
    }
}

/** A card on a settings page: the page's background lifted a step, the page margin inside, its rows a step apart. */
@Composable
internal fun SettingsCard(tag: String, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.large, modifier = modifier.fillMaxWidth().boxOutline(MaterialTheme.shapes.large).testTag(tag)) {
        Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium), content = content)
    }
}

/**
 * The services Settings › Services lists in [s]: all but those Siansa Beats does now ([hiddenByBeats]), and on the TV
 * ([tv]) not Siansa Beats itself, which has a card of its own there (issue #1699; the owner, 11 Dec: "remove it from
 * services and let it have its own card on tv app").
 */
internal fun servicesListed(s: AppSettings, tv: Boolean = app.siansa.BuildConfig.TV_APP): List<Service> =
    Service.entries.filter { !hiddenByBeats(s, it) && !(tv && it == Service.BEATS) }

/** A small amber label over a group of things ("SERVICES", "PLAYING"). */
@Composable
internal fun HubGroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        beatsNamed(text.uppercase()),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}
