package app.siansa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siansa.net.SourceKind
import app.siansa.playback.EqPreset
import app.siansa.ui.ArrangeList
import app.siansa.ui.EqPresetRow
import app.siansa.ui.SiansaTheme
import app.siansa.ui.Space
import app.siansa.ui.endBehindBars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Even spacing, measured on a real screen: Settings and its pages, Style, Themes and the first-run source picker. Shared setup in [SpacingCheck]. */
@RunWith(AndroidJUnit4::class)
class SpacingSettingsTest : SpacingCheck() {
    /** The choices of a bar ([tags]) are as wide as each other, a small step apart, and a touch high. */
    private fun assertBarIsEven(what: String, tags: List<String>) {
        val boxes = tags.map { compose.onNodeWithTag(it).getBoundsInRoot() }
        boxes.zipWithNext().forEach { (a, b) ->
            assertEven("$what: the choices are as wide", a.right - a.left, b.right - b.left, 1.dp)
            assertEven("$what: the gap between choices", b.left - a.right, Space.Tight, 1.dp)
        }
        assertTrue("$what: a choice is lower than a touch", boxes.all { it.bottom - it.top >= 44.dp })
        // As tall as each other, top to bottom: a name on two lines doesn't leave the picked one short (issue #1595).
        boxes.zipWithNext().forEach { (a, b) ->
            assertEven("$what: the choices start as high", a.top, b.top, 1.dp)
            assertEven("$what: the choices are as tall", a.bottom - a.top, b.bottom - b.top, 1.dp)
        }
    }

    /**
     * A slider row ([tag]): its name starts and its value ends at the row's edges, both above the slider. (The slider's
     * own box is wider than what's drawn of it, by the room its handle needs, so the row is what's measured.)
     */
    private fun assertSliderRowLinesUp(what: String, tag: String) {
        val row = compose.onNodeWithTag(tag).getBoundsInRoot()
        val bar = compose.onNodeWithTag("${tag}Slider").getBoundsInRoot()
        val value = compose.onNodeWithTag("${tag}Value", useUnmergedTree = true).getBoundsInRoot()
        val name = compose.onNodeWithTag("${tag}Label", useUnmergedTree = true).getBoundsInRoot()
        assertEven("$what: the value ends with the row", value.right, row.right, 1.dp)
        assertEven("$what: the name starts with the row", name.left, row.left, 1.dp)
        assertEven("$what: the slider is centred under them", bar.left - row.left, row.right - bar.right, 1.dp)
        assertTrue("$what: the value is above the slider", value.bottom <= (bar.top + bar.bottom) / 2)
    }

    /**
     * "Your colour" (issue #1796): with the accent matching the theme, Use this colour is in the colour being picked,
     * and turns to a new one as soon as it's tapped.
     */
    @Test fun thePickersButtonTakesThePickedColour() {
        compose.setContent {
            SiansaTheme(app.siansa.ui.ThemeChoice(mode = app.siansa.ui.ThemeMode.DARK, selection = app.siansa.ui.SelectionColour.THEME)) {
                androidx.compose.material3.Surface {
                    app.siansa.ui.YourColourPicker(0xFF0E9AA7.toInt(), onCancel = {}, onUse = {}, modifier = Modifier.padding(Space.Page))
                }
            }
        }
        fun buttonColour(): Int {
            val image = compose.onNodeWithTag("useColour").captureToImage().asAndroidBitmap()
            // A point on the button's fill, clear of its words: a little in from its left end.
            return image.getPixel(image.width / 12, image.height / 2)
        }
        fun hue(argb: Int): Float = FloatArray(3).also { android.graphics.Color.colorToHSV(argb, it) }[0]
        val teal = buttonColour()
        assertTrue("Teal to start: ${hue(teal)}", hue(teal) in 150f..210f)
        compose.onNodeWithContentDescription("#D81B60").performClick()
        compose.waitForIdle()
        val pink = buttonColour()
        assertTrue("Pink once pink is picked: ${hue(pink)}", hue(pink) >= 300f || hue(pink) <= 15f)
    }

