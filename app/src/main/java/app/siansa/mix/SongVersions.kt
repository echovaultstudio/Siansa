package app.siansa.mix

/**
 * Versions of one song (issue #1516): "Aozora (Live)", "Aozora - Live at Wembley" and "Aozora (2011 Remaster)" are
 * "Aozora" again, so a mix or Keep playing doesn't add one after the other. Siansa Beats leaves them out of one answer
 * (0.73.0); this keeps them out across answers, against what's queued or was played. A remix stays its own song.
 * The same rules as Siansa Beats' `song_title`.
 */
object SongVersions {
    // "feat." and its kin too (the owner, 6 Dec: "Badders" and "BADDERS feat. G-REX" one after the other in a DJ mix):
    // who's featured is the same song, written another way on another release.
    private const val WORDS = """\b(live|remaster(ed)?|acoustic|demo|unplugged|session|version|edit|mono|stereo|take|explicit|clean|feat|ft|featuring)\b"""

    /**
     * "… feat. G-REX", "… ft. Someone", "… featuring Them" at a title's end, without brackets. It stops at a spaced
     * dash (Gitar, #1588): "Free feat. X - Hoax Remix" keeps " - Hoax Remix", a remix for [title]; a hyphen inside a
     * name ("G-REX") isn't one.
     */
    private val FEATURING = Regex("""\s+(feat\.?|ft\.?|featuring)\s+(?:(?!\s+[-–—]\s)[^()\[\]])*$""", RegexOption.IGNORE_CASE)
    private val BRACKETS = Regex("""\s*[(\[][^)\]]*$WORDS[^)\]]*[)\]]\s*$""", RegexOption.IGNORE_CASE)
    private val DASH = Regex("""\s+[-–—]\s+[^-–—]*$WORDS[^-–—]*$""", RegexOption.IGNORE_CASE)

    /** [title] without what tells its versions apart, in small letters with single spaces. */
    fun title(title: String?): String {
        var t = title.orEmpty()
        while (true) {
            val stripped = FEATURING.replace(DASH.replace(BRACKETS.replace(t, ""), ""), "")
            if (stripped == t || stripped.isBlank()) return norm(t)
            t = stripped
        }
    }

    private val ANY_BRACKETS = Regex("""\s*[(\[][^)\]]*[)\]]\s*$""")
    private val ANY_DASH = Regex("""\s+[-–—]\s+[^-–—]+$""")

    /**
     * [title] without anything in brackets or after a dash at its end: "Free (Hoax Remix)", "Free - VIP" and
     * "Free [Mixed]" are all "free". For a DJ mix, where a remix straight after its original is a repeat too (the
     * owner, 5 Dec: "Free" then "Free (Hoax Remix)"), whoever made it.
     */
    fun root(title: String?): String {
        var t = title.orEmpty()
        while (true) {
            val stripped = FEATURING.replace(ANY_DASH.replace(ANY_BRACKETS.replace(t, ""), ""), "")
            if (stripped == t || stripped.isBlank()) return norm(t)
            t = stripped
        }
    }

    /** What makes a song the same song: its title without its version, and its artist. */
    fun key(title: String?, artist: String?): String = "${title(title)}|${norm(artist.orEmpty())}"

    private fun norm(s: String) = s.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
}
