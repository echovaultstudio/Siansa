package app.siansa.ui

import app.siansa.data.CardNames
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
import app.siansa.data.PictureStyle
import app.siansa.mix.CardRow

/** What a row of Home is made of, as far as its cog's choices go. */
enum class RowKind {
    /** Mixes: each with several covers (Made for you, For now, Today's mix, the shortcuts, On this day). */
    MIXES,
    /** One picture each: albums, playlists, artists, books. */
    ALBUMS,
    /** Coloured cards with no cover: radios and genres. */
    COLOURED;

    companion object {
        fun of(section: HomeSection): RowKind = when (section) {
            HomeSection.RADIOS, HomeSection.GENRES -> COLOURED
            HomeSection.REDISCOVER, HomeSection.RECENT, HomeSection.ADDED, HomeSection.RANDOM, HomeSection.PLAYLISTS,
            HomeSection.ARTIST_RADIOS, HomeSection.BOOKS, HomeSection.PODCASTS, HomeSection.TIME_MACHINE -> ALBUMS
            else -> MIXES
        }
    }
}

/**
 * A row of Home as its cog has it ([RowSheet]): which one, its name there, what it's made of, and whether Siansa Beats
 * fills it, which then comes with its covers. One of your cards is [HomeSection.CARDS] with a name, a kind and a [key]
 * of its own.
 */
data class RowOf(
    val section: HomeSection, val label: String = section.label, val kind: RowKind = RowKind.of(section), val beats: Boolean = false, val key: String = section.id,
)

/**
 * How the lines of a cog stand for a row as it's set: null where there's something to choose. Where the row's card type,
 * or what the row is made of, settles one by itself, its text here says how that is, and the cog has no such line
 * ([LookLines]). On Home, the card type and Reset are always choices.
 *
 * Which are choices was measured on 30 Nov by drawing every look with every choice and comparing the pictures: one that
 * changes nothing isn't one.
 */
data class RowLines(
    val title: String? = null,
    val descriptions: String? = null,
    val layout: String? = null,
    val amount: String? = null,
    val pictures: String? = null,
    val blackWhite: String? = null,
    val names: String? = null,
    val colour: String? = null,
)

/** What Descriptions says for a row whose things have no small line to show or hide. */
private const val NO_LINES = "They have none"

/** Pictures that fill their place with covers as they are: with the name under them, no card's colour shows. Auto may set one on it. */
private val COVERS_ALONE = setOf(PictureStyle.MOSAIC, PictureStyle.COVER)

/** The card types that paint a card of their own for each thing, its name on it. */
private val PAINTED = setOf(HomeLook.BANNER, HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE)

/** The card types [of]'s cog offers. A row of one thing is one big card in every type made for several ([standsAlone]): only those that draw it another way are left. */
fun cardTypes(of: RowOf): List<HomeLook> = HomeLook.OFFERED.filterNot { of.section.few == 1 && standsAlone(it, 1) }

/** [row] as [of] is drawn with it: a row of one thing set to a type it isn't offered ([cardTypes]) is a Hero on its own. */
internal fun asDrawn(of: RowOf, row: CardRow): CardRow = when {
    of.section.few != 1 -> row
    standsAlone(row.look, 1, row.layout(of.section) == LookVariant.WIDE) -> row.copy(look = HomeLook.BANNER, variant = LookVariant.HERO)
    row.layout(of.section) == LookVariant.HERO_THREE -> row.copy(variant = LookVariant.HERO)
    else -> row
}

/** The layouts [of] has as [look]: a row of one thing has no next three. */
fun layoutChoices(of: RowOf, look: HomeLook): List<LookVariant> = LookVariant.of(look, of.section).filterNot { of.section.few == 1 && it == LookVariant.HERO_THREE }

/** How [of]'s lines stand while it's set as [row]. */
fun rowLines(of: RowOf, row: CardRow): RowLines = linesOfAny(of, row).let { lines ->
    val few = of.section.few ?: return@let lines
    lines.copy(
        layout = lines.layout ?: "On its own".takeIf { row.look != HomeLook.TILES && layoutChoices(of, row.look).size < 2 },
        // The fewest a swiped row can be held to is as many as it has, and two are one row of tiles.
        amount = lines.amount ?: "All of them".takeIf { swiped(row.look) || (row.look == HomeLook.GRID && few <= 2) },
    )
}

