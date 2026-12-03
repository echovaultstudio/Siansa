package app.siansa.mix

/**
 * Versions of one song (issue #1516): "Aozora (Live)", "Aozora - Live at Wembley" and "Aozora (2011 Remaster)" are
 * "Aozora" again, so a mix or Keep playing doesn't add one after the other. Siansa Beats leaves them out of one answer
 * (0.73.0); this keeps them out across answers, against what's queued or was played. A remix stays its own song.
 * The same rules as Siansa Beats' `song_title`.
 */
object SongVersions {
    private const val WORDS = """\b(live|remaster(ed)?|acoustic|demo|unplugged|session|version|edit|mono|stereo|take|explicit|clean)\b"""
    private val BRACKETS = Regex("""\s*[(\[][^)\]]*$WORDS[^)\]]*[)\]]\s*$""", RegexOption.IGNORE_CASE)
    private val DASH = Regex("""\s+[-–—]\s+[^-–—]*$WORDS[^-–—]*$""", RegexOption.IGNORE_CASE)

    /** [title] without what tells its versions apart, in small letters with single spaces. */
    fun title(title: String?): String {
        var t = title.orEmpty()
        while (true) {
            val stripped = DASH.replace(BRACKETS.replace(t, ""), "")
            if (stripped == t || stripped.isBlank()) return norm(t)
            t = stripped
        }
    }

    /** What makes a song the same song: its title without its version, and its artist. */
    fun key(title: String?, artist: String?): String = "${title(title)}|${norm(artist.orEmpty())}"

    private fun norm(s: String) = s.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
}
