package app.siansa.screenshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
import app.siansa.data.PictureStyle
import app.siansa.mix.ArtistsFrom
import app.siansa.mix.CardArtist
import app.siansa.mix.CardRow
import app.siansa.mix.PinnedCard
import app.siansa.mix.TimeCardList
import app.siansa.mix.TimeListKind
import app.siansa.ui.CardRowSheet
import app.siansa.ui.CoverDraw
import app.siansa.ui.CoverToneStore
import app.siansa.ui.CoverTones
import app.siansa.ui.HomeItem
import app.siansa.ui.HomeLookRow
import app.siansa.ui.LocalCoverDraw
import app.siansa.ui.LocalLookVariant
import app.siansa.ui.LocalPictureColours
import app.siansa.ui.LocalPictureStyle
import app.siansa.ui.OnThisDay
import app.siansa.ui.RowOf
import app.siansa.ui.BeatsPictures
import app.siansa.ui.MixTiles
import app.siansa.ui.PartPin
import app.siansa.ui.PartTitle
import app.siansa.ui.RowOwn
import app.siansa.ui.recordOf
import app.siansa.ui.RowSheet
import app.siansa.ui.Space
import app.siansa.ui.cameAs
import app.siansa.ui.LocalBlackWhite
import app.siansa.ui.pictureFilter

/*
 * What the scenes of Home's rows and their cogs have in common ([ScreenshotTest]): four covers, On this day's lists,
 * and a row drawn with what its cog sets.
 */

/** The id here of the cover Siansa Beats drew for one of On this day's lists. */
private fun drawnFor(kind: TimeListKind) = "beats-cover:api/mixes/cover/2026-11-27-memory-${kind.id}?user=max&v=1&colour=none#named"

/** Covers for scenes with no server to ask, by id: each its colour, going down into black. Siansa Beats' for On this day after them. */
private val COVERS = mapOf("a" to Color(0xFFE8D44D), "b" to Color(0xFF1F6F78), "c" to Color(0xFFF2F2F3), "d" to Color(0xFFC2185B)) +
    OnThisDay.KINDS.zip(listOf(Color(0xFF7A5CFF), Color(0xFFE07A3F), Color(0xFF2FA36B), Color(0xFFB9B9C2))).flatMap { (kind, c) -> drawnFor(kind).let { listOf(it to c, app.siansa.net.BeatsCovers.tiny(it) to c) } }

/** [content] with those covers, [scale] of life size where more has to fit one picture. */
@Composable
internal fun WithCovers(scale: Float = 1f, content: @Composable () -> Unit) {
    COVERS.forEach { (id, c) -> CoverToneStore.put(id, CoverTones(c, c)) }
    val draw: CoverDraw = { id, _, modifier, shape, filter ->
        val c = COVERS[id] ?: Color.DarkGray
        val seen = pictureFilter(filter)
        Box(modifier.clip(shape).drawBehind { drawRect(Brush.linearGradient(listOf(c, Color.Black)), colorFilter = seen) })
    }
    val density = LocalDensity.current
    CompositionLocalProvider(LocalCoverDraw provides draw, LocalDensity provides Density(density.density * scale, density.fontScale), content = content)
}

/** A row of Home as its cog has it; what Siansa Beats drew covers for ([HomeItem.own]) comes with them. */
@Composable
internal fun RowScene(title: String, items: List<HomeItem>, row: CardRow, play: (() -> Unit)? = {}) {
    CompositionLocalProvider(LocalPictureStyle provides row.picture, LocalLookVariant provides row.variant, LocalPictureColours provides (row.ownColour ?: PictureColours.COVERS), LocalBlackWhite provides row.blackWhite) {
        BeatsPictures(drawn = items.any { it.own != null }) { HomeLookRow(row.look, title, title, items, play = play) }
    }
}