/** [rowLines] for a row with any number of things. */
private fun linesOfAny(of: RowOf, row: CardRow): RowLines {
    val layout = row.layout(of.section)
    if (layout == LookVariant.OWN) return ownCardLines(of)
    val picture = row.picture.shown(of.beats)
    val featured = layout == LookVariant.FEATURED
    val slim = layout == LookVariant.WIDE
    // Shortcuts has a slim card for each of its own; any other row is one, which is the row itself.
    val oneSlim = slim && of.section != HomeSection.QUICK
    // Tiles, a carousel and an even grid have a picture and a name apart, so the name can go either way.
    val apart = row.look == HomeLook.TILES || row.look == HomeLook.CAROUSEL || layout == LookVariant.EVEN
    // A round photo keeps its name under it in tiles and a grid ([HomeItemTile], [CoverGridCell]): a row of artists, or of
    // On this day's most played artists, has no other place for it.
    val photos = (of.section == HomeSection.ARTIST_RADIOS || picture == PictureStyle.ARTISTS) && (row.look == HomeLook.TILES || layout == LookVariant.EVEN)
    // Nothing of a radio, a genre or an artist's radio is played from a card's Play: a tap on the card plays it.
    val tapPlays = of.kind == RowKind.COLOURED || of.section == HomeSection.ARTIST_RADIOS
    val coloured = when {
        !apart || of.kind == RowKind.COLOURED || (row.names == CardNames.ON && !photos) -> true
        // Shortcuts holds things without a cover too (a radio, your liked songs), which are all colour.
        of.section == HomeSection.QUICK -> true
        // In a carousel a round photo stands on the colour, and so does one cover as Auto has it.
        row.look == HomeLook.CAROUSEL -> of.section == HomeSection.ARTIST_RADIOS || picture !in COVERS_ALONE
        // So does a mix's anywhere, with Auto where its covers don't sit well together, and one Siansa Beats drew; a photo is as it is.
        else -> of.kind == RowKind.MIXES && picture !in COVERS_ALONE && picture != PictureStyle.ARTISTS
    }
    if (row.look in HomeLook.MATERIAL) return materialLines(of, row, picture)
    return RowLines(
        title = if (oneSlim) "The card says it" else null,
        descriptions = when {
            // A radio and a genre are a name alone; the one slim card of a row names its first three.
            of.kind == RowKind.COLOURED && !oneSlim -> NO_LINES
            layout == LookVariant.TWO || layout == LookVariant.INSET -> "No room on small tiles"
            layout == LookVariant.EVEN -> "No room in a grid"
            // With its name written on it, one of Siansa Beats' covers has no room for a line.
            featured && picture == PictureStyle.BEATS -> "No room on these covers"
            else -> null
        },
        layout = when (row.look) {
            HomeLook.CAROUSEL -> "The middle one large"
            HomeLook.STORIES -> "Side by side"
            HomeLook.SPOTLIGHT -> "One at a time"
            HomeLook.LIST -> "Up to four to a card"
            // With Play or without is the same where a card has no Play.
            HomeLook.WIDE -> if (tapPlays) "A tap plays it" else null
            else -> null
        },
        amount = when {
            row.look == HomeLook.BANNER -> if (layout == LookVariant.HERO) "One" else "Four"
            featured -> "Six"
            oneSlim -> "One card"
            row.look == HomeLook.COVER_GRID || row.look == HomeLook.GRID -> null
            // On this day has four at most, and Which cards under its cog to pick them.
            of.section != HomeSection.ON_THIS_DAY && swiped(row.look) -> null
            else -> "All of them"
        },
        pictures = picturesLine(of),
        blackWhite = blackWhiteLine(of, picture),
        names = if (photos) "Under the photo" else if (apart) null else if (row.look in PAINTED || featured) "On the card" else "Beside the picture",
        colour = if (coloured) null else "Covers as they are",
    )
}

/** What a row's things have for a picture, where there's none to choose: null for a row of mixes, which has its Pictures. */
private fun picturesLine(of: RowOf): String? = when {
    of.kind == RowKind.MIXES -> null
    of.kind == RowKind.COLOURED -> "Its colour"
    of.section == HomeSection.ARTIST_RADIOS -> "Its photo"
    of.section == HomeSection.TIME_MACHINE -> "Covers and photos"
    else -> "Its cover"
}

