package app.siansa.data

import app.siansa.log.AppLog
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import app.siansa.playback.CrossfadeMode
import app.siansa.playback.LoudnessSource
import app.siansa.mix.ContinuousMode
import app.siansa.mix.MixShape
import app.siansa.mix.RadioDrift
import app.siansa.situation.SituationOptions
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URLDecoder
import app.siansa.net.SourceKind

/**
 * How songs are levelled. Smart picks for itself: one level for an album playing in order, the
 * album's for one album shuffled, each song's own otherwise.
 */
enum class ReplayGainMode(val label: String) { TRACK("Track"), ALBUM("Album"), OFF("Off"), SMART("Smart") }

/** The phone's top bar, with the clock and battery (issue #681, Settings › Design lab › Status bar). */
enum class TopBarStyle(val label: String, val hint: String) {
    CLEAR("See-through", "The app shows behind the phone's top bar."),
    BLACK("Black", "A black top bar, so nothing shows behind the clock and icons."),
    HIDDEN("Hidden", "Full screen: swipe down from the top to see the bar for a moment.");

    companion object {
        fun parse(value: String?): TopBarStyle = entries.firstOrNull { it.name == value } ?: CLEAR
    }
}

/** The floating bar's glass to begin with: a little of the page shows through, blurred. */
const val FLOATING_GLASS_DEFAULT = 30

/** How see-through the classic bar is at first, in percent: a little, so a page is felt under it and the tabs still read. */
const val CLASSIC_GLASS_DEFAULT = 10

/** The floating bar's mini player to begin with: halfway between slim and the classic one's size. */
const val FLOATING_MINI_SIZE_DEFAULT = 50

/** The bottom bar's look (Settings › Design lab › Navigation). */
enum class NavBarStyle(val id: String, val label: String, val hint: String) {
    CLASSIC("classic", "Classic", "Fixed to the bottom, as before"),
    FLOATING("floating", "Floating", "A rounded bar over the page, the mini player above it. Hold the mini player for Up next");

