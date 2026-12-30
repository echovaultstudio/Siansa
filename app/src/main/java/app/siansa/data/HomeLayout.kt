package app.siansa.data

/**
 * The parts of Home people can move around, in the order a new install shows them. "How are you feeling?"
 * moved to Dscvr (issue #339); saved orders that still name it simply drop it.
 */
enum class HomeSection(val id: String, val label: String) {
    /** A row of chips: what needs you, what you're partway through, what's new (issue #784). */
    NOTICES("notices", "Notices"),
    QUICK("quick", "Shortcuts"),
    TODAY("today", "Today's mix"),
    // "For now", as Siansa Beats' Mixes page calls its mixes for this part of the day (the same
    // names in both). Its id stays "carousel", so saved orders and looks keep it.
    CAROUSEL("carousel", "For now"),
    /** Audiobookshelf's books and podcasts (issue #521); only with a server set up. */
    BOOKS("books", "Your books"),
    PODCASTS("podcasts", "Your podcasts"),
    MADE_FOR_YOU("made", "Made for you"),
    /** Siansa Beats' On repeat, Rediscover and New for you (its own row); empty without them. */
    MORE_OF_YOU("more_of_you", "More of you"),
    /**
     * The Siansa Beats mixes of the users shown with the one in use (issue #1624; Kids' mixes beside
     * Max's): their For now, Made for and More of, rows of their own, named with whose they are. Empty unless another
     * user is shown and Siansa Beats makes Home's mixes.
     */
    SHOWN_NOW("shown_now", "Their For now"),
    SHOWN_MADE("shown_made", "Made for them"),
    SHOWN_MORE("shown_more", "More of them"),
    /**
     * Parts of Portal › Your Sound as rows of Home, each pinned from its pin on the Portal: where you're heading, your
     * sides, your sound map, then and now, forgotten favourites with your times, and your charts' mixes. Hidden until
     * pinned ([withPortalRows]); empty without Siansa Beats' Portal.
     */
    PORTAL_HEADING("portal_heading", "Where you're heading"),
    PORTAL_SIDES("portal_sides", "Your sides"),
    PORTAL_MAP("portal_map", "Your sound map"),
    PORTAL_THEN("portal_then", "Then and now"),
    PORTAL_TIMES("portal_times", "Forgotten favourites"),
    PORTAL_CHARTS("portal_charts", "From your charts"),
    /** The same parts of the shown users' Your Sound (Kids' sides beside Max's), named with whose they are. */
    SHOWN_HEADING("shown_heading", "Where they're heading"),
    SHOWN_SIDES("shown_sides", "Their sides"),
    SHOWN_MAP("shown_map", "Their sound map"),
    SHOWN_THEN("shown_then", "Their then and now"),
    SHOWN_TIMES("shown_times", "Their forgotten favourites"),
    SHOWN_CHARTS("shown_charts", "From their charts"),
    /**
     * Your listening (issues #1341, #1343): one card with a page each for hot now, top songs, this year's artists and
     * genres, and the Time Machine's look back lists ([ownCard]); as any other type, its top songs and artists. Empty
     * without a listening history. Its id is from when it was the Time Machine card.
     */
    TIME_MACHINE("time_machine", "Your listening"),
    /**
     * On this day: this day, this
     * month and last year as memory cards, from Your listening's look back lists.
     */
    ON_THIS_DAY("on_this_day", "On this day"),
    /** Custom cards pinned to Home (issue #622); each shows in its own look, in the order set in Settings › Home › Cards. */
    CARDS("cards", "Your cards"),
    REDISCOVER("rediscover", "Rediscover"),
    RADIOS("radios", "Radios"),
    PLAYLISTS("playlists", "Your playlists"),
    RECENT("recent", "Recently played"),
    ARTIST_RADIOS("artist_radios", "Artist radios"),
    ADDED("added", "Recently added"),
    GENRES("genres", "Your genres"),
    RANDOM("random", "Random picks");

    /** Its look can be changed under Arrange Home (issue #655): every row's can. Your cards each keep their own with the card, and the notices are the top of Home. */
    val lookable: Boolean get() = this != CARDS && this != NOTICES

    /** A row of the shown users' (issue #1624): their Siansa Beats mixes, or a part of their Your Sound. */
    val shown: Boolean get() = this in SHOWN || this in SHOWN_PORTAL.values

