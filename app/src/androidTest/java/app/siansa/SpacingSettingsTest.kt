package app.siansa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siansa.net.SourceKind
import app.siansa.playback.EqPreset
import app.siansa.ui.ArrangeList
import app.siansa.ui.EqPresetRow
import app.siansa.ui.HubRow
import app.siansa.ui.SiansaTheme
import app.siansa.ui.SourceRow
import app.siansa.ui.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Even spacing, measured on a real screen: Settings and its pages, Style, Themes and the first-run source picker. Shared setup in [SpacingCheck]. */
@RunWith(AndroidJUnit4::class)
class SpacingSettingsTest : SpacingCheck() {
    /** Equaliser page: the preset chips sit evenly between the "Preset" heading and the line below them. */
    @Test fun equaliserPresetChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.fillMaxWidth().height(24.dp).testTag("heading"))
                    EqPresetRow(EqPreset.FLAT) { }
                    Box(Modifier.fillMaxWidth().height(1.dp).testTag("divider"))
                }
            }
        }
        val heading = compose.onNodeWithTag("heading").getBoundsInRoot()
        // The chip's label can sit in the unmerged tree only, depending on how the chip merges it.
        val chip = compose.onNode(hasClickAction() and hasAnyDescendant(hasText("Flat")), useUnmergedTree = true).getBoundsInRoot()
        val divider = compose.onNodeWithTag("divider").getBoundsInRoot()
        assertEven("Equaliser preset chips", chip.top - heading.bottom, divider.top - chip.bottom)
    }

    /** Themes: the rows of colour swatches are one even gap apart (issue #148). */
    @Test fun themeSwatchRowsAreEvenlySpaced() {
        compose.setContent { SiansaTheme { app.siansa.ui.SwatchGridForTest() } }
        val first = compose.onNodeWithText("Siansa").getBoundsInRoot()
        val second = compose.onNodeWithText("Sunset").getBoundsInRoot()
        val grid = compose.onNodeWithTag("swatches").getBoundsInRoot()
        assertEven("Swatch rows", second.top - first.bottom, app.siansa.ui.SWATCH_GAP, tolerance = 1.dp)
        // The grid ends with the second row: no gap left below it.
        assertEven("Swatch grid end", grid.bottom - second.bottom, 0.dp, tolerance = 1.dp)
    }

    /** "Your colour" picker: hue slider, quick picks, colour code, opacity and previews are one even gap apart (issues #148, #181). */
    @Test fun yourColourPickerIsEvenlySpaced() {
        compose.setContent { SiansaTheme { app.siansa.ui.YourColourPicker(0xFF0E9AA7.toInt(), onCancel = {}, onUse = {}) } }
        val hue = compose.onNodeWithTag("hue").getBoundsInRoot()
        val quick = compose.onNodeWithTag("quick").getBoundsInRoot()
        val hex = compose.onNodeWithTag("hex").getBoundsInRoot()
        val opacity = compose.onNodeWithTag("opacity").getBoundsInRoot()
        val previews = compose.onNodeWithTag("previews").getBoundsInRoot()
        val gap = app.siansa.ui.PICKER_GAP
        assertEven("Hue slider to quick picks", quick.top - hue.bottom, gap, tolerance = 1.dp)
        assertEven("Quick picks to colour code", hex.top - quick.bottom, gap, tolerance = 1.dp)
        // The text field reserves a little room above it for its floating label.
        assertEven("Colour code to opacity", opacity.top - hex.bottom, gap, tolerance = 1.dp)
        assertEven("Opacity to previews", previews.top - opacity.bottom, gap, tolerance = 1.dp)
    }

    /** Crossfade and levelling: the source and crossfade chips sit evenly between their heading and the hint below (issue #60). */
    @Test fun crossfadeChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(verticalArrangement = Arrangement.spacedBy(app.siansa.ui.CROSSFADE_GAP)) {
                    Box(Modifier.fillMaxWidth().height(24.dp).testTag("heading"))
                    app.siansa.ui.LoudnessSourceRow(app.siansa.playback.LoudnessSource.TAGS) { }
                    Box(Modifier.fillMaxWidth().height(16.dp).testTag("hint"))
                    app.siansa.ui.CrossfadeModeRow(app.siansa.playback.CrossfadeMode.OFF) { }
                    Box(Modifier.fillMaxWidth().height(16.dp).testTag("hint2"))
                }
            }
        }
        val heading = compose.onNodeWithTag("heading").getBoundsInRoot()
        val source = compose.onNode(hasClickAction() and hasAnyDescendant(hasText("Song tags")), useUnmergedTree = true).getBoundsInRoot()
        val hint = compose.onNodeWithTag("hint").getBoundsInRoot()
        assertEven("Loudness source chips", source.top - heading.bottom, hint.top - source.bottom)
        val mode = compose.onNode(hasClickAction() and hasAnyDescendant(hasText("Smart")), useUnmergedTree = true).getBoundsInRoot()
        val hint2 = compose.onNodeWithTag("hint2").getBoundsInRoot()
        assertEven("Crossfade chips", mode.top - hint.bottom, hint2.top - mode.bottom)
    }

    /** Today's mix tuning (issue #776): a row of chips sits evenly between its label and the next label. */
    @Test fun todaysMixTuningChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    app.siansa.ui.TuningRow("Songs", 40, app.siansa.data.DailyMix.LENGTHS, { "$it" }, "dailyLength") { }
                    app.siansa.ui.TuningRow("Surprise", null, listOf(0, 15, 30), { "$it %" }, "dailySurprise") { }
                }
            }
        }
        val songs = compose.onNodeWithText("Songs").getBoundsInRoot()
        val chips = compose.onNodeWithTag("dailyLength").getBoundsInRoot()
        val surprise = compose.onNodeWithText("Surprise").getBoundsInRoot()
        assertEven("Tuning chips", chips.top - songs.bottom, surprise.top - chips.bottom)
    }

    /** A folded settings section (issue #776): the arrow is centred on the heading, open or folded. */
    @Test fun foldSectionArrowIsCentredOnItsHeading() {
        // The real default, not a forced one (issue #780): nothing remembered for this section yet.
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        app.siansa.ui.FoldMemory.setFolded(context, "radio", false)
        compose.setContent {
            SiansaTheme {
                Column {
                    app.siansa.ui.FoldSection("Song radio", "A little", tag = "radio") { Box(Modifier.fillMaxWidth().height(40.dp).testTag("radio-content")) }
                }
            }
        }
        val header = compose.onNodeWithTag("section-radio-header").getBoundsInRoot()
        // Open by default (issue #780): the body is there and the arrow says Fold; a tap folds it.
        val arrow = compose.onNode(hasContentDescription("Fold Song radio"), useUnmergedTree = true).getBoundsInRoot()
        assertEven("Fold arrow centred", arrow.top - header.top, header.bottom - arrow.bottom, 2.dp)
        compose.onNodeWithTag("radio-content").assertExists()
        compose.onNodeWithTag("section-radio-header").performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithTag("radio-content").fetchSemanticsNodes().isEmpty())
        // Folded once, it stays folded the next time the page opens.
        assertTrue(app.siansa.ui.FoldMemory.isFolded(context, "radio"))
        app.siansa.ui.FoldMemory.setFolded(context, "radio", false)
    }

    /** Settings › Streaming & storage › Image cache (the owner, 13 Nov: a slider): the slider sits evenly between its label and Clear. */
    @Test fun imageCacheSliderIsEvenlySpaced() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme {
                    Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) { app.siansa.ui.ImageCacheSection() }
                }
            }
        }
        // "In use" is worked out in the background and comes in above the label, moving everything down a line: wait
        // for it, or it can land between two of the readings below (48 dp above but 12 below, issue #800).
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("In use", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        val label = compose.onNodeWithTag("imageCacheLabel").getBoundsInRoot()
        val slider = compose.onNodeWithTag("imageCacheSlider").getBoundsInRoot()
        val clear = compose.onNodeWithTag("imageCacheClear").getBoundsInRoot()
        assertEven("Image cache slider", slider.top - label.bottom, clear.top - slider.bottom)
        // The size beside the slider is centred on it.
        val size = compose.onNodeWithTag("imageCacheSize").getBoundsInRoot()
        assertEven("Image cache size against its slider", size.top - slider.top, slider.bottom - size.bottom, 1.dp)
    }

    /** A music server being added (issue #828): the server type chips sit evenly between their label and the hint. */
    @Test fun newServerTypeChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(verticalArrangement = Arrangement.spacedBy(app.siansa.ui.Space.Small)) {
                    app.siansa.ui.ServerKindChips(app.siansa.net.SourceKind.JELLYFIN) { }
                    app.siansa.ui.Hint(app.siansa.net.SourceKind.JELLYFIN.detail)
                }
            }
        }
        val label = compose.onNodeWithText("Server type").getBoundsInRoot()
        val chips = compose.onNodeWithTag("serverKinds").getBoundsInRoot()
        val hint = compose.onNodeWithText(app.siansa.net.SourceKind.JELLYFIN.detail).getBoundsInRoot()
        assertEven("Server type chips", chips.top - label.bottom, hint.top - chips.bottom)
    }

    /** The server form's API key (issue #493): its hint sits evenly between the password and the key field. */
    @Test fun apiKeyHintIsEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    Box(Modifier.testTag("password")) { app.siansa.ui.SecretField("Password", "") { } }
                    app.siansa.ui.ApiKeyField(app.siansa.data.AppSettings()) { }
                }
            }
        }
        val password = compose.onNodeWithTag("password").getBoundsInRoot()
        val hint = compose.onNodeWithText("API key, if your server gives you one", substring = true).getBoundsInRoot()
        val key = compose.onNodeWithTag("apiKey").getBoundsInRoot()
        assertEven("API key hint", hint.top - password.bottom, key.top - hint.bottom)
    }

    /** Theme › Status bar (issue #681; a fold since 13 Nov): its chips sit evenly between the lead line and the hint. */
    @Test fun topBarChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.TopBarChoice(app.siansa.data.TopBarStyle.BLACK) { }
            }
        }
        val title = compose.onNodeWithText("The clock and battery at the top of the screen.").getBoundsInRoot()
        val chips = compose.onNodeWithTag("topBar-HIDDEN").getBoundsInRoot()
        val hint = compose.onNodeWithText(app.siansa.data.TopBarStyle.BLACK.hint).getBoundsInRoot()
        assertEven("Top bar chips", chips.top - title.bottom, hint.top - chips.bottom)
    }

    /** Crossfade and levelling: the Off / Track / Album chips sit evenly between their heading and hint (issue #214). */
    @Test fun levellingChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(verticalArrangement = Arrangement.spacedBy(app.siansa.ui.CROSSFADE_GAP)) {
                    Box(Modifier.fillMaxWidth().height(24.dp).testTag("heading"))
                    app.siansa.ui.ReplayGainRow(app.siansa.data.ReplayGainMode.TRACK) { }
                    Box(Modifier.fillMaxWidth().height(16.dp).testTag("hint"))
                }
            }
        }
        val heading = compose.onNodeWithTag("heading").getBoundsInRoot()
        val chip = compose.onNode(hasClickAction() and hasAnyDescendant(hasText("Album")), useUnmergedTree = true).getBoundsInRoot()
        val hint = compose.onNodeWithTag("hint").getBoundsInRoot()
        assertEven("Levelling chips", chip.top - heading.bottom, hint.top - chip.bottom)
    }

    /** Settings › Playback › Song radio (issue #256): the three drift chips sit the same distance apart. */
    @Test fun radioDriftChipsAreEvenlySpaced() {
        compose.setContent { SiansaTheme { app.siansa.ui.RadioDriftChips(app.siansa.mix.RadioDrift.SOME) { } } }
        val chips = app.siansa.mix.RadioDrift.entries.map { compose.onNodeWithTag("radioDrift-${it.name}").getBoundsInRoot() }
        val gaps = chips.zipWithNext().map { (a, b) -> b.left - a.right }
        gaps.zipWithNext().forEach { (a, b) -> assertEven("Gap between drift chips", a, b, 1.dp) }
    }

    /** Settings › Playback › Keep playing (issue #337): Off, Steady and DJ sit the same distance apart. */
    @Test fun keepPlayingChipsAreEvenlySpaced() {
        compose.setContent { SiansaTheme { app.siansa.ui.ContinuousChips(app.siansa.mix.ContinuousMode.STEADY) { } } }
        val chips = app.siansa.mix.ContinuousMode.entries.map { compose.onNodeWithTag("continuousPlay-${it.name}").getBoundsInRoot() }
        val gaps = chips.zipWithNext().map { (a, b) -> b.left - a.right }
        gaps.zipWithNext().forEach { (a, b) -> assertEven("Gap between keep playing chips", a, b, 1.dp) }
    }

    /** Settings › Playback › Load songs ahead (issue #254): the choices sit the same distance apart. */
    @Test fun preloadChipsAreEvenlySpaced() {
        compose.setContent { SiansaTheme { androidx.compose.foundation.layout.Column { app.siansa.ui.PreloadRow("On Wi-Fi", 2, "preload-wifi") { } } } }
        val chips = app.siansa.playback.Preload.CHOICES.map { compose.onNodeWithTag("preload-wifi-$it").getBoundsInRoot() }
        val gaps = chips.zipWithNext().map { (a, b) -> b.left - a.right }
        gaps.zipWithNext().forEach { (a, b) -> assertEven("Gap between preload choices", a, b, 1.dp) }
    }

    /** Settings › Scrobbling (issue #270): the share choices sit the same distance apart. */
    @Test fun scrobblePercentChipsAreEvenlySpaced() {
        compose.setContent { SiansaTheme { app.siansa.ui.ScrobblePercentChips(50) { } } }
        val chips = app.siansa.scrobble.SCROBBLE_PERCENTS.map { compose.onNodeWithTag("scrobblePercent-$it").getBoundsInRoot() }
        val gaps = chips.zipWithNext().map { (a, b) -> b.left - a.right }
        gaps.zipWithNext().forEach { (a, b) -> assertEven("Gap between scrobble choices", a, b, 1.dp) }
    }

    /** Themes › Accent colour (issues #313, #404): the colours sit in even columns, four to a row. */
    @Test fun selectionSwatchesAreEven() {
        compose.setContent { SiansaTheme { app.siansa.ui.SelectionSwatches(app.siansa.ui.SelectionColour.THEME, onPick = {}) } }
        val names = listOf("THEME", "AMBER", "VIOLET", "BLUE", "TEAL")
        val b = names.map { compose.onNodeWithTag("selection-$it").getBoundsInRoot() }
        assertEven("Even columns", b[1].left - b[0].left, b[2].left - b[1].left, 1.dp)
        assertEven("Fifth under first", b[4].left - b[0].left, 0.dp, 1.dp)
        assertTrue("fifth on the next row", b[4].top > b[0].top)
    }

    /** Style › Mini Player and Nav Bar (issue #372): the arrange rows sit evenly, one step apart. */
    @Test fun styleArrangeRowsAreEven() {
        compose.setContent {
            SiansaTheme {
                ArrangeList(
                    order = listOf("a", "b", "c", "d"),
                    shown = setOf("a", "b", "c"),
                    label = { it },
                    icon = { Icons.Rounded.Palette },
                    key = { it },
                    canHide = { true },
                    canShowMore = true,
                    onChange = { _, _ -> },
                )
            }
        }
        val rows = compose.onAllNodesWithTag("arrangeRow").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(4, rows.size)
        val gaps = rows.zipWithNext { a, b -> with(compose.density) { (b.top - a.bottom).toDp() } }
        gaps.forEach { assertEven("Arrange rows", gaps[0], it, 1.dp) }
    }

    /** Settings (the owner, 13 Nov): every tile is one height, the two in a row a small step apart, the rows the same. */
    @Test fun settingsTilesAreOneHeightAndEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.HubTiles(listOf(
                        app.siansa.ui.HubTile(Icons.Rounded.Palette, "Playback", "a"),
                        app.siansa.ui.HubTile(Icons.Rounded.Palette, "Mixes", "b"),
                        app.siansa.ui.HubTile(Icons.Rounded.Palette, "Discovery", "c"),
                        app.siansa.ui.HubTile(Icons.Rounded.Palette, "Scrobbling", "d"),
                    )) { }
                }
            }
        }
        val tiles = compose.onAllNodesWithTag("hubTile").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(4, tiles.size)
        fun dp(px: Float) = with(compose.density) { px.toDp() }
        tiles.forEach { assertEven("Tile heights", dp(tiles[0].height), dp(it.height), 1.dp) }
        assertEven("Tile widths", dp(tiles[0].width), dp(tiles[1].width), 1.dp)
        assertEven("Gap between the two tiles of a row", dp(tiles[1].left - tiles[0].right), Space.Small, 1.dp)
        assertEven("Gap between rows", dp(tiles[2].top - tiles[0].bottom), Space.Small, 1.dp)
        assertEven("The rows line up", dp(tiles[2].left), dp(tiles[0].left), 1.dp)
    }

    /**
     * Settings' services (the owner, 13 Nov): the tiles are one height and a small step apart, a lone last one spans
     * the row, and the card's margin above its label is the margin below its tiles (Manage is no taller than the label).
     */
    @Test fun settingsServiceTilesAreEven() {
        val s = app.siansa.data.AppSettings(
            navidromeUrl = "https://music.example", navidromeUser = "max", navidromePassword = "x",
            beatsUrl = "http://beats:8090", audiobookshelfUrl = "http://abs", audiobookshelfToken = "t",
            lastFmEnabled = true, lastFmApiKey = "k", lastFmSecret = "s",
        )
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.ServicesCard(s, mapOf("beats" to app.siansa.ui.ServiceCheck(true, "Connected"), "lastfm" to app.siansa.ui.ServiceCheck(false, "Not signed in"))) { }
                }
            }
        }
        val beats = compose.onNodeWithTag("hubService-beats").getBoundsInRoot()
        val books = compose.onNodeWithTag("hubService-books").getBoundsInRoot()
        val lastfm = compose.onNodeWithTag("hubService-lastfm").getBoundsInRoot()
        assertEven("Service tile heights", beats.bottom - beats.top, books.bottom - books.top, 1.dp)
        assertEven("Service tile widths", beats.right - beats.left, books.right - books.left, 1.dp)
        assertEven("Gap between service tiles", books.left - beats.right, Space.Small, 1.dp)
        assertEven("Gap between service rows", lastfm.top - beats.bottom, Space.Small, 1.dp)
        // Three services: the last tile spans the row.
        assertEven("A lone tile spans the row", lastfm.right, books.right, 1.dp)
        val card = compose.onNodeWithTag("hubServices").getBoundsInRoot()
        val label = compose.onNodeWithText("SERVICES").getBoundsInRoot()
        assertEven("The card's margins", label.top - card.top, card.bottom - lastfm.bottom, Space.Tight)
    }

    /** First run (issue #113): every source in the picker is one row height, the text centred against its icon. */
    @Test fun sourceRowsAreOneHeight() {
        compose.setContent { MusicSourceRows() }
        val rows = SourceKind.entries.map { compose.onNodeWithTag("source-${it.name}").getBoundsInRoot() }
        rows.forEach { assertEven("Source rows", rows[0].bottom - rows[0].top, it.bottom - it.top, 1.dp) }
        val gaps = rows.zipWithNext { a, b -> b.top - a.bottom }
        gaps.forEach { assertEven("Gap between source rows", gaps[0], it, 1.dp) }
    }

    /** Settings › Connections (issue #665): folded cards are one height, evenly spaced, the page margin from the edges. */
    @Test fun connectionCardsAreEven() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(app.siansa.ui.Space.Page), verticalArrangement = Arrangement.spacedBy(app.siansa.ui.Space.Small)) {
                    listOf("a" to "Navidrome", "b" to "Audiobookshelf", "c" to "AudioMuse-AI").forEach { (key, title) ->
                        app.siansa.ui.FoldCard(androidx.compose.material.icons.Icons.Rounded.Settings, title, "Set up", expanded = false, onToggle = {}, tag = "fold-$key") { }
                    }
                }
            }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        val cards = listOf("a", "b", "c").map { compose.onNodeWithTag("fold-$it").getBoundsInRoot() }
        cards.forEach { assertEven("Card height", cards[0].bottom - cards[0].top, it.bottom - it.top, 1.dp) }
        assertEven("Gap between cards", cards[1].top - cards[0].bottom, cards[2].top - cards[1].bottom, 1.dp)
        assertEven("Card margins", cards[0].left - screen.left, screen.right - cards[0].right, 1.dp)
    }

    @androidx.compose.runtime.Composable
    private fun MusicSourceRows() {
        SiansaTheme { Column { SourceKind.entries.forEach { SourceRow(it) { } } } }
    }

    /** How mixing works (issue #916): the open-in-browser icon sits centred beside the heading and hint. */
    @Test fun mixingDocsLinkIsCentred() {
        compose.setContent { SiansaTheme { Column(Modifier.padding(Space.Page)) { app.siansa.ui.MixingDocsLink() } } }
        val row = compose.onNodeWithTag("mixingDocs").getBoundsInRoot()
        val icon = compose.onNode(hasContentDescription("Opens in the browser"), useUnmergedTree = true).getBoundsInRoot()
        assertEven("Icon above and below", icon.top - row.top, row.bottom - icon.bottom, 2.dp)
    }

    /** Settings › Style › Home: the shortcut count sits level with its slider (issue #934). */
    @Test fun shortcutCountIsLevelWithItsSlider() {
        compose.setContent { SiansaTheme { app.siansa.ui.ShortcutCountRow(6) {} } }
        val slider = compose.onNodeWithTag("homeShortcuts").getBoundsInRoot()
        val count = compose.onNodeWithTag("homeShortcutsCount").getBoundsInRoot()
        assertEven("Count above and below", count.top - slider.top, slider.bottom - count.bottom, 2.dp)
    }

    /** Mix settings (the owner, 22 Nov): the mixes' lines one height, each with the same margin left and right of its part. */
    @Test fun mixSettingsLinesAreEven() {
        fun on(name: String) = app.siansa.net.BeatsMixSettings.Setting(name, app.siansa.net.BeatsMixSettings.Kind.ON, name, 0, 0, app.siansa.net.BeatsMixSettings.Value(on = true))
        val settings = listOf("now", "daily", "repeat", "rediscover", "new").map(::on)
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.MixSettingsBody(app.siansa.net.BeatsMixSettings.Settings("max", settings, settings.associate { it.name to it.default }, 7), null, emptyList(), save = { _, _ -> })
                }
            }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        val lines = listOf("now", "daily", "repeat", "rediscover", "new").map { compose.onNodeWithTag("mixLine-$it").getBoundsInRoot() }
        val height = lines[0].bottom - lines[0].top
        lines.forEach {
            assertEven("Mix settings: each line as tall as the first", it.bottom - it.top, height, 1.dp)
            assertEven("Mix settings: a line's margins", it.left - screen.left, screen.right - it.right, 1.dp)
        }
    }

    /** Playback's Sound quality part (the owner, 22 Nov): Untouched playback's switch row starts where its heading does and spans the page. */
    @Test fun untouchedPlaybackSitsInThePagesMargins() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page).testTag("soundQuality")) {
                    app.siansa.ui.Heading("Sound quality")
                    app.siansa.ui.SwitchRow("Untouched playback", app.siansa.ui.UNTOUCHED_HINT, true, tag = "untouchedPlayback") {}
                }
            }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        val row = compose.onNodeWithTag("untouchedPlayback").getBoundsInRoot()
        assertEven("Untouched playback: the margins left and right", row.left - screen.left, screen.right - row.right, 1.dp)
        assertEven("Untouched playback: the page's margin", row.left - screen.left, Space.Page, 1.dp)
    }

    /** Playback's Fades (issue #1368; sliders, the owner, 25 Nov): both rows alike, each name on one line, the sliders ending together, each value at the right. */
    @Test fun fadeSlidersLineUp() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.FoldSection("Fades", "In 250 ms · out 150 ms", startOpen = true) {
                        app.siansa.ui.FadesBody(app.siansa.data.AppSettings()) { _, _ -> }
                    }
                }
            }
        }
        val inRow = compose.onNodeWithTag("fadeInRow").getBoundsInRoot()
        val outRow = compose.onNodeWithTag("fadeOutRow").getBoundsInRoot()
        val inBar = compose.onNodeWithTag("fadeIn").getBoundsInRoot()
        val outBar = compose.onNodeWithTag("fadeOut").getBoundsInRoot()
        val inValue = compose.onNodeWithTag("fadeInValue").getBoundsInRoot()
        val outValue = compose.onNodeWithTag("fadeOutValue").getBoundsInRoot()
        assertEven("Fades: both rows as tall", inRow.bottom - inRow.top, outRow.bottom - outRow.top, 1.dp)
        assertEven("Fades: each name on one line", compose.onNodeWithTag("fadeOutLabel").getBoundsInRoot().let { it.bottom - it.top },
            compose.onNodeWithTag("fadeInLabel").getBoundsInRoot().let { it.bottom - it.top }, 1.dp)
        assertEven("Fades: the sliders end at the same place", inBar.right, outBar.right, 1.dp)
        assertEven("Fades: the sliders start together", inBar.left, outBar.left, 1.dp)
        assertEven("Fades: the values end at the row's edge", inValue.right, inRow.right, 1.dp)
        assertEven("Fades: both values end alike", inValue.right, outValue.right, 1.dp)
    }

    /** The floating bar's three sliders (Opacity, Mini player size, Mini player opacity) sit one even gap apart (the owner, 4 Dec). */
    @Test fun floatingBarSlidersAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.NavBarChoice(
                    app.siansa.data.NavBarStyle.FLOATING, labels = true, fold = true, swipe = true,
                    onStyle = {}, onLabels = {}, onFold = {}, onSwipe = {},
                )
            }
        }
        val glass = compose.onNodeWithTag("floatingGlass").getBoundsInRoot()
        val size = compose.onNodeWithTag("floatingMiniSize").getBoundsInRoot()
        val miniGlass = compose.onNodeWithTag("floatingMiniGlass").getBoundsInRoot()
        assertEven("Glass to mini player size", size.top - glass.bottom, miniGlass.top - size.bottom, tolerance = 1.dp)
    }
}
