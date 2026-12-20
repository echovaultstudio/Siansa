package app.siansa.ui

import androidx.compose.ui.graphics.Color
import app.siansa.data.AppSettings
import app.siansa.mix.Notice
import app.siansa.mix.NoticeKind
import app.siansa.mix.Notices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Icon colours (issue #1729): one colour for normal icons, and a colour of its own for a heart, a star and what
 * needs you (the owner, 14 Dec 2026: "a global icon colour for things, hearts always red", "Stars should be gold",
 * "the heart symbol on notices is not red").
 */
class IconColoursTest {
    private val text = Color(0xFFF2F2F2)
    private val soft = Color(0xFFB3B3B3)
    private val accent = Color(0xFFFFB547)

    @Test fun theIconColourIsSoftGreyUntilItIsSet() {
        assertEquals(IconShade.SOFT, themeChoiceOf(AppSettings()).icons)
        assertEquals(IconShade.ACCENT, themeChoiceOf(AppSettings(iconShade = "ACCENT")).icons)
        assertEquals(IconShade.SOFT, IconShade.parse("gone"))
        // Not one of the scheme's parts: "Back to the scheme's own" neither shows for it nor undoes it.
        org.junit.Assert.assertFalse(partsChanged(AppSettings(iconShade = "ACCENT")))
        assertEquals(soft, iconColoursOf(IconShade.SOFT, text, soft, accent).icon)
        assertEquals(text, iconColoursOf(IconShade.TEXT, text, soft, accent).icon)
        assertEquals(accent, iconColoursOf(IconShade.ACCENT, text, soft, accent).icon)
    }

    @Test fun aPlainIconTakesTheIconColour() {
        val colours = iconColoursOf(IconShade.ACCENT, text, soft, accent)
        assertEquals(accent, normalIconColour(text, colours))
        assertEquals(accent, normalIconColour(soft, colours))
    }

    /** White on a cover, the colour on a filled button, a faded button, a colour from the cover. */
    @Test fun anIconOnSomethingElseKeepsItsColour() {
        val colours = iconColoursOf(IconShade.ACCENT, text, soft, accent)
        for (other in listOf(Color.White, Color(0xFF1A1400), text.copy(alpha = 0.38f), Color(0xFF8FD6E0))) {
            assertEquals(other, normalIconColour(other, colours))
        }
        // Now playing and the pages over a cover have no Icon colour at all.
        assertEquals(text, normalIconColour(text, null))
    }

    @Test fun aNoticesIconHasItsGroupsColour() {
        assertEquals(NoticeIconGroup.HEART, noticeIconGroup(Notices.liked()))
        assertEquals(NoticeIconGroup.HEART, noticeIconGroup(Notice(NoticeKind.CUSTOM, "custom:a", "Loved", "pinned/a", "heart")))
        assertEquals(NoticeIconGroup.STAR, noticeIconGroup(Notice(NoticeKind.CUSTOM, "custom:b", "Five stars", "pinned/b", "star")))
        assertEquals(NoticeIconGroup.PROBLEM, noticeIconGroup(Notices.needsYou()))
        for ((icon, group) in listOf(
            "new" to NoticeIconGroup.NEW, "fire" to NoticeIconGroup.FIRE, "bolt" to NoticeIconGroup.BOLT, "moon" to NoticeIconGroup.MOON,
            "party" to NoticeIconGroup.PARTY, "explore" to NoticeIconGroup.EXPLORE, "piano" to NoticeIconGroup.PLAIN,
        )) assertEquals(icon, group, noticeIconGroup(Notice(NoticeKind.CUSTOM, "custom:$icon", "Mine", "pinned/$icon", icon)))
        // What's new in the library is green whatever its icon.
        assertEquals(NoticeIconGroup.NEW, noticeIconGroup(Notice(NoticeKind.NEW_ALBUMS, "new", "New in your library", "new")))
        assertEquals(NoticeIconGroup.PLAIN, noticeIconGroup(Notice(NoticeKind.CUSTOM, "custom:c", "New", "pinned/c", "album")))
        assertEquals(NoticeIconGroup.TIP, noticeIconGroup(Notices.update("1.11.0")))
    }

    /** Issue #1742: Liked songs' picture is red, and its white heart stands out on all of it. */
    @Test fun likedSongsPictureIsRedWithAHeartThatStandsOut() {
        for (c in listOf(LikedGradient.first, LikedGradient.second)) {
            val hue = hslOf(c).first
            assertTrue("hue $hue", hue < 20f || hue > 340f)
        }
        // The heart sits in the middle, where the two meet.
        val middle = androidx.compose.ui.graphics.lerp(LikedGradient.first, LikedGradient.second, 0.5f)
        assertTrue("heart on the middle", contrastOf(Color.White, middle) >= ACCENT_MIN_CONTRAST)
    }

    /** Issue #1737: Add is ready as soon as the box holds an address. */
    @Test fun addingThePhoneNeedsOnlyAnAddressInTheBox() {
        assertEquals("http://192.168.1.10:8090", beatsAddressToAdd("192.168.1.10:8090"))
        assertEquals("http://192.168.1.10:8090", beatsAddressToAdd("  http://192.168.1.10:8090/ "))
        assertEquals("https://beats.home", beatsAddressToAdd("https://beats.home"))
        assertEquals(null, beatsAddressToAdd(""))
        assertEquals(null, beatsAddressToAdd("   "))
        assertEquals(null, beatsAddressToAdd("192.168.1.10:port"))
    }

    @Test fun theFixedColoursCanBeSeenOnLightAndDarkPages() {
        for (page in listOf(Color(0xFF121212), Color.Black, Color(0xFFFCFCFC))) for (colour in listOf(FavouriteRed, Gold, Brand.Amber)) {
            assertTrue("$colour on $page", contrastOf(shadeOn(colour, page, ACCENT_MIN_CONTRAST), page) >= ACCENT_MIN_CONTRAST)
        }
        // Gold stays gold on a light page: the same hue, deeper.
        assertEquals(hslOf(Gold).first, hslOf(shadeOn(Gold, Color(0xFFFCFCFC), ACCENT_MIN_CONTRAST)).first, 2f)
    }
}
