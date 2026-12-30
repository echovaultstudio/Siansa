package app.siansa.data

import android.content.Context
import app.siansa.log.AppLog
import app.siansa.mix.ContinuousMode
import app.siansa.mix.MixShape
import app.siansa.mix.RadioDrift
import app.siansa.playback.CrossfadeMode
import app.siansa.playback.LoudnessSource
import app.siansa.situation.SituationOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val START_COLOURS = "start_colours"
private const val PORTAL_DAILY = "home_portal_daily"

/** One user's settings: by default the user in use, or another user's (to show their music too). */
class SettingsRepository(context: Context, user: Int = Users.active) {
    private val saved = context.getSharedPreferences(UserFiles.scoped("settings", user), Context.MODE_PRIVATE)
    /** What's saved, and what this install started with where nothing is ([StartSettings]). */
    private val prefs = StartPrefs(saved) { StartSettings.of(StartColours.of(saved.getString(START_COLOURS, null))) }

    private val shared = sharedStore(context, prefs)
    private val files = SettingsFiles(prefs, shared)
    private val _state = MutableStateFlow(SettingsFromBefore(prefs).asNow(load()))
    val state: StateFlow<AppSettings> = _state.asStateFlow()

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

    /**
     * What this install started with ([StartSettings]). Settings with nothing in them yet are a new install's, or a login just
     * added: a phone's start as [StartColours.PHONE], and that's kept with them here, before anything else is.
     */
    private fun startColours(): StartColours {
        if (app.siansa.BuildConfig.TV_APP) return StartColours.GREY
        if (prefs.all.isEmpty()) prefs.edit().putString(START_COLOURS, StartColours.PHONE.name).apply()
        return StartColours.of(prefs.getString(START_COLOURS, null))
    }

    private fun load(): AppSettings = files.load(startColours())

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
        files.write(s)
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
     * fresh install's Add waited for a Save. Another server's address forgets the key kept, which is the old one's: the
     * phone gets a new one there. Both change in one step, so nothing asks the new address with the old key. The rest of
     * the services stay as they are.
     */
    fun setBeatsAddress(url: String) {
        val now = _state.value
        val same = url == now.beatsUrl || UserFiles.serverKey(url).let { it != null && it == UserFiles.serverKey(now.beatsUrl) }
        shared.edit().putString("beats_url", url).apply { if (!same) putString("beats_key", "") }.apply()
        _state.value = now.copy(beatsUrl = url, beatsKey = if (same) now.beatsKey else "")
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

    /** Keeps the Design lab's sliders; the look this install came with is kept as nothing saved. */
    fun setGlassLook(look: GlassLook) {
        if (look == current.came.glassLook) prefs.edit().remove("glass_look").apply()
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
        val came = now.came
        fun <T> Map<HomeSection, T>.asIn(start: Map<HomeSection, T>) = this - section + start.filterKeys { it == section }
        fun Set<HomeSection>.asIn(start: Set<HomeSection>) = if (section in start) this + section else this - section
        val next = now.copy(
            homeLooks = now.homeLooks.asIn(came.homeLooks), homeGridSizes = now.homeGridSizes.asIn(came.homeGridSizes),
            homeMost = now.homeMost.asIn(came.homeMost), homeVariants = now.homeVariants.asIn(came.homeVariants),
            homeCoverGrids = now.homeCoverGrids.asIn(came.homeCoverGrids), homePictures = now.homePictures.asIn(came.homePictures),
            homeRowColours = now.homeRowColours.asIn(came.homeRowColours),
            homeNames = now.homeNames.asIn(came.homeNames),
            homeCarouselOnCover = now.homeCarouselOnCover.asIn(came.homeCarouselOnCover), homeCarouselCompact = now.homeCarouselCompact.asIn(came.homeCarouselCompact),
            homeCarouselSmall = now.homeCarouselSmall.asIn(came.homeCarouselSmall), homeNoLines = now.homeNoLines.asIn(came.homeNoLines), homeUntitled = now.homeUntitled.asIn(came.homeUntitled),
            homeBlackWhite = now.homeBlackWhite.asIn(came.homeBlackWhite),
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
            .putString("home_black_white", HomeSection.formatHidden(next.homeBlackWhite))
            .apply()
        _state.value = next
        when (section) {
            HomeSection.QUICK -> { setShortcutsFill(ShortcutFill.RECENT); setHomeShortcuts(came.homeShortcuts); setShortcutsTitled(came.shortcutsTitled) }
            HomeSection.ON_THIS_DAY -> setHiddenMemories(emptySet())
            HomeSection.TIME_MACHINE -> setListenRange(came.listenRange)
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
        if (row.blackWhite != was.blackWhite) setHomeBlackWhite(section, row.blackWhite)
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

    /** Shows [section]'s covers and photos in black and white, or as they are. */
    fun setHomeBlackWhite(section: HomeSection, on: Boolean) {
        val rows = if (on) _state.value.homeBlackWhite + section else _state.value.homeBlackWhite - section
        prefs.edit().putString("home_black_white", HomeSection.formatHidden(rows)).apply()
        _state.value = _state.value.copy(homeBlackWhite = rows)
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

    fun setFloatingTabName(colour: TabNameColour) {
        prefs.edit().putString("floating_tab_name", colour.id).apply()
        _state.value = _state.value.copy(floatingTabName = colour)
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

    /** Which rows are hidden; one that shows again is no longer taken off either. */
    fun setHomeHidden(hidden: Set<HomeSection>) = setHidden(hidden, _state.value.homeTakenOff intersect hidden)

    /** Takes [section] off Home: hidden, and out of Arrange Home's list until it's pinned on the Portal again. */
    fun takeOffHome(section: HomeSection) = setHidden(_state.value.homeHidden + section, _state.value.homeTakenOff + section)

    private fun setHidden(hidden: Set<HomeSection>, takenOff: Set<HomeSection>) {
        prefs.edit().putString("home_hidden", HomeSection.formatHidden(hidden)).putString("home_taken_off", HomeSection.formatHidden(takenOff)).apply()
        _state.value = _state.value.copy(homeHidden = hidden, homeTakenOff = takenOff)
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

    /** Every row back in the look it came with, and every card in its cover's colour at its strongest. */
    fun resetHomeLooks() {
        val came = _state.value.came
        prefs.edit().remove("home_looks").remove("home_grid_sizes").remove("home_most").remove("home_colour").remove("home_intensity").remove("home_carousel_on_cover").remove("home_carousel_compact").remove("home_carousel_small").remove("home_cover_grid_sizes").remove("home_variants").remove("home_pictures").remove("home_hero_card_pictures").remove("home_no_lines").remove("home_black_white").putString("home_picture_colours", PictureColours.format(came.homeRowColours)).remove("home_names").apply()
        _state.value = _state.value.copy(
            homeLooks = came.homeLooks, homeGridSizes = came.homeGridSizes, homeMost = came.homeMost, homeColour = came.homeColour, homeIntensity = came.homeIntensity,
            homeCarouselOnCover = came.homeCarouselOnCover, homeCarouselCompact = came.homeCarouselCompact, homeCarouselSmall = came.homeCarouselSmall,
            homeCoverGrids = came.homeCoverGrids, homeVariants = came.homeVariants, homePictures = came.homePictures, homeRowColours = came.homeRowColours,
            homeNames = came.homeNames, homeNoLines = came.homeNoLines, homeBlackWhite = came.homeBlackWhite,
        )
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
