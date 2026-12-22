package app.siansa.ui

import app.siansa.data.carouselSize
import app.siansa.data.cardNames
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import app.siansa.net.BeatsMixes
import app.siansa.data.picture
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.BeatsUse
import app.siansa.data.CardLook
import app.siansa.data.HomeLook
import app.siansa.data.HomeMenuItem
import app.siansa.data.HomeSection
import app.siansa.data.Mix
import app.siansa.data.Playlist
import app.siansa.data.RecentPlay
import app.siansa.data.Selector
import app.siansa.data.Song
import app.siansa.data.cover
import app.siansa.data.normalizeKey
import app.siansa.log.AppLog
import app.siansa.mix.ArtistRadioPicks
import app.siansa.mix.MixException
import app.siansa.mix.MixGenerator
import app.siansa.mix.MixRules
import app.siansa.mix.mixArtistRadios
import app.siansa.mix.moodRadios
import app.siansa.mix.resumeStart
import app.siansa.net.BeatsSound
import app.siansa.net.soundReady
import app.siansa.net.wordsReady
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(nav: NavController) = GlassType { HomeContent(nav) }

/** Home itself, under the glass look's type ([GlassType]). */
@Composable
private fun HomeContent(nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val launch = rememberPlayLauncher()
    val mixes by graph.mixes.state.collectAsStateWithLifecycle()
    val resumePoints by graph.mixResume.points.collectAsStateWithLifecycle()
    val recentPlays by graph.recentPlays.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.recentPlays.all() }
    // Albums played from libraries or users the source filter now hides drop out of the shortcuts (beta #17).
    val shownUsers by graph.guests.shown.collectAsStateWithLifecycle()
    // The users shown with the one in use, for their Siansa Beats mixes (issue #1624).
    val shownOthers = remember(shownUsers) { (shownUsers - app.siansa.data.Users.active).sorted() }
    val ownHidden by graph.library.ownHidden.collectAsStateWithLifecycle()
    val libraryVersion by graph.library.version.collectAsStateWithLifecycle()
    val shownRecentAlbums by produceState<Set<String>?>(null, recentPlays, shownUsers, ownHidden, libraryVersion) {
        value = graph.library.shownAlbums(recentPlays.orEmpty().mapNotNull { recentAlbumId(it.route) })
    }
    val customCards by graph.cards.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.cards.all() }
    // Custom cards pinned to Home (issue #622), each in its own look.
    val pinnedCards by graph.pinnedCards.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.pinnedCards.all() }
    val selectors by graph.selectors.state.collectAsStateWithLifecycle()
    val status by graph.library.status.collectAsStateWithLifecycle()
    val loaded by graph.library.loaded.collectAsStateWithLifecycle()
    val version by graph.library.version.collectAsStateWithLifecycle()
    val synced = status != null
    var current by remember { mutableStateOf<Mix?>(null) }
    var busySelector by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val homeSettings by graph.settings.state.collectAsStateWithLifecycle()
    val homeOrder = homeSettings.homeOrder
    val homeHidden = homeSettings.homeHidden
    // Home's Time Machine card (issue #1341): what's on the phone at once, made again in the background when it's
    // from another day.
    // From its first frame: with it missing for a moment, Your listening and On this day weren't
    // rows yet, so the place Home kept, a row's number, was another row's when it came back.
    val timeCard by graph.timeCards.card.collectAsStateWithLifecycle(initialValue = graph.timeCards.current)
    val timeCardShown = HomeSection.entries.any { it.usesTimeCard && it !in homeHidden }
    // Again when the music shown changes in Sources (issue #1788): the card keeps whose music it was made with.
    LaunchedEffect(timeCardShown, ownHidden, shownUsers) {
        if (timeCardShown) withContext(Dispatchers.IO) { runCatching { graph.timeCards.refresh() } }
    }
    // The Home settings panel, open on Sources (true) or Arrange (false); null while closed.
    var panel by remember { mutableStateOf<Boolean?>(null) }
    // Home's menu (Roll the dice, Play on…, Sources, Arrange Home) and the Play on sheet it opens.
    val menu = rememberHomeMenuState()
    val menuInfo = rememberHomeMenuInfo()
    val dice = rememberDice()
    val menuSync = rememberMenuSync()
    var castOpen by remember { mutableStateOf(false) }
    fun pick(item: HomeMenuItem) {
        AppLog.d("Home", "Menu: ${item.id}")
        when (item) {
            HomeMenuItem.DICE -> dice.roll()
            HomeMenuItem.PLAY_ON -> castOpen = true
            HomeMenuItem.SOURCES -> panel = true
            HomeMenuItem.ARRANGE -> panel = false
        }
    }

    // While AudioMuse can't be reached (offline, or it's down), mixes aren't attempted: a clear message instead.
    val aiProblem = rememberAiProblem()
    // Mixes aren't attempted (and tiles say why) only when AudioMuse is set up but can't be used; Today's mix
    // shows the reason in either case.
    val aiDown = aiProblem.takeIf { homeSettings.wordsReady }

    fun build(selector: Selector?, force: Boolean, open: Boolean) {
        if (busySelector != null) return
        aiDown?.let { problem ->
            if (open) launch.notify("AI backend is currently not available :( $problem")
            return
        }
        // In the app's own scope, so leaving Home doesn't cancel a mix half-way.
        graph.scope.launch(Dispatchers.Main) {
            busySelector = selector?.id ?: "current"
            error = null
            try {
                // Today's mix stays all day; ↻ (force) makes a new one for this hour's vibe (beta testers #37).
                val mix = when {
                    selector != null -> graph.generator.ensure(selector, force)
                    force -> graph.generator.ensureCurrent(force = true)
                    else -> graph.generator.ensureToday()
                }
                if (selector == null || selector.id == current?.selectorId) current = mix
                // Auto update off (issue #776): no mix yet isn't an error; the tile offers to make one.
                if (mix == null && (force || graph.settings.current.dailyMix.autoUpdate)) error = "No vibe covers this hour. Add one in Settings, under Vibes."
                if (open && mix != null) nav.navigate("mix/${mix.id}")
                if (open && mix == null) launch.notify(error!!)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Home", "Mix failed: ${e.message}")
                error = e.message ?: "Couldn't build the mix"
                // Tapped on a tile further down: the message at the top of the page is out of sight.
                if (open) launch.notify(error!!)
            } finally {
                busySelector = null
            }
        }
    }

    // The hour, checked every minute, so the page moves on to the next vibe while it's open.
    val hour by produceState(LocalTime.now().hour) {
        while (true) {
            delay(60_000)
            value = LocalTime.now().hour
        }
    }
    var personalBusy by remember { mutableStateOf<String?>(null) }

    // Personal mixes that couldn't be made for lack of plays (issue #495).
    var notEnough by remember { mutableStateOf(emptySet<String>()) }

    fun buildPersonal(kind: MixGenerator.Personal, open: Boolean, quiet: Boolean = false) {
        if (personalBusy != null) return
        aiDown?.let { problem ->
            if (open && !quiet) launch.notify("AI backend is currently not available :( $problem")
            return
        }
        graph.scope.launch(Dispatchers.Main) {
            personalBusy = kind.id
            try {
                val mix = graph.generator.ensurePersonal(kind)
                if (open) nav.navigate("mix/${mix.id}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Home", "${kind.title} failed: ${e.message}")
                // Not enough to make it (On repeat without recent plays): its tile goes until it can be made (issue #495).
                if (e is MixException) notEnough = notEnough + kind.id
                if (!quiet) launch.notify(e.message ?: "Couldn't make ${kind.title}")
            } finally {
                personalBusy = null
            }
        }
    }

    // Today's mix is made once a day; after that only when you tap refresh, also when the hour's vibe moves on
    // (beta testers #37). Showing other music in the source filter doesn't make it again (issue #486). AI mixes
    // need AudioMuse.
    // Siansa Beats' mixes (0.53) in place of your own carousels and Made for you, while switched on under its card.
    val beatsMakesMixes by BeatsSound.mixes.collectAsStateWithLifecycle()
    val beatsMixesShown = beatsMakesMixes && homeSettings.beatsFor(BeatsUse.MIXES)
    // While Siansa Beats makes Home's mixes, the phone makes none of its own.
    val aiMixes = MixRules.showsAiMixes(homeSettings.wordsReady) && !beatsMixesShown
    // Today's mix is the phone's own, made with AudioMuse-AI, beside Siansa Beats' For now.
    val todayMix = MixRules.showsAiMixes(homeSettings.wordsReady)
    LaunchedEffect(hour, todayMix) {
        graph.mixes.all()
        graph.selectors.all()
        current = null
        if (todayMix) build(null, force = false, open = false)
    }
    // Today's personal mixes are made quietly in the background once the page is up; not while Siansa Beats makes them.
    LaunchedEffect(aiMixes, beatsMixesShown) {
        if (beatsMixesShown) return@LaunchedEffect
        delay(1500)
        val today = LocalDate.now().toString()
        for (kind in MixGenerator.Personal.entries.filter { MixRules.showsPersonal(it, graph.settings.current.soundReady, graph.settings.current.phoneSmoothRun) }) {
            if (graph.mixes.get("$today-${kind.id}") != null) continue
            while (busySelector != null || personalBusy != null) delay(500)
            buildPersonal(kind, open = false, quiet = true)
            delay(300)
        }
    }

    val today = LocalDate.now().toString()
    val personalIds = MixGenerator.Personal.entries.map { it.id }.toSet()
    // Only what fits now: the vibe for this hour and the personal mixes, not this morning's mix in the evening.
    // Vibes for this hour and today, the most narrowly set first (issue #348).
    val weekday = LocalDate.now().dayOfWeek.value
    val applicable = selectors.orEmpty().filter { it.enabled && it.appliesAt(hour, weekday) }.sortedByDescending { it.specificity }
    val todaysMixes = MixRules.todays(mixes.orEmpty(), today, personalIds, applicable.mapTo(HashSet()) { it.id })
    // Each row starts with what it showed last (HomeStore): Home opens complete, and what's fetched
    // takes its place.
    val albumList = kotlinx.serialization.builtins.ListSerializer(Album.serializer())
    val playlists by keptLoadState(graph.homeStore, "playlists", version, kotlinx.serialization.builtins.ListSerializer(app.siansa.data.Playlist.serializer())) { graph.library.refreshPlaylists { graph.source.playlists() }.let(graph.playlists.removed::visible) }
    val recentAlbums by keptLoadState(graph.homeStore, "recent", version, albumList) { recentlyPlayedAlbums(graph) }
    val recentArtists by keptLoadState(graph.homeStore, "artists", version, kotlinx.serialization.builtins.ListSerializer(app.siansa.data.Artist.serializer())) { artistRadioArtists(graph) }
    // Siansa Beats' artists beside yours: Forgotten artists, while Siansa Beats makes Home's mixes.
    val beatsAnswer by graph.beatsMixes.state.collectAsStateWithLifecycle()
    // Shortcuts pinned to Home.
    val pinnedList by graph.pinnedShortcuts.state.collectAsStateWithLifecycle()
    // Read from the phone as Home opens: they were only read once one was pinned or moved, so after the app was closed
    // the pins (and, filled with Nothing, the whole row) were gone until then.
    LaunchedEffect(Unit) { graph.pinnedShortcuts.all() }
    // A mix pinned by its kind shows its newest one's covers (no artwork on mix shortcuts): Siansa
    // Beats' as it has it now, from the phone's copy of the library.
    // Every one of its mixes, as Shortcuts filled with Mixes shows them all.
    val pinCovers by produceState(emptyMap<String, List<String?>>(), beatsAnswer) {
        val made = beatsAnswer?.shelves.orEmpty().flatMap { it.mixes }
        value = withContext(Dispatchers.IO) {
            made.associate { mix -> "beats-${mix.id}" to app.siansa.data.albumCovers(graph.library.songs(mix.songIds.take(PIN_COVERS))) }
        }
    }
    val beatsArtistPicks by produceState(emptyList<ForgottenArtist>(), beatsAnswer, beatsMakesMixes) {
        value = if (!beatsMakesMixes || !graph.settings.current.beatsFor(app.siansa.data.BeatsUse.MIXES)) emptyList()
            else beatsArtists(beatsAnswer, { graph.library.songs(it) }) { graph.library.artist(it) }
    }
    val freshCovers by graph.artistPhotos.covers.collectAsStateWithLifecycle()
    val newest by keptLoadState(graph.homeStore, "newest", version, albumList) {
        if (graph.library.isSynced) graph.library.albums("newest").take(20)
        else graph.source.albums("newest", 20, 0).distinctBy { it.name + "|" + it.artist }
    }
    val lovedKept by keptLoadState(graph.homeStore, "rediscover", version to today, kotlinx.serialization.builtins.ListSerializer(app.siansa.mix.RediscoveryKept.serializer())) {
        graph.insights.rediscover().map { app.siansa.mix.RediscoveryKept(it.album, it.lastPlayed?.toString(), it.plays) }
    }
    val lovedBefore: Load<List<app.siansa.mix.Rediscovery>> = when (val kept = lovedKept) {
        is Load.Ok -> Load.Ok(kept.value.map { it.rediscovery() })
        is Load.Err -> kept
        Load.Loading -> Load.Loading
    }
    // The random picks stay as they are for a while: they used to be picked anew each time Home came back, so the row
    // had changed under you.
    val rediscover by keptLoadState(graph.homeStore, "random", version, albumList, freshMs = RANDOM_FRESH_MS) {
        if (graph.library.isSynced) graph.library.randomAlbums(20)
        else graph.source.albums("random", 20, 0).distinctBy { it.name + "|" + it.artist }
    }
    // The genres Siansa Beats hears, as last saved, or the songs' tags (the same list as Search).
    val genres by rememberBrowseGenres(12)

    // The Home tab tapped again: glide back to the top. From far down, jump most of the way first so it's quick.
    val listState = rememberLazyListState()
    // Back from a list or an album, Home is where it was left, however long its rows take to fill in.
    KeepHomeSpot(listState)
    // Moving cards stand still while Home scrolls (steady, not flickering).
    val homeStill by remember { derivedStateOf { !listState.isScrollInProgress } }
    val scrollRequests by HomeScrollToTop.requests.collectAsStateWithLifecycle()
    var handledScroll by rememberSaveable { mutableStateOf(scrollRequests) }
    LaunchedEffect(scrollRequests) {
        val pending = homeScrollPending(scrollRequests, handledScroll)
        handledScroll = scrollRequests
        if (!pending) return@LaunchedEffect
        if (listState.firstVisibleItemIndex > 4) listState.scrollToItem(4)
        listState.animateScrollToItem(0)
    }

    // Plays a row of albums (issue #655): the first at once, the next few added as they load.
    fun playAlbums(label: String, albums: List<Album>) = launch.progressive(
        label,
        { graph.source.album(albums.first().id).songs },
    ) { albums.drop(1).take(PLAY_ALBUMS - 1).flatMap { a -> runCatching { graph.source.album(a.id).songs }.getOrDefault(emptyList()) } }

    // The gap between sections, from Arrange Home's spacing slider (#554).
    // Pulled down: everything on Home loads again, Siansa Beats' mixes asked afresh. It loads behind
    // the page: the logo turns for its own moment and never waits for this. A pull while it's still loading shows the logo and starts nothing new.
    val reloading = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val pull: () -> Unit = {
        if (reloading.value?.isActive == true) AppLog.i("Home", "Pulled down: Home is still loading again")
        else reloading.value = scope.launch {
            val started = System.currentTimeMillis()
            AppLog.i("Home", "Pulled down: loading Home again")
            graph.library.bump()
            if (graph.beatsMixes.on) runCatching { graph.beatsMixes.refresh(force = true) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            AppLog.i("Home", "Pulled down: Home loaded again in ${System.currentTimeMillis() - started} ms")
        }
    }
    // Made for you and More of you when this phone makes Home's mixes, grouped as Siansa Beats groups its own (issue
    // #1353): Made for you has the kinds of music you play
    // most (this hour's vibe, Your sound) and your own cards; More of you has On repeat and Discover for you
    // ([MixRules.personalIn]). Each in its row's own look.
    val phoneMixRow: @Composable (HomeSection, HomeLook) -> Unit = { row, look ->
        // The same tiles as plain items, for the other looks (issue #655).
        val made: List<HomeItem> = buildList {
            applicable.filter { aiMixes && row == HomeSection.MADE_FOR_YOU }.forEach { selector ->
                val mix = todaysMixes.firstOrNull { it.selectorId == selector.id }
                add(HomeItem(selector.id, mix?.title ?: "${selector.name} mix", madeForYouCaption(mix?.songs?.size, aiDown != null, "Tap to make today's mix"),
                    mix?.songs?.firstOrNull()?.coverArt, open = { if (mix != null) nav.navigate("mix/${mix.id}") else build(selector, force = false, open = true) }, mosaic = app.siansa.data.albumCovers(mix?.songs.orEmpty()), songs = mix?.songs.orEmpty()))
            }
            MixRules.personalIn(row).filter { kind ->
                MixRules.showsPersonalTile(kind, homeSettings.soundReady, madeToday = todaysMixes.any { it.selectorId == kind.id }, notEnough = kind.id in notEnough, smoothOn = homeSettings.phoneSmoothRun)
            }.forEach { kind ->
                val mix = todaysMixes.firstOrNull { it.selectorId == kind.id }
                add(HomeItem(kind.id, kind.title, madeForYouCaption(mix?.songs?.size, aiDown != null, "Tap to make it"),
                    mix?.songs?.firstOrNull()?.coverArt, open = { if (mix != null) nav.navigate("mix/${mix.id}") else buildPersonal(kind, open = true) }, mosaic = app.siansa.data.albumCovers(mix?.songs.orEmpty()), songs = mix?.songs.orEmpty()))
            }
            customCards.orEmpty().filter { row == HomeSection.MADE_FOR_YOU }.forEach { card -> add(HomeItem(card.id, card.title, open = { nav.navigate("card/${card.id}") })) }
        }
        val tiles: List<Pair<String, @Composable () -> Unit>> = buildList {
            // The vibe's mix is an AI mix: only with AudioMuse (issue #486).
            applicable.filter { aiMixes && row == HomeSection.MADE_FOR_YOU }.forEach { selector ->
                add(selector.id to @Composable {
                    val mix = todaysMixes.firstOrNull { it.selectorId == selector.id }
                    // Just the title and track count (issue #338): the description is on the mix's page.
                    GradientTile(
                        title = mix?.title ?: "${selector.name} mix",
                        colors = tileColors(selector.id),
                        coverArt = mix?.songs?.firstOrNull()?.coverArt,
                        caption = madeForYouCaption(mix?.songs?.size, aiDown != null, "Tap to make today's mix"),
                        busy = busySelector == selector.id,
                        songIds = mix?.songs?.map { it.id }.orEmpty(),
                        onClick = { if (mix != null) nav.navigate("mix/${mix.id}") else build(selector, force = false, open = true) },
                    )
                })
            }
            MixRules.personalIn(row).filter { kind ->
                MixRules.showsPersonalTile(
                    kind, homeSettings.soundReady,
                    madeToday = todaysMixes.any { it.selectorId == kind.id },
                    notEnough = kind.id in notEnough,
                    smoothOn = homeSettings.phoneSmoothRun,
                )
            }.forEach { kind ->
                add(kind.id to @Composable {
                    val mix = todaysMixes.firstOrNull { it.selectorId == kind.id }
                    GradientTile(
                        title = kind.title,
                        colors = tileColors(kind.id),
                        coverArt = mix?.songs?.firstOrNull()?.coverArt,
                        caption = madeForYouCaption(mix?.songs?.size, aiDown != null, "Tap to make it"),
                        busy = personalBusy == kind.id,
                        songIds = mix?.songs?.map { it.id }.orEmpty(),
                        onClick = { if (mix != null) nav.navigate("mix/${mix.id}") else buildPersonal(kind, open = true) },
                    )
                })
            }
            // Your own cards, added and named in Settings › Home › Cards (issue #274).
            customCards.orEmpty().filter { row == HomeSection.MADE_FOR_YOU }.forEach { card ->
                add(card.id to @Composable {
                    GradientTile(
                        title = card.title,
                        colors = tileColors(card.id),
                        onClick = { nav.navigate("card/${card.id}") },
                    )
                })
            }
        }
        // As Tiles, the row's own: each tile says when its mix is being made.
        if (look != HomeLook.TILES) HomeLookRow(look, if (row == HomeSection.MADE_FOR_YOU) "made" else "more", row.label, made)
        else Shelf(row.label, tiles, key = { it.first }) { it.second() }
    }
    // Whether a row has something of this phone's own: a mix from your listening that can be made or was made today;
    // for Made for you, this hour's vibe or a card of your own too. A row with nothing isn't drawn, title and all.
    fun phoneHas(row: HomeSection): Boolean = MixRules.personalIn(row).any { kind ->
        MixRules.showsPersonalTile(kind, homeSettings.soundReady, madeToday = todaysMixes.any { it.selectorId == kind.id }, notEnough = kind.id in notEnough, smoothOn = homeSettings.phoneSmoothRun)
    } || (row == HomeSection.MADE_FOR_YOU && ((aiMixes && applicable.isNotEmpty()) || customCards.orEmpty().isNotEmpty()))
    CompositionLocalProvider(LocalSectionGap provides homeGap(homeSettings.homeGap), LocalPictureMotion provides homeStill, LocalTapPlays provides homeSettings.homeTapPlays,
        // A row's title opens its items as a list, where the row has no page of its own.
        LocalOpenRow provides { title, items -> HomeRowList.shown = title to items; nav.navigate(HomeRowList.ROUTE) }) {
    HomePullToRefresh(onRefresh = pull) {
    LazyColumn(
        Modifier.fillMaxSize().aboveKeyboard(),
        state = listState,
        contentPadding = PaddingValues(bottom = if (keyboardOpen()) Space.Page else bottomBarPadding(Space.Section)),
    ) {
        heldItem("top") {
            // The top of Home (issue #872): the notices, then one round menu button for the dice, Play on…, the
            // source filter and arranging Home, in line with them. No greeting: the chips and the button are the header.
            val notices = rememberNotices(graph, homeSettings, shown = HomeSection.NOTICES !in homeHidden)
            // The menu opens in this row: the chips give way to a pill of its four places.
            val menuOpen = rememberHomeMenuOpen(menu)
            HomeTopBar(
                notices,
                onOpen = { notice ->
                    AppLog.i("Home", "Notice opened: ${notice.kind.id}")
                    graph.notices.tap(notice.kind)
                    if (notice.route == app.siansa.mix.Notices.UPDATE_ROUTE) app.siansa.update.UpdateCheck.openStore(graph.app)
                    else nav.navigate(notice.route)
                },
                modifier = Modifier.statusBarsPadding().padding(top = Space.Medium),
                menuOpen = menuOpen,
                menuBar = { HomeMenuBar(menu, menuInfo, homeSettings.homeMenu, open = menuOpen, onPick = ::pick) },
            ) {
                HomeMenuButton(
                    menu, casting = menuInfo.playOn.active, filterActive = menuInfo.filterActive, onPick = ::pick,
                    rolling = dice.rolling, rolls = dice.rolls,
                    sync = menuSync.ring, onHold = menuSync.syncAll,
                    // The login's own picture fills the button (a photo, or letters on a colour).
                    picture = { ProfilePicture(homeSettings, MENU_CIRCLE) },
                )
            }
        }
        heldItem("sources") { SourceChips { panel = true } }

        if (loaded && !synced) {
            item(key = "sync") { Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = glassBoxFill), modifier = Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Small)) { SyncPrompt(nav) } }
        }

        // The rest in the order chosen under Arrange Home, without the hidden ones, each in its look (issue #655).
        // Your cards each a row of their own, shown or hidden by itself: Your cards' own eye is gone.
        val homeCards = pinnedCards.orEmpty().filter { !it.notice }
        val visibleRows = app.siansa.data.HomeRow.of(homeOrder, homeSettings.homeRows, homeCards.map { it.id })
            .filter { row -> if (row.card != null) homeCards.firstOrNull { it.id == row.card }?.shown == true else row.section !in homeHidden }
        // Its cards' look: its own, or Home's. Shortcut tiles stay plain unless the row has its own
        // colour (#1261: every row has every choice), given apart as shortcutLook.
        fun cardLookOf(section: HomeSection) = homeSettings.homeCardLooks[section] ?: homeSettings.homeCardLook
        for (row in visibleRows) {
            val section = row.section
            // The row's card type: the one chosen, else the one it comes in (there's no "As it is").
            val look = HomeLook.of(section, homeSettings.homeLooks[section], beats = beatsMixesShown)
            when (section) {
                // The chips row (issue #784); its kinds are set in Settings › Home › Top of Home.
                // The notices are the top of Home now (issue #872), not a section of their own.
                HomeSection.NOTICES -> Unit
                HomeSection.QUICK -> {
                    // Quick access, the top grid (issue #271): what you played last, newest first, as
                    // many as Settings › Home says (issue #934); until there's enough of that, today's mixes,
                    // playlists and recent albums. Liked songs is one of them only when you played it.
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "quick") {
                        val mixIds = mixes.orEmpty().mapTo(HashSet()) { it.id }
                        val fill = buildList {
                            todaysMixes.take(2).forEach { m -> add(RecentPlay("mix/${m.id}", m.title, m.songs.firstOrNull()?.cover)) }
                            playlists.valueOrNull().orEmpty().take(2).forEach { p -> add(RecentPlay("playlist/${p.id}", p.name, p.coverArt)) }
                            recentAlbums.valueOrNull().orEmpty().take(8).forEach { a -> add(RecentPlay("album/${a.id}", a.name, a.coverArt)) }
                        }
                        val played = shownRecents(recentPlays.orEmpty(), shownRecentAlbums)
                            .filter { !it.route.startsWith("mix/") || it.route.removePrefix("mix/") in mixIds }
                        // What's pinned first, then what the cog's Fill the rest with chooses. A mix
                        // pinned by its kind shows its newest one's name (Siansa Beats' daily mixes are named each day).
                        val beatsNames = beatsAnswer?.shelves.orEmpty().flatMap { it.mixes }.associate { "beats-${it.id}" to it.name }
                        val pins = pinnedList.orEmpty().map { p ->
                            val kind = p.route.takeIf { it.startsWith(app.siansa.data.LATEST_MIX) }?.removePrefix(app.siansa.data.LATEST_MIX)
                            // Its newest covers' first, else the newest kept one's, else the one it had when pinned.
                            if (kind != null) p.copy(title = beatsNames[kind] ?: p.title,
                                cover = pinCovers[kind]?.firstOrNull { it != null }
                                    ?: mixes.orEmpty().filter { it.selectorId == kind }.maxByOrNull { it.createdAt }?.songs?.firstOrNull()?.cover ?: p.cover)
                            else p
                        }
                        val yourMixes = if (beatsMixesShown) {
                            beatsAnswer?.shelves.orEmpty().flatMap { it.mixes }.filter { it.people.isEmpty() }
                                .map { RecentPlay(app.siansa.data.LATEST_MIX + "beats-${it.id}", it.name, pinCovers["beats-${it.id}"]?.firstOrNull { c -> c != null }) }
                        } else todaysMixes.map { m -> RecentPlay("mix/${m.id}", m.title, m.songs.firstOrNull()?.cover) }
                        val quick = pinnedShortcuts(
                            pins, app.siansa.data.ShortcutFill.of(homeSettings.shortcutsFill), played + fill, yourMixes,
                            playlists.valueOrNull().orEmpty().map { p -> RecentPlay("playlist/${p.id}", p.name, p.coverArt) },
                            shortcutCount(homeSettings.homeShortcuts, homeSettings.homeVariants[section]),
                            mixes.orEmpty().associate { it.id to it.selectorId },
                        )
                        // A mix pinned by its kind: the newest one kept, for its picture.
                        fun kindOf(r: RecentPlay) = r.route.takeIf { it.startsWith(app.siansa.data.LATEST_MIX) }?.removePrefix(app.siansa.data.LATEST_MIX)
                        fun latestKept(r: RecentPlay) = kindOf(r)?.let { kind -> mixes.orEmpty().filter { it.selectorId == kind }.maxByOrNull { it.createdAt } }
                        // Its covers, for a picture of several: Siansa Beats' newest, else the newest kept one's.
                        fun pinMosaic(r: RecentPlay): List<String?> = kindOf(r)?.let { pinCovers[it] }?.takeIf { it.isNotEmpty() } ?: app.siansa.data.albumCovers(latestKept(r)?.songs.orEmpty())
                        fun colorsOf(r: RecentPlay) = if (r.route == "liked") LikedGradient else generatedCoverColors(r.route) ?: tileColors(r.title)
                        // A radio's (or another page whose cover Siansa draws) is its own cover, in its colours, never one
                        // of its songs', also for shortcuts noted before.
                        fun coverOf(r: RecentPlay) = if (generatedCoverColors(r.route) != null) null else r.cover
                        fun iconOf(r: RecentPlay) = when {
                            r.route == "liked" && r.cover == null -> Icons.Rounded.Favorite
                            r.route.startsWith("radio/") -> Icons.Rounded.Radio
                            r.route.startsWith("blend/") || r.route.startsWith("mood/") -> Icons.Rounded.AutoAwesome
                            r.route.startsWith(app.siansa.data.LATEST_MIX) && r.cover == null -> Icons.Rounded.AutoAwesome
                            else -> null
                        }
                        if (look != HomeLook.GRID) {
                            HomeLookRow(look, "quick", "Shortcuts", quick.mapIndexed { i, r ->
                                HomeItem("quick-$i", r.title, coverArt = coverOf(r), colors = colorsOf(r), open = { nav.navigate(r.route) },
                                    mosaic = pinMosaic(r))
                            })
                        } else if (quick.isNotEmpty()) {
                            // In the row's layout: two a row, three, big or pill chips.
                            ShortcutTiles(
                                quick.mapIndexed { i, r ->
                                    // A mix's songs, for the row's Colours (By mood) and Pictures.
                                    val songs = (mixes.orEmpty().firstOrNull { "mix/${it.id}" == r.route } ?: latestKept(r))?.songs.orEmpty()
                                    GridTile("quick-$i", r.title, coverOf(r), colorsOf(r), iconOf(r), { nav.navigate(r.route) }, subtitle = shortcutKind(r.route),
                                        songIds = songs.map { it.id }, covers = app.siansa.data.albumCovers(songs).ifEmpty { pinMosaic(r) })
                                },
                                LocalLookVariant.current,
                                // Home's gap above it, as every row.
                                Modifier.padding(start = Space.Page, end = Space.Page, top = bareGap()).testTag("quickShortcuts"),
                            )
                        }
                    }
                }
                // The phone's Today's mix: not while Siansa Beats makes Home's mixes.
                HomeSection.TODAY -> run {
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "today") {
                        val mix = current
                        when {
                            mix != null && look != HomeLook.BIG -> HomeLookRow(
                                look, "today", "Today's mix",
                                listOf(HomeItem(mix.id, mix.title, "${mix.songs.size} tracks", mix.songs.firstOrNull()?.coverArt, open = { nav.navigate("mix/${mix.id}") }, mosaic = app.siansa.data.albumCovers(mix.songs), songs = mix.songs)),
                                play = {
                                    graph.mixResume.play(mix)
                                    graph.scope.launch { graph.recentPlays.note("mix/${mix.id}", mix.title, mix.songs.firstOrNull()?.cover) }
                                },
                                songs = mix.songs,
                            )
                            mix != null -> HeroMix(
                                mix = mix,
                                busy = busySelector == "current",
                                onOpen = { nav.navigate("mix/${mix.id}") },
                                // Carries on where the mix was left (issue #269), and becomes a shortcut (issue #271).
                                onPlay = {
                                    graph.mixResume.play(mix)
                                    graph.scope.launch { graph.recentPlays.note("mix/${mix.id}", mix.title, mix.songs.firstOrNull()?.cover) }
                                },
                                resume = resumeStart(mix.songs, resumePoints[mix.id])?.let { mix.songs[it.first] },
                                onShuffle = { graph.player.play(mix.songs, shuffle = true) },
                                onRegenerate = { build(null, force = true, open = false) },
                            )
                            busySelector == "current" -> BuildingCard()
                            aiDown != null -> AiUnavailable(aiDown, Modifier.padding(horizontal = Space.Page, vertical = Space.Small))
                            // Auto update off (issue #776): a tile that makes the mix when you ask.
                            !homeSettings.dailyMix.autoUpdate && todayMix && error == null -> MakeTodayCard(onMake = { build(null, force = true, open = false) })
                            else -> Unit
                        }
                    }
                    // While AudioMuse can't be reached the card above says so; no error and Try again as well. Without
                    // AudioMuse at all there's no today's mix (issue #486).
                    error?.takeIf { aiDown == null && todayMix }?.let { message ->
                        titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "today_error") {
                            Column(Modifier.padding(horizontal = Space.Page)) {
                                ErrorText(message, Modifier)
                                TextButton(onClick = { build(null, force = false, open = false) }) { Text("Try again") }
                            }
                        }
                    }
                }
                HomeSection.CAROUSEL -> {
                    // Your own mixes for this part of the day, set in Vibes (issue #253): AI mixes, so only with
                    // AudioMuse (issue #486).
                    // With Siansa Beats' mixes on: its For now, in this row's look.
                    if (homeSettings.navidromeReady && beatsMixesShown) titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "beats_mixes") { BeatsMixesHome(nav, setOf("now"), look) }
                    else if (homeSettings.navidromeReady && aiMixes) titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "carousel") { HomeCarousel(nav, aiDown, look) }
                }
                // Audiobookshelf's books and podcasts (issue #521): only with a server set up.
                HomeSection.BOOKS -> if (homeSettings.booksReady) titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "books") { BooksCarousel(nav, podcasts = false, look = look) }
                HomeSection.PODCASTS -> if (homeSettings.booksReady) titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "podcasts") { BooksCarousel(nav, podcasts = true, look = look) }
                // With Siansa Beats' mixes on: its Made for you, in this row's look.
                HomeSection.MADE_FOR_YOU -> if (beatsMixesShown) {
                    if (homeSettings.navidromeReady) titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "beats_made") { BeatsMixesHome(nav, setOf("daily"), look) }
                } else if (phoneHas(section)) {
                    // Made for you: the vibe for this hour and Your sound, then your own cards (phoneMixRow).
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "made") { phoneMixRow(section, look) }
                }
                HomeSection.CARDS -> {
                    // One of your cards (issue #622), a row of its own wherever Arrange Home has it.
                    // Your own notices (issue #1234) are pills at the top of Home, not cards here.
                    homeCards.filter { it.id == row.card }.forEach { card ->
                        // Its own choices, as any row has them under its cog.
                        val r = card.homeRow
                        val colour = CardLook.entries.firstOrNull { it.name == r.colour }
                        titledItem(r.title, gridSize = r.gridSize, names = r.names, crateSize = r.size, variant = r.variant, picture = r.picture, heroCardPicture = r.heroCardPicture,
                            lines = r.lines, pictureColours = r.pictureColours, cardLook = colour ?: homeSettings.homeCardLook,
                            shortcutLook = shortcutLookOf(colour, r.pictureColours.takeIf { it != app.siansa.data.PictureColours.COVERS }), coverGrid = r.coverGrid, key = "pinned-${card.id}", heightKey = cardHeightKey(card)) { PinnedCardSection(nav, card, aiDown) }
                    }
                }
                HomeSection.REDISCOVER -> {
                    // Albums you loved a while ago but haven't played since.
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "rediscover") {
                        val albums = lovedBefore.valueOrNull().orEmpty()
                        HomeLookRow(look, "rediscover", "Rediscover", albums.map { r -> albumItem(r.album, rediscoverSubtitle(r), play = { playAlbums(r.album.name, listOf(r.album)) }) { nav.navigate("album/${r.album.id}") } },
                            openAll = nav.openAll(app.siansa.ui.HomeSection.Rediscover), play = albums.takeIf { it.isNotEmpty() }?.let { { playAlbums("Rediscover", it.map { r -> r.album }) } })
                    }
                }
                HomeSection.RADIOS -> {
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "radios") {
                        HomeLookRow(look, "radios", "Radios", moodRadios.map { radio ->
                            HomeItem(radio.id, radio.name, colors = Color(radio.colors.first) to Color(radio.colors.second), open = { nav.openMoodRadio(radio.id) })
                        }, openAll = nav.openAll(app.siansa.ui.HomeSection.Radios))
                    }
                }
                HomeSection.PLAYLISTS -> {
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "playlists") {
                        HomeLookRow(look, "playlists", "Your playlists", playlists.valueOrNull().orEmpty().map { p ->
                            // Whose it is beside its songs, and held (or tapped, with Play on tap) it plays, as its own tile did.
                            HomeItem(p.id, p.name, (if (p.songCount > 0) "${p.songCount} songs" else "") + (p.owner?.let { " · $it" } ?: ""), p.coverArt,
                                open = { nav.navigate("playlist/${p.id}") }, play = { launch(p.name) { graph.source.playlist(p.id).songs } })
                        }, openAll = nav.openAll(app.siansa.ui.HomeSection.Playlists))
                    }
                }
                HomeSection.RECENT -> {
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "recent") {
                        val albums = recentAlbums.valueOrNull().orEmpty()
                        HomeLookRow(look, "recent", "Recently played", albums.map { a -> albumItem(a, a.artist, play = { playAlbums(a.name, listOf(a)) }) { nav.navigate("album/${a.id}") } },
                            openAll = nav.openAll(app.siansa.ui.HomeSection.RecentlyPlayed), play = albums.takeIf { it.isNotEmpty() }?.let { { playAlbums("Recently played", it) } })
                    }
                }
                HomeSection.ARTIST_RADIOS -> {
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "artist_radios") {
                        // Yours (played lately and like them), Siansa Beats' (Forgotten artists), or both. A tap plays the artist's radio; held, the artist's page opens.
                        val from = app.siansa.mix.ArtistsFrom.of(homeSettings.artistRadiosFrom)
                        val now = remember { System.currentTimeMillis() }
                        val beatsById = beatsArtistPicks.associateBy { it.artist.id }
                        val radios = app.siansa.mix.ArtistsFrom.pick(from, recentArtists.valueOrNull().orEmpty(), beatsArtistPicks.map { it.artist },
                            app.siansa.mix.ArtistRadioPicks.HOME) { it.id }
                        val items = radios.map { (artist, fromBeats) ->
                            val line = beatsById[artist.id]?.takeIf { fromBeats }?.let { BeatsMixes.forgottenLine(it.person.last, now) }?.ifBlank { null }
                            HomeItem(artist.id, "${artist.name} radio", line ?: "With similar artists", freshCovers[artist.id] ?: artist.picture, round = true,
                                open = { launch.progressivePicks("${artist.name} radio", { graph.radios.artistStart(artist) }) { graph.radios.artistMore(artist, it) } },
                                hold = { nav.navigate("artist/${artist.id}") })
                        }
                        HomeLookRow(look, "artist_radios", "Artist radios", items, openAll = nav.openAll(app.siansa.ui.HomeSection.ArtistRadios))
                    }
                }
                HomeSection.ADDED -> {
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "added") {
                        val albums = newest.valueOrNull().orEmpty()
                        HomeLookRow(look, "added", "Recently added", albums.map { a -> albumItem(a, a.artist, play = { playAlbums(a.name, listOf(a)) }) { nav.navigate("album/${a.id}") } },
                            openAll = nav.openAll(app.siansa.ui.HomeSection.RecentlyAdded), play = albums.takeIf { it.isNotEmpty() }?.let { { playAlbums("Recently added", it) } })
                    }
                }
                HomeSection.GENRES -> {
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "genres") {
                        HomeLookRow(look, "genres", "Your genres", genres.orEmpty().map { genre ->
                            HomeItem(genre.name, genre.name, colors = genreColors(genre.name), open = { nav.openGenreRadio(genre.name) })
                        }, openAll = nav.openAll(app.siansa.ui.HomeSection.Genres))
                    }
                }
                // Your listening's card (issues #1341, #1343): from the phone at once; nothing without a listening history.
                HomeSection.TIME_MACHINE -> timeCard?.takeIf { !it.empty && homeSettings.navidromeReady }?.let { card ->
                    heldItem("time-machine") {
                        ListeningCard(card, app.siansa.mix.ListenRange.of(homeSettings.listenRange), app.siansa.data.ListenColour.of(homeSettings.listenColour),
                            androidx.compose.runtime.remember(nav) {
                                ListeningActions(
                                    songsOf = { ids -> graph.library.songs(ids) },
                                    play = { list, at, shuffle -> graph.player.play(list, startIndex = at, shuffle = shuffle) },
                                    openList = { nav.navigate(app.siansa.mix.timeListRoute(it)) },
                                    openArtist = { nav.navigate("artist/$it") },
                                    setRange = { graph.settings.setListenRange(it.id) },
                                )
                            })
                    }
                }
                // On this day: this day, this month and last year, like a photo app's memories.
                HomeSection.ON_THIS_DAY -> OnThisDay.lists(timeCard, OnThisDay.hasHistory(homeSettings), OnThisDay.hidden(homeSettings.onThisDayHidden)).takeIf { it.isNotEmpty() && homeSettings.navidromeReady }?.let { lists ->
                    heldItem("on-this-day") {
                        // Today's card opened or played once: it isn't new any more.
                        val seenNow: (app.siansa.mix.TimeCardList) -> Unit = { list ->
                            val day = timeCard?.day
                            if (OnThisDay.isNew(list) && day != null && homeSettings.onThisDaySeen != day) {
                                AppLog.i("Home", "On this day: today's card seen")
                                graph.settings.save(graph.settings.current.copy(onThisDaySeen = day))
                            }
                        }
                        OnThisDayRow(
                            lists,
                            onPlay = { list ->
                                seenNow(list)
                                scope.launch {
                                    val songs = withContext(Dispatchers.IO) { graph.library.songs(list.songIds) }
                                    if (songs.isNotEmpty()) graph.player.play(songs)
                                }
                            },
                            onOpen = { seenNow(it); nav.navigate(app.siansa.mix.timeListRoute(it.kind)) },
                            style = MemoryStyle.of(homeSettings.onThisDayStyle),
                            of = MemoryOf.of(homeSettings.onThisDayOf),
                            picture = MemoryPicture.of(homeSettings.onThisDayPicture),
                            mood = homeSettings.onThisDayMood,
                            playButton = homeSettings.onThisDayPlay,
                            seen = OnThisDay.seen(homeSettings.onThisDaySeen, timeCard?.day),
                            title = section !in homeSettings.homeUntitled,
                        )
                    }
                }
                // The shown users' Siansa Beats mixes (issue #1624): Kids' beside Max's, rows of their own.
                HomeSection.SHOWN_NOW, HomeSection.SHOWN_MADE, HomeSection.SHOWN_MORE -> if (beatsMixesShown) {
                    if (homeSettings.navidromeReady && shownOthers.isNotEmpty()) titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "beats_${section.id}") { ShownBeatsMixes(nav, section, shownOthers, look) }
                }
                // A part of Portal › Your Sound, pinned from the Portal: its mixes as a row here.
                HomeSection.PORTAL_SIDES, HomeSection.PORTAL_THEN, HomeSection.PORTAL_TIMES, HomeSection.PORTAL_CHARTS,
                HomeSection.SHOWN_SIDES, HomeSection.SHOWN_THEN, HomeSection.SHOWN_TIMES, HomeSection.SHOWN_CHARTS -> if (beatsMixesShown) {
                    if (homeSettings.navidromeReady && (!section.shown || shownOthers.isNotEmpty())) titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "portal_${section.id}") { PortalHomeRow(nav, section, look, shownOthers) }
                }
                // The Portal's own cards, pinned from it: where you're heading and the sound map, as they are there.
                HomeSection.PORTAL_HEADING, HomeSection.PORTAL_MAP, HomeSection.SHOWN_HEADING, HomeSection.SHOWN_MAP -> if (beatsMixesShown && homeSettings.navidromeReady && (!section.shown || shownOthers.isNotEmpty())) {
                    heldItem("portal_${section.id}") { PortalHomeCard(nav, section, shownOthers) }
                }
                // More of you, a row of its own: Siansa Beats', or this phone's own.
                HomeSection.MORE_OF_YOU -> if (beatsMixesShown) {
                    if (homeSettings.navidromeReady) titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "beats_more") { BeatsMixesHome(nav, setOf("more"), look) }
                } else if (phoneHas(section)) {
                    // This phone's own (issue #1353): On repeat and Discover for you.
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "more") { phoneMixRow(section, look) }
                }
                HomeSection.RANDOM -> {
                    titledItem(section !in homeSettings.homeUntitled, gridSize = homeSettings.homeGridSizes[section] ?: GRID_LOOK_MOST, names = homeSettings.cardNames(section), crateSize = homeSettings.carouselSize(section), variant = homeSettings.homeVariants[section], picture = homeSettings.homePictures[section] ?: app.siansa.data.PictureStyle.AUTO, heroCardPicture = homeSettings.homeHeroCardPictures[section] ?: app.siansa.data.PictureStyle.AUTO, lines = section !in homeSettings.homeNoLines, pictureColours = homeSettings.homePictureColours[section] ?: app.siansa.data.PictureColours.COVERS, cardLook = cardLookOf(section), shortcutLook = shortcutLookOf(homeSettings.homeCardLooks[section], homeSettings.homePictureColours[section]), coverGrid = homeSettings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT, key = "random") {
                        val albums = rediscover.valueOrNull().orEmpty()
                        HomeLookRow(look, "random", "Random picks", albums.map { a -> albumItem(a, a.artist, play = { playAlbums(a.name, listOf(a)) }) { nav.navigate("album/${a.id}") } },
                            openAll = nav.openAll(app.siansa.ui.HomeSection.RandomPicks), play = albums.takeIf { it.isNotEmpty() }?.let { { playAlbums("Random picks", it) } })
                    }
                }
            }
        }
    }
    HomeMenuOverlay(menu)
    }
    }
    panel?.let { sources ->
        // The same panel opens from Settings › Home (issue #780).
        HomeSettingsSheet(nav, startOnSources = sources) { panel = null }
    }
    if (castOpen) CastSheet(onDismiss = { castOpen = false })
    // Once after an update: what it brought, in short.
    WhatsNewAfterUpdate()
}