    companion object {
        fun of(id: String?): NavBarStyle = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/**
 * The colour of the chosen tab's name on the Classic bar (Settings › Navigation): [THEME], as Material's bar comes,
 * a colour of the theme (its second one); [ACCENT], the accent, as the Floating bar's chosen tab; or [PLAIN], the colour of the
 * page's own words.
 */
enum class TabNameColour(val id: String, val label: String) {
    THEME("theme", "Theme"),
    ACCENT("accent", "Accent"),
    PLAIN("plain", "Plain");

    companion object {
        fun of(id: String?): TabNameColour = entries.firstOrNull { it.id == id } ?: THEME
    }
}

/** "Your colour" starts as a teal until someone picks their own (issue #148). */
const val DEFAULT_THEME_SEED: Int = 0xFF0E9AA7.toInt()

/**
 * A fresh install's theme (issue #728 had Mono with Amber): Siansa's own colours, grey pages and
 * cards, and the accent matching the theme, which is Siansa's amber.
 */
const val DEFAULT_THEME_COLOURS = "SIANSA"
const val DEFAULT_THEME_SELECTION = "THEME"
const val DEFAULT_SURFACE_COLOUR = "GREY"
/** How far the boxes stand out from the background: 0 (barely) to 10; [SCHEME_BOX_LIGHT] is as the colour scheme has them. */
val BOX_LIGHT = 0..10
const val SCHEME_BOX_LIGHT = 2

/**
 * The page and the boxes as an install starts with them, until they're set. Which one it started with is kept with its
 * settings ([SettingsRepository]), so a change here is for new installs: a phone that has Siansa already keeps the look it
 * has, and a restored backup brings back the look it was made with.
 */
enum class StartColours(val pureBlack: Boolean, val boxLight: Int) {
    /** The TV app, and every phone from before there was another: grey pages when dark, the boxes as the scheme has them. */
    GREY(pureBlack = false, boxLight = SCHEME_BOX_LIGHT),
    /** A new install on a phone: black pages when dark, with boxes that barely stand out. */
    BLACK(pureBlack = true, boxLight = 0);

    companion object {
        /** The one kept as [saved]; with none kept, it's from before there was another. */
        fun of(saved: String?): StartColours = entries.firstOrNull { it.name == saved } ?: GREY
    }
}

/**
 * The accent when none was saved: "Match theme", on a fresh install and for someone who picked their colours
 * ([savedColours]) but never an accent alike.
 */
@Suppress("UNUSED_PARAMETER")
internal fun defaultSelectionFor(savedColours: String?): String = DEFAULT_THEME_SELECTION

/**
 * Home's Today's mix (issue #776). It's built from the vibe covering the hour (Mixes and vibes), and each
 * vibe has its own length, surprise and so on; a setting here that isn't null replaces the vibe's for Today's mix
 * only, so one place tunes the mix you see first, whatever vibe made it. [autoUpdate] off: the mix is made or
 * remade only when you ask (↻ on its tile), never by itself when the app opens or in the background.
 */
data class DailyMix(
    val autoUpdate: Boolean = true,
    /** Songs in the mix, or null for the vibe's own. */
    val length: Int? = null,
    /** Share from outside your usual sound, percent, or null for the vibe's own. */
    val surprise: Int? = null,
    /** Your this many most played songs stay out, or null for the vibe's own. */
    val leaveOutTopPlayed: Int? = null,
    /** Days before a song may come back, or null for the vibe's own. */
    val repeatDays: Int? = null,
) {
    fun clean(): DailyMix = copy(
        length = length?.coerceIn(LENGTHS.first(), LENGTHS.last()),
        surprise = surprise?.coerceIn(0, 100),
        leaveOutTopPlayed = leaveOutTopPlayed?.coerceIn(0, 80),
        repeatDays = repeatDays?.coerceIn(0, 30),
    )

    /** [vibe] with this mix's tuning over it, for Today's mix. */
    fun applyTo(vibe: Selector): Selector = vibe.copy(
        length = length ?: vibe.length,
        surprise = surprise ?: vibe.surprise,
        leaveOutTopPlayed = leaveOutTopPlayed ?: vibe.leaveOutTopPlayed,
        repeatDays = repeatDays ?: vibe.repeatDays,
    )

    /** Whether any tuning replaces the vibe's own. */
    val tuned: Boolean get() = length != null || surprise != null || leaveOutTopPlayed != null || repeatDays != null

    companion object {
        val LENGTHS = listOf(20, 30, 40, 60, 80)
        val LEAVE_OUT = listOf(0, 20, 50, 80)
        val REPEAT_DAYS = listOf(0, 1, 3, 7, 14)
    }
}

data class AppSettings(
    /** Where the music comes from (issue #113); the server fields below are its address and login. */
    val sourceKind: SourceKind = SourceKind.OPENSUBSONIC,
    val navidromeUrl: String = "",
    val navidromeUser: String = "",
    val navidromePassword: String = "",
    /**
     * An OpenSubsonic API key (issue #493), instead of the username and password: with one, requests send `apiKey`
     * and no `u`/`t`/`s`, once the server lists `apiKeyAuthentication`. Kept encrypted, like the password.
     */
    val navidromeApiKey: String = "",
    /**
     * Jellyfin's token for this phone from a Quick Connect sign-in, instead of the username and password; its own
     * field, so an OpenSubsonic key left over from another kind of server is never taken for one. Kept encrypted.
     */
    val jellyfinToken: String = "",
    val proxyUser: String = "",
    val proxyPassword: String = "",
    val audioMuseUrl: String = "",
    val audioMuseToken: String = "",
    val audioMuseUser: String = "",
    val audioMusePassword: String = "",
    /**
     * Which of AudioMuse's media servers is this one (AudioMuse 3 can serve several: Navidrome, Emby…), by the name
     * it has in AudioMuse; empty for AudioMuse's default server.
     */
    val audioMuseServer: String = "",
    /**
     * Siansa Beats (Siansa Dev): the service that measures each song's loudness, fades, key and beat
     * grid and hears the genres, asked directly at its address with its API key (or password). Empty: those come from
     * the Siansa Beats (dev) plugin on AudioMuse when it's there, the songs' tags otherwise.
     */
    val beatsUrl: String = "",
    val beatsKey: String = "",
    /** The AI service that writes mix titles and sound searches, its key and model (issue #665: was OpenRouter only). */
    val aiProvider: AiProvider = AiProvider.OPENROUTER,
    val aiKey: String = "",
    val aiModel: String = DEFAULT_MODEL,
    /** The address of an AI service on your network or another one ([AiProvider.ownAddress]). */
    val aiAddress: String = "",
    /** The Audiobookshelf server (issue #521): one login for the whole app, like AudioMuse. Empty: no books. */
    val audiobookshelfUrl: String = "",
    val audiobookshelfToken: String = "",
    val audiobookshelfUser: String = "",
    val audiobookshelfPassword: String = "",
    /** Skipping in the book player, in seconds (issue #521): back 10, forward 30 by default; 10 to 90. */
    val bookSkipBackSec: Int = 10,
    val bookSkipForwardSec: Int = 30,
    /**
     * Fades for what the listener starts and stops (issue #1368), in ms, 0 for none: in when play is pressed and after
     * a seek or a skip of their own, out at a pause or a stop and before a seek or a skip. Never between songs that
     * follow on by themselves (gapless, a crossfade, a DJ blend).
     */
    val fadeInMs: Int = DEFAULT_FADE_IN_MS,
    val fadeOutMs: Int = DEFAULT_FADE_OUT_MS,
    /** The phone's own Smooth run in More of you (issue #1389), while this phone makes Home's mixes. */
    val phoneSmoothRun: Boolean = true,
    /** Whose artists Home's Artist radios are ([app.siansa.mix.ArtistsFrom]): yours, Siansa Beats', or both. */
    val artistRadiosFrom: String = app.siansa.mix.ArtistsFrom.BOTH.id,
    /** On this day's cards hidden in its cog, by kind ("day,last_month"). */
    val onThisDayHidden: String = "",
    /** The day of the last On this day card whose day card was opened or played: it shows no NEW. */
    val onThisDaySeen: String = "",
    /** A tap on a card on Home plays it straight away; held, it opens. Off: a tap opens it first. */
    val homeTapPlays: Boolean = false,
    /**
     * The Discover page (issue #1600): off, its chip in Your Library and its card on Search are gone and nothing is asked of any
     * outside service for it.
     */
    val discoverOn: Boolean = true,
    /** Discover's artists like the ones you play, by itself. */
    val discoverArtists: Boolean = true,
    /** Discover's parts from Deezer's catalogue, each by itself (issue #1603): thirty seconds of a song, played in the app. */
    val discoverPreviews: Boolean = true,
    /** What the artists you play put out lately that the library lacks. */
    val discoverReleases: Boolean = true,
    /** The albums you don't have by an artist you play. */
    val discoverMissing: Boolean = true,
    /**
     * The users on this phone whose music Discover leaves out of what it goes on (their ids, "2,3").
     */
    val discoverServersOff: String = "",
    val aiTitles: Boolean = true,
    /**
     * Services switched off under Settings › Services: [Service] ids. One that's off is left
     * alone and shown nowhere, as if it weren't set up, while its login stays for when it's switched back on.
     */
    val servicesOff: Set<String> = emptySet(),
    val replayGain: ReplayGainMode = ReplayGainMode.SMART,
    val preampDb: Float = 0f,
    val syncFolders: Set<String> = emptySet(),
    /** Image cache limit in MB; 0 = no limit. */
    val imageCacheMb: Int = 500,
    val animatedCovers: Boolean = animatedCoversByDefault(app.siansa.BuildConfig.TV_APP),
    /** How the glass panes look, as set in the Design lab. */
    val glassLook: GlassLook = GlassLook.Default,
    /**
     * The cover's colours, everywhere: now playing's seek bar, Play and device name (issue #970), and the Play and other
     * buttons of album, artist and playlist pages (issue #1028). Always on (docs/glass/rules.md): there is no switch.
     */
    val dynamicColours: Boolean = true,
    /** Download all covers (Settings): on any Wi-Fi, rather than only on the same local network as Navidrome. */
    val coverDownloadAnyWifi: Boolean = false,
    /** Covers only on Wi-Fi (never over a VPN or mobile data); off, on any connection (issue #299). */
    val coverDownloadWifiOnly: Boolean = true,
    val logging: Boolean = false,
    /**
     * Each request written in full while the log is on: its whole address, headers and answer (issue #180). Off: one short line a request, covers counted.
     */
    val logFullRequests: Boolean = false,
    /** Whether a crash is sent to the Siansa team at the next start ([app.siansa.log.Crashes]): only when switched on. */
    val sendCrashes: Boolean = false,
    /** What of the moment the vibes may use for today's mix (Vibes panel, issue #247). */
    val situation: SituationOptions = SituationOptions(),
    /** Parts of the app whose detailed log entries are left out (Settings › Help › Detail, issue #237). */
    val scrobbleNavidrome: Boolean = true,
    /** How much of a song must be heard, in percent, before it's scrobbled (issue #270). */
    val scrobblePercent: Int = 50,
    /**
     * Users on this phone whose songs aren't scrobbled (issue #356): playing music from their library, shown with
     * yours, sends nothing to Navidrome, Last.fm or ListenBrainz.
     */
    val scrobbleOffUsers: Set<Int> = emptySet(),
    /** "Scrobble to Siansa Beats": listens go to its listening history (Siansa Beats 0.29, [app.siansa.net.BeatsListens]). */
    val scrobbleBeats: Boolean = false,
    /**
     * What the app doesn't ask Siansa Beats for, switched off under its card on Connections:
     * [BeatsUse] ids. Empty: everything it can. Scrobbling and loudness keep their own settings ([scrobbleBeats],
     * [loudnessSource]), which the same card switches.
     */
    val beatsOff: Set<String> = emptySet(),
    val lastFmEnabled: Boolean = false,
    val lastFmApiKey: String = "",
    val lastFmSecret: String = "",
    val lastFmUser: String = "",
    val lastFmSession: String = "",
    val listenBrainzEnabled: Boolean = false,
    val listenBrainzUrl: String = "",
    val listenBrainzToken: String = "",
    val transcodeWifiKbps: Int = 0,
    val transcodeMobileKbps: Int = 0,
    val songCacheMb: Int = 2048,
    /** Upcoming songs loaded ahead on Wi-Fi and on mobile data (issue #254, see [app.siansa.playback.Preload]). */
    val preloadWifi: Int = 2,
    val preloadMobile: Int = 1,
    /** Downloads for offline listening wait for Wi-Fi. */
    val downloadWifiOnly: Boolean = true,
    /** Most space downloads may use, in MB; 0 = no limit. */
    val downloadLimitMb: Int = 0,
    /** Opus kbit/s for downloads, or 0 for the original file. */
    val downloadKbps: Int = 0,
    /** Downloaded songs' lyrics are saved with them, for without a connection ([app.siansa.offline.DownloadExtras]). */
    val downloadLyrics: Boolean = true,
    val homeOrder: List<HomeSection> = HomeSection.default,
    /** Home's rows as Arrange Home last left them, your cards each one of them ([HomeRow]); "" until then. */
    val homeRows: String = "",
    /** Settings › Player and Navigation (issue #346): the mini player's buttons, the bottom bar's tabs, and now playing's lyrics button. */
    val miniButtons: List<MiniButton> = MiniButton.default,
    val navTabs: List<NavTab> = NavTab.default,
    /**
     * The bottom bar's look (Settings › Design lab › Navigation): fixed along the bottom as always, or a rounded
     * bar floating over the page with the mini player above it ([NavBarStyle]).
     */
    val navBarStyle: NavBarStyle = NavBarStyle.CLASSIC,
    /** The floating bar: names under its icons; off, icons only. */
    val floatingLabels: Boolean = true,
    /** The floating bar folds into the mini player while a page scrolls down, and comes back as it scrolls up. */
    val floatingFold: Boolean = true,
    /** The floating bar's mini player: swiped left for the next song, right for the one before. */
    val floatingSwipe: Boolean = true,
    /**
     * How much of the page shows through the floating bar, 0 to 100: 0 solid, higher more
     * see-through, the page behind it blurred like frosted glass (Android 12 and newer; before, see-through only).
     */
    val floatingGlass: Int = FLOATING_GLASS_DEFAULT,
    /** How see-through the classic bar is, 0 (solid) to 100. */
    val classicGlass: Int = CLASSIC_GLASS_DEFAULT,
    /** The colour of the chosen tab's name on the classic bar. */
    val classicTabName: TabNameColour = TabNameColour.THEME,
    /** The floating bar's mini player's size, 0 (slim) to 100 (as tall as the classic one). */
    val floatingMiniSize: Int = FLOATING_MINI_SIZE_DEFAULT,
    /** How much of the page shows through the floating bar's mini player, 0 (solid) to 100, blurred like the bar's. */
    val floatingMiniGlass: Int = 0,
    /** Home's menu, top to bottom (issue #872). */
    val homeMenu: List<HomeMenuItem> = HomeMenuItem.default,
    /** How many shortcuts Home shows at its top, 2 to 8 (issue #934). */
    val homeShortcuts: Int = 8,
    /** What fills Shortcuts after what's pinned ([ShortcutFill]). */
    val shortcutsFill: String = ShortcutFill.RECENT.id,
    /** About this song says how the song is playing: original, converted, downloaded or cached (issue #1038). */
    val nowPlayingStreamInfo: Boolean = true,
    /** Star ratings on Now Playing, and where they show (issue #1043). */
    val stars: StarRatings = StarRatings(),
    /** Sliding from now playing's play button, and what each way does (issue #919). */
    val playSlides: app.siansa.ui.PlaySlides = app.siansa.ui.PlaySlides(),
    /** The DJ mix bar's places, left to right (issue #1033): Style › DJ Mix Bar puts them in order. */
    val djBarOrder: List<app.siansa.ui.DjBarSpot> = app.siansa.ui.DjBarSpot.default,
    val topBar: TopBarStyle = TopBarStyle.CLEAR,
    val homeHidden: Set<HomeSection> = emptySet(),
    /** Home's rows in another look than their own (issue #655); a row not in it looks as it is. */
    val homeLooks: Map<HomeSection, HomeLook> = emptyMap(),
    /** How many tiles a row shown as [HomeLook.GRID] has (2 to 8); not in it: 8. */
    val homeGridSizes: Map<HomeSection, Int> = emptyMap(),
    /** How many cards a row that's swiped has at most, where it was changed; the others come as [HomeLook.mostOf]. */
    val homeMost: Map<HomeSection, Int> = emptyMap(),
    /** Home's sections shown without their title (issue #961). */
    val homeUntitled: Set<HomeSection> = emptySet(),
    /** Shortcuts as its own tiles comes without a title, so there it's this that shows one ([homeRow]). */
    val shortcutsTitled: Boolean = false,
    // The rows whose cards don't show their lines: what's in a mix, an album's artist.
    val homeNoLines: Set<HomeSection> = emptySet(),
    /** Rows shown as a carousel with each mix's name and details on its cover, not under the row. */
    val homeCarouselOnCover: Set<HomeSection> = emptySet(),
    /** Where each row's cards show their names; see [cardNames]. */
    val homeNames: Map<HomeSection, CardNames> = emptyMap(),
    /** Rows saved as the compact carousel or as compact tiles, before there were two sizes: none once they're read ([withCardTypesNow]). */
    val homeCarouselCompact: Set<HomeSection> = emptySet(),
    /** Rows whose tiles are small. */
    val homeCarouselSmall: Set<HomeSection> = emptySet(),
    /** Where every card on Home takes its colour from, and how strong it is: 0, dark with a touch of colour, to 100, the most. */
    val homeColour: PictureColours = PictureColours.COVERS,
    val homeIntensity: Int = HOME_INTENSITY_MAX,
    /** The columns and rows of each row shown as a cover grid (#1263); a row not in it has [CoverGridSize.DEFAULT]. */
    val homeCoverGrids: Map<HomeSection, CoverGridSize> = emptyMap(),
    /** Each row's way of laying out its look ([LookVariant]): shortcut tiles, featured, hero. */
    val homeVariants: Map<HomeSection, LookVariant> = emptyMap(),
    /** How each row's card pictures show; a row not in it is [PictureStyle.AUTO]. */
    val homePictures: Map<HomeSection, PictureStyle> = emptyMap(),
    /** The rows with a colour of their own; a row not in it follows [homeColour]. Shortcuts come with one: none. */
    val homeRowColours: Map<HomeSection, PictureColours> = ROWS_AS_THEY_COME,
    /** The gap between Home's sections (#554), as a step of the spacing scale: 0 tight … 4 airy. 2 is the default. */
    val homeGap: Int = HOME_GAP_DEFAULT,
    /** Your listening's card on Home (issue #1347): the time it's set to ([app.siansa.mix.ListenRange.id]). */
    val listenRange: String = "month",
    /** Show only music on the phone, across the whole app (issue #141). */
    val downloadedOnly: Boolean = false,
    /** The time machine lists songs that aren't in your library, marked (issue #234). */
    val timeMachineMissing: Boolean = true,
    /**
     * Now playing shows "Bad blend" during a DJ blend and for a minute after it, to mark a change that sounded wrong
     * (Settings › Help). On by default in Siansa Dev only.
     */
    val badBlendButton: Boolean = app.siansa.playback.LastBlend.onByDefault,
    /** How each kind of notice on Home shows (issue #784): pinned, automatic (the default) or off. */
    val notices: app.siansa.mix.NoticePrefs = app.siansa.mix.NoticePrefs(),
    /** Theme (issue #148): "AUTO", "LIGHT" or "DARK"; colours by name ("MONO", "OCEAN"…); pure black when dark. */
    val themeMode: String = "AUTO",
    val themeColours: String = DEFAULT_THEME_COLOURS,
    /** What this install's page and boxes started as: what [pureBlack] and [boxLight] are until they're set, and go back to. */
    val startColours: StartColours = StartColours.BLACK,
    val pureBlack: Boolean = startColours.pureBlack,
    /** The seed for "Your colour" (issue #148, step 2), as ARGB. */
    val themeSeed: Int = DEFAULT_THEME_SEED,
    /**
     * This login's picture (Settings › the picture at the top): a colour by name (blank: Siansa's gradient), up to two
     * letters (blank: the first letter of the user name), and a photo as a small round-cropped JPEG in base64 (blank:
     * none, the letters show). Kept with this login's other settings, so each login has its own.
     */
    val pictureColour: String = "",
    val pictureLetters: String = "",
    val picturePhoto: String = "",
    /** The accent colour, by name ("AMBER", "THEME"…), issues #313, #728. */
    val themeSelection: String = DEFAULT_THEME_SELECTION,
    /** Pages, cards, sheets and menus, by name ("GREY", "WARM", "COOL", "THEME"), issue #761. */
    val surfaceColour: String = DEFAULT_SURFACE_COLOUR,
    /**
     * The theme's other parts: the boxes' colour by
     * name ("MATCH", "GREY", "WARM", "COOL", "ACCENT"), how far they stand out from the background (0 to 10), whether
     * each has a thin outline, how strong the text is ("SOFT", "NORMAL", "STRONG"), and the colour of what's set now
     * ("FROST", "ACCENT", "GREY"). The defaults are the look before these could be set, but for how far the boxes stand
     * out, which goes by [startColours].
     */
    val boxColour: String = "MATCH",
    val boxLight: Int = startColours.boxLight,
    val boxOutline: Boolean = false,
    val textStrength: String = "NORMAL",
    val valueColour: String = "FROST",
    /** The colour of normal icons (issue #1729): "SOFT" (the hints' grey), "TEXT" or "ACCENT". */
    val iconShade: String = "SOFT",
    /** The colour of each kind of notice, Tip, Done, Warning and Problem in that order (issue #1731); "": their own. */
    val noticeColours: String = "",
    /** The colour picked for each kind of Home's notices' icon (issue #1733); a kind that isn't here is Auto. */
    val noticeIconColours: app.siansa.mix.NoticeIconColours = app.siansa.mix.NoticeIconColours(),
    /** Where song loudness and fade shapes come from (issue #60): ReplayGain tags, or the Siansa plugin. */
    val loudnessSource: LoudnessSource = LoudnessSource.TAGS,
    /** The loudness, in LUFS, that measured levelling brings songs towards. */
    val loudnessTarget: Int = DEFAULT_LOUDNESS_TARGET,
    val crossfade: CrossfadeMode = CrossfadeMode.OFF,
    /**
     * Untouched playback: each song goes straight to the phone's output at its own sample rate and
     * bit depth, past Siansa's mixer and equaliser. Nothing can be blended then: crossfades and DJ blends are off.
     */
    val untouchedPlayback: Boolean = false,
    /**
     * Untouched playback set aside while a DJ mix plays (issue #1345). Never saved: the switch stays on, and a restart starts untouched again.
     */
    val untouchedPaused: Boolean = false,
    /** How far a song radio may wander from its first song (issue #256). */
    val radioDrift: RadioDrift = RadioDrift.SOME,
    /** What plays when the queue is about to end (issue #337): nothing, songs like the last one, or a DJ-ordered set. */
    val continuousPlay: ContinuousMode = ContinuousMode.OFF,
    /** How many calm songs the wind down queues when it's switched on without a sleep timer (issue #330). */
    val windDownSongs: Int = DEFAULT_WIND_DOWN_SONGS,
    /** The crossfade length; in smart mode, the longest a fade may be. */
    val crossfadeSeconds: Int = DEFAULT_CROSSFADE_SECONDS,
    /** How many bars a beat-matched blend aims at, apart from the crossfade length (issue #759). */
    val blendBars: Int = DEFAULT_BLEND_BARS,
    /**
     * Smart blends ask the AI set up on Siansa Beats which of the ways that fit about as well sounds most natural
     * (issue #1522). Off by default; without an answer in time the app's own first choice plays.
     */
    val aiBlendPicks: Boolean = false,
    /** The shape of a DJ mix (issue #649): what the energy does over the next songs. */
    val mixShape: MixShape = DEFAULT_MIX_SHAPE,
    /** How far a DJ mix may stray from the last song, 0 (close neighbours only) to 100 (adventurous). */
    val mixSurprise: Int = DEFAULT_MIX_SURPRISE,
    /** Home's Today's mix (issue #776): whether it's made by itself, and tuning over the vibe's own. */
    val dailyMix: DailyMix = DailyMix(),
    /** The TV app's audio passthrough (issue #860): Dolby and DTS music sent unchanged to the receiver. Phones ignore it. */
    val audioPassthrough: app.siansa.playback.PassthroughMode = app.siansa.playback.PassthroughMode.OFF,
    /** How much louder the receiver plays Dolby Digital Plus songs sent to it, in dB (issue #930); 0 is off. TV app only. */
    val dolbyLouderDb: Int = 0,
) {
    /** Whether songs go straight to the phone's output right now: Untouched playback on, and not set aside for a DJ mix. */
    val untouchedNow: Boolean get() = untouchedPlayback && !untouchedPaused

    val lastFmReady: Boolean get() = lastFmEnabled && lastFmApiKey.isNotBlank() && lastFmSecret.isNotBlank() && lastFmSession.isNotBlank()
    val listenBrainzReady: Boolean get() = listenBrainzEnabled && listenBrainzToken.isNotBlank()

    /**
     * The login AudioMuse uses to find whose play counts make "Your sound": the Navidrome one. With Emby (issue
     * #113) none is sent, and AudioMuse reads the plays of the Emby user it's set up with.
     */
    val fingerprintUser: String get() = if (sourceKind == SourceKind.OPENSUBSONIC) navidromeUser else ""
    val fingerprintPassword: String get() = if (sourceKind == SourceKind.OPENSUBSONIC) navidromePassword else ""

    val navidromeReady: Boolean
        get() = navidromeUrl.isNotBlank() && (hasApiKey || hasQuickConnect || navidromeUser.isNotBlank() && navidromePassword.isNotBlank())

    /**
     * Whether there's somewhere for Siansa to play from: a music server, or Audiobookshelf alone. Until there is, the
     * phone shows only its setup ([app.siansa.ui.SiansaRoot]).
     */
    val hasServer: Boolean get() = navidromeReady || booksSetUp

    /** An API key for an OpenSubsonic server (issue #493); Emby and Jellyfin have their own login. */
    val hasApiKey: Boolean get() = sourceKind == SourceKind.OPENSUBSONIC && navidromeApiKey.isNotBlank()

    /** A Jellyfin sign-in by Quick Connect: the token Jellyfin gave this phone ([jellyfinToken]), with no password. */
    val hasQuickConnect: Boolean get() = sourceKind == SourceKind.JELLYFIN && jellyfinToken.isNotBlank()
    val audioMuseReady: Boolean
        get() = audioMuseUrl.isNotBlank() && Service.AUDIOMUSE.id !in servicesOff
    /** Siansa Beats is set up: the app asks it directly, and not the plugin. */
    val beatsReady: Boolean
        get() = beatsUrl.isNotBlank() && Service.BEATS.id !in servicesOff
    val aiReady: Boolean
        get() = aiTitles && Service.AI.id !in servicesOff && aiModel.isNotBlank() && (aiKey.isNotBlank() || !aiProvider.needsKey) &&
            aiCompletionsUrl(aiProvider, aiAddress) != null
    /** AudioMuse's login is there, whether or not the service is switched on. */
    val audioMuseSetUp: Boolean get() = audioMuseUrl.isNotBlank()
    val beatsSetUp: Boolean get() = beatsUrl.isNotBlank()
    /** Siansa Beats is set up and asked for [use] ([BeatsUse]): not switched off under its card. */
    fun beatsFor(use: String): Boolean = beatsReady && use !in beatsOff
    /** Songs like a song, the search by words, blends and "Your sound" are asked of Siansa Beats (when it has them). */
    val beatsSoundReady: Boolean get() = beatsFor(BeatsUse.SOUND)
    val aiSetUp: Boolean get() = aiModel.isNotBlank() && (aiKey.isNotBlank() || !aiProvider.needsKey) && aiCompletionsUrl(aiProvider, aiAddress) != null
    val booksSetUp: Boolean get() = audiobookshelfUrl.isNotBlank() && (audiobookshelfToken.isNotBlank() || (audiobookshelfUser.isNotBlank() && audiobookshelfPassword.isNotBlank()))
    /**
     * These settings with the Connections page's fields taken from [page]: the music server, its proxy login,
     * AudioMuse, the AI service and Audiobookshelf. Everything else keeps its value here.
     */
    fun withConnectionsFrom(page: AppSettings, kind: SourceKind = sourceKind): AppSettings = copy(
        sourceKind = kind,
        navidromeUrl = page.navidromeUrl, navidromeUser = page.navidromeUser, navidromePassword = page.navidromePassword,
        navidromeApiKey = page.navidromeApiKey, jellyfinToken = page.jellyfinToken,
        proxyUser = page.proxyUser, proxyPassword = page.proxyPassword,
        audioMuseUrl = page.audioMuseUrl, audioMuseToken = page.audioMuseToken,
        audioMuseUser = page.audioMuseUser, audioMusePassword = page.audioMusePassword, audioMuseServer = page.audioMuseServer,
        beatsUrl = page.beatsUrl, beatsKey = page.beatsKey,
        aiProvider = page.aiProvider, aiKey = page.aiKey, aiModel = page.aiModel, aiAddress = page.aiAddress, aiTitles = page.aiTitles,
        audiobookshelfUrl = page.audiobookshelfUrl, audiobookshelfToken = page.audiobookshelfToken,
        audiobookshelfUser = page.audiobookshelfUser, audiobookshelfPassword = page.audiobookshelfPassword,
    )

    /**
     * These settings with the music server's fields taken from [page] (another user's card on the Connections page,
     * issue #687): its address, login, proxy login and name in AudioMuse. Everything else, AudioMuse and AI included,
     * keeps its value here.
     */
    fun withServerFrom(page: AppSettings): AppSettings = copy(
        navidromeUrl = page.navidromeUrl, navidromeUser = page.navidromeUser, navidromePassword = page.navidromePassword,
        navidromeApiKey = page.navidromeApiKey, jellyfinToken = page.jellyfinToken,
        proxyUser = page.proxyUser, proxyPassword = page.proxyPassword, audioMuseServer = page.audioMuseServer,
    )

    /** Whether [other] has a different music server or login from these settings. */
    fun serverDiffers(other: AppSettings): Boolean = withServerFrom(other) != this

    /** Books show once an Audiobookshelf server with a login is set (issue #521). */
    val booksReady: Boolean
        get() = booksSetUp && Service.BOOKS.id !in servicesOff

    companion object {
        const val HOME_GAP_DEFAULT = 2
        const val HOME_GAP_MAX = 4
        const val HOME_INTENSITY_MAX = 100

        /** The skips the book player offers, in seconds (issue #521). */
        val BOOK_SKIP_CHOICES = listOf(10, 15, 30, 45, 60, 90)

        /** How long a fade can be, in ms, on its slider (issue #1368); 0 is off. */
        val FADE_MS = 0..600
        /** A fade's slider moves in steps this long. */
        const val FADE_STEP_MS = 25
        const val DEFAULT_FADE_IN_MS = 250
        const val DEFAULT_FADE_OUT_MS = 150
        const val DEFAULT_MODEL = "google/gemini-2.5-flash"
        /** Close to what ReplayGain tags aim for, so switching where loudness comes from doesn't change the overall level. */
        const val DEFAULT_LOUDNESS_TARGET = -18
        const val DEFAULT_CROSSFADE_SECONDS = 6
        /**
         * A mix stays where it is by default: Steady vibes with no surprises (it was 20 % since
         * issue #649). Each new song radio starts from it again ([SettingsRepository.resetMixShape]).
         */
        const val DEFAULT_MIX_SURPRISE = 0
        val DEFAULT_MIX_SHAPE = MixShape.STEADY
        /** Up to 30 s for long, slow fades (issue #759; it was 12). Beat-matched blends have their own length in bars. */
        val CROSSFADE_SECONDS = 1..30
        /** A beat-matched blend's length: 8 bars is about 15 s at 128 BPM (issue #759). */
        const val DEFAULT_BLEND_BARS = 8
        val BLEND_BAR_CHOICES = listOf(4, 8, 16)
        const val DEFAULT_WIND_DOWN_SONGS = 20
        val WIND_DOWN_CHOICES = listOf(10, 20, 30)
    }
}

/** A server address split into a clean base URL and any login written into it (user:pass@host). */
data class ServerAddress(val url: String, val user: String?, val password: String?)

class AddressException(message: String) : Exception(message)

/**
 * Accepts what people paste: no scheme, a login in the address, a trailing slash,
 * or Navidrome's web address (…/app/#/album/…). Throws [AddressException] with a readable reason.
 */
fun parseAddress(raw: String): ServerAddress {
    var text = raw.trim()
    if (text.isEmpty()) return ServerAddress("", null, null)
    if (!text.startsWith("http://", true) && !text.startsWith("https://", true)) text = "http://$text"
    val schemeEnd = text.indexOf("://") + 3
    val scheme = text.substring(0, schemeEnd).lowercase()
    var rest = text.substring(schemeEnd).substringBefore('#').substringBefore('?')

    // A login sits before the last '@' of the host part, so passwords may contain ':' '/' or '@'.
    var user: String? = null
    var password: String? = null
    val at = rest.lastIndexOf('@')
    if (at >= 0) {
        val credentials = rest.substring(0, at)
        rest = rest.substring(at + 1)
        val colon = credentials.indexOf(':')
        user = decode(if (colon >= 0) credentials.substring(0, colon) else credentials)
        password = if (colon >= 0) decode(credentials.substring(colon + 1)) else ""
    }

    var path = rest.substringAfter('/', "").trimEnd('/')
    val host = rest.substringBefore('/')
    if (path == "app" || path.endsWith("/app")) path = path.removeSuffix("app").trimEnd('/')
    val url = scheme + host + if (path.isNotEmpty()) "/$path" else ""

    val parsed = url.toHttpUrlOrNull()
        ?: throw AddressException(
            "\"$host\" isn't a valid server address. Use the form 192.168.1.10:4533, with the port as a number."
        )
    if (parsed.host.isBlank()) throw AddressException("The address is missing a server name or IP")
    return ServerAddress(url, user?.takeIf { it.isNotEmpty() }, password)
}

private fun decode(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

/** The store for AudioMuse, the AI service and Audiobookshelf, shared by every user and server (issue #416). */
private const val CONNECTIONS = "connections"
private const val SEEDED = "seeded"
/** Where a row's colours were kept before there was one Colour ([SettingsRepository]). */
private val COLOURS_BEFORE = listOf("home_card_look", "home_card_looks", "listen_colour", "on_this_day_mood", "on_this_day_picture")
/** Where On this day's look was kept before its cog was every row's ([SettingsRepository]). */
private val MEMORIES_BEFORE = listOf("on_this_day_style", "on_this_day_of", "on_this_day_artists", "on_this_day_play")
private const val START_COLOURS = "start_colours"
private const val PORTAL_ROWS = "home_portal_rows"
private const val SHORTCUTS_PLAIN = "home_shortcuts_plain"
/** The rows that come with a colour of their own: Shortcuts, without one. */
internal val ROWS_AS_THEY_COME: Map<HomeSection, PictureColours> = mapOf(HomeSection.QUICK to PictureColours.NONE)
private const val PORTAL_DAILY = "home_portal_daily"
private val CONNECTION_STRINGS = listOf("am_url", "am_token", "am_user", "am_pass", "am_server", "or_key", "or_model", "abs_url", "abs_token", "abs_user", "abs_pass")
// Siansa Beats' address and key (beats_url, beats_key) are only ever in the shared store: they came after #416.

/** One user's settings: by default the user in use, or another user's (to show their music too). */
class SettingsRepository(context: Context, user: Int = Users.active) {
    private val prefs = context.getSharedPreferences(UserFiles.scoped("settings", user), Context.MODE_PRIVATE)

    /**
     * AudioMuse and the AI service are the same for every user and every music server (issue #416): they live in one
     * store, whatever Navidrome or Emby account is in use. The first time, they're taken from this user's own settings.
     */
    private val shared = context.getSharedPreferences(CONNECTIONS, Context.MODE_PRIVATE).also { store ->
        if (!store.contains(SEEDED) && (prefs.getString("am_url", "").orEmpty().isNotBlank() || prefs.getString("or_key", "").orEmpty().isNotBlank())) {
            val edit = store.edit().putBoolean(SEEDED, true)
            for (key in CONNECTION_STRINGS) prefs.getString(key, null)?.let { edit.putString(key, it) }
            edit.apply()
        }
    }
    private val _state = MutableStateFlow(load().let(::portalRowsOnce).let(::cardTypesNow).let(::rowColoursNow).let(::memoriesNow).let(::shortcutsPlainOnce))
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    /**
     * The Portal's rows leave Home once ([HomeSection.withPortalRows]): its parts start hidden. Noted in the settings,
     * so a row pinned back stays.
     */
    private fun portalRowsOnce(read: AppSettings): AppSettings {
        if (prefs.getBoolean(PORTAL_ROWS, false)) return read
        val hidden = HomeSection.withPortalRows(read.homeHidden)
        prefs.edit().putBoolean(PORTAL_ROWS, true).putString("home_hidden", HomeSection.formatHidden(hidden)).apply()
        return read.copy(homeHidden = hidden)
    }

    /**
     * Each row's card type, layout and size as Home has them now ([HomeCard]), kept that way: a type, layout or size
     * there is no more is saved as the nearest one. Asked every time the settings are read, as a backup from before can
     * bring one back; there's nothing to change once it's done.
     */
    private fun cardTypesNow(read: AppSettings): AppSettings {
        val now = read.withCardTypesNow()
        if (now == read) return read
        prefs.edit().putString("home_looks", HomeLook.format(now.homeLooks)).putString("home_variants", LookVariant.format(now.homeVariants))
            .putString("home_carousel_compact", HomeSection.formatHidden(now.homeCarouselCompact))
            .putString("home_carousel_small", HomeSection.formatHidden(now.homeCarouselSmall)).apply()
        val changed = HomeSection.entries.filter { read.homeLooks[it] != now.homeLooks[it] || read.homeVariants[it] != now.homeVariants[it] || read.carouselSize(it) != now.carouselSize(it) }
        AppLog.i("Home", "Card types from before as they are now: " + changed.joinToString { "${it.id} ${read.homeLooks[it]?.id ?: "as it came"} to ${now.homeLooks[it]?.id ?: "as it comes"}" })
        return now
    }

    /**
     * Shortcuts come without a colour ([PictureColours.NONE]): boxes in the theme's own. Given once to a row that has no
     * colour of its own, and noted, so one set back to As Home stays so.
     */
    private fun shortcutsPlainOnce(read: AppSettings): AppSettings {
        if (prefs.getBoolean(SHORTCUTS_PLAIN, false)) return read
        val rows = if (HomeSection.QUICK in read.homeRowColours) read.homeRowColours else read.homeRowColours + ROWS_AS_THEY_COME
        prefs.edit().putBoolean(SHORTCUTS_PLAIN, true).putString("home_picture_colours", PictureColours.format(rows)).apply()
        return read.copy(homeRowColours = rows)
    }

    /**
     * One Colour for each row, or none of its own ([PictureColours.fromBefore]): the card colours, Your listening's own and
     * On this day's Colour by mood from before are read once and let go. Asked every time the settings are read, as a
     * backup from before can bring them back.
     */
    private fun rowColoursNow(read: AppSettings): AppSettings {
        val before = COLOURS_BEFORE.filter { prefs.contains(it) }
        if (before.isEmpty()) return read
        val rows = PictureColours.fromBefore(read.homeRowColours, prefs.getString("home_card_looks", null))
        prefs.edit().putString("home_picture_colours", PictureColours.format(rows)).also { edit -> before.forEach { edit.remove(it) } }.apply()
        AppLog.i("Home", "Card colours from before as they are now: " + rows.entries.joinToString { "${it.key.id} ${it.value.id}" }.ifEmpty { "every row as Home" })
        return read.copy(homeRowColours = rows)
    }

    /**
     * On this day's cog is every row's: its style is its card type, whose pictures it showed its Pictures, and Wide's Play
     * button that type's layout. Read once and let go, as [rowColoursNow]'s are.
     */
    private fun memoriesNow(read: AppSettings): AppSettings {
        val before = MEMORIES_BEFORE.filter { prefs.contains(it) }
        if (before.isEmpty()) return read
        val row = HomeSection.ON_THIS_DAY
        // Prints was Spotlight's name before, and Both, there for an afternoon, the artists.
        val look = when (prefs.getString("on_this_day_style", null)) { "spotlight", "prints" -> HomeLook.SPOTLIGHT; "wide" -> HomeLook.WIDE; else -> null }
        val picture = when (prefs.getString("on_this_day_of", null) ?: if (prefs.getBoolean("on_this_day_artists", false)) "artists" else "albums") {
            "artists", "both" -> PictureStyle.ARTISTS
            "colour" -> PictureStyle.PLAIN
            else -> null
        }
        val variant = LookVariant.NO_PLAY.takeIf { !prefs.getBoolean("on_this_day_play", true) }
        val now = read.copy(
            homeLooks = read.homeLooks + listOfNotNull(look?.let { row to it }),
            homePictures = read.homePictures + listOfNotNull(picture?.let { row to it }),
            homeVariants = read.homeVariants + listOfNotNull(variant?.let { row to it }),
        )
        prefs.edit().putString("home_looks", HomeLook.format(now.homeLooks)).putString("home_pictures", PictureStyle.format(now.homePictures))
            .putString("home_variants", LookVariant.format(now.homeVariants)).also { edit -> before.forEach { edit.remove(it) } }.apply()
        AppLog.i("Home", "On this day's look from before as it is now: " + listOfNotNull(look?.label ?: "Stories", picture?.label, variant?.label).joinToString(", "))
        return now
    }

    /**
     * Siansa Beats' daily mixes leave Home for the Portal ([HomeSection.DAILY]), once: the first time the phone app has
     * a Siansa Beats that makes the Portal, whenever that is. Pinned back, they stay. The TV has no Portal, so it never asks this.
     */
    fun dailyMixesToPortal() {
        if (prefs.getBoolean(PORTAL_DAILY, false)) return
        prefs.edit().putBoolean(PORTAL_DAILY, true).apply()
        setHomeHidden(_state.value.homeHidden + HomeSection.DAILY)
    }

    init {
        // The Bad blend button's switch, where playback looks for it (it notes a blend only while the button is on).
        app.siansa.playback.LastBlend.enabled = _state.value.badBlendButton
    }
    val current: AppSettings get() = _state.value

    private fun secret(key: String) = SecretBox.decrypt(prefs.getString(key, "") ?: "")

    /**
     * What this install's colours started as. Settings with nothing in them yet are a new install's, or a login just
     * added: a phone's start as [StartColours.BLACK], and that's kept with them here, before anything else is.
     */
    private fun startColours(): StartColours {
        if (app.siansa.BuildConfig.TV_APP) return StartColours.GREY
        if (prefs.all.isEmpty()) prefs.edit().putString(START_COLOURS, StartColours.BLACK.name).apply()
        return StartColours.of(prefs.getString(START_COLOURS, null))
    }

    private fun load(): AppSettings = load(startColours())

    private fun load(start: StartColours): AppSettings = AppSettings(
        sourceKind = SourceKind.parse(prefs.getString("source_kind", null)),
        navidromeUrl = prefs.getString("nd_url", "") ?: "",
        navidromeUser = prefs.getString("nd_user", "") ?: "",
        navidromePassword = secret("nd_pass"),
        navidromeApiKey = secret("nd_api_key"),
        jellyfinToken = secret("jf_token"),
        proxyUser = prefs.getString("proxy_user", "") ?: "",
        proxyPassword = secret("proxy_pass"),
        audioMuseUrl = shared.getString("am_url", "") ?: "",
        audioMuseToken = SecretBox.decrypt(shared.getString("am_token", "") ?: ""),
        audioMuseUser = shared.getString("am_user", "") ?: "",
        audioMusePassword = SecretBox.decrypt(shared.getString("am_pass", "") ?: ""),
        // Which of AudioMuse's servers is this user's (beta report 810dc85c): per user, as a Navidrome user and an
        // Emby user are different servers there. The shared value from before is the fallback.
        audioMuseServer = prefs.getString("am_server", null) ?: shared.getString("am_server", "") ?: "",
        beatsUrl = shared.getString("beats_url", "") ?: "",
        beatsKey = SecretBox.decrypt(shared.getString("beats_key", "") ?: ""),
        aiKey = SecretBox.decrypt(shared.getString("or_key", "") ?: ""),
        aiModel = shared.getString("or_model", AppSettings.DEFAULT_MODEL) ?: AppSettings.DEFAULT_MODEL,
        aiProvider = AiProvider.parse(shared.getString("ai_provider", null)),
        aiAddress = shared.getString("ai_address", "") ?: "",
        audiobookshelfUrl = shared.getString("abs_url", "") ?: "",
        audiobookshelfToken = SecretBox.decrypt(shared.getString("abs_token", "") ?: ""),
        audiobookshelfUser = shared.getString("abs_user", "") ?: "",
        audiobookshelfPassword = SecretBox.decrypt(shared.getString("abs_pass", "") ?: ""),
        bookSkipBackSec = prefs.getInt("book_skip_back", 10),
        bookSkipForwardSec = prefs.getInt("book_skip_fwd", 30),
        fadeInMs = fadeChoice(prefs.getInt("fade_in_ms", AppSettings.DEFAULT_FADE_IN_MS)),
        fadeOutMs = fadeChoice(prefs.getInt("fade_out_ms", AppSettings.DEFAULT_FADE_OUT_MS)),
        phoneSmoothRun = prefs.getBoolean("phone_smooth_run", true),
        artistRadiosFrom = prefs.getString("artist_radios_from", null) ?: app.siansa.mix.ArtistsFrom.BOTH.id,
        onThisDayHidden = prefs.getString("on_this_day_hidden", null).orEmpty(),
        onThisDaySeen = prefs.getString("on_this_day_seen", null) ?: "",
        homeTapPlays = prefs.getBoolean("home_tap_plays", false),
        discoverOn = prefs.getBoolean("discover_on", true),
        discoverArtists = prefs.getBoolean("discover_artists", true),
        discoverPreviews = prefs.getBoolean("discover_previews", true),
        discoverReleases = prefs.getBoolean("discover_releases", true),
        discoverMissing = prefs.getBoolean("discover_missing", true),
        discoverServersOff = prefs.getString("discover_servers_off", null).orEmpty(),
        aiTitles = prefs.getBoolean("ai_titles", true),
        // Smart as it comes; a mode chosen before stays.
        replayGain = runCatching { ReplayGainMode.valueOf(prefs.getString("rg", "SMART") ?: "SMART") }
            .getOrDefault(ReplayGainMode.SMART),
        preampDb = prefs.getFloat("preamp", 0f),
        syncFolders = prefs.getStringSet("sync_folders", emptySet())?.toSet() ?: emptySet(),
        imageCacheMb = prefs.getInt("image_cache_mb", 500),
        // Off from the start on the TV app (issue #945): an animation costs a TV more than it gives.
        animatedCovers = prefs.getBoolean("animated_covers", animatedCoversByDefault(app.siansa.BuildConfig.TV_APP)),
        glassLook = GlassLook.parse(prefs.getString("glass_look", null)),
        coverDownloadAnyWifi = prefs.getBoolean("cover_download_any_wifi", false),
        coverDownloadWifiOnly = prefs.getBoolean("cover_download_wifi_only", true),
        // On in the TV app until switched off (issue #860): a TV is hard to repeat a problem on, so the log is
        // already there when Report a problem is used. It stays on the TV unless reported.
        logging = prefs.getBoolean("logging", app.siansa.BuildConfig.TV_APP),
        logFullRequests = prefs.getBoolean("log_full_requests", false),
        sendCrashes = prefs.getBoolean("send_crashes", false),
        situation = SituationOptions(
            weather = prefs.getBoolean("situation_weather", false),
            movement = prefs.getBoolean("situation_movement", false),
            light = prefs.getBoolean("situation_light", false),
            charging = prefs.getBoolean("situation_charging", false),
            device = prefs.getBoolean("situation_device", true),
        ),
        scrobbleNavidrome = prefs.getBoolean("scrobble_nd", true),
        scrobblePercent = prefs.getInt("scrobble_pct", 50),
        scrobbleOffUsers = prefs.getString("scrobble_off_users", null).orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }.toSet(),
        scrobbleBeats = prefs.getBoolean("scrobble_beats", false),
        beatsOff = prefs.getString("beats_off", "").orEmpty().split(",").filter { it.isNotBlank() }.toSet(),
        lastFmEnabled = prefs.getBoolean("lfm_on", false),
        servicesOff = prefs.getString("services_off", "").orEmpty().split(",").filter { it.isNotBlank() }.toSet(),
        lastFmApiKey = prefs.getString("lfm_key", "") ?: "",
        lastFmSecret = secret("lfm_secret"),
        lastFmUser = prefs.getString("lfm_user", "") ?: "",
        lastFmSession = secret("lfm_session"),
        listenBrainzEnabled = prefs.getBoolean("lb_on", false),
        listenBrainzUrl = prefs.getString("lb_url", "") ?: "",
        listenBrainzToken = secret("lb_token"),
        transcodeWifiKbps = prefs.getInt("tc_wifi", 0),
        transcodeMobileKbps = prefs.getInt("tc_mobile", 0),
        songCacheMb = prefs.getInt("song_cache_mb", 2048),
        preloadWifi = prefs.getInt("preload_wifi", 2),
        preloadMobile = prefs.getInt("preload_mobile", 1),
        downloadWifiOnly = prefs.getBoolean("download_wifi_only", true),
        downloadLimitMb = prefs.getInt("download_limit_mb", 0),
        downloadKbps = prefs.getInt("download_kbps", 0),
        downloadLyrics = prefs.getBoolean("download_lyrics", true),
        homeOrder = HomeSection.parse(prefs.getString("home_order", null)),
        homeRows = prefs.getString("home_rows", null).orEmpty(),
        miniButtons = MiniButton.parse(prefs.getString("mini_buttons", null)),
        navTabs = NavTab.parse(prefs.getString("nav_tabs", null)),
        navBarStyle = NavBarStyle.of(prefs.getString("nav_bar_style", null)),
        floatingLabels = prefs.getBoolean("floating_labels", true),
        floatingFold = prefs.getBoolean("floating_fold", true),
        floatingSwipe = prefs.getBoolean("floating_swipe", true),
        floatingGlass = prefs.getInt("floating_glass", FLOATING_GLASS_DEFAULT).coerceIn(0, 100),
        classicGlass = prefs.getInt("classic_glass", CLASSIC_GLASS_DEFAULT).coerceIn(0, 100),
        classicTabName = TabNameColour.of(prefs.getString("classic_tab_name", null)),
        floatingMiniSize = prefs.getInt("floating_mini_size", FLOATING_MINI_SIZE_DEFAULT).coerceIn(0, 100),
        floatingMiniGlass = prefs.getInt("floating_mini_glass", 0).coerceIn(0, 100),
        homeMenu = HomeMenuItem.parse(prefs.getString("home_menu", null)),
        homeShortcuts = prefs.getInt("home_shortcuts", 8).coerceIn(2, 8),
        shortcutsFill = ShortcutFill.of(prefs.getString("shortcuts_fill", null)).id,
        nowPlayingStreamInfo = prefs.getBoolean("now_playing_stream_info", true),
        stars = StarRatings(
            on = prefs.getBoolean("star_ratings", false),
            underTitle = prefs.getBoolean("stars_under_title", false),
            inAbout = prefs.getBoolean("stars_in_about", true),
        ),
        playSlides = app.siansa.ui.PlaySlides.parse(prefs.getString("play_slides", null)),
        djBarOrder = app.siansa.ui.DjBarSpot.parse(prefs.getString("dj_bar_order", null)),
        topBar = TopBarStyle.parse(prefs.getString("top_bar", null)),
        homeHidden = HomeSection.parseHidden(prefs.getString("home_hidden", null)),
        homeLooks = HomeLook.parse(prefs.getString("home_looks", null)),
        homeColour = PictureColours.of(prefs.getString("home_colour", null)),
        homeIntensity = prefs.getInt("home_intensity", AppSettings.HOME_INTENSITY_MAX).coerceIn(0, AppSettings.HOME_INTENSITY_MAX),
        homeCoverGrids = CoverGridSize.parse(prefs.getString("home_cover_grid_sizes", null)),
        homeVariants = LookVariant.parse(prefs.getString("home_variants", null)),
        homePictures = PictureStyle.parse(prefs.getString("home_pictures", null)),
        homeRowColours = PictureColours.parse(prefs.getString("home_picture_colours", null)),
        homeGridSizes = HomeLook.parseGridSizes(prefs.getString("home_grid_sizes", null)),
        homeMost = HomeLook.parseMost(prefs.getString("home_most", null)),
        homeUntitled = HomeSection.parseHidden(prefs.getString("home_untitled", null)),
        shortcutsTitled = prefs.getBoolean("shortcuts_titled", false),
        homeNoLines = HomeSection.parseHidden(prefs.getString("home_no_lines", null)),
        homeCarouselOnCover = HomeSection.parseHidden(prefs.getString("home_carousel_on_cover", null)),
        homeNames = CardNames.parse(prefs.getString("home_names", null)),
        homeCarouselCompact = HomeSection.parseHidden(prefs.getString("home_carousel_compact", null)),
        homeCarouselSmall = HomeSection.parseHidden(prefs.getString("home_carousel_small", null)),
        homeGap = prefs.getInt("home_gap", AppSettings.HOME_GAP_DEFAULT).coerceIn(0, AppSettings.HOME_GAP_MAX),
        listenRange = prefs.getString("listen_range", null) ?: "month",
        downloadedOnly = prefs.getBoolean("downloaded_only", false),
        timeMachineMissing = prefs.getBoolean("time_machine_missing", true),
        badBlendButton = prefs.getBoolean("bad_blend_button", app.siansa.playback.LastBlend.onByDefault),
        notices = app.siansa.mix.NoticePrefs.parse(prefs.getString("notices", null)),
        themeMode = prefs.getString("theme_mode", "AUTO") ?: "AUTO",
        themeColours = prefs.getString("theme_colours", null) ?: DEFAULT_THEME_COLOURS,
        startColours = start,
        pureBlack = prefs.getBoolean("pure_black", start.pureBlack),
        themeSeed = prefs.getInt("theme_seed", DEFAULT_THEME_SEED),
        pictureColour = prefs.getString("picture_colour", null) ?: "",
        pictureLetters = prefs.getString("picture_letters", null) ?: "",
        picturePhoto = prefs.getString("picture_photo", null) ?: "",
        themeSelection = prefs.getString("theme_selection", null) ?: defaultSelectionFor(prefs.getString("theme_colours", null)),
        surfaceColour = prefs.getString("surface_colour", null) ?: DEFAULT_SURFACE_COLOUR,
        boxColour = prefs.getString("box_colour", null) ?: "MATCH",
        boxLight = prefs.getInt("box_light", start.boxLight).coerceIn(BOX_LIGHT),
        boxOutline = prefs.getBoolean("box_outline", false),
        textStrength = prefs.getString("text_strength", null) ?: "NORMAL",
        valueColour = prefs.getString("value_colour", null) ?: "FROST",
        iconShade = prefs.getString("icon_shade", null) ?: "SOFT",
        noticeColours = prefs.getString("notice_colours", null).orEmpty(),
        noticeIconColours = app.siansa.mix.NoticeIconColours.parse(prefs.getString("notice_icon_colours", null)),
        loudnessSource = LoudnessSource.parse(prefs.getString("loudness_source", null)),
        loudnessTarget = prefs.getInt("loudness_target", AppSettings.DEFAULT_LOUDNESS_TARGET),
        crossfade = CrossfadeMode.parse(prefs.getString("crossfade", null)),
        untouchedPlayback = prefs.getBoolean("untouched_playback", false),
        aiBlendPicks = prefs.getBoolean("ai_blend_picks", false),
        radioDrift = RadioDrift.parse(prefs.getString("radio_drift", null)),
        continuousPlay = ContinuousMode.parse(prefs.getString("continuous_play", null)),
        windDownSongs = prefs.getInt("wind_down_songs", AppSettings.DEFAULT_WIND_DOWN_SONGS)
            .takeIf { it in AppSettings.WIND_DOWN_CHOICES } ?: AppSettings.DEFAULT_WIND_DOWN_SONGS,
        crossfadeSeconds = prefs.getInt("crossfade_s", AppSettings.DEFAULT_CROSSFADE_SECONDS).coerceIn(AppSettings.CROSSFADE_SECONDS),
        blendBars = prefs.getInt("blend_bars", AppSettings.DEFAULT_BLEND_BARS)
            .takeIf { it in AppSettings.BLEND_BAR_CHOICES } ?: AppSettings.DEFAULT_BLEND_BARS,
        mixShape = MixShape.parse(prefs.getString("mix_shape", null)),
        mixSurprise = prefs.getInt("mix_surprise", AppSettings.DEFAULT_MIX_SURPRISE).coerceIn(0, 100),
        // On in the TV app until switched off (issue #860): it only acts when the TV says the receiver takes the format.
        audioPassthrough = prefs.getString("audio_passthrough", null)?.let { app.siansa.playback.PassthroughMode.parse(it) }
            ?: if (app.siansa.BuildConfig.TV_APP) app.siansa.playback.PassthroughMode.DOLBY_DTS else app.siansa.playback.PassthroughMode.OFF,
        dolbyLouderDb = prefs.getInt("dolby_louder_db", 0).takeIf { it in app.siansa.playback.DolbyLevel.CHOICES } ?: 0,
        dailyMix = DailyMix(
            autoUpdate = prefs.getBoolean("daily_auto", true),
            length = prefs.getInt("daily_length", -1).takeIf { it > 0 },
            surprise = prefs.getInt("daily_surprise", -1).takeIf { it >= 0 },
            leaveOutTopPlayed = prefs.getInt("daily_leave_out", -1).takeIf { it >= 0 },
            repeatDays = prefs.getInt("daily_repeat_days", -1).takeIf { it >= 0 },
        ),
    )

    /**
     * Cleans addresses and moves a login typed into an address into its own fields:
     * Navidrome's goes to the proxy login, AudioMuse's to the AudioMuse login.
     * Throws [AddressException] when an address can't be used.
     */
    fun clean(input: AppSettings): AppSettings {
        val nd = parseAddress(input.navidromeUrl)
        val am = parseAddress(input.audioMuseUrl)
        val beats = parseAddress(input.beatsUrl)
        return input.copy(
            navidromeUrl = nd.url,
            navidromeUser = input.navidromeUser.trim(),
            navidromeApiKey = input.navidromeApiKey.trim(),
            jellyfinToken = input.jellyfinToken.trim(),
            proxyUser = nd.user ?: input.proxyUser.trim(),
            proxyPassword = nd.password ?: input.proxyPassword,
            audioMuseUrl = am.url,
            audioMuseToken = input.audioMuseToken.trim(),
            audioMuseUser = am.user ?: input.audioMuseUser.trim(),
            audioMusePassword = am.password ?: input.audioMusePassword,
            audioMuseServer = input.audioMuseServer.trim(),
            beatsUrl = beats.url,
            beatsKey = input.beatsKey.trim().ifEmpty { beats.password.orEmpty() },
            aiKey = input.aiKey.trim(),
            aiModel = input.aiModel.trim(),
            aiAddress = input.aiAddress.trim(),
            audiobookshelfUrl = parseAddress(input.audiobookshelfUrl).url,
            audiobookshelfToken = input.audiobookshelfToken.trim(),
            audiobookshelfUser = input.audiobookshelfUser.trim(),
            bookSkipBackSec = input.bookSkipBackSec.coerceIn(10, 90),
            bookSkipForwardSec = input.bookSkipForwardSec.coerceIn(10, 90),
            fadeInMs = fadeChoice(input.fadeInMs),
            fadeOutMs = fadeChoice(input.fadeOutMs),
        )
    }

    fun save(input: AppSettings) {
        val s = clean(input)
        prefs.edit()
            .putString("source_kind", s.sourceKind.name)
            .putString("nd_url", s.navidromeUrl)
            .putString("nd_user", s.navidromeUser)
            .putString("nd_pass", SecretBox.encrypt(s.navidromePassword))
            .putString("nd_api_key", SecretBox.encrypt(s.navidromeApiKey))
            .putString("jf_token", SecretBox.encrypt(s.jellyfinToken))
            .putString("proxy_user", s.proxyUser)
            .putString("proxy_pass", SecretBox.encrypt(s.proxyPassword))
            .putBoolean("ai_titles", s.aiTitles)
            .putString("rg", s.replayGain.name)
            .putFloat("preamp", s.preampDb)
            .putStringSet("sync_folders", s.syncFolders)
            .putInt("image_cache_mb", s.imageCacheMb)
            .putBoolean("logging", s.logging)
            .putBoolean("log_full_requests", s.logFullRequests)
            .putBoolean("send_crashes", s.sendCrashes)
            .putBoolean("situation_weather", s.situation.weather)
            .putBoolean("situation_movement", s.situation.movement)
            .putBoolean("situation_light", s.situation.light)
            .putBoolean("situation_charging", s.situation.charging)
            .putBoolean("situation_device", s.situation.device)
            .putBoolean("scrobble_nd", s.scrobbleNavidrome)
            .putInt("scrobble_pct", s.scrobblePercent)
            .putString("scrobble_off_users", s.scrobbleOffUsers.sorted().joinToString(","))
            .putBoolean("scrobble_beats", s.scrobbleBeats)
            .putString("beats_off", s.beatsOff.sorted().joinToString(","))
            .putBoolean("lfm_on", s.lastFmEnabled)
            .putString("services_off", s.servicesOff.sorted().joinToString(","))
            .putString("lfm_key", s.lastFmApiKey.trim())
            .putString("lfm_secret", SecretBox.encrypt(s.lastFmSecret.trim()))
            .putString("lfm_user", s.lastFmUser.trim())
            .putString("lfm_session", SecretBox.encrypt(s.lastFmSession))
            .putBoolean("lb_on", s.listenBrainzEnabled)
            .putString("lb_url", s.listenBrainzUrl.trim())
            .putString("lb_token", SecretBox.encrypt(s.listenBrainzToken.trim()))
            .putInt("tc_wifi", s.transcodeWifiKbps)
            .putInt("tc_mobile", s.transcodeMobileKbps)
            .putInt("song_cache_mb", s.songCacheMb)
            .putInt("preload_wifi", s.preloadWifi)
            .putInt("preload_mobile", s.preloadMobile)
            .putInt("wind_down_songs", s.windDownSongs)
            .apply()
        shared.edit()
            .putBoolean(SEEDED, true)
            .putString("am_url", s.audioMuseUrl)
            .putString("am_token", SecretBox.encrypt(s.audioMuseToken))
            .putString("am_user", s.audioMuseUser)
            .putString("am_pass", SecretBox.encrypt(s.audioMusePassword))
            .putString("beats_url", s.beatsUrl)
            .putString("beats_key", SecretBox.encrypt(s.beatsKey))
            .putString("or_key", SecretBox.encrypt(s.aiKey))
            .putString("or_model", s.aiModel)
            .putString("ai_provider", s.aiProvider.name)
            .putString("ai_address", s.aiAddress)
            .putString("abs_url", s.audiobookshelfUrl)
            .putString("abs_token", SecretBox.encrypt(s.audiobookshelfToken))
            .putString("abs_user", s.audiobookshelfUser)
            .putString("abs_pass", SecretBox.encrypt(s.audiobookshelfPassword))
            .apply()
        prefs.edit().putString("am_server", s.audioMuseServer)
            .putInt("book_skip_back", s.bookSkipBackSec)
            .putInt("book_skip_fwd", s.bookSkipForwardSec)
            .putInt("fade_in_ms", s.fadeInMs)
            .putInt("fade_out_ms", s.fadeOutMs)
            .putBoolean("phone_smooth_run", s.phoneSmoothRun)
            .putString("artist_radios_from", s.artistRadiosFrom)
            .putString("on_this_day_hidden", s.onThisDayHidden)
            .putString("on_this_day_seen", s.onThisDaySeen)
            .putBoolean("discover_on", s.discoverOn)
            .putBoolean("discover_artists", s.discoverArtists)
            .putBoolean("discover_previews", s.discoverPreviews)
            .putBoolean("discover_releases", s.discoverReleases)
            .putBoolean("discover_missing", s.discoverMissing)
            // Concerts' town, key and switch, from a test build that had them: not kept.
            .remove("discover_concerts").remove("concert_town").remove("tm_key").remove("concert_km")
            .putString("discover_servers_off", s.discoverServersOff)
            .putBoolean("home_tap_plays", s.homeTapPlays)
            .apply()
        _state.value = s
    }

    fun setImageCacheMb(mb: Int) {
        prefs.edit().putInt("image_cache_mb", mb).apply()
        _state.value = _state.value.copy(imageCacheMb = mb)
    }


    /** Where Download all covers may run (Settings › Storage): on Wi-Fi only, and whether any Wi-Fi counts. */
    fun setCoverDownload(
        anyWifi: Boolean = _state.value.coverDownloadAnyWifi,
        wifiOnly: Boolean = _state.value.coverDownloadWifiOnly,
    ) {
        prefs.edit().putBoolean("cover_download_any_wifi", anyWifi)
            .putBoolean("cover_download_wifi_only", wifiOnly).apply()
        _state.value = _state.value.copy(coverDownloadAnyWifi = anyWifi, coverDownloadWifiOnly = wifiOnly)
    }

    fun setDownloads(
        wifiOnly: Boolean = _state.value.downloadWifiOnly,
        limitMb: Int = _state.value.downloadLimitMb,
        kbps: Int = _state.value.downloadKbps,
    ) {
        prefs.edit().putBoolean("download_wifi_only", wifiOnly).putInt("download_limit_mb", limitMb).putInt("download_kbps", kbps).apply()
        _state.value = _state.value.copy(downloadWifiOnly = wifiOnly, downloadLimitMb = limitMb, downloadKbps = kbps)
    }

    fun setDownloadLyrics(on: Boolean) {
        prefs.edit().putBoolean("download_lyrics", on).apply()
        _state.value = _state.value.copy(downloadLyrics = on)
    }

    fun setTimeMachineMissing(on: Boolean) {
        prefs.edit().putBoolean("time_machine_missing", on).apply()
        _state.value = _state.value.copy(timeMachineMissing = on)
    }

    fun setBadBlendButton(on: Boolean) {
        prefs.edit().putBoolean("bad_blend_button", on).apply()
        _state.value = _state.value.copy(badBlendButton = on)
        app.siansa.playback.LastBlend.enabled = on
    }

    fun setNoticeMode(kind: app.siansa.mix.NoticeKind, mode: app.siansa.mix.NoticeMode) {
        val notices = _state.value.notices.with(kind, mode)
        prefs.edit().putString("notices", notices.format()).apply()
        _state.value = _state.value.copy(notices = notices)
    }

    /** A kind of notice's icon in [colour], by the colour's name; "" is Auto. */
    fun setNoticeIconColour(kind: app.siansa.mix.NoticeKind, colour: String) {
        val colours = _state.value.noticeIconColours.with(kind, colour)
        prefs.edit().putString("notice_icon_colours", colours.format()).apply()
        _state.value = _state.value.copy(noticeIconColours = colours)
    }

    /**
     * Siansa Beats' address alone, kept now (issue #1737): adding the phone asks the Siansa Beats that's kept, and a
     * fresh install's Add waited for a Save. The key and the rest of the services stay as they are.
     */
    fun setBeatsAddress(url: String) {
        shared.edit().putString("beats_url", url).apply()
        _state.value = _state.value.copy(beatsUrl = url)
    }

    /** Switches one thing the app asks Siansa Beats for ([BeatsUse]) on or off. */
    fun setBeatsUse(use: String, on: Boolean) {
        val off = if (on) _state.value.beatsOff - use else _state.value.beatsOff + use
        prefs.edit().putString("beats_off", off.sorted().joinToString(",")).apply()
        _state.value = _state.value.copy(beatsOff = off)
    }

    /** Switches a service on or off under Settings › Services: its login stays. */
    fun setServiceOn(service: Service, on: Boolean) {
        val off = if (on) _state.value.servicesOff - service.id else _state.value.servicesOff + service.id
        prefs.edit().putString("services_off", off.sorted().joinToString(",")).apply()
        _state.value = _state.value.copy(servicesOff = off)
    }

    fun setAnimatedCovers(on: Boolean) {
        prefs.edit().putBoolean("animated_covers", on).apply()
        _state.value = _state.value.copy(animatedCovers = on)
    }

    /** Keeps the Design lab's sliders; Siansa's own look is kept as nothing saved. */
    fun setGlassLook(look: GlassLook) {
        if (look == GlassLook.Default) prefs.edit().remove("glass_look").apply()
        else prefs.edit().putString("glass_look", look.format()).apply()
        _state.value = _state.value.copy(glassLook = look)
    }

    /** The TV app's audio passthrough (issue #860); applies from the next song. */
    fun setAudioPassthrough(mode: app.siansa.playback.PassthroughMode) {
        prefs.edit().putString("audio_passthrough", mode.name).apply()
        _state.value = _state.value.copy(audioPassthrough = mode)
    }

    /** How much louder the receiver plays Dolby songs (issue #930); applies straight away. */
    fun setDolbyLouder(db: Int) {
        prefs.edit().putInt("dolby_louder_db", db).apply()
        _state.value = _state.value.copy(dolbyLouderDb = db)
    }

    fun setLogging(on: Boolean) {
        prefs.edit().putBoolean("logging", on).apply()
        _state.value = _state.value.copy(logging = on)
    }

    fun setSendCrashes(on: Boolean) {
        prefs.edit().putBoolean("send_crashes", on).apply()
        _state.value = _state.value.copy(sendCrashes = on)
    }

    fun setLogFullRequests(on: Boolean) {
        prefs.edit().putBoolean("log_full_requests", on).apply()
        _state.value = _state.value.copy(logFullRequests = on)
    }

    /** What of the moment the vibes use (issue #247). */
    fun setRadioDrift(drift: RadioDrift) {
        prefs.edit().putString("radio_drift", drift.name).apply()
        _state.value = _state.value.copy(radioDrift = drift)
    }

    /** Keep playing when the queue ends (issue #337). */
    fun setContinuousPlay(mode: ContinuousMode) {
        prefs.edit().putString("continuous_play", mode.name).apply()
        _state.value = _state.value.copy(continuousPlay = mode)
    }

    fun setSituation(options: SituationOptions) {
        prefs.edit()
            .putBoolean("situation_weather", options.weather)
            .putBoolean("situation_movement", options.movement)
            .putBoolean("situation_light", options.light)
            .putBoolean("situation_charging", options.charging)
            .putBoolean("situation_device", options.device)
            .apply()
        _state.value = _state.value.copy(situation = options)
    }


    fun setMiniButtons(buttons: List<MiniButton>) {
        prefs.edit().putString("mini_buttons", MiniButton.format(buttons)).apply()
        _state.value = _state.value.copy(miniButtons = buttons)
    }

    fun setHomeMenu(order: List<HomeMenuItem>) {
        val kept = HomeMenuItem.parse(HomeMenuItem.format(order))
        prefs.edit().putString("home_menu", HomeMenuItem.format(kept)).apply()
        _state.value = _state.value.copy(homeMenu = kept)
    }

    fun setShortcutsFill(fill: ShortcutFill) {
        prefs.edit().putString("shortcuts_fill", fill.id).apply()
        _state.value = _state.value.copy(shortcutsFill = fill.id)
    }

    fun setHomeShortcuts(count: Int) {
        val kept = count.coerceIn(2, 8)
        prefs.edit().putInt("home_shortcuts", kept).apply()
        _state.value = _state.value.copy(homeShortcuts = kept)
    }

    /**
     * [section] as it came: everything under its cog, the same for every row ([homeRow]) and what only this one has.
     * Where it is on Home and whether it shows stay, and what's pinned to Shortcuts: that's the listener's own, not a look.
     */
    fun resetHomeRow(section: HomeSection) {
        val now = _state.value
        val next = now.copy(
            homeLooks = now.homeLooks - section, homeGridSizes = now.homeGridSizes - section, homeMost = now.homeMost - section, homeVariants = now.homeVariants - section,
            homeCoverGrids = now.homeCoverGrids - section, homePictures = now.homePictures - section,
            homeRowColours = now.homeRowColours - section + ROWS_AS_THEY_COME.filterKeys { it == section },
            homeNames = now.homeNames - section,
            homeCarouselOnCover = now.homeCarouselOnCover - section, homeCarouselCompact = now.homeCarouselCompact - section,
            homeCarouselSmall = now.homeCarouselSmall - section, homeNoLines = now.homeNoLines - section, homeUntitled = now.homeUntitled - section,
        )
        prefs.edit()
            .putString("home_looks", HomeLook.format(next.homeLooks)).putString("home_grid_sizes", HomeLook.formatGridSizes(next.homeGridSizes))
            .putString("home_most", HomeLook.formatGridSizes(next.homeMost))
            .putString("home_variants", LookVariant.format(next.homeVariants)).putString("home_cover_grid_sizes", CoverGridSize.format(next.homeCoverGrids))
            .putString("home_pictures", PictureStyle.format(next.homePictures))
            .putString("home_picture_colours", PictureColours.format(next.homeRowColours)).putString("home_names", CardNames.format(next.homeNames))
            .putString("home_carousel_on_cover", HomeSection.formatHidden(next.homeCarouselOnCover))
            .putString("home_carousel_compact", HomeSection.formatHidden(next.homeCarouselCompact))
            .putString("home_carousel_small", HomeSection.formatHidden(next.homeCarouselSmall))
            .putString("home_no_lines", HomeSection.formatHidden(next.homeNoLines)).putString("home_untitled", HomeSection.formatHidden(next.homeUntitled))
            .apply()
        _state.value = next
        when (section) {
            HomeSection.QUICK -> { setShortcutsFill(ShortcutFill.RECENT); setHomeShortcuts(HomeLook.GRID_MOST); setShortcutsTitled(false) }
            HomeSection.ON_THIS_DAY -> setHiddenMemories(emptySet())
            HomeSection.TIME_MACHINE -> setListenRange(app.siansa.mix.ListenRange.default.id)
            HomeSection.ARTIST_RADIOS -> setArtistRadiosFrom(app.siansa.mix.ArtistsFrom.BOTH)
            else -> Unit
        }
    }

    /**
     * [section]'s row as its cog has it now ([homeRow]). Only what changed is saved, so a choice never touched goes on
     * being what the row comes as. [beats] while Siansa Beats fills it.
     */
    fun setHomeRow(section: HomeSection, row: app.siansa.mix.CardRow, beats: Boolean = false) {
        val was = current.homeRow(section, beats)
        if (row.look != was.look) setHomeLook(section, row.look)
        if (row.variant != was.variant) row.variant?.let { setHomeVariant(section, it) }
        if (row.title != was.title) { if (section == HomeSection.QUICK && row.look == HomeLook.GRID) setShortcutsTitled(row.title) else setHomeTitleShown(section, row.title) }
        if (row.lines != was.lines) setHomeLinesShown(section, row.lines)
        if (row.gridSize != was.gridSize) { if (section == HomeSection.QUICK) setHomeShortcuts(row.gridSize) else setHomeGridSize(section, row.gridSize) }
        if (row.most != was.most) setHomeMost(section, row.most)
        if (row.coverGrid != was.coverGrid) setHomeCoverGrid(section, row.coverGrid)
        if (row.picture != was.picture) setHomePicture(section, row.picture)
        if (row.names != was.names) setHomeNames(section, row.names)
        if (row.size != was.size) setHomeCarouselSize(section, row.size)
        if (row.ownColour != was.ownColour) setHomeRowColour(section, row.ownColour)
    }

    /** Whether Shortcuts as its own tiles shows its title: it comes without one. */
    fun setShortcutsTitled(shown: Boolean) {
        prefs.edit().putBoolean("shortcuts_titled", shown).apply()
        _state.value = _state.value.copy(shortcutsTitled = shown)
    }

    /** On this day's cards hidden under its cog, by kind ([app.siansa.ui.OnThisDay.hidden]). */
    fun setHiddenMemories(kinds: Set<String>) {
        val kept = app.siansa.ui.OnThisDay.KINDS.map { it.id }.filter { it in kinds }.joinToString(",")
        prefs.edit().putString("on_this_day_hidden", kept).apply()
        _state.value = _state.value.copy(onThisDayHidden = kept)
    }

    /** Whose artists Artist radios are. */
    fun setArtistRadiosFrom(from: app.siansa.mix.ArtistsFrom) {
        prefs.edit().putString("artist_radios_from", from.id).apply()
        _state.value = _state.value.copy(artistRadiosFrom = from.id)
    }

    /** Shows or hides the lines of [section]'s cards. */
    fun setHomeLinesShown(section: HomeSection, shown: Boolean) {
        val without = if (shown) _state.value.homeNoLines - section else _state.value.homeNoLines + section
        prefs.edit().putString("home_no_lines", HomeSection.formatHidden(without)).apply()
        _state.value = _state.value.copy(homeNoLines = without)
    }

    /** Shows or hides [section]'s title on Home (issue #961). */
    fun setHomeTitleShown(section: HomeSection, shown: Boolean) {
        val untitled = if (shown) _state.value.homeUntitled - section else _state.value.homeUntitled + section
        prefs.edit().putString("home_untitled", HomeSection.formatHidden(untitled)).apply()
        _state.value = _state.value.copy(homeUntitled = untitled)
    }

    /** Whether [section]'s carousel shows each name and its details on the cover, or under the row. */
    fun setHomeCarouselOnCover(section: HomeSection, onCover: Boolean) {
        val set = if (onCover) _state.value.homeCarouselOnCover + section else _state.value.homeCarouselOnCover - section
        prefs.edit().putString("home_carousel_on_cover", HomeSection.formatHidden(set)).apply()
        _state.value = _state.value.copy(homeCarouselOnCover = set)
    }

    /**
     * Where [section]'s cards show their names. It takes over a carousel's older "on the cover", so
     * that is cleared for it.
     */
    fun setHomeNames(section: HomeSection, names: CardNames) {
        val chosen = _state.value.homeNames + (section to names)
        val onCover = _state.value.homeCarouselOnCover - section
        prefs.edit().putString("home_names", CardNames.format(chosen)).putString("home_carousel_on_cover", HomeSection.formatHidden(onCover)).apply()
        _state.value = _state.value.copy(homeNames = chosen - chosen.filterValues { it == CardNames.AUTO }.keys, homeCarouselOnCover = onCover)
    }

    /** [section]'s carousel: big, compact or small. */
    fun setHomeCarouselSize(section: HomeSection, size: CrateSize) {
        val compact = _state.value.homeCarouselCompact - section
        val small = if (size.now == CrateSize.SMALL) _state.value.homeCarouselSmall + section else _state.value.homeCarouselSmall - section
        prefs.edit()
            .putString("home_carousel_compact", HomeSection.formatHidden(compact))
            .putString("home_carousel_small", HomeSection.formatHidden(small))
            .apply()
        _state.value = _state.value.copy(homeCarouselCompact = compact, homeCarouselSmall = small)
    }

    fun setNavTabs(tabs: List<NavTab>) {
        val kept = NavTab.parse(NavTab.format(tabs))
        prefs.edit().putString("nav_tabs", NavTab.format(kept)).apply()
        _state.value = _state.value.copy(navTabs = kept)
    }

    fun setNavBarStyle(style: NavBarStyle) {
        prefs.edit().putString("nav_bar_style", style.id).apply()
        _state.value = _state.value.copy(navBarStyle = style)
    }

    fun setFloatingLabels(on: Boolean) {
        prefs.edit().putBoolean("floating_labels", on).apply()
        _state.value = _state.value.copy(floatingLabels = on)
    }

    fun setFloatingFold(on: Boolean) {
        prefs.edit().putBoolean("floating_fold", on).apply()
        _state.value = _state.value.copy(floatingFold = on)
    }

    fun setFloatingGlass(percent: Int) {
        val kept = percent.coerceIn(0, 100)
        prefs.edit().putInt("floating_glass", kept).apply()
        _state.value = _state.value.copy(floatingGlass = kept)
    }

    fun setClassicGlass(percent: Int) {
        val kept = percent.coerceIn(0, 100)
        prefs.edit().putInt("classic_glass", kept).apply()
        _state.value = _state.value.copy(classicGlass = kept)
    }

    fun setClassicTabName(colour: TabNameColour) {
        prefs.edit().putString("classic_tab_name", colour.id).apply()
        _state.value = _state.value.copy(classicTabName = colour)
    }

    fun setFloatingMiniSize(percent: Int) {
        val kept = percent.coerceIn(0, 100)
        prefs.edit().putInt("floating_mini_size", kept).apply()
        _state.value = _state.value.copy(floatingMiniSize = kept)
    }

    fun setFloatingMiniGlass(percent: Int) {
        val kept = percent.coerceIn(0, 100)
        prefs.edit().putInt("floating_mini_glass", kept).apply()
        _state.value = _state.value.copy(floatingMiniGlass = kept)
    }

    fun setFloatingSwipe(on: Boolean) {
        prefs.edit().putBoolean("floating_swipe", on).apply()
        _state.value = _state.value.copy(floatingSwipe = on)
    }

    fun setTopBar(style: TopBarStyle) {
        prefs.edit().putString("top_bar", style.name).apply()
        _state.value = _state.value.copy(topBar = style)
    }

    fun setNowPlayingStreamInfo(on: Boolean) {
        prefs.edit().putBoolean("now_playing_stream_info", on).apply()
        _state.value = _state.value.copy(nowPlayingStreamInfo = on)
    }

    fun setStars(stars: StarRatings) {
        prefs.edit().putBoolean("star_ratings", stars.on).putBoolean("stars_under_title", stars.underTitle).putBoolean("stars_in_about", stars.inAbout).apply()
        _state.value = _state.value.copy(stars = stars)
    }

    /** The DJ mix bar's places in order (issue #1033). */
    fun setDjBarOrder(order: List<app.siansa.ui.DjBarSpot>) {
        prefs.edit().putString("dj_bar_order", app.siansa.ui.DjBarSpot.format(order)).apply()
        _state.value = _state.value.copy(djBarOrder = order)
    }

    fun setPlaySlides(slides: app.siansa.ui.PlaySlides) {
        prefs.edit().putString("play_slides", slides.format()).apply()
        _state.value = _state.value.copy(playSlides = slides)
    }

    fun setHomeOrder(order: List<HomeSection>) {
        prefs.edit().putString("home_order", HomeSection.format(order)).apply()
        _state.value = _state.value.copy(homeOrder = order)
    }

    /** Home's rows, your cards among them, and its sections' order with them. */
    fun setHomeRows(rows: List<HomeRow>) {
        val order = HomeRow.sections(rows, _state.value.homeOrder)
        prefs.edit().putString("home_rows", HomeRow.format(rows)).putString("home_order", HomeSection.format(order)).apply()
        _state.value = _state.value.copy(homeRows = HomeRow.format(rows), homeOrder = order)
    }

    /** Home's rows as they came: Your cards' place in the order, its cards in theirs. */
    fun resetHomeRows(order: List<HomeSection>) {
        prefs.edit().remove("home_rows").putString("home_order", HomeSection.format(order)).apply()
        _state.value = _state.value.copy(homeRows = "", homeOrder = order)
    }

    fun setHomeGap(step: Int) {
        val gap = step.coerceIn(0, AppSettings.HOME_GAP_MAX)
        prefs.edit().putInt("home_gap", gap).apply()
        _state.value = _state.value.copy(homeGap = gap)
    }

    fun setHomeHidden(hidden: Set<HomeSection>) {
        prefs.edit().putString("home_hidden", HomeSection.formatHidden(hidden)).apply()
        _state.value = _state.value.copy(homeHidden = hidden)
    }

    /** The look of one of Home's rows (issue #655). */
    fun setHomeLook(section: HomeSection, look: HomeLook) {
        val looks = (_state.value.homeLooks - section) + (if (section.lookable) mapOf(section to look) else emptyMap())
        prefs.edit().putString("home_looks", HomeLook.format(looks)).apply()
        _state.value = _state.value.copy(homeLooks = looks)
        // A carousel has one size: the tiles' would be read as a smaller carousel from before ([HomeCard]).
        if (look == HomeLook.CAROUSEL && _state.value.carouselSize(section) != CrateSize.BIG) setHomeCarouselSize(section, CrateSize.BIG)
    }

    /** How many tiles [section] shows as a [HomeLook.GRID], 2 to 8. */
    fun setHomeGridSize(section: HomeSection, size: Int) {
        val sizes = _state.value.homeGridSizes + (section to size.coerceIn(2, HomeLook.GRID_MOST))
        prefs.edit().putString("home_grid_sizes", HomeLook.formatGridSizes(sizes)).apply()
        _state.value = _state.value.copy(homeGridSizes = sizes)
    }

    /** How many cards [section]'s row has at most where it's swiped, one of [HomeLook.MOST_STOPS]. */
    fun setHomeMost(section: HomeSection, most: Int) {
        val rows = _state.value.homeMost + (section to most)
        prefs.edit().putString("home_most", HomeLook.formatGridSizes(rows)).apply()
        _state.value = _state.value.copy(homeMost = rows)
    }

    /** [section]'s way of laying out its look ([LookVariant]). */
    fun setHomeVariant(section: HomeSection, variant: LookVariant) {
        val variants = _state.value.homeVariants + (section to variant)
        prefs.edit().putString("home_variants", LookVariant.format(variants)).apply()
        _state.value = _state.value.copy(homeVariants = variants)
    }


    /** How [section]'s card pictures show. */
    fun setHomePicture(section: HomeSection, style: PictureStyle) {
        val styles = _state.value.homePictures + (section to style)
        prefs.edit().putString("home_pictures", PictureStyle.format(styles)).apply()
        _state.value = _state.value.copy(homePictures = styles - styles.filterValues { it == PictureStyle.AUTO }.keys)
    }

    /** Where every card on Home takes its colour from; a row with its own keeps it. */
    fun setHomeColour(colour: PictureColours) {
        prefs.edit().putString("home_colour", colour.id).apply()
        _state.value = _state.value.copy(homeColour = colour)
    }

    /** How strong the colour of Home's cards is, 0 to [AppSettings.HOME_INTENSITY_MAX]. */
    fun setHomeIntensity(amount: Int) {
        val kept = amount.coerceIn(0, AppSettings.HOME_INTENSITY_MAX)
        prefs.edit().putInt("home_intensity", kept).apply()
        _state.value = _state.value.copy(homeIntensity = kept)
    }

    /** [section]'s own colour, or null to follow Home's. */
    fun setHomeRowColour(section: HomeSection, colour: PictureColours?) =
        saveRowColours(_state.value.homeRowColours.let { if (colour == null) it - section else it + (section to colour) })

    /** Every row in Home's colour. */
    fun clearHomeRowColours() = saveRowColours(emptyMap())

    private fun saveRowColours(rows: Map<HomeSection, PictureColours>) {
        prefs.edit().putString("home_picture_colours", PictureColours.format(rows)).apply()
        _state.value = _state.value.copy(homeRowColours = rows)
    }

    /** The columns and rows of [section] as a cover grid (#1263). */
    fun setHomeCoverGrid(section: HomeSection, size: CoverGridSize) {
        val sizes = _state.value.homeCoverGrids + (section to size)
        prefs.edit().putString("home_cover_grid_sizes", CoverGridSize.format(sizes)).apply()
        _state.value = _state.value.copy(homeCoverGrids = sizes)
    }

    /** Every row back in its own look, and every card in its cover's colour at its strongest. */
    fun resetHomeLooks() {
        prefs.edit().remove("home_looks").remove("home_grid_sizes").remove("home_most").remove("home_colour").remove("home_intensity").remove("home_carousel_on_cover").remove("home_carousel_compact").remove("home_carousel_small").remove("home_cover_grid_sizes").remove("home_variants").remove("home_pictures").remove("home_hero_card_pictures").remove("home_no_lines").putString("home_picture_colours", PictureColours.format(ROWS_AS_THEY_COME)).remove("home_names").apply()
        _state.value = _state.value.copy(homeLooks = emptyMap(), homeGridSizes = emptyMap(), homeMost = emptyMap(), homeColour = PictureColours.COVERS, homeIntensity = AppSettings.HOME_INTENSITY_MAX, homeCarouselOnCover = emptySet(), homeCarouselCompact = emptySet(), homeCarouselSmall = emptySet(), homeCoverGrids = emptyMap(), homeVariants = emptyMap(), homePictures = emptyMap(), homeRowColours = ROWS_AS_THEY_COME, homeNames = emptyMap(), homeNoLines = emptySet())
    }

    fun setSyncFolders(ids: Set<String>) {
        prefs.edit().putStringSet("sync_folders", ids).apply()
        _state.value = _state.value.copy(syncFolders = ids)
    }

    fun setDownloadedOnly(on: Boolean) {
        prefs.edit().putBoolean("downloaded_only", on).apply()
        _state.value = _state.value.copy(downloadedOnly = on)
    }

    fun setSurfaceColour(name: String) {
        prefs.edit().putString("surface_colour", name).apply()
        _state.value = _state.value.copy(surfaceColour = name)
    }

    /** The theme's other parts; each one left out stays as it is. */
    fun setThemeParts(boxColour: String? = null, boxLight: Int? = null, boxOutline: Boolean? = null, textStrength: String? = null, valueColour: String? = null, iconShade: String? = null) {
        val now = _state.value
        val next = now.copy(
            boxColour = boxColour ?: now.boxColour, boxLight = (boxLight ?: now.boxLight).coerceIn(BOX_LIGHT), boxOutline = boxOutline ?: now.boxOutline,
            textStrength = textStrength ?: now.textStrength, valueColour = valueColour ?: now.valueColour,
            iconShade = iconShade ?: now.iconShade,
        )
        prefs.edit().putString("box_colour", next.boxColour).putInt("box_light", next.boxLight).putBoolean("box_outline", next.boxOutline)
            .putString("text_strength", next.textStrength).putString("value_colour", next.valueColour).putString("icon_shade", next.iconShade).apply()
        _state.value = next
    }

    /** The four notice colours, as [app.siansa.ui.NoticeColours] writes them. */
    fun setNoticeColours(saved: String) {
        prefs.edit().putString("notice_colours", saved).apply()
        _state.value = _state.value.copy(noticeColours = saved)
    }

    fun setSelectionColour(name: String) {
        prefs.edit().putString("theme_selection", name).apply()
        _state.value = _state.value.copy(themeSelection = name)
    }

    fun setTheme(
        mode: String = _state.value.themeMode,
        colours: String = _state.value.themeColours,
        pureBlack: Boolean = _state.value.pureBlack,
        seed: Int = _state.value.themeSeed,
    ) {
        prefs.edit().putString("theme_mode", mode).putString("theme_colours", colours).putBoolean("pure_black", pureBlack)
            .putInt("theme_seed", seed).apply()
        _state.value = _state.value.copy(themeMode = mode, themeColours = colours, pureBlack = pureBlack, themeSeed = seed)
    }

    /** This login's picture: its colour by name, its letters and its photo (base64 JPEG), each blank for the default. */
    fun setPicture(colour: String, letters: String, photo: String) {
        prefs.edit().putString("picture_colour", colour).putString("picture_letters", letters).putString("picture_photo", photo).apply()
        _state.value = _state.value.copy(pictureColour = colour, pictureLetters = letters, picturePhoto = photo)
    }

    fun setLoudness(source: LoudnessSource = _state.value.loudnessSource, target: Int = _state.value.loudnessTarget) {
        prefs.edit().putString("loudness_source", source.name).putInt("loudness_target", target).apply()
        _state.value = _state.value.copy(loudnessSource = source, loudnessTarget = target)
    }

    /**
     * A change to how songs blend, in the log (0.52.0-dev: a DJ session's settings changed midway and the log
     * couldn't say when, or to what). Only real changes.
     */
    private fun noteBlend(what: String, before: Any, after: Any) {
        if (before != after) app.siansa.log.AppLog.i("Settings", "$what: $before → $after")
    }

    fun setListenRange(id: String) {
        app.siansa.log.AppLog.i("Settings", "Your listening shows: $id")
        prefs.edit().putString("listen_range", id).apply()
        _state.value = _state.value.copy(listenRange = id)
    }

    fun setAiBlendPicks(on: Boolean) {
        app.siansa.log.AppLog.i("Settings", "AI picks close blends: " + if (on) "on" else "off")
        prefs.edit().putBoolean("ai_blend_picks", on).apply()
        _state.value = _state.value.copy(aiBlendPicks = on)
    }

    fun setUntouchedPlayback(on: Boolean) {
        app.siansa.log.AppLog.i("Settings", "Untouched playback: " + if (on) "on (crossfades, DJ blends and the equaliser are off)" else "off")
        prefs.edit().putBoolean("untouched_playback", on).apply()
        // Switched by hand: whatever was set aside for a DJ mix is over.
        _state.value = _state.value.copy(untouchedPlayback = on, untouchedPaused = false)
    }

    /** Sets Untouched playback aside for a DJ mix, or takes it up again after it (issue #1345). The switch isn't touched. */
    fun pauseUntouched(paused: Boolean) {
        if (_state.value.untouchedPaused == paused) return
        app.siansa.log.AppLog.i("Settings", "Untouched playback: " + if (paused) "paused for a DJ mix" else "on again, the DJ mix is over")
        _state.value = _state.value.copy(untouchedPaused = paused)
    }

    fun setCrossfade(mode: CrossfadeMode = _state.value.crossfade, seconds: Int = _state.value.crossfadeSeconds) {
        val length = seconds.coerceIn(AppSettings.CROSSFADE_SECONDS)
        noteBlend("Crossfade", "${_state.value.crossfade.name.lowercase()} ${_state.value.crossfadeSeconds} s", "${mode.name.lowercase()} $length s")
        prefs.edit().putString("crossfade", mode.name).putInt("crossfade_s", length).apply()
        _state.value = _state.value.copy(crossfade = mode, crossfadeSeconds = length)
    }

    fun setBlendBars(bars: Int) {
        val length = bars.takeIf { it in AppSettings.BLEND_BAR_CHOICES } ?: AppSettings.DEFAULT_BLEND_BARS
        noteBlend("Blend length", "${_state.value.blendBars} bars", "$length bars")
        prefs.edit().putInt("blend_bars", length).apply()
        _state.value = _state.value.copy(blendBars = length)
    }

    /** The shape and surprise of a DJ mix (issue #649). */
    /** Today's mix's own settings (issue #776). */
    fun setDailyMix(daily: DailyMix) {
        val d = daily.clean()
        prefs.edit()
            .putBoolean("daily_auto", d.autoUpdate)
            .putInt("daily_length", d.length ?: -1)
            .putInt("daily_surprise", d.surprise ?: -1)
            .putInt("daily_leave_out", d.leaveOutTopPlayed ?: -1)
            .putInt("daily_repeat_days", d.repeatDays ?: -1)
            .apply()
        _state.value = _state.value.copy(dailyMix = d)
    }

    /** Back to Steady vibes with no surprises, as each new song radio starts. True when it changed anything. */
    fun resetMixShape(): Boolean {
        val s = _state.value
        if (s.mixShape == AppSettings.DEFAULT_MIX_SHAPE && s.mixSurprise == AppSettings.DEFAULT_MIX_SURPRISE) return false
        setMixShape(AppSettings.DEFAULT_MIX_SHAPE, AppSettings.DEFAULT_MIX_SURPRISE)
        return true
    }

    fun setMixShape(shape: MixShape = _state.value.mixShape, surprise: Int = _state.value.mixSurprise) {
        val s = surprise.coerceIn(0, 100)
        prefs.edit().putString("mix_shape", shape.name).putInt("mix_surprise", s).apply()
        _state.value = _state.value.copy(mixShape = shape, mixSurprise = s)
    }
}

/** Whether covers move until it's set: on a phone, yes; on the TV app, no (issue #945). */
internal fun animatedCoversByDefault(tv: Boolean): Boolean = !tv

/**
 * What Siansa talks to besides the music server (Settings › Services): each can be switched off
 * there and is then left alone and shown nowhere. Last.fm and ListenBrainz keep their own switches
 * ([AppSettings.lastFmEnabled], [AppSettings.listenBrainzEnabled]); the rest go in [AppSettings.servicesOff].
 */
enum class Service(val id: String, val label: String, val gives: String) {
    BEATS("beats", "Siansa Beats", "Beats and phrases for DJ blends, loudness and keys, genres by sound, similar albums and artists, and where your listening is kept."),
    AUDIOMUSE("audiomuse", "AudioMuse-AI", "The sound of each song, similar music and the search by words, when there's no Siansa Beats."),
    BOOKS("books", "Audiobookshelf", "Audiobooks and podcasts, with your place in each."),
    LASTFM("lastfm", "Last.fm", "Your listening, scrobbled as you go."),
    LISTENBRAINZ("listenbrainz", "ListenBrainz / Koito", "Your listening, sent to ListenBrainz or a Koito of your own."),
    AI("ai", "AI", "Mix titles and sound searches in your own words, when Siansa Beats has no AI.");

    /** The name on a half-width tile, where "ListenBrainz / Koito" would be cut off. */
    val short: String get() = if (this == LISTENBRAINZ) "ListenBrainz" else label

    /** Which card on Connections sets it up. */
    val connection: String get() = when (this) {
        BEATS -> "beats"; AUDIOMUSE -> "audiomuse"; BOOKS -> "books"; AI -> "ai"; LASTFM, LISTENBRAINZ -> "scrobbling"
    }

    /** The page with this service's own settings: its card on Connections, opened, or Scrobbling & history. */
    val settingsRoute: String get() = if (connection == "scrobbling") "settings/scrobbling" else "settings/connections/$connection"

    companion object {
        /** Whether [service] is switched on in [s] (its login may still be missing: [setUp]). */
        fun on(s: AppSettings, service: Service): Boolean = when (service) {
            LASTFM -> s.lastFmEnabled
            LISTENBRAINZ -> s.listenBrainzEnabled
            else -> service.id !in s.servicesOff
        }

        /** Whether [service]'s login is there, on or off. */
        fun setUp(s: AppSettings, service: Service): Boolean = when (service) {
            BEATS -> s.beatsSetUp
            AUDIOMUSE -> s.audioMuseSetUp
            BOOKS -> s.booksSetUp
            LASTFM -> s.lastFmApiKey.isNotBlank() && s.lastFmSecret.isNotBlank()
            LISTENBRAINZ -> s.listenBrainzToken.isNotBlank()
            AI -> s.aiSetUp
        }
    }
}

/**
 * What the app can ask Siansa Beats for, each switched on Connections under its card. Scrobbling and loudness are switched by their own settings, which
 * their pages show too; these are the rest, all on until switched off ([AppSettings.beatsOff]).
 */
object BeatsUse {
    /** Beats and phrases for DJ mixes. */
    const val DJ = "dj"
    /** Genres by their sound, instead of the songs' tags. */
    const val GENRES = "genres"
    /** Songs like a song, the search by words, blends and "Your sound". */
    const val SOUND = "sound"
    /** Each song's voice and moods, in Flow. */
    const val MOODS = "moods"
    /** Home's mixes made from your listening (Siansa Beats 0.53), instead of your own carousels. */
    const val MIXES = "mixes"
}

/** How big a row's tiles are on Home. Compact was between the two, too near either to tell apart: it's read as small ([now]). */
enum class CrateSize(val label: String) {
    BIG("Big"), COMPACT("Compact"), SMALL("Small");

    val now: CrateSize get() = if (this == COMPACT) SMALL else this

    companion object { val OFFERED = listOf(BIG, SMALL) }
}

/** [section]'s tiles' size, as kept. */
fun AppSettings.carouselSize(section: HomeSection): CrateSize = when (section) {
    in homeCarouselSmall -> CrateSize.SMALL
    in homeCarouselCompact -> CrateSize.COMPACT
    else -> CrateSize.BIG
}

/** These settings with every row's card type, layout and size as Home has them now ([HomeCard]). */
internal fun AppSettings.withCardTypesNow(): AppSettings {
    val cards = HomeSection.entries.associateWith { HomeCard.of(homeLooks[it], homeVariants[it], carouselSize(it), HomeLook.cameAsCarousel(it)) }
    return copy(
        homeLooks = cards.mapNotNull { (section, card) -> card.look?.let { section to it } }.toMap(),
        homeVariants = cards.mapNotNull { (section, card) -> card.variant?.let { section to it } }.toMap(),
        homeCarouselCompact = emptySet(),
        homeCarouselSmall = cards.filterValues { it.size == CrateSize.SMALL }.keys,
    )
}

/** Whether a service that knows songs' moods is set up: what a card's Mood is read from. */

/**
 * [section]'s row as Home shows it: everything its cog sets, a choice never made as the row comes ([HomeLook.default]);
 * [beats] while Siansa Beats fills it. Shortcuts counts its tiles in [AppSettings.homeShortcuts].
 */
fun AppSettings.homeRow(section: HomeSection, beats: Boolean = false): app.siansa.mix.CardRow {
    val look = HomeLook.of(section, homeLooks[section], beats)
    val grid = homeCoverGrids[section] ?: CoverGridSize.DEFAULT
    val quick = section == HomeSection.QUICK
    return app.siansa.mix.CardRow(
        look, homeVariants[section], title = if (quick && look == HomeLook.GRID) shortcutsTitled else section !in homeUntitled, lines = section !in homeNoLines,
        gridSize = if (quick) homeShortcuts else homeGridSizes[section] ?: HomeLook.GRID_MOST, columns = grid.columns, rows = grid.rows,
        picture = homePictures[section] ?: PictureStyle.AUTO, names = cardNames(section), size = carouselSize(section),
        most = homeMost[section] ?: HomeLook.mostOf(section),
    ).withColour(homeRowColours[section])
}

/** Where [section]'s cards show their names: its own choice, a carousel's older "on the cover", or Auto. */
fun AppSettings.cardNames(section: HomeSection): CardNames =
    homeNames[section] ?: if (section in homeCarouselOnCover) CardNames.ON else CardNames.AUTO

/** [ms] as a fade's length can be: within [AppSettings.FADE_MS], on a step of [AppSettings.FADE_STEP_MS]. */
internal fun fadeChoice(ms: Int): Int {
    val step = AppSettings.FADE_STEP_MS
    val stepped = ((ms.coerceIn(AppSettings.FADE_MS) + step / 2) / step) * step
    return stepped.coerceIn(AppSettings.FADE_MS)
}
