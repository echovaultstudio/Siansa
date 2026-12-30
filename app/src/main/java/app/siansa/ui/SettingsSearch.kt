package app.siansa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.navigation.NavController

/**
 * A setting the search can find: its name, the page it's on (as the page is named), the page's
 * route, the group it's in (the group's tag, scrolled to and lit when the result is tapped) and other words
 * that find it ("battery" for Pure black).
 */
data class SettingEntry(val name: String, val page: String, val route: String, val section: String? = null, val words: String = "")

/** Every setting, for the search. Names and pages as they're shown; words are what people say when they look for it. */
object SettingsIndex {
    val entries: List<SettingEntry> = listOf(
        SettingEntry("Music server", "Your server", "settings/connections", words = "navidrome emby jellyfin login address user password api key"),
        SettingEntry("Library sync", "Your server", "settings/connections", words = "refresh new music hours"),
        SettingEntry("Add a music server", "Your server", "settings/connections", words = "another login user"),
        SettingEntry("Siansa Beats", "Services", "settings/connections/beats", null, "beats loudness keys genres similar listening"),
        SettingEntry("Mix settings", "Mixes", "settings/beats/mixes", words = "beats mixes for now made for you on repeat rediscover new leave out genres artists songs per mix"),
        SettingEntry("AudioMuse-AI", "Services", "settings/connections/audiomuse", null, "sound similar search by words"),
        SettingEntry("Audiobookshelf", "Services", "settings/connections/books", null, "books podcasts"),
        SettingEntry("Last.fm", "Scrobbling", "settings/scrobbling", "last-fm", "scrobble listening sign in"),
        SettingEntry("ListenBrainz / Koito", "Scrobbling", "settings/scrobbling", "listenbrainz", "scrobble listening"),
        SettingEntry("AI", "Services", "settings/connections/ai", null, "titles sound search openrouter openai anthropic gemini mistral groq ollama"),
        SettingEntry("Equaliser", "Playback", "settings/equaliser", words = "eq bands preset bass pre-amp"),
        SettingEntry("Levelling", "Playback", "settings/sound", "levelling", "loudness volume LUFS replaygain target track album"),
        SettingEntry("Measured by", "Playback", "settings/sound", "levelling", "where loudness and fades come from tags siansa beats plugin measured source"),
        SettingEntry("Crossfade and DJ blends", "Playback", "settings/sound", "crossfade-dj-blends", "fade blend smart fixed DJ bars AI pick close blends"),
        SettingEntry("Radio wandering", "Mixes", "settings/radios", "radio-wandering", "radios song radio drift stay close wander"),
        SettingEntry("When the queue ends", "Playback", "settings/sound", "when-the-queue-ends", "keep playing continuous steady DJ off mixes"),
        SettingEntry("Wind down", "Mixes", "settings/radios", "wind-down", "calm sleep timer songs"),
        SettingEntry("Today's mix and vibes", "Mixes", "vibes", words = "daily auto update morning day evening night"),
        SettingEntry(USE_THE_MOMENT, "Mixes", MOMENT_PAGE, words = "moment situation weather movement light sensor charging headphones car listening device for now"),
        SettingEntry("Untouched playback", "Playback", "settings/sound", "sound",  "original quality sample rate bit depth hi-res bit-perfect raw resample 96 kHz 24-bit"),
        SettingEntry("Streaming quality", "Playback", "settings/sound", "streaming-quality", "wi-fi mobile data opus original kbit bitrate"),
        SettingEntry("Load songs ahead", "Playback", "settings/sound", "streaming-quality", "preload buffer next storage"),
        SettingEntry("Song cache", "Storage", "settings/streaming", "song-cache", "size clear offline kept"),
        SettingEntry("Downloads", "Storage", "settings/streaming", "downloads", "wi-fi only quality storage limit remove all offline"),
        SettingEntry("Downloading now", "Storage", DOWNLOADING_PAGE, words = "download speed progress audiobooks songs waiting pause"),
        SettingEntry("Covers on the phone", "Storage", "settings/streaming", "covers-on-the-phone", "image cache download all covers artist pictures clear"),
        SettingEntry("Database", "Storage", DATABASE_PAGE, "what-it-holds", "library on the phone space size biographies plays"),
        SettingEntry("Save lyrics with downloads", "Database", DATABASE_PAGE, "database-downloads", "offline words synced songs storage"),
        SettingEntry("Compact database", "Database", DATABASE_PAGE, "clean-up", "vacuum free space smaller storage"),
        SettingEntry("Clear play history", "Database", DATABASE_PAGE, "clean-up", "forget plays last played play counts delete storage"),
        SettingEntry("Rebuild database", "Database", DATABASE_PAGE, "clean-up", "library read again sync reset start over storage"),
        SettingEntry("Fades", "Playback", "settings/sound", "fades", "fade in fade out play pause skip seek milliseconds smooth"),
        SettingEntry("Book skips", "Playback", "settings/sound", "book-skips", "back forward seconds book player"),
        SettingEntry("Shortcuts", "Home", "settings/home", "top-of-home", "played last quick"),
        SettingEntry("Notices", "Home", "settings/home", "notice-kinds", "chips pinned automatic new music carry on downloads icon colour heart"),
        SettingEntry("Your own notices", "Home", "settings/home", "your-own-notices", "custom notice add a notice rules filter new releases"),
        SettingEntry("Home menu", "Home", "settings/home", "home-menu", "order roll the dice play on sources arrange"),
        SettingEntry("Play on tap", "Navigation", "settings/bottom-bar", "taps-and-holds", "cards tap hold open play press buzz vibrate gestures swipe queue"),
        SettingEntry("Arrange Home", "Home", "settings/home/arrange", words = "order rows show hide look title spacing cards colour"),
        SettingEntry("Home's mixes", "Mixes", "settings/radios", "homesMixes", "siansa beats this phone for now made for you more of you who makes"),
        SettingEntry("Discover", "Discovery", "settings/discovery", "discover-page",  "discover page new artists suggestions like yours map servers off"),
        SettingEntry("Artists like yours", "Discovery", "settings/discovery", "discover-page",  "discover suggested artists deezer similar"),
        SettingEntry("New releases", "Discovery", "settings/discovery", "discover-page",  "discover new albums singles releases deezer"),
        SettingEntry("Missing albums", "Discovery", "settings/discovery", "discover-page",  "discover albums you don't have complete discography deezer"),
        SettingEntry("Previews", "Discovery", "settings/discovery", "discover-page",  "discover preview 30 seconds listen sample deezer"),
        SettingEntry("Genres by sound", "Discovery", "settings/discovery", "genres",  "genres tags siansa beats"),
        SettingEntry("Similar music and search by words", "Discovery", "settings/discovery", "similar-music-search-by-words",  "sound radio blends similar"),
        SettingEntry("Moods in Create a Vibe", "Discovery", "settings/discovery", "moods-in-flow",  "vocals voice female male feel flow"),
        SettingEntry("Scrobble to Siansa Beats", "Scrobbling", "settings/scrobbling", "your-server", "history listens beats"),
        SettingEntry("Your cards", "Mixes", "settings/cards", words = "made for you your cards custom home"),
        SettingEntry("Light or dark", "Colours", "settings/themes", "light-or-dark",  "auto theme mode night"),
        SettingEntry("Boxes", "Colours", "settings/themes", "boxes", "cards panels colour brightness outline border stand out pure black invisible"),
        SettingEntry("Pure black", "Colours", "settings/themes", "background",  "battery OLED amoled dark"),
        SettingEntry("Colour scheme", "Colours", "settings/themes", "colours",  "colours accent your colour wallpaper pages and cards"),
        SettingEntry("Animated covers", "Player", "settings/now-playing", "animated-covers", "gif webp moving"),
        SettingEntry("Design Lab", "Design Lab", "settings/design-lab", words = "look visual customise theme interface appearance"),
        SettingEntry("Font", "Design Lab", "settings/design-lab/text", "lab-text", "text letters rubik nunito geologica manrope poppins original"),
        SettingEntry("Text strength", "Design Lab", "settings/design-lab/text", "lab-text", "soft normal strong contrast what's set now values frost"),
        SettingEntry("Icon colour", "Design Lab", "settings/design-lab/text", "icons", "icons grey soft as text accent hearts stars"),
        SettingEntry("Status colours", "Design Lab", "settings/design-lab/text", "status-colours", "tip done warning problem error red green blue orange notices"),
        SettingEntry("Corners and edge", "Design Lab", "settings/design-lab/shapes", "lab-glass", "shapes glass corners round square edge outline sliders"),
        SettingEntry("Surfaces", "Design Lab", "settings/design-lab/shapes", "lab-surfaces", "glass solid boxes tiles pills chips filters release types notices cards"),
        SettingEntry("Page tops", "Design Lab", "settings/design-lab", "lab-pages", "colour top of page playing song theme none wash library search settings"),
        SettingEntry("Album and playlist pages", "Design Lab", "settings/design-lab", "lab-pages", "background colour aura cover album playlist mix radio page lights"),
        SettingEntry("Status bar", "Design Lab", "settings/design-lab", "lab-pages", "phone's top bar clock battery see-through black hidden full screen"),
        SettingEntry("Now playing background", "Design Lab", "settings/design-lab/now-playing", "lab-background", "blur gradient glow aura animated intensity behind player cover"),
        SettingEntry("Artist's colour down the page", "Design Lab", "settings/design-lab", "lab-pages", "artist page picture colour carried fade"),
        SettingEntry("Play button style", "Design Lab", "settings/design-lab/play", "lab-play", "solid glass size play button look"),
        SettingEntry("How the song is playing", "Player", "settings/now-playing", "about-this-song", "stream info quality transcoded converted opus original downloaded cache bitrate"),
        SettingEntry("Star ratings", "Player", "settings/now-playing", "star-ratings", "stars rate rating five under the title about this song"),
        SettingEntry("Play button slides", "Player", "settings/now-playing", "play-button", "swipe up down left right DJ mix steady radio song path sonic match record grooves"),
        SettingEntry("DJ mix bar", "Player", "settings/now-playing", "dj-mix-bar", "order places steady vibes build euphoric wind down"),
        SettingEntry("Mini player", "Navigation", "settings/bottom-bar", "mini-player", "buttons order play next add to playlist like size opacity glass swipe player"),
        SettingEntry("Tabs and their order", "Navigation", "settings/bottom-bar", "tabs", "bottom bar nav bar order hide show"),
        SettingEntry("Bottom bar", "Navigation", "settings/bottom-bar", "bar", "tabs navigation nav bar style classic floating opacity solid see-through chosen tab's name open tab colour theme accent plain"),
        SettingEntry("Floating bar", "Navigation", "settings/bottom-bar", "bar",  "classic floating rounded pill bar shrink scrolling fold names labels icons swipe mini player up next"),
        SettingEntry("When a song counts", "Scrobbling", "settings/scrobbling", "when-a-song-counts", "percent minutes scrobble"),
        SettingEntry("Where plays are sent", "Scrobbling", "settings/scrobbling", "your-server", "your server play count record plays users"),
        SettingEntry("Last.fm scrobbling", "Scrobbling", "settings/scrobbling", "last-fm", "sign in"),
        SettingEntry("ListenBrainz / Koito listens", "Scrobbling", "settings/scrobbling", "listenbrainz", "token"),
        SettingEntry("Time Machine", "Scrobbling", "settings/scrobbling", "time-machine", "songs not in your library history"),
        SettingEntry("Save backup", "Backup", "settings/backup", "backup-file",  "restore export import file"),
        SettingEntry("Back up to Siansa Beats", "Backup", "settings/backup", "beats-backup", "backup password restore passwords keys another phone new phone automatic daily weekly schedule charging"),
        SettingEntry("Debug logs", "Help", "settings/help", "logs",  "log detail trace debugging logs size save share clear"),
        SettingEntry("Full requests", "Help", "settings/help", "logs",  "log network request headers address every cover detail debugging"),
        SettingEntry("Report or suggest", "Help", "settings/help", "report",  "report a problem bug issue log feature request idea suggestion feedback"),
        SettingEntry("Send crashes", "Help", "settings/help", "report", "crash reporting automatic errors closed stopped freeze frozen failed privacy"),
        SettingEntry("Your reports", "Help", "settings/help", "report", "sent fixed status answer news delete my reports name"),
        SettingEntry("Bad blend button", "Playback", "settings/sound", "crossfade-dj-blends", "DJ blend wrong report help"),
        SettingEntry("What's new", "About", "settings/about", "about",  "version build number changes release"),
        SettingEntry("Open-source licences", "About", "settings/about", "read",  "privacy docs"),
    )

