package app.siansa.ui

import app.siansa.data.CardNames
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.LookVariant
import app.siansa.data.PictureStyle

/** What a row of Home is made of, as far as its cog's choices go. */
enum class RowKind {
    /** Mixes: each with several covers (Made for you, For now, Today's mix, the shortcuts). */
    MIXES,
    /** One cover each: albums, playlists, artists, books. */
    ALBUMS,
    /** Coloured cards with no cover: radios and genres. */
    COLOURED;

    companion object {
        fun of(section: HomeSection): RowKind = when (section) {
            HomeSection.RADIOS, HomeSection.GENRES -> COLOURED
            HomeSection.REDISCOVER, HomeSection.RECENT, HomeSection.ADDED, HomeSection.RANDOM, HomeSection.PLAYLISTS,
            HomeSection.ARTIST_RADIOS, HomeSection.BOOKS, HomeSection.PODCASTS -> ALBUMS
            else -> MIXES
        }
    }
}

/**
 * Which of a row's cog choices do something for the row as it's set. The cog used to offer Title, Descriptions, Pictures and Colour for every look, though a
 * hero has no title over it and an album has no mosaic to choose. Each was measured on 30 Nov by drawing every
 * look with every choice and comparing the pictures; the rows Home draws its own way were read. A choice is left out
 * only where it's known to change nothing: in doubt it stays.
 */
data class RowOptions(
    val title: Boolean,
    val descriptions: Boolean,
    /** The picture styles that change the row; empty: Pictures isn't offered. */
    val pictures: List<PictureStyle>,
    val names: Boolean,
    /** The card colours (From the cover). */
    val cardColours: Boolean,
    /** The sets each card takes its colours from (Glow, Mood). */
    val colourSets: Boolean,
) {
    val colour: Boolean get() = cardColours || colourSets
}

/** The styles that are a picture of the covers as they are: the row's colour sets don't touch them. */
private val PLAIN_STYLES = setOf(PictureStyle.AUTO, PictureStyle.MOSAIC, PictureStyle.COVER)

/**
 * [section]'s choices as [look] in [variant] (the look's own layout, the first when null), with [picture] chosen;
 * [beats] when Siansa Beats fills the row, which then comes with its covers and has no Auto ([PictureStyle.shown]). [look] is the row's card type as shown ([HomeLook.of]): there's no "As it
 * is", so a row that comes as Tiles has what Tiles has.
 */
fun rowOptions(section: HomeSection, look: HomeLook, variant: LookVariant?, chosen: PictureStyle = PictureStyle.AUTO, beats: Boolean = false,
    // What it's made of, when the section doesn't say: one of your cards is songs or albums (a cover each), or mixes.
    kind: RowKind = RowKind.of(section),
    // Where its names go: on a picture that's a cover as it is, only the fade under a name takes a colour.
    placed: CardNames = CardNames.AUTO): RowOptions {
    val picture = chosen.shown(beats)
    val shortcuts = look == HomeLook.GRID
    val carousel = look == HomeLook.CAROUSEL
    val hero = look == HomeLook.BANNER
    val layout = LookVariant.shown(look, variant)
    val featured = layout == LookVariant.FEATURED
    val wide = layout == LookVariant.WIDE

    // A hero and a wide card say what they are on the card.
    val title = !hero && !wide
    val descriptions = when {
        // A small tile has room for its name alone.
        shortcuts -> wide
        // Siansa Beats' covers have none there: with its name written on it one has no room for a line.
        look == HomeLook.COVER_GRID -> featured && picture != PictureStyle.BEATS
        else -> true
    }
    // Siansa Beats' own cover is a look of the rows it fills, and of no other.
    val styles = PictureStyle.entries.filter { it.kept && it != PictureStyle.AUTO && (it != PictureStyle.BEATS || beats) }
    val effective: List<PictureStyle> = when {
        // A radio has no cover, and an album has one: nothing to choose.
        kind != RowKind.MIXES -> emptyList()
        else -> styles
    }
    // The one chosen stays in the list, so it can be seen and changed.
    val pictures = if (effective.isEmpty()) emptyList() else (listOfNotNull(PictureStyle.AUTO.takeUnless { beats }) + effective + picture).distinct().sortedBy { it.ordinal }
    val names = when {
        featured -> false
        else -> look == HomeLook.TILES || look == HomeLook.COVER_GRID || carousel
    }
    val cardColours = hero || shortcuts || (kind == RowKind.COLOURED && look == HomeLook.TILES)
    val painted = picture !in PLAIN_STYLES || chosen !in PLAIN_STYLES
    val colourSets = when {
        // Artist radios' round photos stand on the colour whatever their picture.
        carousel -> kind == RowKind.COLOURED || section == HomeSection.ARTIST_RADIOS || placed == CardNames.ON || (picture != PictureStyle.MOSAIC && picture != PictureStyle.COVER)
        hero || shortcuts || featured -> true
        kind == RowKind.COLOURED -> look == HomeLook.LIST || look == HomeLook.COVER_GRID
        // A painted picture (Aura, Poster…) takes the set's colours; a mosaic or a cover is as it is.
        else -> pictures.isNotEmpty() && painted
    }
    return RowOptions(title, descriptions, pictures, names, cardColours, colourSets)
}
