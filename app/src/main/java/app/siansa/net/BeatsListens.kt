package app.siansa.net

import app.siansa.data.AppSettings
import app.siansa.data.Song
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Listens sent to Siansa Beats (0.29, it keeps the listening history itself, with a page for it,
 * and can send listens on to Last.fm): "Scrobble to Siansa Beats" in Settings › Scrobbling & history, offered once Siansa Beats
 * is set up and says it takes listens.
 *
 * A listen carries the song's id on the music server (Siansa Beats knows the song by it, on Navidrome, Emby and
 * Jellyfin alike), what it's called (kept as the history's own, so it stays readable when the song leaves the
 * library), and the listener: the name signed in with on the music server, so two people have a history each.
 */
object BeatsListens {
    const val PATH = "/api/v1/listens"
    const val NOW = "/api/v1/listens/now"
    const val LOVES = "/api/v1/loves"

    /** Songs left before they counted as a listen (Siansa Beats 0.64). */
    const val SKIPS = "/api/v1/skips"

    /** A listener's listens one by one, for the phone's own history (Siansa Beats 1.4.6). */
    const val SINCE = "/api/v1/listens/since"

    /** What says that it takes listens and tells of them, among all it answers ([BeatsSound]): nothing of how songs sound. */
    val PATHS = setOf(PATH, SKIPS, SINCE)

    /** The listener's name for Siansa Beats: the music server's user name (none with an API key alone). */
    fun listener(settings: AppSettings): String = settings.navidromeUser.trim()

    /**
     * One finished listen, started at [startedAtSec], as Siansa Beats takes it. [albumArtist] (Siansa Beats 0.37) goes
     * on to Last.fm, which finds a collaboration's or a compilation's album, and its cover, by it (no pictures on Last.fm for songs credited "A • B").
     */
    fun listen(user: String, song: Song, startedAtSec: Long, albumArtist: String? = null): String = buildJsonObject {
        put("user", user)
        putJsonArray("listens") {
            addJsonObject {
                put("id", song.id)
                put("at", startedAtSec)
                put("artist", song.artist)
                put("title", song.title)
                if (song.album.isNotBlank()) put("album", song.album)
                if (!albumArtist.isNullOrBlank()) put("album_artist", albumArtist)
                if (song.durationSec > 0) put("duration", song.durationSec)
            }
        }
    }.toString()

    /**
     * One song left for another after [heardSec] seconds, before it counted as a listen, started at [startedAtSec].
     * Siansa Beats keeps only which song and when: its mixes weigh a skipped song less and don't bring it as a new find.
     */
    fun skip(user: String, song: Song, startedAtSec: Long, heardSec: Long): String = buildJsonObject {
        put("user", user)
        putJsonArray("skips") {
            addJsonObject {
                put("id", song.id)
                put("at", startedAtSec)
                put("heard", heardSec)
            }
        }
    }.toString()

    /** A heart given ([loved]) or taken back, which Siansa Beats passes on to Last.fm. */
    fun love(user: String, song: Song, loved: Boolean): String = buildJsonObject {
        put("user", user)
        put("id", song.id)
        put("artist", song.artist)
        put("title", song.title)
        put("loved", loved)
    }.toString()

    /** What's playing now. */
    fun now(user: String, song: Song, albumArtist: String? = null): String = buildJsonObject {
        put("user", user)
        put("id", song.id)
        put("artist", song.artist)
        put("title", song.title)
        if (song.album.isNotBlank()) put("album", song.album)
        if (!albumArtist.isNullOrBlank()) put("album_artist", albumArtist)
        if (song.durationSec > 0) put("duration", song.durationSec)
    }.toString()
}

/** Whether Siansa Beats is set up and takes listens (0.29 or newer), so the switch is offered. */
val AppSettings.beatsTakesListens: Boolean get() = beatsReady && BeatsSound.answers(BeatsListens.PATH)

/** Whether skips go to Siansa Beats with the listens: switched on, and it takes them (0.64 or newer). */
val AppSettings.beatsSkipsReady: Boolean get() = beatsScrobbleReady && BeatsSound.answers(BeatsListens.SKIPS)

/** Whether listens go to Siansa Beats: switched on, and it takes them. */
val AppSettings.beatsScrobbleReady: Boolean get() = scrobbleBeats && beatsTakesListens