    /** The entries [query] finds, by name first, then by page or other words. Nothing for a blank query. */
    fun find(query: String): List<SettingEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val byName = entries.filter { it.name.lowercase().contains(q) }
        val byWords = entries.filter {
            it !in byName && (it.page.lowercase().contains(q) || FORMERLY[it.page]?.contains(q) == true || it.words.lowercase().contains(q))
        }
        return byName + byWords
    }

    /**
     * What the pages were called before they took one word each, so the old names still find them:
     * "feedback" finds Help, "radios" Mixes.
     */
    val FORMERLY = mapOf(
        "Playback" to "sound & playback", "Mixes" to "mixes & radios", "Scrobbling" to "listening",
        "Storage" to "storage & downloads", "Backup" to "backup & restore", "Home" to "home page",
        "Player" to "now playing", "Navigation" to "bottom bar", "Help" to "help & feedback",
    )
}

/**
 * Which group a search result (or a Related link) asks for: the page opens scrolled to it, lit for a moment
 * ([SettingsGroup] takes it).
 */
object SettingsFocus {
    @Volatile private var pending: String? = null

    fun ask(section: String?) { pending = section }

    /** True once, for the section with [tag]. */
    fun take(tag: String): Boolean {
        if (pending != tag) return false
        pending = null
        return true
    }
}

