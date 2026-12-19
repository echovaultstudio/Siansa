package app.siansa.data

/**
 * How Siansa's glass panes look (docs/glass/rules.md): five amounts, each 0 to 100 on its slider in the Design lab.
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

    /** As kept in the settings: the five amounts and Play's style, comma separated. */
    fun format(): String = listOf(blur, strength, corner, edge, play, playStyle.ordinal).joinToString(",")

    companion object {
        const val BLUR = 100
        const val STRENGTH = 100
        const val CORNER = 50
        const val EDGE = 40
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
            // Five amounts, as first kept, or six with Play's style after them.
            if (parts.size !in 5..6 || parts.any { it == null }) return Default
            val (blur, strength, corner, edge, play) = parts.take(5).map { it!!.coerceIn(0, 100) }
            val style = parts.getOrNull(5)?.let { PlayStyle.entries.getOrNull(it) } ?: PlayStyle.SOLID
            return GlassLook(blur, strength, corner, edge, play, style)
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

private fun between(percent: Int, from: Float, to: Float): Float = from + (to - from) * percent.coerceIn(0, 100) / 100f
