package app.siansa.tvapp

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.fillMaxSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.AppGraph
import app.siansa.SiansaApp
import app.siansa.log.AppLog
import app.siansa.playback.Passthrough
import app.siansa.playback.PassthroughRenderer
import app.siansa.ui.LocalGraph
import app.siansa.ui.SiansaTheme
import app.siansa.ui.ThemeMode
import app.siansa.ui.drawEdgeToEdge
import app.siansa.ui.themeChoiceOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Siansa on Android TV and Google TV (issue #860): the one screen of the TV app. The phone app's code does the rest
 * (the server, the library, mixes and the playback service); what's here is built for the remote.
 */
class TvActivity : ComponentActivity() {
    /** A search from Google TV ("Play … on Siansa"), for the Search page to pick up. */
    private val searches = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // As on the phone, and as Android 15 does by itself; always dark, so any bar's icons are light.
        window.drawEdgeToEdge(lightStatus = false, lightNavigation = false)
        val graph = (application as SiansaApp).graph
        graph.player.connect()
        searches.value = queryOf(intent)
        AppLog.i("Tv", "TV app opened")
        // The TV never plays animated covers: one switched on before is switched off for good.
        if (graph.settings.current.animatedCovers) {
            graph.settings.setAnimatedCovers(false)
            AppLog.i("Tv", "Animated covers switched off: the TV app doesn't play them")
        }
        logOutput(graph)
        // What each screen switch and press of the remote costs, in the log (issue #1676).
        app.siansa.log.SpeedLog.start(speedDevice())
        setContent {
            val settings by graph.settings.state.collectAsStateWithLifecycle()
            // The user's colours, always dark: a TV is watched in a dim room.
            val choice = themeChoiceOf(settings).copy(mode = ThemeMode.DARK)
            CompositionLocalProvider(
                LocalGraph provides graph,
                app.siansa.ui.LocalCoverReader provides { id, middle -> app.siansa.ui.CoverToneStore.read(applicationContext, graph, id, middle) },
            ) {
                SiansaTheme(choice) {
                    TvSurface { TvRoot(searches) }
                }
            }
        }
    }

    /** The device, for the speed log's first line: what it is, its Android, its screen's refresh rate and memory. */
    private fun speedDevice(): String {
        val hz = runCatching { @Suppress("DEPRECATION") windowManager.defaultDisplay.refreshRate }.getOrNull()
        val am = getSystemService(android.app.ActivityManager::class.java)
        return "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}" +
            (if (hz != null) ", ${hz.toInt()} Hz" else "") +
            ", memory ${am?.memoryClass ?: 0} MB (large ${am?.largeMemoryClass ?: 0} MB)" +
            ", ${Runtime.getRuntime().availableProcessors()} cores"
    }

    /**
     * The remote's rewind and fast-forward keys go back and forward 10 seconds wherever the remote is in the app. Taken
     * here, so they don't depend on what has the focus, and before Android hands them to the media session.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val step = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> SEEK_STEP_MS
            KeyEvent.KEYCODE_MEDIA_REWIND -> -SEEK_STEP_MS
            else -> return super.onKeyDown(keyCode, event)
        }
        val graph = (application as SiansaApp).graph
        if (graph.player.state.value.hasMedia) seekBy(graph, step)
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        queryOf(intent)?.let { searches.value = it }
    }

    private fun queryOf(intent: Intent?): String? =
        intent?.takeIf { it.action == Intent.ACTION_SEARCH }?.getStringExtra(SearchManager.QUERY)?.trim()?.takeIf { it.isNotEmpty() }

    /** What the TV's output takes as a bitstream, once at the start: the first line to read in a report about Dolby or DTS. */
    private fun logOutput(graph: AppGraph) {
        graph.scope.launch(Dispatchers.Default) {
            val takes = Passthrough.bitstreamMimes.filter { runCatching { PassthroughRenderer.outputTakes(applicationContext, it) }.getOrDefault(false) }
            AppLog.i(
                "Passthrough",
                "The TV's output takes as a bitstream: ${takes.joinToString { Passthrough.name(it) }.ifEmpty { "nothing" }} · " +
                    "passthrough ${graph.settings.current.audioPassthrough.label}",
                event = "passthrough.output", fields = mapOf("takes" to takes.joinToString(","), "mode" to graph.settings.current.audioPassthrough.name),
            )
        }
    }
}

/**
 * The TV's surface: text in the theme's colour wherever a page doesn't set one (without it, it was black on the dark
 * background), and the focused item lit in the accent colour on every page, the phone's pages included, so the remote's
 * place can be seen from the sofa.
 */
@Composable
fun TvSurface(content: @Composable () -> Unit) {
    val focusRipple = RippleConfiguration(
        color = MaterialTheme.colorScheme.primary,
        rippleAlpha = RippleAlpha(draggedAlpha = 0.16f, focusedAlpha = FOCUSED_ALPHA, hoveredAlpha = 0.08f, pressedAlpha = 0.24f),
    )
    Surface(
        Modifier.fillMaxSize()
            // Every press of the remote, for the speed log (issue #1676), before anything on the page takes it.
            .onPreviewKeyEvent { e ->
                if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                    app.siansa.log.SpeedLog.key(e.nativeKeyEvent.keyCode, e.nativeKeyEvent.eventTime)
                }
                false
            },
        color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        CompositionLocalProvider(LocalRippleConfiguration provides focusRipple, content = content)
    }
}

private const val FOCUSED_ALPHA = 0.32f
private const val SEEK_STEP_MS = 10_000L