/** A row with no pictures has none to show in black and white: coloured cards, and On this day's colour alone. */
private fun blackWhiteLine(of: RowOf, picture: PictureStyle): String? =
    if (of.kind == RowKind.COLOURED || picture == PictureStyle.PLAIN) "No pictures" else null

/**
 * The lines of a row in Browse, Strip, Centre, Lead or Plain ([HomeLook.MATERIAL]). Their names can go either way ([namesOn]): on a
 * carousel's pictures as they come, under a Plain card's. A Plain card always has a colour. A carousel's picture has
 * one where its name is on it (the foot under the name), where the thing has no cover (a radio, On this day's colour
 * alone), and under the artists Siansa Beats drew for a mix.
 */
private fun materialLines(of: RowOf, row: CardRow, picture: PictureStyle): RowLines {
    val plain = row.look == HomeLook.PLAIN
    val on = namesOn(row.look, row.names.shown(picture))
    // Shortcuts holds things without a cover too, which are all colour.
    val pictured = of.kind != RowKind.COLOURED && of.section != HomeSection.QUICK && picture != PictureStyle.PLAIN && picture != PictureStyle.BEATS
    return RowLines(
        // On a carousel's picture there's room for a name alone; under it, and on a Plain card, for its line too. Not
        // where Siansa Beats writes the name on its cover, which is all a Plain card then is.
        descriptions = when {
            of.kind == RowKind.COLOURED -> NO_LINES
            plain && on && picture == PictureStyle.BEATS -> "No room on these covers"
            plain || !on -> null
            else -> "No room on these pictures"
        },
        layout = when (row.look) { HomeLook.BROWSE -> "One large, the rest smaller"; HomeLook.STRIP -> "All one size"; HomeLook.CENTRE -> "One large, the ones beside it peeking in"; HomeLook.LEAD -> "One large, the next one peeking in"; else -> "Side by side" },
        // On this day has four at most, and Which cards under its cog to pick them.
        amount = if (of.section == HomeSection.ON_THIS_DAY) "All of them" else null,
        pictures = picturesLine(of),
        blackWhite = blackWhiteLine(of, picture),
        colour = if (plain || on || !pictured) null else "Pictures as they are",
    )
}

/** The lines of a row shown as the card it comes with ([HomeSection.ownCard]), which has its words where they belong. */
private fun ownCardLines(of: RowOf): RowLines {
    val map = of.section.part == HomeSection.PORTAL_MAP
    return RowLines(
        descriptions = "This card has its own",
        amount = "One card",
        pictures = if (of.kind == RowKind.MIXES) null else "Covers and photos",
        names = if (map) "Under the picture" else "On the card",
        colour = if (map) "Each side its own" else null,
    )
}

/**
 * The pictures [of]'s cards can have while it's set as [row]: none to choose where each thing has the one it has. A row
 * Siansa Beats fills has no Auto, as it comes with the covers it drew ([PictureStyle.shown]), and those are a choice of no
 * other row; On this day has two of its own.
 */
fun pictureChoices(of: RowOf, row: CardRow): List<PictureStyle> {
    if (of.kind != RowKind.MIXES) return emptyList()
    val offered = PictureStyle.entries.filter { style ->
        style.kept && when (style) {
            PictureStyle.AUTO -> !of.beats
            PictureStyle.BEATS -> of.beats
            in PictureStyle.MEMORIES -> of.section == HomeSection.ON_THIS_DAY
            else -> true
        }
    }
    // The one chosen stays in the list, so it can be seen and changed.
    return (offered + row.picture.shown(of.beats)).distinct().sortedBy { it.ordinal }
}

/** The carousels whose pictures are all there is of a card, its name on them or under them. */
private val PICTURE_CAROUSELS = setOf(HomeLook.BROWSE, HomeLook.STRIP, HomeLook.CENTRE, HomeLook.LEAD)

/**
 * Whether Glow (and Aura, as it) is a colour of its own for [of]'s cards while it's set as [row]. Glow is the cover's colours as soft
 * lights round the picture: where a cover or a photo fills its card with the name on it there's no room for them, and
 * the row looks as it does with From the cover, so its cog leaves both out ([rowColours]). Measured as [rowLines] was.
 */
