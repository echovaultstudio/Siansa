package app.siansa.data

/**
 * How Siansa's glass panes look (docs/glass/rules.md): five amounts, each 0 to 100 on its slider in the Design lab,
 * Play's style and the font.
 * What's drawn from each stays in a range where words on a pane still read and a button keeps its touch area, so no
 * setting of the sliders, and no look brought in from elsewhere, can make a page unusable.
 */
data class GlassLook(
    val blur: Int = BLUR,
    val strength: Int = STRENGTH,
    val corner: Int = CORNER,
    val edge: Int = EDGE,
    val play: Int = PLAY,
    val playStyle: PlayStyle = PlayStyle.SOLID,
    val font: GlassFont = GlassFont.DEFAULT,
    /** Every box, tile, pill and chip: glass, or the theme's solid colours. */
    val pills: PillStyle = PillStyle.GLASS,
    /** The colour at the top of pages with no picture of their own (Home, Your Library, Search, Settings). */
    val pageTop: PageTop = PageTop.NONE,
    /** Whether an artist's picture carries its colour on down the page under it. */
    val artistCarry: Boolean = true,
    /** What's behind now playing, and how much of it, 0 to 100. */
    val playingBackground: PlayingBackground = PlayingBackground.BLUR,
    val playingAmount: Int = PLAYING_AMOUNT,
    /** What's behind the cover, title and first songs of an album, a playlist, a mix or a radio. */
    val pageBackground: PageBackground = PageBackground.COLOUR,
) {
    /** How far the picture behind a pane is blurred, in dp. */
    val blurDp: Float get() = between(blur, BLUR_LEAST, BLUR_MOST)

    /**
     * How much of the dark layer (light, on a light page) lies over the picture, 0 to 1. More glass strength is less of
     * it; [DIM_LEAST] is the least there ever is, and with it white words read on a white picture.
     */
    val dim: Float get() = between(strength, DIM_MOST, DIM_LEAST)

    /** A card's corner in dp; a piece's (a tile, a cover) is half of it. */
    val cardCornerDp: Float get() = between(corner, CORNER_LEAST, CORNER_MOST)
    val pieceCornerDp: Float get() = cardCornerDp / 2f

    /** The line around a pane: how solid it is, 0 (none) to [EDGE_MOST]. */
    val edgeAlpha: Float get() = between(edge, 0f, EDGE_MOST)

    /** Play's drawn size on a card, in dp. Its touch area is 48 dp at least whatever this is. */
    val playDp: Float get() = between(play, PLAY_LEAST, PLAY_MOST)

    /** As kept in the settings: the five amounts, Play's style and the font, comma separated. */
    fun format(): String = listOf(
        blur, strength, corner, edge, play, playStyle.ordinal, font.ordinal,
        pills.ordinal, pageTop.ordinal, if (artistCarry) 1 else 0, playingBackground.kept, playingAmount,
        pageBackground.ordinal,
    ).joinToString(",")

    /** [playingAmount] as a share, 0 to 1. */
    val playingShare: Float get() = playingAmount.coerceIn(0, 100) / 100f

    companion object {
        const val BLUR = 30
        const val STRENGTH = 100
        const val CORNER = 50
        const val EDGE = 45
        const val PLAY = 50
        /** Now playing's background as it comes: readable under white words with any cover. */
        const val PLAYING_AMOUNT = 50

        const val BLUR_LEAST = 12f
        const val BLUR_MOST = 48f
        const val DIM_MOST = 0.82f
        const val DIM_LEAST = 0.60f
        const val CORNER_LEAST = 4f
        const val CORNER_MOST = 28f
        const val EDGE_MOST = 0.28f
        const val PLAY_LEAST = 40f
        const val PLAY_MOST = 56f

        val Default = GlassLook()

        /** Reads what [format] wrote. Anything else (nothing saved, a damaged or older value) is Siansa's own look. */
        fun parse(saved: String?): GlassLook {
            val parts = saved?.split(',')?.map { it.trim().toIntOrNull() } ?: return Default
            // Five amounts, as first kept; then Play's style; then the font; then the pills, the page tops, the
            // artist's carried colour, now playing's background with its amount, and the pages'. What a kept look lacks is Siansa's own.
            if (parts.size !in 5..13 || parts.any { it == null }) return Default
            val (blur, strength, corner, edge, play) = parts.take(5).map { it!!.coerceIn(0, 100) }
            val style = parts.getOrNull(5)?.let { PlayStyle.entries.getOrNull(it) } ?: PlayStyle.SOLID
            // A look kept before there were fonts to pick, or with one that doesn't exist, takes Siansa's own.
            val font = parts.getOrNull(6)?.let { GlassFont.entries.getOrNull(it) } ?: GlassFont.DEFAULT
            return GlassLook(
                blur, strength, corner, edge, play, style, font,
                pills = parts.getOrNull(7)?.let { PillStyle.entries.getOrNull(it) } ?: PillStyle.GLASS,
                pageTop = parts.getOrNull(8)?.let { PageTop.entries.getOrNull(it) } ?: PageTop.NONE,
                artistCarry = parts.getOrNull(9)?.let { it != 0 } ?: true,
                playingBackground = parts.getOrNull(10)?.let { PlayingBackground.of(it) } ?: PlayingBackground.BLUR,
                playingAmount = parts.getOrNull(11)?.coerceIn(0, 100) ?: PLAYING_AMOUNT,
                pageBackground = parts.getOrNull(12)?.let { PageBackground.entries.getOrNull(it) } ?: PageBackground.COLOUR,
            )
        }
    }
}