    /** A part of Portal › Your Sound, yours or a shown user's, on Home only once pinned there. */
    val portal: Boolean get() = this in PORTAL || this in SHOWN_PORTAL.values

    /** The part of Your Sound it is: itself, or for a shown users' row the same part of yours. */
    val part: HomeSection get() = SHOWN_PORTAL.entries.firstOrNull { it.value == this }?.key ?: this

    /**
     * It comes with a card made for it alone: Your listening's pages, where you're heading with its numbers, and the sound
     * map. That card is one more layout of its Hero ([LookVariant.OWN]); as any other type it's a row like the rest.
     */
    val ownCard: Boolean get() = this == TIME_MACHINE || part == PORTAL_HEADING || part == PORTAL_MAP

    /**
     * The most things the row can have, where that's always a few: Today's mix is one mix and so is where you're heading, then
     * and now are two, and Siansa Beats finds up to five sides, times and charts. Null: as many as there are.
     */
    val few: Int? get() = when {
        this == TODAY || part == PORTAL_HEADING -> 1
        part == PORTAL_THEN -> 2
        portal -> 5
        else -> null
    }

    /** It shows the look back lists the phone makes each day ([app.siansa.mix.TimeCards]). */
    val usesTimeCard: Boolean get() = this == TIME_MACHINE || this == ON_THIS_DAY

    companion object {
        val default: List<HomeSection> = entries.toList()

        /** The rows of the shown users' Siansa Beats mixes, and the shelf of Siansa Beats' answer each has. */
        val SHOWN: Set<HomeSection> get() = setOf(SHOWN_NOW, SHOWN_MADE, SHOWN_MORE)
        /** The parts of Portal › Your Sound that can be rows of Home. */
        val PORTAL: Set<HomeSection> get() = setOf(PORTAL_HEADING, PORTAL_SIDES, PORTAL_MAP, PORTAL_THEN, PORTAL_TIMES, PORTAL_CHARTS)

        /** Each of [PORTAL] with the row that holds it for the shown users. */
        val SHOWN_PORTAL: Map<HomeSection, HomeSection> get() = mapOf(PORTAL_HEADING to SHOWN_HEADING, PORTAL_SIDES to SHOWN_SIDES,
            PORTAL_MAP to SHOWN_MAP, PORTAL_THEN to SHOWN_THEN, PORTAL_TIMES to SHOWN_TIMES, PORTAL_CHARTS to SHOWN_CHARTS)

        /** The rows of Siansa Beats' daily mixes, which the Portal shows as Daily mixes: your own, and the shown users'. */
        val DAILY: Set<HomeSection> get() = setOf(MADE_FOR_YOU, SHOWN_MADE)

        /** The rows with a pin on the Portal, which puts them on Home and takes them off: the parts of Your Sound, the daily mixes and On this day. */
        val PINNED_ON_PORTAL: Set<HomeSection> get() = PORTAL + SHOWN_PORTAL.values + DAILY + ON_THIS_DAY

        /**
         * [hidden] as the Portal first leaves Home: its own parts hidden until they're pinned there. Done once (Settings
         * keeps that it was): after it a row is shown or hidden as its pin and Arrange Home leave it.
         */
        fun withPortalRows(hidden: Set<HomeSection>): Set<HomeSection> = hidden + PORTAL + SHOWN_PORTAL.values

        fun shelfOf(section: HomeSection): String? = when (section) {
            CAROUSEL, SHOWN_NOW -> "now"
            MADE_FOR_YOU, SHOWN_MADE -> "daily"
            MORE_OF_YOU, SHOWN_MORE -> "more"
            else -> null
        }

        /**
         * Reads a saved order ("today,quick,…"). Unknown ids are dropped, and sections the saved order
         * doesn't have yet (added in a later version) go back in after the section they follow by default.
         */
        fun parse(saved: String?): List<HomeSection> {
            if (saved.isNullOrBlank()) return default
            val order = saved.split(',').mapNotNull { id -> entries.firstOrNull { it.id == id.trim() } }.distinct().toMutableList()
            for (section in entries) {
                if (section in order) continue
                val before = entries.subList(0, section.ordinal).lastOrNull { it in order }
                order.add(if (before == null) 0 else order.indexOf(before) + 1, section)
            }
            return order
        }

        fun format(order: List<HomeSection>): String = order.joinToString(",") { it.id }

        /**
         * Reads the saved hidden sections ("radios,genres"), kept apart from the order so older saves still
         * load. Unknown ids are dropped; sections added in a later version aren't in it, so they show.
         */
        fun parseHidden(saved: String?): Set<HomeSection> {
            if (saved.isNullOrBlank()) return emptySet()
            return saved.split(',').mapNotNull { id -> entries.firstOrNull { it.id == id.trim() } }.toSet()
        }

        fun formatHidden(hidden: Set<HomeSection>): String = entries.filter { it in hidden }.joinToString(",") { it.id }

        /** The sections Home shows: [order] without the [hidden] ones. */
        fun visible(order: List<HomeSection>, hidden: Set<HomeSection>): List<HomeSection> = order.filter { it !in hidden }
    }
}

