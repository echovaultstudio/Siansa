package app.siansa.data

import app.siansa.ui.pinnedShortcuts
import org.junit.Assert.assertEquals
import org.junit.Test

/** Shortcuts the listener pins (the owner, 30 Nov): first, in their order, the rest filled as chosen. */
class PinnedShortcutsTest {
    private fun r(route: String) = RecentPlay(route, route.substringAfter('/'))

    @Test fun aPageIsPinnedOnceAtTheEnd() {
        val list = pinnedWith(pinnedWith(emptyList(), r("album/1")), r("playlist/2"))
        assertEquals(listOf("album/1", "playlist/2"), list.map { it.route })
        assertEquals(list, pinnedWith(list, r("album/1")))
        val many = (1..20).fold(emptyList<RecentPlay>()) { l, i -> pinnedWith(l, r("album/$i")) }
        assertEquals(PinnedShortcuts.MAX, many.size)
    }

    @Test fun movedWithinTheList() {
        val list = listOf(r("a/1"), r("a/2"), r("a/3"))
        assertEquals(listOf("a/2", "a/1", "a/3"), movedPin(list, "a/2", -1).map { it.route })
        assertEquals(listOf("a/1", "a/3", "a/2"), movedPin(list, "a/2", 1).map { it.route })
        assertEquals(list, movedPin(list, "a/1", -1))
        assertEquals(list, movedPin(list, "a/9", 1))
    }

    /** The owner: "pin the Siansa mixes as shortcuts, for example Rediscover or New for you, On repeat". */
    @Test fun aMixIsPinnedByItsKind() {
        assertEquals("latest/beats-rediscover", shortcutRoute("mix/beats-abc123", "beats-rediscover"))
        assertEquals("latest/you-repeat", shortcutRoute("mix/2026-11-30-you-repeat", "you-repeat"))
        assertEquals("mix/x", shortcutRoute("mix/x", ""))
        assertEquals("album/1", shortcutRoute("album/1", "anything"))
    }

    @Test fun pinnedFirstThenTheFillChosen() {
        val pins = listOf(r("latest/beats-new"), r("album/9"))
        val recent = listOf(r("album/9"), r("album/1"), r("mix/m1"))
        val mixes = listOf(r("latest/beats-new"), r("latest/beats-repeat"))
        val playlists = listOf(r("playlist/1"), r("playlist/2"))
        fun shown(fill: ShortcutFill, count: Int = 6) = pinnedShortcuts(pins, fill, recent, mixes, playlists, count, mapOf("m1" to "beats-new")).map { it.route }
        // Today's New for you played lately is the one pinned: not twice.
        assertEquals(listOf("latest/beats-new", "album/9", "album/1"), shown(ShortcutFill.RECENT))
        assertEquals(listOf("latest/beats-new", "album/9", "latest/beats-repeat"), shown(ShortcutFill.MIXES))
        assertEquals(listOf("latest/beats-new", "album/9", "playlist/1", "playlist/2"), shown(ShortcutFill.PLAYLISTS))
        assertEquals(listOf("latest/beats-new", "album/9"), shown(ShortcutFill.NONE))
        // Fewer tiles than pins: the first pins.
        assertEquals(listOf("latest/beats-new", "album/9"), shown(ShortcutFill.PLAYLISTS, count = 2))
    }

    @Test fun theFillIsReadBackAndRecentlyPlayedAtFirst() {
        assertEquals(ShortcutFill.RECENT, ShortcutFill.of(null))
        assertEquals(ShortcutFill.RECENT, ShortcutFill.of("nonsense"))
        ShortcutFill.entries.forEach { assertEquals(it, ShortcutFill.of(it.id)) }
    }
}
