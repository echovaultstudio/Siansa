package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Settings → What's new: the installed version (opens its GitHub release) and the changes in each version. */
@Composable
fun WhatsNewScreen(nav: NavController) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    var blocks by remember { mutableStateOf<List<ChangelogBlock>?>(null) }
    LaunchedEffect(Unit) {
        val read = withContext(Dispatchers.IO) {
            try {
                // Only the newest version; every version is in CHANGELOG.md in the Siansa repository (issue #435).
                latestOnly(parseChangelog(context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("WhatsNew", "Changelog not readable: ${e.message}")
                emptyList<ChangelogBlock>()
            }
        }
        AppLog.d("WhatsNew", "Changelog: ${read.count { it is ChangelogBlock.Version }} versions")
        blocks = read
    }

    fun openChangelog(url: String = FULL_CHANGELOG_URL) {
        AppLog.i("WhatsNew", "Opening the full changelog on GitHub")
        try {
            uriHandler.openUri(url)
        } catch (e: Exception) {
            AppLog.w("WhatsNew", "No app to open the release page: ${e.message}")
        }
    }

    Screen(title = "What's new", nav = nav) { padding ->
        val newsState = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).underHeader(newsState), newsState,
            contentPadding = PaddingValues(top = Space.Small, bottom = bottomBarPadding(Space.Section)),
        ) {
            item(key = "version") { VersionCard(version) { openChangelog() } }
            val list = blocks
            when {
                list == null -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(Space.Large), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                list.isEmpty() -> item(key = "empty") {
                    Text(
                        "The list of changes isn't available in this version.",
                        style = TextStyles.Detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(Space.Page),
                    )
                }
                else -> itemsIndexed(list) { _, block ->
                    ChangelogItem(block, current = version) { openChangelog() }
                }
            }
            if (!list.isNullOrEmpty()) item(key = "all") {
                TextButton(onClick = { openChangelog() }, modifier = Modifier.padding(horizontal = Space.Small).focusRing()) {
                    Text("Every version's changes")
                }
            }
        }
    }
}

@Composable
private fun VersionCard(version: String, onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Small),
        colors = CardDefaults.cardColors(containerColor = glassBoxFill),
    ) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Siansa ${version.ifEmpty { "?" }}",
                    style = TextStyles.Heading,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "You're on this version. Tap to see every version's changes.",
                    style = TextStyles.Small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Every version's changes", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ChangelogItem(block: ChangelogBlock, current: String, onOpenVersion: (String) -> Unit) {
    when (block) {
        is ChangelogBlock.Version -> Row(
            Modifier
                .fillMaxWidth()
                .clickable { onOpenVersion(block.version) }
                .padding(start = Space.Page, end = Space.Page, top = Space.Section, bottom = Space.Tight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.Small),
        ) {
            Text(block.version, style = TextStyles.Title, fontWeight = FontWeight.Bold)
            if (app.siansa.update.VersionNumbers.isSame(block.version, current)) {
                Text(
                    "Installed",
                    style = TextStyles.Small.medium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primary, Corner.Round)
                        .padding(horizontal = Space.Small, vertical = Space.Tight),
                )
            }
            if (block.date.isNotEmpty()) {
                Text(block.date, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        is ChangelogBlock.Section -> Text(
            block.title,
            style = TextStyles.Detail.medium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Medium, bottom = Space.Tight),
        )
        is ChangelogBlock.Bullet -> Row(
            Modifier.fillMaxWidth().padding(start = Space.Page + Space.Page * block.level, end = Space.Page, top = Space.Tight, bottom = Space.Tight),
        ) {
            Text(
                if (block.level == 0) "•" else "◦",
                style = TextStyles.Detail,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = Space.Small),
            )
            Text(styled(block.text), style = TextStyles.Detail)
        }
        is ChangelogBlock.Paragraph -> Text(
            styled(block.text),
            style = TextStyles.Detail,
            modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Tight),
        )
    }
}

private fun styled(text: String): AnnotatedString = buildAnnotatedString {
    for (span in changelogSpans(text)) {
        if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(span.text) }
        else append(span.text)
    }
}
