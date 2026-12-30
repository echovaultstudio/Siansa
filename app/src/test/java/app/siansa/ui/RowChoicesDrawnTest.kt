package app.siansa.ui

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.siansa.data.CardNames
import app.siansa.data.CrateSize
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
import app.siansa.data.PictureStyle
import app.siansa.data.Song
import app.siansa.mix.CardArtist
import app.siansa.mix.CardRow
import app.siansa.mix.ListenRange
import app.siansa.mix.RangeData
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.screenshots.PRETEND_PORTAL
import app.siansa.screenshots.memories
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * Every choice a row's cog offers does something to the row. Each kind of row is drawn in every card type the way Home
 * draws it ([RowChoices]), as it comes and with each choice its cog offers ([rowLines], [pictureChoices]) made, and the
 * pictures are compared: a choice that leaves the row as it was is one that doesn't work, or one the cog shouldn't offer.
 *
 * Found this way: On this day by Siansa Beats kept the covers it drew with the row's Pictures on Artists or Colour alone;
 * a carousel showed one cover with Pictures on Mosaic; and a row of round photos lost its names with Names on the picture.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application, as the screenshot tests have; one pixel a dp, as only whether two pictures differ matters.
@Config(sdk = [35], qualifiers = "w360dp-h2400dp-mdpi", application = Application::class)
class RowChoicesDrawnTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    /** The kinds of row Home has, by what their cards are made of and who fills them. */
    private enum class Kind(val of: RowOf) {
        MIXES(RowOf(HomeSection.MADE_FOR_YOU)), BEATS_MIXES(RowOf(HomeSection.MADE_FOR_YOU, beats = true)),
        ALBUMS(RowOf(HomeSection.RECENT)), ARTISTS(RowOf(HomeSection.ARTIST_RADIOS)), RADIOS(RowOf(HomeSection.RADIOS)),
        ON_THIS_DAY(RowOf(HomeSection.ON_THIS_DAY)), ON_THIS_DAY_BY_BEATS(RowOf(HomeSection.ON_THIS_DAY, beats = true)),
        SHORTCUTS(RowOf(HomeSection.QUICK)),
        // The Portal's parts, and the other rows of a few things or with a card of their own.
        HEADING(RowOf(HomeSection.PORTAL_HEADING, beats = true)), MAP(RowOf(HomeSection.PORTAL_MAP, beats = true)), SIDES(RowOf(HomeSection.PORTAL_SIDES, beats = true)),
        THEN(RowOf(HomeSection.PORTAL_THEN, beats = true)), TIMES(RowOf(HomeSection.PORTAL_TIMES, beats = true)), CHARTS(RowOf(HomeSection.PORTAL_CHARTS, beats = true)),
        TODAY(RowOf(HomeSection.TODAY)), LISTENING(RowOf(HomeSection.TIME_MACHINE)),
    }

    private data class Case(val kind: Kind, val row: CardRow)

    private var shown by mutableStateOf<Case?>(null)

    /** The covers the row on screen asked for. */
    private val asked = mutableListOf<String?>()

    // Eight covers: four that sit well together and four that don't, so Auto has both to choose between.
    private val tones = mapOf(
        "a" to 0xFFE8D44D, "b" to 0xFF1F6F78, "c" to 0xFFF2F2F3, "d" to 0xFFC2185B, "e" to 0xFF203F80, "f" to 0xFF24468A, "g" to 0xFF1E3A78, "h" to 0xFF284C92,
        "face1" to 0xFF7A5CFF, "face2" to 0xFFE07A3F, "face3" to 0xFF2FA36B,
    )
    private fun toneOf(id: String?): Color = tones[id]?.let { Color(it) } ?: Color(0xFF404040 or (id.hashCode().toLong() and 0xFFFFFF))

    /** A cover Siansa Beats drew: one its pictures fill, then one of a group of artists. */
    private fun drawnBy(i: Int) = "beats-cover:api/mixes/cover/2026-12-27-${if (i % 2 == 0) "daily" else "rediscover"}-$i?user=max&v=1&colour=none#named"

    private val covers = listOf("abcd", "efgh", "dcba", "fehg", "badc", "ghef", "cdab", "hgfe").map { set -> set.map { it.toString() } }
    private val mixes = covers.mapIndexed { i, c -> HomeItem("m$i", "Mix $i", "50 songs of this and that", c.first(), open = {}, play = {}, mosaic = c) }
    private val beatsMixes = covers.mapIndexed { i, c -> CrateRecord("r$i", "Beats mix $i", "Loud and quiet things", c, emptyList(), {}, own = drawnBy(i), onPlay = {}) }
    private val albums = covers.mapIndexed { i, c -> HomeItem("al$i", "Album $i", "Artist $i", c.first(), open = {}, play = {}, meta = "11 songs · 1997") }
    private val artists = covers.mapIndexed { i, c -> HomeItem("ar$i", "Artist $i radio", "With similar artists", c.first(), round = true, open = {}) }
    // As Home makes them: a name and its colours, nothing more.
    private val radios = (0..7).map { HomeItem("ra$it", "Radio $it", colors = tileColors("radio$it"), open = {}) }
    private val shortcuts = covers.mapIndexed { i, c ->
        when (i % 3) {
            0 -> GridTile("q$i", "Mix $i", c.first(), onClick = {}, subtitle = "Mix", covers = c, play = {})
            1 -> GridTile("q$i", "Album $i", c.first(), onClick = {}, subtitle = "Album", play = {})
            else -> GridTile("q$i", "Liked $i", null, tileColors("q$i"), Icons.Rounded.Favorite, onClick = {}, subtitle = "Page")
        }
    }

    private val mapSongs = listOf("a", "b", "c").map { Song("s$it", "Song $it", artist = "Artist $it", coverArt = it) }
    private val listening = TimeCard("2026-12-23", emptyList(), ranges = listOf(RangeData(ListenRange.MONTH.id,
        TimeCardList("top", "Top songs", "", "Last 30 days", listOf("sa", "sb", "sc"), listOf(9, 5, 3), listOf("a"), year = 2026),
        listOf("face1", "face2", "face3").map { CardArtist("Artist $it", 9, it, it) }, emptyList())))
    private val listeningActions = ListeningActions({ mapSongs }, { _, _, _ -> }, {}, {}, {})

    /** On this day's cards for [pictures], each artist's photo a picture of its own. */
    private fun memoryCards(pictures: PictureStyle, beats: Boolean) =
        memories(pictures, kinds = OnThisDay.KINDS, beats = beats).mapIndexed { i, card -> if (card.round) card.copy(coverArt = "face${i % 3 + 1}") else card }

    /** [case]'s row as Home draws it: what its cog sets, then the row as its section of Home has it. */
    @Composable private fun Row(case: Case) {
        val row = case.row
        RowChoices(row, PictureColours.COVERS) {
            Column {
                when (case.kind) {
                    Kind.MIXES -> HomeLookRow(row.look, "row", "Made for you", mixes, play = {})
                    Kind.BEATS_MIXES -> BeatsMixCards("row", "Made for you", beatsMixes, row.look) {}
                    Kind.ALBUMS -> HomeLookRow(row.look, "row", "Recently played", albums, play = {})
                    Kind.ARTISTS -> HomeLookRow(row.look, "row", "Artist radios", artists)
                    Kind.RADIOS -> HomeLookRow(row.look, "row", "Radios", radios)
                    Kind.ON_THIS_DAY -> MemoryCards("On this day", memoryCards(row.picture, beats = false), row, beats = false)
                    Kind.ON_THIS_DAY_BY_BEATS -> MemoryCards("On this day", memoryCards(row.picture, beats = true), row, beats = true)
                    Kind.SHORTCUTS -> if (row.look != HomeLook.GRID) HomeLookRow(row.look, "quick", "Shortcuts", shortcuts.map { it.asItem() }) else QuickShortcuts(shortcuts.take(row.gridSize))
                    Kind.HEADING -> if (row.layout(case.kind.of.section) == LookVariant.OWN) HeadingCard("Where you're heading", PRETEND_PORTAL.heading!!, beatsMixes[0], pin = null)
                        else BeatsMixCards("row", "Where you're heading", beatsMixes.take(1), row.look) {}
                    Kind.MAP -> if (row.layout(case.kind.of.section) == LookVariant.OWN) SoundMap("Your sound map", PRETEND_PORTAL, pin = null, PRETEND_PORTAL.sides.indices.map { beatsMixes[it] }, PRETEND_PORTAL.sides.map { mapSongs }) {}
                        else BeatsMixCards("row", "Your sound map", beatsMixes.take(5), row.look) {}
                    Kind.SIDES, Kind.CHARTS -> BeatsMixCards("row", "Your sides", beatsMixes.take(5), row.look) {}
                    Kind.TIMES -> BeatsMixCards("row", "Forgotten favourites", beatsMixes.take(4), row.look) {}
                    Kind.THEN -> BeatsMixCards("row", "Then and now", beatsMixes.take(2), row.look) {}
                    Kind.TODAY -> HomeLookRow(row.look, "today", "Today's mix", mixes.take(1), play = {})
                    Kind.LISTENING -> if (row.layout(case.kind.of.section) == LookVariant.OWN) ListeningCard(listening, ListenRange.MONTH, listeningActions)
                        else HomeLookRow(row.look, "time-machine", "Your listening", listeningItems(listening, ListenRange.MONTH, {}, {}, {}))
                }
            }
        }
    }

    private fun start() {
        (tones.keys + beatsMixes.mapNotNull { it.own }).forEach { CoverToneStore.put(it, CoverTones(toneOf(it), toneOf(it))) }
        compose.setContent {
            SiansaTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    // No server to ask: a cover is its colour going down into black, in black and white where its row says so.
                    val cover: CoverDraw = { id, _, modifier, shape, filter ->
                        asked += id
                        val tone = toneOf(id)
                        val seen = pictureFilter(filter)
                        Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(tone, Color.Black)), colorFilter = seen) })
                    }
                    CompositionLocalProvider(LocalCoverDraw provides cover) {
                        Box(Modifier.fillMaxWidth().testTag(SHOT)) { shown?.let { key(it) { Row(it) } } }
                    }
                }
            }
        }
    }

    private val pictures = HashMap<Case, File>()

    /** The picture of [case], drawn once. */
    private fun picture(case: Case): File = pictures.getOrPut(case) {
        asked.clear()
        shown = case
        compose.waitForIdle()
        File(folder.root, "${pictures.size}.png").also { compose.onNodeWithTag(SHOT).captureRoboImage(it.path, RoborazziOptions(taskType = RoborazziTaskType.Record)) }
    }

    /** Whether two rows look different to the eye: more than a handful of pixels clearly apart, not a shade's rounding. */
    private fun differ(a: Case, b: Case): Boolean {
        val one = picture(a)
        val other = picture(b)
        if (one.readBytes().contentEquals(other.readBytes())) return false
        val x = BitmapFactory.decodeFile(one.path)
        val y = BitmapFactory.decodeFile(other.path)
        if (x.width != y.width || x.height != y.height) return true
        var apart = 0
        for (i in 0 until x.width) for (j in 0 until x.height) {
            val p = x.getPixel(i, j)
            val q = y.getPixel(i, j)
            if (p != q && maxOf(abs(android.graphics.Color.red(p) - android.graphics.Color.red(q)), abs(android.graphics.Color.green(p) - android.graphics.Color.green(q)),
                    abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(q))) > CLEARLY) apart++
        }
        return apart > A_HANDFUL
    }

    /** The choices of [kind]'s cog as [look] that leave its row as it was. */
    private fun idle(kind: Kind, look: HomeLook): List<String> {
        val of = kind.of
        val idle = mutableListOf<String>()
        val layouts = layoutChoices(of, look).ifEmpty { listOf(null) }
        // Each layout is a row of its own, where the cog lets one be chosen and there's a picture to lay out.
        if (rowLines(of, CardRow(look, layouts.first())).layout == null) for ((i, a) in layouts.withIndex()) for (b in layouts.drop(i + 1)) {
            val noPicture = kind == Kind.RADIOS && setOf(a, b) == setOf(LookVariant.TWO, LookVariant.INSET)
            if (!noPicture && !differ(Case(kind, CardRow(look, a)), Case(kind, CardRow(look, b)))) idle += "$kind $look: layouts $a and $b"
        }
        for (layout in layouts) {
            val styles = pictureChoices(of, CardRow(look, layout)).ifEmpty { listOf(PictureStyle.AUTO) }
            // Each of its Pictures is a picture of its own. Where a card's picture goes out into the card, Auto is one cover.
            for ((i, a) in styles.withIndex()) for (b in styles.drop(i + 1)) {
                val oneCover = look in INTO_ITS_CARD && setOf(a, b) == setOf(PictureStyle.AUTO, PictureStyle.COVER)
                if (!oneCover && !differ(Case(kind, CardRow(look, layout, picture = a)), Case(kind, CardRow(look, layout, picture = b)))) idle += "$kind $look $layout: pictures $a and $b"
            }
            for (style in styles) {
                val base = CardRow(look, layout, picture = style)
                val lines = rowLines(of, base)
                val at = "$kind $look $layout with $style"
                fun offered(line: String, fixed: String?, chosen: CardRow, from: CardRow = base) {
                    if (fixed == null && !differ(Case(kind, chosen), Case(kind, from))) idle += "$at: $line"
                }
                if (style == styles.first()) {
                    offered("title off", lines.title, base.copy(title = false))
                    offered("descriptions off", lines.descriptions, base.copy(lines = false))
                    if (look == HomeLook.TILES) offered("small tiles", lines.layout, base.copy(size = CrateSize.SMALL))
                    if (look == HomeLook.COVER_GRID) offered("a grid of 2×2", lines.amount, base.copy(columns = 2, rows = 2))
                    if (look == HomeLook.GRID) offered("one row", lines.amount, base.copy(gridSize = 2))
                }
                offered("black and white", lines.blackWhite, base.copy(blackWhite = true))
                // Colour alone has no None to choose: its cards would be left with nothing, so one saved that way is drawn in its colour.
                val bare = style == PictureStyle.PLAIN
                // Your listening's own card has a colour always, and no None either.
                if (kind == Kind.LISTENING && layout == LookVariant.OWN) {
                    if (RowColour.NONE in rowColours(of, base)) idle += "$at: colour None"
                } else if (bare) {
                    if (RowColour.NONE in rowColours(of, base)) idle += "$at: None offered, which leaves nothing on the cards"
                    if (differ(Case(kind, base.withColour(PictureColours.NONE)), Case(kind, base.withColour(PictureColours.COVERS)))) idle += "$at: colour None leaves the cards without their colour"
                } else offered("colour None", lines.colour, base.withColour(PictureColours.NONE))
                // Glow where the cog offers it, and only there the same as From the cover: none that works is left out.
                if (lines.colour == null) for (names in CardNames.forPicture(style.shown(of.beats))) {
                    val named = base.copy(names = names)
                    if (rowLines(of, named).colour != null) continue
                    val glows = differ(Case(kind, named.withColour(PictureColours.GLOW)), Case(kind, named))
                    // Shortcuts are offered it always, for the ones without a cover, wherever in the row those are.
                    if (glows != glowShows(of, named) && (glows || kind != Kind.SHORTCUTS)) idle += "$at, names $names: Glow ${if (glows) "left out, though it shows" else "offered, though it's as From the cover"}"
                }
                // Black and white where the cards have no colour, too.
                if (!bare) base.withColour(PictureColours.NONE).let { none -> offered("black and white with colour None", lines.blackWhite, none.copy(blackWhite = true), none) }
                if (lines.names == null) {
                    val places = CardNames.forPicture(style.shown(of.beats))
                    // Auto is one of the other two, so two different rows is all there can be.
                    if (places.drop(1).none { differ(Case(kind, base.copy(names = places.first())), Case(kind, base.copy(names = it))) }) idle += "$at: names $places"
                    val on = base.copy(names = CardNames.ON)
                    if (!bare && rowLines(of, on).colour == null && !differ(Case(kind, on.withColour(PictureColours.NONE)), Case(kind, on))) idle += "$at, names on the picture: colour None"
                }
            }
        }
        return idle
    }

    @Test fun everyChoiceACogOffersChangesItsRow() {
        start()
        nothingIdle(Kind.entries.filter { it < Kind.HEADING })
    }

    /** The same for the Portal's cards, Today's mix and Your listening: a row of one or two things has fewer choices that do anything. */
    @Test fun everyChoiceThePortalsCogsOfferChangesTheirRow() {
        start()
        nothingIdle(listOf(Kind.HEADING, Kind.MAP, Kind.SIDES, Kind.THEN))
    }

    @Test fun everyChoiceTheOtherSmallRowsCogsOfferChangesTheirRow() {
        start()
        nothingIdle(listOf(Kind.TIMES, Kind.TODAY, Kind.LISTENING))
    }

    private fun nothingIdle(kinds: List<Kind>) {
        val idle = kinds.flatMap { kind ->
            val types = cardTypes(kind.of)
            // Each card type it's offered draws the row another way.
            val alike = types.flatMapIndexed { i, a -> types.drop(i + 1).filter { b -> !differ(Case(kind, CardRow(a)), Case(kind, CardRow(b))) }.map { b -> "$kind: card types $a and $b" } }
            alike + types.flatMap { look -> idle(kind, look) }
        }
        assertEquals("choices that change nothing, of ${pictures.size} rows drawn", "", idle.joinToString("\n"))
    }

    /** The covers [kind]'s row asks for as [look], with its Pictures on [style]. */
    private fun askedFor(kind: Kind, look: HomeLook, style: PictureStyle): Set<String> {
        picture(Case(kind, CardRow(look, picture = style)))
        return asked.filterNotNull().toSet()
    }

    /** On this day by Siansa Beats comes with the covers it drew, and its row's own two Pictures take their place: its artists' photos, or none. */
    @Test fun onThisDayBySiansaBeatsShowsThePicturesItsRowChose() {
        start()
        for (look in HomeLook.OFFERED) {
            val drawn = askedFor(Kind.ON_THIS_DAY_BY_BEATS, look, PictureStyle.AUTO)
            assertTrue("$look: ${drawn}", drawn.isNotEmpty() && drawn.all { it.startsWith("beats-cover:") })
            assertEquals("$look", emptySet<String>(), askedFor(Kind.ON_THIS_DAY_BY_BEATS, look, PictureStyle.PLAIN))
            val faces = askedFor(Kind.ON_THIS_DAY_BY_BEATS, look, PictureStyle.ARTISTS)
            assertTrue("$look: $faces", faces.isNotEmpty() && faces.all { it.startsWith("face") })
            // The phone's own shows the same for those two.
            assertEquals("$look", emptySet<String>(), askedFor(Kind.ON_THIS_DAY, look, PictureStyle.PLAIN))
            assertEquals("$look", faces, askedFor(Kind.ON_THIS_DAY, look, PictureStyle.ARTISTS))
        }
    }

    /** A mix in a carousel has its four covers with Pictures on Mosaic, as its tile has. */
    @Test fun aCarouselShowsAMixsFourCovers() {
        start()
        assertTrue(askedFor(Kind.MIXES, HomeLook.CAROUSEL, PictureStyle.MOSAIC).containsAll(listOf("a", "b", "c", "d")))
        // And with One cover each mix's first alone.
        assertTrue(covers.map { it.first() }.containsAll(askedFor(Kind.MIXES, HomeLook.CAROUSEL, PictureStyle.COVER)))
    }

    private companion object {
        const val SHOT = "row"

        /** How far apart one of a pixel's colours is when it's clearly another, and how many such pixels are more than an edge's rounding. */
        const val CLEARLY = 10
        const val A_HANDFUL = 12

        /** The card types whose picture goes out into its card, or is seen small: there Auto is one cover ([plainStyle]). */
        val INTO_ITS_CARD = setOf(HomeLook.BANNER, HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE, HomeLook.LIST, HomeLook.GRID)
    }
}
