package app.siansa.mix

import app.siansa.data.Mix

/**
 * When Home makes and shows the daily mixes (issue #486). A user's mixes stay as they were made: they're made again
 * only when the user asks (refresh) or when the vibe's own rules call for one (a new day, a new vibe for the hour),
 * never because the source filter shows other music. AI mixes need AudioMuse-AI; without it they're hidden.
 */
object MixRules {
    /** What a mix's line ends with when Siansa Beats picked its songs (issue #2025). */
    const val PICKED_BY_BEATS = "Picked by Siansa Beats."

    /** A mix's [line] with who picked its songs after it: the line keeps its own ending, or gets a full stop. */
    fun pickedBySiansaBeats(line: String): String {
        val own = line.trim()
        return when {
            own.isEmpty() -> PICKED_BY_BEATS
            own.last() in ".!?…" -> "$own $PICKED_BY_BEATS"
            else -> "$own. $PICKED_BY_BEATS"
        }
    }

    /**
     * Whether a vibe's mix is Home's Today's mix: asked for as that ([asTodays]), or the mix of the vibe for this
     * hour ([hoursVibe]), which Today's mix is by its id. Other vibes' mixes and the carousels' are picked on the phone.
     */
    fun isTodaysMix(asTodays: Boolean, vibe: String, hoursVibe: String?): Boolean = asTodays || vibe == hoursVibe

    /**
     * Whether Siansa Beats' pick makes the mix: at least half the songs [asked] for are in the music shown
     * ([resolved]), as for a mix found by sound on the phone. Fewer, and the phone picks.
     */
    fun beatsPickIsEnough(resolved: Int, asked: Int): Boolean = resolved > 0 && resolved * 2 >= asked

    /** Vibe mixes (today's mix, the carousel, the vibe tiles): only with AudioMuse set up for the user in use. */
    fun showsAiMixes(audioMuseReady: Boolean): Boolean = audioMuseReady

    /** A mix from your listening: those that need AudioMuse (Your sound, Discover for you) only with it. */
    fun showsPersonal(kind: MixGenerator.Personal, audioMuseReady: Boolean, smoothOn: Boolean = true): Boolean =
        (audioMuseReady || !kind.needsAudioMuse) && (kind != MixGenerator.Personal.SMOOTH || smoothOn)

    /**
     * The mixes from your listening that stand in [row] of Home when this phone makes Home's mixes, grouped as Siansa
     * Beats groups its own (issue #1353): **Made for you**
     * has the kinds of music you play most (Your sound, as Beats' own "each with more like it"); **More of you** has
     * On repeat and Discover for you (as Beats' On repeat, Rediscover and New for you). None in any other row.
     */
    fun personalIn(row: app.siansa.data.HomeSection): List<MixGenerator.Personal> = when (row) {
        app.siansa.data.HomeSection.MADE_FOR_YOU -> listOf(MixGenerator.Personal.SOUND)
        app.siansa.data.HomeSection.MORE_OF_YOU -> listOf(MixGenerator.Personal.REPEAT, MixGenerator.Personal.DISCOVER, MixGenerator.Personal.SMOOTH)
        else -> emptyList()
    }

    /**
     * Its tile on Home: hidden once making it said there isn't enough to go on ([notEnough], e.g. On repeat without
     * plays in the last 30 days, issue #495), unless a mix of it was made today anyway.
     */
    fun showsPersonalTile(kind: MixGenerator.Personal, audioMuseReady: Boolean, madeToday: Boolean, notEnough: Boolean, smoothOn: Boolean = true): Boolean =
        showsPersonal(kind, audioMuseReady, smoothOn) && (madeToday || !notEnough)

    /**
     * Today's mixes Home lists: made [today], for a vibe that applies now ([applicableIds]) or from your listening
     * ([personalIds]), whatever music was shown when they were made.
     */
    fun todays(mixes: List<Mix>, today: String, personalIds: Set<String>, applicableIds: Set<String>): List<Mix> =
        mixes.filter { m -> m.date == today && (m.selectorId in personalIds || m.selectorId in applicableIds) }

    /**
     * Home's "Today's mix" without making one (beta testers #37): the mix of this hour's vibe ([currentId]) when
     * it was made today, otherwise the vibe mix made last today ([vibeIds]), so the mix you have stays when the
     * hour's vibe moves on. Null before the day's first: then it's made. A new one otherwise only with ↻.
     */
    fun todaysMix(mixes: List<Mix>, today: String, currentId: String?, vibeIds: Set<String>): Mix? {
        val made = mixes.filter { it.date == today && it.selectorId in vibeIds }
        return made.firstOrNull { it.selectorId == currentId } ?: made.maxByOrNull { it.createdAt }
    }

    /**
     * Home's "Today's mix" by the Auto update setting (issue #776):
     * - **on**: it follows the time of day. The mix of this hour's vibe ([currentId]) when it was made today;
     *   null otherwise, so one is made as the day or the hour's vibe moves on.
     * - **off**: the mix made last with ↻ stays, whatever the day or the hour, until ↻ again: the newest vibe mix
     *   there is. Null only when none was ever made.
     */
    fun todaysMixBy(autoUpdate: Boolean, mixes: List<Mix>, today: String, currentId: String?, vibeIds: Set<String>): Mix? {
        val vibeMixes = mixes.filter { it.selectorId in vibeIds }
        return if (autoUpdate) vibeMixes.firstOrNull { it.date == today && it.selectorId == currentId }
        else vibeMixes.maxByOrNull { it.createdAt }
    }
}