internal suspend fun recentlyPlayedAlbums(graph: AppGraph, limit: Int = 15): List<Album> {
    if (!graph.library.isSynced) return emptyList()
    // The full list looks further back in the history than the row on Home.
    val heard = graph.library.songs(graph.history.recent(if (limit > 15) 2000 else 300).map { it.id }.distinct())
    // With "Only downloaded music" on, only songs on the phone count.
    val songs = graph.library.onlyDownloaded()?.songs(heard) ?: heard
    val heardAlbums = songs.mapNotNull { it.albumId }.distinct()
    // Only albums the source filter shows (beta #17): not a hidden library's or a hidden user's.
    val shown = graph.library.shownAlbums(heardAlbums)
    val albumIds = heardAlbums.filter { shown == null || it in shown }.take(limit)
    return albumIds.mapNotNull { graph.library.album(it) }.distinctBy { it.id }
}

internal suspend fun recentlyPlayedArtists(graph: AppGraph, limit: Int = 10): List<Artist> {
    if (!graph.library.isSynced) return emptyList()
    // The last few hundred plays first; when they're all a few artists (a long mix), further back (issue #377).
    for (plays in listOf(300, 2000)) {
        val played = graph.library.songs(graph.history.recent(plays).map { it.id }.distinct())
        // Only songs on albums the source filter shows (beta #17).
        val shown = graph.library.shownAlbums(played.mapNotNull { it.albumId })
        val heard = played.filter { s -> shown == null || s.albumId == null || s.albumId in shown }
        val songs = graph.library.onlyDownloaded()?.songs(heard) ?: heard
        val artists = songs.distinctBy { it.artistId ?: it.artist }.take(limit).mapNotNull { s ->
            s.artistId?.let { graph.library.artist(it) } ?: graph.library.artistByName(s.artist)
        }.distinctBy { it.id }
        if (artists.size >= limit || plays == 2000) return artists
    }
    return emptyList()
}

