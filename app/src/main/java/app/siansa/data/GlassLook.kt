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
    fun format(): String = listOf(blur, strength, corner, edge, play, playStyle.ordinal, font.ordinal).joinToString(",")

    companion object {
        const val BLUR = 30
        const val STRENGTH = 100
        const val CORNER = 100
        const val EDGE = 10
        const val PLAY = 50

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
            // Five amounts, as first kept; then Play's style; then the font.
            if (parts.size !in 5..7 || parts.any { it == null }) return Default
            val (blur, strength, corner, edge, play) = parts.take(5).map { it!!.coerceIn(0, 100) }
            val style = parts.getOrNull(5)?.let { PlayStyle.entries.getOrNull(it) } ?: PlayStyle.SOLID
            // A look kept before there were fonts to pick, or with one that doesn't exist, takes Siansa's own.
            val font = parts.getOrNull(6)?.let { GlassFont.entries.getOrNull(it) } ?: GlassFont.DEFAULT
            return GlassLook(blur, strength, corner, edge, play, style, font)
        }
    }
}

/** How Play is drawn on a card. */
enum class PlayStyle(val label: String) {
    /** Filled with the accent, its mark dark. */
    SOLID("Solid"),
    /** A disc of glass, its mark and edge in the accent. */
    GLASS("Glass"),
    /** Glass washed with the accent, its mark light. */
    TINTED("Tinted"),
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