/**
 * How one of Home's rows looks (issue #655), picked with the cog under Arrange Home. Nine types, each for a job of its
 * own (docs/home-and-mixes.md): play one thing now ([BANNER], the Hero), take your time ([CAROUSEL]), look through many
 * ([TILES]), go by the pictures ([STORIES]), see each one large ([SPOTLIGHT]), play one of a few ([WIDE]), see them all
 * at once ([COVER_GRID], the Grid), read before you choose ([LIST]), and go back to something you know ([GRID], the
 * Shortcuts). The TV draws four of them.
 *
 * Three more that did the same job as another are [kept] no more, and what's saved with one is read as the type that
 * does that job ([now], [HomeCard]). The names and ids stay as they were, as saved rows and cards have them.
 *
 * There's no "As it is": each row comes in one of these ([default]), and a row with nothing saved shows that.
 */
enum class HomeLook(val id: String, val label: String, val hint: String) {
    /** Retired: one big card at a time. A Hero now. */
    BIG("big", "Big cards", "One big card at a time, to swipe through"),
    TILES("tiles", "Tiles", "A row of covers to swipe through"),
    BANNER("banner", "Hero", "One thing big, ready to play, and the next three under it"),
    LIST("list", "List", "Names and lines in full, to swipe through"),
    /** Retired: a slim card that plays the row. Shortcuts' wide card now ([LookVariant.WIDE]). */
    BUTTON("button", "Play button", "A slim card: one tap plays it, or opens it"),
    /** Retired: covers with their details beside them. A List now. */
    COVER_ROWS("cover_rows", "Cover rows", "Covers with their details beside them, three to a column, to swipe through"),
    GRID("grid", "Shortcuts", "Small tiles two to a row, or a slim card with Play"),
    // Siansa Beats' row of mixes, for any row.
    CAROUSEL("carousel", "Carousel", "Big covers to flick through, the one in the middle in focus"),
    // Issue #1263: the cards in a grid across the screen, each with its own picture, as many columns and
    // rows as chosen, the squares as big as the width allows.
    COVER_GRID("cover_grid", "Grid", "Every cover at once, with no swiping"),
    // On this day's three, for any row: each thing's picture running into the card's own colour, its words on it.
    STORIES("stories", "Stories", "Tall cards, side by side"),
    SPOTLIGHT("spotlight", "Spotlight", "Big cards, one at a time"),
    WIDE("wide", "Wide", "Wide cards, one at a time, with Play"),
    // Material 3's carousels, and a card with its cover on top.
    BROWSE("browse", "Browse", "One large cover and smaller ones beside it, to swipe through"),
    STRIP("strip", "Strip", "Covers side by side, squeezed at the edges as you swipe"),
    CENTRE("centre", "Centre", "One large cover in the middle as you swipe, the ones beside it peeking in"),
    LEAD("lead", "Lead", "One large cover from the edge, the next one peeking in after it"),
    PLAIN("plain", "Plain", "A card for each, its cover on top and its name under it");

    /** This type, or the one that does a retired one's job. */
    val now: HomeLook get() = when (this) { BIG -> BANNER; BUTTON -> GRID; COVER_ROWS -> LIST; else -> this }

    /** Whether a row can still be this type. */
    val kept: Boolean get() = now == this

