package app.siansa.data

import android.content.Context
import android.content.SharedPreferences
import app.siansa.mix.ContinuousMode
import app.siansa.mix.MixShape
import app.siansa.mix.RadioDrift
import app.siansa.net.SourceKind
import app.siansa.playback.CrossfadeMode
import app.siansa.playback.LoudnessSource
import app.siansa.situation.SituationOptions

/** The store for AudioMuse, the AI service and Audiobookshelf, shared by every user and server (issue #416). */
private const val CONNECTIONS = "connections"
internal const val SEEDED = "seeded"
private val CONNECTION_STRINGS = listOf("am_url", "am_token", "am_user", "am_pass", "am_server", "or_key", "or_model", "abs_url", "abs_token", "abs_user", "abs_pass")
// Siansa Beats' address and key (beats_url, beats_key) are only ever in the shared store: they came after #416.

/**
 * AudioMuse and the AI service are the same for every user and every music server (issue #416): they live in one
 * store, whatever Navidrome or Emby account is in use. The first time, they're taken from this user's own settings.
 */
internal fun sharedStore(context: Context, prefs: SharedPreferences): SharedPreferences =
    context.getSharedPreferences(CONNECTIONS, Context.MODE_PRIVATE).also { store ->
        if (!store.contains(SEEDED) && (prefs.getString("am_url", "").orEmpty().isNotBlank() || prefs.getString("or_key", "").orEmpty().isNotBlank())) {
            val edit = store.edit().putBoolean(SEEDED, true)
            for (key in CONNECTION_STRINGS) prefs.getString(key, null)?.let { edit.putString(key, it) }
            edit.apply()
        }
    }

/**
 * Reads [AppSettings] from a user's own store ([prefs]) and the one every user shares ([shared]), and writes what the
 * settings pages save in one go. [SettingsRepository] owns both stores and everything that's set one at a time.
 */
internal class SettingsFiles(private val prefs: SharedPreferences, private val shared: SharedPreferences) {
    private fun secret(key: String) = SecretBox.decrypt(prefs.getString(key, "") ?: "")

    fun load(start: StartColours): AppSettings = AppSettings(
        sourceKind = SourceKind.parse(prefs.getString("source_kind", null)),
        navidromeUrl = prefs.getString("nd_url", "") ?: "",
        navidromeUser = prefs.getString("nd_user", "") ?: "",
        navidromePassword = secret("nd_pass"),
        navidromeNoPassword = prefs.getBoolean("nd_no_password", false),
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
        floatingTabName = TabNameColour.of(prefs.getString("floating_tab_name", null), TabNameColour.ACCENT),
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
        homeTakenOff = HomeSection.parseHidden(prefs.getString("home_taken_off", null)),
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
        homeBlackWhite = HomeSection.parseHidden(prefs.getString("home_black_white", null)),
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

    /** Writes [s], cleaned by [SettingsRepository.clean] first. */
    fun write(s: AppSettings) {
        prefs.edit()
            .putString("source_kind", s.sourceKind.name)
            .putString("nd_url", s.navidromeUrl)
            .putString("nd_user", s.navidromeUser)
            .putString("nd_pass", SecretBox.encrypt(s.navidromePassword))
            .putBoolean("nd_no_password", s.navidromeNoPassword)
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
    }
}
