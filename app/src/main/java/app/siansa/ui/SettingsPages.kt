package app.siansa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.HomeSection
import app.siansa.log.AppLog
import app.siansa.mix.NoticeKind
import app.siansa.mix.NoticeMode
import app.siansa.mix.NoticePrefs
import app.siansa.data.HomeMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.Colorize

/**
 * Settings › Home (the owner, 13 Nov; Notices and Cards, Style › Home and Style › Home Menu before): the top of
 * Home (how many shortcuts, the notices and each kind), the order of Home's menu, and the cards' page. The source
 * filter and Arrange Home are only behind the button at the top of Home, where they act on what's in front of you.
 */
@Composable
fun HomeSettingsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val shown = HomeSection.NOTICES !in settings.homeHidden
    Screen(title = "Home", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Top of Home") {
                ShortcutCountRow(settings.homeShortcuts) {
                    AppLog.i("Style", "Home shortcuts: $it")
                    graph.settings.setHomeShortcuts(it)
                }
                SwitchRow(
                    "Notices", "A row of chips at the top of Home. Automatic puts what needs you first, then what you're in the middle of, then what's new. Pinned ones always come first.",
                    shown, tag = "homeNotices",
                ) { on ->
                    AppLog.i("Settings", "Notices on Home: $on")
                    graph.settings.setHomeHidden(if (on) settings.homeHidden - HomeSection.NOTICES else settings.homeHidden + HomeSection.NOTICES)
                }
            }
            if (shown) {
                SettingsGroup("Kinds of notice", tag = "notice-kinds") {
                    NoticeKinds(settings.notices, settings.noticeIconColours, onColour = { kind, colour ->
                        AppLog.i("Settings", "Notices › ${kind.label}: icon ${noticeIconChoice(colour).label}")
                        graph.settings.setNoticeIconColour(kind, colour)
                    }) { kind, mode ->
                        AppLog.i("Settings", "Notices › ${kind.label}: ${mode.label}")
                        graph.settings.setNoticeMode(kind, mode)
                    }
                }
                // Your own notices (issue #1234), here where the notices are set (they were on the old Notices page,
                // which nothing opens any more: the owner, 17 Nov, "from where can I make a custom notice?").
                SettingsGroup("Your own notices") { YourOwnNotices(nav) }
            }
            SettingsGroup("Rows") {
                // Its own page here too, besides the sheet on Home's button (the owner, 17 Nov).
                PageLink("Arrange Home", "Order, what shows, each row's look", "homeArrange") { nav.navigate("settings/home/arrange") }
                // One setting for every card on Home (the owner, 27 Nov): play at once, or open first.
                SwitchRow(
                    "Play on tap",
                    if (settings.homeTapPlays) "A tap on a card on Home plays it. Hold it to open it." else "A tap on a card on Home opens it. Hold it to play it.",
                    settings.homeTapPlays,
                    tag = "homeTapPlays",
                ) { on ->
                    AppLog.i("Settings", "Home cards play on tap: $on")
                    graph.settings.save(graph.settings.current.copy(homeTapPlays = on))
                }
            }
            SettingsGroup("Home menu") {
                Hint("The round button at the top of Home. Hold a row and drag it: top to bottom as they open under the button.")
                ArrangeList(
                    order = settings.homeMenu,
                    shown = settings.homeMenu.toSet(),
                    label = { it.label },
                    icon = { it.icon() },
                    key = { it.id },
                    canHide = { false },
                    canShowMore = false,
                    onChange = { items, _ ->
                        AppLog.i("Style", "Home menu: ${HomeMenuItem.format(items)}")
                        graph.settings.setHomeMenu(items)
                    },
                    eyes = false,
                    edge = 0.dp,  // spacing: exact
                )
                if (settings.homeMenu != HomeMenuItem.default) {
                    ActionRow("Reset the order", "Reset", "homeMenuReset") { graph.settings.setHomeMenu(HomeMenuItem.default) }
                }
            }
            SettingsGroup("Related") {
                RelatedLink("Your cards", "Mixes", "relatedYourCards", nav, "settings/radios", "your-cards")
                RelatedLink("Home's mixes", "Mixes", "relatedHomesMixes", nav, "settings/radios", "homesMixes")
            }
        }
    }
}

/**
 * Each kind of notice with its mode (pinned, automatic, off), as Home page shows them, and with [onColour] the colour
 * of its icon under it (issues #1733, #1754): the icon as it shows now, the name of what's picked, and an eyedropper that
 * opens the colours to pick from ([NoticeIconColourDialog]). Your own notices have theirs on their own page.
 */