    companion object {
        /** The rows that come as a Hero: one of their things is the one to play now. */
        private val HERO_ROWS = setOf(HomeSection.TODAY, HomeSection.CAROUSEL, HomeSection.BOOKS, HomeSection.PODCASTS)

        /** The other rows Siansa Beats fills when it makes Home's mixes ([beats]): they come as its carousel. */
        private val BEATS_ROWS = setOf(HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU) + HomeSection.SHOWN

        /** The types a row can be, in the order to swipe through them: covers to look at, cards to swipe through, and many at once. */
        val OFFERED: List<HomeLook> = listOf(BANNER, CAROUSEL, TILES, STORIES, SPOTLIGHT, WIDE, COVER_GRID, LIST, GRID, BROWSE, STRIP, CENTRE, LEAD, PLAIN)

        /** Material 3's own types: they take nothing from Home's Colour, its Intensity or a row's picture and names choices. */
        val MATERIAL: Set<HomeLook> = setOf(BROWSE, STRIP, CENTRE, LEAD, PLAIN)

        /** The look [section] comes in; [beats] while Siansa Beats fills it. */
        fun default(section: HomeSection, beats: Boolean = false): HomeLook = when {
            section in HERO_ROWS || section.ownCard -> BANNER
            section == HomeSection.ON_THIS_DAY -> STORIES
            beats && section in BEATS_ROWS -> CAROUSEL
            section == HomeSection.QUICK -> GRID
            else -> TILES
        }

        /** The look [section] shows for what's [saved]; the one it comes in with nothing saved. */
        fun of(section: HomeSection, saved: HomeLook?, beats: Boolean = false): HomeLook = saved?.now ?: default(section, beats)

        /** Whether [section] came as a carousel when nothing was chosen, before For now came as a Hero. */
        internal fun cameAsCarousel(section: HomeSection): Boolean = section == HomeSection.CAROUSEL || section in BEATS_ROWS

        /** Reads the saved looks ("recent:list,added:banner"); unknown sections and looks are dropped. */
        fun parse(saved: String?): Map<HomeSection, HomeLook> {
            if (saved.isNullOrBlank()) return emptyMap()
            return saved.split(',').mapNotNull { pair ->
                val (section, look) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val s = HomeSection.entries.firstOrNull { it.id == section.trim() } ?: return@mapNotNull null
                val l = entries.firstOrNull { it.id == look.trim() } ?: return@mapNotNull null
                if (s.lookable) s to l else null
            }.toMap()
        }

        /** The most tiles of a [GRID] row, and the choices: up to four rows of two, as Shortcuts. */
        const val GRID_MOST = 8
        val GRID_SIZES = listOf(2, 4, 6, 8)

        /** How many cards a row that's swiped may have, and the stops its cog offers: each has a cover to fetch, and the title opens the rest. */
        const val MOST = 50
        val MOST_STOPS = listOf(5, 10, 15, 20, 30, 40, MOST)

        /**
         * How many [section]'s row comes with. Those picked out of the whole library are short, as their title opens a longer
         * list; every other has all it holds, up to [MOST].
         */
        fun mostOf(section: HomeSection): Int = when (section) {
            HomeSection.ARTIST_RADIOS -> 10
            HomeSection.RECENT -> 15
            HomeSection.ADDED, HomeSection.RANDOM -> 20
            else -> MOST
        }

        /** Reads the rows' own How many ("recent:30,books:10"); unknown sections and numbers that aren't a stop are dropped. */
        fun parseMost(saved: String?): Map<HomeSection, Int> = saved.orEmpty().split(',').mapNotNull { pair ->
            val section = HomeSection.entries.firstOrNull { it.id == pair.substringBefore(':').trim() } ?: return@mapNotNull null
            pair.substringAfter(':', "").trim().toIntOrNull()?.takeIf { it in MOST_STOPS }?.let { section to it }
        }.toMap()

        /** Reads the saved grid sizes ("recent:4,genres:8"); unknown sections and sizes out of 2..8 are dropped. */
        fun parseGridSizes(saved: String?): Map<HomeSection, Int> {
            if (saved.isNullOrBlank()) return emptyMap()
            return saved.split(',').mapNotNull { pair ->
                val (section, n) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val s = HomeSection.entries.firstOrNull { it.id == section.trim() } ?: return@mapNotNull null
                val size = n.trim().toIntOrNull()?.takeIf { it in 2..GRID_MOST } ?: return@mapNotNull null
                s to size
            }.toMap()
        }

        fun formatGridSizes(sizes: Map<HomeSection, Int>): String =
            HomeSection.entries.mapNotNull { s -> sizes[s]?.let { "${s.id}:$it" } }.joinToString(",")

        fun format(looks: Map<HomeSection, HomeLook>): String =
            HomeSection.entries.mapNotNull { s -> looks[s]?.let { "${s.id}:${it.id}" } }.joinToString(",")
    }
}

