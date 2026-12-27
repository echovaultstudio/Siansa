package app.siansa.data

/** How big a row's tiles are on Home. Compact was between the two, too near either to tell apart: it's read as small ([now]). */
enum class CrateSize(val label: String) {
    BIG("Big"), COMPACT("Compact"), SMALL("Small");

    val now: CrateSize get() = if (this == COMPACT) SMALL else this

    companion object { val OFFERED = listOf(BIG, SMALL) }
}

/**
 * Where a row that's swiped starts and ends on Home: [IN_LINE] with the page's words, as every row came, or at the very
 * [EDGE] of the screen. Home has one for all its rows; a row can have its own under its cog. A row's title stays in line.
 */
enum class HomeEdge(val id: String, val label: String) {
    IN_LINE("line", "In line"),
    EDGE("edge", "Edge to edge");

    companion object {
        fun of(id: String?): HomeEdge = entries.firstOrNull { it.id == id } ?: IN_LINE

        /** The rows with an edge of their own, as saved: "row:edge", with commas between. */
        fun parse(saved: String?): Map<HomeSection, HomeEdge> {
            if (saved.isNullOrBlank()) return emptyMap()
            return saved.split(',').mapNotNull { pair ->
                val (section, id) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val row = HomeSection.entries.firstOrNull { it.id == section.trim() } ?: return@mapNotNull null
                val edge = entries.firstOrNull { it.id == id.trim() } ?: return@mapNotNull null
                row to edge
            }.toMap()
        }

        fun format(chosen: Map<HomeSection, HomeEdge>): String =
            HomeSection.entries.mapNotNull { row -> chosen[row]?.let { "${row.id}:${it.id}" } }.joinToString(",")
    }
}

/** [section]'s tiles' size, as kept. */
fun AppSettings.carouselSize(section: HomeSection): CrateSize = when (section) {
    in homeCarouselSmall -> CrateSize.SMALL
    in homeCarouselCompact -> CrateSize.COMPACT
    else -> CrateSize.BIG
}

/** These settings with every row's card type, layout and size as Home has them now ([HomeCard]). */
internal fun AppSettings.withCardTypesNow(): AppSettings {
    val cards = HomeSection.entries.associateWith { HomeCard.of(homeLooks[it], homeVariants[it], carouselSize(it), HomeLook.cameAsCarousel(it)) }
    return copy(
        homeLooks = cards.mapNotNull { (section, card) -> card.look?.let { section to it } }.toMap(),
        homeVariants = cards.mapNotNull { (section, card) -> card.variant?.let { section to it } }.toMap(),
        homeCarouselCompact = emptySet(),
        homeCarouselSmall = cards.filterValues { it.size == CrateSize.SMALL }.keys,
    )
}

/**
 * [section]'s row as Home shows it: everything its cog sets, a choice never made as the row comes ([HomeLook.default]);
 * [beats] while Siansa Beats fills it. Shortcuts counts its tiles in [AppSettings.homeShortcuts].
 */
fun AppSettings.homeRow(section: HomeSection, beats: Boolean = false): app.siansa.mix.CardRow {
    val look = HomeLook.of(section, homeLooks[section], beats)
    val grid = homeCoverGrids[section] ?: CoverGridSize.DEFAULT
    val quick = section == HomeSection.QUICK
    return app.siansa.mix.CardRow(
        look, homeVariants[section], title = if (quick && look == HomeLook.GRID) shortcutsTitled else section !in homeUntitled, lines = section !in homeNoLines,
        gridSize = if (quick) homeShortcuts else homeGridSizes[section] ?: HomeLook.GRID_MOST, columns = grid.columns, rows = grid.rows,
        picture = homePictures[section] ?: PictureStyle.AUTO, names = cardNames(section), size = carouselSize(section),
        most = homeMost[section] ?: HomeLook.mostOf(section), edge = homeRowEdges[section],
    ).withColour(homeRowColours[section])
}

/** Where [section]'s cards show their names: its own choice, a carousel's older "on the cover", or Auto. */
fun AppSettings.cardNames(section: HomeSection): CardNames =
    homeNames[section] ?: if (section in homeCarouselOnCover) CardNames.ON else CardNames.AUTO