/**
 * Home's artist radios (issue #377): always [count] when the library has that many artists, mixing artists you
 * played lately with artists like them (the Siansa plugin's "Fans also like"), then the ones you play most.
 */
internal suspend fun artistRadioArtists(graph: AppGraph, count: Int = ArtistRadioPicks.HOME): List<Artist> {
    if (!graph.library.isSynced) return emptyList()
    val recent = recentlyPlayedArtists(graph, count)
    val similar = recent.take(ArtistRadioPicks.SIMILAR_FROM).map { artist ->
        runCatching { graph.similar.artists(artist.name) }.getOrDefault(emptyList()).mapNotNull { s ->
            val id = s.id ?: return@mapNotNull null
            graph.library.artist(id) ?: Artist(id, s.name, coverArt = s.coverArt)
        }
    }
    val library = graph.library.artists()
    val byKey = library.associateBy { normalizeKey(it.name) }
    val mostPlayed = graph.history.all().groupingBy { normalizeKey(it.artist) }.eachCount()
        .entries.sortedByDescending { it.value }.mapNotNull { byKey[it.key] }
    val picked = mixArtistRadios(recent, similar, mostPlayed + library.shuffled(), count)
    // Their photos as the server has them now, once per run (beta report 95a30366); the tiles pick them up at once.
    graph.scope.launch { graph.artistPhotos.refresh(picked) }
    AppLog.d("Home", "Artist radios: ${picked.size} (${recent.size} played lately, ${similar.sumOf { it.size }} like them)")
    return picked
}

