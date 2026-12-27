package app.siansa.data

/** How big a row's tiles are on Home. Compact was between the two, too near either to tell apart: it's read as small ([now]). */
enum class CrateSize(val label: String) {
    BIG("Big"), COMPACT("Compact"), SMALL("Small");

    val now: CrateSize get() = if (this == COMPACT) SMALL else this

    companion object { val OFFERED = listOf(BIG, SMALL) }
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
        most = homeMost[section] ?: HomeLook.mostOf(section), blackWhite = section in homeBlackWhite,
    ).withColour(homeRowColours[section])
}

/** Where [section]'s cards show their names: its own choice, a carousel's older "on the cover", or Auto. */
fun AppSettings.cardNames(section: HomeSection): CardNames =
    homeNames[section] ?: if (section in homeCarouselOnCover) CardNames.ON else CardNames.AUTO