fun glowShows(of: RowOf, row: CardRow): Boolean {
    val picture = row.picture.shown(of.beats)
    // Cards without a cover are all colour: a radio, a genre, some of Shortcuts', On this day's colour alone.
    if (of.kind == RowKind.COLOURED || of.section == HomeSection.QUICK || picture == PictureStyle.PLAIN) return true
    val layout = row.layout(of.section)
    val photos = of.section == HomeSection.ARTIST_RADIOS || picture == PictureStyle.ARTISTS
    // A round photo stands on its card's colour wherever it's shown whole.
    if (photos) return row.look !in PICTURE_CAROUSELS
    // Your listening has your artists' photos after its first cover, and theirs show it on a card of their own.
    if (of.section == HomeSection.TIME_MACHINE && (layout == LookVariant.FEATURED || row.look == HomeLook.PLAIN)) return true
    // The covers Siansa Beats drew for On this day fill their picture, with a name on them or without.
    val drawn = picture == PictureStyle.BEATS && of.section == HomeSection.ON_THIS_DAY
    // Covers as they are: a mix's four or its one, and an album's, which a carousel's Auto sets on its own light.
    val covers = drawn || picture in COVERS_ALONE || (of.kind != RowKind.MIXES && row.look != HomeLook.CAROUSEL)
    val apart = row.look == HomeLook.TILES || row.look == HomeLook.CAROUSEL || layout == LookVariant.EVEN
    val named = row.names.shown(picture) == CardNames.ON
    val filled = row.look in PICTURE_CAROUSELS || layout == LookVariant.FEATURED || (apart && (named || drawn)) || (named && row.look == HomeLook.PLAIN)
    return !(covers && filled)
}

/**
 * The colours [of]'s cog offers while it's set as [row]: without Glow and Aura where they show nothing of their own, unless it's the
 * one chosen, so that it can be seen and changed; and without None where the card has a colour whatever is chosen
 * ([needsColour]).
 */
internal fun rowColours(of: RowOf, row: CardRow): List<RowColour> = RowColour.entries.filter {
    when (it) {
        RowColour.GLOW, RowColour.AURA -> glowShows(of, row) || row.ownColour == it.own
        RowColour.NONE -> !needsColour(of, row)
        else -> true
    }
}

/** Cards of colour alone would be left with nothing at all without it ([CardRow.colourDrawn]), and Your listening's own card always has one. */
private fun needsColour(of: RowOf, row: CardRow): Boolean =
    row.picture == PictureStyle.PLAIN || (of.section == HomeSection.TIME_MACHINE && row.layout(of.section) == LookVariant.OWN)

/** The colour of its own [row]'s cog says it has: the one chosen, or the one it's drawn in where that one can't be ([needsColour]). Null is As Home. */
internal fun rowColourShown(of: RowOf, row: CardRow): PictureColours? =
    if (row.ownColour == PictureColours.NONE && needsColour(of, row)) PictureColours.COVERS else row.ownColour

/** A row's card type and pictures in a few words, under its name: "Hero · Siansa Beats". */
internal fun rowSummary(look: HomeLook, picture: PictureStyle): String = if (picture == PictureStyle.AUTO) look.label else "${look.label} · ${picture.label}"

/** What changed under [section]'s cog, for the log: "card type Stories, title hidden". */
internal fun rowChanges(section: HomeSection, was: CardRow, now: CardRow): String = listOfNotNull(
    "card type ${now.look.label}".takeIf { now.look != was.look },
    "layout ${now.variant?.labelFor(section)}".takeIf { now.variant != was.variant },
    "tiles ${now.size.label}".takeIf { now.size != was.size },
    "${now.gridSize} tiles".takeIf { now.gridSize != was.gridSize },
    "at most ${now.most} cards".takeIf { now.most != was.most },
    "a grid of ${now.coverGrid.label}".takeIf { now.coverGrid != was.coverGrid },
    "title ${if (now.title) "shown" else "hidden"}".takeIf { now.title != was.title },
    "descriptions ${if (now.lines) "shown" else "hidden"}".takeIf { now.lines != was.lines },
    "pictures ${now.picture.label}".takeIf { now.picture != was.picture },
    "black and white ${if (now.blackWhite) "on" else "off"}".takeIf { now.blackWhite != was.blackWhite },
    "names ${now.names.label}".takeIf { now.names != was.names },
    "colour ${now.ownColour?.label ?: "as Home"}".takeIf { now.ownColour != was.ownColour },
).joinToString(", ")
