package app.siansa.ui

/**
 * The phone's pages the TV app leaves out, so it stays simple (issue #1684; the owner, 11 Dec: "Remove discovery
 * completely from tv app so search is only search"): Discover, and Settings › Discovery. No row, link or notice opens
 * them on the TV, and the TV doesn't have their routes.
 */
object OnTv {
    val leftOutPages: Set<String> = setOf("discover", "discover/artists", "settings/discovery")

    /** Whether [route] opens in this app: every page on the phone; on the TV ([tv]), all but [leftOutPages]. */
    fun opens(route: String, tv: Boolean = app.siansa.BuildConfig.TV_APP): Boolean = !tv || route !in leftOutPages
}