/** How boxes, tiles, pills and chips are filled. Kept by its place in this list. */
enum class PillStyle(val label: String) {
    /** See-through, with a thin edge. */
    GLASS("Glass"),
    /** The theme's box colour, no edge. */
    SOLID("Solid"),
}

/** The colour at the top of a page with no picture of its own. Kept by its place in this list. */
enum class PageTop(val label: String) {
    /** The colour of the cover of what's playing; the theme's colour with nothing playing. */
    SONG("Playing song"),
    /** The theme's accent, always. */
    THEME("Theme colour"),
    /** None: the page's own colour to its top. */
    NONE("None"),
}

/** The background of a page with a cover on it (an album, a playlist, a mix, a radio). Kept by its place in this list. */
enum class PageBackground(val label: String) {
    /** The cover's main colour, running down into the page. */
    COLOUR("Colour"),
    /** The cover's own colours as soft lights, its main one leading, running down into the page. */
    AURA("Aura"),
}

/**
 * What's behind now playing, [kept] by its number. 3 was the cover over its mirror image, taken out: a look kept with it
 * shows [BLUR], so no other gets that number.
 */
enum class PlayingBackground(val label: String, val kept: Int) {
    /** The cover, enlarged and blurred. */
    BLUR("Blur", 0),
    /** The cover's colours mixed at the top, running down into black. */
    GRADIENT("Gradient", 1),
    /** The cover's colours as soft lights that drift. */
    GLOW("Glow", 2),
    /** The same lights, calmer: the cover's main colour leads, and quiet colours stay quiet. */
    AURA("Aura", 4),
    ;

    companion object {
        /** In the order they're offered. */
        val offered = listOf(GLOW, AURA, BLUR, GRADIENT)

        /** The one [kept] by this number, null for one there isn't (any more). */
        fun of(kept: Int): PlayingBackground? = entries.firstOrNull { it.kept == kept }
    }
}

/**
 * How Play is drawn on a card. Kept by its place in this list: a third, glass washed with the accent, was taken out, and
 * a look kept with it has the solid Play.
 */
enum class PlayStyle(val label: String) {
    /** Filled with the accent, its mark dark. */
    SOLID("Solid"),
    /** A disc of glass, its mark and edge in the accent. */
    GLASS("Glass"),
}

/**
 * The family the glass look is set in. A look is kept by its place in this list, so a new one goes at the end.
 * All but [ORIGINAL] and [POPPINS] have Latin and Cyrillic letters.
 */
enum class GlassFont(val label: String) {
    /** Roboto's proportions with softened corners. */
    RUBIK("Rubik"),
    /** Rounded ends on every stroke: the softest. */
    NUNITO("Nunito"),
    /** Open and geometric, with Greek too. */
    GEOLOGICA("Geologica"),
    /** Crisp and a little condensed, with Greek too. */
    MANROPE("Manrope"),
    /** The phone's own font, as every release before the glass look. */
    ORIGINAL("Original"),
    /** Round and wide. Latin letters only: any other script shows in the phone's own font. */
    POPPINS("Poppins"),
    ;

    companion object {
        val DEFAULT = ORIGINAL
    }
}

private fun between(percent: Int, from: Float, to: Float): Float = from + (to - from) * percent.coerceIn(0, 100) / 100f