/** On this day's lists, the day's with [covers] and who's on it, as its row has them with [pictures]; [beats]: Siansa Beats made them. */
internal fun memories(pictures: PictureStyle = PictureStyle.AUTO, covers: List<String> = listOf("a", "d", "b", "c"), kinds: List<TimeListKind> = listOf(TimeListKind.DAY, TimeListKind.YEAR_AGO, TimeListKind.LAST_YEAR), beats: Boolean = false): List<HomeItem> {
    val artists = listOf("Deftones", "Moderat", "Christy Moore").mapIndexed { i, name -> CardArtist(name, 10 - i, "ar$i", coverArt = listOf("a", "d", "b")[i]) }
    return kinds.mapIndexed { i, kind ->
        // Each card's own most played first.
        val own = covers.drop(i % covers.size) + covers.take(i % covers.size)
        val faces = if (pictures == PictureStyle.ARTISTS) artists.drop(i % 3) + artists.take(i % 3) else artists
        val list = when (kind) {
            TimeListKind.DAY -> TimeCardList(kind.id, "This day last year", "27 NOV", "27 November 2025", songs(12), covers = own, year = 2025, month = 11, artists = faces)
            TimeListKind.YEAR_AGO -> TimeCardList(kind.id, "This time last year", "NOV 2025", "November 2025", songs(50), covers = own, year = 2025, month = 11, artists = faces)
            TimeListKind.LAST_MONTH -> TimeCardList(kind.id, "Last month", "OCT", "October 2026", songs(50), covers = own, year = 2026, month = 10, artists = faces)
            else -> TimeCardList(kind.id, "Your 2025", "2025", "2025", songs(50), covers = own, year = 2025, artists = faces)
        }
        OnThisDay.item(if (beats) list.copy(cover = drawnFor(kind)) else list, pictures, seen = false, open = {}, play = {}, locale = java.util.Locale.UK)
    }
}

/** On this day as Siansa Beats makes it, each list with the cover it drew, as [looks]; with [portal], as the Portal's tiles under them. */
@Composable
internal fun BeatsMemoriesScene(looks: List<HomeLook>, scale: Float, portal: Boolean = false) = WithCovers(scale) {
    val lists = memories(kinds = OnThisDay.KINDS, beats = true)
    Column {
        for (look in looks) RowScene(look.label, lists, CardRow(look))
        if (portal) {
            PartTitle("On this day", PartPin(true, "on_this_day") {})
            MixTiles(lists.map(::recordOf))
        }
    }
}

private fun songs(n: Int) = (1..n).map { "s$it" }

/** One card type for rows of every kind: albums, radios (no picture), artists (round) and a book partly read, with long names. */
@Composable
internal fun AnyRowScene(look: HomeLook, scale: Float) = WithCovers(scale) {
    val albums = listOf("Around the Fur" to "Deftones", "An Extraordinarily Long Album Name (Deluxe Edition)" to "Neo-Classical Downtempo Orchestra", "III" to "Moderat")
        .mapIndexed { i, (name, artist) -> HomeItem("al$i", name, artist, listOf("d", "a", "b")[i], open = {}, play = {}, meta = "11 songs · 1997") }
    val radios = listOf("Chill" to (Color(0xFF3FA39A) to Color(0xFF1C3A40)), "Melancholy" to (Color(0xFF4A5A78) to Color(0xFF232B3D)), "Workout" to (Color(0xFFC62828) to Color(0xFF4A0E0E)))
        .map { (name, colours) -> HomeItem(name, name, "Always playing", colors = colours, open = {}) }
    val artists = listOf("Björk radio" to "With similar artists", "Loathe radio" to "Not played for 8 months").mapIndexed { i, (name, line) -> HomeItem("ar$i", name, line, listOf("c", "b")[i], round = true, open = {}) }
    val books = listOf(HomeItem("bk", "The Left Hand of Darkness", "Ursula K. Le Guin", "b", open = {}, play = {}, meta = "6 h left", progress = 0.4f), HomeItem("bk2", "Piranesi", "Susanna Clarke", "c", open = {}, play = {}, meta = "New"))
    Column {
        RowScene("Recently added", albums, CardRow(look))
        RowScene("Radios", radios, CardRow(look), play = null)
        RowScene("Artist radios", artists, CardRow(look), play = null)
        RowScene("Your books", books, CardRow(look))
    }
}

