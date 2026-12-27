package app.siansa.data

import android.content.SharedPreferences

/**
 * What an install starts with where that isn't the app's own default ([AppSettings]), as the settings keep it, by the
 * start it's marked with ([StartColours]). Read in place of a setting that isn't saved, so nothing is written for it.
 *
 * A start that a release had is never changed here: the phones that began with it would change with it. New values
 * for new installs are a new [StartColours].
 */
internal object StartSettings {
    /** What sends something off the phone or needs Android's permission (crashes, weather, movement) isn't here: the setup asks. */
    private val PHONE: Map<String, Any> = mapOf(
        "home_order" to "notices,on_this_day,quick,today,carousel,cards,time_machine,made,more_of_you,radios,books,podcasts," +
            "rediscover,playlists,recent,artist_radios,added,genres,random",
        "home_hidden" to "books,radios,playlists,added,genres,random",
        // Made for you stays on Home once Siansa Beats makes the Portal: as if it had been pinned back.
        "home_portal_daily" to true,
        "home_looks" to "today:carousel,carousel:wide,podcasts:list,made:tiles,more_of_you:strip,on_this_day:plain,rediscover:strip",
        "home_pictures" to "quick:cover,carousel:beats,made:beats,more_of_you:beats,on_this_day:beats",
        "home_names" to "quick:on,carousel:under,made:on,more_of_you:on,on_this_day:under,radios:on",
        "home_picture_colours" to "quick:none,carousel:covers,on_this_day:none",
        "home_no_lines" to "carousel,made,more_of_you",
        "home_shortcuts" to 6,
        "listen_range" to "week",
        "notices" to "new_albums:pinned,liked:pinned",
        "home_menu" to "dice,arrange,play_on,sources",
        "theme_mode" to "DARK",
        "box_colour" to "GREY",
        "value_colour" to "ACCENT",
        "icon_shade" to "ACCENT",
        "notice_colours" to "GREEN,GREEN,ORANGE,RED",
        "glass_look" to "30,100,80,15,25,1,4,1,2,1,2,75",
        "star_ratings" to true,
        "nav_bar_style" to "floating",
        "floating_tab_name" to "plain",
        "floating_glass" to 20,
        "floating_mini_size" to 20,
        "untouched_playback" to true,
        "loudness_target" to -14,
        "loudness_source" to "PLUGIN",
        "fade_in_ms" to 150,
        "fade_out_ms" to 175,
        "crossfade" to "SMART",
        "crossfade_s" to 19,
        "blend_bars" to 16,
        "continuous_play" to "STEADY",
        "daily_auto" to false,
        "situation_light" to true,
        "situation_charging" to true,
        "song_cache_mb" to 0,
        "image_cache_mb" to 0,
        "scrobble_pct" to 40,
        "scrobble_beats" to true,
        "logging" to true,
    )

    fun of(start: StartColours): Map<String, Any> = if (start == StartColours.PHONE) PHONE else emptyMap()

    private val phoneCame: AppSettings by lazy {
        val nothingSaved = StartPrefs(null) { PHONE }
        val read = SettingsFiles(nothingSaved, StartPrefs(null) { emptyMap() }).load(StartColours.PHONE)
        read.copy(homeHidden = HomeSection.withPortalRows(read.homeHidden))
    }

    /** The settings an install with [start] came with, before anything was changed: what a Reset goes back to. */
    fun came(start: StartColours): AppSettings = if (start == StartColours.PHONE) phoneCame else AppSettings(startColours = start)
}

/** The settings as this install came with them ([StartSettings]). */
val AppSettings.came: AppSettings get() = StartSettings.came(startColours)

/** [saved], with [start]'s value where nothing is saved. Without [saved] it holds the start alone, and can't be written. */
internal class StartPrefs(private val saved: SharedPreferences?, private val start: () -> Map<String, Any>) : SharedPreferences {
    private inline fun <reified T> from(key: String, default: T, read: SharedPreferences.() -> T): T =
        if (saved != null && saved.contains(key)) saved.read() else start()[key] as? T ?: default

    override fun getString(key: String, default: String?): String? = from(key, default) { getString(key, default) }
    override fun getInt(key: String, default: Int): Int = from(key, default) { getInt(key, default) }
    override fun getBoolean(key: String, default: Boolean): Boolean = from(key, default) { getBoolean(key, default) }
    override fun getLong(key: String, default: Long): Long = from(key, default) { getLong(key, default) }
    override fun getFloat(key: String, default: Float): Float = from(key, default) { getFloat(key, default) }
    override fun getStringSet(key: String, default: MutableSet<String>?): MutableSet<String>? = from(key, default) { getStringSet(key, default) }

    /** Only what's saved: a start's value isn't. */
    override fun contains(key: String): Boolean = saved?.contains(key) == true
    override fun getAll(): MutableMap<String, *> = saved?.all ?: mutableMapOf<String, Any>()
    override fun edit(): SharedPreferences.Editor = checkNotNull(saved) { "A start's settings are only read" }.edit()
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        saved?.registerOnSharedPreferenceChangeListener(listener)
    }
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {
        saved?.unregisterOnSharedPreferenceChangeListener(listener)
    }
}