/** Opens a Home row's full list; navigation stays on the main thread (it's called from a tap). */
private fun NavController.openAll(section: app.siansa.ui.HomeSection): () -> Unit = { navigate(section.route) }

/** An album as a Home item: its artist (or [subtitle]) above, its name, and for Cover rows its song count and year, and a play of it. */
private fun albumItem(album: Album, subtitle: String, play: (() -> Unit)? = null, open: () -> Unit) = HomeItem(
    album.id, album.name, subtitle, album.coverArt, open = open, play = play,
    meta = listOfNotNull(app.siansa.mix.CoverRows.songCount(album.songCount), album.year?.toString()).joinToString(" · "),
)

/** A row of albums played as one plays this many of them, in order. */
/** The least time the logo shows after a pull, so a quick load still reads as one. */

/** How long Home's random albums stay the same picks. */
private const val RANDOM_FRESH_MS = 30 * 60_000L

private const val PLAY_ALBUMS = 10

@Composable
private fun HeroMix(
    mix: Mix,
    busy: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onRegenerate: () -> Unit,
    /** The song Play carries on from, when the mix was left part-way (issue #269). */
    resume: Song? = null,
) {
    // Painted in the look chosen for Home's cards, from the mix's own colours or its first cover.
    val paint = cardPaint(tileColors(mix.selectorId), mix.songs.firstOrNull()?.cover, "heroMix", songIds = mix.songs.map { it.id })
    val white = paint.text
    Box(
        Modifier
            .fillMaxWidth()
            // The gap above it is Home's, from Arrange Home's Spacing: it had its own, whatever the slider said.
            .padding(start = Space.Page, end = Space.Page, top = bareGap())
            .clip(glassCardShape)
            .cardFill(paint, glassCardShape)
            .clickable(onClick = onOpen),
    ) {
        GlassBackdrop(mix.songs.firstOrNull()?.cover)
        Column(Modifier.padding(Space.Page)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardPicture(app.siansa.data.albumCovers(mix.songs), null, tileColors(mix.id), mix.title, Modifier.size(104.dp), songIds = mix.songs.map { it.id }, artists = artistLine(mix.songs))
                Spacer(Modifier.width(Space.Page))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (mix.aiNamed) {
                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(IconSize.Small), tint = white)
                            Spacer(Modifier.width(Space.Tight))
                        }
                        Text("Today's mix", style = TextStyles.Detail.medium, color = paint.faint)
                    }
                    WholeWordsText(mix.title, TextStyles.Headline.copy(fontWeight = FontWeight.ExtraBold), color = white, maxLines = 3)
                    Text(
                        if (resume != null) "${mix.songs.size} tracks · Play carries on from ${resume.title}" else "${mix.songs.size} tracks",
                        style = TextStyles.Small,
                        color = paint.faint,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (mix.description.isNotBlank()) {
                Spacer(Modifier.height(Space.Medium))
                Text(mix.description, style = TextStyles.Detail, color = white)
            }
            Spacer(Modifier.height(Space.Medium))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = white, strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = onRegenerate) { Icon(Icons.Rounded.Refresh, "Make a new mix", tint = white) }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onShuffle) { Icon(Icons.Rounded.Shuffle, "Shuffle", tint = white) }
                // ⏸ while this mix plays: a tap pauses it, or plays on (#562).
                val graph = LocalGraph.current
                val card = rememberCardPlay(mix.songs)
                RoundPlayButton(card.playing, if (card.playing) "Pause" else "Play", 52.dp, 30.dp, Modifier.testTag("heroPlay")) {
                    if (card.loaded) graph.player.togglePlay() else onPlay()
                }
            }
        }
    }
}

