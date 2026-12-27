package app.siansa.data

import android.content.SharedPreferences
import app.siansa.log.AppLog

/** Where a row's colours were kept before there was one Colour ([SettingsRepository]). */
private val COLOURS_BEFORE = listOf("home_card_look", "home_card_looks", "listen_colour", "on_this_day_mood", "on_this_day_picture")
/** Where On this day's look was kept before its cog was every row's ([SettingsRepository]). */
private val MEMORIES_BEFORE = listOf("on_this_day_style", "on_this_day_of", "on_this_day_artists", "on_this_day_play")
private const val PORTAL_ROWS = "home_portal_rows"
private const val SHORTCUTS_PLAIN = "home_shortcuts_plain"

/**
 * Settings kept in a way there is no more, brought to how they're kept now, in [prefs] too. [SettingsRepository] asks
 * [asNow] each time the settings are read.
 */
internal class SettingsFromBefore(private val prefs: SharedPreferences) {
    /** [read] with everything from before as it is now, each step on the one before it. */
    fun asNow(read: AppSettings): AppSettings =
        read.let(::portalRowsOnce).let(::cardTypesNow).let(::rowColoursNow).let(::memoriesNow).let(::shortcutsPlainOnce)

    /**
     * The Portal's rows leave Home once ([HomeSection.withPortalRows]): its parts start hidden. Noted in the settings,
     * so a row pinned back stays.
     */
    private fun portalRowsOnce(read: AppSettings): AppSettings {
        if (prefs.getBoolean(PORTAL_ROWS, false)) return read
        val hidden = HomeSection.withPortalRows(read.homeHidden)
        prefs.edit().putBoolean(PORTAL_ROWS, true).putString("home_hidden", HomeSection.formatHidden(hidden)).apply()
        return read.copy(homeHidden = hidden)
    }

    /**
     * Each row's card type, layout and size as Home has them now ([HomeCard]), kept that way: a type, layout or size
     * there is no more is saved as the nearest one. Asked every time the settings are read, as a backup from before can
     * bring one back; there's nothing to change once it's done.
     */
    private fun cardTypesNow(read: AppSettings): AppSettings {
        val now = read.withCardTypesNow()
        if (now == read) return read
        prefs.edit().putString("home_looks", HomeLook.format(now.homeLooks)).putString("home_variants", LookVariant.format(now.homeVariants))
            .putString("home_carousel_compact", HomeSection.formatHidden(now.homeCarouselCompact))
            .putString("home_carousel_small", HomeSection.formatHidden(now.homeCarouselSmall)).apply()
        val changed = HomeSection.entries.filter { read.homeLooks[it] != now.homeLooks[it] || read.homeVariants[it] != now.homeVariants[it] || read.carouselSize(it) != now.carouselSize(it) }
        AppLog.i("Home", "Card types from before as they are now: " + changed.joinToString { "${it.id} ${read.homeLooks[it]?.id ?: "as it came"} to ${now.homeLooks[it]?.id ?: "as it comes"}" })
        return now
    }

    /**
     * Shortcuts come without a colour ([PictureColours.NONE]): boxes in the theme's own. Given once to a row that has no
     * colour of its own, and noted, so one set back to As Home stays so.
     */
    private fun shortcutsPlainOnce(read: AppSettings): AppSettings {
        if (prefs.getBoolean(SHORTCUTS_PLAIN, false)) return read
        val rows = if (HomeSection.QUICK in read.homeRowColours) read.homeRowColours else read.homeRowColours + ROWS_AS_THEY_COME
        prefs.edit().putBoolean(SHORTCUTS_PLAIN, true).putString("home_picture_colours", PictureColours.format(rows)).apply()
        return read.copy(homeRowColours = rows)
    }

    /**
     * One Colour for each row, or none of its own ([PictureColours.fromBefore]): the card colours, Your listening's own and
     * On this day's Colour by mood from before are read once and let go. Asked every time the settings are read, as a
     * backup from before can bring them back.
     */
    private fun rowColoursNow(read: AppSettings): AppSettings {
        val before = COLOURS_BEFORE.filter { prefs.contains(it) }
        if (before.isEmpty()) return read
        val rows = PictureColours.fromBefore(read.homeRowColours, prefs.getString("home_card_looks", null))
        prefs.edit().putString("home_picture_colours", PictureColours.format(rows)).also { edit -> before.forEach { edit.remove(it) } }.apply()
        AppLog.i("Home", "Card colours from before as they are now: " + rows.entries.joinToString { "${it.key.id} ${it.value.id}" }.ifEmpty { "every row as Home" })
        return read.copy(homeRowColours = rows)
    }

    /**
     * On this day's cog is every row's: its style is its card type, whose pictures it showed its Pictures, and Wide's Play
     * button that type's layout. Read once and let go, as [rowColoursNow]'s are.
     */
    private fun memoriesNow(read: AppSettings): AppSettings {
        val before = MEMORIES_BEFORE.filter { prefs.contains(it) }
        if (before.isEmpty()) return read
        val row = HomeSection.ON_THIS_DAY
        // Prints was Spotlight's name before, and Both, there for an afternoon, the artists.
        val look = when (prefs.getString("on_this_day_style", null)) { "spotlight", "prints" -> HomeLook.SPOTLIGHT; "wide" -> HomeLook.WIDE; else -> null }
        val picture = when (prefs.getString("on_this_day_of", null) ?: if (prefs.getBoolean("on_this_day_artists", false)) "artists" else "albums") {
            "artists", "both" -> PictureStyle.ARTISTS
            "colour" -> PictureStyle.PLAIN
            else -> null
        }
        val variant = LookVariant.NO_PLAY.takeIf { !prefs.getBoolean("on_this_day_play", true) }
        val now = read.copy(
            homeLooks = read.homeLooks + listOfNotNull(look?.let { row to it }),
            homePictures = read.homePictures + listOfNotNull(picture?.let { row to it }),
            homeVariants = read.homeVariants + listOfNotNull(variant?.let { row to it }),
        )
        prefs.edit().putString("home_looks", HomeLook.format(now.homeLooks)).putString("home_pictures", PictureStyle.format(now.homePictures))
            .putString("home_variants", LookVariant.format(now.homeVariants)).also { edit -> before.forEach { edit.remove(it) } }.apply()
        AppLog.i("Home", "On this day's look from before as it is now: " + listOfNotNull(look?.label ?: "Stories", picture?.label, variant?.label).joinToString(", "))
        return now
    }
}
