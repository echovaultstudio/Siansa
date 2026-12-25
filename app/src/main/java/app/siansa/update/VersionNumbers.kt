package app.siansa.update

/** Siansa's version numbers compared: what the installed one has (What's new), and whether a fix is in it (Your reports). */
object VersionNumbers {
    /** Whether [latest] is a higher version than [installed] (1.5.0 over 1.4.2; a "-dev" or "beta" ending is left aside). */
    fun isNewer(latest: String, installed: String): Boolean {
        if (parts(latest) == null || parts(installed) == null) return false
        return compare(latest, installed) > 0
    }

    /**
     * Whether [heading] (a changelog's version) is the [installed] one, by their numbers: the TV build's "-tv" and
     * Dev's "-dev" endings are left aside (issue #1811).
     */
    fun isSame(heading: String, installed: String): Boolean = parts(heading)?.let { it == parts(installed) } ?: false

    private fun parts(v: String): List<Int>? =
        Regex("""^(\d+)\.(\d+)\.(\d+)""").find(v.trim())?.groupValues?.drop(1)?.map { it.toInt() }

    private fun compare(a: String, b: String): Int {
        val x = parts(a) ?: return -1
        val y = parts(b) ?: return 1
        for (i in 0 until 3) if (x[i] != y[i]) return x[i].compareTo(y[i])
        return 0
    }
}
