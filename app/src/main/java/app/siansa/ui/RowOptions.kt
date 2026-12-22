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
 * Play button shows none of them and an album has no mosaic to choose. Each was measured on 30 Nov by drawing every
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

/** A single cover has no mosaic, pile or cut-outs: only the styles that paint with its colours change it. */
private val ONE_COVER_STYLES = listOf(PictureStyle.AURA, PictureStyle.FROST, PictureStyle.POSTER, PictureStyle.GLOW)

/** The styles that are a picture of the covers as they are: the row's colour sets don't touch them. */
private val PLAIN_STYLES = setOf(PictureStyle.AUTO, PictureStyle.MOSAIC, PictureStyle.COVER)

/**
 * [section]'s choices as [look] in [variant] (the look's own layout, the first when null), with [picture] chosen;
 * [beats] when Siansa Beats fills the row. [look] is the row's card type as shown ([HomeLook.of]): there's no "As it
 * is", so a row that comes as Tiles has what Tiles has.
 */
fun rowOptions(section: HomeSection, look: HomeLook, variant: LookVariant?, picture: PictureStyle = PictureStyle.AUTO, beats: Boolean = false,
    // What it's made of, when the section doesn't say: one of your cards is songs or albums (a cover each), or mixes.
    kind: RowKind = RowKind.of(section),
    // Where its names go: on a picture that's a cover as it is, only the fade under a name takes a colour.
    placed: CardNames = CardNames.AUTO): RowOptions {
    // Shortcuts comes as the shortcut grid; For now from Siansa Beats as the carousel ([HomeLook.default]).
    val grid = look == HomeLook.GRID
    val carousel = look == HomeLook.CAROUSEL
    val hero = look == HomeLook.BANNER && variant?.hero == true
    val featured = look == HomeLook.COVER_GRID && variant == LookVariant.FEATURED
    // Home's own big cards: Today's mix, a book, a podcast; and For now's, which the phone makes.
    val big = look == HomeLook.BIG
    val ownCard = big && section in setOf(HomeSection.TODAY, HomeSection.BOOKS, HomeSection.PODCASTS)
    val ownPhoneCarousel = big && section == HomeSection.CAROUSEL && !beats

    val title = look != HomeLook.BANNER && look != HomeLook.BUTTON && !(big && section == HomeSection.TODAY)
    val descriptions = when {
        look == HomeLook.BUTTON -> false
        look == HomeLook.BANNER -> hero
        grid -> variant == LookVariant.BIG
        // Siansa Beats' covers have none there: with its name written on it one has no room for a line.
        look == HomeLook.COVER_GRID -> featured && picture.now != PictureStyle.BEATS
        big -> false
        else -> true
    }
    // Siansa Beats' own cover is a look of the rows it fills, and of no other.
    val styles = PictureStyle.entries.filter { it.kept && it != PictureStyle.AUTO && (it != PictureStyle.BEATS || beats) }
    val effective: List<PictureStyle> = when {
        look == HomeLook.BUTTON -> emptyList()
        // Cover rows show an album's cover, or the mix's own by Siansa Beats.
        look == HomeLook.COVER_ROWS -> styles.filter { it == PictureStyle.BEATS }
        kind == RowKind.COLOURED -> emptyList()
        carousel -> styles.filter { it != PictureStyle.GLOW }
        big && section == HomeSection.TODAY -> styles
        big -> emptyList()
        kind == RowKind.ALBUMS -> if (look == HomeLook.TILES) emptyList() else ONE_COVER_STYLES.filter { it.kept }
        else -> styles
    }
    // The one chosen stays in the list, so it can be seen and changed.
    val pictures = if (effective.isEmpty()) emptyList() else (listOf(PictureStyle.AUTO) + effective + picture.now).distinct().sortedBy { it.ordinal }
    val names = when {
        featured -> false
        else -> look == HomeLook.TILES || look == HomeLook.COVER_GRID || carousel
    }
    val cardColours = hero || grid || ownCard || (kind == RowKind.COLOURED && look == HomeLook.TILES)
    val painted = picture !in PLAIN_STYLES
    val colourSets = when {
        look == HomeLook.BUTTON -> false
        look == HomeLook.COVER_ROWS -> picture == PictureStyle.BEATS
        // Artist radios' round photos stand on the colour whatever their picture.
        carousel -> kind == RowKind.COLOURED || section == HomeSection.ARTIST_RADIOS || placed == CardNames.ON || (picture != PictureStyle.MOSAIC && picture != PictureStyle.COVER)
        hero || grid || featured -> true
        kind == RowKind.COLOURED -> look == HomeLook.BANNER || look == HomeLook.LIST || look == HomeLook.COVER_GRID
        big -> section == HomeSection.TODAY && painted
        // A painted picture (Aura, Poster…) takes the set's colours; a mosaic or a cover is as it is.
        else -> pictures.isNotEmpty() && painted
    }
    return RowOptions(title, descriptions, pictures, names, cardColours, colourSets)
}
