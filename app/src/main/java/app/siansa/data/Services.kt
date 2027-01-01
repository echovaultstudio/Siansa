package app.siansa.data

/**
 * What Siansa talks to besides the music server (Settings › Services): each can be switched off
 * there and is then left alone and shown nowhere. Last.fm and ListenBrainz keep their own switches
 * ([AppSettings.lastFmEnabled], [AppSettings.listenBrainzEnabled]); the rest go in [AppSettings.servicesOff].
 */
enum class Service(val id: String, val label: String, val gives: String) {
    BEATS("beats", "Siansa Beats", "Everything smart in one package: mixes, DJ mixes, radios, search by sound, genres, even volume, Discover, scrobbling and your listening history."),
    AUDIOMUSE("audiomuse", "AudioMuse-AI", "The sound of each song, similar music and the search by words, when there's no Siansa Beats."),
    BOOKS("books", "Audiobookshelf", "Audiobooks and podcasts, with your place in each."),
    LASTFM("lastfm", "Last.fm", "Your listening, scrobbled as you go."),
    LISTENBRAINZ("listenbrainz", "ListenBrainz / Koito", "Your listening, sent to ListenBrainz or a Koito of your own."),
    AI("ai", "AI", "Mix titles and sound searches in your own words, when Siansa Beats has no AI.");

    /** The name on a half-width tile, where "ListenBrainz / Koito" would be cut off. */
    val short: String get() = if (this == LISTENBRAINZ) "ListenBrainz" else label

    /** Which card on Connections sets it up. */
    val connection: String get() = when (this) {
        BEATS -> "beats"; AUDIOMUSE -> "audiomuse"; BOOKS -> "books"; AI -> "ai"; LASTFM, LISTENBRAINZ -> "scrobbling"
    }

    /** The page with this service's own settings: its card on Connections, opened, or Scrobbling & history. */
    val settingsRoute: String get() = if (connection == "scrobbling") "settings/scrobbling" else "settings/connections/$connection"

    companion object {
        /** Whether [service] is switched on in [s] (its login may still be missing: [setUp]). */
        fun on(s: AppSettings, service: Service): Boolean = when (service) {
            LASTFM -> s.lastFmEnabled
            LISTENBRAINZ -> s.listenBrainzEnabled
            else -> service.id !in s.servicesOff
        }

        /** Whether [service]'s login is there, on or off. */
        fun setUp(s: AppSettings, service: Service): Boolean = when (service) {
            BEATS -> s.beatsSetUp
            AUDIOMUSE -> s.audioMuseSetUp
            BOOKS -> s.booksSetUp
            LASTFM -> s.lastFmApiKey.isNotBlank() && s.lastFmSecret.isNotBlank()
            LISTENBRAINZ -> s.listenBrainzToken.isNotBlank()
            AI -> s.aiSetUp
        }
    }
}

/**
 * What the app can ask Siansa Beats for, each switched on Connections under its card. Scrobbling and loudness are switched by their own settings, which
 * their pages show too; these are the rest, all on until switched off ([AppSettings.beatsOff]).
 */
object BeatsUse {
    /** Beats and phrases for DJ mixes. */
    const val DJ = "dj"
    /** Genres by their sound, instead of the songs' tags. */
    const val GENRES = "genres"
    /** Songs like a song, the search by words, blends and "Your sound". */
    const val SOUND = "sound"
    /** Each song's voice and moods, in Flow. */
    const val MOODS = "moods"
    /** Home's mixes made from your listening (Siansa Beats 0.53), instead of your own carousels. */
    const val MIXES = "mixes"
}