/** Today's mix with Auto update off (issue #776): nothing is made until you ask. */
@Composable
internal fun MakeTodayCard(onMake: () -> Unit) {
    Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = glassBoxFill), modifier = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = bareGap()).testTag("makeToday")) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Today's mix", style = TextStyles.Heading, fontWeight = FontWeight.SemiBold)
                Text("None made yet. Auto update is off in Settings › Mixes › Today's mix and vibes, so it's made when you ask.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(Space.Page))
            FilledTonalButton(onClick = onMake) { Text("Make it") }
        }
    }
}

@Composable
private fun BuildingCard() {
    Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = glassBoxFill), modifier = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = bareGap())) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(28.dp))
            Spacer(Modifier.width(Space.Page))
            Text("Picking today's mix…", style = TextStyles.Body)
        }
    }
}

@Composable
fun CoverMosaic(mix: Mix, modifier: Modifier = Modifier) = CoverMosaic(app.siansa.data.albumCovers(mix.songs), modifier)

/**
 * A mix's picture on its own page: the one its card had on Home when it was opened ([MixPictures]: its row's Pictures
 * look, with the cover Siansa Beats drew where that's the look), else four of its covers as before.
 */
@Composable
fun MixPagePicture(mix: Mix, modifier: Modifier = Modifier) {
    val shown = MixPictures.of(mix.id)
    if (shown == null) {
        CoverMosaic(mix, modifier)
        return
    }
    val covers = remember(mix.songs) { app.siansa.data.albumCovers(mix.songs, 6) }
    CardPicture(covers, null, tileColors(mix.id), mix.title, modifier, RoundedCornerShape(Corner.Piece), 600, names = false, style = shown.style.now,
        songIds = remember(mix.songs) { mix.songs.map { it.id } }, artists = remember(mix.songs) { artistLine(mix.songs) }, own = shown.own)
}