/**
 * Whether moving a row from [from] to [to] changes which row is first on screen ([firstVisible]) (#614). A lazy list
 * keeps the row that was first in place by its key, so moving a row up to the top would leave the moved row above the
 * screen, out of sight: the list then has to be told to stay where it is, by position.
 */
fun movesFirstVisible(from: Int, to: Int, firstVisible: Int): Boolean = from != to && (from == firstVisible || to == firstVisible)

/** [this] with the item at [from] moved to [to]; the same list if either is out of range. */
fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from == to || from !in indices || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * A [HomeLook.COVER_GRID] row's size (#1263): [columns] across the screen, [rows] down; each card a square as wide as a
 * column, with its own picture (an album's cover, a mix's four covers, an artist's round photo).
 */
data class CoverGridSize(val columns: Int, val rows: Int) {
    /** How many cards it shows. */
    val count: Int get() = columns * rows

    /** Names show under the pictures up to [NAMED_COLUMNS] columns; more make the squares too small for them. */
    val named: Boolean get() = columns <= NAMED_COLUMNS

    val label: String get() = "$columns×$rows"

    /**
     * This size on a phone, which has room for [NAMED_COLUMNS] columns with their names: one of more keeps about as
     * many covers, in more rows. The TV has them all.
     */
    val onPhone: CoverGridSize get() = if (columns <= NAMED_COLUMNS) this
        else CoverGridSize(NAMED_COLUMNS, ((count + NAMED_COLUMNS - 1) / NAMED_COLUMNS).coerceIn(ROWS))

    companion object {
        val COLUMNS = 2..6
        val ROWS = 1..6
        const val NAMED_COLUMNS = 3
        /** The columns to choose from on a phone. */
        val PHONE_COLUMNS = 2..NAMED_COLUMNS
        val DEFAULT = CoverGridSize(3, 2)

        /** Reads the saved sizes ("recent:3x2,radios:5x3", columns by rows); unknown sections and sizes are dropped. */
        fun parse(saved: String?): Map<HomeSection, CoverGridSize> {
            if (saved.isNullOrBlank()) return emptyMap()
            return saved.split(',').mapNotNull { pair ->
                val (section, size) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val s = HomeSection.entries.firstOrNull { it.id == section.trim() } ?: return@mapNotNull null
                val (c, r) = size.trim().split('x').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: return@mapNotNull null
                if (c in COLUMNS && r in ROWS) s to CoverGridSize(c, r) else null
            }.toMap()
        }

        fun format(sizes: Map<HomeSection, CoverGridSize>): String =
            HomeSection.entries.mapNotNull { s -> sizes[s]?.let { "${s.id}:${it.columns}x${it.rows}" } }.joinToString(",")
    }
}

/**
 * A look's own way of laying its row out, one per row and kept with it: Shortcuts as tiles or a slim card
 * ([HomeLook.GRID]), a grid with one featured, a hero alone or with the row's next three under it, wide cards with or
 * without Play. A row whose look isn't the variant's [look] draws as it otherwise would. As with the looks, a layout
 * that's [kept] no more is read as the nearest one ([now]).
 */
enum class LookVariant(val id: String, val label: String, val look: HomeLook) {
    TWO("two", "Two a row", HomeLook.GRID),
    /** Two a row, each one's picture small on its tile, with room round it. */
    INSET("inset", "Two a row, small picture", HomeLook.GRID),
    /** Retired: too small to show a cover well. */
    THREE("three", "Three a row", HomeLook.GRID),
    BIG("big", "Big tiles", HomeLook.GRID),
    CHIPS("chips", "Pill chips", HomeLook.GRID),
    /** One slim card as wide as the page, with Play at its end. */
    WIDE("wide", "Slim, with Play", HomeLook.GRID),
    EVEN("even", "Even", HomeLook.COVER_GRID),
    FEATURED("featured", "One featured", HomeLook.COVER_GRID),
    /** Retired: a card with the first covers fanned. */
    CARD("card", "Card", HomeLook.BANNER),
    HERO("hero", "On its own", HomeLook.BANNER),
    HERO_THREE("hero3", "With the next three", HomeLook.BANNER),
    /** Retired: four cards' names were too small to read. */
    HERO_FOUR("hero4", "Hero and 4 cards", HomeLook.BANNER),
    /** The card a row comes with ([HomeSection.ownCard]), named for what's on it ([labelFor]). */
    OWN("own", "With its pages", HomeLook.BANNER),
    WITH_PLAY("with_play", "With Play", HomeLook.WIDE),
    NO_PLAY("no_play", "Without Play", HomeLook.WIDE);

    /** This layout, or the nearest one to a retired one. */
    val now: LookVariant get() = when (this) { THREE, BIG, CHIPS -> TWO; CARD, HERO_FOUR -> HERO_THREE; else -> this }

    val kept: Boolean get() = now == this

    /** How many of the row's next things a hero lists under it; 0 for a look without. */
    val rowsUnder: Int get() = if (now == HERO_THREE) 3 else 0

    /** What it's called under [section]'s cog. */
    fun labelFor(section: HomeSection): String = when {
        this != OWN -> label
        section.part == HomeSection.PORTAL_HEADING -> "With its numbers"
        section.part == HomeSection.PORTAL_MAP -> "With the map"
        else -> label
    }

    companion object {
        /** The variants of [look] a row can have; with the card it comes with first, for a [section] that has one. */
        fun of(look: HomeLook, section: HomeSection? = null): List<LookVariant> =
            entries.filter { it.look == look && it.kept && (it != OWN || section?.ownCard == true) }.sortedByDescending { it == OWN }

        /** The variant [look] comes in, null for a look without any: a hero has the next three under it, or is the card [section] comes with. */
        fun default(look: HomeLook, section: HomeSection? = null): LookVariant? = when {
            look != HomeLook.BANNER -> of(look).firstOrNull()
            section?.ownCard == true -> OWN
            else -> HERO_THREE
        }

        /** The variant [look] shows for what's [saved]: that, when it's one of the look's; else the one it comes in. */
        fun shown(look: HomeLook, saved: LookVariant?, section: HomeSection? = null): LookVariant? = saved?.now?.takeIf { it.look == look } ?: default(look, section)

        /** Reads the saved variants ("quick:chips,made_for_you:featured"); unknown sections and variants are dropped. */
        fun parse(saved: String?): Map<HomeSection, LookVariant> {
            if (saved.isNullOrBlank()) return emptyMap()
            return saved.split(',').mapNotNull { pair ->
                val (section, id) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val s = HomeSection.entries.firstOrNull { it.id == section.trim() } ?: return@mapNotNull null
                val v = entries.firstOrNull { it.id == id.trim() } ?: return@mapNotNull null
                s to v
            }.toMap()
        }

        fun format(variants: Map<HomeSection, LookVariant>): String =
            HomeSection.entries.mapNotNull { s -> variants[s]?.let { "${s.id}:${it.id}" } }.joinToString(",")
    }
}

/**
 * A row's card type with the layout and the size saved beside it, as Home has them now. What was saved before there were
 * six types comes back as the nearest of them ([of]), so an older backup's Home still looks like itself. A row saved
 * since then is left as it is.
 */
data class HomeCard(val look: HomeLook?, val variant: LookVariant?, val size: CrateSize) {
    companion object {
        /**
         * What [look], [variant] and [size] are now. The smaller carousels were tiles in all but name, so they are:
         * the compact one's covers were as big as a big tile, the small one's as a small one. A carousel has one size,
         * so one saved with another is from before. [carousel]: with no [look] saved, the row came as a carousel.
         */
        fun of(look: HomeLook?, variant: LookVariant?, size: CrateSize, carousel: Boolean = false): HomeCard = when {
            look == HomeLook.BUTTON -> HomeCard(HomeLook.GRID, LookVariant.WIDE, size.now)
            size != CrateSize.BIG && (look == HomeLook.CAROUSEL || (look == null && carousel)) ->
                HomeCard(HomeLook.TILES, variant?.now, if (size == CrateSize.SMALL) CrateSize.SMALL else CrateSize.BIG)
            else -> HomeCard(look?.now, variant?.now, size.now)
        }
    }
}

/**
 * How a card's picture shows, per row, under its cog
 * in Arrange Home. [AUTO] is how it was: four covers two by two, now only when they sit well together.
 */
enum class PictureStyle(val id: String, val label: String, val blurb: String) {
    AUTO("auto", "Auto", "Mosaic when its covers sit well together, else one cover"),
    MOSAIC("mosaic", "Mosaic", "Four covers"),
    COVER("cover", "One cover", "Its top album"),
    // The sleek ones (the loud colour cards didn't suit the app): black first,
    // its colour as a hint. Ink keeps Colour's id, so a row set to Colour shows Ink.
    // Round three (after Apple Music and Tidal). Aura keeps
    // Colour's id, so a row set to Colour or Ink shows Aura; a row set to Line goes back to Auto.
    AURA("colour", "Aura", "Its colours drifting, slow for a calm mix, quicker for a loud one"),
    FROST("frost", "Frost", "Its cover blurred and breathing, its name on glass"),
    POSTER("poster", "Poster", "Its covers washed in one bold colour, its name in heavy type"),
    GLOW("glow", "Glow", "One cover on its own light"),
    PILE("pile", "Stickers", "Its covers stuck on at angles"),
    TAPED("taped", "Taped", "Its covers taped on paper"),
    // Shape (issue #153) was taken out on 27 Nov: a row set to it shows Auto.
    CUTOUTS("cutouts", "Cut-outs", "Circles and squares, like a scrapbook"),
    // A choice of its own: only this look shows the cover Siansa Beats drew; every other is made of the albums' covers.
    // Offered on the rows Siansa Beats fills, and what they come with ([shown]). A card that has none (an older Siansa
    // Beats) shows Auto.
    BEATS("beats", "Siansa Beats", "The cover Siansa Beats drew for the mix"),
    // On this day's own two ([MEMORIES]): it knows who you played most then, and each of its cards has a colour of its own.
    ARTISTS("artists", "Artists", "The artist you played most then"),
    PLAIN("plain", "Colour alone", "No picture, its colour alone");

    /**
     * Whether the glass look keeps this choice (docs/glass/states.md): the ones that show covers as they are, or none.
     * Those that paint the card in colours or paper of their own are read as [now].
     */
    val kept: Boolean get() = this == AUTO || this == MOSAIC || this == COVER || this == BEATS || this in MEMORIES

    /** This choice, or what a retired one is read as: [AUTO]. */
    val now: PictureStyle get() = if (kept) this else AUTO

    /** What a row shows with this choice: one Siansa Beats fills ([beats]) comes with the covers it drew, not with [AUTO]. */
    fun shown(beats: Boolean): PictureStyle = if (beats && now == AUTO) BEATS else now

    /** How a card draws the picture it's given: with [MEMORIES] the row hands over an artist's photo, or none, and that's shown as it is. */
    val drawn: PictureStyle get() = if (this in MEMORIES) AUTO else now

    companion object {
        /** The choices On this day alone has. */
        val MEMORIES: Set<PictureStyle> get() = setOf(ARTISTS, PLAIN)

        /** Reads the saved styles ("made_for_you:glow,quick:colour"); unknown sections and styles are dropped. */
        fun parse(saved: String?): Map<HomeSection, PictureStyle> {
            if (saved.isNullOrBlank()) return emptyMap()
            return saved.split(',').mapNotNull { pair ->
                val (section, id) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val s = HomeSection.entries.firstOrNull { it.id == section.trim() } ?: return@mapNotNull null
                val v = entries.firstOrNull { it.id == id.trim() } ?: return@mapNotNull null
                s to v
            }.toMap()
        }

        fun format(styles: Map<HomeSection, PictureStyle>): String =
            HomeSection.entries.mapNotNull { s -> styles[s]?.takeIf { it != AUTO }?.let { "${s.id}:${it.id}" } }.joinToString(",")
    }
}

/**
 * Where Home's cards take their colour from: one choice for all of Home, and a row's own when it has one.
 * [NONE] is no colour at all: a card is a box in the theme's Boxes colour, or with its words on its picture no box, the
 * picture going out into the page. [COVERS] is the picture on the card, and [GLOW] all of that picture's colours as soft
 * lights, as behind now playing.
 */
enum class PictureColours(val id: String, val label: String) {
    NONE("none", "None"),
    COVERS("covers", "From the cover"),
    GLOW("glow", "Glow"),
    /** Its picture's colours as soft lights too, calmer: the main one leads, and quiet colours stay quiet. */
    AURA("aura", "Aura"),
    /** Retired: the card's colour darker over its bottom third. A shade, not a colour: read as [COVERS]. */
    FADE("fade", "Fade"),
    /**
     * Retired: the moods of a card's songs. Only mixes had any, each had to be asked for while Home was drawn, and an
     * album kept its cover's colour anyway. Kept to read what was saved with it: read as [COVERS].
     */
    MOOD("mood", "Mood"),
    /** Retired: fixed sets of colours, the same on every card. Kept to read a card of your own saved with one. */
    SIANSA("siansa", "Siansa"),
    MONO("mono", "Mono");

    /** Whether the glass look keeps this choice (docs/glass/states.md): not a fixed set, the same on every card. */
    val kept: Boolean get() = this == NONE || this == COVERS || lights

    /** Whether its cards are painted in soft lights: [GLOW] and [AURA]. */
    val lights: Boolean get() = this == GLOW || this == AURA

    /** This choice, or what a retired one is read as: [COVERS]. */
    val now: PictureColours get() = if (kept) this else COVERS

    companion object {
        /** The choices offered. */
        val OFFERED: List<PictureColours> = entries.filter { it.kept }

        fun of(id: String?): PictureColours = OFFERED.firstOrNull { it.id == id } ?: COVERS

        /** Reads the rows' own colours ("made_for_you:mood,quick:covers"); unknown sections and colours, and retired ones, are dropped: those rows follow Home. */
        fun parse(saved: String?): Map<HomeSection, PictureColours> {
            if (saved.isNullOrBlank()) return emptyMap()
            return saved.split(',').mapNotNull { pair ->
                val (section, id) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val s = HomeSection.entries.firstOrNull { it.id == section.trim() } ?: return@mapNotNull null
                val v = OFFERED.firstOrNull { it.id == id.trim() } ?: return@mapNotNull null
                s to v
            }.toMap()
        }

        fun format(rows: Map<HomeSection, PictureColours>): String =
            HomeSection.entries.mapNotNull { s -> rows[s]?.let { "${s.id}:${it.id}" } }.joinToString(",")

        /**
         * The rows' own colours as they are now, from when a row had two: where its pictures' colours came from ([rows]),
         * and a card colour that won over it ([cardColours], "today:plum,quick:cover": fixed colours and the cover's own,
         * gone, so those rows follow Home). On this day's Colour by mood from then is gone with Mood: it follows Home.
         */
        fun fromBefore(rows: Map<HomeSection, PictureColours>, cardColours: String?): Map<HomeSection, PictureColours> {
            val coloured = cardColours.orEmpty().split(',').map { it.substringBefore(':').trim() }.toSet()
            return rows.filterKeys { it.id !in coloured }
        }
    }
}

/**
 * Where a row's cards show their names (the same choice for every kind of card): [AUTO] as each look
 * does by itself, under the picture, or on it.
 */
enum class CardNames(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    UNDER("under", "Under the picture"),
    ON("on", "On the picture");

    /**
     * This choice for a row showing [picture]: a mix's cover by Siansa Beats has its name on it unless the row puts
     * it under, so there are two places to choose from ([forPicture]).
     */
    fun shown(picture: PictureStyle): CardNames = if (this == AUTO && picture.now == PictureStyle.BEATS) ON else this

    companion object {
        /** The places a row showing [picture] can put its names. */
        fun forPicture(picture: PictureStyle): List<CardNames> = if (picture.now == PictureStyle.BEATS) listOf(ON, UNDER) else entries

        fun parse(saved: String?): Map<HomeSection, CardNames> {
            if (saved.isNullOrBlank()) return emptyMap()
            return saved.split(',').mapNotNull { pair ->
                val (section, id) = pair.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                val s = HomeSection.entries.firstOrNull { it.id == section.trim() } ?: return@mapNotNull null
                val v = entries.firstOrNull { it.id == id.trim() } ?: return@mapNotNull null
                s to v
            }.toMap()
        }

        fun format(chosen: Map<HomeSection, CardNames>): String =
            HomeSection.entries.mapNotNull { s -> chosen[s]?.takeIf { it != AUTO }?.let { "${s.id}:${it.id}" } }.joinToString(",")
    }
}
