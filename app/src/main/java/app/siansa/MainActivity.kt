package app.siansa

import androidx.compose.runtime.remember
import app.siansa.data.cover
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.content.Intent
import android.content.res.Configuration
import app.siansa.pairing.PhonePairing
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.testTag
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.siansa.data.TopBarStyle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.ui.LocalGraph
import app.siansa.ui.SiansaRoot
import app.siansa.ui.SiansaTheme
import app.siansa.ui.drawEdgeToEdge
import app.siansa.ui.isDark
import app.siansa.ui.themeChoiceOf

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The phone's own light or dark until the app's is known, a moment later.
        val phoneIsLight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES
        window.drawEdgeToEdge(lightStatus = phoneIsLight, lightNavigation = phoneIsLight)
        val graph = (application as SiansaApp).graph
        graph.player.connect()
        // Setting up the TV app from its QR code (issues #860, #1710).
        PhonePairing.handle(this, graph, intent)
        // Started again after a restore: say which backup came back, once.
        val restored = if (savedInstanceState == null) app.siansa.data.Backups(this).takeRestored() else null
        if (restored != null) {
            val day = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(restored))
            // A login whose address the backup changed: its password wasn't kept for the new one.
            val signIn = if (app.siansa.data.Backups(this).takeSignInAgain()) ". An address changed: sign in there again" else ""
            android.widget.Toast.makeText(this, "Backup from $day restored$signIn", android.widget.Toast.LENGTH_LONG).show()
        }
        setContent {
            val settings by graph.settings.state.collectAsStateWithLifecycle()
            val choice = themeChoiceOf(settings)
            val dark = isDark(choice)
            val topBar = settings.topBar
            val glassLook = settings.glassLook
            // The status and navigation bar icons follow the app's light or dark, not only the phone's; on a black
            // top bar they're light (issue #681).
            LaunchedEffect(dark, topBar) {
                window.drawEdgeToEdge(lightStatus = !dark && topBar != TopBarStyle.BLACK, lightNavigation = !dark)
                val bars = WindowInsetsControllerCompat(window, window.decorView)
                if (topBar == TopBarStyle.HIDDEN) {
                    bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    bars.hide(WindowInsetsCompat.Type.statusBars())
                } else {
                    bars.show(WindowInsetsCompat.Type.statusBars())
                }
            }
            // Only the cover of what's playing, so the root isn't composed again as a song plays on.
            val playingCover by remember(graph) { graph.player.state.map { it.current?.cover }.distinctUntilChanged() }.collectAsStateWithLifecycle(null)
            CompositionLocalProvider(
                LocalGraph provides graph,
                app.siansa.ui.LocalPlayingCover provides playingCover,
                // Cards read their covers' colours, and their songs' moods, through the graph.
                app.siansa.ui.LocalCoverReader provides { id -> app.siansa.ui.CoverToneStore.read(applicationContext, graph, id) },
                app.siansa.ui.LocalGlassLook provides glassLook,
            ) {
                // The look's font for every page, sheet and dialog, set once here.
                SiansaTheme(choice) { app.siansa.ui.GlassType {
                    // Hidden: the pages move up into the bar's space, but stay clear of a camera cut-out there.
                    val root = if (topBar == TopBarStyle.HIDDEN) {
                        Modifier.fillMaxSize().background(ComposeColor.Black).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                    } else Modifier.fillMaxSize()
                    Box(root) {
                        SiansaRoot(restored = restored != null)
                        // Set up your TV, after a TV's QR code opened Siansa (issue #1710).
                        app.siansa.ui.TvSetupHost()
                        // Since Android 15 the bar itself can't be coloured, so the app paints under it.
                        if (topBar == TopBarStyle.BLACK) {
                            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(ComposeColor.Black).testTag("blackTopBar"))
                        }
                    }
                } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        PhonePairing.handle(this, (application as SiansaApp).graph, intent)
    }
}