/**
 * A mix's page colour (issue #1672): the colour of the picture it shows. The cover Siansa Beats drew, when it shows
 * that ([drawn], its colour); else its covers' own, by the rule its picture is painted by ([pictureGround]) with the same
 * covers and the same fallback, so the page and the picture are one colour. Before, the page took a colour made up from
 * the mix's id, whatever its covers. [mix] null (not read yet): the colour made up from [id].
 */
internal fun mixPageColour(mix: Mix?, id: String, drawn: Color?, mosaic: Boolean = false, tone: (String) -> Color? = ::coverMain): Color {
    if (drawn != null) return drawn
    if (mix == null) return lerp(tileColors(id).first, Color.Black, 0.25f)
    val covers = mixPageCovers(mix, mosaic)
    val paint = pictureGround(null, null, topCover(covers, null), covers.distinct(), tileColors(mix.id), tone)
    return lerp(paint.first, Color.Black, 0.25f)
}

/**
 * The covers a mix's page picture shows (Gitar's review of #1673): with no look kept from Home ([mosaic]), the four the
 * mosaic draws, or the one it shows with fewer than four ([CoverMosaic]); else the six its card picture is made of
 * ([MixPagePicture]).
 */
internal fun mixPageCovers(mix: Mix, mosaic: Boolean): List<String> =
    if (mosaic) app.siansa.data.albumCovers(mix.songs).distinct().let { if (it.size < 4) it.take(1) else it.take(4) }
    else app.siansa.data.albumCovers(mix.songs, 6)

