package app.siansa.data

/**
 * How songs are levelled. Smart picks for itself: one level for an album playing in order, the
 * album's for one album shuffled, each song's own otherwise.
 */
enum class ReplayGainMode(val label: String) { TRACK("Track"), ALBUM("Album"), OFF("Off"), SMART("Smart") }

/** The phone's top bar, with the clock and battery (issue #681, Settings › Design lab › Status bar). */
enum class TopBarStyle(val label: String, val hint: String) {
    CLEAR("See-through", "The app shows behind the phone's top bar."),
    BLACK("Black", "A black top bar, so nothing shows behind the clock and icons."),
    HIDDEN("Hidden", "Full screen: swipe down from the top to see the bar for a moment.");

    companion object {
        fun parse(value: String?): TopBarStyle = entries.firstOrNull { it.name == value } ?: CLEAR
    }
}

/** The floating bar's glass to begin with: a little of the page shows through, blurred. */
const val FLOATING_GLASS_DEFAULT = 30

/** How see-through the classic bar is at first, in percent: a little, so a page is felt under it and the tabs still read. */
const val CLASSIC_GLASS_DEFAULT = 10

/** The floating bar's mini player to begin with: halfway between slim and the classic one's size. */
const val FLOATING_MINI_SIZE_DEFAULT = 50

/** The bottom bar's look (Settings › Design lab › Navigation). */
enum class NavBarStyle(val id: String, val label: String, val hint: String) {
    CLASSIC("classic", "Classic", "Fixed to the bottom, as before"),
    FLOATING("floating", "Floating", "A rounded bar over the page, the mini player above it. Hold the mini player for Up next");

    companion object {
        fun of(id: String?): NavBarStyle = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/**
 * The colour of the chosen tab's name on the bar (Settings › Navigation), each bar with its own choice: [THEME], a
 * colour of the theme (its second one), as the Classic bar comes; [ACCENT], the accent, as the Floating bar comes; or
 * [PLAIN], the colour of the page's own words.
 */
enum class TabNameColour(val id: String, val label: String) {
    THEME("theme", "Theme"),
    ACCENT("accent", "Accent"),
    PLAIN("plain", "Plain");

    companion object {
        /** The colour saved as [id]; [otherwise] for none or a word it doesn't know: each bar's own first colour. */
        fun of(id: String?, otherwise: TabNameColour = THEME): TabNameColour = entries.firstOrNull { it.id == id } ?: otherwise
    }
}

/** "Your colour" starts as a teal until someone picks their own (issue #148). */
const val DEFAULT_THEME_SEED: Int = 0xFF0E9AA7.toInt()

/**
 * A fresh install's theme (issue #728 had Mono with Amber): Siansa's own colours, grey pages and
 * cards, and the accent matching the theme, which is Siansa's amber.
 */
const val DEFAULT_THEME_COLOURS = "SIANSA"
const val DEFAULT_THEME_SELECTION = "THEME"
const val DEFAULT_SURFACE_COLOUR = "GREY"
/** How far the boxes stand out from the background: 0 (barely) to 10; [SCHEME_BOX_LIGHT] is as the colour scheme has them. */
val BOX_LIGHT = 0..10
const val SCHEME_BOX_LIGHT = 2

/**
 * What an install starts with: the page and the boxes here, and the rest in [StartSettings]. Which one it started with is
 * kept with its settings ([SettingsRepository]), so a new one is for new installs: a phone that has Siansa already keeps the look it
 * has, and a restored backup brings back the look it was made with.
 */
enum class StartColours(val pureBlack: Boolean, val boxLight: Int) {
    /** The TV app, and every phone from before there was another: grey pages when dark, the boxes as the scheme has them. */
    GREY(pureBlack = false, boxLight = SCHEME_BOX_LIGHT),
    /** A phone's before [PHONE]: black pages when dark, with boxes that barely stand out. */
    BLACK(pureBlack = true, boxLight = 0),
    /** A new install on a phone: black pages with grey boxes that stand out, and [StartSettings]' values for the rest. */
    PHONE(pureBlack = true, boxLight = 8);

    companion object {
        /** The one kept as [saved]; with none kept, it's from before there was another. */
        fun of(saved: String?): StartColours = entries.firstOrNull { it.name == saved } ?: GREY
    }
}

/**
 * The accent when none was saved: "Match theme", on a fresh install and for someone who picked their colours
 * ([savedColours]) but never an accent alike.
 */
@Suppress("UNUSED_PARAMETER")
internal fun defaultSelectionFor(savedColours: String?): String = DEFAULT_THEME_SELECTION

/**
 * Home's Today's mix (issue #776). It's built from the vibe covering the hour (Mixes and vibes), and each
 * vibe has its own length, surprise and so on; a setting here that isn't null replaces the vibe's for Today's mix
 * only, so one place tunes the mix you see first, whatever vibe made it. [autoUpdate] off: the mix is made or
 * remade only when you ask (↻ on its tile), never by itself when the app opens or in the background.
 */
data class DailyMix(
    val autoUpdate: Boolean = true,
    /** Songs in the mix, or null for the vibe's own. */
    val length: Int? = null,
    /** Share from outside your usual sound, percent, or null for the vibe's own. */
    val surprise: Int? = null,
    /** Your this many most played songs stay out, or null for the vibe's own. */
    val leaveOutTopPlayed: Int? = null,
    /** Days before a song may come back, or null for the vibe's own. */
    val repeatDays: Int? = null,
) {
    fun clean(): DailyMix = copy(
        length = length?.coerceIn(LENGTHS.first(), LENGTHS.last()),
        surprise = surprise?.coerceIn(0, 100),
        leaveOutTopPlayed = leaveOutTopPlayed?.coerceIn(0, 80),
        repeatDays = repeatDays?.coerceIn(0, 30),
    )

    /** [vibe] with this mix's tuning over it, for Today's mix. */
    fun applyTo(vibe: Selector): Selector = vibe.copy(
        length = length ?: vibe.length,
        surprise = surprise ?: vibe.surprise,
        leaveOutTopPlayed = leaveOutTopPlayed ?: vibe.leaveOutTopPlayed,
        repeatDays = repeatDays ?: vibe.repeatDays,
    )

    /** Whether any tuning replaces the vibe's own. */
    val tuned: Boolean get() = length != null || surprise != null || leaveOutTopPlayed != null || repeatDays != null

    companion object {
        val LENGTHS = listOf(20, 30, 40, 60, 80)
        val LEAVE_OUT = listOf(0, 20, 50, 80)
        val REPEAT_DAYS = listOf(0, 1, 3, 7, 14)
    }
}

/** Whether covers move until it's set: on a phone, yes; on the TV app, no (issue #945). */
internal fun animatedCoversByDefault(tv: Boolean): Boolean = !tv

/** [ms] as a fade's length can be: within [AppSettings.FADE_MS], on a step of [AppSettings.FADE_STEP_MS]. */
internal fun fadeChoice(ms: Int): Int {
    val step = AppSettings.FADE_STEP_MS
    val stepped = ((ms.coerceIn(AppSettings.FADE_MS) + step / 2) / step) * step
    return stepped.coerceIn(AppSettings.FADE_MS)
}