@Composable
fun NoticeKinds(
    prefs: NoticePrefs,
    colours: app.siansa.mix.NoticeIconColours = app.siansa.mix.NoticeIconColours(),
    onColour: ((NoticeKind, String) -> Unit)? = null,
    onPick: (NoticeKind, NoticeMode) -> Unit,
) {
    NoticeKind.entries.forEach { kind ->
        PickOne(
            kind.label, prefs.modeOf(kind), NoticeMode.entries, "notice-${kind.id}", { it.label }, Modifier.testTag("noticeKind"),
            hint = kind.hint, optionTag = { it.id },
        ) { onPick(kind, it) }
        if (onColour != null && kind != NoticeKind.CUSTOM) {
            val auto = autoNoticeIconColour(app.siansa.mix.Notice(kind, "", "", ""))
            val picked = colours.of(kind)
            var picking by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                Icon(noticeIcon(kind), null, tint = noticeIconColour(picked, auto))
                Box(Modifier.weight(1f)) { Hint("Icon colour: ${noticeIconChoice(picked).label}") }
                androidx.compose.material3.IconButton(onClick = { picking = true }, modifier = Modifier.testTag("noticeIconColourOpen-${kind.id}")) {
                    androidx.compose.material3.Icon(Icons.Rounded.Colorize, "Change ${kind.label} icon colour")
                }
            }
            if (picking) {
                NoticeIconColourDialog(kind.label, picked, auto, "noticeIconColour-${kind.id}", onDismiss = { picking = false }) {
                    onColour(kind, it)
                    picking = false
                }
            }
        }
    }
}

/**
 * A kind of notice's icon colours, opened from the eyedropper beside "Icon colour" so the page shows one line per
 * notice instead of a row of twelve circles. The same choices as [NoticeIconColourPicker], in the same order, but
 * wrapped in rows so each stays a full-size target inside the dialog. Picking one sets it and closes the dialog.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun NoticeIconColourDialog(name: String, picked: String, auto: androidx.compose.ui.graphics.Color, tag: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val chosen = noticeIconChoice(picked)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$name: icon colour") },
        text = {
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().testTag(tag)) {
                NOTICE_ICON_CHOICES.forEach { option ->
                    val on = option.key == chosen.key
                    val colour = noticeIconColour(option.key, auto)
                    Box(
                        Modifier.size(NOTICE_DIALOG_TAP)
                            .selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(option.key) }
                            .semantics { contentDescription = "$name: ${option.label}" }
                            .testTag("$tag-${option.key.ifEmpty { "AUTO" }}"),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(NOTICE_DIALOG_SWATCH)
                                .then(if (on) Modifier.border(NOTICE_DIALOG_RING, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clip(CircleShape)
                                .background(colour),
                            contentAlignment = androidx.compose.ui.Alignment.Center,
                        ) {
                            if (option.key.isEmpty()) Text("A", style = MaterialTheme.typography.labelSmall, color = onSelectionColourOf(colour))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private val NOTICE_DIALOG_TAP = 48.dp
private val NOTICE_DIALOG_SWATCH = 24.dp  // as Settings › Theme's notice colours
private val NOTICE_DIALOG_RING = 3.dp

/**
 * Notices of your own (issue #1234; the owner, 17 Nov: "custom ones should have ability to filter any metadata in or
 * out"): each a pill saying how many songs or albums its rules find. Made with the same rules as custom cards.
 */
@Composable
private fun YourOwnNotices(nav: NavController) {
    val graph = LocalGraph.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pinned by graph.pinnedCards.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { graph.pinnedCards.all() }
    val mine = pinned.orEmpty().filter { it.notice }
    Column(Modifier.testTag("yourOwnNotices"), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        if (mine.isEmpty()) Hint("None yet. A notice of your own counts the songs or albums that match your rules (a genre, an artist, a record label, when it was added…), like \"12 new releases\".")
        mine.forEach { notice ->
            Row(Modifier.fillMaxWidth().testTag("ownNotice-${notice.id}"), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { nav.navigate("settings/cards/edit/${notice.id}") }) {
                    SettingName(notice.title.ifBlank { "No name" })
                    Hint(notice.detail)
                }
                androidx.compose.material3.IconButton(onClick = { scope.launch { graph.pinnedCards.remove(notice.id) } }) {
                    androidx.compose.material3.Icon(Icons.Rounded.Delete, "Remove ${notice.title}")
                }
                androidx.compose.material3.Switch(checked = notice.shown, onCheckedChange = { on -> scope.launch { graph.pinnedCards.setShown(notice.id, on) } })
            }
        }
        ActionRow("Add a notice", "Add", "addOwnNotice", hint = "Counts what matches your rules, like \"12 new releases\".") { nav.navigate("settings/cards/edit/notice") }
    }
}

/** "Shown · 1 pinned · 2 off", "Hidden": what's set, under Notices' row. */
internal fun noticesLine(shown: Boolean, prefs: NoticePrefs): String {
    if (!shown) return "Hidden"
    // A kind that's off until you add it (Liked songs) isn't counted as turned off.
    val off = NoticeKind.entries.count { prefs.modeOf(it) == NoticeMode.OFF && it.defaultMode != NoticeMode.OFF }
    return listOfNotNull(
        "Shown",
        prefs.pinned.size.takeIf { it > 0 }?.let { "$it pinned" },
        off.takeIf { it > 0 }?.let { "$it off" },
    ).joinToString(" · ")
}