/**
 * The cover a mix's page takes its colour from (issue #1597, the page had the wrong colour): the
 * one Siansa Beats drew, when that's the picture the page shows. Null for any other picture: the page keeps the colour
 * of its kind of mix, which is the one its made-up pictures are drawn in.
 */
internal fun mixPageCover(shown: MixPictures.Shown?): String? = shown?.takeIf { it.style == app.siansa.data.PictureStyle.BEATS }?.own

/** Four of [covers] in a square, two by two (one when there are fewer than four). */
@Composable
fun CoverMosaic(covers: List<String?>, modifier: Modifier = Modifier) {
    @Suppress("NAME_SHADOWING") val covers = covers.filterNotNull().distinct().take(4)
    if (covers.size < 4) {
        Cover(covers.firstOrNull(), 300, modifier)
        return
    }
    Column(modifier) {
        for (row in 0 until 2) {
            Row(Modifier.weight(1f)) {
                for (col in 0 until 2) {
                    val shape = RoundedCornerShape(
                        topStart = if (row == 0 && col == 0) Corner.Piece else 0.dp,
                        topEnd = if (row == 0 && col == 1) Corner.Piece else 0.dp,
                        bottomStart = if (row == 1 && col == 0) Corner.Piece else 0.dp,
                        bottomEnd = if (row == 1 && col == 1) Corner.Piece else 0.dp,
                    )
                    Cover(covers[row * 2 + col], 150, Modifier.weight(1f).fillMaxSize(), shape)
                }
            }
        }
    }
}

/** Roll the dice (issue #347): whether it's rolling, how many rolls so far (for the die's tumble) and [roll]. */
@Stable
internal class DiceRoller {
    var rolling by mutableStateOf(false)
    var rolls by mutableIntStateOf(0)
    internal var start: () -> Unit = {}

    /** Plays a song from your library you've never played, straight away. Nothing while a roll is under way. */
    fun roll() = start()
}

