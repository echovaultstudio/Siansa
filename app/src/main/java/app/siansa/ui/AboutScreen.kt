package app.siansa.ui

import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavController
import app.siansa.BuildConfig
import app.siansa.log.AppLog

/** Where About's links go (#576). */
internal object AboutLinks {
    /** The libraries in the app and their licences, on the website (docs/licenses.html here; the site's copy is in the private siansa-dev repo). */
    const val LICENCES = "https://siansa.app/licenses"
    /** The user docs. They're in the public Siansa repository until docs.siansa.app is up. */
    const val DOCS = "https://github.com/echovaultstudio/Siansa/tree/main/docs"
    /** The docs on mixing: crossfades, smart crossfade and beat-matched blends (issue #916). */
    const val MIXING = "https://github.com/echovaultstudio/Siansa/blob/main/docs/playback.md#crossfade"
    const val PRIVACY = "https://siansa.app/privacy"
    /** How to keep each phone maker's battery saving from stopping an app's work, such as a backup at night. */
    const val DONT_KILL = "https://dontkillmyapp.com/"

    /** The links in the order About shows them: what it's called, what it says under it, where it goes. */
    val all = listOf(
        Triple("Open-source licences", "The libraries Siansa is built on", LICENCES),
        Triple("Docs", "How Siansa works, step by step", DOCS),
        Triple("Privacy policy", "What Siansa keeps, and where", PRIVACY),
    )
}

/**
 * Which test build this is, as About's rows under the version: its number, the one its download on GitHub has, and
 * the experiment it was made for when it isn't built from dev. Nothing in a release, or in a build made by hand.
 */
internal fun testBuildRows(number: Int, branch: String): List<Pair<String, String>> = when (branch) {
    "" -> emptyList()
    "dev" -> listOf("Build" to "$number")
    else -> listOf("Build" to "$number", "Experiment" to branch.removePrefix("experiment/"))
}

/** About's rows for a test build. A long experiment name wraps beside its title. */
@Composable
internal fun TestBuildRows(rows: List<Pair<String, String>>) {
    rows.forEach { (name, value) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            SettingName(name)
            SettingValue(value, Modifier.weight(1f).testTag("about$name"))
        }
    }
}

/**
 * Settings › About (#576): the version (and which build it is, in Siansa Dev), and links to the open-source licences on siansa.app, the docs and the privacy
 * policy. Each opens in the browser.
 */
@Composable
fun AboutScreen(nav: NavController) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Screen(title = "About", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Siansa", tag = "about") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    SettingName("Version", Modifier.weight(1f))
                    SettingValue(version, Modifier.testTag("aboutVersion"))
                }
                TestBuildRows(remember { testBuildRows(BuildConfig.BUILD_NUMBER, BuildConfig.BUILD_BRANCH) })
                // What's new (issue #780): was a row of its own on the Settings start page.
                PageLink("What's new", "The changes in this version", "aboutWhatsNew") { nav.navigate("settings/whatsnew") }
            }
            SettingsGroup("Read") {
                AboutLinks.all.forEachIndexed { i, (title, line, url) ->
                    PageLink(title, line, "aboutLink-$i", leaves = true) {
                        AppLog.i("About", "Open $title")
                        runCatching { uri.openUri(url) }.onFailure { AppLog.w("About", "Couldn't open $url: ${it.message}") }
                    }
                }
            }
        }
    }
}
