package app.siansa.net

import app.siansa.data.AppSettings
import app.siansa.data.Service

/**
 * Who answers a question about how songs sound (issue #2020): Siansa Beats when it's set up and has the answer,
 * AudioMuse-AI otherwise when it's set up, else nobody. Every word a listener reads, and the log, takes the name from
 * here, so nothing names a service that wasn't the one asked.
 */
enum class SoundBy(val label: String, /** "Siansa Beats' songs", "AudioMuse-AI's songs". */ val whose: String) {
    BEATS("Siansa Beats", "Siansa Beats'"),
    AUDIOMUSE("AudioMuse-AI", "AudioMuse-AI's"),
    NOBODY("No sound service", "nobody's");

    companion object {
        /**
         * Who is asked for [path] (one of AudioMuse-AI's own paths, which the code asks by: `/api/clap/search`), or
         * with none about sound at all. The same order [AudioMuseApi] asks in.
         */
        fun of(s: AppSettings, path: String? = null): SoundBy = when {
            s.beatsSoundReady && (if (path == null) BeatsSound.available else BeatsSound.answers(path)) -> BEATS
            s.audioMuseReady -> AUDIOMUSE
            else -> NOBODY
        }

        /**
         * Why Siansa Beats doesn't answer [path] (or, with none, anything about sound), as it is: not set up,
         * switched off, without the songs' sound yet, its sound use switched off on its page (said after the sound:
         * without it that switch can't be turned on), or set up without this answer (too old for it). Null when it's
         * not set up and [setUp] is false (nothing to say of it).
         */
        fun beatsWhy(s: AppSettings, path: String? = null, setUp: Boolean = true): String? = when {
            !s.beatsSetUp -> "Siansa Beats isn't set up".takeIf { setUp }
            Service.BEATS.id in s.servicesOff -> "Siansa Beats is switched off"
            !BeatsSound.available -> "Siansa Beats doesn't have the songs' sound yet"
            !s.beatsSoundReady -> "Similar music and sound search is switched off for Siansa Beats (Settings › Services › Siansa Beats)"
            // It has the songs' sound, but not this answer: the search by words came with 0.26, the rest later.
            path == BeatsSound.WORDS -> "Siansa Beats doesn't search by words yet (that needs 0.26 or newer)"
            path != null -> "Siansa Beats doesn't answer this yet (it needs a newer version)"
            else -> "Siansa Beats doesn't have the songs' sound yet"
        }

        /**
         * Why nobody answers [path] (or, with none, anything about sound), each service as it is. While Siansa Beats
         * is on, it is the one meant and AudioMuse-AI isn't listed in Settings › Services, so only its reason is
         * said ([beatsWhy]). Otherwise both are: not set up, or switched off there. So the words never send someone
         * to set up what they already have, nor to a page that doesn't show it.
         */
        fun nobody(s: AppSettings, path: String? = null): String {
            if (s.beatsReady) return beatsWhy(s, path) ?: "Siansa Beats isn't set up"
            val beatsOff = s.beatsSetUp
            val audioMuseOff = s.audioMuseUrl.isNotBlank()
            return when {
                beatsOff && audioMuseOff -> "Siansa Beats and AudioMuse-AI are both switched off (Settings › Services)"
                beatsOff -> "Siansa Beats is switched off, and AudioMuse-AI isn't set up (Settings › Services)"
                audioMuseOff -> "AudioMuse-AI is switched off, and Siansa Beats isn't set up (Settings › Services)"
                else -> "Neither Siansa Beats nor AudioMuse-AI is set up (Settings › Services)"
            }
        }

        /**
         * A sentence about whoever [by] is, from [words] given its name ("Siansa Beats found no path between these"),
         * or with nobody to ask, why ([nobody]): never "No sound service found…".
         */
        fun said(s: AppSettings, by: SoundBy, path: String?, words: (String) -> String): String =
            if (by == NOBODY) nobody(s, path) else words(by.label)

        /**
         * Siansa Beats was asked, then AudioMuse-AI, and both failed: each one's reason, its name said once (a reason
         * that names its service already, as most of theirs do, stands as it is).
         */
        fun neitherAnswered(beats: String?, audioMuse: String?): String {
            fun reason(by: SoundBy, said: String?): String {
                val words = (said ?: "no answer").trim().trimEnd('.')
                val named = if (by.label in words.take(by.label.length + 8)) words else "${by.label}: $words"
                // A reason that ends as a question ("Is the address its port?") keeps its own ending.
                return if (named.endsWith('?') || named.endsWith('!')) named else "$named."
            }
            return "Siansa Beats and AudioMuse-AI both failed. ${reason(BEATS, beats)} ${reason(AUDIOMUSE, audioMuse)}"
        }
    }
}