/** Settings › Find a setting: type, and tap a result to land on its page at its group. */
@Composable
fun SettingsSearchScreen(nav: NavController) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val hits = remember(query) { SettingsIndex.find(query) }
    Screen(title = "Find a setting", nav = nav) { padding ->
        TitleBackWith(query)
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().padding(horizontal = Space.Page)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Find a setting") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("findSetting"),
                shape = FieldShape.Line,
            )
            Hint(
                when {
                    query.isBlank() -> "Matches a setting's name, its page and the words people use for it: \"battery\" finds Pure black, \"loud\" finds Levelling."
                    hits.isEmpty() -> "Nothing called that. Try another word."
                    else -> "${hits.size} ${if (hits.size == 1) "setting" else "settings"} · tap one to go straight there"
                },
            )
            val hitsState = androidx.compose.foundation.lazy.rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize().underHeader(hitsState), hitsState, contentPadding = androidx.compose.foundation.layout.PaddingValues(top = Space.Small, bottom = bottomBarPadding(Space.Small))) {
                items(hits, key = { it.name + it.route }) { entry ->
                    Column(
                        Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${entry.name}") {
                            SettingsFocus.ask(entry.section)
                            nav.navigate(entry.route)
                        }.padding(vertical = Space.Medium).testTag("find-result"),
                        verticalArrangement = Arrangement.spacedBy(Space.Tight),
                    ) {
                        Text(entry.name, style = TextStyles.Body)
                        Text(entry.page, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