    /** Equaliser page: the preset's row sits evenly between the "Preset" heading and the line below it. */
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
        val row = compose.onNodeWithTag("eqPreset").getBoundsInRoot()
        val divider = compose.onNodeWithTag("divider").getBoundsInRoot()
        assertEven("Equaliser preset", row.top - heading.bottom, divider.top - row.bottom)
    }

    /** Playback: Measured by and Crossfade are bars, their choices as wide as each other (issue #60; bars since 6 Dec). */
    @Test fun crossfadeChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.LoudnessSourceRow(app.siansa.playback.LoudnessSource.TAGS) { }
                    app.siansa.ui.CrossfadeModeRow(app.siansa.playback.CrossfadeMode.OFF) { }
                }
            }
        }
        assertBarIsEven("Measured by", app.siansa.playback.LoudnessSource.entries.map { "loudnessSource-${it.name}" })
        assertBarIsEven("Crossfade", app.siansa.playback.CrossfadeMode.entries.map { "crossfadeMode-${it.name}" })
    }

    /** Today's mix tuning (issue #776): each row a touch high, the two a small step apart. */
    @Test fun todaysMixTuningChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    app.siansa.ui.TuningRow("Songs", 40, app.siansa.data.DailyMix.LENGTHS, { "$it" }, "dailyLength") { }
                    app.siansa.ui.TuningRow("Surprise", null, listOf(0, 15, 30, 45, 60), { "$it %" }, "dailySurprise") { }
                    Box(Modifier.fillMaxWidth().height(1.dp).testTag("end"))
                }
            }
        }
        val songs = compose.onNodeWithTag("dailyLength").getBoundsInRoot()
        val surprise = compose.onNodeWithTag("dailySurprise").getBoundsInRoot()
        val end = compose.onNodeWithTag("end").getBoundsInRoot()
        assertEven("Tuning rows", surprise.top - songs.bottom, end.top - surprise.bottom)
        assertTrue(songs.bottom - songs.top >= 44.dp)
    }

    /** Home's mixes made by this phone alone: the words, then its two rows, at the same edges. */
    @Test fun thePhonesOwnMixesPanelLinesUp() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.HomesMixesPanel(false, autoUpdate = true, smoothRun = true, moment = "3 on", alone = true, onMixSettings = {}, onMoment = {}, onVibes = {}, onSmoothRun = {})
                }
            }
        }
        val vibes = compose.onNodeWithTag("radiosVibes").getBoundsInRoot()
        val moment = compose.onNodeWithTag("radiosMoment").getBoundsInRoot()
        assertEven("The two rows start at the same edge", vibes.left, moment.left, 1.dp)
        assertEven("The two rows end at the same edge", vibes.right, moment.right, 1.dp)
        assertTrue("A row is lower than a touch", vibes.bottom - vibes.top >= 44.dp && moment.bottom - moment.top >= 44.dp)
    }

    /** Issue #1981: the row that adds the ready-made cards sits under the one that sets a sound service up, as its twin. */
    @Test fun theReadyMadeCardsRowIsEvenWithTheRowAboveIt() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.MixesWithoutSound(beats = true) { }
                    app.siansa.ui.StarterCardsLink { }
                }
            }
        }
        val setUp = compose.onNodeWithTag("mixesSetUpSound").getBoundsInRoot()
        val cards = compose.onNodeWithTag("mixesStarterCards").getBoundsInRoot()
        assertEven("The two rows start at the same edge", setUp.left, cards.left, 1.dp)
        assertEven("The two rows end at the same edge", setUp.right, cards.right, 1.dp)
        assertEven("The rows follow each other with no gap of their own", cards.top, setUp.bottom, 1.dp)
        assertTrue("A row is lower than a touch", setUp.bottom - setUp.top >= 44.dp && cards.bottom - cards.top >= 44.dp)
        // Their names start at the same place too: the words under them wrap, the row's inset doesn't move.
        val setUpName = compose.onNodeWithText("Set up Siansa Beats", useUnmergedTree = true).getBoundsInRoot()
        val cardsName = compose.onNodeWithText(app.siansa.ui.STARTER_CARDS, useUnmergedTree = true).getBoundsInRoot()
        // (Not their height in the row: a row with one line under its name is a touch high and centres its words.)
        assertEven("The names start at the same edge", setUpName.left, cardsName.left, 1.dp)
    }

    /**
     * A group on a settings page (folding sections before, issue #776): its heading a small step over
     * its card, the card's rows a step apart with the page's margin around them, and two groups a section apart.
     */
    @Test fun settingsGroupsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(app.siansa.ui.SETTINGS_GROUP_GAP)) {
                    app.siansa.ui.SettingsGroup("Song radio", tag = "radio") {
                        Box(Modifier.fillMaxWidth().height(40.dp).testTag("first"))
                        Box(Modifier.fillMaxWidth().height(40.dp).testTag("second"))
                    }
                    app.siansa.ui.SettingsGroup("Wind down") { Box(Modifier.fillMaxWidth().height(40.dp)) }
                }
            }
        }
        val header = compose.onNodeWithTag("section-radio-header", useUnmergedTree = true).getBoundsInRoot()
        val card = compose.onNodeWithTag("section-radio-body").getBoundsInRoot()
        val first = compose.onNodeWithTag("first").getBoundsInRoot()
        val second = compose.onNodeWithTag("second").getBoundsInRoot()
        val next = compose.onNodeWithTag("section-wind-down").getBoundsInRoot()
        assertEven("Group: heading to card", card.top - header.bottom, Space.Small, 1.dp)
        assertEven("Group: the card's margin above and below its rows", first.top - card.top, card.bottom - second.bottom, 1.dp)
        assertEven("Group: the card's margin left and right", first.left - card.left, card.right - first.right, 1.dp)
        assertEven("Group: between rows", second.top - first.bottom, Space.Medium, 1.dp)
        assertEven("Group: to the next group", next.top - card.bottom, Space.Section, 1.dp)
    }

    /** The shared controls in one card: every row starts at the same left edge and ends at the same right edge. */
    @Test fun settingsControlsShareTheirEdges() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.SettingsGroup("Controls") {
                        app.siansa.ui.SwitchRow("Pure black", "Saves battery", true, tag = "kitSwitch") {}
                        app.siansa.ui.SliderRow("Fade in", 250, 0..600, "kitSlider", step = 25, label = { "$it ms" }) {}
                        app.siansa.ui.PickOne("Crossfade", "Smart", listOf("Off", "Fixed", "Smart"), "kitBar", { it }) {}
                        app.siansa.ui.PickOne("Quality", 128, listOf(0, 96, 128, 160, 192), "kitList", { "Opus $it" }) {}
                        app.siansa.ui.ActionRow("Clear song cache", "Clear", "kitAction", Modifier.testTag("kitActionRow")) {}
                        app.siansa.ui.PageLink("Tabs", "Their order", "kitLink") {}
                    }
                }
            }
        }
        val tags = listOf("kitSwitch", "kitSlider", "kitBar", "kitList", "kitActionRow", "kitLink")
        val rows = tags.map { compose.onNodeWithTag(it).getBoundsInRoot() }
        rows.zipWithNext().forEachIndexed { i, (a, b) ->
            assertEven("Controls start together", a.left, b.left, 1.dp)
            assertEven("Controls end together", a.right, b.right, 1.dp)
            // The bar's tag is the bar alone, its name above it: the step is measured to the rows that are whole.
            if (tags[i + 1] != "kitBar") assertEven("Controls are a step apart", b.top - a.bottom, Space.Medium, 1.dp)
        }
        val barName = compose.onNodeWithText("Crossfade").getBoundsInRoot()
        assertEven("The bar's name is a step under the row before it", barName.top - rows[1].bottom, Space.Medium, 1.dp)
        assertEven("The bar is a small step under its name", rows[2].top - barName.bottom, Space.Small, 1.dp)
        assertBarIsEven("A bar", listOf("kitBar-off", "kitBar-fixed", "kitBar-smart"))
        assertSliderRowLinesUp("A slider", "kitSlider")
    }

    /** Settings › Storage › Database: its parts are a small step apart under the bar, from its left edge to its right one. */
    @Test fun databasePartsLineUpWithTheirBar() {
        val parts = app.siansa.data.DatabasePart.entries
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) { app.siansa.ui.DatabaseHolds(app.siansa.data.DatabaseSize(60_000_000, parts.associateWith { 12_000_000L })) }
            }
        }
        val card = compose.onNodeWithTag("section-what-it-holds-body").getBoundsInRoot()
        val bar = compose.onNodeWithTag("databaseBar").getBoundsInRoot()
        assertEven("The bar's margin in the card", bar.left - card.left, card.right - bar.right, 1.dp)
        val rows = parts.map { compose.onNodeWithTag("databasePart-${it.name.lowercase()}").getBoundsInRoot() }
        assertEven("The bar to its parts", rows.first().top - bar.bottom, Space.Medium, 1.dp)
        rows.forEach { row ->
            assertEven("A part starts with the bar", row.left, bar.left, 1.dp)
            assertEven("A part ends with the bar", row.right, bar.right, 1.dp)
        }
        rows.zipWithNext().forEach { (a, b) -> assertEven("Between two parts", b.top - a.bottom, Space.Small, 1.dp) }
        assertEven("Under the last part", card.bottom - rows.last().bottom, Space.Page, 1.dp)
    }

    /** Settings › Storage › Covers (a slider): the image cache's size ends with its slider, Clear a step under it. */
    @Test fun imageCacheSliderIsEvenlySpaced() {
        val graph = (androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalGraph provides graph) {
                SiansaTheme {
                    Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) { app.siansa.ui.ImageCacheSection() }
                }
            }
        }
        // "In use" is worked out in the background and comes in under Clear's name: wait for it (issue #800).
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("In use", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        assertSliderRowLinesUp("Image cache", "imageCache")
        val row = compose.onNodeWithTag("imageCache").getBoundsInRoot()
        val clear = compose.onNodeWithTag("imageCacheClear").getBoundsInRoot()
        assertEven("Clear ends with the slider's row", clear.right, row.right, 1.dp)
        assertTrue("Clear is under the slider's row", clear.top >= row.bottom)
    }

    /**
     * A music server being added (issue #828, #1678): the server types are a row each, one gap apart, the same gap under
     * their label; each row shows its kind's name on one line ("OpenSubsonic" broke over two in the bar before).
     */
    @Test fun newServerTypeRowsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.ServerKindChips(app.siansa.net.SourceKind.JELLYFIN) { }
                }
            }
        }
        val label = compose.onNodeWithText("Server type").getBoundsInRoot()
        val rows = listOf("OPENSUBSONIC", "JELLYFIN", "EMBY").map { compose.onNodeWithTag("serverKind-$it").getBoundsInRoot() }
        assertEven("Under the label", rows[0].top - label.bottom, Space.Small)
        assertEven("Between the first two", rows[1].top - rows[0].bottom, Space.Small)
        assertEven("Between the last two", rows[2].top - rows[1].bottom, Space.Small)
        // One line for each name: as tall as the others. The names themselves, not their rows (a row's tap merges its
        // words, and OpenSubsonic's longer line under its name wraps on a narrow phone: issue #1693).
        val name = compose.onNodeWithText("OpenSubsonic", useUnmergedTree = true).getBoundsInRoot()
        val other = compose.onNodeWithText("Jellyfin", useUnmergedTree = true).getBoundsInRoot()
        assertEven("OpenSubsonic on one line", name.bottom - name.top, other.bottom - other.top, 1.dp)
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

    /** Help's first group: Send crashes is a step under Your reports, with the same edges. */
    @Test fun helpReportsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    app.siansa.ui.SettingsGroup("Something wrong, or an idea?", tag = "report") { app.siansa.ui.HelpReports(sendCrashes = false) }
                }
            }
        }
        // Report or suggest's tag is its button alone, so the step is measured between the two rows that are whole.
        val reports = compose.onNodeWithTag("helpMyReports").getBoundsInRoot()
        val crashes = compose.onNodeWithTag("helpSendCrashes").getBoundsInRoot()
        assertEven("Send crashes is a step under Your reports", crashes.top - reports.bottom, Space.Medium, 1.dp)
        assertEven("They start together", crashes.left, reports.left, 1.dp)
        assertEven("They end together", crashes.right, reports.right, 1.dp)
    }

    /** Design lab › Status bar (issue #681): its three choices are as wide as each other, a small step under what they're for. */
    @Test fun topBarChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) { app.siansa.ui.TopBarChoice(app.siansa.data.TopBarStyle.BLACK) { } }
            }
        }
        assertBarIsEven("Status bar", app.siansa.data.TopBarStyle.entries.map { "topBar-${it.name}" })
        val hint = compose.onNodeWithText(app.siansa.data.TopBarStyle.BLACK.hint, substring = true).getBoundsInRoot()
        val bar = compose.onNodeWithTag("topBar").getBoundsInRoot()
        assertEven("Status bar: under its hint", bar.top - hint.bottom, Space.Small, 1.dp)
    }

    /** Playback › Loudness: Off, Smart, Track and Album are as wide as each other (issue #214). */
    @Test fun levellingChipsAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) { app.siansa.ui.ReplayGainRow(app.siansa.data.ReplayGainMode.TRACK) { } }
            }
        }
        assertBarIsEven("Levelling", listOf("OFF", "SMART", "TRACK", "ALBUM").map { "replayGain-$it" })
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
        compose.setContent { SiansaTheme { app.siansa.ui.ContinuousChips(app.siansa.mix.ContinuousMode.STEADY, "Hint") { } } }
        val chips = app.siansa.mix.ContinuousMode.entries.map { compose.onNodeWithTag("continuousPlay-${it.name}").getBoundsInRoot() }
        val gaps = chips.zipWithNext().map { (a, b) -> b.left - a.right }
        gaps.zipWithNext().forEach { (a, b) -> assertEven("Gap between keep playing chips", a, b, 1.dp) }
    }

    /** Settings › Playback › Load songs ahead (issue #254; a slider since 6 Dec): how many ends where the slider ends. */
    @Test fun preloadChipsAreEvenlySpaced() {
        compose.setContent { SiansaTheme { Column(Modifier.padding(Space.Page)) { app.siansa.ui.PreloadRow("Load ahead on Wi-Fi", 2, "preload-wifi") { } } } }
        assertSliderRowLinesUp("Load ahead", "preload-wifi")
    }

    /** Report or suggest: its three kinds are even, and picking one asks its own questions. */
    @Test fun reportKindsAreEvenAndEachAsksItsOwn() {
        compose.setContent {
            SiansaTheme {
                val kind = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(app.siansa.log.ReportKind.BUG) }
                Box(Modifier.padding(Space.Page)) {
                    app.siansa.ui.ReportBody(
                        app.siansa.ui.ReportForm(kind.value, "", "", logging = true, repeated = false),
                        app.siansa.ui.ReportActions(onKind = { kind.value = it }),
                    )
                }
            }
        }
        assertBarIsEven("Report or suggest", listOf("bug", "idea", "feedback").map { "reportKind-$it" })
        compose.onNodeWithTag("reportKind-idea").performClick()
        compose.onAllNodesWithTag("report-steps").assertCountEquals(0)
        compose.onAllNodesWithTag("report-expected").assertCountEquals(1)
        val fields = listOf("report-happened", "report-expected", "report-name", "report-email").map { compose.onNodeWithTag(it).getBoundsInRoot() }
        val gaps = fields.zipWithNext().map { (a, b) -> b.top - a.bottom }
        gaps.zipWithNext().forEach { (a, b) -> assertEven("Gap between report fields", a, b, 1.dp) }
        compose.onNodeWithTag("reportKind-feedback").performClick()
        compose.onAllNodesWithTag("report-expected").assertCountEquals(0)
    }

    /** The forum account is offered under the email address, once there is one, and not when it's connected. */
    /** Report or suggest: the switch that lets a bug's cleaned log go, off at first, with the page's gap on both sides. */
    @Test fun aBugAsksWhetherItsLogMayGoToTheTracker() {
        val form = androidx.compose.runtime.mutableStateOf(app.siansa.ui.ReportForm(app.siansa.log.ReportKind.BUG, "", "", logging = true, repeated = false))
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page).verticalScroll(rememberScrollState())) {
                    app.siansa.ui.ReportBody(form.value, app.siansa.ui.ReportActions(onShareLog = { form.value = form.value.copy(shareLog = it) }))
                }
            }
        }
        val row = compose.onNodeWithTag("report-share-log").performScrollTo()
        val (email, share, repeated) = listOf("report-email", "report-share-log", "report-repeated").map { compose.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        assertEven("Gaps around the error tracker's row", share.top - email.bottom, repeated.top - share.bottom, 1.dp)
        row.performClick()
        compose.waitForIdle()
        org.junit.Assert.assertTrue(form.value.shareLog)
        form.value = form.value.copy(kind = app.siansa.log.ReportKind.IDEA)
        compose.onAllNodesWithTag("report-share-log").assertCountEquals(0)
    }

    @Test fun theForumAccountIsOfferedWithAnAddressOnly() {
        val form = androidx.compose.runtime.mutableStateOf(app.siansa.ui.ReportForm(app.siansa.log.ReportKind.IDEA, "", "", logging = true, repeated = false))
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page).verticalScroll(rememberScrollState())) {
                    app.siansa.ui.ReportBody(form.value, app.siansa.ui.ReportActions(onAccount = { form.value = form.value.copy(account = it) }))
                }
            }
        }
        compose.onAllNodesWithTag("report-account").assertCountEquals(0)
        form.value = form.value.copy(email = "anna@example.com")
        val row = compose.onNodeWithTag("report-account").performScrollTo()
        val (switch, email, name) = listOf("report-account", "report-email", "report-name").map { compose.onNodeWithTag(it).getBoundsInRoot() }
        assertEven("Gap above the forum account's row", email.top - name.bottom, switch.top - email.bottom, 1.dp)
        row.performClick()
        compose.waitForIdle()
        org.junit.Assert.assertTrue(form.value.account)
        form.value = form.value.copy(connected = "anna@example.com")
        compose.onAllNodesWithTag("report-account").assertCountEquals(0)
        compose.onAllNodesWithTag("report-connected").assertCountEquals(1)
    }

    /** Your reports: the cards sit one even gap apart, all as wide. */
    @Test fun myReportsAreEvenlySpaced() {
        val reports = listOf(app.siansa.log.ReportStatus.FIXED, app.siansa.log.ReportStatus.OPEN, app.siansa.log.ReportStatus.RECEIVED).mapIndexed { i, status ->
            app.siansa.log.MyReport("r$i", app.siansa.log.ReportKind.IDEA, "Words", 0, status, "2.1.0")
        }
        compose.setContent { SiansaTheme { Column(Modifier.padding(Space.Page)) { app.siansa.ui.MyReportsBody(reports, app.siansa.ui.MyReportsState.IDLE) } } }
        val cards = reports.indices.map { compose.onAllNodesWithTag("myReport")[it].getBoundsInRoot() }
        assertEven("Gap between reports", cards[1].top - cards[0].bottom, cards[2].top - cards[1].bottom, 1.dp)
        cards.zipWithNext().forEach { (a, b) -> assertEven("Report card's width", a.right - a.left, b.right - b.left, 1.dp) }
    }

    /** Settings › Scrobbling (issue #270): the row says what's picked at its right edge, and opens the list of shares. */
    @Test fun scrobblePercentChipsAreEvenlySpaced() {
        compose.setContent { SiansaTheme { Column(Modifier.padding(Space.Page)) { app.siansa.ui.ScrobblePercentChips(50) { } } } }
        val row = compose.onNodeWithTag("scrobblePercent").getBoundsInRoot()
        val value = compose.onNodeWithTag("scrobblePercent-value", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Scrobble share: centred in its row", value.top - row.top, row.bottom - value.bottom, 1.dp)
        compose.onNodeWithTag("scrobblePercent").performClick()
        compose.waitForIdle()
        val choices = app.siansa.scrobble.SCROBBLE_PERCENTS.map { compose.onNodeWithTag("scrobblePercent-$it").getBoundsInRoot() }
        choices.zipWithNext().zipWithNext().forEach { (a, b) -> assertEven("Gap between scrobble choices", a.second.top - a.first.bottom, b.second.top - b.first.bottom, 1.dp) }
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

    /** Settings' "Your picture" sheet: its colours in even columns, each a full touch, and the same gap all down it. */
    @Test fun yourPictureSheetIsEven() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.YourPictureContent(app.siansa.ui.PictureDraft("TEAL", "MX", ""), "max", null, onDraft = {}, onPickPhoto = {}, onDone = {})
            }
        }
        val names = listOf("SIANSA", "AMBER", "VIOLET", "BLUE")
        val b = names.map { compose.onNodeWithTag("pictureColour-$it").getBoundsInRoot() }
        assertEven("Even columns", b[1].left - b[0].left, b[2].left - b[1].left, 1.dp)
        assertEven("Even columns", b[2].left - b[1].left, b[3].left - b[2].left, 1.dp)
        assertTrue("a full touch", b[0].right - b[0].left >= 48.dp && b[0].bottom - b[0].top >= 48.dp)
        val letters = compose.onNodeWithTag("pictureLetters").getBoundsInRoot()
        val done = compose.onNodeWithTag("pictureDone").getBoundsInRoot()
        assertTrue("Done under the letters", done.top > letters.bottom)
    }

    /**
     * Settings › Home › Kinds of notice: each notice's icon colour is one line with an eyedropper at its end, a full
     * touch in size, and its colours open in a dialog, in even columns that wrap to a second row.
     */
    @Test fun noticeIconColoursOpenFromAnEyedropper() {
        compose.setContent {
            SiansaTheme {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxWidth()) {
                    app.siansa.ui.NoticeKinds(app.siansa.mix.NoticePrefs(), onColour = { _, _ -> }) { _, _ -> }
                }
            }
        }
        compose.onAllNodesWithTag("noticeIconColour-${app.siansa.mix.NoticeKind.NEW_ALBUMS.id}-AUTO").assertCountEquals(0)
        val open = compose.onNodeWithTag("noticeIconColourOpen-${app.siansa.mix.NoticeKind.NEW_ALBUMS.id}")
        // The touch area, not the drawn 40 dp button: Material puts the 48 dp touch round it.
        val touch = with(compose.density) { open.fetchSemanticsNode().touchBoundsInRoot.let { androidx.compose.ui.geometry.Size(it.width.toDp().value, it.height.toDp().value) } }
        assertTrue("The eyedropper is a full touch", touch.width >= 48f - 1f && touch.height >= 48f - 1f)
        open.performClick()
        val tag = "noticeIconColour-${app.siansa.mix.NoticeKind.NEW_ALBUMS.id}"
        val b = listOf("AUTO", "ACCENT", "ICON").map { compose.onNodeWithTag("$tag-$it").getBoundsInRoot() }
        assertEven("Even columns", b[1].left - b[0].left, b[2].left - b[1].left, 1.dp)
        assertTrue("A colour is a full touch", b[0].right - b[0].left >= 48.dp - 1.dp)
        val last = compose.onNodeWithTag("$tag-${app.siansa.ui.NOTICE_ICON_CHOICES.last().key}").getBoundsInRoot()
        assertTrue("The colours wrap to another row", last.top > b[0].top)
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

    /**
     * Arrange Home's two-tone tag (issue #1624: "Siansa Beats | Kids") is one line, as tall as a plain tag, and sits as
     * far under its row's name as a plain tag does, a long name too.
     */
    @Test fun arrangeWhoseTagIsEvenWithAPlainTag() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ArrangeHomeSheet(
                    order = listOf(app.siansa.data.HomeSection.CAROUSEL, app.siansa.data.HomeSection.SHOWN_NOW).map(app.siansa.data.HomeRow::of),
                    hidden = emptySet(), onChange = {}, onHiddenChange = {},
                    holds = app.siansa.ui.beatsRows(true) + app.siansa.ui.shownRows(true),
                    names = app.siansa.ui.shownNames(listOf("Christopherson")),
                    whose = mapOf(app.siansa.data.HomeSection.SHOWN_NOW to "Christopherson Christopherson"),
                )
            }
        }
        val tags = compose.onAllNodesWithTag("arrangeRowTag", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(2, tags.size)
        val whose = compose.onAllNodesWithTag("arrangeRowWhose", useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        with(compose.density) {
            assertEven("Tag heights", tags[0].height.toDp(), tags[1].height.toDp(), 1.dp)
            assertEven("Whose half", tags[1].height.toDp(), whose.height.toDp(), 1.dp)
        }
    }

    /** Arrange Home: a card of yours has the same two buttons as every row, so the eyes and cogs stay under each other. */
    @Test fun arrangeHomesEyesAndCogsAreInLine() {
        compose.setContent {
            SiansaTheme {
                app.siansa.ui.ArrangeHomeSheet(
                    order = listOf(app.siansa.data.HomeRow.card("c1"), app.siansa.data.HomeRow.of(app.siansa.data.HomeSection.QUICK)),
                    hidden = emptySet(), onChange = {}, onHiddenChange = {},
                    cardTitles = mapOf("c1" to "Gym"),
                )
            }
        }
        val cogs = compose.onAllNodesWithTag("homeLookCog").fetchSemanticsNodes().map { it.boundsInRoot }
        val eyes = listOf("Hide Gym", "Hide Shortcuts").map { compose.onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot }
        assertEquals(2, cogs.size)
        with(compose.density) {
            assertEven("The cogs' left edges", cogs[0].left.toDp(), cogs[1].left.toDp(), 1.dp)
            assertEven("The eyes' left edges", eyes[0].left.toDp(), eyes[1].left.toDp(), 1.dp)
        }
    }

    /**
     * Settings and every Screen page (issue #1674; they stopped above the mini player in a black band):
     * the page runs on to the screen's bottom edge behind the bars, and scrolled to its end its last row sits clear above
     * them.
     */
    @Test fun aPageRunsBehindTheBarsAndItsLastRowScrollsClearOfThem() {
        val bars = 120.dp
        val scroll = androidx.compose.foundation.ScrollState(0)
        compose.setContent {
            SiansaTheme {
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalBottomBarPadding provides bars) {
                    app.siansa.ui.Screen("A page", null) { padding ->
                        Column(
                            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("page")
                                .verticalScroll(scroll).endBehindBars().padding(Space.Page),
                        ) {
                            repeat(40) { androidx.compose.material3.Text("Row ${it + 1}", Modifier.height(48.dp).testTag("row")) }
                        }
                    }
                }
            }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        val page = compose.onNodeWithTag("page").getBoundsInRoot()
        assertEven("The page runs on to the screen's bottom edge", page.bottom, screen.bottom, 1.dp)
        compose.runOnIdle { kotlinx.coroutines.runBlocking { scroll.scrollTo(scroll.maxValue) } }
        compose.waitForIdle()
        val last = compose.onNodeWithText("Row 40").getBoundsInRoot()
        assertTrue("Scrolled to its end, the last row is clear of the bars (${last.bottom} vs ${screen.bottom - bars})", last.bottom <= screen.bottom - bars)
        // …and it ends a page margin above them, as it ended above the bars before.
        assertEven("Room under the last row, above the bars", screen.bottom - bars - last.bottom, Space.Page, 2.dp)
    }

    /** Settings: every tile is one height, the two in a row a small step apart, the rows the same. */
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
     * Settings' services: the tiles are one height and a small step apart, a lone last one spans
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

    /** First run (issue #113): every row of its first page is one height, the servers' and the backup's, the text centred against its icon. */
    @Test fun sourceRowsAreOneHeight() {
        compose.setContent { SiansaTheme { app.siansa.ui.SetupRows({}, onRestore = {}) } }
        val servers = SourceKind.entries.map { "source-${it.name}" }
        val all = servers + "source-beatsBackup"
        val rows = all.map { compose.onNodeWithTag(it).getBoundsInRoot() }
        rows.forEach { assertEven("Setup rows", rows[0].bottom - rows[0].top, it.bottom - it.top, 1.dp) }
        val gaps = rows.take(servers.size).zipWithNext { a, b -> b.top - a.bottom }
        gaps.forEach { assertEven("Gap between source rows", gaps[0], it, 1.dp) }
        // The logos are in one line down the page, the name centred on each, and its "i" beside it on the same line.
        val icons = all.map { compose.onNodeWithTag("$it-icon", useUnmergedTree = true).getBoundsInRoot() }
        all.zip(icons).forEach { (tag, icon) ->
            val words = compose.onNodeWithTag("$tag-words", useUnmergedTree = true).getBoundsInRoot()
            val info = compose.onNodeWithTag("$tag-info", useUnmergedTree = true).getBoundsInRoot()
            assertEven("$tag: its logo under the others", icons[0].left, icon.left, 1.dp)
            assertEven("$tag: name centred on the logo", (words.top + words.bottom) / 2, (icon.top + icon.bottom) / 2, 1.dp)
            assertEven("$tag: its i centred on the logo", (info.top + info.bottom) / 2, (icon.top + icon.bottom) / 2, 1.dp)
        }
    }

    /** The box over a restore (issue #1744): its ring, words and dots are centred, a section's margin inside it. */
    @Test fun restoringBoxIsCentred() {
        compose.setContent { SiansaTheme { app.siansa.ui.RestoringBox(app.siansa.ui.RestoreStep.OPENING) } }
        val box = compose.onNodeWithTag("restoring").getBoundsInRoot()
        val step = compose.onNodeWithTag("restoringStep").getBoundsInRoot()
        assertEven("Words centred", step.left - box.left, box.right - step.right, 2.dp)
        assertTrue("A section's margin", step.left - box.left >= Space.Section - 1.dp)
    }

    /** Settings › Backup › Siansa Beats (issue #1735): each backup's Restore is one size, in line, the same gap apart. */
    @Test fun keptBackupRowsAreEven() {
        val kept = listOf("a" to "SM-S937B", "b" to "A phone with a very long name that someone gave it", "c" to "").map { (id, name) ->
            app.siansa.net.BeatsApi.KeptBackup(id, "phone-$id", "phone", name, "1.11.0", 1_797_270_000, 1_258_291)
        }
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.KeptBackupRows(kept, thisDevice = "phone-a", enabled = true) {}
                }
            }
        }
        val screen = compose.onRoot().getBoundsInRoot()
        val buttons = kept.map { compose.onNodeWithTag("beatsRestore-${it.id}").getBoundsInRoot() }
        buttons.forEach {
            assertEven("Restore's width", buttons[0].right - buttons[0].left, it.right - it.left, 1.dp)
            assertEven("Restore's height", buttons[0].bottom - buttons[0].top, it.bottom - it.top, 1.dp)
            assertEven("Restore's right edge", screen.right - buttons[0].right, screen.right - it.right, 1.dp)
        }
        assertEven("The page margin on its right", Space.Page, screen.right - buttons[0].right, 1.dp)
    }

    /** Settings › Backup: a group's "i" sits level with its title, big enough to tap, and opens its notes. */
    @Test fun groupInfoSitsByItsTitle() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.SettingsGroup("Siansa Beats", tag = "beats-backup", info = app.siansa.ui.BEATS_BACKUP_INFO) {
                        app.siansa.ui.BatteryNotice()
                    }
                }
            }
        }
        val title = compose.onNodeWithTag("section-beats-backup-header", useUnmergedTree = true).getBoundsInRoot()
        val info = compose.onNodeWithTag("section-beats-backup-info").getBoundsInRoot()
        assertEven("The i level with the title", (title.top + title.bottom) / 2, (info.top + info.bottom) / 2, 2.dp)
        // The touch area, not the drawn 40 dp button: Material puts the 48 dp touch round it.
        val touch = with(compose.density) { compose.onNodeWithTag("section-beats-backup-info").fetchSemanticsNode().touchBoundsInRoot.let { androidx.compose.ui.geometry.Size(it.width.toDp().value, it.height.toDp().value) } }
        assertTrue("The i big enough to tap", touch.width >= 44f && touch.height >= 44f)
        assertTrue("The i right after the title", info.left >= title.right)
        compose.onNodeWithTag("section-beats-backup-info").performClick()
        compose.onNodeWithTag("section-beats-backup-info-text").assertExists()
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

    /** How mixing works (issue #916): the open-in-browser icon sits centred beside the heading and hint. */
    @Test fun mixingDocsLinkIsCentred() {
        compose.setContent { SiansaTheme { Column(Modifier.padding(Space.Page)) { app.siansa.ui.MixingDocsLink() } } }
        val row = compose.onNodeWithTag("mixingDocs").getBoundsInRoot()
        val icon = compose.onNode(hasContentDescription("Opens in the browser"), useUnmergedTree = true).getBoundsInRoot()
        assertEven("Icon above and below", icon.top - row.top, row.bottom - icon.bottom, 2.dp)
    }

    /** Settings › Home: the shortcut count ends where its slider ends (issue #934). */
    @Test fun shortcutCountIsLevelWithItsSlider() {
        compose.setContent { SiansaTheme { Column(Modifier.padding(Space.Page)) { app.siansa.ui.ShortcutCountRow(6) {} } } }
        assertSliderRowLinesUp("Shortcuts", "homeShortcuts")
    }

    /** Mix settings: the mixes' lines one height, each with the same margin left and right of its part. */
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

    /** Playback's Sound quality part: Untouched playback's switch row starts where its heading does and spans the page. */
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

    /** Playback's Fades (issue #1368; sliders): both rows alike, each name on one line, the sliders ending together, each value at the right. */
    @Test fun fadeSlidersLineUp() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.SettingsGroup("Fades") {
                        app.siansa.ui.FadesBody(app.siansa.data.AppSettings()) { _, _ -> }
                    }
                }
            }
        }
        val inRow = compose.onNodeWithTag("fadeIn").getBoundsInRoot()
        val outRow = compose.onNodeWithTag("fadeOut").getBoundsInRoot()
        val inBar = compose.onNodeWithTag("fadeInSlider").getBoundsInRoot()
        val outBar = compose.onNodeWithTag("fadeOutSlider").getBoundsInRoot()
        val inValue = compose.onNodeWithTag("fadeInValue", useUnmergedTree = true).getBoundsInRoot()
        val outValue = compose.onNodeWithTag("fadeOutValue", useUnmergedTree = true).getBoundsInRoot()
        assertEven("Fades: both rows as tall", inRow.bottom - inRow.top, outRow.bottom - outRow.top, 1.dp)
        assertEven("Fades: each name on one line", compose.onNodeWithTag("fadeOutLabel", useUnmergedTree = true).getBoundsInRoot().let { it.bottom - it.top },
            compose.onNodeWithTag("fadeInLabel", useUnmergedTree = true).getBoundsInRoot().let { it.bottom - it.top }, 1.dp)
        assertEven("Fades: the sliders end at the same place", inBar.right, outBar.right, 1.dp)
        assertEven("Fades: the sliders start together", inBar.left, outBar.left, 1.dp)
        assertEven("Fades: the values end at the row's edge", inValue.right, inRow.right, 1.dp)
        assertEven("Fades: both values end alike", inValue.right, outValue.right, 1.dp)
    }

    /** The floating bar's mini player (its own group since 6 Dec): size, opacity and swipes sit one even step apart. */
    @Test fun floatingBarSlidersAreEvenlySpaced() {
        compose.setContent {
            SiansaTheme {
                // Scrolled, as the page is: with the bar's rows over it, the mini player's last row is past a phone's screen.
                Column(Modifier.verticalScroll(rememberScrollState()).padding(Space.Page)) {
                    app.siansa.ui.NavBarChoice(
                        app.siansa.data.NavBarStyle.FLOATING, labels = true, fold = true, swipe = true,
                        onStyle = {}, onLabels = {}, onFold = {}, onSwipe = {},
                    )
                }
            }
        }
        // The bar's own rows first, at the top of the page.
        assertSliderRowLinesUp("The bar's opacity", "floatingGlass")
        assertBarIsEven("Bar style", app.siansa.data.NavBarStyle.entries.map { "navBar-${it.name}" })
        // Then down to the mini player's last row: what's past the screen has no place to measure.
        compose.onNodeWithTag("floatingSwipe").performScrollTo()
        compose.waitForIdle()
        val size = compose.onNodeWithTag("floatingMiniSize").getBoundsInRoot()
        val miniGlass = compose.onNodeWithTag("floatingMiniGlass").getBoundsInRoot()
        val swipe = compose.onNodeWithTag("floatingSwipe").getBoundsInRoot()
        assertTrue("The mini player's three rows are on the screen together", size.bottom > size.top && swipe.bottom > swipe.top)
        assertEven("Mini player size to opacity to swipes", miniGlass.top - size.bottom, swipe.top - miniGlass.bottom, tolerance = 1.dp)
    }

    /** Settings › Mixes › Home's mixes: each panel's lines start and end in line, one under the other. */
    @Test fun homesMixesPanelsLineUp() {
        val beats = androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.HomesMixesPanel(beats.value, autoUpdate = true, smoothRun = true, moment = "3 on", onMixSettings = {}, onMoment = {}, onVibes = {}, onSmoothRun = {})
                }
            }
        }
        for ((panel, tags) in listOf(true to listOf("radiosMixSettings", "radiosMoment", "radiosVibes"), false to listOf("radiosVibes", "radiosMoment", "phoneSmoothRun"))) {
            beats.value = panel
            compose.waitForIdle()
            val lines = tags.map { compose.onNodeWithTag(it).getBoundsInRoot() }
            lines.zipWithNext().forEach { (a, b) ->
                assertEven("Home's mixes: lines start in line", a.left, b.left, 1.dp)
                assertEven("Home's mixes: lines end in line", a.right, b.right, 1.dp)
                assertTrue("Home's mixes: one line under the other", b.top >= a.bottom)
            }
        }
    }

    /** Today's mix's page while Siansa Beats makes it (issue #2025): its lines start and end in line, one under the other. */
    @Test fun beatsTodaysMixPageLinesUp() {
        compose.setContent {
            SiansaTheme { Column(Modifier.padding(Space.Page)) { app.siansa.ui.BeatsTodayParts(autoUpdate = true, onAutoUpdate = {}, onMixSettings = {}, onMoment = {}) } }
        }
        val settings = compose.onNodeWithTag("todayMixSettings").getBoundsInRoot()
        val moment = compose.onNodeWithTag("todayMoment").getBoundsInRoot()
        assertEven("Today's mix: lines start in line", settings.left, moment.left, 1.dp)
        assertEven("Today's mix: lines end in line", settings.right, moment.right, 1.dp)
        assertTrue("Today's mix: one line under the other", moment.top >= settings.bottom)
    }

    /** The classic bar's Opacity sits under Style like the floating bar's, as far in from the group's edges. */
    @Test fun classicBarOpacityLinesUp() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.NavBarChoice(
                        app.siansa.data.NavBarStyle.CLASSIC, labels = true, fold = true, swipe = true,
                        onStyle = {}, onLabels = {}, onFold = {}, onSwipe = {},
                    )
                }
            }
        }
        assertSliderRowLinesUp("The classic bar's opacity", "classicGlass")
        assertBarIsEven("Bar style", app.siansa.data.NavBarStyle.entries.map { "navBar-${it.name}" })
        // The open tab's name's colour: a bar like Style's, as wide and as far in.
        assertBarIsEven("Chosen tab's name", app.siansa.data.TabNameColour.entries.map { "classicTabName-${it.name}" })
        val style = compose.onNodeWithTag("navBar").getBoundsInRoot()
        val name = compose.onNodeWithTag("classicTabName").getBoundsInRoot()
        assertEven("Chosen tab's name starts where Style does", name.left, style.left, 1.dp)
        assertEven("Chosen tab's name ends where Style does", name.right, style.right, 1.dp)
        // One bar under its name and hint, as Style: the same room between a bar and the row after it.
        val opacity = compose.onNodeWithTag("classicGlass").getBoundsInRoot()
        assertTrue("Chosen tab's name comes after Opacity", name.top > opacity.bottom)
    }

    /** The floating bar's Chosen tab's name: a bar like Style's, as wide and as far in, under the switch its names are set by. */
    @Test fun floatingBarTabNameLinesUp() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.NavBarChoice(
                        app.siansa.data.NavBarStyle.FLOATING, labels = true, fold = true, swipe = true,
                        onStyle = {}, onLabels = {}, onFold = {}, onSwipe = {},
                    )
                }
            }
        }
        assertBarIsEven("Chosen tab's name", app.siansa.data.TabNameColour.entries.map { "floatingTabName-${it.name}" })
        val style = compose.onNodeWithTag("navBar").getBoundsInRoot()
        val name = compose.onNodeWithTag("floatingTabName").getBoundsInRoot()
        assertEven("Chosen tab's name starts where Style does", name.left, style.left, 1.dp)
        assertEven("Chosen tab's name ends where Style does", name.right, style.right, 1.dp)
        val names = compose.onNodeWithTag("floatingLabels").getBoundsInRoot()
        val shrink = compose.onNodeWithTag("floatingFold").getBoundsInRoot()
        assertTrue("Chosen tab's name comes after Names under the icons", name.top >= names.bottom)
        assertTrue("and before Shrink while scrolling", shrink.top >= name.bottom)
    }
}
