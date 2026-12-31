@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.siansa.screenshots

import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import app.siansa.ui.cutUnderBar
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.siansa.data.HomeLook
import app.siansa.data.NavTab
import app.siansa.data.SyncPhase
import app.siansa.data.SyncProgress
import app.siansa.data.TopBarStyle
import app.siansa.mix.CardRule
import app.siansa.mix.MixShape
import app.siansa.mix.RuleField
import app.siansa.mix.RuleOp
import app.siansa.playback.dlna.DlnaDevice
import app.siansa.ui.PlaylistActionLines
import app.siansa.ui.VibeActionLines
import app.siansa.ui.ArrangeList
import app.siansa.ui.BottomTabs
import app.siansa.ui.floatingBarSurface
import app.siansa.ui.ChromecastSettingsContent
import app.siansa.ui.DlnaSettingsContent
import app.siansa.ui.GradientTile
import app.siansa.ui.HomeItem
import app.siansa.ui.HomeLookRow
import app.siansa.ui.LocalLookVariant
import app.siansa.ui.ProgressCard
import app.siansa.net.SourceKind
import app.siansa.ui.NewServerButtons
import app.siansa.ui.ApiKeyField
import app.siansa.ui.TestRow
import app.siansa.data.AppSettings
import app.siansa.net.SubsonicApi
import app.siansa.ui.ServerKindChips
import app.siansa.ui.MenuRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tv
import app.siansa.ui.SettingsGroup
import app.siansa.ui.SwitchRow
import app.siansa.ui.TuningRow
import app.siansa.data.DailyMix
import app.siansa.ui.SiansaTheme
import app.siansa.ui.SourceCardForTest
import app.siansa.ui.Space
import app.siansa.ui.pageScroll
import app.siansa.ui.SpacingRow
import app.siansa.ui.cardFill
import app.siansa.ui.SyncStrip
import app.siansa.ui.ThemeChoice
import app.siansa.ui.ThemeMode
import app.siansa.ui.TopBarChoice
import app.siansa.ui.icon
import app.siansa.ui.playerColors
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Spacer
import app.siansa.ui.pageAura
import app.siansa.ui.pageWash
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.material.icons.rounded.Delete
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests (issue #710): parts of the app drawn on the build machine (Robolectric, no emulator) in light and
 * dark, at normal and 130 % font size, and compared with the approved images in app/src/test/screenshots.
 *
 * - CI compares them on every pull request (`-Proborazzi.test.verify=true`): a picture that changed fails the unit
 *   tests, and the run's reports artifact keeps the before, after and difference images (outputs/roborazzi).
 * - After a change meant to look different, label the pull request `record screenshots`: CI draws the pictures again
 *   on GitHub's runner and commits them to the pull request, so the review shows them (.github/workflows/screenshots.yml).
 *   Recording on another machine (`gradle :app:recordRoborazziDebug`) is fine for a look, but may differ by a pixel.
 *
 * Each scene uses plain sample data (no server, no covers), so the pictures only change when the app's look does.
 * The hard cases are in every scene: long words, light mode and a larger font.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application: the scenes need no server, player or background work, which the app's own start-up sets up.
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class ScreenshotTest(private val scene: Scene, private val dark: Boolean, private val fontScale: Float) {
    @get:Rule val compose = createComposeRule()

    /** Each scene says which covers have been read; none are left from the one before. Only [PRETEND_COVERS] always are. */
    @org.junit.Before fun nothingReadYet() {
        app.siansa.ui.CoverToneStore.clear()
        coversRead(mapOf("sea" to Color(0xFF1F6F78), "city" to Color(0xFFD6453A), "pale" to Color(0xFFF6F4EE)))
    }

    @Test fun looksAsApproved() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                SiansaTheme(ThemeChoice(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT)) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxWidth().testTag(SHOT)) { scene.content() }
                    }
                }
            }
        }
        compose.onNodeWithTag(SHOT).captureRoboImage("src/test/screenshots/${scene.name}_${if (dark) "dark" else "light"}_${(fontScale * 100).toInt()}.png")
    }

    /** One part of the app to draw, named for its picture. */
    class Scene(val name: String, val content: @Composable () -> Unit) {
        override fun toString() = name
    }

    companion object {
        private const val SHOT = "screenshot"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} dark={1} font={2}")
        fun cases(): List<Array<Any>> = SCENES.flatMap { scene ->
            listOf(false, true).flatMap { dark -> listOf(1f, 1.3f).map { font -> arrayOf<Any>(scene, dark, font) } }
        }


        /**
         * Now playing's own colours, white on the cover's dark colours in light mode too: the player's colour scheme
         * (PlayerScreen) and its white text (Root, around the player's sheet).
         */
        @Composable
        internal fun OnPlayer(content: @Composable () -> Unit) {
            MaterialTheme(colorScheme = playerColors(), typography = MaterialTheme.typography) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    Box(Modifier.fillMaxWidth().background(Color(0xFF221C2E))) { content() }
                }
            }
        }

        private fun items(vararg titles: String) =titles.mapIndexed { i, t -> HomeItem(key = "item-$i", title = t, subtitle = "40 tracks", open = {}) }

        val SCENES = listOf(
            // Home's Radios: long words must stay whole ("Melancholy", issue #697).
            Scene("home_radio_tiles") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        GradientTile("Melancholy", Color(0xFF4A5A78) to Color(0xFF232B3D), onClick = {}, size = 150.dp)
                        GradientTile("Workout", Color(0xFFC62828) to Color(0xFF4A0E0E), onClick = {}, size = 150.dp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        GradientTile("Rainy Window, Early Hours", Color(0xFFB0306A) to Color(0xFF4A1230), onClick = {}, size = 150.dp, caption = "40 tracks")
                        GradientTile("Unbelievably long playlistname", Color(0xFF6A3FB5) to Color(0xFF2A1650), onClick = {}, size = 150.dp)
                    }
                }
            },
            // All genres: three small tiles a row, where three lines didn't fit the height and were cut off ("Drum And B…",
            // 10 Nov): they shrink to fit.
            Scene("genre_tiles_small") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        GradientTile("Drum And Bass", Color(0xFF2C7A8C) to Color(0xFF173A47), onClick = {}, size = 104.dp)
                        GradientTile("Alternative Rock", Color(0xFF4A5AC8) to Color(0xFF22285A), onClick = {}, size = 104.dp)
                        GradientTile("Progressive Breaks", Color(0xFFB0306A) to Color(0xFF4A1230), onClick = {}, size = 104.dp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        GradientTile("Hip Hop / Electro", Color(0xFF3A8C4A) to Color(0xFF173A20), onClick = {}, size = 104.dp)
                        GradientTile("Contemporary Jazz", Color(0xFFE08A2C) to Color(0xFFB04A20), onClick = {}, size = 104.dp)
                        GradientTile("Idm", Color(0xFF4A5AC8) to Color(0xFF22285A), onClick = {}, size = 104.dp)
                    }
                }
            },
            // The six card types (issue #655): a hero over its picture with the next three on lines of their own, long names and
            // all; over a cover that's nearly white, on its own, and with a book's progress; and one with no cover.
            Scene("home_hero") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS) {
                    HomeLookRow(HomeLook.BANNER, "now", "For now", listOf(
                        HomeItem("h1", "Monday Darkroom Rollers", "Rolling breaks and weighty sub bass", "city", open = {}, play = {}),
                        HomeItem("h2", "Neo-Classical Downtempo With Field Recordings", "Strings, soft beats and field recordings drifting by on a rainy afternoon", "sea", open = {}, play = {}),
                        HomeItem("h3", "Deep Rooms, Slow Signal", "Drones and hushed indie techno", "pale", open = {}, play = {}),
                        HomeItem("h4", "Melancholy radio", "Always playing", colors = Color(0xFF4B2BD6) to Color(0xFF8FD3C8), open = {}),
                        HomeItem("h5", "Not shown", open = {}),
                    ))
                }
            },
            Scene("home_hero_alone") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS, LocalLookVariant provides app.siansa.data.LookVariant.HERO) {
                    Column {
                        HomeLookRow(HomeLook.BANNER, "books", "Your books", listOf(HomeItem("b1", "Project Hail Mary", "Continue", "pale", open = {}, play = {}, meta = "Andy Weir · 16 h 10 min · 6 h left", progress = 0.62f, playing = true),
                            HomeItem("b2", "Not shown", open = {})))
                        HomeLookRow(HomeLook.BANNER, "radios", "Radios", listOf(HomeItem("r1", "Melancholy radio", "Always playing", colors = Color(0xFF4B2BD6) to Color(0xFF2A1470), open = {}, play = {}),
                            HomeItem("r2", "Not shown", open = {})))
                    }
                }
            },
            // An artist's radio as a hero: the photo round, above the words, and round on the lines under it too.
            Scene("home_hero_artist") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS) {
                    HomeLookRow(HomeLook.BANNER, "artists", "Artist radios", listOf(
                        HomeItem("a1", "Thornhill radio", "With similar artists", "city", open = {}, round = true),
                        HomeItem("a2", "An artist whose name is long enough to be cut off radio", "Not played for a year", "sea", open = {}, round = true),
                        HomeItem("a3", "Loathe radio", "With similar artists", "pale", open = {}, round = true),
                    ))
                }
            },
            // A list: a pane of lines, the next one's edge beside it; albums, a long name, a radio with colours for a cover and
            // nothing to play, one playing; then books and an episode with their progress along the cover, in one pane.
            Scene("home_list") {
                fun a(row: app.siansa.mix.CoverRow, playing: Boolean = false) = app.siansa.ui.CoverRowAction(row, playing, {}, {}, listOf("Add to queue" to {}))
                Column {
                    HomeLookRow(HomeLook.LIST, "recent", "Recently played", listOf(
                        HomeItem("a1", "Romance", "Fontaines D.C.", null, open = {}, play = {}, meta = "11 songs · 2024"),
                        HomeItem("a2", "An album title long enough to be cut off at the edge", "Unbelievably Long Artist Name Collective From Far Away", null, open = {}, play = {}, meta = "24 songs · 2024"),
                        HomeItem("r1", "Melancholy radio", colors = Color(0xFF4B2BD6) to Color(0xFF8FD3C8), open = {}),
                        HomeItem("a3", "Dark Times", "Vince Staples", null, open = {}, play = {}, meta = "13 songs · 2024", playing = true),
                        HomeItem("a4", "Zeit", "Rammstein", null, open = {}, play = {}, meta = "11 songs"),
                    ), openAll = {})
                    app.siansa.ui.ListShelf("Keep listening", listOf(
                        a(app.siansa.mix.CoverRow("5", app.siansa.mix.CoverRow.Kind.BOOK, null, "Andy Weir", "Project Hail Mary", "16 h 10 min · 6 h left", progress = 0.62f)),
                        a(app.siansa.mix.CoverRow("6", app.siansa.mix.CoverRow.Kind.EPISODE, null, "Rocket Hour", "Ep. 479 · Exploring the Dopamine Chamber", "58 min · 46 min left", progress = 0.2f)),
                    )) {}
                }
            },
            // Five podcasts as a list: three and two, the shorter pane closed under its last line. The first cover is black and
            // white, so the pane is in the next one's colour.
            Scene("home_list_colours") {
                val covers = mapOf("list-grey" to "pale", "list-sea" to "sea", "list-city" to "city")
                app.siansa.ui.CoverToneStore.put("list-grey", app.siansa.ui.CoverTones(Color(0xFF8A8A8A), Color(0xFF8A8A8A)))
                app.siansa.ui.CoverToneStore.put("list-sea", app.siansa.ui.CoverTones(Color(0xFF1F6F78), Color(0xFF1F6F78)))
                app.siansa.ui.CoverToneStore.put("list-city", app.siansa.ui.CoverTones(Color(0xFFD6453A), Color(0xFFD6453A)))
                val draw: app.siansa.ui.CoverDraw = { id, px, modifier, shape, filter -> PRETEND_COVERS(covers[id], px, modifier, shape, filter) }
                fun a(n: Int, cover: String, name: String, small: String, meta: String = "", progress: Float? = null, playing: Boolean = false) =
                    app.siansa.ui.CoverRowAction(app.siansa.mix.CoverRow("$n", app.siansa.mix.CoverRow.Kind.EPISODE, cover, small, name, meta, progress), playing, {}, {}, emptyList())
                val five = listOf(
                    a(1, "list-grey", "The Dozen", "Continue · The Trail Went Cold", "46 min left", 0.3f),
                    a(2, "list-sea", "A podcast whose name is long enough to be cut off", "New · Someone With A Long Name And A Guest", "1 h 12 min"),
                    a(3, "list-city", "Rocket Hour", "New · Rocket Hour", playing = true),
                    a(4, "list-city", "City Stories", "New · City Stories"),
                    a(5, "list-grey", "Black and White", "New · Someone"),
                )
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                        app.siansa.ui.ListShelf("Your podcasts", five) {}
                        // The shorter pane, whole.
                        app.siansa.ui.ListPane(five.drop(3), five, 3, Modifier.padding(horizontal = Space.Page).fillMaxWidth())
                    }
                }
            },
            // Browse, Strip and Plain with a row's choices of pictures, names and colour.
            Scene("home_material_types") { MaterialTypesScene(0.33f) },
            // Centre, the carousel with one large picture in the middle: two rows as a phone has them, and three as a
            // screen 900 dp wide has them.
            Scene("home_centre_carousel") { CentreCarouselScene(1f) },
            Scene("home_centre_carousel_wide") { CentreCarouselScene(0.4f, wide = true) },
            // Lead, the carousel with one large picture from the page's edge and a small one after it, the same way.
            Scene("home_lead_carousel") { LeadCarouselScene(1f) },
            Scene("home_lead_carousel_wide") { LeadCarouselScene(0.4f, wide = true) },
            // Every card type's example, as a cog has them to swipe through.
            Scene("home_card_types") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    for (two in HomeLook.OFFERED.chunked(2).take(6)) app.siansa.ui.LookStrip(two[0], Space.Page) {}
                }
            },
            // The Portal's own cards' cogs: where you're heading, one mix, has the few card types that draw it another way; the sound map as it comes.
            Scene("row_settings_portal_heading") { CogScene(app.siansa.data.HomeSection.PORTAL_HEADING, beats = true, opened = setOf("layout")) },
            Scene("row_settings_portal_map") { CogScene(app.siansa.data.HomeSection.PORTAL_MAP, beats = true) },
            // One wide card (issue #730): only its ▶ plays. A row of albums, by the row's name; a mix, by its own, playing; and
            // something with no cover that only opens.
            Scene("home_wide_cards") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS, LocalLookVariant provides app.siansa.data.LookVariant.WIDE) {
                    Column {
                        HomeLookRow(HomeLook.GRID, "added", "Recently added", listOf(HomeItem("a1", "Romance", "Fontaines D.C.", "city", open = {}), HomeItem("a2", "Dark Times", "Vince Staples", "sea", open = {})), openAll = {}, play = {})
                        HomeLookRow(HomeLook.GRID, "made", "Made for you", listOf(HomeItem("m1", "Neo-Classical Downtempo With Field Recordings", "Strings, soft beats and field recordings drifting by", open = {}, play = {}, mosaic = listOf("pale"), playing = true)))
                        HomeLookRow(HomeLook.GRID, "radios", "Radios", listOf(HomeItem("r1", "Melancholy radio", colors = Color(0xFF4B2BD6) to Color(0xFF2A1470), open = {}), HomeItem("r2", "Chill radio", open = {})), openAll = {})
                    }
                }
            },
            // The tabs along the bottom, on the bar's fade (light mode, issue #699).
            // The Portal's title: on the first page, on the way from the second to the Time Machine (dark in light mode too:
            // its name and the marks over it are light, right up to its edge), and on it.
            Scene("portal_title") {
                Column {
                    listOf(0 to 0f, 1 to 0.4f, 2 to 0f).forEach { (page, further) ->
                        val dark = (page + further - 1f).coerceIn(0f, 1f)
                        Box(Modifier.fillMaxWidth()) {
                            Box(Modifier.matchParentSize().drawBehind { drawRect(Color(0xFF15131A), androidx.compose.ui.geometry.Offset(size.width * (1f - dark), 0f)) })
                            app.siansa.ui.PortalTop(androidx.compose.foundation.pager.rememberPagerState(page, further) { 3 }) {}
                        }
                    }
                }
            },
            // The Portal's Your Sound: where you're heading and your sides under its title, with long names and with less known of a side.
            Scene("portal_your_sound") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS) {
                    app.siansa.ui.YourSoundSample(PRETEND_PORTAL.copy(sides = PRETEND_PORTAL.sides.take(2)), listOf("sea", "city", "pale"))
                }
            },
            // The numbers on the sonic fingerprint's own page (always dark), its longest mood whole.
            Scene("fingerprint_stats") {
                app.siansa.ui.SiansaDarkTheme { Box(Modifier.background(Color(0xFF15131A)).padding(Space.Page)) { app.siansa.ui.FingerprintStats(PRETEND_FINGERPRINT) } }
            },
            // The sonic fingerprint on the Portal: its numbers, moods and genres, with a long name to cut off, and with little known.
            Scene("portal_fingerprint") {
                Column(Modifier.padding(bottom = Space.Page)) {
                    app.siansa.ui.PartTitle(app.siansa.ui.FINGERPRINT_NAME, pin = null)
                    app.siansa.ui.FingerprintCard(PRETEND_FINGERPRINT, emptyList(), open = {}, play = {})
                    app.siansa.ui.PartTitle(app.siansa.ui.FINGERPRINT_NAME, pin = null)
                    app.siansa.ui.FingerprintCard(PRETEND_FINGERPRINT.copy(moods = emptyList(), genres = emptyList(), scale = null), emptyList(), open = {}, play = null)
                }
            },
            // The same with Home's Colour on None and its Spacing as it comes: a box, the pin in the theme's ink, the sides in their own colours.
            Scene("portal_your_sound_none") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS) {
                    app.siansa.ui.AsHomeIs(app.siansa.data.AppSettings(homeColour = app.siansa.data.PictureColours.NONE)) {
                        app.siansa.ui.YourSoundSample(PRETEND_PORTAL.copy(sides = PRETEND_PORTAL.sides.take(2)), listOf("sea", "city", "pale"))
                    }
                }
            },
            // Where you're heading on Home with Colour None: a box of the page's in the theme's inks, with one cover and with the
            // artists Siansa Beats drew.
            Scene("home_heading_none") {
                val heading = PRETEND_PORTAL.heading!!
                val mix = app.siansa.ui.CrateRecord(heading.mix.id, heading.mix.name, heading.mix.caption, listOf("sea"), emptyList(), onOpen = {}, onPlay = {})
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS, app.siansa.ui.LocalPictureColours provides app.siansa.data.PictureColours.NONE) {
                    Column(Modifier.padding(bottom = Space.Page)) {
                        app.siansa.ui.HeadingCard("Where you're heading", heading, mix, pin = null)
                        app.siansa.ui.HeadingCard("Where you're heading", heading, mix.copy(own = "beats-cover:api/mixes/cover/2026-12-23-heading?v=1#named"), pin = null)
                    }
                }
            },
            // Its sound map: five circles by their share, none over another, long names under them; the picked one's songs; the charts.
            Scene("portal_sound_map") {
                val songs = listOf("Night Runner" to "Dorp", "An unbelievably long song title for a rainy evening drive" to "Sunshine Stereo", "Skyline Drive" to "Various Artists")
                    .mapIndexed { i, (title, artist) -> app.siansa.data.Song(id = "u$i", title = title, artist = artist, coverArt = listOf("sea", "city", "pale")[i]) }
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS) {
                    app.siansa.ui.SoundMapSample(PRETEND_PORTAL, songs, listOf("sea", "city", "pale"))
                }
            },
            // The tabs along the bottom, on the bar's fade (light mode, issue #699), over a page's words: they show through
            // faintly, as the bar's Opacity is at first, and the icons and their names read on top.
            Scene("bottom_tabs") {
                Box {
                    Column(Modifier.matchParentSize().padding(horizontal = Space.Page), verticalArrangement = Arrangement.SpaceEvenly) {
                        repeat(4) { Text("Words of the page behind the bar, line ${it + 1}", style = app.siansa.ui.TextStyles.Heading, maxLines = 1) }
                    }
                    Column(Modifier.background(app.siansa.ui.bottomBarFill(MaterialTheme.colorScheme.surface))) {
                        BottomTabs(NavTab.default, "home") {}
                    }
                }
            },
            // The floating bar: names under the icons, and icons only, with a long tab name.
            Scene("floating_tabs") {
                Column(
                    Modifier.background(app.siansa.ui.bottomBarFill(MaterialTheme.colorScheme.surface)).padding(Space.Medium),
                    verticalArrangement = Arrangement.spacedBy(Space.Small),
                ) {
                    app.siansa.ui.FloatingTabs(NavTab.default, "library", labels = true, onTab = {})
                    app.siansa.ui.FloatingTabs(NavTab.default, "home", labels = false, onTab = {})
                }
            },
            // The Floating bar with the open tab's name in each of Navigation's three colours: the theme's, the accent, plain.
            Scene("floating_tabs_name_colours") {
                Column(
                    Modifier.background(app.siansa.ui.bottomBarFill(MaterialTheme.colorScheme.surface)).padding(Space.Medium),
                    verticalArrangement = Arrangement.spacedBy(Space.Small),
                ) {
                    for (colour in app.siansa.data.TabNameColour.entries) app.siansa.ui.FloatingTabs(NavTab.default, "library", labels = true, onTab = {}, name = colour)
                }
            },
            // The floating bar's glass at 70 % over a busy page (the blur needs a phone: here, see-through only).
            Scene("floating_tabs_glass") {
                Box {
                    Row(Modifier.matchParentSize()) {
                        listOf(Color(0xFFE53935), Color(0xFFFFD54F), Color(0xFF1E88E5), Color(0xFF43A047)).forEach { c ->
                            Box(Modifier.weight(1f).fillMaxSize().background(c))
                        }
                    }
                    Box(Modifier.padding(Space.Medium)) {
                        app.siansa.ui.FloatingTabs(NavTab.default, "search", labels = true, onTab = {}, glass = 0.7f)
                    }
                }
            },
            // The floating mini player held: Up next above it, a long title cut with "…".
            Scene("mini_up_next") {
                val songs = listOf("Now", "Wait Till It's Over", "An unbelievably long song title for a rainy evening drive", "Paigons", "Mark Q")
                    .mapIndexed { i, title -> app.siansa.data.Song(id = "u$i", title = title, artist = "Artist $i") }
                Box(Modifier.padding(Space.Medium)) {
                    app.siansa.ui.MiniUpNext(app.siansa.playback.PlayerState(queue = songs, index = 0), onPick = {}) { _, m ->
                        Box(m.clip(RoundedCornerShape(app.siansa.ui.Corner.Piece)).background(Color(0xFF5B3FD0)))
                    }
                }
            },
            // The theme in parts: on pure black, the boxes as the scheme has them (all but gone), then brighter with an
            // outline, then with a touch of the accent and strong text.
            Scene("theme_boxes_on_black") {
                ThemeBoxesScene(
                    app.siansa.ui.ThemeChoice(mode = app.siansa.ui.ThemeMode.DARK, pureBlack = true),
                    app.siansa.ui.ThemeChoice(mode = app.siansa.ui.ThemeMode.DARK, pureBlack = true, boxLight = 8, outline = true),
                    app.siansa.ui.ThemeChoice(mode = app.siansa.ui.ThemeMode.DARK, pureBlack = true, boxes = app.siansa.ui.BoxColour.ACCENT, boxLight = 6, text = app.siansa.ui.TextStrength.STRONG, values = app.siansa.ui.ValueColour.ACCENT),
                )
            },
            // The page and its boxes as a new install has them: black when it's dark, and boxes that barely stand out.
            Scene("theme_boxes_new_install") {
                val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                ThemeBoxesScene(app.siansa.ui.themeChoiceOf(AppSettings()).copy(mode = if (dark) app.siansa.ui.ThemeMode.DARK else app.siansa.ui.ThemeMode.LIGHT))
            },
            // The settings pages' controls: each kind of choice once, as every page shows it, with
            // long words where they can be cut off.
            Scene("settings_controls") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    SettingsGroup("Crossfade & DJ blends") {
                        app.siansa.ui.SwitchRow("Pure black", "Black background when dark. Saves battery on OLED screens.", true, tag = "kitSwitch") {}
                        app.siansa.ui.SliderRow("Fade in", 250, 0..600, "kitSlider", step = 25, hint = "When you press play, and after you seek or skip.", label = { "$it ms" }) {}
                        app.siansa.ui.PickOne("Crossfade", "Smart", listOf("Off", "Fixed", "Smart"), "kitBar", { it }, hint = "Songs flow into each other.") {}
                        app.siansa.ui.PickOne("Quality on mobile data", 128, listOf(0, 96, 128, 160), "kitList", { if (it == 0) "Original" else "Opus $it" }, hint = "What the server sends.") {}
                    }
                }
            },
            Scene("settings_controls_actions") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    SettingsGroup("Where plays are sent") {
                        app.siansa.ui.PickSeveral("Users whose plays are sent", setOf("Max"), listOf("Max", "Kids", "Uncharacteristically long name"), "kitSeveral", { it }) { _, _ -> }
                        app.siansa.ui.ActionRow("Clear song cache", "Clear", "kitAction", hint = "In use: 1.3 GB of 5 GB") {}
                        app.siansa.ui.ActionRow("Test and save", "Save", "kitSave", kind = app.siansa.ui.ActionKind.SAVES, result = "✗ No answer from the incomprehensibly long address") {}
                        app.siansa.ui.ActionRow("Remove all downloads", "Remove", "kitRemove", hint = "412 songs · 3.1 GB", kind = app.siansa.ui.ActionKind.REMOVES) {}
                        app.siansa.ui.PageLink("Tabs and their order", "Settings always stays", "kitLink", value = "5 shown") {}
                        app.siansa.ui.PageLink("How mixing works", "Crossfades, smart crossfade and DJ blends, in the docs", "kitOut", leaves = true) {}
                    }
                }
            },
            // Settings › Storage › Database: what it holds as a number, a bar and its parts, and while they're counted.
            Scene("database_holds") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.DatabaseHolds(databaseScene())
                    app.siansa.ui.DatabaseHolds(databaseScene().copy(parts = emptyMap()))
                }
            },
            // Settings › Storage › Downloads › Downloading now: a book and songs on their way, then what waits.
            Scene("downloading_now") {
                val picture = @Composable { Box(Modifier.size(52.dp).background(Color(0xFF1F6F78))) }
                val mb = 1L shl 20
                Column {
                    app.siansa.ui.DownloadingTotal(11 * mb, books = 1, songs = 2, note = null, covers = false, waiting = 14) {
                        app.siansa.ui.DownloadControl(Icons.Rounded.Pause, "Pause songs") {}
                    }
                    app.siansa.ui.ComingItem(app.siansa.ui.ComingRow("b", "Realizing the Tide: a Book With a Very Long Name", "Ada Quill", null, 120 * mb, 887 * mb, 0.14f, 5 * mb), onClick = {}, picture = picture)
                    app.siansa.ui.ComingItem(app.siansa.ui.ComingRow("s1", "Salt", "The Lanterns", null, 20 * mb, 58 * mb, 0.34f, 4 * mb), onClick = null, picture = picture)
                    app.siansa.ui.ComingItem(app.siansa.ui.ComingRow("s2", "Harbour", "The Lanterns", null, 2 * mb, 4 * mb, 0.5f, 640L * 1024), onClick = null, picture = picture)
                    app.siansa.ui.SectionTitle("Waiting")
                    app.siansa.ui.SavedRow("Low Water", "The Lanterns", null, picture = picture)
                }
            },
            // Nothing on its way, and songs that wait for Wi-Fi.
            Scene("downloading_nothing") {
                Column {
                    app.siansa.ui.DownloadingTotal(null, books = 0, songs = 0, note = null, covers = false, waiting = 0) {}
                    app.siansa.ui.DownloadingTotal(null, books = 0, songs = 0, note = "Waiting for Wi-Fi without a VPN", covers = false, waiting = 14) {
                        app.siansa.ui.DownloadControl(Icons.Rounded.PlayArrow, "Resume") {}
                    }
                }
            },
            // The Downloads page's audiobooks, one downloaded before its title was kept.
            Scene("downloaded_books") {
                val picture = @Composable { Box(Modifier.size(52.dp).background(Color(0xFF1F6F78))) }
                Column {
                    app.siansa.ui.SectionTitle("Audiobooks")
                    app.siansa.ui.DownloadedBookRow(app.siansa.offline.DownloadedBook("b", app.siansa.data.Book("b", "Realizing the Tide: a Book With a Very Long Name", authors = listOf("Ada Quill")), emptyList(), 887L shl 20, 0), picture, {}) {}
                    app.siansa.ui.DownloadedBookRow(app.siansa.offline.DownloadedBook("c", null, emptyList(), 415L shl 20, 0), picture, {}) {}
                }
            },
            // Its three ways to clean up: after compacting it, with a long history beside Siansa Beats' own.
            Scene("database_clean_up") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.DatabaseCleanUp(
                        app.siansa.data.SyncProgress(), plays = 69_001, beats = true, online = true, busy = false, compacted = app.siansa.ui.compactedWords(12_800_000),
                        onCompact = {}, onClear = {}, onRebuild = {}, onStop = {},
                    )
                }
            },
            // While it's made anew, and after that failed without a connection, with nothing played yet.
            Scene("database_rebuild") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.DatabaseCleanUp(
                        app.siansa.data.SyncProgress(app.siansa.data.SyncPhase.SONGS, songs = 18_500, songsExpected = 47_753, afresh = true), plays = 1, beats = false,
                        online = true, busy = false, compacted = null, onCompact = {}, onClear = {}, onRebuild = {}, onStop = {},
                    )
                    app.siansa.ui.DatabaseCleanUp(
                        app.siansa.data.SyncProgress(app.siansa.data.SyncPhase.FAILED, error = "No route to host", afresh = true), plays = 0, beats = true, online = false,
                        busy = false, compacted = null, onCompact = {}, onClear = {}, onRebuild = {}, onStop = {},
                    )
                }
            },
            // The Classic bar with the open tab's name in each of Navigation's three colours: the theme's, the accent, plain.
            Scene("bottom_tabs_name_colours") {
                Column(Modifier.background(app.siansa.ui.bottomBarFill(MaterialTheme.colorScheme.surface))) {
                    for (colour in app.siansa.data.TabNameColour.entries) BottomTabs(NavTab.default, "library", colour) {}
                }
            },
            // Settings › Navigation's Bar: Floating chosen, with its switches and the open tab's name's colour.
            Scene("nav_bar_choice") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.NavBarChoice(
                        app.siansa.data.NavBarStyle.FLOATING, labels = true, fold = true, swipe = false, glass = 30, miniSize = 0, miniGlass = 60,
                        onStyle = {}, onLabels = {}, onFold = {}, onSwipe = {},
                    )
                }
            },
            // Settings › Navigation's Bar with Classic chosen: its Opacity under the style, then the open tab's name's colour.
            Scene("nav_bar_choice_classic") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.NavBarChoice(
                        app.siansa.data.NavBarStyle.CLASSIC, labels = true, fold = true, swipe = false,
                        onStyle = {}, onLabels = {}, onFold = {}, onSwipe = {},
                    )
                }
            },
            // Now playing's second page, in the cover's place over the name: the artist with a biography too long for
            // its lines, a line, then the song with its stars, how it plays and what the server knows. No boxes.
            Scene("player_info_page") {
                OnPlayer {
                    app.siansa.ui.GlassType {
                        Column(Modifier.fillMaxWidth().height(560.dp).padding(Space.Section), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                            app.siansa.ui.PlayerInfoPanes(
                                app.siansa.ui.ArtistInfo(
                                    "The Quiet Tide and the Uncharacteristically Long Name", picture = null, library = "9 releases · 112 songs in your library",
                                    biography = "The Quiet Tide are a band from a harbour town who record at night, when the ferries have stopped. ".repeat(8),
                                ),
                                app.siansa.ui.SongInfo(
                                    listOf("Format" to "FLAC · 24-bit", "Sample rate" to "96 kHz", "Bit rate" to "4,608 kbit/s", "Plays" to "212"), stars = 4,
                                    stream = app.siansa.playback.PlayingAs.file("FLAC", null, 4608) to app.siansa.playback.PlayingAs.of(null, null, 256, cached = false, wifi = false),
                                ),
                                Modifier.weight(1f).fillMaxWidth(),
                            )
                            app.siansa.ui.TitleRow(app.siansa.data.Song(id = "s1", title = "Harbour Lights at the uncharacteristically long quay", artist = "The Quiet Tide"), liked = true, onArtist = {}) {}
                        }
                    }
                }
            },
            // Star ratings (issue #1043): under the title, in About this song with the line under them, and in a song's menu.
            Scene("player_stars") {
                OnPlayer {
                    Column(Modifier.fillMaxWidth().padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                        app.siansa.ui.TitleRow(app.siansa.data.Song(id = "s1", title = "Harbour Lights at the uncharacteristically long quay", artist = "The Quiet Tide"), liked = true, stars = 4, onArtist = {}) {}
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A1418)).padding(Space.Page)) {
                            Text("About this song", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = Space.Medium))
                            app.siansa.ui.AboutRating(4, line = true) {}
                            Text("FORMAT", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.45f))
                            Text("FLAC · 24-bit", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        }
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A1418)).padding(Space.Page)) {
                            app.siansa.ui.AboutRating(0, line = false) {}
                        }
                        app.siansa.ui.RateRow(2) {}
                    }
                }
            },
            // What the phone does with the sound, in the Playing box: a hi-res file resampled in a DJ mix (lit), a 44.1 kHz one between blends, a 44.1 kHz one alone,
            // and Untouched playback.
            Scene("player_stream_sound") {
                OnPlayer {
                    Column(Modifier.fillMaxWidth().padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                        listOf(
                            app.siansa.playback.PlayingAs.file("FLAC", null, 4608) to app.siansa.playback.PlayingAs.of(null, null, 0, false, true, true, fileHz = 96_000, untouched = false, blended = "DJ mix"),
                            app.siansa.playback.PlayingAs.file("FLAC", null, 1608) to app.siansa.playback.PlayingAs.of(null, null, 0, true, true, false, fileHz = 44_100, untouched = false, blended = "crossfade"),
                            app.siansa.playback.PlayingAs.file("FLAC", null, 1608) to app.siansa.playback.PlayingAs.of(null, null, 0, false, true, true, fileHz = 44_100, untouched = false, blended = null),
                            app.siansa.playback.PlayingAs.file("FLAC", null, 4608) to app.siansa.playback.PlayingAs.of(null, null, 0, false, true, true, fileHz = 96_000, untouched = true, blended = null),
                        ).forEach { (file, playing) ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A1418)).padding(Space.Page)) {
                                app.siansa.ui.StreamPath(file, playing)
                            }
                        }
                    }
                }
            },
            // File → Playing in About this song (issue #1038): converted (lit), the original streamed, an Opus download,
            // on a TV with a long name, and offline with only the file type known.
            Scene("player_stream_path") {
                OnPlayer {
                    Column(Modifier.fillMaxWidth().padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                        listOf(
                            app.siansa.playback.PlayingAs.file("FLAC", null, 2116) to app.siansa.playback.PlayingAs.of(null, null, 256, cached = false, wifi = false),
                            app.siansa.playback.PlayingAs.file("FLAC", null, 2116) to app.siansa.playback.PlayingAs.of(null, null, 0, cached = false, wifi = true),
                            app.siansa.playback.PlayingAs.file("ALAC", null, 1411) to app.siansa.playback.PlayingAs.of(null, 192, 0, cached = false, wifi = true),
                            app.siansa.playback.PlayingAs.file("MP3", null, 320) to app.siansa.playback.PlayingAs.of("Uncharacteristically long living room television", null, 0, cached = false, wifi = true),
                            ("M4A" to null) to app.siansa.playback.PlayingAs.of(null, 0, 0, cached = true, wifi = false),
                        ).forEach { (file, playing) ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A1418)).padding(Space.Page)) {
                                app.siansa.ui.StreamPath(file, playing)
                            }
                        }
                    }
                }
            },
            // The queue's Shape your mix: folded, and open with the glide bar and the Surprises bar.
            Scene("queue_mix_shape") {
                OnPlayer {
                    Column(Modifier.padding(vertical = Space.Medium)) {
                        val places = app.siansa.ui.DjBarPlaces(app.siansa.ui.DjBarSpot.default, starting = false)
                        app.siansa.ui.MixShapePanel(places, MixShape.BUILD, 55, open = false, onOpen = {}, onPlace = {}, onSurprise = {})
                        app.siansa.ui.MixShapePanel(places, MixShape.BUILD, 55, open = true, onOpen = {}, onPlace = {}, onSurprise = {})
                        app.siansa.ui.MixShapePanel(places.copy(starting = true), null, null, open = true, onOpen = {}, onPlace = {}, onSurprise = {})
                    }
                }
            },
            // Flow's mood pad (the pick): the pad in its mood's colour with a mix's songs on it, the mood's
            // name, the picks (more and less of a sound, a genre with a long name), + to add, and whose music.
            Scene("mood_shaper") {
                val tuning = app.siansa.mix.VibeTuning(
                    energy = -1, tempo = 1, familiar = -2,
                    sounds = listOf(
                        app.siansa.mix.SoundDial("piano", 3),
                        app.siansa.mix.SoundDial("vocals", -3),
                        app.siansa.mix.SoundDial("Experimental Field Recordings", 3, genre = true),
                        app.siansa.mix.SoundDial("Drone", -3, genre = true),
                    ),
                )
                val dots = (0 until 24).map { app.siansa.mix.PadDot(0.12f + (it * 7 % 11) / 22f, 0.1f + (it * 5 % 9) / 18f) }
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.MoodShaper(tuning, app.siansa.ui.MoodLook(-0.5f, 0.5f), app.siansa.ui.MoodHold(), onChange = {}, dots = dots, traits = false, picker = {})
                }
            },
            // The same before anything is set (Flow), and at the pad's four corners: every mood's colour and name.
            Scene("mood_shaper_unset") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.MoodShaper(app.siansa.mix.VibeTuning(), app.siansa.ui.MoodLook(0f, 0f), app.siansa.ui.MoodHold(), onChange = {}, padNote = app.siansa.ui.FLOW_PAD_NOTE, traits = false, picker = {})
                }
            },
            // Siansa Beats' mixes on Home as records in a crate: the one in front with its record slid
            // out, its neighbours leaning back; a long name; no covers (the sleeves' colours show).
            // Siansa Beats' mixes as tiles: four covers each, two by two, and what's in it.
            Scene("beats_mix_tiles") {
                fun record(key: String, name: String, caption: String) = app.siansa.ui.CrateRecord(key, name, caption, emptyList(), emptyList(), {})
                app.siansa.ui.Shelf("More of you", listOf(
                    record("repeat", "On repeat", "Your most played, lately"),
                    record("rediscover", "Rediscover", "Old favourites, back again"),
                    record("new", "New for you", "Fresh finds near your taste"),
                ), key = { it.key }) { app.siansa.ui.MixMosaicTile(it) }
            },
            // Siansa Beats' mix settings: three parts
            // of one line each, AUTO or TUNED on a mix's line; then with lines open: a number, names left out with a long
            // Untouched playback on the Playback page: its switch with what it does in a few lines,
            // A DJ mix asked for with Untouched playback on: the chooser says what DJ does, and the
            // question that follows.
            Scene("dj_needs_blends") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.RadioModeChoices(djNote = app.siansa.ui.DjNeedsBlends.NOTE) {}
                    // On a TV or speaker, one with a long name.
                    app.siansa.ui.RadioModeChoices(djNote = app.siansa.ui.DjNeedsBlends.note(untouched = true, device = "Upstairs Living Room Samsung Soundbar Q990D")) {}
                    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                        Text(app.siansa.ui.DjNeedsBlends.TITLE, style = MaterialTheme.typography.headlineSmall)
                        Text(app.siansa.ui.DjNeedsBlends.WHY, style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            androidx.compose.material3.TextButton(onClick = {}) { Text("Not now") }
                            androidx.compose.material3.TextButton(onClick = {}) { Text(app.siansa.ui.DjNeedsBlends.YES) }
                        }
                    }
                }
            },
            // and the fades' section saying why it's off.
            Scene("untouched_playback") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    val on = app.siansa.data.AppSettings(untouchedPlayback = true, crossfade = app.siansa.playback.CrossfadeMode.SMART)
                    SettingsGroup("Sound") {
                        app.siansa.ui.SwitchRow("Untouched playback", app.siansa.ui.UNTOUCHED_HINT, true, tag = "untouchedPlayback") {}
                        app.siansa.ui.PageLink("Equaliser", "Ten bands, presets and a pre-amp", "soundEqualiser", value = app.siansa.ui.equaliserSummary(on, on = true, preset = "Rock")) {}
                    }
                    SettingsGroup("Crossfade & DJ blends") {
                        app.siansa.ui.Hint(app.siansa.ui.untouchedBlendsHint(on)!!)
                        app.siansa.ui.CrossfadeModeRow(on.crossfade) {}
                    }
                }
            },
            // Playback's Fades (issue #1368): a slider for each length, and what they're for; with Untouched
            // playback on (issue #1370), the line that says only the volume moves.
            Scene("playback_fades") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    val set = app.siansa.data.AppSettings()
                    SettingsGroup("Fades") { app.siansa.ui.FadesBody(set) { _, _ -> } }
                    val untouched = app.siansa.data.AppSettings(untouchedPlayback = true)
                    SettingsGroup("Fades", tag = "fades-untouched") { app.siansa.ui.FadesBody(untouched) { _, _ -> } }
                }
            },
            // one, how long mixes are kept, and Back to automatic.
            Scene("beats_mix_settings") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.MixSettingsBody(mixSettingsScene(), null, emptyList(), save = { _, _ -> }, again = {})
                }
            },
            Scene("beats_mix_settings_open") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.MixSettingsBody(mixSettingsScene(), "Saved. Make the mixes again to see them now.", emptyList(),
                        save = { _, _ -> }, again = {}, opened = setOf("now", "out", "siansa"))
                }
            },
            Scene("record_crate") {
                fun record(key: String, name: String, caption: String) = app.siansa.ui.CrateRecord(key, name, caption, emptyList(), emptyList(), {})
                Column(Modifier.padding(vertical = Space.Page)) {
                    app.siansa.ui.SectionTitle("For now", top = 0.dp)
                    app.siansa.ui.RecordCrate(
                        listOf(
                            record("now-1", "Velvet Undertow", "Slow synths and hazy voices"),
                            record("now-2", "Neo-Classical Downtempo Drift", "Strings, soft beats and field recordings drifting by"),
                            record("now-3", "Driving Post-Punk", "Wiry guitars and restless drums"),
                        ),
                    )
                }
            },
            // The carousel with each name and its line on the cover: long names keep whole words,
            // a long line ends with "…", all over a soft fade at the sleeve's foot.
            Scene("record_crate_on_cover") {
                fun record(key: String, name: String, caption: String) = app.siansa.ui.CrateRecord(key, name, caption, emptyList(), emptyList(), {})
                Column(Modifier.padding(vertical = Space.Page)) {
                    app.siansa.ui.SectionTitle("Made for you", top = 0.dp)
                    app.siansa.ui.RecordCrate(
                        listOf(
                            record("made-1", "Velvet Undertow", "Slow synths and hazy voices"),
                            record("made-2", "Neo-Classical Downtempo With Field Recordings", "Strings, soft beats and field recordings drifting by on a rainy afternoon"),
                            record("made-3", "Driving Post-Punk", "Wiry guitars and restless drums"),
                        ),
                        namesOnCover = true,
                    )
                }
            },
            // Shortcuts in each layout: two a row, and a wide card for each, with long names.
            Scene("shortcut_layouts") {
                val tiles = listOf(
                    app.siansa.ui.GridTile("s1", "Liked songs", null, androidx.compose.ui.graphics.Color(0xFF4B2BD6) to androidx.compose.ui.graphics.Color(0xFF8FD3C8), Icons.Rounded.Favorite, {}, subtitle = "Your hearts"),
                    app.siansa.ui.GridTile("s2", "Neo-Classical Downtempo With Field Recordings", null, app.siansa.ui.tileColors("s2"), null, {}, subtitle = "Mix", play = {}),
                    app.siansa.ui.GridTile("s3", "Kinetic Flow State", null, app.siansa.ui.tileColors("s3"), null, {}, subtitle = "Mix"),
                    app.siansa.ui.GridTile("s4", "Rediscover", null, app.siansa.ui.tileColors("s4"), null, {}, subtitle = "Mix"),
                    app.siansa.ui.GridTile("s5", "Night Drive", null, app.siansa.ui.tileColors("s5"), Icons.Rounded.Radio, {}, subtitle = "Radio"),
                    app.siansa.ui.GridTile("s6", "In Verses", null, app.siansa.ui.tileColors("s6"), null, {}, subtitle = "Album"),
                )
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.ShortcutTiles(tiles, null, Modifier.padding(horizontal = Space.Page))
                    app.siansa.ui.ShortcutTiles(tiles.take(3), app.siansa.data.LookVariant.WIDE, Modifier.padding(horizontal = Space.Page))
                }
            },
            // Shortcut tiles in each Colour, two a row and wide: from the cover (their own colours where they have none),
            // Glow and Fade.
            Scene("shortcut_colours") {
                val tiles = listOf(
                    app.siansa.ui.GridTile("s1", "On repeat", null, app.siansa.ui.tileColors("s1"), null, {}, subtitle = "Mix"),
                    app.siansa.ui.GridTile("s2", "Neo-Classical Downtempo With Field Recordings", null, app.siansa.ui.tileColors("s2"), null, {}, subtitle = "Mix"),
                    app.siansa.ui.GridTile("s3", "Benthic Surge", null, app.siansa.ui.tileColors("s3"), null, {}, subtitle = "Mix"),
                    app.siansa.ui.GridTile("s4", "Night Drive", null, app.siansa.ui.tileColors("s4"), Icons.Rounded.Radio, {}, subtitle = "Radio"),
                )
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    for (colour in app.siansa.data.PictureColours.OFFERED) CompositionLocalProvider(app.siansa.ui.LocalPictureColours provides colour) {
                        app.siansa.ui.ShortcutTiles(tiles, null, Modifier.padding(horizontal = Space.Page))
                        app.siansa.ui.ShortcutTiles(tiles.takeLast(1), app.siansa.data.LookVariant.WIDE, Modifier.padding(horizontal = Space.Page))
                    }
                }
            },
            // Shortcuts without a cover in a row with no colour, two a row and slim: each square keeps its own colours, and is
            // plain in black and white.
            Scene("shortcut_no_colour") {
                val tiles = listOf(
                    app.siansa.ui.GridTile("s1", "Heavy Metal", null, app.siansa.ui.tileColors("s1"), Icons.Rounded.Radio, {}, subtitle = "Radio"),
                    app.siansa.ui.GridTile("s2", "Neo-Classical Downtempo With Field Recordings", null, app.siansa.ui.tileColors("s2"), Icons.Rounded.Radio, {}, subtitle = "Radio"),
                    app.siansa.ui.GridTile("s3", "Folk", null, app.siansa.ui.tileColors("s3"), Icons.Rounded.Radio, {}, subtitle = "Radio"),
                    app.siansa.ui.GridTile("s4", "Liked songs", null, androidx.compose.ui.graphics.Color(0xFF4B2BD6) to androidx.compose.ui.graphics.Color(0xFF8FD3C8), Icons.Rounded.Favorite, {}, subtitle = "Your hearts"),
                )
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    for (grey in listOf(false, true)) CompositionLocalProvider(
                        app.siansa.ui.LocalPictureColours provides app.siansa.data.PictureColours.NONE, app.siansa.ui.LocalBlackWhite provides grey,
                    ) {
                        app.siansa.ui.ShortcutTiles(tiles, null, Modifier.padding(horizontal = Space.Page))
                        app.siansa.ui.ShortcutTiles(tiles.take(1), app.siansa.data.LookVariant.WIDE, Modifier.padding(horizontal = Space.Page))
                    }
                }
            },
            // An artist's picture is round whatever the row's Pictures (issue #1355): as it comes, Frost and Stickers,
            // then one with no photo, which keeps the row's own picture.
            Scene("artist_round_pictures") {
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, _ ->
                    val c = app.siansa.ui.tileColors(id ?: "none")
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c.first, c.second))) })
                }
                coversRead(app.siansa.data.PictureStyle.entries.associate { "artist-$it" to app.siansa.ui.tileColors("artist-$it").first })
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
                    Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                        for (pair in listOf(app.siansa.data.PictureStyle.AUTO to app.siansa.data.PictureStyle.FROST, app.siansa.data.PictureStyle.PILE to app.siansa.data.PictureStyle.AURA)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.Page)) {
                                for (style in listOf(pair.first, pair.second)) {
                                    val photo = if (style == app.siansa.data.PictureStyle.AURA) null else "artist-$style"
                                    app.siansa.ui.CardPicture(listOf(photo), photo, app.siansa.ui.tileColors("thornhill"), "Thornhill radio", Modifier.weight(1f).aspectRatio(1f), style = style, round = true)
                                }
                            }
                        }
                    }
                }
            },
            // A hero in each Colour (issue #1351), and at half of Home's Intensity.
            Scene("home_hero_card_colours") {
                val item = app.siansa.ui.HomeItem("h1", "Clear-sky mix", "High-energy music, sung", open = {}, colors = Color(0xFF3A6FB0) to Color(0xFF30206A))
                Column {
                    for ((colour, intensity) in app.siansa.data.PictureColours.OFFERED.map { it to 100 } + (app.siansa.data.PictureColours.COVERS to 50)) {
                        CompositionLocalProvider(app.siansa.ui.LocalPictureColours provides colour, app.siansa.ui.LocalCardStrength provides app.siansa.ui.CardStrength.of(intensity)) {
                            app.siansa.ui.HomeLookRow(HomeLook.BANNER, "hero", "${colour.label}, $intensity", listOf(item), play = {})
                        }
                    }
                }
            },
            // Cards without their lines: a hero's, the next ones' under it and a row of tiles'.
            Scene("cards_without_lines") {
                fun item(key: String, name: String, line: String) = app.siansa.ui.HomeItem(key, name, line, open = {})
                val items = listOf(
                    item("h1", "Clear-sky mix", "High-energy music, sung · 50 songs"),
                    item("h2", "Smoky Metalcore", "Calm metalcore"), item("h3", "Lively mix", "High-energy music"),
                    item("h4", "Easy Alternative Rock", "Steady alternative rock, sung"),
                )
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCardLines provides false, app.siansa.ui.LocalLookVariant provides app.siansa.data.LookVariant.HERO_THREE) {
                    Column {
                        HomeLookRow(HomeLook.BANNER, "now", "For now", items, play = {})
                        app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.TILES, "made", "Made for you", items)
                    }
                }
            },
            Scene("featured_and_hero") {
                fun item(key: String, name: String, line: String) = app.siansa.ui.HomeItem(key, name, line, open = {})
                val items = listOf(
                    item("f1", "Neo-Classical Downtempo With Field Recordings", "Strings, soft beats and field recordings drifting by on a rainy afternoon"),
                    item("f2", "Kinetic Flow State", "Driving beats"), item("f3", "Forest path, dappled light", "Soft folk"),
                    item("f4", "Night Drive", "Synths"), item("f5", "Velvet Undertow", "Hazy voices"), item("f6", "Ethereal Shadow", "Dark ambient"),
                )
                Column(verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    CompositionLocalProvider(LocalLookVariant provides app.siansa.data.LookVariant.HERO) { HomeLookRow(HomeLook.BANNER, "made", "Made for you", items, play = {}) }
                    app.siansa.ui.HomeFeaturedGrid("Made for you", items)
                }
            },
            // A card's picture in each style, with covers drawn as colours: no server here.
            Scene("card_pictures") {
                val fakes = mapOf(
                    "a" to (Color(0xFFE8D44D) to Color(0xFFB8860B)), "b" to (Color(0xFF1F6F78) to Color(0xFF0B2B30)),
                    "c" to (Color(0xFFF2F2F3) to Color(0xFF9A9AA0)), "d" to (Color(0xFFC2185B) to Color(0xFF4A0A24)),
                )
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, filter ->
                    val c = fakes[id] ?: (Color.DarkGray to Color.Black)
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c.first, c.second)), colorFilter = filter) })
                }
                val covers = listOf("b", "b", "b", "a", "c", "d")
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        for (style in app.siansa.data.PictureStyle.entries) {
                            Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                                app.siansa.ui.CardPicture(covers, null, Color(0xFF5B2A86) to Color(0xFF1E1E22), "Neo-Classical Downtempo Velvet Undertow",
                                    Modifier.size(104.dp), style = style, showName = true, artists = "Sleep Token, Deftones, Loathe")
                                Text(style.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                            app.siansa.ui.CardPicture(emptyList(), null, Color(0xFF5B2A86) to Color(0xFF1E1E22), "No covers yet", Modifier.size(104.dp), style = app.siansa.data.PictureStyle.GLOW, showName = true)
                            Text("No covers", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            },
            // One rule for a picture's colours (issue #1672; a Made for Kids mix in Cut-outs, painted
            // in the row's Moss green, on a maroon page made up from the mix's id): Moss cards of covers in the covers'
            // own colours, and a mix's page in its picture's colour.
            Scene("picture_colours_from_covers") {
                val fakes = mapOf(
                    "pc-arne" to Color(0xFF2E9A3A), "pc-pinocchio" to Color(0xFF2F6FB0),
                    "pc-sponge" to Color(0xFFF0E070), "pc-maffay" to Color(0xFF151515),
                )
                // Their colours as the phone has read them, so the rule has covers' colours to paint with.
                coversRead(fakes)
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, filter ->
                    val c = fakes[id] ?: Color.DarkGray
                    Box(modifier.clip(shape).drawBehind { drawRect(c, colorFilter = filter) })
                }
                val covers = listOf("pc-arne", "pc-arne", "pc-pinocchio", "pc-sponge", "pc-maffay")
                val songs = covers.mapIndexed { i, c -> app.siansa.data.Song(id = "pc$i", title = "Song $i", albumId = "pc-a$c", coverArt = c) }
                val mix = app.siansa.data.Mix("pc-mix", "beats-now", "2026-12-10", "Candlelit Cabin Chorus", "", "", songs, 0L, false)
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
                    Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        // Wrapping, so the card with no covers shows beside them.
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                            for (style in listOf(app.siansa.data.PictureStyle.CUTOUTS, app.siansa.data.PictureStyle.PILE, app.siansa.data.PictureStyle.MOSAIC)) {
                                Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                                    app.siansa.ui.CardPicture(covers, null, Color(0xFF7A2040) to Color(0xFF402030), "Candlelit Cabin Chorus, Made for Kids",
                                        Modifier.size(104.dp), style = style, showName = true)
                                    Text(style.label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                                app.siansa.ui.CardPicture(emptyList(), null, Color(0xFF7A2040) to Color(0xFF402030), "No covers", Modifier.size(104.dp),
                                    style = app.siansa.data.PictureStyle.GLOW, showName = true)
                                Text("No covers", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        // A mix's page: its colour behind its picture, as the page paints it.
                        Box(Modifier.fillMaxWidth().background(app.siansa.ui.mixPageColour(mix, mix.id, drawn = null)).padding(Space.Page), contentAlignment = Alignment.Center) {
                            app.siansa.ui.CardPicture(covers, null, app.siansa.ui.tileColors(mix.id), mix.title, Modifier.size(160.dp),
                                style = app.siansa.data.PictureStyle.CUTOUTS, names = false)
                        }
                    }
                }
            },
            // On this day as it comes, tall cards with the day's new, and as Wide with Play. Spotlight is tall: it has its own.
            Scene("on_this_day") {
                WithCovers {
                    Column {
                        RowScene("On this day", memories(), app.siansa.mix.CardRow(HomeLook.STORIES))
                        RowScene("On this day", memories(), app.siansa.mix.CardRow(HomeLook.WIDE))
                    }
                }
            },
            // Spotlight, with its artists.
            Scene("on_this_day_spotlight") {
                val artists = app.siansa.data.PictureStyle.ARTISTS
                WithCovers { RowScene("On this day", memories(artists), app.siansa.mix.CardRow(HomeLook.SPOTLIGHT, picture = artists)) }
            },
            // Last month's recap beside the others: its month under it.
            Scene("on_this_day_last_month") {
                WithCovers { RowScene("On this day", memories(kinds = app.siansa.ui.OnThisDay.KINDS - app.siansa.mix.TimeListKind.YEAR_AGO), app.siansa.mix.CardRow(HomeLook.STORIES)) }
            },
            // With its artists' pictures.
            Scene("on_this_day_artists") {
                val artists = app.siansa.data.PictureStyle.ARTISTS
                WithCovers {
                    Column { for (look in listOf(HomeLook.STORIES, HomeLook.WIDE)) RowScene("On this day", memories(artists), app.siansa.mix.CardRow(look, picture = artists)) }
                }
            },
            // As Siansa Beats makes it, with the covers it drew: its own three card types and the Portal's tiles, then the others.
            Scene("on_this_day_beats") { BeatsMemoriesScene(listOf(HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE), 0.5f, portal = true) },
            // The row's own Pictures where Siansa Beats made it, and a carousel's four covers.
            Scene("home_rows_own_pictures") { RowsOwnPicturesScene(0.55f) },
            Scene("on_this_day_beats_any_type") { BeatsMemoriesScene(listOf(HomeLook.BANNER, HomeLook.CAROUSEL, HomeLook.TILES, HomeLook.COVER_GRID, HomeLook.LIST, HomeLook.GRID), 0.33f) },
            // Each of its three in each Colour, top to bottom, and with its colour alone.
            Scene("home_colour_none") { NoColourScene(0.38f) },
            Scene("home_black_white") { BlackWhiteScene(0.36f) },
            Scene("home_corners") { CornersScene(0.42f) },
            Scene("on_this_day_layouts_stories") { MemoryColoursScene(HomeLook.STORIES, 0.65f) },
            Scene("on_this_day_layouts_spotlight") { MemoryColoursScene(HomeLook.SPOTLIGHT, 0.47f) },
            Scene("on_this_day_layouts_wide") { MemoryColoursScene(HomeLook.WIDE, 0.8f) },
            // The types there were for On this day alone, for any row: albums, radios, artists and a book partly read.
            Scene("any_row_stories") { AnyRowScene(HomeLook.STORIES, 0.65f) },
            Scene("any_row_spotlight") { AnyRowScene(HomeLook.SPOTLIGHT, 0.47f) },
            Scene("any_row_wide") { AnyRowScene(HomeLook.WIDE, 0.8f) },
            // On this day as the types every other row has.
            Scene("on_this_day_any_type") {
                WithCovers(0.6f) {
                    Column { for (look in listOf(HomeLook.BANNER, HomeLook.CAROUSEL, HomeLook.TILES, HomeLook.LIST, HomeLook.GRID)) RowScene(look.label, memories(), app.siansa.mix.CardRow(look)) }
                }
            },
            // Each set of picture colours on a Colour picture and a sticker pile.
            Scene("picture_colours") {
                val fakes = mapOf("a" to Color(0xFFE8D44D), "b" to Color(0xFF1F6F78), "c" to Color(0xFFF2F2F3), "d" to Color(0xFFC2185B))
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, filter ->
                    val c = fakes[id] ?: Color.DarkGray
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c, Color.Black)), colorFilter = filter) })
                }
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        for (set in app.siansa.data.PictureColours.OFFERED) {
                            androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalPictureColours provides set) {
                                Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                                    app.siansa.ui.CardPicture(listOf("b", "a", "c", "d"), null, Color(0xFF6B5E4E) to Color(0xFF3B3328), "Dusty Roads",
                                        Modifier.size(104.dp), style = app.siansa.data.PictureStyle.AURA, showName = true)
                                    Text(set.label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            },
            // Holding an album's cover: its card, with a long name.
            // The album's + (issue #1331): the shortcut, the card on Home, its download, the queue, playlists, then Play next, your rating and its
            // images, with a long name.
            Scene("album_actions") {
                Column {
                    val album = app.siansa.data.Album("al1", "Grand Theft Auto VI: The Album (Original Soundtrack, Deluxe Edition)", "Various Artists", year = 2026)
                    androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, shape, _ ->
                        androidx.compose.foundation.layout.Box(m.clip(shape).background(androidx.compose.ui.graphics.Color(0xFF0E7490)))
                    }) {
                        app.siansa.ui.AlbumActions(album, 24, stars = 4, download = app.siansa.ui.AlbumDownload(true, 9, 24),
                            onRate = {}, onPlayNext = {}, onQueue = {}, onPlaylist = {}, onDownload = {}, onClearImages = {},
                            shortcut = app.siansa.ui.PinToggle(false) {}, card = app.siansa.ui.PinToggle(true) {})
                    }
                }
            },
            // A song's card (issue #1771), from its ⋮ or by holding it: the same design as the album's ⊕ card, with a queue's own
            // lines after the download, and a long name.
            Scene("song_card") {
                Column {
                    val song = app.siansa.data.Song("s1", "Harbour Lights (Extended Night Mix, Remastered Unbelievably Long)", artist = "Glass Harbour", album = "Low Tide", albumId = "al1", artistId = "ar1", durationSec = 218)
                    val none: () -> Unit = {}
                    androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, shape, _ ->
                        androidx.compose.foundation.layout.Box(m.clip(shape).background(androidx.compose.ui.graphics.Color(0xFF1E5C8A)))
                    }) {
                        app.siansa.ui.SongCard(
                            song, stars = 4, liked = true, download = app.siansa.ui.SongDownload.NONE, artists = 1,
                            actions = app.siansa.ui.SongCardActions(
                                rate = {}, playNext = none, queue = none, like = none, playlist = none, mix = none, path = none,
                                similar = none, similarAlbums = none, download = none, album = none, artist = none, details = none,
                            ),
                            close = none,
                        ) { close ->
                            app.siansa.ui.SongCardLine(Icons.Rounded.Delete, "Remove from queue", "queueRemove", close) {}
                        }
                    }
                }
            },
            // Several songs ticked (issue #2083): the heading, rows with a number and with a cover, and both bars.
            Scene("song_ticks") { SongTicksScene() },
            Scene("song_ticks_more") {
                app.siansa.ui.TickMore(TICKED_SONGS, onPlay = {}, onPlayNext = {}, onPlaylist = {}, onDownload = {}, onRemove = {})
            },
            Scene("album_cover_sheet") {
                app.siansa.ui.AlbumCoverChoices("Grand Theft Auto VI: The Album (Original Soundtrack, Deluxe Edition)") {}
            },
            // Tiles at each Size (Size for tiles too, not only the carousel).
            Scene("tile_sizes") {
                Row(Modifier.padding(Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    for (size in app.siansa.data.CrateSize.OFFERED) {
                        Column(Modifier.width(app.siansa.ui.tileWidth(size))) {
                            app.siansa.ui.CardPicture(emptyList(), null, Color(0xFF6B5E4E) to Color(0xFF3B3328), "Steady Alternative Rock Anthems",
                                Modifier.fillMaxWidth().size(app.siansa.ui.tileWidth(size)), style = app.siansa.data.PictureStyle.AURA, names = false)
                            app.siansa.ui.TileNames("Steady Alternative Rock Anthems", "Steady alternative rock, mostly sung")
                        }
                    }
                }
            },
            // Names on the picture for pictures without their own (a fade of its colour), and Aura's own.
            Scene("names_on_pictures") {
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, filter ->
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(Color(0xFFE9D9B8), Color(0xFFC9B38A))), colorFilter = filter) })
                }
                coversRead(mapOf("a" to Color(0xFFE9D9B8)))
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
                    Row(Modifier.padding(Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        for (style in listOf(app.siansa.data.PictureStyle.MOSAIC, app.siansa.data.PictureStyle.COVER, app.siansa.data.PictureStyle.AURA)) {
                            app.siansa.ui.CardPicture(listOf("a", "b", "c", "d"), null, Color(0xFF6B5E4E) to Color(0xFF3B3328), "Steady Alternative Rock Anthems",
                                Modifier.size(140.dp), style = style, names = true, line = "Steady alternative rock, mostly sung")
                        }
                    }
                }
            },
            // A shown user's mixes on Home (issue #1624; the mockup): their name on the row and a tag on each
            // cover, here with a long name, as tiles and in the carousel.
            Scene("shown_user_mixes") {
                fun record(key: String, name: String, caption: String) = app.siansa.ui.CrateRecord(key, name, caption, emptyList(), emptyList(), {})
                val records = listOf(
                    record("now-1", "Sunny Singalong", "Bouncy songs to clap along to"),
                    record("now-2", "Tractor Morning", "Farm songs and silly animals"),
                    record("now-3", "Quiet Time", "Soft songs for winding down"),
                )
                Column(verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalWhose provides "Kids") {
                        app.siansa.ui.Shelf(app.siansa.net.BeatsMixes.titleFor("Made for you", "Kids"), records, key = { it.key }) { app.siansa.ui.MixMosaicTile(it) }
                    }
                    androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalWhose provides "Christopherson") {
                        app.siansa.ui.SectionTitle(app.siansa.net.BeatsMixes.titleFor("For now", "Christopherson"))
                        app.siansa.ui.RecordCrate(records)
                    }
                }
            },
            // Arrange Home with Max's and Kids' rows (issue #1624): two-tone tags with whose they are, a long name too.
            Scene("arrange_home_shown_users") {
                app.siansa.ui.ArrangeHomeSheet(
                    order = listOf(app.siansa.data.HomeSection.CAROUSEL, app.siansa.data.HomeSection.MADE_FOR_YOU, app.siansa.data.HomeSection.SHOWN_NOW, app.siansa.data.HomeSection.SHOWN_MADE, app.siansa.data.HomeSection.SHOWN_MORE).map(app.siansa.data.HomeRow::of),
                    hidden = emptySet(), onChange = {}, onHiddenChange = {},
                    holds = app.siansa.ui.beatsRows(true) + app.siansa.ui.shownRows(true),
                    names = app.siansa.ui.shownNames(listOf("Kids", "Christopherson")),
                    whose = app.siansa.ui.rowOwners(app.siansa.ui.beatsRows(true).keys + app.siansa.ui.shownRows(true).keys, "Max", listOf("Kids", "Christopherson")),
                )
            },
            // Arrange Home with Siansa Beats' rows: the line under a name wraps instead of being cut.
            Scene("arrange_home_beats_rows") {
                app.siansa.ui.ArrangeHomeSheet(
                    order = listOf(app.siansa.data.HomeSection.CAROUSEL, app.siansa.data.HomeSection.MADE_FOR_YOU, app.siansa.data.HomeSection.MORE_OF_YOU, app.siansa.data.HomeSection.ON_THIS_DAY, app.siansa.data.HomeSection.PODCASTS).map(app.siansa.data.HomeRow::of),
                    hidden = emptySet(), onChange = {}, onHiddenChange = {},
                    holds = app.siansa.ui.beatsRows(true, memories = true),
                )
            },
            // Home's Your listening card (issues #1341, #1343, #1347): each of its pages, with long names, in some of
            // its colours; a time with nothing; its colours under its cog; and its row in Arrange Home.
            Scene("listening_card") {
                coversRead(mapOf("a" to Color(0xFF1F6F78)))
                fun list(kind: String, title: String, tag: String, line: String, n: Int) =
                    app.siansa.mix.TimeCardList(kind, title, tag, line, (1..n).map { "$kind-$it" }, (1..n).map { 60 - it * 7 / 6 }, listOf("a"), year = 2025)
                fun range(r: app.siansa.mix.ListenRange) = app.siansa.mix.RangeData(r.id, list(r.listKind, "Top songs", "", r.label, 50),
                    listOf("Sleep Token" to 575, "Karnivool" to 278, "An Artist With a Very Long Name" to 169, "Pola & Bryson" to 132, "Thornhill" to 121).map { (n, p) -> app.siansa.mix.CardArtist(n, p, id = n) },
                    listOf("Progressive metal" to 34, "Drum and bass" to 21, "Folk" to 12, "Ambient" to 9, "Alternative rock" to 7).map { (n, p) -> app.siansa.mix.CardGenre(n, p) })
                val card = app.siansa.mix.TimeCard("2026-11-23", listOf(
                    list("year_ago", "This time last year", "NOV 2025", "November 2025", 48), list("day", "This day last year", "23 NOV", "23 November 2025", 12),
                    list("last_month", "Last month", "OCT", "October 2026", 50), list("last_year", "Your 2025", "2025", "2025", 50),
                ), app.siansa.mix.TIME_CARD_MAKE, listOf(range(app.siansa.mix.ListenRange.MONTH), app.siansa.mix.RangeData("week")))
                fun songs(ids: List<String>) = ids.mapIndexed { i, id -> app.siansa.data.Song(id = id, title = if (i == 0) "A Song With a Very Long Name Indeed" else "Song ${i + 1}", artist = "Artist ${i + 1}", coverArt = "c$i") }
                val actions = app.siansa.ui.ListeningActions({ songs(it) }, { _, _, _ -> }, {}, {}, {})
                // Stand-in covers: the scene has no server to ask.
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, _ ->
                    val c = app.siansa.ui.tileColors(id ?: "none")
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c.first, c.second))) })
                }
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) { Column { app.siansa.ui.ListeningCard(card, app.siansa.mix.ListenRange.MONTH, actions) } }
            },
            Scene("listening_card_artists") {
                fun list(kind: String, title: String, tag: String, line: String, n: Int) =
                    app.siansa.mix.TimeCardList(kind, title, tag, line, (1..n).map { "$kind-$it" }, (1..n).map { 60 - it * 7 / 6 }, listOf("a"), year = 2025)
                fun range(r: app.siansa.mix.ListenRange) = app.siansa.mix.RangeData(r.id, list(r.listKind, "Top songs", "", r.label, 50),
                    listOf("Sleep Token" to 575, "Karnivool" to 278, "An Artist With a Very Long Name" to 169, "Pola & Bryson" to 132, "Thornhill" to 121).map { (n, p) -> app.siansa.mix.CardArtist(n, p, id = n) },
                    listOf("Progressive metal" to 34, "Drum and bass" to 21, "Folk" to 12, "Ambient" to 9, "Alternative rock" to 7).map { (n, p) -> app.siansa.mix.CardGenre(n, p) })
                val card = app.siansa.mix.TimeCard("2026-11-23", listOf(
                    list("year_ago", "This time last year", "NOV 2025", "November 2025", 48), list("day", "This day last year", "23 NOV", "23 November 2025", 12),
                    list("last_month", "Last month", "OCT", "October 2026", 50), list("last_year", "Your 2025", "2025", "2025", 50),
                ), app.siansa.mix.TIME_CARD_MAKE, listOf(range(app.siansa.mix.ListenRange.MONTH), app.siansa.mix.RangeData("week")))
                fun songs(ids: List<String>) = ids.mapIndexed { i, id -> app.siansa.data.Song(id = id, title = if (i == 0) "A Song With a Very Long Name Indeed" else "Song ${i + 1}", artist = "Artist ${i + 1}", coverArt = "c$i") }
                val actions = app.siansa.ui.ListeningActions({ songs(it) }, { _, _, _ -> }, {}, {}, {})
                // Stand-in covers: the scene has no server to ask.
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, _ ->
                    val c = app.siansa.ui.tileColors(id ?: "none")
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c.first, c.second))) })
                }
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) { Column { app.siansa.ui.ListeningCard(card.copy(ranges = card.ranges.map { it.copy(songs = null) }), app.siansa.mix.ListenRange.MONTH, actions) } }
            },
            Scene("listening_card_genres") {
                fun list(kind: String, title: String, tag: String, line: String, n: Int) =
                    app.siansa.mix.TimeCardList(kind, title, tag, line, (1..n).map { "$kind-$it" }, (1..n).map { 60 - it * 7 / 6 }, listOf("a"), year = 2025)
                fun range(r: app.siansa.mix.ListenRange) = app.siansa.mix.RangeData(r.id, list(r.listKind, "Top songs", "", r.label, 50),
                    listOf("Sleep Token" to 575, "Karnivool" to 278, "An Artist With a Very Long Name" to 169, "Pola & Bryson" to 132, "Thornhill" to 121).map { (n, p) -> app.siansa.mix.CardArtist(n, p, id = n) },
                    listOf("Progressive metal" to 34, "Drum and bass" to 21, "Folk" to 12, "Ambient" to 9, "Alternative rock" to 7).map { (n, p) -> app.siansa.mix.CardGenre(n, p) })
                val card = app.siansa.mix.TimeCard("2026-11-23", listOf(
                    list("year_ago", "This time last year", "NOV 2025", "November 2025", 48), list("day", "This day last year", "23 NOV", "23 November 2025", 12),
                    list("last_month", "Last month", "OCT", "October 2026", 50), list("last_year", "Your 2025", "2025", "2025", 50),
                ), app.siansa.mix.TIME_CARD_MAKE, listOf(range(app.siansa.mix.ListenRange.MONTH), app.siansa.mix.RangeData("week")))
                fun songs(ids: List<String>) = ids.mapIndexed { i, id -> app.siansa.data.Song(id = id, title = if (i == 0) "A Song With a Very Long Name Indeed" else "Song ${i + 1}", artist = "Artist ${i + 1}", coverArt = "c$i") }
                val actions = app.siansa.ui.ListeningActions({ songs(it) }, { _, _, _ -> }, {}, {}, {})
                // Stand-in covers: the scene has no server to ask.
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, _ ->
                    val c = app.siansa.ui.tileColors(id ?: "none")
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c.first, c.second))) })
                }
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) { Column { app.siansa.ui.ListeningCard(card.copy(ranges = card.ranges.map { it.copy(songs = null, artists = emptyList()) }), app.siansa.mix.ListenRange.MONTH, actions) } }
            },
            Scene("listening_card_back") {
                fun list(kind: String, title: String, tag: String, line: String, n: Int) =
                    app.siansa.mix.TimeCardList(kind, title, tag, line, (1..n).map { "$kind-$it" }, (1..n).map { 60 - it * 7 / 6 }, listOf("a"), year = 2025)
                fun range(r: app.siansa.mix.ListenRange) = app.siansa.mix.RangeData(r.id, list(r.listKind, "Top songs", "", r.label, 50),
                    listOf("Sleep Token" to 575, "Karnivool" to 278, "An Artist With a Very Long Name" to 169, "Pola & Bryson" to 132, "Thornhill" to 121).map { (n, p) -> app.siansa.mix.CardArtist(n, p, id = n) },
                    listOf("Progressive metal" to 34, "Drum and bass" to 21, "Folk" to 12, "Ambient" to 9, "Alternative rock" to 7).map { (n, p) -> app.siansa.mix.CardGenre(n, p) })
                val card = app.siansa.mix.TimeCard("2026-11-23", listOf(
                    list("year_ago", "This time last year", "NOV 2025", "November 2025", 48), list("day", "This day last year", "23 NOV", "23 November 2025", 12),
                    list("last_month", "Last month", "OCT", "October 2026", 50), list("last_year", "Your 2025", "2025", "2025", 50),
                ), app.siansa.mix.TIME_CARD_MAKE, listOf(range(app.siansa.mix.ListenRange.MONTH), app.siansa.mix.RangeData("week")))
                fun songs(ids: List<String>) = ids.mapIndexed { i, id -> app.siansa.data.Song(id = id, title = if (i == 0) "A Song With a Very Long Name Indeed" else "Song ${i + 1}", artist = "Artist ${i + 1}", coverArt = "c$i") }
                val actions = app.siansa.ui.ListeningActions({ songs(it) }, { _, _, _ -> }, {}, {}, {})
                // Stand-in covers: the scene has no server to ask.
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, _ ->
                    val c = app.siansa.ui.tileColors(id ?: "none")
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c.first, c.second))) })
                }
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) { Column { app.siansa.ui.ListeningCard(card.copy(ranges = emptyList()), app.siansa.mix.ListenRange.MONTH, actions) } }
            },
            Scene("listening_card_nothing") {
                fun list(kind: String, title: String, tag: String, line: String, n: Int) =
                    app.siansa.mix.TimeCardList(kind, title, tag, line, (1..n).map { "$kind-$it" }, (1..n).map { 60 - it * 7 / 6 }, listOf("a"), year = 2025)
                fun range(r: app.siansa.mix.ListenRange) = app.siansa.mix.RangeData(r.id, list(r.listKind, "Top songs", "", r.label, 50),
                    listOf("Sleep Token" to 575, "Karnivool" to 278, "An Artist With a Very Long Name" to 169, "Pola & Bryson" to 132, "Thornhill" to 121).map { (n, p) -> app.siansa.mix.CardArtist(n, p, id = n) },
                    listOf("Progressive metal" to 34, "Drum and bass" to 21, "Folk" to 12, "Ambient" to 9, "Alternative rock" to 7).map { (n, p) -> app.siansa.mix.CardGenre(n, p) })
                val card = app.siansa.mix.TimeCard("2026-11-23", listOf(
                    list("year_ago", "This time last year", "NOV 2025", "November 2025", 48), list("day", "This day last year", "23 NOV", "23 November 2025", 12),
                    list("last_month", "Last month", "OCT", "October 2026", 50), list("last_year", "Your 2025", "2025", "2025", 50),
                ), app.siansa.mix.TIME_CARD_MAKE, listOf(range(app.siansa.mix.ListenRange.MONTH), app.siansa.mix.RangeData("week")))
                fun songs(ids: List<String>) = ids.mapIndexed { i, id -> app.siansa.data.Song(id = id, title = if (i == 0) "A Song With a Very Long Name Indeed" else "Song ${i + 1}", artist = "Artist ${i + 1}", coverArt = "c$i") }
                val actions = app.siansa.ui.ListeningActions({ songs(it) }, { _, _, _ -> }, {}, {}, {})
                // Stand-in covers: the scene has no server to ask.
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, _ ->
                    val c = app.siansa.ui.tileColors(id ?: "none")
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c.first, c.second))) })
                }
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) { Column { app.siansa.ui.ListeningCard(card, app.siansa.mix.ListenRange.WEEK, actions) } }
            },
            Scene("listening_colours") {
                Column(Modifier.padding(Space.Section)) { app.siansa.ui.RowColourPicker(null, app.siansa.data.PictureColours.GLOW) {} }
            },
            Scene("arrange_home_time_machine") {
                app.siansa.ui.ArrangeHomeSheet(
                    order = listOf(app.siansa.data.HomeSection.QUICK, app.siansa.data.HomeSection.TIME_MACHINE, app.siansa.data.HomeSection.RECENT).map(app.siansa.data.HomeRow::of),
                    hidden = emptySet(), onChange = {}, onHiddenChange = {},
                    // With New card, under the colours folded to one line.
                    onCreateCard = {},
                )
            },
            // A new card's pages to pin: your favourites, a playlist with a long name, and one that's there already.
            Scene("card_pages") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, shape, _ ->
                    androidx.compose.foundation.layout.Box(m.clip(shape).background(androidx.compose.ui.graphics.Color(0xFF0E7490)))
                }) {
                    Column { app.siansa.ui.CardPageChoices("", {}, app.siansa.ui.firstChoices(listOf(
                        app.siansa.data.Playlist("p1", "Sunday mornings, slow coffee and records nobody else likes", 48),
                        app.siansa.data.Playlist("p2", "Gym", 1),
                    )), onHome = { it == "playlist/p2" }) {} }
                }
            },
            // Pages pinned to Home as cards: a playlist with a long name and its first songs, and a genre in its own colours.
            Scene("pinned_pages") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS) {
                    val songs = listOf("Harbour Lights (Extended Night Mix, Remastered)" to "Glass Harbour", "Low Tide" to "Halden Vale", "Home" to "Thornhill")
                        .mapIndexed { i, (title, artist) -> app.siansa.data.Song("s$i", title, artist = artist) }
                    val content = app.siansa.mix.CardContent(songs, emptyList(), cover = "sea")
                    val playlist = app.siansa.mix.PinnedCard.ofPage("playlist/p1", "Sunday mornings, slow coffee and records nobody else likes", null)!!.copy(id = "c1")
                    val genre = app.siansa.mix.PinnedCard.ofPage("radio/genre/Jazz", "Jazz", null)!!.copy(id = "c2")
                    Column(verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                        app.siansa.ui.HomeHero("Playlist", app.siansa.ui.cardItself(playlist, content, null) {}, {},
                            under = app.siansa.ui.pinnedItems(playlist, content, {}) {}.map { it.copy(coverArt = "city", play = {}) })
                        app.siansa.ui.HomeHero("Radio", app.siansa.ui.cardItself(genre, content, null) {}, {})
                    }
                }
            },
            // A row of one thing: one big card, in place of one tile, or a carousel of one.
            Scene("row_of_one") {
                val one = listOf(app.siansa.ui.HomeItem("o1", "Deep cuts with a name that runs on", "Unplayed songs from albums you love", open = {}))
                Column(verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    // As HomeLookRow draws a row of one in Tiles, a carousel or a grid ([standsAlone]).
                    HomeLookRow(HomeLook.TILES, "one-tile", "Your Sound", one, play = {})
                    app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.LIST, "one-list", "A list of one", one)
                }
            },
            // Every row has the same cog (#1261); Shortcuts and a card have a colour of their own. Your cards each a row of
            // their own, by their names, one hidden.
            Scene("arrange_home_every_row") {
                app.siansa.ui.ArrangeHomeSheet(
                    order = listOf(app.siansa.data.HomeRow.of(app.siansa.data.HomeSection.QUICK), app.siansa.data.HomeRow.card("c1"),
                        app.siansa.data.HomeRow.of(app.siansa.data.HomeSection.MORE_OF_YOU), app.siansa.data.HomeRow.card("c2")),
                    cardTitles = mapOf("c1" to "Your Sound", "c2" to "Sunday morning songs for a slow start"), hiddenCards = setOf("c2"),
                    hidden = emptySet(), onChange = {}, onHiddenChange = {},
                    holds = app.siansa.ui.beatsRows(true),
                    rowOf = { section -> app.siansa.mix.CardRow().withColour(app.siansa.data.PictureColours.GLOW.takeIf { section == app.siansa.data.HomeSection.QUICK }) },
                    cardColours = mapOf("c1" to app.siansa.data.PictureColours.NONE),
                )
            },
            // Your cards among the rows, shown or hidden: a handle, an eye and a cog each, as every row.
            Scene("arrange_home_pinned") {
                app.siansa.ui.ArrangeHomeSheet(
                    order = listOf(app.siansa.data.HomeRow.card("c1"), app.siansa.data.HomeRow.of(app.siansa.data.HomeSection.QUICK),
                        app.siansa.data.HomeRow.of(app.siansa.data.HomeSection.PORTAL_TIMES), app.siansa.data.HomeRow.card("c2"), app.siansa.data.HomeRow.card("c3")),
                    cardTitles = mapOf("c1" to "Sunday mornings, slow coffee and records nobody else likes", "c2" to "Your Sound", "c3" to "Gym"),
                    hiddenCards = setOf("c3"),
                    hidden = emptySet(), onChange = {}, onHiddenChange = {},
                )
            },
            Scene("take_off_home") { app.siansa.ui.TakeOffHomeDialog("Sunday mornings, slow coffee and records nobody else likes", app.siansa.ui.TakeOff.PAGE, {}) {} },
            Scene("take_off_home_card") { app.siansa.ui.TakeOffHomeDialog("Your Sound", app.siansa.ui.TakeOff.CARD, {}) {} },
            Scene("take_off_home_portal") { app.siansa.ui.TakeOffHomeDialog("Forgotten favourites", app.siansa.ui.TakeOff.PORTAL, {}) {} },
            // The colour of Home's cards, open: three cards as Home draws them now, the swatches, how strong it is, and the
            // rows that have their own.
            Scene("arrange_home_colour") {
                val fakes = mapOf("ac-1" to Color(0xFF1F6F78), "ac-2" to Color(0xFFC2185B), "ac-3" to Color(0xFFE8D44D))
                coversRead(fakes)
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, filter ->
                    val c = fakes[id] ?: Color.DarkGray
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c, Color.White)), colorFilter = filter) })
                }
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
                    app.siansa.ui.ArrangeHomeSheet(
                        order = listOf(app.siansa.data.HomeSection.QUICK, app.siansa.data.HomeSection.TODAY, app.siansa.data.HomeSection.RADIOS, app.siansa.data.HomeSection.RECENT).map(app.siansa.data.HomeRow::of),
                        hidden = emptySet(), onChange = {}, onHiddenChange = {}, onCreateCard = {},
                        homeIntensity = 60, rowOf = { section -> app.siansa.mix.CardRow().withColour(app.siansa.data.PictureColours.GLOW.takeIf { section == app.siansa.data.HomeSection.RADIOS }) },
                        colourSamples = listOf("Portishead", "An Extraordinarily Long Album Name", "Sunday").mapIndexed { i, t -> app.siansa.ui.ColourSample(t, "ac-${i + 1}") },
                        colourOpened = true,
                    )
                }
            },
            // The same part in each colour and at each end of Intensity, with nothing of yours to try it on yet.
            Scene("home_colour_part") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                    for (colour in app.siansa.data.PictureColours.OFFERED) app.siansa.ui.ColourSamples(emptyList(), colour, app.siansa.ui.CardStrength.FULL)
                    for (intensity in listOf(50, 0)) app.siansa.ui.ColourSamples(emptyList(), app.siansa.data.PictureColours.COVERS, app.siansa.ui.CardStrength.of(intensity))
                    app.siansa.ui.HomeColourPart(app.siansa.data.PictureColours.NONE, 0, {}, {}, apart = 1, opened = true)
                }
            },
            // A tablet on its side: now playing with the cover beside the buttons, and Home's grids with more across.
            Scene("tablet_player") { TabletPlayerScene() },
            Scene("tablet_grids") { TabletGridsScene() },
            // A row as a grid (#1263): 3 columns with names (round artists among them, a long name), then 2.
            Scene("home_cover_grid") {
                val items = (1..15).map { i ->
                    app.siansa.ui.HomeItem("k$i", if (i == 2) "An Extraordinarily Long Album Name" else "Album $i", round = i % 3 == 0, open = {})
                }
                Column {
                    app.siansa.ui.HomeCoverGrid("Recently added", items, app.siansa.data.CoverGridSize(3, 2))
                    app.siansa.ui.HomeCoverGrid("Favourite artists", items, app.siansa.data.CoverGridSize(2, 1))
                }
            },
            Scene("cover_grid_size") {
                Column(Modifier.padding(Space.Page)) { app.siansa.ui.CoverGridSteppers(app.siansa.data.CoverGridSize(3, 2)) {} }
            },
            // Shortcut tiles at Home's Intensity (#1261), a long name among them: all of it, half and none.
            Scene("shortcut_tiles_coloured") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    for (intensity in listOf(100, 50, 0)) {
                        CompositionLocalProvider(app.siansa.ui.LocalCardStrength provides app.siansa.ui.CardStrength.of(intensity)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                                app.siansa.ui.QuickTile("Liked songs", null, Color(0xFF4B2BD6) to Color(0xFF8FD3C8), {}, Modifier.weight(1f))
                                app.siansa.ui.QuickTile("Extraordinarily Long Playlist Name", null, null, {}, Modifier.weight(1f))
                            }
                        }
                    }
                }
            },
            // With Siansa Beats' moods: the picks' heading and the + name them too.
            Scene("mood_shaper_moods") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.MoodShaper(
                        app.siansa.mix.VibeTuning(sounds = listOf(app.siansa.mix.SoundDial("Female vocals", 3, trait = true))), app.siansa.ui.MoodLook(0f, 0f), app.siansa.ui.MoodHold(),
                        onChange = {}, traits = true, picker = {},
                    )
                }
            },
            // The list to pick from: sounds (one picked, one found by typing has no count), and genres with a vibe's own
            // first, their song counts, a long name, and the note once six are picked.
            Scene("mood_picker") {
                val look = app.siansa.ui.MoodLook(-0.5f, 0.5f)
                val genres = listOf("Rock" to 1204, "Electronic" to 986, "Neo-Classical Downtempo With Field Recordings" to 31, "Jazz" to 12).map { app.siansa.data.Genre(it.first, it.second) }
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.MoodPicker(
                        app.siansa.mix.VibeTuning(sounds = listOf(app.siansa.mix.SoundDial("piano", 3))), look,
                        sounds = listOf("acoustic", "piano", "vocals", "dreamy"), genres = genres, heard = true, inMix = emptyList(),
                        onChange = {}, onDone = {}, modifier = Modifier.height(380.dp),
                    )
                    app.siansa.ui.MoodPicker(
                        app.siansa.mix.VibeTuning(sounds = listOf("a", "b", "c", "d", "e", "Drone").map { app.siansa.mix.SoundDial(it, 3, genre = true) }), look,
                        sounds = emptyList(), genres = genres, heard = false, inMix = listOf(app.siansa.mix.MixSound("Drone", 9), app.siansa.mix.MixSound("Ambient", 4)),
                        onChange = {}, onDone = {}, modifier = Modifier.height(460.dp), startTab = 1,
                    )
                }
            },
            // Siansa Beats' traits (0.51): the third list, Moods, under its headings (Voice, Mood, Style), with one picked.
            Scene("mood_picker_traits") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.MoodPicker(
                        app.siansa.mix.VibeTuning(sounds = listOf(app.siansa.mix.SoundDial("Female vocals", 3, trait = true))), app.siansa.ui.MoodLook(-0.5f, 0.5f),
                        sounds = emptyList(), genres = emptyList(), heard = true, inMix = emptyList(),
                        onChange = {}, onDone = {}, modifier = Modifier.height(720.dp), startTab = 2, traits = true,
                    )
                }
            },
            // All genres: the box to find a genre, empty and with long words typed, and A to Z beside a list.
            Scene("genres_find") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    app.siansa.ui.FindField("", "Find a genre…", "genreFind") {}
                    app.siansa.ui.FindField("neo-classical downtempo with field recordings", "Find a genre…", "genreFind") {}
                    Box(Modifier.fillMaxWidth().height(360.dp)) {
                        app.siansa.ui.AlphabetBar(setOf('#', 'A', 'B', 'H', 'J', 'R', 'U'), 'J', {}, Modifier.align(Alignment.TopEnd))
                    }
                }
            },
            // Settings › Style (issue #681).
            Scene("style_top_bar") { TopBarChoice(TopBarStyle.BLACK) {} },
            // Themes › Pages and cards (issue #761): grey, warm, blue grey and the theme's own, with long labels.
            Scene("themes_pages_and_cards") {
                val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                Box(Modifier.padding(Space.Page)) {
                    app.siansa.ui.SurfaceSwatches(app.siansa.ui.SurfaceColour.GREY, themeOwn = app.siansa.ui.themeScheme(app.siansa.ui.ThemeColours.SIANSA, dark, surfaces = app.siansa.ui.SurfaceColour.THEME), dark = dark, onPick = {})
                }
            },
            // Grey cards on a grey page (issue #761): what Home's tiles and a menu sheet sit on now.
            Scene("grey_cards") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    listOf(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.surfaceContainerHighest).forEach { c ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c).padding(Space.Page)) {
                            Text("Unbelievably long playlistname", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            },
            // Arrange Home's spacing ("Compact", issue #694).
            Scene("arrange_spacing") { SpacingRow(gap = 1) {} },
            // A card painted after its own padding, as Today's mix is (the wash sat a padding inside
            // the solid, a grey frame): the colour must reach the rounded edge.
            Scene("card_fill_edge") {
                val paint = app.siansa.ui.cardPaint(Color(0xFFD6338A) to Color(0xFF4A1470))
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Medium)
                        .clip(RoundedCornerShape(16.dp)).cardFill(paint, RoundedCornerShape(16.dp)),
                ) { Text("To the edge", Modifier.padding(Space.Page), color = paint.text) }
            },
            // A list to rearrange (Nav Bar, Mini Player; issue #701).
            Scene("arrange_list") {
                ArrangeList(
                    order = NavTab.entries.toList(),
                    shown = NavTab.default.toSet(),
                    label = { it.label },
                    icon = { it.icon() },
                    key = { it.route },
                    canHide = { it !in NavTab.required },
                    canShowMore = true,
                    onChange = { _, _ -> },
                )
            },
            // Home › Source filter: a server's card with its sync line (issue #693).
            Scene("source_card") {
                Column(Modifier.padding(Space.Page)) { SourceCardForTest(syncLine = "Synced · 312 books · 4 podcasts") }
            },
            Scene("source_sync_running") {
                Column(Modifier.padding(Space.Page)) {
                    SyncStrip("compilations (2 of 4) · 2,099 albums", running = true, fraction = 0.4f, done = false, failed = false)
                }
            },
            // The Library sync card, finished (one tick, issue #693).
            Scene("sync_card_done") {
                Column(Modifier.padding(Space.Page)) {
                    ProgressCard(SyncProgress(phase = SyncPhase.DONE, artists = 1195, albums = 2455, songs = 43194, changedAlbums = 12))
                }
            },
            // A speaker's settings behind the cog in Play on (beta testers #23; "Speaker plays the queue" left in #721).
            Scene("cast_speaker_settings") {
                Column(Modifier.padding(Space.Section)) {
                    DlnaSettingsContent(
                        DlnaDevice("uuid:jbl", "JBL BAR 800MK2", null, "http://speaker/transport", null, formats = setOf("audio/mpeg", "audio/flac", "audio/wav")),
                    )
                }
            },
            // Play on's rows (issue #114): a Cast device's own name with what it is under it, never what the TV shows.
            Scene("cast_play_on_rows") {
                Column {
                    app.siansa.ui.TargetRow(Icons.Rounded.Tv, "Living Room SHIELD with an uncharacteristically long name", app.siansa.ui.CastKind.Tv.detail, selected = true, onSettings = {}) {}
                    app.siansa.ui.TargetRow(Icons.Rounded.Speaker, "Kitchen and living room speakers", app.siansa.ui.CastKind.Group.detail, selected = false, onSettings = {}) {}
                    app.siansa.ui.TargetRow(Icons.Rounded.Speaker, "JBL BAR 800MK2", "DLNA · JBL", selected = false, onSettings = {}) {}
                }
            },
            // The Chromecast settings behind the cog in Play on (issue #114): sound quality, lossless by default.
            Scene("cast_chromecast_settings") {
                Column(Modifier.padding(Space.Section)) {
                    ChromecastSettingsContent()
                }
            },
            // The top of Home (issue #872): the notices with the round menu button in line at their end, while casting;
            // then with no notices and the source filter on (a ring round the button, its lines in the accent colour).
            Scene("home_header_menu") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.HomeTopBar(
                        listOf(app.siansa.mix.Notices.yourMonth(java.time.LocalDate.of(2026, 11, 2))!!, app.siansa.mix.Notices.newAlbums(6, "a")!!, app.siansa.mix.Notices.carryOn("b", "Dune")),
                        onOpen = {},
                    ) {
                        app.siansa.ui.HomeMenuButton(app.siansa.ui.rememberHomeMenuState(), casting = true, filterActive = false, onPick = {})
                    }
                    app.siansa.ui.HomeTopBar(emptyList(), onOpen = {}) {
                        app.siansa.ui.HomeMenuButton(app.siansa.ui.rememberHomeMenuState(), casting = false, filterActive = true, onPick = {})
                    }
                    // The login's picture in the button: letters on a colour, with the filter's ring and the casting dot
                    // round it, and while a sync runs.
                    app.siansa.ui.HomeTopBar(emptyList(), onOpen = {}) {
                        app.siansa.ui.HomeMenuButton(
                            app.siansa.ui.rememberHomeMenuState(), casting = true, filterActive = true, onPick = {},
                            picture = { app.siansa.ui.ProfilePicture("", "KM", "", app.siansa.ui.MENU_CIRCLE) },
                        )
                    }
                    app.siansa.ui.HomeTopBar(emptyList(), onOpen = {}) {
                        app.siansa.ui.HomeMenuButton(
                            app.siansa.ui.rememberHomeMenuState(), casting = false, filterActive = false, onPick = {}, sync = app.siansa.ui.MenuSyncRing.SYNCING,
                            picture = { app.siansa.ui.ProfilePicture("", "K", "", app.siansa.ui.MENU_CIRCLE) },
                        )
                    }
                }
            },
            // The song playing in a list: the playing bars in place of its number, standing still as with animations off
            // (playing, then paused as dots), and over a dimmed cover, all in the accent; no band behind the row.
            // The queue in now playing (its own colours): the bars over a song's cover are the accent, like its title,
            // not a grey from a colour now playing doesn't set.
            Scene("playing_bars_queue") {
                OnPlayer {
                    val accent = MaterialTheme.colorScheme.primary
                    Row(Modifier.fillMaxWidth().padding(Space.Page), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(app.siansa.ui.Corner.Piece)).background(Color(0xFF7A3B1E))) {
                            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = app.siansa.ui.COVER_DIM)), contentAlignment = Alignment.Center) {
                                app.siansa.ui.PlayingBars(true, app.siansa.ui.barsColour(overCover = true, accent), moving = false)
                            }
                        }
                        androidx.compose.foundation.layout.Spacer(Modifier.width(Space.Medium))
                        Text("Nurture", Modifier.weight(1f), style = app.siansa.ui.TextStyles.Body, color = accent)
                    }
                }
            },
            // "Your colour" (issue #1796): with the accent matching the theme, the picker's buttons, code box and
            // slider are in the colour being picked, the pink here, not the theme's own.
            Scene("your_colour_picker") {
                val choice = app.siansa.ui.LocalChoice.current
                SiansaTheme(choice.copy(selection = app.siansa.ui.SelectionColour.THEME)) {
                    androidx.compose.material3.Surface {
                        app.siansa.ui.YourColourPicker(0xFFEB3E86.toInt(), onCancel = {}, onUse = {}, modifier = Modifier.padding(Space.Page))
                    }
                }
            },
            Scene("playing_bars") {
                val accent = MaterialTheme.colorScheme.primary
                @Composable
                fun Line(leading: @Composable () -> Unit, title: String, on: Boolean) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = Space.Small, bottom = Space.Small),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        leading()
                        Text(
                            title, Modifier.weight(1f), style = app.siansa.ui.TextStyles.Body,
                            color = if (on) accent else MaterialTheme.colorScheme.onSurface, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text("3:38", Modifier.padding(start = Space.Small), style = app.siansa.ui.TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val number: @Composable (String) -> Unit = { n ->
                    Text(n, Modifier.width(32.dp), style = app.siansa.ui.TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column {
                    Line({ number("2") }, "Saltwater Letters", on = false)
                    Line({ Box(Modifier.width(32.dp)) { app.siansa.ui.PlayingBars(true, accent, moving = false) } }, "Harbour Lights, Extended Night Mix Unbelievably Long", on = true)
                    Line({ Box(Modifier.width(32.dp)) { app.siansa.ui.PlayingBars(false, accent, moving = false) } }, "Harbour Lights (paused)", on = true)
                    // A rank and a cover (Your listening's top songs): the rank stays, the bars go over the cover.
                    Line({
                        number("2")
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(app.siansa.ui.Corner.Piece)).background(Color(0xFF6A3FB5))) {
                            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = app.siansa.ui.COVER_DIM)), contentAlignment = Alignment.Center) {
                                app.siansa.ui.PlayingBars(true, app.siansa.ui.barsOnCover(accent), moving = false)
                            }
                        }
                        androidx.compose.foundation.layout.Spacer(Modifier.width(Space.Medium))
                    }, "A number and a cover", on = true)
                    Line({
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(app.siansa.ui.Corner.Piece)).background(Color(0xFF1E5C8A))) {
                            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = app.siansa.ui.COVER_DIM)), contentAlignment = Alignment.Center) {
                                app.siansa.ui.PlayingBars(true, app.siansa.ui.barsOnCover(accent), moving = false)
                            }
                        }
                        androidx.compose.foundation.layout.Spacer(Modifier.width(Space.Medium))
                    }, "Over its cover", on = true)
                }
            },
            // Home's menu button after a failed sync started by holding it: a whole ring in the problem colour, in place
            // of the source filter's ring. (The spinning ring while it syncs never settles, so it isn't drawn here.)
            Scene("home_menu_sync_failed") {
                app.siansa.ui.HomeTopBar(emptyList(), onOpen = {}) {
                    app.siansa.ui.HomeMenuButton(
                        app.siansa.ui.rememberHomeMenuState(), casting = false, filterActive = true, onPick = {},
                        sync = app.siansa.ui.MenuSyncRing.FAILED,
                    )
                }
            },
            // Home's menu: the top row's chips give way to one pill of glass with the four places as
            // circles, Sources lit under the finger of a glide; and while casting with the source filter on, Play on…
            // and Sources ringed in the accent colour. Fully open, and half way with the chips still fading under it.
            Scene("home_menu") {
                val quiet = app.siansa.ui.HomeMenuInfo(app.siansa.ui.PlayOnLine("Play on…", "TV or speaker", false), "All libraries", false)
                val busy = app.siansa.ui.HomeMenuInfo(app.siansa.ui.PlayOnLine("Playing on Living Room SHIELD", "Chromecast", true), "Downloaded only · 2 users", true)
                val chips = listOf(app.siansa.mix.Notices.newAlbums(24, "a")!!)
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                    for ((open, info, lit) in listOf(Triple(1f, quiet, app.siansa.data.HomeMenuItem.SOURCES), Triple(1f, busy, null), Triple(0.45f, quiet, null))) {
                        val state = app.siansa.ui.rememberHomeMenuState().also { it.open = true; it.highlighted = lit }
                        app.siansa.ui.HomeTopBar(
                            chips, onOpen = {}, menuOpen = open,
                            menuBar = { app.siansa.ui.HomeMenuBar(state, info, app.siansa.data.HomeMenuItem.default, open = open, onPick = {}) },
                        ) { app.siansa.ui.HomeMenuButton(state, casting = info.playOn.active, filterActive = info.filterActive, onPick = {}) }
                    }
                }
            },
            // Menu rows (issue #778): no badge on shuffle, a word badge where one says something.
            Scene("menu_rows") {
                Column {
                    MenuRow(Icons.Rounded.Shuffle, "Shuffle: off") {}
                    MenuRow(Icons.Rounded.Bedtime, "Sleep at the end of the chapter, uncharacteristically", badge = "on") {}
                }
            },
            // A music server being added (issue #828): its type, then Save or Cancel; nothing is added before Save, which
            // says what's missing right above it. The
            // types a row each in their own colours, OpenSubsonic on one line (issue #1678).
            Scene("new_server") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    ServerKindChips(SourceKind.JELLYFIN) {}
                    NewServerButtons(onSave = {}, onCancel = {}) { app.siansa.ui.SaveProblem("New server: Enter the server address first") }
                }
            },
            // Each kind of server in its own colour (issue #1678) and with its logo: Settings › Your server's rows, each with
            // its ⋮ (Remove, and Switch to it for the others), and setup's first page.
            Scene("server_colours") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    for ((kind, name) in listOf(SourceKind.OPENSUBSONIC to "max", SourceKind.JELLYFIN to "living room", SourceKind.EMBY to "kids")) {
                        app.siansa.ui.FoldCard(
                            icon = androidx.compose.material.icons.Icons.Rounded.Dns, title = name,
                            subtitle = kind.label + if (kind == SourceKind.OPENSUBSONIC) " · In use" else "",
                            expanded = false, onToggle = {}, tag = "fold-$name", accent = kind == SourceKind.OPENSUBSONIC,
                            subtitleColour = app.siansa.ui.serverColour(kind), logo = kind,
                            menu = { app.siansa.ui.ServerMenu(name, kind == SourceKind.OPENSUBSONIC, {}, {}, "serverMenu-$name") },
                        ) {}
                    }
                    SourceKind.entries.forEach { app.siansa.ui.SourceRow(it) {} }
                }
            },
            // Settings › Mixes for a player alone (no sound service): what it makes, and the way to the rest.
            Scene("mixes_without_sound") {
                Column(Modifier.width(360.dp).padding(Space.Page)) {
                    app.siansa.ui.SettingsGroup("Home's mixes", tag = "homesMixes") {
                        app.siansa.ui.MixesWithoutSound(beats = true) {}
                        app.siansa.ui.PhoneTodaysMix(autoUpdate = true, moment = "3 on", onMoment = {}, onVibes = {})
                        app.siansa.ui.StarterCardsLink {}
                    }
                }
            },
            // Setup's first page: the servers, then the backup on Siansa Beats, its S in amber.
            Scene("setup_first_page") { app.siansa.ui.SetupRows({}, onRestore = {}) },
            // Its second: a player or smart, each with its line under its name.
            Scene("setup_mixes") { app.siansa.ui.SetupMixesRows(SourceKind.OPENSUBSONIC, beats = true) {} },
            // Settings › Mixes › Home's mixes: the panel of who makes them, Siansa Beats' over this phone's.
            Scene("mixes_panels") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    for (beats in listOf(true, false)) app.siansa.ui.SettingsGroup(if (beats) "Home's mixes, by Siansa Beats" else "Home's mixes, by this phone") {
                        app.siansa.ui.HomesMixesPanel(beats, autoUpdate = true, smoothRun = true, moment = "3 on", onMixSettings = {}, onMoment = {}, onVibes = {}, onSmoothRun = {})
                    }
                }
            },
            // The same while Siansa Beats makes Today's mix too (issue #2025).
            Scene("homes_mixes_today_by_beats") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.SettingsGroup("Home's mixes") {
                        app.siansa.ui.HomesMixesPanel(true, autoUpdate = true, smoothRun = true, moment = "3 on", todayByBeats = true, onMixSettings = {}, onMoment = {}, onVibes = {}, onSmoothRun = {})
                    }
                }
            },
            // This phone, chosen with Siansa Beats connected: what the phone makes without it.
            Scene("homes_mixes_phone_alone") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.SettingsGroup("Home's mixes") {
                        app.siansa.ui.HomesMixesPanel(false, autoUpdate = true, smoothRun = true, moment = "3 on", alone = true, onMixSettings = {}, onMoment = {}, onVibes = {}, onSmoothRun = {})
                    }
                }
            },
            // Today's mix's own page while Siansa Beats makes it: no vibes to set.
            Scene("todays_mix_by_beats") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.BeatsTodayParts(autoUpdate = false, onAutoUpdate = {}, onMixSettings = {}, onMoment = {})
                }
            },
            // Use the moment's own page while Siansa Beats makes Home's mixes: each switch with what Siansa Beats does with it.
            Scene("moment_page") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.MomentParts(app.siansa.situation.SituationOptions(weather = true, light = true), beats = true, note = null) {}
                }
            },
            // Weather and movement on, but Android doesn't allow what they need: each says so, with a button.
            Scene("moment_page_permissions") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.MomentParts(
                        app.siansa.situation.SituationOptions(weather = true, movement = true), beats = false, note = null,
                        missing = app.siansa.ui.MomentPermission.entries,
                    ) {}
                }
            },
            // Its last group, past a phone's screen in the picture above: who takes the moment, with Siansa Beats making the mixes and with the phone.
            Scene("moment_page_who") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    for (beats in listOf(true, false)) app.siansa.ui.MomentWho(beats)
                    app.siansa.ui.MomentWho(beats = true, today = true)
                }
            },
            // A smart setup's own pages: Siansa Beats, here not answering, then the moment with one switch on.
            Scene("setup_beats") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.SetupBeatsParts(asking = false, problem = "Siansa Beats didn't answer: no route to 192.168.1.10", ready = true, onNext = {}, onAudioMuse = {}, onSkip = {}) {
                        app.siansa.ui.Field("Server address", "192.168.1.10:8090") {}
                    }
                }
            },
            Scene("setup_moment") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.SetupMomentParts(app.siansa.situation.SituationOptions(weather = true), note = null, onChange = {}, onAi = {}) {}
                }
            },
            Scene("setup_crashes") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) { app.siansa.ui.SetupCrashesParts {} }
            },
            // Everything back from Siansa Beats at setup, first where it is: here it asked for a key.
            Scene("setup_restore_connect") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.RestoreConnectParts(
                        asking = false, problem = app.siansa.ui.restoreProblem(app.siansa.ui.BeatsBackups.Failed("", wantsKey = true)), ready = true, onShow = {},
                    ) {
                        app.siansa.ui.Field("Server address", "192.168.1.10:8090") {}
                        app.siansa.ui.SecretField("API key or password", "") {}
                        app.siansa.ui.AddPhoneRow(ready = true, app.siansa.pairing.BeatsJoin.State.Idle) {}
                    }
                }
            },
            // Then which backup, another phone's with a long name among them, and the box to ask for someone else's.
            Scene("setup_restore_pick") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.RestorePickParts(
                        app.siansa.ui.BeatsBackups.Ready(
                            listOf(
                                app.siansa.net.BeatsApi.KeptBackup("1797270000-aaaaaaaa", "phone-1", "phone", "SM-S937B", "1.11.0", 1_797_270_000, 1_258_291),
                                app.siansa.net.BeatsApi.KeptBackup("1797180000-bbbbbbbb", "phone-2", "phone", "A phone with a very long name that someone gave it", "1.10.0", 1_797_180_000, 412_000),
                            ),
                        ),
                        user = "", thisDevice = "phone-9", onUser = {}, onAgain = {}, onPick = {},
                    )
                }
            },
            // Adding the phone to Siansa Beats (issues #1701, #1703): before, the number shown before Open, waiting, added, and
            // without an address.
            Scene("beats_add_phone") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    app.siansa.ui.AddPhoneRow(true, app.siansa.pairing.BeatsJoin.State.Idle) {}
                    app.siansa.ui.AddPhoneRow(true, app.siansa.pairing.BeatsJoin.State.Ready("482 913", "http://beats/add-tv")) {}
                    app.siansa.ui.AddPhoneRow(true, app.siansa.pairing.BeatsJoin.State.Waiting("482 913", "http://beats/add-tv")) {}
                    app.siansa.ui.AddPhoneRow(true, app.siansa.pairing.BeatsJoin.State.Added("Siansa (Pixel 9 Pro XL with the longest name)", "k")) {}
                    app.siansa.ui.AddPhoneRow(false, app.siansa.pairing.BeatsJoin.State.Idle) {}
                }
            },
            // Set up your TV on the phone (issue #1710): servers with their libraries, one off, the services, and once sent,
            // Siansa Beats added by the phone.
            Scene("tv_setup_from_phone") {
                Column {
                    app.siansa.ui.TvSetupIntro("192.168.100.142")
                    app.siansa.ui.PanelLabel("SERVERS")
                    app.siansa.ui.TvSetupServerRow("max", "OpenSubsonic · Home · In use on this phone", picked = true,
                        libraries = listOf("Music" to true, "Two-hour mixes and continuous DJ sets" to false, "Kids" to true), onToggle = {}, onLibrary = {})
                    app.siansa.ui.TvSetupServerRow("kids", "OpenSubsonic · Home", picked = false, libraries = listOf("Music" to true, "Kids" to true), onToggle = {}, onLibrary = {})
                    app.siansa.ui.PanelLabel("SERVICES")
                    app.siansa.ui.TvSetupServiceRow(app.siansa.pairing.Pairing.Part.LISTENBRAINZ, picked = true) {}
                    app.siansa.ui.TvSetupServiceRow(app.siansa.pairing.Pairing.Part.BEATS, picked = false) {}
                    app.siansa.ui.SetUpDone(app.siansa.pairing.Pairing.Reply("http://beats/add-tv", "482 913"), app.siansa.pairing.PhonePairing.BeatsAdd.ADDED, onOpenBeats = {}, onDone = {})
                }
            },
            // Set up your TV, sent, where Siansa Beats' page opened instead (no key of the phone's own, or before 0.98).
            Scene("tv_setup_beats_page") {
                app.siansa.ui.SetUpDone(app.siansa.pairing.Pairing.Reply("http://beats/add-tv", "482 913"), app.siansa.pairing.PhonePairing.BeatsAdd.PAGE, onOpenBeats = {}, onDone = {})
            },
            // Siansa Beats' S in amber wherever a setting names it (issue #1697): a group's heading, a switch, a link.
            Scene("beats_name_in_settings") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    app.siansa.ui.HubGroupLabel("Siansa Beats")
                    app.siansa.ui.SwitchRow("Use Siansa Beats", "Beats and phrases for DJ blends, loudness and keys, genres by sound and where your listening is kept.", true) {}
                    app.siansa.ui.SwitchRow("Siansa Beats", "Keeps your listening history in Siansa Beats, as max.", true) {}
                    app.siansa.ui.PageLink("Siansa Beats on this TV", "A code for your phone, and what Siansa Beats does here", "beatsLink") {}
                    app.siansa.ui.SwitchRow("Your server", "Keeps play counts there.", false) {}
                }
            },
            // The OpenSubsonic API key on the server form (issue #493), with Test saying plainly the server doesn't take keys.
            Scene("server_api_key") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    ApiKeyField(AppSettings(navidromeApiKey = "a-very-long-api-key-from-the-server-0123456789")) {}
                    TestRow("✗ " + SubsonicApi.NO_API_KEYS) {}
                }
            },
            // Jellyfin's Quick Connect on the server form: waiting (its code is in a panel, below), signed in with a long name,
            // and switched off.
            Scene("server_quick_connect") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.QuickConnectView(null, null, "Asking Jellyfin for a code…", waiting = true, onStart = {}, onCancel = {}, onSignOut = {})
                    app.siansa.ui.QuickConnectView("Maximilian-Alexander Featherstonehaugh", null, null, waiting = false, onStart = {}, onCancel = {}, onSignOut = {})
                    app.siansa.ui.QuickConnectView(null, null, "✗ " + app.siansa.net.EmbyApi.QUICK_CONNECT_OFF, waiting = false, onStart = {}, onCancel = {}, onSignOut = {})
                }
            },
            // The Quick Connect panel's inside: the code big and in the middle, and where to enter it (the panel itself is a
            // dialog, drawn in a window of its own).
            Scene("server_quick_connect_code") {
                Surface(Modifier.padding(Space.Page), shape = RoundedCornerShape(app.siansa.ui.Corner.Sheet), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.padding(Space.Section), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                        Text("Quick Connect", style = app.siansa.ui.TextStyles.Headline)
                        app.siansa.ui.QuickConnectCode("911785")
                    }
                }
            },
            // Today's mix settings (issue #776): the switch and tuning chips, and a folded settings section with its
            // summary, then one opened (the arrow turned).
            Scene("todays_mix_settings") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    SwitchRow("Auto update", true) {}
                    TuningRow("Songs", 40, DailyMix.LENGTHS, { "$it" }, "dailyLength") {}
                    TuningRow("Leave out most played", null, DailyMix.LEAVE_OUT, { if (it == 0) "None" else "Top $it" }, "dailyLeaveOut") {}
                }
            },
            // Home with no vibe to make Today's mix from: all of them off, only the hour's (a long name), and none set.
            Scene("home_no_vibe") {
                fun vibe(name: String) = app.siansa.data.Selector(name, name, 11, 17, guidance = "", baseQuery = "", enabled = false)
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.NoVibeCard(app.siansa.data.NoVibe(vibe("Daytime"), allOff = true), {}, {})
                    app.siansa.ui.NoVibeCard(app.siansa.data.NoVibe(vibe("Long Sunday afternoons in the garden"), allOff = false), {}, {})
                    app.siansa.ui.NoVibeCard(app.siansa.data.NoVibe(null, allOff = false), {}, {})
                }
            },
            // The notices row at the top of Home (issue #784), with a long book title cut off.
            // What's new after an update: the sheet's rows with long headlines and more changes left,
            // and a small update with nothing left over.
            Scene("home_whats_new") {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.WhatsNewPanel(
                        app.siansa.ui.UpdateSummary(
                            "1.6.0",
                            listOf(
                                "Siansa Beats",
                                "DJ mixes on measured beats, for any album, playlist or list, uncharacteristically long",
                                "Star ratings for songs",
                                "Download all covers missed many artist photos",
                                "Siansa could close on an artist's page",
                            ),
                            more = 12,
                        ),
                        onOpenAll = {}, onDone = {},
                    )
                    app.siansa.ui.WhatsNewPanel(app.siansa.ui.UpdateSummary("1.5.7", listOf("Artists kept the star though the server had their photo"), more = 0), onOpenAll = {}, onDone = {})
                }
            },
            Scene("home_notices") {
                app.siansa.ui.HomeTopBar(
                    listOf(
                        app.siansa.mix.Notice(app.siansa.mix.NoticeKind.NEEDS_YOU, "n", "Library sync failed", "x"),
                        app.siansa.mix.Notices.carryOn("b", "The Extraordinarily Long Chronicles of Wandering Mapmakers"),
                        app.siansa.mix.Notices.newAlbums(3, "a")!!,
                    ),
                    onOpen = {},
                ) {
                    app.siansa.ui.HomeMenuButton(app.siansa.ui.rememberHomeMenuState(), casting = false, filterActive = false, onPick = {})
                }
            },
            // Only downloaded music on: its pill stands in the notices' place, in line with the menu button, lit by the
            // filter; the row above it is the same without it, so what is below doesn't move.
            Scene("home_only_downloaded") {
                Column {
                    for (on in listOf(false, true)) {
                        app.siansa.ui.HomeTopBar(
                            listOf(app.siansa.mix.Notices.liked(), app.siansa.mix.Notices.newAlbums(23, "a")!!), onOpen = {},
                            onDownloadedOnly = if (on) ({}) else null,
                        ) {
                            app.siansa.ui.HomeMenuButton(app.siansa.ui.rememberHomeMenuState(), casting = false, filterActive = on, onPick = {})
                        }
                        app.siansa.ui.SectionTitle("On this day")
                    }
                }
            },
            // Home's notices and its menu button on the wash at the page's top (the Design lab's Page tops), from a red cover
            // and from the amber accent.
            Scene("home_top_wash") {
                val surface = MaterialTheme.colorScheme.surface
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    listOf(Color(0xFF8C121E), Color(0xFFFFB547)).forEach { colour ->
                        Box(Modifier.fillMaxWidth().height(220.dp).background(surface)) {
                            app.siansa.ui.PageTopWashDrawn(colour, surface)
                            Column(Modifier.padding(top = Space.Section)) {
                                app.siansa.ui.HomeTopBar(
                                    listOf(
                                        app.siansa.mix.Notice(app.siansa.mix.NoticeKind.NEEDS_YOU, "n", "Library sync failed", "x"),
                                        app.siansa.mix.Notices.newAlbums(3, "a")!!,
                                    ),
                                    onOpen = {},
                                ) {
                                    app.siansa.ui.HomeMenuButton(app.siansa.ui.rememberHomeMenuState(), casting = false, filterActive = false, onPick = {})
                                }
                                app.siansa.ui.SectionTitle("Made for you")
                            }
                        }
                    }
                }
            },
            // Now playing's play button (issue #919): record grooves while a DJ mix plays, and a slide's choice, far enough
            // to start (up, with its name) and not yet (left), on the player's colours.
            Scene("play_button_grooves_and_slides") {
                OnPlayer {
                    // Each in a band of its own, with room on the side its choice and name go.
                    Column(Modifier.fillMaxWidth().padding(vertical = Space.Section)) {
                        Box(Modifier.fillMaxWidth().padding(vertical = Space.Section), contentAlignment = Alignment.Center) {
                            app.siansa.ui.PlayButton(playing = false, slides = app.siansa.ui.PlaySlides(), djMix = true, onToggle = {}, onStop = {}, onSlide = {})
                        }
                        Box(Modifier.fillMaxWidth().padding(top = Space.Large * 3, bottom = Space.Section), contentAlignment = Alignment.Center) {
                            app.siansa.ui.PlayButton(
                                playing = true, slides = app.siansa.ui.PlaySlides(), djMix = false, onToggle = {}, onStop = {}, onSlide = {},
                                preview = app.siansa.ui.SlideState(app.siansa.ui.SlideWay.UP, armed = true),
                            )
                        }
                        Box(Modifier.fillMaxWidth().padding(vertical = Space.Section, horizontal = Space.Large), contentAlignment = Alignment.CenterEnd) {
                            app.siansa.ui.PlayButton(
                                playing = true, slides = app.siansa.ui.PlaySlides(), djMix = false, onToggle = {}, onStop = {}, onSlide = {},
                                preview = app.siansa.ui.SlideState(app.siansa.ui.SlideWay.LEFT, armed = false),
                            )
                        }
                    }
                }
            },
            // A slide's choice in the middle of the cover (issue #933): far enough to start, not yet, and one that can't run.
            Scene("slide_label_in_cover") {
                OnPlayer {
                    Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                        listOf(
                            app.siansa.ui.SlideLabel(app.siansa.ui.PlaySlide.DJ_MIX, app.siansa.ui.SlideWay.UP, armed = true),
                            app.siansa.ui.SlideLabel(app.siansa.ui.PlaySlide.SONIC_MATCH, app.siansa.ui.SlideWay.RIGHT, armed = false),
                            app.siansa.ui.SlideLabel(app.siansa.ui.PlaySlide.SONG_PATH, app.siansa.ui.SlideWay.LEFT, armed = false, why = "Needs Siansa Beats"),
                        ).forEach { label ->
                            Box(
                                Modifier.size(220.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFB0476A), Color(0xFF3A1D6E)))),
                            ) { app.siansa.ui.SlideCoverLabel(label, Modifier.fillMaxSize()) }
                        }
                    }
                }
            },
            // The DJ mix bar (issues #1033, #1035), the seek bar's width: opening out of the seek bar's line; open with no
            // mix playing (Start in the middle, then on Start); while a mix plays (Euphoric now), on Steady build and on
            // Stop; and an album's DJ mix, only Stop.
            Scene("dj_bar") {
                OnPlayer {
                    Column(Modifier.padding(horizontal = Space.Section, vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        val all = app.siansa.ui.DjBarSpot.default
                        val now = app.siansa.ui.DjBarSpot.EUPHORIC
                        app.siansa.ui.DjBar(all, chosen = null, now = null, starting = true, open = 0.4f)
                        app.siansa.ui.DjBar(all, chosen = null, now = null, starting = true, open = 1f)
                        app.siansa.ui.DjBar(all, chosen = 2, now = null, starting = true, open = 1f)
                        app.siansa.ui.DjBar(all, chosen = 1, now = now, starting = false, open = 1f)
                        app.siansa.ui.DjBar(all, chosen = 2, now = now, starting = false, open = 1f)
                        app.siansa.ui.DjBar(listOf(app.siansa.ui.DjBarSpot.MIX), chosen = 0, now = null, starting = false, open = 1f)
                    }
                }
            },
            // The cover while on the DJ mix bar (issue #1035): on Start with no mix playing, and on Stop while one plays.
            Scene("dj_bar_cover") {
                OnPlayer {
                    Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                        val all = app.siansa.ui.DjBarSpot.default
                        listOf(true, false).forEach { starting ->
                            val label = app.siansa.ui.SlideLabel(
                                app.siansa.ui.PlaySlide.DJ_MIX, app.siansa.ui.SlideWay.UP, armed = true,
                                bar = app.siansa.ui.DjBarView(all, chosen = 2, starting = starting, rise = 1f),
                            )
                            Box(
                                Modifier.size(300.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF2FA39A), Color(0xFF3A1D6E)))),
                            ) { app.siansa.ui.SlideCoverLabel(label, Modifier.fillMaxSize()) }
                        }
                    }
                }
            },
            // Settings › Style › Home: how many shortcuts Home shows (issue #934).
            Scene("home_style_shortcuts") {
                Column(Modifier.padding(vertical = Space.Page)) { app.siansa.ui.ShortcutCountRow(6) {} }
            },
            // Every row's cog is the same sheet: six rows' side by side.
            Scene("row_settings_every_row") { CogsBesideEachOther() },
            // Shortcuts' cog: its layout, and its rows on a slider, each number under its stop.
            Scene("row_settings_shortcuts") {
                CogScene(app.siansa.data.HomeSection.QUICK, app.siansa.mix.CardRow(HomeLook.GRID, app.siansa.data.LookVariant.WIDE, title = false, gridSize = 6), opened = setOf("layout", "amount"))
            },
            // Pinned shortcuts: what's pinned, each to move or remove, and what fills the rest.
            Scene("row_settings_shortcuts_pinned") {
                CogScene(app.siansa.data.HomeSection.QUICK, opened = setOf("pinned", "fill"), own = app.siansa.ui.RowOwn(
                    pinned = listOf(
                        app.siansa.data.RecentPlay("latest/beats-rediscover", "Rediscover"),
                        app.siansa.data.RecentPlay("album/1", "An album title long enough to be cut off at the end"),
                        app.siansa.data.RecentPlay("artist/2", "Fontaines D.C."),
                    ),
                    fill = app.siansa.data.ShortcutFill.MIXES))
            },
            // On this day's cog as it comes, and with its pictures and its cards open: two of the four hidden.
            Scene("row_settings_on_this_day") { CogScene(app.siansa.data.HomeSection.ON_THIS_DAY) },
            Scene("row_settings_on_this_day_open") {
                CogScene(app.siansa.data.HomeSection.ON_THIS_DAY, app.siansa.mix.CardRow(HomeLook.WIDE, picture = app.siansa.data.PictureStyle.ARTISTS), opened = setOf("layout", "pictures", "memories"),
                    own = app.siansa.ui.RowOwn(hiddenMemories = setOf("year_ago", "last_year")))
            },
            // Without Siansa Beats or Koito it says what it needs.
            Scene("row_settings_on_this_day_needs") { CogScene(app.siansa.data.HomeSection.ON_THIS_DAY, own = app.siansa.ui.RowOwn(history = false)) },
            // Your listening's, which comes as the card made for it; its time open.
            Scene("row_settings_your_listening") { CogScene(app.siansa.data.HomeSection.TIME_MACHINE, opened = setOf("layout", "range")) },
            // A row of mixes: everything at a glance, each choice a line with what's chosen; then with parts opened.
            Scene("row_settings") {
                CogScene(app.siansa.data.HomeSection.MADE_FOR_YOU, app.siansa.mix.CardRow(HomeLook.BANNER, lines = false, picture = app.siansa.data.PictureStyle.COVER).withColour(app.siansa.data.PictureColours.NONE))
            },
            Scene("row_settings_open") {
                CogScene(app.siansa.data.HomeSection.MADE_FOR_YOU, app.siansa.mix.CardRow(HomeLook.BANNER, lines = false, picture = app.siansa.data.PictureStyle.COVER).withColour(app.siansa.data.PictureColours.NONE),
                    opened = setOf("layout", "pictures", "colour"))
            },
            // One colour list whatever the card type; As Home shows Home's own, Glow here.
            Scene("row_settings_colours_all") {
                CogScene(app.siansa.data.HomeSection.RADIOS, app.siansa.mix.CardRow(HomeLook.CAROUSEL), opened = setOf("colour"), homeColour = app.siansa.data.PictureColours.GLOW)
            },
            // Colour alone has no None: a row saved with both says the colour it's drawn in, and the list is the other three.
            Scene("row_settings_colour_alone") {
                CogScene(app.siansa.data.HomeSection.ON_THIS_DAY,
                    app.siansa.mix.CardRow(HomeLook.STORIES, picture = app.siansa.data.PictureStyle.PLAIN).withColour(app.siansa.data.PictureColours.NONE), opened = setOf("colour"))
            },
            // Covers that fill their cards (Browse) leave no room for Glow's lights: the list is the other three.
            Scene("row_settings_colours_filled") {
                CogScene(app.siansa.data.HomeSection.RECENT, app.siansa.mix.CardRow(HomeLook.BROWSE), opened = setOf("colour"))
            },
            // Siansa Beats' own covers (1.4) in every card type: the name written on the cover by Siansa Beats (here a stand-in
            // for its picture), its line alone under it, and no name on the pictures that have it beside them. The last
            // tile's name has letters Siansa Beats can't write: the app writes it, on its fade.
            Scene("beats_covers") { BeatsCoversScene(app.siansa.data.CardNames.ON, app.siansa.data.PictureColours.COVERS, BEATS_LARGE) },
            Scene("beats_covers_small") { BeatsCoversScene(app.siansa.data.CardNames.ON, app.siansa.data.PictureColours.COVERS, BEATS_SMALL) },
            // Those with a card painted for each mix: the pictures alone on it, with nothing of the cover's own ground.
            Scene("beats_covers_painted") {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density * 0.55f, density.fontScale)) {
                    BeatsCoversScene(app.siansa.data.CardNames.ON, app.siansa.data.PictureColours.COVERS, listOf(HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE))
                }
            },
            Scene("beats_covers_names_under") { BeatsCoversScene(app.siansa.data.CardNames.UNDER, app.siansa.data.PictureColours.GLOW, listOf(app.siansa.data.HomeLook.CAROUSEL, app.siansa.data.HomeLook.COVER_GRID)) },
            // Those covers on their mixes' own pages: the name on each as its card had it, artists in discs and one picture; none on
            // it for a row with the names under, and for a name in letters Siansa Beats hasn't got (the page's title has it).
            Scene("mix_page_covers") { MixPageCoversScene() },
            // Its cog: Names has the two places, Colour the four.
            Scene("row_settings_beats_covers") {
                CogScene(app.siansa.data.HomeSection.MADE_FOR_YOU, app.siansa.mix.CardRow(HomeLook.CAROUSEL).withColour(app.siansa.data.PictureColours.GLOW), beats = true, opened = setOf("names", "colour"))
            },
            // Glow on cards: a hero and a radio's tiles in their own colours as soft lights, and shortcut tiles.
            Scene("glow_cards") {
                val radios = app.siansa.mix.moodRadios.take(3).map { r -> app.siansa.ui.HomeItem(r.id, r.name, "Always playing", colors = Color(r.colors.first) to Color(r.colors.second), open = {}) }
                CompositionLocalProvider(app.siansa.ui.LocalPictureColours provides app.siansa.data.PictureColours.GLOW) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                        HomeLookRow(HomeLook.BANNER, "radios", "Radios", radios, play = {})
                        app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.TILES, "glow-tiles", "As tiles", radios)
                        app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.GRID, "glow-grid", "As shortcut tiles", radios)
                    }
                }
            },
            // Radios' tiles in every colour, and pictures without a cover.
            Scene("colours_on_every_card") {
                val radios = app.siansa.mix.moodRadios.take(4).map { r -> app.siansa.ui.HomeItem(r.id, r.name, colors = Color(r.colors.first) to Color(r.colors.second), open = {}) }
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    for (set in app.siansa.data.PictureColours.OFFERED) {
                        CompositionLocalProvider(app.siansa.ui.LocalPictureColours provides set) {
                            app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.TILES, "radios-${set.id}", set.label, radios)
                        }
                    }
                    for (look in listOf(app.siansa.data.PictureColours.COVERS, app.siansa.data.PictureColours.GLOW)) {
                        CompositionLocalProvider(app.siansa.ui.LocalPictureColours provides look, app.siansa.ui.LocalPictureStyle provides app.siansa.data.PictureStyle.AURA) {
                            Row(Modifier.padding(horizontal = Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                                for (name in listOf("Late drive", "Sunday")) {
                                    app.siansa.ui.CardPicture(emptyList(), null, Color(0xFFD6338A) to Color(0xFF4A1470), "$name in ${look.label}", Modifier.size(app.siansa.ui.HOME_TILE))
                                }
                            }
                        }
                    }
                }
            },
            // Artist radios' cog: whose artists, while Siansa Beats makes Home's mixes.
            Scene("row_settings_artist_radios") {
                CogScene(app.siansa.data.HomeSection.ARTIST_RADIOS, opened = setOf("from"), own = app.siansa.ui.RowOwn(artistsFrom = app.siansa.mix.ArtistsFrom.BOTH))
            },
            // Artist radios with Siansa Beats' artists: names and lines centred under the photos, whole
            // on two lines.
            Scene("artist_radios_tiles") {
                val fakes = mapOf("ar-1" to Color(0xFF1F6F78), "ar-2" to Color(0xFFC2185B), "ar-3" to Color(0xFFE8D44D))
                val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, filter ->
                    val c = fakes[id] ?: Color.DarkGray
                    Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c, Color.Black)), colorFilter = filter) })
                }
                val radios = listOf("Loathe radio" to "Not played for 8 months", "Neo-Classical Downtempo Velvet Undertow Orchestra radio" to "Not played for 3 years",
                    "Björk radio" to "With similar artists")
                androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
                    Column {
                        app.siansa.ui.Shelf("Artist radios", radios.withIndex().toList(), key = { it.index }) { (i, r) ->
                            app.siansa.ui.AlbumTile(r.first, r.second, "ar-${i + 1}", {}, Modifier.width(140.dp), round = true, onLongClick = {})
                        }
                    }
                }
            },
            Scene("row_settings_tiles_open") {
                CogScene(app.siansa.data.HomeSection.CAROUSEL, app.siansa.mix.CardRow(HomeLook.TILES, title = false, size = app.siansa.data.CrateSize.SMALL, names = app.siansa.data.CardNames.ON), opened = setOf("layout", "names", "colour"))
            },
            // How many cards a row that's swiped has at most.
            Scene("row_settings_most_open") { CogScene(app.siansa.data.HomeSection.PODCASTS, app.siansa.mix.CardRow(HomeLook.LIST, most = 20), opened = setOf("amount")) },
            // A grid's columns and rows, under How many.
            Scene("row_settings_grid_open") { CogScene(app.siansa.data.HomeSection.RECENT, app.siansa.mix.CardRow(HomeLook.COVER_GRID), opened = setOf("layout", "amount")) },
            // An album's details with "Continue from 8", and its bar (issue #965, the layout): at rest; continuing (a ring
            // round Play); sliding shuffle onto Play (the rest dims, Play a record); while the album's DJ mix plays; and DJ mix
            // on the cover, on Play and before.
            // An artist's dock (style kit › Page buttons): + and the heart on the left, Radio and Shuffle on the right, Play in
            // its bump. Not a favourite, a favourite, and an artist without songs of their own (no bump).
            Scene("artist_bar") {
                Column(Modifier.padding(Space.Page)) {
                    androidx.compose.material3.Text("12 releases · 140 songs", Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    listOf(false, true).forEach { on ->
                        app.siansa.ui.ArtistButtons(
                            heart = { app.siansa.ui.DockHeart(on, "Favourite", "favouriteArtist") {} },
                            onPlus = {}, onRadio = {}, onShuffle = {}, playing = false, onPlay = {},
                        )
                    }
                    app.siansa.ui.ArtistButtons(
                        heart = { app.siansa.ui.DockHeart(false, "Favourite", "favouriteArtist") {} },
                        onPlus = {}, onRadio = {}, onShuffle = null, playing = false, onPlay = null,
                    )
                }
            },
            // Dynamic colours on pages (issue #1028): Radio, Shuffle and Play in the cover's colour, on the page as it is in
            // light and dark, for a bright yellow title, a rust cover and a black and white one (silver, or graphite in light).
            Scene("page_colours") {
                val surface = MaterialTheme.colorScheme.surface
                Column(Modifier.padding(vertical = Space.Page)) {
                    listOf(Color(0xFFE8E21E), Color(0xFFAD6B41), Color(0xFF808080)).forEach { seed ->
                        val page = app.siansa.ui.pageBackdrop(surface, Color(0xFF3A2A20))
                        val colours = app.siansa.ui.CoverPaint.play(seed, page)
                        Box(Modifier.fillMaxWidth().background(page).padding(horizontal = Space.Page)) {
                            app.siansa.ui.WithAccent(colours.controls, colours.onControls) {
                                app.siansa.ui.ArtistButtons(
                                    heart = { app.siansa.ui.DockHeart(false, "Favourite", "favouriteArtist") {} },
                                    onPlus = {}, onRadio = {}, onShuffle = {}, playing = false, onPlay = {},
                                )
                            }
                        }
                    }
                }
            },
            // An artist's releases heading: All releases with the grid / list switch; one type picked (a long name);
            // and pinned under the title bar, white on the picture's colour.
            Scene("artist_tabs") {
                val few = listOf(app.siansa.data.AlbumCategory.ALBUM, app.siansa.data.AlbumCategory.EP, app.siansa.data.AlbumCategory.SINGLE)
                val all = app.siansa.data.AlbumCategory.entries.toList()
                val counts = all.associateWith { 3 }
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    app.siansa.ui.ReleaseTypeHeading(few, null, counts, trailing = { app.siansa.ui.GridListToggle(true, onToggle = {}) }) {}
                    app.siansa.ui.ReleaseTypeHeading(all, app.siansa.data.AlbumCategory.COMPILATION, counts, trailing = { app.siansa.ui.GridListToggle(false, onToggle = {}) }) {}
                    Box(Modifier.fillMaxWidth().background(Color(0xFF3A2A20))) {
                        app.siansa.ui.ReleaseTypeHeading(all, null, counts, ink = Color.White) {}
                    }
                }
            },
            // The mini player's song while it's swiped for the next one: at rest, a little way, and
            // most of the way. The cover stays; only the words go, fading, and never across the cover. A long title too.
            Scene("mini_swipe") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    listOf(0f, -140f, -520f, 260f).forEach { dragged ->
                        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
                            Row(
                                Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(Color(0xFF3B2A1E)).padding(Space.Small),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                app.siansa.ui.MiniSong(
                                    "Mauro Picotto in the Mix: Metamorphosis, Disc Two", "Various Artists and Friends",
                                    dragged = { dragged }, barWidth = 1000, modifier = Modifier.weight(1f),
                                    cover = { Box(it.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(Color(0xFFD4813A))) },
                                )
                                // Where the bar's buttons are.
                                repeat(3) { Box(Modifier.padding(start = Space.Small).size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.2f))) }
                            }
                        }
                    }
                }
            },
            // The floating bar's slim mini player (a third less tall): its 44 dp line, a long title cut.
            // The floating mini player at its three sizes: slim, halfway and full, on a warm, a dark and
            // a black cover's colour; the dark ones lifted so the bar never goes near black.
            Scene("mini_slim") {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
                    Column {
                        listOf(0f to Color(0xFFD4813A), 0.5f to Color(0xFF0E2A2A), 1f to Color.Black).forEach { (size, cover) ->
                            val dims = app.siansa.ui.miniSize(size)
                            Row(
                                Modifier.padding(Space.Medium).fillMaxWidth().heightIn(min = dims.height)
                                    .clip(app.siansa.ui.FloatingShape).background(app.siansa.ui.miniBackground(cover)).padding(horizontal = Space.Small),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                app.siansa.ui.MiniSong(
                                    "Mauro Picotto in the Mix: Metamorphosis, Disc Two", "Various Artists and Friends",
                                    dragged = { 0f }, barWidth = 1000, modifier = Modifier.weight(1f),
                                    coverSize = dims.cover, slim = !dims.big,
                                    cover = { Box(it.clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).background(cover)) },
                                )
                                repeat(2) { Box(Modifier.size(dims.button).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.2f))) }
                            }
                        }
                    }
                }
            },
            // The glass title bar on an artist's page: the name at rest on the picture, riding up with
            // the page, going under the bar (it fades as the bar's wash comes in), and gone, with the name small in the
            // middle of the bar. A long name too: cut off in the bar, never under the back arrow.
            Scene("artist_glass_bar") {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val hero = 300.dp  // about the page's own, so the page's soft edge is as it is there
                val heroPx = with(density) { hero.toPx() }
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    listOf(
                        Triple("Joy Orbison", 0.dp, 320.dp), Triple("Joy Orbison", 150.dp, 190.dp), Triple("Joy Orbison", 205.dp, 170.dp),
                        Triple("Joy Orbison", 240.dp, 170.dp), Triple("Joy Orbison", 600.dp, 170.dp),
                        Triple("Stevie Ray Vaughan and Double Trouble with Friends", 600.dp, 170.dp),
                    ).forEach { (name, by, tall) ->
                        val scrolled = with(density) { by.toPx() }
                        Box(Modifier.fillMaxWidth().height(tall).clipToBounds()) {
                            app.siansa.ui.HeroPage(
                                title = name, heroHeight = hero, scrolledPx = scrolled, onBack = {}, color = Color(0xFF4A2A26),
                                image = { m -> Box(m.background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFF7A5A4C), Color(0xFF26171A))))) },
                                // The line under the name rides up with it, never behind the page.
                                about = "7 releases · 112 songs",
                            ) { page ->
                                // The page's rows, scrolled as far: the first starts where the picture ends.
                                Box(page.fillMaxSize()) {
                                    Column(Modifier.graphicsLayer { translationY = heroPx - scrolled }) {
                                        repeat(40) { Text("Release ${it + 1} · 2019", Modifier.padding(horizontal = Space.Page, vertical = Space.Small)) }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            // The colour behind an album's, a playlist's or a book's page: from its top, behind the title and the buttons and on
            // under the first songs, with no edge where the page's head ends. A brown, a deep red and a pale grey cover.
            Scene("page_wash") {
                val surface = MaterialTheme.colorScheme.surface
                Row(Modifier.fillMaxWidth().height(720.dp).background(surface).clipToBounds()) {
                    listOf(Color(0xFF765014), Color(0xFF5C0E1B), Color(0xFFA0A0A6)).forEach { colour ->
                        Column(Modifier.weight(1f)) {
                            Column(Modifier.fillMaxWidth().pageWash(colour, surface) { 1f }.height(560.dp).padding(horizontal = Space.Small)) {
                                Spacer(Modifier.height(360.dp))  // spacing: exact (the cover's room)
                                Text("Supercalifragilistic", maxLines = 1)
                                Text("Album · 2007", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            repeat(3) { Text("Song ${it + 1}", Modifier.padding(horizontal = Space.Small, vertical = Space.Page)) }
                        }
                    }
                }
            },
            // The same page on Aura: the cover's other colours beside its main one. Three lively colours, a quiet main one
            // with a lively second, and one colour alone, in deeper shades of itself.
            Scene("page_aura") {
                val surface = MaterialTheme.colorScheme.surface
                Row(Modifier.fillMaxWidth().height(720.dp).background(surface).clipToBounds()) {
                    listOf(
                        Color(0xFF2F8C96) to listOf(Color(0xFFC8506A), Color(0xFFE0A560)),
                        Color(0xFF24353D) to listOf(Color(0xFFD6CE20)),
                        Color(0xFF8C121E) to emptyList(),
                    ).forEach { (main, others) ->
                        val lights = app.siansa.ui.CoverPaint.cardAura(main, others, app.siansa.ui.CardStrength.FULL)
                        Column(Modifier.weight(1f)) {
                            Column(Modifier.fillMaxWidth().pageAura(lights, surface) { 1f }.height(560.dp).padding(horizontal = Space.Small)) {
                                Spacer(Modifier.height(360.dp))  // spacing: exact (the cover's room)
                                Text("Supercalifragilistic", maxLines = 1)
                                Text("Album · 2007", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            repeat(3) { Text("Song ${it + 1}", Modifier.padding(horizontal = Space.Small, vertical = Space.Page)) }
                        }
                    }
                }
            },
            // The glass title bar over a list (an album, a playlist, liked songs…): the page's colour strongest at the top
            // and running out below the bar with no edge, the rows dissolving into it, the title in the middle. Half way
            // in and all the way, on a dark, a bright and a grey cover, with a long title and a button at the right.
            Scene("glass_bar") {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val wash = app.siansa.ui.GlassBar.HEIGHT + app.siansa.ui.GlassBar.TAIL
                val washPx = with(density) { wash.toPx() }
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    listOf(
                        Triple(Color(0xFF1D444B), "Low Tide Signals", 0.5f), Triple(Color(0xFF1D444B), "Low Tide Signals", 1f),
                        Triple(Color(0xFFD9703A), "Supercalifragilistic expialidocious, the Tenth Anniversary Deluxe Edition", 1f),
                        Triple(Color(0xFF8A8A92), "Liked songs", 1f),
                    ).forEachIndexed { n, (colour, title, step) ->
                        Box(Modifier.fillMaxWidth().height(150.dp).background(MaterialTheme.colorScheme.surface)) {
                            app.siansa.ui.GlassBarFill(colour, wash, amount = { step })
                            Column(Modifier.fillMaxSize().cutUnderBar({ washPx }, { step })) {
                                repeat(7) { Text("${it + 1}   Song number ${it + 1} of the list", Modifier.padding(horizontal = Space.Page, vertical = Space.Tight)) }
                            }
                            app.siansa.ui.GlassTitleBar(title, onBack = {}, titleAmount = { app.siansa.ui.GlassBar.barTitle(step) }) {
                                if (n == 2) androidx.compose.material3.IconButton(onClick = {}) { androidx.compose.material3.Icon(Icons.Rounded.DownloadForOffline, "Download", tint = Color.White) }
                            }
                        }
                    }
                }
            },
            // The lyrics button under the player's controls: at rest, greyed out without lyrics, and lit while the lyrics
            // are open, when it closes them.
            Scene("lyrics_button") {
                OnPlayer {
                    Row(Modifier.background(Color(0xFF2A1F3D)).padding(Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Page)) {
                        app.siansa.ui.LyricsButton(enabled = true) {}
                        app.siansa.ui.LyricsButton(enabled = false) {}
                        app.siansa.ui.LyricsButton(enabled = true, open = true) {}
                    }
                }
            },
            // The dock on an album (+, heart | similar, Shuffle), continuing (a ring round Play), on a playlist or mix (+ |
            // Shuffle), and an album without similar albums (an empty place keeps Play in the middle). Glass, then solid
            // (the Design lab's Surfaces).
            // A genre's bar: nothing for the right of Play, so its heart stands there (+ · Play · heart), on glass and solid,
            // hearted and not.
            Scene("genre_bar") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                    listOf(app.siansa.data.PillStyle.GLASS, app.siansa.data.PillStyle.SOLID).forEach { pills ->
                        CompositionLocalProvider(app.siansa.ui.LocalGlassLook provides app.siansa.data.GlassLook.Default.copy(pills = pills)) {
                            listOf(false, true).forEach { on ->
                                app.siansa.ui.PlayDock(
                                    onPlus = {},
                                    heart = { app.siansa.ui.DockHeart(on, "Favourite", "heart") {} },
                                    play = { app.siansa.ui.GenrePlayButton(app.siansa.ui.Accent, enabled = true) {} },
                                )
                            }
                        }
                    }
                }
            },
            // A page's cover as it scrolls: at rest, part of the way and nearly gone, the same gap to the title each time.
            Scene("cover_makes_way") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    listOf(0f, 0.4f, 0.75f).forEach { way ->
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            val side = with(androidx.compose.ui.platform.LocalDensity.current) { 160.dp.toPx() }
                            app.siansa.ui.ScrollingCover({ side * way }) {
                                Box(Modifier.size(160.dp).clip(app.siansa.ui.glassCardShape).background(Color(0xFFD8452E)))
                            }
                            Text("A Song With a Very Long Name Indeed", style = app.siansa.ui.TextStyles.Headline, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            // A page's buttons near the title bar: not there yet, almost under it and nearly gone.
            Scene("buttons_fade") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    listOf(88.dp, 35.dp, (-18).dp).forEach { toBar ->
                        val toBarPx = with(androidx.compose.ui.platform.LocalDensity.current) { toBar.toPx() }
                        var top by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                        app.siansa.ui.ScrollingButtons({ top - toBarPx }, { 1_000f }, Modifier.onGloballyPositioned { top = it.positionInRoot().y }) {
                            app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}, onSimilar = {},
                                heart = { app.siansa.ui.DockHeart(false, "Favourite", "heart") {} })
                        }
                    }
                }
            },
            // A page under its title bar: at its top it's whole, scrolled it fades out before it reaches the bar.
            Scene("header_fade") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    listOf(0, 90).forEach { scrolled ->
                        Box(Modifier.fillMaxWidth().height(320.dp)) {
                            app.siansa.ui.Screen("A page with a very long name that doesn't fit", nav = null) { padding ->
                                Column(
                                    Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().pageScroll(androidx.compose.foundation.ScrollState(scrolled)).padding(Space.Page),
                                    verticalArrangement = Arrangement.spacedBy(Space.Medium),
                                ) {
                                    repeat(8) { i -> Box(Modifier.fillMaxWidth().height(72.dp).clip(app.siansa.ui.glassCardShape).background(if (i % 2 == 0) Color(0xFFD8452E) else Color(0xFF3B5FD0))) }
                                }
                            }
                        }
                    }
                }
            },
            Scene("album_bar") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                    // Centred over the dock, as on the page.
                    CompositionLocalProvider(app.siansa.ui.LocalHeadCentred provides true) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            app.siansa.ui.CollectionByline("Thornhill", null, null, "Album · 2019 · a long line of details that wraps onto two lines", note = "Continue from 8")
                        }
                    }
                    val heart: @Composable () -> Unit = { app.siansa.ui.DockHeart(false, "Favourite", "heart") {} }
                    listOf(app.siansa.data.PillStyle.GLASS, app.siansa.data.PillStyle.SOLID).forEach { pills ->
                        CompositionLocalProvider(app.siansa.ui.LocalGlassLook provides app.siansa.data.GlassLook.Default.copy(pills = pills)) {
                            Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                                app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}, onSimilar = {}, heart = heart)
                                app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}, onSimilar = {}, heart = heart,
                                    resume = app.siansa.ui.PlayResume(9, "10") to 24)
                                app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {})
                                app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}, heart = heart)
                            }
                        }
                    }
                }
            },
            // The +'s sheet (style kit › Page buttons): Add to Shortcuts, Pin as a card, Download, Add to queue, Add to playlist on every page,
            // here a mix's, in Shortcuts, with its own Save as playlist, and a long name.
            Scene("page_actions") {
                Column {
                    CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, shape, _ ->
                        androidx.compose.foundation.layout.Box(m.clip(shape).background(androidx.compose.ui.graphics.Color(0xFF9B7BF0)))
                    }) {
                        app.siansa.ui.PageActions(
                            "Late Night Drive: Deep Cuts, Slow Burners and Everything In Between", "42 songs", null, false,
                            shortcut = app.siansa.ui.PinToggle(true) {}, card = app.siansa.ui.PinToggle(false) {},
                            download = app.siansa.ui.AlbumDownload(false, 0, 42), onDownload = {}, onQueue = {}, onPlaylist = {},
                        ) {
                            app.siansa.ui.ActionLine(Icons.Rounded.AddCircle, "Save as playlist", "A new playlist named like this one", tag = "saveAsPlaylist") {}
                        }
                    }
                }
            },
            // A vibe's + sheet: every page's lines (its pin is among Home's mixes), Save as playlist, then its own.
            Scene("vibe_actions") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, shape, _ -> Box(m.clip(shape).background(Color(0xFF9B7BF0))) }) {
                    app.siansa.ui.PageActions(
                        "Rainy Sunday with nowhere to be and nothing to say about it", "40 songs", null, false,
                        shortcut = app.siansa.ui.PinToggle(false) {}, card = app.siansa.ui.PinToggle(false, app.siansa.ui.CardPinWords.AMONG_MIXES) {},
                        download = app.siansa.ui.AlbumDownload(false, 0, 40), onDownload = {}, onQueue = {}, onPlaylist = {},
                    ) {
                        app.siansa.ui.SaveAsPlaylistLine {}
                        VibeActionLines(onShape = {}, onRename = {}, onDelete = {})
                    }
                }
            },
            // A card's bar and its + sheet (a mood playlist's too): no heart, so New picks is in the +.
            Scene("card_bar_and_actions") {
                Column(Modifier.padding(top = Space.Page)) {
                    app.siansa.ui.ActionButtons(enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}, onNewPicks = {})
                    CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, shape, _ -> Box(m.clip(shape).background(Color(0xFF9B7BF0))) }) {
                        app.siansa.ui.PageActions(
                            "Songs nobody has played since the summer before last", "30 songs", null, false,
                            shortcut = app.siansa.ui.PinToggle(false) {}, card = app.siansa.ui.PinToggle(false) {},
                            download = app.siansa.ui.AlbumDownload(false, 0, 30), onDownload = {}, onQueue = {}, onPlaylist = {},
                        ) {
                            app.siansa.ui.NewPicksLine {}
                            app.siansa.ui.SaveAsPlaylistLine {}
                        }
                    }
                }
            },
            // A vibe's mix controls, as their sheet holds them.
            Scene("vibe_shape") {
                app.siansa.ui.ShapeSound(busy = false, canReset = true, onReset = {}) {
                    app.siansa.ui.MoodShaper(app.siansa.mix.VibeTuning(energy = 1, tempo = -1), app.siansa.ui.MoodLook(0.5f, -0.5f), app.siansa.ui.MoodHold(), onChange = {}, traits = false, picker = {})
                }
            },
            // A playlist's + sheet: every page's lines, then its own, all of them (one on this phone, with a sound service).
            Scene("playlist_actions") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, shape, _ -> Box(m.clip(shape).background(Color(0xFF9B7BF0))) }) {
                    app.siansa.ui.PageActions(
                        "Sunday mornings, slow coffee and records nobody else likes", "1204 songs", null, false,
                        shortcut = app.siansa.ui.PinToggle(false) {}, card = app.siansa.ui.PinToggle(false) {},
                        download = app.siansa.ui.AlbumDownload(false, 0, 42), onDownload = {}, onQueue = {}, onPlaylist = {},
                    ) {
                        PlaylistActionLines(onPhone = true, onRename = {}, onPicture = {}, onNoPicture = {}, onSend = {}, onMoreLike = {}, onDelete = {})
                    }
                }
            },
            // A genre's + sheet: the two pins and Shuffle.
            Scene("genre_actions") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, shape, _ -> Box(m.clip(shape).background(Color(0xFF9B7BF0))) }) {
                    app.siansa.ui.PageActions(
                        "Neo-Classical Downtempo With Field Recordings", "2000 songs", null, false,
                        shortcut = app.siansa.ui.PinToggle(false) {}, card = app.siansa.ui.PinToggle(false) {},
                        download = null, onDownload = {}, onQueue = {}, onPlaylist = {}, wholeList = false,
                    ) { app.siansa.ui.GenreShuffleLine {} }
                }
            },
            // Now playing's dynamic colours (issue #970): a seek bar and Play in each cover's colour, on its backdrop; a cool
            // grey cover, a sepia one and a black and white one (issue #994) are a blueish silver, tan and silver.
            Scene("dynamic_colours") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    listOf(
                        Color(0xFFB2CE05) to Color(0xFFB8C64F), Color(0xFF09A2E5) to Color(0xFF203440), Color(0xFFAD6B41) to Color(0xFF6A4E31),
                        Color(0xFF6A4744) to Color(0xFFCDC9C7), Color(0xFFE9E1CF) to Color(0xFFF4F1EA), Color(0xFF808080) to Color(0xFF808080),
                        Color(0xFFB8BCC4) to Color(0xFF9A9CA4), Color(0xFF947D72) to Color(0xFF4A3F3A), Color(0xFF7F7F7F) to Color(0xFF1C1C1C),
                    ).forEach { (seed, average) ->
                        val backdrop = app.siansa.ui.playerBackdrop(average)
                        val c = app.siansa.ui.CoverPaint.play(seed, backdrop)
                        Row(
                            Modifier.fillMaxWidth().background(backdrop).padding(Space.Medium),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.Medium),
                        ) {
                            app.siansa.ui.WithAccent(c?.controls, c?.onControls) {
                                Box(Modifier.weight(1f).height(3.dp).background(app.siansa.ui.Accent))
                                Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).background(app.siansa.ui.Accent), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    androidx.compose.material3.Icon(Icons.Rounded.PlayArrow, null, tint = app.siansa.ui.OnAccent)
                                }
                            }
                            app.siansa.ui.WithAccent(c?.text, c?.onControls) { Text("Living room TV", color = app.siansa.ui.Accent) }
                        }
                    }
                }
            },
            // Settings › Style › Player: the play button slides, each way and what it does.
            Scene("play_slides_settings") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.PlaySlidesSettings(app.siansa.ui.PlaySlides(left = app.siansa.ui.PlaySlide.START_A_MIX)) {}
                }
            },
            // Report or suggest: what each kind asks for.
            Scene("report_bug") {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(Space.Page)) {
                    app.siansa.ui.ReportBody(
                        app.siansa.ui.ReportForm(app.siansa.log.ReportKind.BUG, "The next song starts twice when a DJ mix is playing", "One smooth blend into the next song", logging = true, repeated = true, name = "Anna", email = "a.very.long.name.of.somebody@mail.example.com", shareLog = true),
                        app.siansa.ui.ReportActions(),
                    )
                }
            },
            // Under the words, past the end of the picture above: whether the log may go to the error tracker.
            Scene("report_share_log") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.ShareLogRow(false) {}
                    app.siansa.ui.ShareLogRow(true) {}
                }
            },
            Scene("report_idea") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.ReportBody(
                        app.siansa.ui.ReportForm(app.siansa.log.ReportKind.IDEA, "A sleep timer that fades the music out slowly", "I often fall asleep with music on", logging = true, repeated = true, email = "anna@example.com", connected = "anna@example.com"),
                        app.siansa.ui.ReportActions(),
                    )
                }
            },
            Scene("report_feedback") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.ReportBody(
                        app.siansa.ui.ReportForm(app.siansa.log.ReportKind.FEEDBACK, "The new album pages look great, and the DJ mixes are the best part of the app", "", logging = true, repeated = true, email = "anna@example.com", account = true),
                        app.siansa.ui.ReportActions(),
                    )
                }
            },
            // Help's first group, with Send crashes switched on.
            Scene("help_reports") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.SettingsGroup("Something wrong, or an idea?") { app.siansa.ui.HelpReports(sendCrashes = true) }
                }
            },
            // About in Siansa Dev: which build it is, and an experiment with a long name.
            Scene("about_test_build") {
                Column(Modifier.padding(Space.Page)) {
                    app.siansa.ui.SettingsGroup("Siansa") {
                        app.siansa.ui.TestBuildRows(app.siansa.ui.testBuildRows(985, "experiment/covers-and-player-with-a-very-long-name-that-has-to-wrap"))
                    }
                }
            },
            // Your reports: fixed with a note, taken up with long words, not planned, and just in.
            Scene("my_reports") {
                fun report(id: String, kind: app.siansa.log.ReportKind, text: String, status: app.siansa.log.ReportStatus, version: String = "", note: String = "", url: String? = null, topic: String? = null) =
                    app.siansa.log.MyReport(id, kind, text, 1_766_600_000_000, status, version, note, url, topic)
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.MyReportsBody(
                        listOf(
                            report("312f919c", app.siansa.log.ReportKind.BUG, "The seek bar stops after going back a song", app.siansa.log.ReportStatus.FIXED, "9.1.0", "Thank you for the log, it showed the cause.", "https://github.com/echovaultstudio/Siansa/issues/1", "https://forum.siansa.app/t/seek-bar/1"),
                            report("77aa0001", app.siansa.log.ReportKind.IDEA, "A sleep timer that fades the music out slowly over the last few songs. ".repeat(6), app.siansa.log.ReportStatus.OPEN),
                            report("77aa0002", app.siansa.log.ReportKind.IDEA, "A second equaliser", app.siansa.log.ReportStatus.DECLINED),
                            report("77aa0003", app.siansa.log.ReportKind.FEEDBACK, "The album pages look great", app.siansa.log.ReportStatus.RECEIVED),
                        ),
                        app.siansa.ui.MyReportsState.IDLE, installed = "2.0.1",
                    )
                }
            },
            // Let AI pick close blends (issue #1522): on, with Siansa Beats' AI; and without it, saying what it needs.
            Scene("ai_blend_picks") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.AiBlendPicksRow(on = true, available = true) {}
                    app.siansa.ui.AiBlendPicksRow(on = false, available = false) {}
                }
            },
            // Song radio's choices (issue #916): an icon and the name each, no descriptions; and the mixing docs link under
            // Crossfade and levelling.
            Scene("radio_choices_and_mixing_docs") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.RadioModeChoices {}
                    // Without Siansa Beats a DJ mix isn't offered: greyed, with why.
                    app.siansa.ui.RadioModeChoices("Needs Siansa Beats") {}
                    app.siansa.ui.MixingDocsLink()
                }
            },
            // The top of Settings with each kind of server in its own colour (issue #1680), a short login so it shows.
            Scene("settings_you_card_kinds") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    for (kind in listOf(SourceKind.OPENSUBSONIC, SourceKind.JELLYFIN, SourceKind.EMBY)) {
                        app.siansa.ui.YouCard(
                            app.siansa.data.AppSettings(navidromeUrl = "https://music.home.example", navidromeUser = "max", navidromePassword = "x", sourceKind = kind),
                            listOf(app.siansa.data.UserEntry(0, "max", true)),
                            app.siansa.data.LibraryStatus(1_762_000_000_000L, 2_100, 5_300, 45_093),
                            app.siansa.data.SyncProgress(),
                            app.siansa.ui.ServiceCheck(true, "Connected"),
                        ) {}
                    }
                }
            },
            // Before any server is set up: the top of Settings says so, and Your server asks which kind to add (each
            // with its logo, its name and an "i" for what it covers).
            Scene("no_server_yet") {
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    Box(Modifier.padding(horizontal = Space.Page)) { app.siansa.ui.NoServerCard {} }
                    app.siansa.ui.NoServerYetRows {}
                }
            },
            // The top of Settings with a login's own picture: two letters on a colour, and the default (Siansa's gradient,
            // the name's first letter), each with the pen that says it can be changed.
            Scene("settings_you_card_picture") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    for ((colour, letters) in listOf("VIOLET" to "MX", "" to "")) {
                        app.siansa.ui.YouCard(
                            app.siansa.data.AppSettings(navidromeUrl = "https://music.home.example", navidromeUser = "max", navidromePassword = "x", pictureColour = colour, pictureLetters = letters),
                            listOf(app.siansa.data.UserEntry(0, "max", true)),
                            app.siansa.data.LibraryStatus(1_762_000_000_000L, 2_100, 5_300, 45_093),
                            app.siansa.data.SyncProgress(),
                            app.siansa.ui.ServiceCheck(true, "Connected"),
                        ) {}
                    }
                }
            },
            // Settings' "Your picture" sheet with a photo: Choose another photo and Rotate, one under the other, then Remove photo.
            Scene("your_picture_photo") {
                val photo = androidx.compose.runtime.remember {
                    val bitmap = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
                    android.graphics.Canvas(bitmap).apply {
                        drawColor(0xFF2F6BD0.toInt())
                        drawRect(0f, 120f, 192f, 192f, android.graphics.Paint().apply { color = 0xFF2E7D46.toInt() })
                    }
                    val out = java.io.ByteArrayOutputStream()
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                    android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                }
                app.siansa.ui.YourPictureContent(
                    draft = app.siansa.ui.PictureDraft("", "", photo), user = "max",
                    problem = null, onDraft = {}, onPickPhoto = {}, onDone = {},
                )
            },
            // Settings' "Your picture" sheet: letters and a colour picked, with a problem line from a picture that
            // couldn't be used.
            Scene("your_picture") {
                app.siansa.ui.YourPictureContent(
                    draft = app.siansa.ui.PictureDraft("TEAL", "MX", ""), user = "maximilian-the-longest-login",
                    problem = "That picture couldn't be used. Try another one.", onDraft = {}, onPickPhoto = {}, onDone = {},
                )
            },
            // The Settings start page: you and your server, the services with their dots, and the
            // first group of tiles; a long server name and a service that doesn't answer.
            Scene("settings_start") {
                val s = app.siansa.data.AppSettings(
                    navidromeUrl = "https://music.home.example", navidromeUser = "maximilian-the-longest-login", navidromePassword = "x",
                    beatsUrl = "http://beats:8090", audiobookshelfUrl = "http://abs", audiobookshelfToken = "t",
                    lastFmEnabled = true, lastFmApiKey = "k", lastFmSecret = "s", lastFmUser = "max",
                    listenBrainzEnabled = true, listenBrainzToken = "lb",
                )
                val health = mapOf(
                    app.siansa.ui.ServiceHealth.SERVER to app.siansa.ui.ServiceCheck(true, "Connected to Navidrome 0.64.2"),
                    "beats" to app.siansa.ui.ServiceCheck(true, "Siansa Beats 0.40.1: 46,033 songs analysed"),
                    "books" to app.siansa.ui.ServiceCheck(true, "Connected to Audiobookshelf 2.19"),
                    "lastfm" to app.siansa.ui.ServiceCheck(false, "Not signed in · 12 listens waiting"),
                    "listenbrainz" to app.siansa.ui.ServiceCheck(true, "Set up"),
                )
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.YouCard(
                        s,
                        listOf(app.siansa.data.UserEntry(0, "maximilian-the-longest-login", true), app.siansa.data.UserEntry(1, "Kids", true, serverName = "Kids on the Unbelievably Long Server Name")),
                        app.siansa.data.LibraryStatus(1_762_000_000_000L, 2_100, 5_300, 46_033),
                        app.siansa.data.SyncProgress(),
                        health[app.siansa.ui.ServiceHealth.SERVER],
                    ) {}
                    app.siansa.ui.ServicesCard(s, health) {}
                    app.siansa.ui.HubGroupLabel("Music")
                    app.siansa.ui.HubTiles(listOf(
                        app.siansa.ui.HubTile(androidx.compose.material.icons.Icons.Rounded.Equalizer, "Playback", "a"),
                        app.siansa.ui.HubTile(androidx.compose.material.icons.Icons.Rounded.Schedule, "Mixes", "b"),
                        app.siansa.ui.HubTile(androidx.compose.material.icons.Icons.Rounded.Explore, "Discovery", "c"),
                        app.siansa.ui.HubTile(androidx.compose.material.icons.Icons.Rounded.GraphicEq, "Scrobbling", "d"),
                    )) {}
                }
            },
            // Settings › Services' "For the best Siansa": every kind of line, with Siansa Beats on and
            // AudioMuse-AI on too, so it offers to turn AudioMuse-AI off.
            Scene("settings_services_best") {
                val s = app.siansa.data.AppSettings(
                    navidromeUrl = "https://music.home.example", navidromeUser = "max", navidromePassword = "x",
                    beatsUrl = "http://beats:8090", audioMuseUrl = "http://am:8000", audiobookshelfUrl = "http://abs", audiobookshelfToken = "t",
                    lastFmEnabled = true, lastFmApiKey = "k", lastFmSecret = "s", lastFmUser = "max",
                )
                val health = mapOf("lastfm" to app.siansa.ui.ServiceCheck(false, "Not signed in · 12 listens waiting"))
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.SettingsCard(tag = "best") {
                        app.siansa.ui.HubGroupLabel("FOR THE BEST SIANSA")
                        app.siansa.ui.bestLines(s, health).forEach { line ->
                            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                                Box(Modifier.width(Space.Section), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    Text(when (line.mark) { "ok" -> "✓"; "bad" -> "✕"; "warn" -> "!"; "dash" -> "–"; else -> "○" }, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                }
                                Text(line.words, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            // Stations and podcast feeds in Your Library (issue #353): rows with their ⋮ menu, long names cut off.
            Scene("stations_list") {
                Column {
                    app.siansa.ui.LibraryStationRowForTest("Radio Paradise", "Radio · From your server", "server-1")
                    app.siansa.ui.LibraryStationRowForTest("Unbelievably Long Community Radio Station Name for Rainy Evenings", "Radio · On this phone", "own-2")
                    app.siansa.ui.LibraryStationRowForTest("Rocket Hour", "Podcast · Ada Lovelace · 479 episodes", "pod-3", podcast = true)
                }
            },
            // Playlists in Your Library and in Home's full list: rows with their ⋮, long names cut off, one pinned.
            Scene("playlists_list") {
                CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides { _, _, m, shape, _ -> Box(m.clip(shape).background(Color(0xFF9B7BF0))) }) {
                    Column {
                        app.siansa.ui.LibraryPlaylistRowForTest("Sunday mornings", "Playlist · Ada · 42 songs", pinned = true)
                        app.siansa.ui.LibraryPlaylistRowForTest("Unbelievably long playlist name for rainy evenings by the sea", "Playlist · On this phone")
                        app.siansa.ui.PlaylistRow(
                            app.siansa.data.Playlist("p1", "Unbelievably long playlist name for rainy evenings by the sea", songCount = 1204, owner = "Ada Lovelace and friends"),
                            onClick = {}, menu = { app.siansa.ui.PlaylistMoreButton(app.siansa.ui.PlaylistMore(), "p1") },
                        )
                    }
                }
            },
            // Siansa Beats' mixes in Your Library, as a list and as a grid: the covers of their own pages.
            Scene("library_mixes") { LibraryMixesScene() },
            // A podcast's page (issue #353): its header and episodes, one playing, a long title on two lines.
            Scene("podcast_page") {
                Column {
                    app.siansa.ui.PodcastHeader("The Extraordinarily Long Chronicles of Wandering Mapmakers", "Ada Lovelace and Friends", null, "pod-1", 479)
                    app.siansa.ui.EpisodeRow("Ep. 479 · Exploring the Dopamine Chamber with Uncharacteristically Long Words", "5 Mar 2024 · 58 min", playing = true) {}
                    app.siansa.ui.EpisodeRow("Ep. 478 · Short one", "4 Mar 2024 · 1 h 2 min", playing = false) {}
                }
            },
            // Adding a station or podcast (issue #353): the fields with their hint, then with an error.
            Scene("add_station") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.AddStationFields("https://somafm.com/groovesalad.pls", "", busy = false, error = null, hint = app.siansa.ui.AddKind.STATION.hint, onLink = {}, onName = {}, onDone = {})
                    app.siansa.ui.AddStationFields("https://example.com/", "Mine", busy = false, error = "That link isn't a radio stream or a podcast feed", hint = app.siansa.ui.AddKind.PODCAST.hint, onLink = {}, onName = {}, onDone = {})
                }
            },
            // Editing a station (issue #353): one added on this phone with long words and a picture link, then one from
            // the server, whose name and link can't be changed here.
            Scene("edit_station") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.AddStationFields(
                        "http://mp3channels.webradio.rockantenne.de/heavy-metal-with-an-unbelievably-long-address", "Rock Antenne Heavy Metal Unbelievably Long Station Name",
                        busy = false, error = null, hint = app.siansa.ui.editHint(false),
                        picture = "https://www.rockantenne.de/logos/station-heavy-metal/apple-touch-icon.png", onLink = {}, onName = {}, onDone = {},
                    )
                    app.siansa.ui.AddStationFields(
                        "https://stream.radioparadise.com/aac-320", "Radio Paradise", busy = false, error = null, hint = app.siansa.ui.editHint(true),
                        picture = "", fixed = true, onLink = {}, onName = {}, onDone = {},
                    )
                }
            },
            // Now playing for a live station (issue #353): no seek bar, only that it's live.
            Scene("player_live") {
                OnPlayer { Box(Modifier.padding(horizontal = Space.Page, vertical = Space.Medium)) { app.siansa.ui.LiveBar() } }
            },
            // The shortcut grid look for any card or Home row.
            Scene("tile_grid") {
                Column {
                    app.siansa.ui.TileGrid(
                        "Recently played with a long title",
                        listOf("Halftime radio", "Supercalifragilistic expialidocious", "Liked songs", "Happy").mapIndexed { i, t ->
                            app.siansa.ui.GridTile("t$i", t, null, Color(0xFF7A1F2B) to Color(0xFF2B5FD6), icon = if (i == 0) Icons.Rounded.PlayArrow else null, onClick = {})
                        },
                        4,
                    )
                }
            },
            // A list's sort (liked songs, playlists): Your Library's arrows and menu, not chips; a radio's details and its
            // dock, the heart left of Play and New picks right of it; and a genre's
            // dock, Play in its colour in the middle, the heart beside it.
            Scene("song_sort_and_picks") {
                Column(Modifier.padding(horizontal = Space.Page, vertical = Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    // In a page's head under the dock: the details centred, the sort (the list's) at the left.
                    CompositionLocalProvider(app.siansa.ui.LocalHeadCentred provides true) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            app.siansa.ui.CollectionByline(null, null, null, "Playlist · 100 songs · 6:41:38")
                            Box(Modifier.fillMaxWidth()) { app.siansa.ui.SongSortPicker(app.siansa.data.ListSort.DEFAULT, "Playlist order") {} }
                        }
                        app.siansa.ui.CollectionByline(null, null, null, "Made for you · supercalifragilistic expialidocious sounds · 30 songs")
                        // A radio's dock: the heart left of Play, New picks right of it.
                        app.siansa.ui.ActionButtons(
                            enabled = true, onPlus = {}, onQueue = {}, onShuffle = {}, onPlay = {}, onNewPicks = {},
                            heart = { androidx.compose.material3.IconButton(onClick = {}) { androidx.compose.material3.Icon(Icons.Rounded.FavoriteBorder, "Favourite") } },
                        )
                        app.siansa.ui.PlayDock(
                            onPlus = {},
                            heart = { androidx.compose.material3.IconButton(onClick = {}) { androidx.compose.material3.Icon(Icons.Rounded.FavoriteBorder, "Favourite") } },
                            play = { app.siansa.ui.GenrePlayButton(Color(0xFFB0203A), enabled = true) {} },
                        )
                    }
                }
            },
            // A genre's description: three lines and "Show more", or all of a short one.
            Scene("genre_about") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    app.siansa.ui.GenreAboutText(
                        "Indie pop is a music genre and subculture that combines guitar pop with a DIY ethic in opposition to the " +
                            "style and tone of mainstream pop music. It originated from British post-punk in the late 1970s.",
                        "Wikipedia", onSource = {},
                    )
                    app.siansa.ui.GenreAboutText("Kayōkyoku is Japanese popular music of the Shōwa era.", "Wikipedia", onSource = null)
                }
            },
            // The time machine: its title (tap it for the years), what was played, the months, and the big numbers in the
            // listening pages' one faint tile. A long artist name is cut, not wrapped.
            Scene("time_machine_header") {
                Column(Modifier.background(Color(0xFF111111)).padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                    Column {
                        app.siansa.ui.TimeMachineName()
                        app.siansa.ui.TimePicker(
                            2025, 10, java.time.LocalDate.of(2026, 11, 12), onYear = {}, onMonth = {},
                            under = { app.siansa.ui.TimeMachineWords("1,461 plays · 94 hours", "Most played: The Presidents of the United States of America and friends") },
                        )
                    }
                    app.siansa.ui.StatTiles(
                        app.siansa.mix.ListeningReport(
                            title = "", subtitle = "", minutes = 5699, plays = 1461, artistCount = 534, trackCount = 1176, newArtists = 223,
                            topArtists = emptyList(), topTracks = emptyList(), topAlbums = emptyList(), byHour = IntArray(24),
                            rising = emptyList(), fading = emptyList(), genresUp = emptyList(), genresDown = emptyList(), source = "",
                        ),
                    )
                }
            },
            // Custom card editor: a rule (issue #663).
            // Add to playlist (issue #1235): a red number beside a playlist that has the song already; a long name gives way.
            Scene("playlist_already_in") {
                Column(Modifier.width(300.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.PlaylistNameWithBadge("Acoustic Relax Radio", 1)
                    app.siansa.ui.PlaylistNameWithBadge("An unbelievably long playlist name for a long evening", 12)
                    app.siansa.ui.PlaylistNameWithBadge("Core Radio", 0)
                }
            },
            // A notice of your own's icon: the picker in its editor, and pills with chosen icons.
            Scene("notice_icons") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.NoticeIconPicker("fire") {}
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                        app.siansa.ui.NoticePillContent(app.siansa.ui.NoticeIcons.of("fire")!!, "103 Test")
                        app.siansa.ui.NoticePillContent(app.siansa.ui.NoticeIcons.of("album")!!, "12 new releases")
                    }
                }
            },
            // When the backup to Siansa Beats runs, and the box over a restore at two of its steps (issue #1744).
            Scene("backup_plan_and_restore") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.BackupPlanRows(app.siansa.data.BackupPlan(app.siansa.data.BackupEvery.THREE_DAYS, app.siansa.data.BackupTime.EVENING, charging = true)) {}
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        app.siansa.ui.RestoringBox(app.siansa.ui.RestoreStep.PUTTING_BACK)
                    }
                    app.siansa.ui.RestoringBox(app.siansa.ui.RestoreStep.DONE)
                }
            },
            // Backups on Siansa Beats (issue #1735): the ones it has, this phone's and another device's with a long name,
            // each with Restore.
            Scene("beats_backups") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.KeptBackupRows(
                        listOf(
                            app.siansa.net.BeatsApi.KeptBackup("1797270000-aaaaaaaa", "phone-1", "phone", "SM-S937B", "1.11.0", 1_797_270_000, 1_258_291),
                            app.siansa.net.BeatsApi.KeptBackup("1797180000-bbbbbbbb", "phone-2", "phone", "A phone with a very long name that someone gave it", "1.10.0", 1_797_180_000, 412_000),
                            app.siansa.net.BeatsApi.KeptBackup("1797090000-cccccccc", "tv-1", "tv", "", "1.10.0", 1_797_090_000, 90_000),
                        ),
                        thisDevice = "phone-1", enabled = true,
                    ) {}
                }
            },
            // Settings › Backup: a group's notes behind an "i" beside its title, and the note on battery saving with its
            // link, in a group with a long title.
            Scene("backup_group_info") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.SettingsGroup("Siansa Beats", tag = "beats-backup", info = app.siansa.ui.BEATS_BACKUP_INFO) {
                        app.siansa.ui.BatteryNotice()
                    }
                    app.siansa.ui.SettingsGroup("A group with a very long title that runs on", info = app.siansa.ui.BACKUP_FILE_INFO) {
                        app.siansa.ui.Hint("Its rows")
                    }
                }
            },
            // A colour for each notice's icon (issue #1733): under each kind of notice, one on Auto and one picked, the
            // icon as it shows, what's picked and the eyedropper that opens the colours; then pills in the picked
            // colours.
            Scene("notice_icon_colours") {
                val picked = app.siansa.mix.NoticeIconColours().with(app.siansa.mix.NoticeKind.NEW_ALBUMS, "TEAL")
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.NoticeKinds(
                        app.siansa.mix.NoticePrefs(), picked, onColour = { _, _ -> },
                    ) { _, _ -> }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                        listOf(app.siansa.mix.Notices.liked().copy(colour = "PINK"), app.siansa.mix.Notices.liked().copy(colour = "ICON"), app.siansa.mix.Notices.liked()).forEach { n ->
                            app.siansa.ui.NoticePillContent(app.siansa.ui.noticeIcon(n), "Liked", app.siansa.ui.noticeIconColour(n))
                        }
                    }
                }
            },
            // The eyedropper's colours for one kind of notice: Auto ("A"), the accent, the Icon colour and the palette's
            // nine, wrapped in rows of full-size targets, Teal picked.
            Scene("notice_icon_colour_dialog") {
                app.siansa.ui.NoticeIconColourDialog(
                    "New in your library", "TEAL", app.siansa.ui.Accent, "noticeIconColour-dialog", onDismiss = {},
                ) {}
            },
            // Notice colours (issue #1731): the four kinds under Settings › Theme, each with its icon and nine colours
            // to pick from, one of them changed; then a service's dot and lines in the Done, Warning and Problem colours.
            Scene("notice_colours") {
                val set = app.siansa.ui.NoticeColours(tip = app.siansa.ui.NoticeColour.VIOLET)
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    app.siansa.ui.NoticeTone.entries.forEach { tone -> app.siansa.ui.NoticeColourRow(tone, set.of(tone)) {} }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        app.siansa.ui.NoticeTone.entries.forEach { tone ->
                            Text(tone.label, color = app.siansa.ui.noticeColour(tone), style = MaterialTheme.typography.labelLarge)
                        }
                        Text("Wrong password", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                    }
                }
            },
            // Icon colours (issue #1729): a notice's
            // heart red, star gold, what needs you orange and the rest the accent; then a plain icon in the Icon
            // colour beside a heart, a star, the downloaded mark and the AI sparkle.
            Scene("icon_colours") {
                Column(Modifier.width(360.dp).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    listOf(
                        app.siansa.mix.Notices.liked(),
                        app.siansa.mix.Notice(app.siansa.mix.NoticeKind.CUSTOM, "custom:a", "5 stars this week", "pinned/a", "star"),
                        app.siansa.mix.Notices.needsYou(),
                        app.siansa.mix.Notice(app.siansa.mix.NoticeKind.CUSTOM, "custom:b", "12 new releases", "pinned/b", "album"),
                    ).forEach { notice ->
                        app.siansa.ui.NoticePillContent(app.siansa.ui.noticeIcon(notice), notice.text, app.siansa.ui.noticeIconColour(notice))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        app.siansa.ui.Icon(Icons.Rounded.Search, null)
                        app.siansa.ui.Icon(Icons.Rounded.Favorite, null, tint = app.siansa.ui.HeartRed)
                        app.siansa.ui.Icon(Icons.Rounded.Star, null, tint = app.siansa.ui.StarGold)
                        app.siansa.ui.Icon(Icons.Rounded.DownloadForOffline, null, tint = app.siansa.ui.DoneGreen)
                        app.siansa.ui.Icon(Icons.Rounded.AutoAwesome, null, tint = app.siansa.ui.SparkleOrange)
                    }
                }
            },
            // Discover (issue #1600): the server chips, your artists to pick from, and the map of the one picked with six
            // around it, long names among them; then the same as a list.
            Scene("discover_map") {
                Column(Modifier.padding(vertical = Space.Page)) {
                    app.siansa.ui.ServerChips(listOf(app.siansa.ui.Discover.Server(0, "Main", true), app.siansa.ui.Discover.Server(2, "Kids", false), app.siansa.ui.Discover.Server(3, "Jellyfin in the living room", true))) {}
                    val (seeds, around) = discoverScene()
                    app.siansa.ui.DiscoverArtists(seeds, seeds[0], emptyMap(), around, mapOf("Viagra Boys" to 96), map = true, onView = {}, onPick = {}) {}
                }
            },
            Scene("discover_list") {
                Column(Modifier.padding(vertical = Space.Page)) {
                    val (seeds, around) = discoverScene()
                    app.siansa.ui.DiscoverArtists(seeds, seeds[0], emptyMap(), around.take(3), mapOf("Viagra Boys" to 96), map = false, onView = {}, onPick = {}) {}
                }
            },
            // Discover's tabs, new releases with Preview (one playing), and the bar while a preview plays (issue #1603).
            Scene("discover_releases") {
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    app.siansa.ui.DiscoverTabs(app.siansa.ui.Discover.Tab.entries, app.siansa.ui.Discover.Tab.RELEASES) {}
                    app.siansa.ui.KindChips(app.siansa.mix.DiscoverAlbums.Kind.entries, app.siansa.mix.DiscoverAlbums.Kind.SINGLES) {}
                    app.siansa.ui.AlbumRow(null, "Night Bus Tapes", "Fred again.. · Album · 3 days ago", onOpen = {}) { app.siansa.ui.PreviewPill("Preview", on = false) {} }
                    app.siansa.ui.AlbumRow(null, "An Unbelievably Long Album Name That Goes On And On (Deluxe Anniversary Edition)", "The Unbelievably Long Named Orchestra · Single · 2 weeks ago", onOpen = {}) { app.siansa.ui.PreviewPill("Stop", on = true) {} }
                    app.siansa.ui.AlbumRow(null, "Without Previews", "Northlane · EP · yesterday", onOpen = {}, preview = null)
                }
            },
            // A preview in the mini player's place: playing, in the floating bar's slim and full
            // sizes and the classic bar, then loading; a light wash of the accent, never beside the song.
            Scene("preview_mini") {
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    val long = app.siansa.playback.PreviewPlayer.Playing("a", "An Unbelievably Long Song Name · The Unbelievably Long Named Orchestra", loading = false, startedAt = 0L, lengthMs = 30_000)
                    Box(Modifier.padding(horizontal = Space.Medium)) { app.siansa.ui.PreviewMini(long, app.siansa.ui.FloatingMini(swipe = false, onHold = {}, leading = {}, size = 0f), at = 0.4f) {} }
                    Box(Modifier.padding(horizontal = Space.Medium)) { app.siansa.ui.PreviewMini(long, app.siansa.ui.FloatingMini(swipe = false, onHold = {}, leading = {}, size = 1f), at = 0.4f) {} }
                    app.siansa.ui.PreviewMini(long, at = 0.4f) {}
                    app.siansa.ui.PreviewMini(app.siansa.playback.PreviewPlayer.Playing("b", "Ravage · Novelists", loading = true)) {}
                }
            },
            // Missing albums: how many you have, the bar, and the ones the library lacks.
            Scene("discover_missing") {
                Column(Modifier.padding(vertical = Space.Page)) {
                    val albums = listOf(app.siansa.net.DeezerAlbum(1, "Obsidian", "2022-04-22", "album", null, null), app.siansa.net.DeezerAlbum(2, "5G", "2021-03-12", "ep", null, null))
                    app.siansa.ui.MissingAlbumsList("Northlane", app.siansa.mix.MissingAlbums(2, 4, albums)) { a ->
                        app.siansa.ui.AlbumRow(null, a.title, "${app.siansa.mix.DiscoverAlbums.kindWord(a.kind)} · ${app.siansa.mix.DiscoverAlbums.year(a.released)}", onOpen = {}) { app.siansa.ui.PreviewPill("Preview", on = false) {} }
                    }
                }
            },
            // Discover without Siansa Beats (issue #1610): it's worked out there.
            // The static bar (issues #1612, #1620): on Search, halfway through the swipe, on Discover, and without Discover.
            Scene("search_bar") {
                Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                    app.siansa.ui.SearchBox("", {}, active = false, onDiscover = {})
                    app.siansa.ui.SearchBox("", {}, active = false, onDiscover = {}, progress = { 0.5f })
                    app.siansa.ui.SearchBox("", {}, active = false, onDiscover = {}, progress = { 1f })
                    app.siansa.ui.SearchBox("", {}, active = false)
                }
            },
            Scene("discover_needs_beats") {
                Column(Modifier.padding(vertical = Space.Page)) { app.siansa.ui.DiscoverNeedsBeats {} }
            },
            // A custom card's page: albums picked by hand, rules as sentences with a group, and what's said under them.
            Scene("card_builder") {
                val picks = listOf(
                    app.siansa.mix.CardPick("1", "Radio Los Santos", "Various artists", "sea"),
                    app.siansa.mix.CardPick("2", "The Longest Album Name Anybody Ever Gave a Record, Remastered", "An artist with a long name as well", "sea"),
                )
                val card = app.siansa.mix.PinnedCard("c1", "Sunday albums", contents = app.siansa.mix.CardContents.ALBUMS, picks = picks,
                    rules = listOf(CardRule(RuleField.GENRE, RuleOp.IS, "Jazz, Soul, Rhythm and Blues, Downtempo"), CardRule(RuleField.PLAYED, RuleOp.NOT_WITHIN, "30")),
                    groups = listOf(app.siansa.mix.RuleGroup(listOf(CardRule(RuleField.STARS, RuleOp.AT_LEAST, "4"), CardRule(RuleField.FAVOURITE, RuleOp.YES)))))
                Column(Modifier.padding(horizontal = Space.Page, vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides PRETEND_COVERS) { app.siansa.ui.PicksBox(card, {}) { emptyList() } }
                    app.siansa.ui.RulesPart(card, app.siansa.mix.CardCount(40, 2, 118), {})
                }
            },
            Scene("card_rule") {
                val choices = app.siansa.ui.RuleChoices(labels = listOf("Ninja Tune", "Warp", "Hospital Records"))
                app.siansa.ui.RuleEditor(CardRule(RuleField.LABEL, RuleOp.CONTAINS, "Ninja Tune"), choices, "38 albums · 52 without", onChange = {}) {}
            },
            Scene("card_rule_picker") {
                val choices = app.siansa.ui.RuleChoices(genres = listOf("Jazz", "Acid Jazz"), fileTypes = listOf("flac"), playlists = listOf("p" to "Jazz nights"))
                app.siansa.ui.RulePicker(app.siansa.mix.CardContents.SONGS, choices, onClose = {}) {}
            },
            Scene("card_rule_found") {
                val choices = app.siansa.ui.RuleChoices(genres = listOf("Jazz", "Acid Jazz"), playlists = listOf("p" to "Jazz nights"))
                app.siansa.ui.RulePicker(app.siansa.mix.CardContents.SONGS, choices, first = "jazz", onClose = {}) {}
            },
            // Every other piece of the glass look, as the gallery shows them: the top bar with a name too long for it,
            // the search box, chips, rows, the dialog, messages, the empty page and the loading shapes.
            Scene("glass_gallery") {
                Column(Modifier.padding(Space.Page)) { app.siansa.ui.GlassType { app.siansa.ui.GlassGalleryControls() } }
            },
            Scene("glass_gallery_states") {
                Column(Modifier.padding(Space.Page)) { app.siansa.ui.GlassType { app.siansa.ui.GlassGalleryStates() } }
            },
            // The wash at the top of a page with no picture (the Design lab's Page tops): from a red cover and from the
            // amber accent, with a title and glass pills on it; and now playing's Glow and Gradient backgrounds at
            // three strengths, from a cover of three colours and from a grey one.
            Scene("page_top_wash") {
                val surface = MaterialTheme.colorScheme.surface
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    listOf(Color(0xFF8C121E), Color(0xFFFFB547)).forEach { colour ->
                        Box(Modifier.fillMaxWidth().height(220.dp).background(surface)) {
                            app.siansa.ui.PageTopWashDrawn(colour, surface)
                            Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                                Text("Your Library", style = app.siansa.ui.TextStyles.Headline, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                                    app.siansa.ui.LibraryPill("Playlists", active = false) {}
                                    app.siansa.ui.LibraryPill("Music", active = true) {}
                                }
                            }
                        }
                    }
                    val colourful = app.siansa.ui.CoverTones(Color(0xFF2F8C96), Color(0xFF6A6078), listOf(Color(0xFFC8506A), Color(0xFFE0A560)))
                    val grey = app.siansa.ui.CoverTones(Color(0xFF8A8A8A), Color(0xFF8A8A8A), listOf(Color(0xFFD0D0D0), Color(0xFF404040)))
                    listOf(app.siansa.data.PlayingBackground.GLOW, app.siansa.data.PlayingBackground.AURA, app.siansa.data.PlayingBackground.GRADIENT).forEach { style ->
                        listOf(colourful, grey).forEach { tones ->
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                                listOf(0f, 0.5f, 1f).forEach { amount ->
                                    Box(Modifier.weight(1f).height(72.dp), contentAlignment = Alignment.Center) {
                                        app.siansa.ui.PlayingBackdrop(null, tones.main, style, amount, tones = tones)
                                        Text("Words on it", color = Color.White, style = app.siansa.ui.TextStyles.Detail)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            // The glass look's pieces (docs/glass/rules.md) in Siansa's own look and at both ends of the Design lab's
            // sliders, with Play in each of its styles: a long name, the second button and Play. Nothing is blurred here (no picture, and no blur
            // off a phone), so the panes show their tint.
            Scene("glass_pieces") {
                Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
                    listOf(
                        app.siansa.data.GlassLook.Default,
                        app.siansa.data.GlassLook(blur = 0, strength = 0, corner = 0, edge = 0, play = 0, playStyle = app.siansa.data.PlayStyle.GLASS),
                        app.siansa.data.GlassLook(blur = 100, strength = 100, corner = 100, edge = 100, play = 100, playStyle = app.siansa.data.PlayStyle.SOLID),
                    ).forEach { look ->
                        CompositionLocalProvider(app.siansa.ui.LocalGlassLook provides look) {
                            app.siansa.ui.GlassType {
                                app.siansa.ui.GlassPane(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                                        Text("Neo-Classical Downtempo With Field Recordings, Volume Two", style = app.siansa.ui.TextStyles.Title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                        Text("Ólafur Arnalds · Скрябин · Μίκης Θεοδωράκης", style = app.siansa.ui.TextStyles.Detail, color = app.siansa.ui.glassSecondLine, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            app.siansa.ui.GlassButton("Shuffle", Icons.Rounded.Shuffle) {}
                                            app.siansa.ui.GlassPlay(playing = false, description = "Play") {}
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
        )
    }
}

/** The settings' boxes on the page of each of [choices]. */
@Composable
private fun ThemeBoxesScene(vararg choices: app.siansa.ui.ThemeChoice) = Column {
    choices.forEach { choice ->
        app.siansa.ui.SiansaTheme(choice) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(Space.Page)) {
                SettingsGroup("Boxes", tag = "boxes-${choice.boxLight}") {
                    app.siansa.ui.SliderRow("Brightness", choice.boxLight, 0..10, "boxLight${choice.boxLight}", hint = "How far the boxes stand out from the background.", label = { app.siansa.ui.boxLightLabel(it) }) {}
                    app.siansa.ui.PickOne("Strength", choice.text, app.siansa.ui.TextStrength.entries, "text${choice.boxLight}", { it.label }) {}
                }
            }
        }
    }
}

/** Discover's scenes: four of your artists, and seven artists like the first (one more than the map holds). */
private fun discoverScene(): Pair<List<app.siansa.ui.Discover.Seed>, List<app.siansa.mix.SuggestedArtist>> {
    val seeds = listOf(
        app.siansa.ui.Discover.Seed("Viagra Boys", 96, 7), app.siansa.ui.Discover.Seed("Fred again..", 42, 3),
        app.siansa.ui.Discover.Seed("The Unbelievably Long Named Orchestra", 12, 2), app.siansa.ui.Discover.Seed("Northlane", 0, 1),
    )
    fun like(name: String, vararg because: String) = app.siansa.mix.SuggestedArtist(name, "", albums = 6, fans = 21_000, because = because.toList())
    val around = listOf(
        like("Royal Blood", "Viagra Boys", "Northlane", "Fred again.."), like("Test Icicles", "Viagra Boys"), like("Peter Bjorn and John and Friends", "Viagra Boys", "Northlane"),
        like("Grenadiers", "Viagra Boys"), like("B-Movie", "Viagra Boys"), like("Mickey Kojak", "Viagra Boys"), like("Seventh One", "Viagra Boys"),
    )
    return seeds to around
}

/** A large library's database, every part of it with something in it. */
private fun databaseScene() = app.siansa.data.DatabaseSize(
    65_000_000,
    mapOf(
        app.siansa.data.DatabasePart.MUSIC to 26_000_000, app.siansa.data.DatabasePart.LISTS to 27_000_000, app.siansa.data.DatabasePart.ARTISTS to 4_000_000,
        app.siansa.data.DatabasePart.DOWNLOADS to 2_000_000, app.siansa.data.DatabasePart.PLAYS to 6_000_000,
    ),
)

/** Siansa Beats' mix settings for the scenes: every setting it has, For now tuned to 3 mixes, Made for you off, two genres left out. */
private fun mixSettingsScene(): app.siansa.net.BeatsMixSettings.Settings {
    fun on(name: String, v: Boolean = true) = app.siansa.net.BeatsMixSettings.Setting(name, app.siansa.net.BeatsMixSettings.Kind.ON, name, 0, 0, app.siansa.net.BeatsMixSettings.Value(on = v))
    fun number(name: String, low: Int, high: Int, default: Int) = app.siansa.net.BeatsMixSettings.Setting(name, app.siansa.net.BeatsMixSettings.Kind.NUMBER, name, low, high, app.siansa.net.BeatsMixSettings.Value(number = default))
    fun words(name: String) = app.siansa.net.BeatsMixSettings.Setting(name, app.siansa.net.BeatsMixSettings.Kind.WORDS, name, 0, 0, app.siansa.net.BeatsMixSettings.Value())
    val settings = listOf(
        on("now"), number("now_count", 1, 6, 4), on("daily"), number("daily_count", 1, 8, 5), on("repeat"), on("rediscover"), on("new"),
        on("together", false), number("together_count", 1, 20, 6), number("size", 10, 100, 40), number("familiar", 0, 100, 40),
        number("per_artist", 1, 5, 2), number("fresh_days", 0, 180, 45), words("leave_genres"), words("leave_artists"),
        on("time_of_day"), on("weekend_apart"), on("daylight"), on("season"), on("skips"), number("half_life", 14, 730, 120),
        number("repeat_days", 7, 90, 30), number("forgotten_days", 30, 730, 180), on("ai_names"),
        // How often new mixes come: as it comes, at each part of the day.
        number("renew_hours", 0, 168, 0), on("renew_listening", false),
    )
    val values = settings.associate { it.name to it.default } + mapOf(
        "now_count" to app.siansa.net.BeatsMixSettings.Value(number = 3), "daily" to app.siansa.net.BeatsMixSettings.Value(on = false),
        "leave_genres" to app.siansa.net.BeatsMixSettings.Value(words = listOf("Christmas", "Neo-Classical Downtempo With Field Recordings")),
    )
    return app.siansa.net.BeatsMixSettings.Settings("max", settings, values, 7)
}

/** The colours of these covers as the phone has read them: a scene has no server to read them from. */
private fun coversRead(covers: Map<String, Color>) = covers.forEach { (id, c) -> app.siansa.ui.CoverToneStore.put(id, app.siansa.ui.CoverTones(c, c)) }

private val BEATS_LARGE = listOf(app.siansa.data.HomeLook.BANNER, app.siansa.data.HomeLook.CAROUSEL)
private val BEATS_SMALL = listOf(app.siansa.data.HomeLook.TILES, app.siansa.data.HomeLook.GRID, app.siansa.data.HomeLook.LIST)

/**
 * What Siansa Beats sends: a group's artists in discs, one in the middle and one in each corner, in shades of [colour] on a
 * plain grey. The app sets them on the card's own colour, none of the grey with them, and writes the name.
 */
@androidx.compose.runtime.Composable
private fun BeatsDiscsCover(colour: Color, modifier: Modifier) = Box(modifier.background(Color(0xFF606060)).drawBehind {
    fun disc(x: Float, y: Float, wide: Float, shade: Float) =
        drawCircle(androidx.compose.ui.graphics.lerp(colour, Color.White, shade), size.width * wide / 2, androidx.compose.ui.geometry.Offset(size.width * x, size.width * y))
    for ((x, y) in listOf(0.095f to 0.215f, 0.905f to 0.215f, 0.095f to 0.80f, 0.905f to 0.80f)) disc(x, y, 0.40f, 0.15f)
    disc(0.5f, 0.5f, 0.60f, 0.35f)
})

/** Siansa Beats' covers for made-up mixes in the card types that show them, names where [names] says, in [colours]. */
@androidx.compose.runtime.Composable
private fun BeatsCoversScene(names: app.siansa.data.CardNames, colours: app.siansa.data.PictureColours, looks: List<app.siansa.data.HomeLook>) {
    val mixes = listOf(
        Triple("Monday Darkroom Rollers", "Rolling breaks and weighty sub bass", Color(0xFF006B87)), Triple("On repeat", "Your last 30 days", Color(0xFFC21400)),
        Triple("Kickdrum Freeway Relay", "Relentless bass", Color(0xFF8C5040)), Triple("夜の音楽", "Hushed and late", Color(0xFF4C5AA8)),
    )
    val items = mixes.mapIndexed { i, (name, line, _) ->
        app.siansa.ui.HomeItem("m$i", name, line, open = {}, play = {}, mosaic = listOf("c$i"), own = app.siansa.net.BeatsCovers.idOf("api/mixes/cover/$i?user=max&v=1", named = i < 3))
    }
    items.forEachIndexed { i, item -> app.siansa.ui.CoverToneStore.put(item.own!!, app.siansa.ui.CoverTones(mixes[i].third, mixes[i].third)) }
    val draw: app.siansa.ui.CoverDraw = { id, _, modifier, shape, _ ->
        val i = id.orEmpty().substringAfter("cover/").take(1).toIntOrNull()
        BeatsDiscsCover(i?.let { mixes[it].third } ?: Color.DarkGray, modifier.clip(shape))
    }
    CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw, app.siansa.ui.LocalPictureStyle provides app.siansa.data.PictureStyle.BEATS,
        app.siansa.ui.LocalPictureColours provides colours,
        app.siansa.ui.LocalCardNames provides names, app.siansa.ui.LocalCrateNamesOnCover provides (names == app.siansa.data.CardNames.ON)) {
        Column {
            for (look in looks) {
                app.siansa.ui.HomeLookRow(look, "beats-${look.id}", look.label, items)
            }
        }
    }
}

/** The pictures on four mixes' own pages, each a page's cover in its page's shape. */
@androidx.compose.runtime.Composable
private fun MixPageCoversScene() {
    class Page(val name: String, val cover: String, val colour: Color, val on: Boolean = true, val letters: Boolean = true)
    val pages = listOf(
        Page("Neo-Classical Downtempo Undertow Orchestra", "flow-1", Color(0xFF8C5040)), Page("Unbelievably Melancholy Mornings", "daily-1", Color(0xFF1F6F78)),
        Page("Rediscover", "flow-2", Color(0xFFC21400), on = false), Page("夜の音楽", "flow-3", Color(0xFF4C5AA8), letters = false),
    )
    val own = pages.map { app.siansa.net.BeatsCovers.idOf("api/mixes/cover/${it.cover}?user=max&v=1", named = it.letters)!! }
    coversRead(own.zip(pages.map { it.colour }).toMap())
    val draw: app.siansa.ui.CoverDraw = { id, px, modifier, shape, filter ->
        if ("daily" in id.orEmpty()) PRETEND_COVERS("sea", px, modifier, shape, filter) else BeatsDiscsCover(pages[own.indexOf(id)].colour, modifier.clip(shape))
    }
    CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
            pages.forEachIndexed { i, page ->
                app.siansa.ui.MixPictures.note("page-$i", app.siansa.data.PictureStyle.BEATS, own[i], named = page.on)
                app.siansa.ui.MixPagePicture(app.siansa.data.Mix("page-$i", "beats-now", "2026-12-23", page.name, "", "", emptyList(), 0L, false),
                    Modifier.size(158.dp).clip(app.siansa.ui.glassCardShape))
            }
        }
    }
}

/** Mixes in Your Library: a group of artists, one with a long name, and one its pictures fill. */
@androidx.compose.runtime.Composable
private fun LibraryMixesScene() {
    class Listed(val name: String, val cover: String, val colour: Color)
    val mixes = listOf(Listed("Rediscover", "rediscover", Color(0xFF4C5AA8)), Listed("Neo-Classical Downtempo Undertow Orchestra", "flow-1", Color(0xFF8C5040)),
        Listed("Ballads From The Icehouse", "daily-1", Color(0xFF1F6F78)))
    val own = mixes.map { app.siansa.net.BeatsCovers.idOf("api/mixes/cover/${it.cover}?user=max&v=1", named = true)!! }
    coversRead(own.zip(mixes.map { it.colour }).toMap())
    val draw: app.siansa.ui.CoverDraw = { id, px, modifier, shape, filter ->
        if ("daily" in id.orEmpty()) PRETEND_COVERS("sea", px, modifier, shape, filter) else BeatsDiscsCover(mixes[own.indexOf(id).coerceAtLeast(0)].colour, modifier.clip(shape))
    }
    CompositionLocalProvider(app.siansa.ui.LocalCoverDraw provides draw) {
        Column {
            mixes.forEachIndexed { i, mix -> app.siansa.ui.LibraryMixForTest(mix.name, own[i], listOf("c$i"), grid = false) }
            Row(Modifier.padding(horizontal = Space.Small)) {
                mixes.forEachIndexed { i, mix -> Box(Modifier.weight(1f)) { app.siansa.ui.LibraryMixForTest(mix.name, own[i], listOf("c$i"), grid = true) } }
            }
        }
    }
}

/** Covers for scenes that show how a picture sits on its card: a sky, a horizon and a round sun, pale or deep. */
private val PRETEND_COVERS: app.siansa.ui.CoverDraw = { id, _, modifier, shape, filter ->
    val (sky, sun, land) = when (id) {
        "pale" -> Triple(Color(0xFFF6F4EE), Color(0xFFE2DCCB), Color(0xFFFFFFFF))
        "sea" -> Triple(Color(0xFF1F6F78), Color(0xFFE8D44D), Color(0xFF0B2B30))
        else -> Triple(Color(0xFFD6453A), Color(0xFFF2C14E), Color(0xFF3A1230))
    }
    Box(modifier.clip(shape).drawBehind {
        drawRect(sky, colorFilter = filter)
        drawCircle(sun, size.minDimension * 0.28f, androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.38f), colorFilter = filter)
        drawRect(land, androidx.compose.ui.geometry.Offset(0f, size.height * 0.62f), size.copy(height = size.height * 0.38f), colorFilter = filter)
    })
}

/** Your Sound as Siansa Beats would send it: five sides, one with a long name and long genres, one with nothing more known of it. */
internal val PRETEND_PORTAL: app.siansa.net.BeatsPortal.Portal = run {
    fun mix(id: String, name: String, vararg genres: String) =
        app.siansa.net.BeatsMixes.BeatsMix(id, name, "", false, genres.toList(), emptyList(), 0.5, listOf("s1"), 1, about = "Faster, darker, mostly new to you")
    fun side(n: Int, mix: app.siansa.net.BeatsMixes.BeatsMix, share: Double, at: Pair<Float, Float>, tempo: Double?, energy: Double?, said: String) =
        app.siansa.net.BeatsPortal.Side(mix.copy(id = "side-$n"), share, tempo, said, at.first, at.second, energy)
    app.siansa.net.BeatsPortal.Portal(
        app.siansa.net.BeatsPortal.Stretch.DAYS_90, 7614,
        sides = listOf(
            side(1, mix("", "Lively mix", "Drum n Bass", "UK Garage"), 0.53, 0.8f to 0.8f, 173.0, 0.62, "Weekday afternoons"),
            side(2, mix("", "Slow and unhurried ambient mornings", "Alternative Rock", "Experimental Electronic Soundscapes"), 0.18, 0.2f to 0.75f, 141.0, null, "Weekday mornings"),
            side(3, mix("", "Hushed mix", "Metalcore"), 0.18, 0.25f to 0.4f, 125.0, 0.36, ""),
            side(4, mix("", "Gentle mix", "Folk", "Celtic"), 0.07, 0.6f to 0.2f, null, null, "Weekend evenings"),
            side(5, mix("", "Shadowed mix"), 0.04, 0.9f to 0.35f, null, null, ""),
        ),
        heading = app.siansa.net.BeatsPortal.Heading("Faster, more energy, darker", 118.2 to 127.9, 0.4 to 0.62, 0.6 to 0.41, mix("next", "Next steps", "Deep House")),
        thenNow = emptyList(), forgotten = null, times = emptyList(),
        charts = listOf("Deep House" to 0.31, "Experimental Electronic Soundscapes" to 0.15)
            .map { (genre, share) -> app.siansa.net.BeatsPortal.Chart(genre, share, mix("chart", "$genre, your way", genre)) },
        dots = (0 until 48).map { n -> app.siansa.net.BeatsPortal.Dot(0.1f, 0.15f, n % 5, "s$n") }, all = 0.4f to 0.5f, lately = 0.7f to 0.3f, askedAt = 0L,
    )
}

private val TICKED_SONGS = listOf("Low Tide", "Saltwater Letters (Extended Night Mix, Remastered Unbelievably Long)", "Paper Boats")
    .mapIndexed { i, title -> app.siansa.data.Song("tick$i", title, artist = "Glass Harbour", album = "Low Tide", durationSec = 240 + i) }

/** What ticking looks like: how many, the marks beside a number's place and on a cover, and the bar of a page and of the queue. */
@androidx.compose.runtime.Composable
private fun SongTicksScene() {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        app.siansa.ui.TickHeading(2, onStop = {}, onAll = {})
        Row(Modifier.padding(horizontal = Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            for (on in listOf(true, false)) {
                app.siansa.ui.TickMark(on, overCover = false)
                Box(Modifier.background(Color(0xFF444444)).padding(Space.Small)) { app.siansa.ui.TickMark(on, overCover = true) }
            }
        }
        val next = Icons.AutoMirrored.Rounded.PlaylistPlay
        val page = listOf("Like" to Icons.Rounded.FavoriteBorder, "Queue" to Icons.AutoMirrored.Rounded.QueueMusic,
            "Playlist" to Icons.AutoMirrored.Rounded.PlaylistAdd, "More" to Icons.Rounded.MoreHoriz)
        val queue = listOf("Remove" to Icons.Rounded.RemoveCircleOutline, "Play next" to next, "Unlike" to Icons.Rounded.Favorite, "More" to Icons.Rounded.MoreHoriz)
        for (buttons in listOf(page, queue)) {
            Box(Modifier.padding(horizontal = Space.Medium)) {
                app.siansa.ui.TickButtons(
                    buttons.map { (label, icon) -> app.siansa.ui.TickButton(icon, label, label, tint = if (label == "Unlike") app.siansa.ui.HeartRed else null) {} },
                    Modifier.floatingBarSurface(0f, null),
                )
            }
        }
    }
}

/** A sonic fingerprint with everything known, for the screenshot tests. */
internal val PRETEND_FINGERPRINT = app.siansa.mix.FingerprintProfile(
    "2026-12-30", listOf("danceable" to 0.71, "happy" to 0.14, "party" to 0.25, "relaxed" to 0.16, "sad" to 0.46, "aggressive" to 0.81),
    listOf("rock", "alternative", "indie", "electronic", "alternative rock"), 115, "minor", List(50) { "s$it" },
)