/**
 * Colour None, where a card has no colour of its cover's, on a page with a colour at its top: Shortcuts as the page's
 * boxes are, glass and then solid, their pictures filling their end or small on it (and small in each other Colour, on
 * the cover's light); names on their pictures, which go out into the page, a carousel's too; and a hero and stories
 * without a box (a wide card without one is in `on_this_day_layouts_wide`). The page's colour shows through the glass and under every name. With long names.
 */
@Composable
internal fun NoColourScene(scale: Float) = WithCovers(scale) {
    val top = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val albums = listOf("Around the Fur" to "Deftones", "An Extraordinarily Long Album Name (Deluxe Edition)" to "Neo-Classical Downtempo Orchestra", "III" to "Moderat", "White Pony" to "Deftones")
        .mapIndexed { i, (name, artist) -> HomeItem("al$i", name, artist, listOf("d", "a", "b", "c")[i], open = {}, play = {}, meta = "11 songs · 1997") }
    val none = CardRow(HomeLook.GRID).withColour(PictureColours.NONE)
    Column(Modifier.drawBehind { drawRect(Brush.verticalGradient(listOf(top.copy(alpha = 0.5f), top.copy(alpha = 0.12f)))) }) {
        RowScene("Shortcuts, None, on glass", albums, none)
        CompositionLocalProvider(app.siansa.ui.LocalGlassLook provides app.siansa.data.GlassLook(pills = app.siansa.data.PillStyle.SOLID)) {
            RowScene("Shortcuts, None, solid", albums.take(2), none)
        }
        RowScene("Small picture, None", albums, none.copy(variant = LookVariant.INSET))
        RowScene("Small picture, From the cover", albums, CardRow(HomeLook.GRID, LookVariant.INSET))
        RowScene("Small picture, Glow", albums, CardRow(HomeLook.GRID, LookVariant.INSET).withColour(PictureColours.GLOW))
        CompositionLocalProvider(app.siansa.ui.LocalCardNames provides app.siansa.data.CardNames.ON, app.siansa.ui.LocalCrateNamesOnCover provides true) {
            RowScene("Names on the picture, None", albums, none.copy(look = HomeLook.TILES))
            RowScene("Carousel, names on the picture, None", albums, none.copy(look = HomeLook.CAROUSEL))
        }
        RowScene("Hero, None", albums.take(1), none.copy(look = HomeLook.BANNER, variant = LookVariant.HERO))
        RowScene("Stories, None", albums, none.copy(look = HomeLook.STORIES))
    }
}

/**
 * A row's pictures in black and white: albums as they are and then without their colour, on every kind of card (a hero,
 * tiles, a list, shortcuts), round photos, and a mix's four covers. The cards keep their colour; with Colour None there's none left.
 */
