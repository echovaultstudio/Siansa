package app.siansa.ui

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
 * Which of a row's cog choices do something for the row as it's set (the owner, 30 Nov: "clickable values not leading
 * to the expected results"). The cog used to offer Title, Descriptions, Pictures and Colour for every look, though a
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
    /** The card colours (Vivid, Teal … From its cover). */
    val cardColours: Boolean,
    /** The sets each card takes its colours from (By mood, Siansa, Mono). */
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
 * [beats] when Siansa Beats fills the row (its mixes are drawn as the carousel and the tiles draw theirs).
 */
fun rowOptions(section: HomeSection, look: HomeLook, variant: LookVariant?, picture: PictureStyle = PictureStyle.AUTO, beats: Boolean = false): RowOptions {
    val kind = RowKind.of(section)
    val own = look == HomeLook.AS_IS
    // Shortcuts in its own look is the shortcut grid; For now from Siansa Beats is the carousel.
    val grid = look == HomeLook.GRID || (own && section == HomeSection.QUICK)
    val carousel = look == HomeLook.CAROUSEL || (own && section == HomeSection.CAROUSEL && beats)
    val hero = look == HomeLook.BANNER && variant?.hero == true
    val featured = look == HomeLook.COVER_GRID && variant == LookVariant.FEATURED
    // Drawn by HomeItemTile or MixMosaicTile, which follow the row's Names and Pictures; the other rows' own tiles don't.
    val ownTiles = own && (section == HomeSection.MADE_FOR_YOU || section == HomeSection.MORE_OF_YOU)
    // Home's own big cards: Today's mix, a book, a podcast; and For now's when the phone makes it.
    val ownCard = own && section in setOf(HomeSection.TODAY, HomeSection.BOOKS, HomeSection.PODCASTS)
    val ownPhoneCarousel = own && section == HomeSection.CAROUSEL && !beats

    val title = look != HomeLook.BANNER && look != HomeLook.BUTTON && !(own && section == HomeSection.TODAY)
    val descriptions = when {
        look == HomeLook.BUTTON -> false
        look == HomeLook.BANNER -> hero
        grid -> variant == LookVariant.BIG
        look == HomeLook.COVER_GRID -> featured
        ownCard || ownPhoneCarousel -> false
        else -> true
    }
    val styles = PictureStyle.entries.filter { it != PictureStyle.AUTO }
    val effective: List<PictureStyle> = when {
        look == HomeLook.BUTTON || look == HomeLook.COVER_ROWS -> emptyList()
        kind == RowKind.COLOURED -> emptyList()
        carousel -> styles.filter { it != PictureStyle.GLOW }
        own && section == HomeSection.TODAY -> styles
        ownCard || ownPhoneCarousel -> emptyList()
        kind == RowKind.ALBUMS -> if (own || look == HomeLook.TILES) emptyList() else ONE_COVER_STYLES
        own && !ownTiles && !grid -> emptyList()
        else -> styles
    }
    // The one chosen stays in the list, so it can be seen and changed.
    val pictures = if (effective.isEmpty()) emptyList() else (listOf(PictureStyle.AUTO) + effective + picture).distinct().sortedBy { it.ordinal }
    val names = when {
        featured -> false
        look == HomeLook.TILES || look == HomeLook.COVER_GRID || carousel -> true
        else -> ownTiles
    }
    val cardColours = hero || grid || ownCard || (kind == RowKind.COLOURED && (own || look == HomeLook.TILES))
    val painted = picture !in PLAIN_STYLES
    val colourSets = when {
        look == HomeLook.BUTTON || look == HomeLook.COVER_ROWS -> false
        hero || grid || carousel || featured -> true
        kind == RowKind.COLOURED -> look == HomeLook.BANNER || look == HomeLook.LIST || look == HomeLook.COVER_GRID
        ownCard -> section == HomeSection.TODAY && painted
        ownPhoneCarousel -> false
        // A painted picture (Aura, Poster…) takes the set's colours; a mosaic or a cover is as it is.
        else -> pictures.isNotEmpty() && painted
    }
    return RowOptions(title, descriptions, pictures, names, cardColours, colourSets)
}
