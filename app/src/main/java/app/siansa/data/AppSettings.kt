package app.siansa.data

import app.siansa.mix.ContinuousMode
import app.siansa.mix.MixShape
import app.siansa.mix.RadioDrift
import app.siansa.net.SourceKind
import app.siansa.playback.CrossfadeMode
import app.siansa.playback.LoudnessSource
import app.siansa.situation.SituationOptions

/** The rows that come with a colour of their own: Shortcuts, without one. */
internal val ROWS_AS_THEY_COME: Map<HomeSection, PictureColours> = mapOf(HomeSection.QUICK to PictureColours.NONE)

data class AppSettings(
    /** Where the music comes from (issue #113); the server fields below are its address and login. */
    val sourceKind: SourceKind = SourceKind.OPENSUBSONIC,
    val navidromeUrl: String = "",
    val navidromeUser: String = "",
    val navidromePassword: String = "",
    /**
     * An Emby or Jellyfin account that has no password, saved so ([withPasswordAsTyped]). Kept apart from an empty
     * password, which is also what a restored backup file or a lost key leaves of an account that has one: that asks to
     * sign in again. This mark is no secret and is in backups, so an account without a password needs no typing after one.
     */
    val navidromeNoPassword: Boolean = false,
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
    /** Whether plays are scrobbled to the music server itself (Navidrome, Emby or Jellyfin). */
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
    /** The colour of the chosen tab's name on the floating bar: the accent at first, as its icon. */
    val floatingTabName: TabNameColour = TabNameColour.ACCENT,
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
    /** Of the [homeHidden] rows, those taken off Home rather than hidden: Arrange Home doesn't list them until they're pinned again on the Portal. */
    val homeTakenOff: Set<HomeSection> = emptySet(),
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
    /** The rows whose covers and photos show in black and white. */
    val homeBlackWhite: Set<HomeSection> = emptySet(),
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
        get() = loginMissing == null

    /** What the music server's login still needs, in words to show, or null when it's all there. */
    val loginMissing: String?
        get() = when {
            navidromeUrl.isBlank() -> "Enter the server address first"
            hasApiKey || hasQuickConnect -> null
            navidromeUser.isBlank() -> when (sourceKind) {
                SourceKind.OPENSUBSONIC -> "Enter your username and password first, or an API key"
                SourceKind.JELLYFIN -> "Enter your username first, or sign in with Quick Connect"
                SourceKind.EMBY -> "Enter your username first"
            }
            navidromePassword.isNotBlank() || sourceKind.embyLike && navidromeNoPassword -> null
            else -> "Enter your password first"
        }

    /** These settings as a login form is saved: an empty password on Emby and Jellyfin means the account has none. */
    fun withPasswordAsTyped(): AppSettings =
        copy(navidromeNoPassword = sourceKind.embyLike && !hasQuickConnect && navidromeUrl.isNotBlank() && navidromeUser.isNotBlank() && navidromePassword.isBlank())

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
        navidromeNoPassword = page.navidromeNoPassword,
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
        navidromeNoPassword = page.navidromeNoPassword,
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