@Composable
internal fun BlackWhiteScene(scale: Float) = WithCovers(scale) {
    val albums = listOf("Around the Fur" to "Deftones", "An Extraordinarily Long Album Name (Deluxe Edition)" to "Neo-Classical Downtempo Orchestra", "III" to "Moderat", "White Pony" to "Deftones")
        .mapIndexed { i, (name, artist) -> HomeItem("al$i", name, artist, listOf("d", "a", "b", "c")[i], open = {}, play = {}, meta = "11 songs · 1997") }
    val artists = listOf("Björk radio", "Loathe radio").mapIndexed { i, name -> HomeItem("ar$i", name, "With similar artists", listOf("a", "d")[i], round = true, open = {}) }
    val mixes = listOf(HomeItem("m", "Daily mix", "50 songs", "a", open = {}, mosaic = listOf("a", "b", "c", "d")))
    fun plain(look: HomeLook, variant: LookVariant? = null) = CardRow(look, variant, blackWhite = true)
    Column {
        RowScene("Tiles as they are", albums, CardRow(HomeLook.TILES))
        RowScene("Tiles", albums, plain(HomeLook.TILES))
        RowScene("Hero", albums.take(1), plain(HomeLook.BANNER, LookVariant.HERO))
        RowScene("Hero, None", albums.take(1), plain(HomeLook.BANNER, LookVariant.HERO).withColour(PictureColours.NONE))
        RowScene("List", albums, plain(HomeLook.LIST))
        RowScene("Shortcuts", albums, plain(HomeLook.GRID))
        RowScene("Artist radios", artists, plain(HomeLook.TILES), play = null)
        RowScene("Mosaic", mixes, plain(HomeLook.TILES).copy(picture = PictureStyle.MOSAIC))
    }
}

/**
 * The Design lab's Corners at its two ends, nearly square on the left and round on the right: every card, tile and cover
 * of Home follows it, Material's own card too. With a hero, shortcuts, tiles, stories and Material's types.
 */
@Composable
internal fun CornersScene(scale: Float) = WithCovers(scale) {
    val albums = listOf("Around the Fur" to "Deftones", "III" to "Moderat", "White Pony" to "Deftones", "Koi No Yokan" to "Deftones")
        .mapIndexed { i, (name, artist) -> HomeItem("al$i", name, artist, listOf("d", "b", "c", "a")[i], open = {}, play = {}, meta = "11 songs · 1997") }
    androidx.compose.foundation.layout.Row {
        for (corner in listOf(0, 100)) CompositionLocalProvider(app.siansa.ui.LocalGlassLook provides app.siansa.data.GlassLook(corner = corner)) {
            androidx.compose.material3.MaterialTheme(shapes = app.siansa.ui.lookShapes()) {
                Column(Modifier.weight(1f)) {
                    RowScene("Corners at $corner", albums.take(1), CardRow(HomeLook.BANNER, LookVariant.HERO))
                    RowScene("Shortcuts", albums, CardRow(HomeLook.GRID))
                    RowScene("Tiles", albums, CardRow(HomeLook.TILES))
                    RowScene("Stories", albums, CardRow(HomeLook.STORIES))
                    RowScene("Browse", albums, CardRow(HomeLook.BROWSE))
                    RowScene("Plain", albums, CardRow(HomeLook.PLAIN))
                }
            }
        }
    }
}

/**
 * Browse, Strip and Plain with a row's choices: as they come, their names under the pictures with a line, Colour None
 * (a carousel's pictures go out into the page under their names; a Plain card is a box of the page's), Glow, a Plain
 * card with its name on it, and a row of mixes in four covers. With long names, a radio with no cover and a line that
 * doesn't fit.
 */