/** [DiceRoller] for Home's menu (issue #872): the die tumbles in the menu button while it rolls. */
@Composable
private fun rememberDice(): DiceRoller {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val dice = remember { DiceRoller() }
    dice.start = start@{
        if (dice.rolling) return@start
        if (graph.connection.current.offline) {
            launch.notify("You're offline: rolling the dice needs the server")
            return@start
        }
        dice.rolling = true
        dice.rolls++
        buzz.tick()
        scope.launch {
            try {
                val song = graph.dice.roll()
                if (song == null) launch.notify("No songs you haven't played turned up")
                else {
                    graph.player.play(listOf(song))
                    launch.notify("Rolled: ${song.title}" + if (song.artist.isNotBlank()) " – ${song.artist}" else "")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Dice", "Couldn't roll: ${e.message}")
                launch.notify("Couldn't roll the dice: ${e.message}")
            } finally {
                dice.rolling = false
            }
        }
    }
    return dice
}

/**
 * The line under a Made for you tile (issue #338): the track count once the mix is made, otherwise what a
 * tap does ([prompt]) or why it can't be made now. Never the mix's description: that's on its own page.
 */
internal fun madeForYouCaption(trackCount: Int?, aiDown: Boolean, prompt: String): String = when {
    trackCount != null -> if (trackCount == 1) "1 track" else "$trackCount tracks"
    aiDown -> "AI backend not available :("
    else -> prompt
}

/** The songs of a pinned mix read for its picture: enough for four different covers. */
private const val PIN_COVERS = 12

/** The most shortcuts on Home, and the fewest (Settings › Home, issue #934). */
internal const val QUICK_COUNT = 8
internal const val QUICK_MIN = 2

/** How many rows of shortcut tiles can be chosen. */
internal val SHORTCUT_ROWS = 1..4

/** The most tiles the rows can hold: four rows of three. */
internal const val QUICK_MOST = 12

/** The rows [count] shortcuts take two to a row, as the row's cog shows and sets them. */
internal fun shortcutRows(count: Int): Int = ((count + 1) / 2).coerceIn(SHORTCUT_ROWS.first, SHORTCUT_ROWS.last)

/**
 * How many shortcuts Home shows for the [saved] number (2 to 8, two to a row) in the row's layout: three a row fills
 * each of its rows, so the rows chosen stay the rows shown; every other layout shows the number itself.
 */
internal fun shortcutCount(saved: Int, variant: app.siansa.data.LookVariant?): Int =
    if (variant == app.siansa.data.LookVariant.THREE) shortcutRows(saved) * 3 else saved.coerceIn(QUICK_MIN, QUICK_COUNT)

/** The album a shortcut opens ("album/123"), or null for any other page. */
internal fun recentAlbumId(route: String): String? =
    route.takeIf { it.startsWith("album/") }?.removePrefix("album/")?.substringBefore('?')?.takeIf { it.isNotBlank() }

/** Shortcuts without albums the source filter hides; [shownAlbums] null (not synced yet) keeps them all. */
internal fun shownRecents(played: List<RecentPlay>, shownAlbums: Set<String>?): List<RecentPlay> =
    if (shownAlbums == null) played else played.filter { r -> recentAlbumId(r.route)?.let { it in shownAlbums } ?: true }

/**
 * Home's shortcuts (issue #934): what was played last first, newest first, then [fill] (today's mixes, playlists,
 * recent albums) until there are [count] (2 to 8), each page once. Nothing is pinned: Liked songs is there only when it
 * was played.
 */
internal fun quickShortcuts(played: List<RecentPlay>, fill: List<RecentPlay>, count: Int, pinned: List<RecentPlay> = emptyList()): List<RecentPlay> =
    (pinned + played + fill).distinctBy { it.route }.take(count.coerceIn(QUICK_MIN, QUICK_MOST))

/**
 * Home's shortcuts with what's pinned: [pinned] first, in their order, then what [fill] chooses of
 * [recent] (played last, then the old fill), [mixes] or [playlists], until there are [count]. A mix's page ("mix/<id>")
 * already pinned by its kind ([mixKinds]: its id to its selector) isn't shown twice.
 */
internal fun pinnedShortcuts(
    pinned: List<RecentPlay>,
    fill: app.siansa.data.ShortcutFill,
    recent: List<RecentPlay>,
    mixes: List<RecentPlay>,
    playlists: List<RecentPlay>,
    count: Int,
    mixKinds: Map<String, String> = emptyMap(),
): List<RecentPlay> {
    val chosen = when (fill) {
        app.siansa.data.ShortcutFill.RECENT -> recent
        app.siansa.data.ShortcutFill.MIXES -> mixes
        app.siansa.data.ShortcutFill.PLAYLISTS -> playlists
        app.siansa.data.ShortcutFill.NONE -> emptyList()
    }
    val pinnedRoutes = pinned.mapTo(HashSet()) { it.route }
    val rest = chosen.filterNot { r ->
        val kind = r.route.takeIf { it.startsWith("mix/") }?.let { mixKinds[it.removePrefix("mix/")] }
        kind != null && app.siansa.data.shortcutRoute(r.route, kind) in pinnedRoutes
    }
    return quickShortcuts(rest, emptyList(), count, pinned)
}

/**
 * A section of Home as one list item, with its title shown or not as set in Arrange Home (issue #961).
 */
internal fun androidx.compose.foundation.lazy.LazyListScope.titledItem(
    titleShown: Boolean,
    key: Any,
    // Tiles of the row when it's set to the shortcut grid.
    gridSize: Int = GRID_LOOK_MOST,
    // How its coloured cards are painted.
    cardLook: CardLook = CardLook.DEFAULT,
    // As a carousel: each name and its details on the cover, not under the row.
    // Where its cards show their names.
    names: app.siansa.data.CardNames = app.siansa.data.CardNames.AUTO,
    // As a carousel: big, compact or small.
    crateSize: app.siansa.data.CrateSize = app.siansa.data.CrateSize.BIG,
    // Its look's own layout: shortcut tiles, a featured cover grid, a hero banner.
    variant: app.siansa.data.LookVariant? = null,
    // How its cards' pictures show: a mosaic, one cover, its colours…
    picture: app.siansa.data.PictureStyle = app.siansa.data.PictureStyle.AUTO,
    // How the cards at a hero's foot show theirs.
    heroCardPicture: app.siansa.data.PictureStyle = app.siansa.data.PictureStyle.AUTO,
    // Whether its cards show their lines.
    lines: Boolean = true,
    // Where its pictures' colours come from.
    pictureColours: app.siansa.data.PictureColours = app.siansa.data.PictureColours.COVERS,
    // The row's own colour, for its shortcut tiles; null keeps them plain (#1261).
    shortcutLook: CardLook? = null,
    // As a cover grid: its columns and rows (#1263).
    coverGrid: app.siansa.data.CoverGridSize = app.siansa.data.CoverGridSize.DEFAULT,
    // What its height is kept by ([keepRowHeight]): one of your cards' changes with the card, so a card set to a
    // smaller look is that small at once.
    heightKey: String = key.toString(),
    content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit,
) = item(key = key) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalSectionTitleShown provides titleShown, LocalGridSize provides gridSize, LocalCardLook provides cardLook.now,
        LocalCrateNamesOnCover provides (names == app.siansa.data.CardNames.ON), LocalCardNames provides names, LocalCrateSize provides crateSize, LocalLookVariant provides variant, LocalPictureStyle provides picture.now, LocalHeroCardPictures provides heroCardPicture.now, LocalCardLines provides lines, LocalPictureColours provides pictureColours.now, LocalShortcutLook provides shortcutLook?.now, LocalCoverGridSize provides coverGrid,
    ) {
        // As tall as it was while it loads: the page is laid out as it was left. In a column, as
        // a list's item sets what it holds one under the other.
        val scope = this
        Column(Modifier.keepRowHeight(heightKey)) { scope.content() }
    }
}

/** One of Home's own rows, as tall as it was while it loads ([keepRowHeight]): the page is laid out as it was left. */
internal fun androidx.compose.foundation.lazy.LazyListScope.heldItem(
    key: String,
    content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit,
) = item(key = key, contentType = key) {
    val scope = this
    Column(Modifier.keepRowHeight(key)) { scope.content() }
}

/** What a shortcut is, under its name on a big tile: "Mix", "Album", "Your hearts"… */
internal fun shortcutKind(route: String): String = when {
    route == "liked" -> "Your hearts"
    route.startsWith("mix/") || route.startsWith(app.siansa.data.LATEST_MIX) -> "Mix"
    route.startsWith("book/") -> "Book"
    route.startsWith("album/") -> "Album"
    route.startsWith("playlist/") -> "Playlist"
    route.startsWith("artist/") -> "Artist"
    route.startsWith("radio/") -> "Radio"
    route.startsWith("blend/") -> "Blend"
    route.startsWith("mood/") -> "Mood"
    route.startsWith("genre") -> "Genre"
    else -> ""
}

/** What a card's row height on Home is kept by: the card as it is now, so any change to it starts over. */
internal fun cardHeightKey(card: app.siansa.mix.PinnedCard): String = "pinned-${card.id}-${card.hashCode()}"
