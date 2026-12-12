package app.siansa.ui

/**
 * The phone's pages the TV app leaves out, so it stays simple (issue #1684; the owner, 11 Dec: "Remove discovery
 * completely from tv app so search is only search"): Discover, and Settings › Discovery. No row, link or notice opens
 * them on the TV, and the TV doesn't have their routes.
 */
object OnTv {
    val leftOutPages: Set<String> = setOf("discover", "discover/artists", "settings/discovery")

    /**
     * The phone's Settings pages the TV has no row or link for (issue #1686; the owner, 11 Dec: "Nearly all
     * customizations can be removed from tv app"): Mixes and Theme. What's set on them stays as it is. Their routes stay,
     * so a link from a phone page the TV shows still opens.
     */
    val hiddenPages: Set<String> = setOf("settings/radios", "settings/themes")

    /** Whether [route] opens in this app: every page on the phone; on the TV ([tv]), all but [leftOutPages] and [hiddenPages]. */
    fun opens(route: String, tv: Boolean = app.siansa.BuildConfig.TV_APP): Boolean = !tv || (route !in leftOutPages && route !in hiddenPages)
}