@Composable
internal fun MaterialTypesScene(scale: Float) = WithCovers(scale) {
    val albums = listOf(
        HomeItem("a1", "Around the Fur", "Deftones", "d", open = {}), HomeItem("a2", "III", "Moderat", "b", open = {}),
        HomeItem("a3", "Neo-Classical Downtempo With Field Recordings", "Strings, soft beats and field recordings drifting by", "c", open = {}),
        HomeItem("a4", "Melancholy radio", colors = Color(0xFF4B2BD6) to Color(0xFF2A1470), open = {}), HomeItem("a5", "Koi No Yokan", "Deftones", "a", open = {}),
    )
    val mixes = listOf("Daily mix" to listOf("a", "b", "c", "d"), "Deep cuts" to listOf("d", "c", "b", "a"), "On repeat" to listOf("b", "a", "d", "c"))
        .mapIndexed { i, (name, covers) -> HomeItem("m$i", name, "50 songs", covers.first(), open = {}, mosaic = covers) }
    @Composable fun row(title: String, items: List<HomeItem>, row: CardRow) =
        CompositionLocalProvider(app.siansa.ui.LocalCardNames provides row.names) { RowScene(title, items, row) }
    Column {
        row("Browse", albums, CardRow(HomeLook.BROWSE))
        row("Strip, None", albums, CardRow(HomeLook.STRIP).withColour(PictureColours.NONE))
        row("Strip, names under", albums, CardRow(HomeLook.STRIP, names = app.siansa.data.CardNames.UNDER))
        row("Browse of mixes, four covers", mixes, CardRow(HomeLook.BROWSE, picture = PictureStyle.MOSAIC, names = app.siansa.data.CardNames.UNDER))
        row("Plain", albums, CardRow(HomeLook.PLAIN))
        row("Plain, None", albums, CardRow(HomeLook.PLAIN).withColour(PictureColours.NONE))
        row("Plain, Glow", albums, CardRow(HomeLook.PLAIN).withColour(PictureColours.GLOW))
        row("Plain, names on the picture", albums, CardRow(HomeLook.PLAIN, names = app.siansa.data.CardNames.ON))
    }
}

/**
 * Centre, the carousel with one large picture in the middle. As a phone has it: as it comes (the first one large at the
 * page's edge, the ones beside it peeking in) and with its names under the pictures with a line; with a long name and
 * a line that doesn't fit. [wide], as a screen 900 dp wide has it, where there are two large ones: as it comes, with
 * Colour None and a radio with no cover, and a row of mixes in four covers.
 */
@Composable
internal fun CentreCarouselScene(scale: Float, wide: Boolean = false) = HeroCarouselScene(HomeLook.CENTRE, scale, wide)

/**
 * Lead, the carousel with one large picture from the page's edge and a small one after it, in the rows Centre has: a
 * phone's, and [wide], a wide screen's, where there are two large ones.
 */
@Composable
internal fun LeadCarouselScene(scale: Float, wide: Boolean = false) = HeroCarouselScene(HomeLook.LEAD, scale, wide)

/** The rows of a carousel with one large picture ([look]), as a phone has them or a [wide] screen. */
@Composable
private fun HeroCarouselScene(look: HomeLook, scale: Float, wide: Boolean) = WithCovers(scale) {
    val name = look.label
    val albums = listOf(
        HomeItem("a3", "Neo-Classical Downtempo With Field Recordings", "Strings, soft beats and field recordings drifting by", "c", open = {}),
        HomeItem("a1", "Around the Fur", "Deftones", "d", open = {}), HomeItem("a2", "III", "Moderat", "b", open = {}),
        HomeItem("a4", "Melancholy radio", colors = Color(0xFF4B2BD6) to Color(0xFF2A1470), open = {}), HomeItem("a5", "Koi No Yokan", "Deftones", "a", open = {}),
    )
    val mixes = listOf("Daily mix" to listOf("a", "b", "c", "d"), "Deep cuts" to listOf("d", "c", "b", "a"), "On repeat" to listOf("b", "a", "d", "c"))
        .mapIndexed { i, (name, covers) -> HomeItem("m$i", name, "50 songs", covers.first(), open = {}, mosaic = covers) }
    @Composable fun row(title: String, items: List<HomeItem>, row: CardRow) =
        CompositionLocalProvider(app.siansa.ui.LocalCardNames provides row.names) { RowScene(title, items, row) }
    Column {
        if (wide) {
            row("$name on a wide screen", albums, CardRow(look))
            row("$name, None", albums.drop(2), CardRow(look).withColour(PictureColours.NONE))
            row("$name of mixes, four covers", mixes, CardRow(look, picture = PictureStyle.MOSAIC, names = app.siansa.data.CardNames.UNDER))
        } else {
            row("$name", albums, CardRow(look))
            row("$name, names under", albums, CardRow(look, names = app.siansa.data.CardNames.UNDER))
        }
    }
}

/** One of On this day's card types in each Colour, and with no pictures, top to bottom. */
@Composable
internal fun MemoryColoursScene(look: HomeLook, scale: Float) = WithCovers(scale) {
    Column {
        RowScene("On this day", memories(), CardRow(look))
        RowScene("None", memories(), CardRow(look).withColour(PictureColours.NONE))
        RowScene("Glow", memories(), CardRow(look).withColour(PictureColours.GLOW))
        RowScene("Its colour alone, without Play", memories(PictureStyle.PLAIN), CardRow(look, LookVariant.NO_PLAY.takeIf { look == HomeLook.WIDE }, picture = PictureStyle.PLAIN))
    }
}

/**
 * A row's own pictures where Siansa Beats fills it, drawn as Home draws a row ([RowChoices]): On this day's artists and
 * its colour alone in place of the covers Siansa Beats drew; and a carousel of mixes with four covers each, then one.
 */
@Composable
internal fun RowsOwnPicturesScene(scale: Float) = WithCovers(scale) {
    val mixes = listOf("Daily mix" to listOf("a", "b", "c", "d"), "Deep cuts with a long name to fit" to listOf("d", "c", "b", "a"), "On repeat" to listOf("b", "a", "d", "c"))
        .mapIndexed { i, (name, covers) -> HomeItem("m$i", name, "50 songs", covers.first(), open = {}, mosaic = covers) }
    @Composable fun row(row: CardRow, content: @Composable () -> Unit) = app.siansa.ui.RowChoices(row, PictureColours.COVERS) { Column { content() } }
    Column {
        for (pictures in listOf(PictureStyle.ARTISTS, PictureStyle.PLAIN)) CardRow(HomeLook.STORIES, picture = pictures).let { stories ->
            row(stories) { app.siansa.ui.MemoryCards(pictures.label, memories(pictures, kinds = OnThisDay.KINDS, beats = true), stories, beats = true) }
        }
        for (pictures in listOf(PictureStyle.MOSAIC, PictureStyle.COVER)) CardRow(HomeLook.CAROUSEL, picture = pictures).let { carousel ->
            row(carousel) { HomeLookRow(carousel.look, pictures.label, "Carousel, ${pictures.label}", mixes) }
        }
    }
}

/** A row's cog on a page of its own. */
@Composable
internal fun CogScene(section: HomeSection, row: CardRow = cameAs(RowOf(section)), beats: Boolean = false, opened: Set<String> = emptySet(), own: RowOwn = RowOwn(), homeColour: PictureColours = PictureColours.COVERS) =
    RowSheet(RowOf(section, beats = beats), row, onRow = {}, onDismiss = {}, homeColour = homeColour, needs = own.needsOf(section), own = own.linesOf(section), sheet = false, opened = opened)

/** Six rows' cogs side by side, smaller than life: the same lines in the same places, whatever the row. */
@Composable
internal fun CogsBesideEachOther() {
    val own = RowOwn(artistsFrom = ArtistsFrom.BOTH)
    val cogs = listOf<@Composable () -> Unit>(
        { CogScene(HomeSection.QUICK, own = own) },
        { CogScene(HomeSection.ON_THIS_DAY, own = own) },
        { CogScene(HomeSection.TIME_MACHINE, own = own) },
        { CogScene(HomeSection.MADE_FOR_YOU, beats = true) },
        { CogScene(HomeSection.RECENT, CardRow(HomeLook.LIST)) },
        { CardRowSheet(PinnedCard("c1", "Your Sound"), PictureColours.COVERS, onChange = {}, onDismiss = {}, onContents = {}, sheet = false) },
    )
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density / 3, density.fontScale)) {
        Column(Modifier.padding(vertical = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
            for (three in cogs.chunked(3)) Row { for (cog in three) Box(Modifier.weight(1f)) { cog() } }
        }
    }
}
